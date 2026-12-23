package com.dtvg.glass

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dtv.mobile.platform.common.WebLoginConfig
import kotlinx.coroutines.delay

/** Web login sheet for 虎牙 / 抖音 / 快手 (no QR API): official login page in
 * a WebView, poll the cookie jar for signed login markers, then save and
 * close. Same sheet form as the 哔哩哔哩 web login body. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginSheet(
  platform: Platform,
  backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null,
  onDismissRequest: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
) {
  val config = when (platform) {
    Platform.HUYA -> WebLoginConfig.HUYA
    Platform.DOUYIN -> WebLoginConfig.DOUYIN
    Platform.KUAISHOU -> WebLoginConfig.KUAISHOU
    else -> return
  }
  val context = LocalContext.current
  var status by remember(platform) { mutableStateOf("请在网页登录${platform.title}账号") }
  var finished by remember(platform) { mutableStateOf(false) }
  val webView = remember(platform) {
    CookieManager.getInstance().setAcceptCookie(true)
    WebView(context).apply {
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      settings.userAgentString = settings.userAgentString + " DTV-Mobile"
    }
  }
  fun probe() {
    if (finished) return
    val cookieManager = CookieManager.getInstance()
    val merged = config.probeUrls
      .mapNotNull { url -> runCatching { cookieManager.getCookie(url) }.getOrNull() }
      .fold<String, String?>(null) { acc, header -> WebLoginConfig.mergeCookieHeaders(acc, header) }
    if (config.hasLogin(merged)) {
      finished = true
      status = "已获取登录 Cookie"
      onCookieCaptured(merged!!)
      onDismissRequest()
    }
  }
  DisposableEffect(webView) {
    webView.webViewClient = object : WebViewClient() {
      override fun onPageFinished(view: WebView?, url: String?) = probe()
    }
    runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true) }
    webView.loadUrl(config.loginUrl)
    onDispose {
      runCatching { webView.stopLoading() }
      runCatching { webView.destroy() }
    }
  }
  // Some login flows set cookies without a final page load; poll as well.
  LaunchedEffect(webView) {
    while (!finished) {
      delay(1000)
      probe()
    }
  }
  top.yukonga.miuix.kmp.glass.GlassBottomSheet(
    show = true,
    onDismissRequest = onDismissRequest,
    backdrop = backdrop,
    title = "${platform.title}登录",
  ) {
    Column(
      modifier = Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(modifier = Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.CenterStart) {
        top.yukonga.miuix.kmp.basic.Text(
          status,
          style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
          color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
      }
      AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxWidth().height(380.dp),
      )
      Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        top.yukonga.miuix.kmp.basic.TextButton(text = "关闭", onClick = onDismissRequest)
        top.yukonga.miuix.kmp.basic.TextButton(text = "完成", onClick = { probe() })
      }
    }
  }
}
