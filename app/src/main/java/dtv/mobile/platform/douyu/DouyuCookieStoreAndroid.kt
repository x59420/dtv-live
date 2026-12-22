package dtv.mobile.platform.douyu

import android.content.Context
import java.net.URLDecoder
import java.security.SecureRandom

/**
 * Douyu login cookie + device id, persisted locally (login state lasts
 * about 7 days; safeAuth renews it at startup).
 *
 * The dy_did in the login cookie must be the same device id used for
 * stream signing and request headers, otherwise Douyu treats the
 * session as a guest and downgrades quality (desktop upstream rule).
 * So the did is generated once, persisted, sent with the QR login
 * requests, and adopted from the login cookie when one arrives.
 */
class DouyuCookieStoreAndroid(appContext: Context) {
  private val prefs = appContext.getSharedPreferences("dtv_douyu", Context.MODE_PRIVATE)

  fun getCookie(): String? = prefs.getString("cookie", null)?.takeIf { it.isNotBlank() }

  /** Stable per-install device id (32 hex chars, like the web client). */
  fun did(): String {
    prefs.getString("did", null)?.takeIf { it.isNotBlank() }?.let { return it }
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    val did = bytes.joinToString("") { "%02x".format(it) }
    prefs.edit().putString("did", did).apply()
    return did
  }

  fun saveCookie(cookie: String) {
    val fields = parseCookieFields(cookie)
    val editor = prefs.edit().putString("cookie", cookie)
    val did = fields["dy_did"]?.takeIf { it.isNotBlank() }
      ?: fields["acf_did"]?.takeIf { it.isNotBlank() }
    if (did != null) editor.putString("did", did)
    editor.apply()
  }

  fun clear() {
    // Keep the did: it is the device identity, not the login state.
    prefs.edit().remove("cookie").apply()
  }

  fun hasLogin(): Boolean = cookieHasLogin(getCookie().orEmpty())

  fun userName(): String = cookieUserName(getCookie().orEmpty())

  /**
   * Cookie for www.douyu.com business requests (stream signing, play,
   * search). One QR login issues two sessions: web dy_auth and H5
   * acf_auth + acf_jwt_token. The H5 play endpoints only recognise the
   * acf_* set, and mixing dy_auth in makes the edge return 403, so:
   * H5 pair present -> send acf_* only; otherwise fall back to dy_auth.
   * LTP0 is the passport renewal key and never goes to business APIs.
   */
  fun requestCookie(): String {
    val did = did()
    val fields = parseCookieFields(getCookie().orEmpty())
    val h5 = !fields["acf_auth"].isNullOrBlank() && !fields["acf_jwt_token"].isNullOrBlank()
    val filtered = mutableMapOf("dy_did" to did, "acf_did" to did)
    if (h5) {
      fields.forEach { (name, value) ->
        if (value.isNotBlank() && name.startsWith("acf_") && name != "acf_did") {
          filtered[name] = value
        }
      }
      return buildCookieString(
        filtered,
        listOf(
          "dy_did", "acf_did", "acf_auth", "acf_jwt_token",
          "acf_uid", "acf_stk", "acf_username", "acf_nickname",
        ),
      )
    }
    fields["dy_auth"]?.takeIf { it.isNotBlank() }?.let { filtered["dy_auth"] = it }
    return buildCookieString(filtered, listOf("dy_did", "acf_did", "dy_auth"))
  }

  /** Full cookie incl. LTP0, for passport safeAuth renewal only. */
  fun fullCookie(): String {
    val fields = parseCookieFields(getCookie().orEmpty()).toMutableMap()
    fields["dy_did"] = did()
    fields["acf_did"] = did()
    return buildCookieString(
      fields,
      listOf("dy_auth", "acf_auth", "acf_jwt_token", "dy_did", "acf_did", "LTP0"),
    )
  }

  companion object {
    fun parseCookieFields(raw: String): Map<String, String> {
      if (raw.isBlank()) return emptyMap()
      return raw.split(';').mapNotNull { part ->
        val idx = part.indexOf('=')
        if (idx <= 0) return@mapNotNull null
        val name = part.substring(0, idx).trim()
        if (name.isEmpty()) null else name to part.substring(idx + 1).trim()
      }.toMap()
    }

    fun cookieHasLogin(raw: String): Boolean {
      val fields = parseCookieFields(raw)
      val h5 = !fields["acf_auth"].isNullOrBlank() && !fields["acf_jwt_token"].isNullOrBlank()
      return h5 || !fields["dy_auth"].isNullOrBlank()
    }

    fun cookieUserName(raw: String): String {
      val fields = parseCookieFields(raw)
      val name = fields["acf_nickname"]?.takeIf { it.isNotBlank() }
        ?: fields["acf_username"]?.takeIf { it.isNotBlank() }
        ?: return ""
      return runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name).trim()
    }

    fun buildCookieString(fields: Map<String, String>, order: List<String>): String {
      val parts = mutableListOf<String>()
      val seen = mutableSetOf<String>()
      for (name in order) {
        val value = fields[name]
        if (!value.isNullOrBlank()) {
          parts += "$name=$value"
          seen += name
        }
      }
      fields.keys.filter { it !in seen && !fields[it].isNullOrBlank() }.sorted()
        .forEach { parts += "$it=${fields[it]}" }
      return parts.joinToString("; ")
    }
  }
}
