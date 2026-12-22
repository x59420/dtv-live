package dtv.mobile.platform.douyin

import android.content.Context
import app.cash.quickjs.QuickJs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * WebMsSDK signature generator aligned with `kotlin-danmaku-android`:
 * - Loads `shared/src/androidMain/resources/douyin/webmssdk.js`
 * - Evaluates `getSignature(msStub)` via QuickJs (chenggx/douyin-parse-danmu bin/webmssdk.js)
 */
internal class DouyinWebMsdkSignatureAndroid(
  private val appContext: Context,
) {
  companion object {
    private const val WEB_MSSDK_JS_RESOURCE = "douyin/webmssdk.js"

    // chenggx/douyin-parse-danmu bin/webmssdk.js 入口 getSignature(md5)，需浏览器垫片。
    private const val JS_SHIM = """
      var window = this; var self = this; var module = { exports: {} }; var exports = module.exports;
      var navigator = { userAgent: 'Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.5845.97 Safari/537.36 Core/1.116.567.400 QQBrowser/19.7.6764.400',
        platform: 'Win32', language: 'zh-CN', languages: ['zh-CN'], cookieEnabled: true,
        hardwareConcurrency: 8, deviceMemory: 8, maxTouchPoints: 0, vendor: 'Google Inc.',
        appName: 'Netscape', appVersion: '5.0', product: 'Gecko', onLine: true, plugins: [], mimeTypes: [] };
      var document = { cookie: '', referrer: 'https://live.douyin.com/', title: '',
        documentElement: {}, body: {}, head: {},
        createElement: function() { return { style: {}, getContext: function() { return null; },
          setAttribute: function() {}, appendChild: function() {} }; },
        getElementsByTagName: function() { return []; },
        querySelector: function() { return null; }, addEventListener: function() {} };
      var location = { href: 'https://live.douyin.com/', protocol: 'https:', host: 'live.douyin.com',
        hostname: 'live.douyin.com', origin: 'https://live.douyin.com', pathname: '/', search: '', hash: '' };
      var screen = { width: 1920, height: 1080, availWidth: 1920, availHeight: 1040, colorDepth: 24, pixelDepth: 24 };
      var localStorage = { getItem: function() { return null; }, setItem: function() {}, removeItem: function() {} };
      var sessionStorage = localStorage;
      var history = { length: 1 };
      var performance = { now: function() { return Date.now(); }, timing: {}, getEntriesByType: function() { return []; } };
      var XMLHttpRequest = function() {};
    """

    private val MS_STUB_KEYS = listOf(
      "live_id",
      "aid",
      "version_code",
      "webcast_sdk_version",
      "room_id",
      "sub_room_id",
      "sub_channel_id",
      "did_rule",
      "user_unique_id",
      "device_platform",
      "device_type",
      "ac",
      "identity",
    )
  }

  private fun md5Hex(input: String): String {
    val md = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
    return md.joinToString("") { "%02x".format(it) }
  }

  private fun loadJs(): String {
    val cl = appContext.classLoader
    val stream = cl.getResourceAsStream(WEB_MSSDK_JS_RESOURCE)
      ?: error("Missing resource $WEB_MSSDK_JS_RESOURCE")
    return stream.use { it.readBytes().toString(Charsets.UTF_8) }
  }

  private fun msStub(roomId: String, userUniqueId: String, webcastSdkVersion: String): String {
    val params = linkedMapOf(
      "live_id" to "1",
      "aid" to "6383",
      "version_code" to "180800",
      "webcast_sdk_version" to webcastSdkVersion,
      "room_id" to roomId,
      "sub_room_id" to "",
      "sub_channel_id" to "",
      "did_rule" to "3",
      "user_unique_id" to userUniqueId,
      "device_platform" to "web",
      "device_type" to "",
      "ac" to "",
      "identity" to "audience",
    )
    val toSign = MS_STUB_KEYS.joinToString(",") { k -> "$k=${params[k].orEmpty()}" }
    return md5Hex(toSign)
  }

  suspend fun signature(roomId: String, userUniqueId: String, webcastSdkVersion: String, userAgent: String): String =
    withContext(Dispatchers.Default) {
      val stub = msStub(roomId = roomId, userUniqueId = userUniqueId, webcastSdkVersion = webcastSdkVersion)
      val js = loadJs()

      QuickJs.create().use { qjs ->
        qjs.evaluate(JS_SHIM)
        qjs.evaluate(js)
        var out = ""
        var attempt = 0
        while (attempt < 12) {
          attempt += 1
          val expr = "getSignature(${stub.toJsStringLiteral()})"
          val v = qjs.evaluate(expr)
          val sig = (v as? String).orEmpty().trim()
          if (sig.isNotBlank() && !sig.contains('-') && !sig.contains('=')) {
            out = sig
            break
          }
        }
        if (out.isBlank()) error("empty/invalid douyin WebMsSDK signature")
        out
      }
    }

  private fun String.toJsStringLiteral(): String =
    buildString(this.length + 2) {
      append('"')
      for (ch in this@toJsStringLiteral) {
        when (ch) {
          '\\' -> append("\\\\")
          '"' -> append("\\\"")
          '\n' -> append("\\n")
          '\r' -> append("\\r")
          '\t' -> append("\\t")
          else -> append(ch)
        }
      }
      append('"')
    }
}

