package dtv.mobile.platform.common

import android.content.Context
import android.webkit.CookieManager

/** Web-login (官网登录页抓 Cookie) config for platforms without a QR API:
 * 虎牙 / 抖音 / 快手. Markers are signed credential cookies only -- anonymous
 * visitor cookies (yyuid, did, ttwid...) must never count as logged in. */
data class WebLoginConfig(
  val key: String,
  val loginUrl: String,
  val probeUrls: List<String>,
  val domain: String,
  val markers: List<String>,
  /** Extra any-of fields that must also be present (虎牙 uid). */
  val requiredAnyOf: List<String> = emptyList(),
) {
  fun hasLogin(cookieHeader: String?): Boolean {
    val fields = parseCookieHeader(cookieHeader.orEmpty())
    val signed = markers.any { !fields[it].isNullOrBlank() }
    if (!signed) return false
    if (requiredAnyOf.isNotEmpty() && requiredAnyOf.none { !fields[it].isNullOrBlank() }) return false
    return true
  }

  companion object {
    fun parseCookieHeader(header: String): Map<String, String> =
      header.split(';').mapNotNull { segment ->
        val idx = segment.indexOf('=')
        if (idx <= 0) null
        else segment.substring(0, idx).trim() to segment.substring(idx + 1).trim()
      }.filter { it.first.isNotBlank() }.toMap()

    fun mergeCookieHeaders(base: String?, overlay: String?): String? {
      val fields = parseCookieHeader(base.orEmpty()).toMutableMap()
      parseCookieHeader(overlay.orEmpty()).forEach { (k, v) ->
        if (v.isNotBlank()) fields[k] = v
      }
      if (fields.isEmpty()) return null
      return fields.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    val HUYA = WebLoginConfig(
      key = "huya",
      loginUrl = "https://udb.huya.com/login",
      probeUrls = listOf("https://www.huya.com", "https://udb.huya.com", "https://m.huya.com"),
      domain = "huya.com",
      markers = listOf("udb_passdata", "udb_biztoken", "udb_oar", "udb_l", "udb_n"),
      requiredAnyOf = listOf("yyuid", "udb_uid"),
    )
    val DOUYIN = WebLoginConfig(
      key = "douyin",
      loginUrl = "https://live.douyin.com/",
      probeUrls = listOf("https://live.douyin.com", "https://www.douyin.com"),
      domain = "douyin.com",
      markers = listOf("sessionid", "sessionid_ss", "sid_tt"),
    )
    val KUAISHOU = WebLoginConfig(
      key = "kuaishou",
      loginUrl = "https://live.kuaishou.com/",
      probeUrls = listOf("https://live.kuaishou.com", "https://www.kuaishou.com"),
      domain = "kuaishou.com",
      markers = listOf("kuaishou.live.web_st", "passToken"),
    )
  }
}

class WebLoginCookieStoreAndroid(
  appContext: Context,
  val config: WebLoginConfig,
) {
  private val prefs = appContext.getSharedPreferences("dtv_weblogin_${config.key}", Context.MODE_PRIVATE)

  fun getCookie(): String? = prefs.getString("cookie", null)?.takeIf { it.isNotBlank() }

  fun hasLogin(): Boolean = config.hasLogin(getCookie())

  /** Login cookie only when actually logged in, for request headers. */
  fun loginCookie(): String? = getCookie()?.takeIf { config.hasLogin(it) }

  fun save(cookieHeader: String) {
    val merged = WebLoginConfig.mergeCookieHeaders(getCookie(), cookieHeader) ?: return
    prefs.edit().putString("cookie", merged).apply()
  }

  fun clear() {
    prefs.edit().remove("cookie").apply()
    // Also expire the WebView cookies, or reopening the login page would
    // silently recapture the old login state and logout would not stick.
    val cookieManager = CookieManager.getInstance()
    config.probeUrls.forEach { url ->
      val names = runCatching { cookieManager.getCookie(url) }.getOrNull().orEmpty()
        .split(';').mapNotNull { it.substringBefore('=', "").trim().takeIf { n -> n.isNotEmpty() } }
        .toSet() + config.markers + config.requiredAnyOf
      names.forEach { name ->
        runCatching {
          cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/; Secure")
          cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.${config.domain}; Secure")
        }
      }
    }
    runCatching { cookieManager.flush() }
  }
}
