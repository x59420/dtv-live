package dtv.mobile.platform.douyu

import dtv.mobile.repo.DouyuQrCode
import dtv.mobile.repo.DouyuQrPollResult
import dtv.mobile.repo.DouyuQrStatus
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Douyu QR login, same protocol as desktop upstream (chen-zeong/DTV
 * internal/platforms/douyu/qrlogin.go):
 *  1. POST passport.douyu.com/scan/generateCode for scan_code + QR url;
 *  2. poll passport.douyu.com/japi/scan/auth (error -2 waiting,
 *     1 scanned, 0 confirmed, -1 expired/cancelled);
 *  3. on confirm, request the callback url as JSONP and collect the
 *     final Set-Cookie;
 *  4. renew with passport safeAuth (login state lasts about 7 days).
 * QR requests carry this install's dy_did so the issued login state is
 * bound to the same device id stream signing uses.
 */
class DouyuAuthApiAndroid(
  private val client: HttpClient,
  private val cookieStore: DouyuCookieStoreAndroid,
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  suspend fun generateQrCode(): DouyuQrCode {
    val resp = client.post(URL_QR_GENERATE) {
      qrHeaders()
      contentType(ContentType.Application.FormUrlEncoded)
      setBody("client_id=1&isMultiAccount=0")
    }
    val payload = parseObject(resp.bodyAsText())
      ?: error("申请斗鱼登录二维码失败：响应无法解析")
    val error = payload["error"]?.jsonPrimitive?.intOrNull ?: -1
    if (error != 0) {
      error("申请斗鱼登录二维码失败：error=$error (${payload.string("msg") ?: ""})")
    }
    val data = payload["data"] as? JsonObject ?: error("斗鱼未返回有效的二维码内容")
    val code = data.string("code")?.takeIf { it.isNotBlank() }
      ?: error("斗鱼未返回有效的二维码内容")
    val url = data.string("url")?.takeIf { it.isNotBlank() }
      ?: error("斗鱼未返回有效的二维码内容")
    return DouyuQrCode(url = url, code = code)
  }

  suspend fun pollQrCode(code: String): DouyuQrPollResult {
    val target = "$URL_QR_CHECK?time=${System.currentTimeMillis()}&code=${code.encodeURLParameter()}"
    val resp = client.get(target) { qrHeaders() }
    val payload = parseObject(resp.bodyAsText())
      ?: return DouyuQrPollResult(DouyuQrStatus.Failed, "查询斗鱼扫码状态失败")
    val message = (payload["data"] as? JsonObject)?.string("msg") ?: payload.string("msg")
    return when (payload["error"]?.jsonPrimitive?.intOrNull) {
      0 -> {
        val loginPath = (payload["data"] as? JsonObject)?.string("url")
        if (loginPath.isNullOrBlank()) {
          DouyuQrPollResult(DouyuQrStatus.Failed, "斗鱼登录未返回回调地址")
        } else {
          finishLogin(loginPath, resp.setCookieFields())
        }
      }
      1 -> DouyuQrPollResult(DouyuQrStatus.Scanned, message ?: "已扫码，请在手机上确认登录")
      -1 -> DouyuQrPollResult(DouyuQrStatus.Expired, message ?: "二维码已失效，请刷新")
      9993, 9995, 9997, 9999 ->
        DouyuQrPollResult(DouyuQrStatus.Failed, message ?: "斗鱼扫码登录失败")
      else -> DouyuQrPollResult(DouyuQrStatus.Waiting, message ?: "等待手机扫码")
    }
  }

  /** safeAuth renewal; returns the (possibly refreshed) cookie or null. */
  suspend fun refreshCookie(): String? {
    if (!cookieStore.hasLogin()) return null
    val resp = client.get(URL_SAFE_AUTH) {
      headers {
        set(HttpHeaders.Accept, "application/json, text/plain, */*")
        set(HttpHeaders.Referrer, "https://www.douyu.com/directory/myFollow")
        set(HttpHeaders.UserAgent, DESKTOP_UA)
        set("X-Requested-With", "XMLHttpRequest")
        set(HttpHeaders.Cookie, cookieStore.fullCookie())
      }
    }
    val payload = parseObject(resp.bodyAsText()) ?: return cookieStore.getCookie()
    if ((payload["error"]?.jsonPrimitive?.intOrNull ?: -1) != 0) {
      return cookieStore.getCookie()
    }
    val fields = DouyuCookieStoreAndroid.parseCookieFields(cookieStore.getCookie().orEmpty())
      .toMutableMap()
    fields.putAll(resp.setCookieFields())
    if (fields["dy_did"].isNullOrBlank()) fields["dy_did"] = cookieStore.did()
    if (fields["acf_did"].isNullOrBlank()) fields["acf_did"] = cookieStore.did()
    val cookie = DouyuCookieStoreAndroid.buildCookieString(
      fields,
      listOf(
        "dy_auth", "acf_auth", "acf_jwt_token", "dy_did", "acf_did",
        "LTP0", "acf_uid", "acf_stk", "acf_username", "acf_nickname",
      ),
    )
    if (DouyuCookieStoreAndroid.cookieHasLogin(cookie)) {
      cookieStore.saveCookie(cookie)
      return cookie
    }
    return cookieStore.getCookie()
  }

  private suspend fun finishLogin(
    rawUrl: String,
    pollCookies: Map<String, String>,
  ): DouyuQrPollResult {
    val resp = client.get(buildLoginCallbackUrl(rawUrl)) { qrHeaders() }
    val body = resp.bodyAsText()
    val payload = parseJsonpObject(body)
      ?: return DouyuQrPollResult(DouyuQrStatus.Failed, "解析斗鱼登录回调失败")
    if ((payload["error"]?.jsonPrimitive?.intOrNull ?: -1) != 0) {
      return DouyuQrPollResult(
        DouyuQrStatus.Failed,
        payload.string("msg") ?: "斗鱼登录失败",
      )
    }
    val fields = mutableMapOf<String, String>()
    pollCookies.forEach { (k, v) -> fields.putIfAbsent(k, v) }
    fields.putAll(resp.setCookieFields())
    if (fields["dy_did"].isNullOrBlank()) fields["dy_did"] = cookieStore.did()
    if (fields["acf_did"].isNullOrBlank()) fields["acf_did"] = cookieStore.did()
    val cookie = DouyuCookieStoreAndroid.buildCookieString(
      fields,
      listOf(
        "dy_auth", "acf_auth", "acf_jwt_token", "dy_did", "acf_did",
        "LTP0", "acf_uid", "acf_stk", "acf_username", "acf_nickname",
      ),
    )
    if (!DouyuCookieStoreAndroid.cookieHasLogin(cookie)) {
      return DouyuQrPollResult(DouyuQrStatus.Failed, "斗鱼登录成功但未拿到有效 Cookie，请重试")
    }
    cookieStore.saveCookie(cookie)
    // Validate/renew once via safeAuth (also completes LTP0); a failure
    // here does not undo the login.
    runCatching { refreshCookie() }
    val data = payload["data"] as? JsonObject
    val userName = data?.string("nickname") ?: data?.string("nickName")
      ?: data?.string("username") ?: DouyuCookieStoreAndroid.cookieUserName(cookie)
    return DouyuQrPollResult(DouyuQrStatus.Confirmed, "登录成功", userName)
  }

  private fun HttpRequestBuilder.qrHeaders() {
    val did = cookieStore.did()
    headers {
      set(HttpHeaders.Accept, "application/json, text/plain, */*")
      set(HttpHeaders.AcceptLanguage, "zh-CN,zh;q=0.9,en;q=0.7")
      set(HttpHeaders.Origin, "https://passport.douyu.com")
      set(HttpHeaders.Referrer, QR_LOGIN_REFERER)
      set(HttpHeaders.UserAgent, DESKTOP_UA)
      set(HttpHeaders.Cookie, "dy_did=$did; acf_did=$did")
    }
  }

  private fun HttpResponse.setCookieFields(): Map<String, String> =
    headers.getAll(HttpHeaders.SetCookie).orEmpty().mapNotNull { header ->
      val pair = header.substringBefore(';').trim()
      val idx = pair.indexOf('=')
      if (idx <= 0) return@mapNotNull null
      val name = pair.substring(0, idx).trim()
      val value = pair.substring(idx + 1).trim()
      if (name.isEmpty() || value.isEmpty()) null else name to value
    }.toMap()

  private fun parseObject(body: String): JsonObject? =
    runCatching { json.parseToJsonElement(body.trim()).jsonObject }.getOrNull()

  private fun parseJsonpObject(body: String): JsonObject? {
    val start = body.indexOf('{')
    val end = body.lastIndexOf('}')
    if (start < 0 || end < start) return null
    return parseObject(body.substring(start, end + 1))
  }

  private fun JsonObject.string(key: String): String? =
    this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

  private fun buildLoginCallbackUrl(raw: String): String {
    val login = when {
      raw.startsWith("//") -> "https:$raw"
      raw.startsWith("http://") || raw.startsWith("https://") -> raw
      else -> "https://passport.douyu.com/" + raw.trimStart('/')
    }
    val separator = if (login.contains('?')) "&" else "?"
    return login + separator +
      "callback=appClient_json_callback&_=" + System.currentTimeMillis()
  }

  private companion object {
    const val URL_QR_GENERATE = "https://passport.douyu.com/scan/generateCode"
    const val URL_QR_CHECK = "https://passport.douyu.com/japi/scan/auth"
    const val URL_SAFE_AUTH =
      "https://passport.douyu.com/lapi/passport/iframe/safeAuth?client_id=1"
    const val QR_LOGIN_REFERER =
      "https://passport.douyu.com/index/login?type=login&client_id=1"
    const val DESKTOP_UA =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
  }
}
