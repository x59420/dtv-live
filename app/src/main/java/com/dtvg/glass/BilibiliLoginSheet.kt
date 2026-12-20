package com.dtvg.glass

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private const val BILIBILI_LOGIN_URL = "https://passport.bilibili.com/login"
private const val BILIBILI_COOKIE_PROBE_URL = "https://www.bilibili.com"
private const val BILIBILI_COOKIE_PROBE_URL_2 = "https://passport.bilibili.com"

private fun hasRequiredBilibiliCookies(cookieHeader: String?): Boolean {
  val raw = cookieHeader?.lowercase().orEmpty()
  return raw.contains("sessdata=") && raw.contains("bili_jct=")
}

/**
 * B站登录抽屉：顶部切换「网页登录 / 扫码登录」。
 * 底层是纯色 SolidDrawer（跟手拖动、无 backdrop 玻璃）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BilibiliWebLoginSheet(
  state: AppState,
  backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null,
  onDismissRequest: () -> Unit,
  onLoggedIn: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
) {
  var tab by remember { mutableIntStateOf(0) }
  val miuix = state.uiMode == UiModePref.Miuix
  val body: @Composable () -> Unit = {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // 网页/扫码 switch in the active style's own tab component
      if (miuix) {
        top.yukonga.miuix.kmp.basic.TabRow(
          tabs = listOf("网页登录", "扫码登录"),
          selectedTabIndex = tab,
          onTabSelected = { tab = it },
        )
      } else {
        TabRow(selectedTabIndex = tab) {
          Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("网页登录") })
          Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("扫码登录") })
        }
      }
      if (tab == 0) WebLoginBody(miuix, onDismissRequest, onCookieCaptured)
      else QrLoginBody(miuix, state = state, onLoggedIn = onLoggedIn)
    }
  }
  if (state.uiMode == UiModePref.Miuix) {
    // Miuix style: miuix GlassBottomSheet sampling the page backdrop (the old
    // sheet built its own detached backdrop, so it never drew)
    top.yukonga.miuix.kmp.glass.GlassBottomSheet(
      show = true,
      onDismissRequest = onDismissRequest,
      backdrop = backdrop,
      title = "B站登录",
    ) { body() }
  } else {
    ModalBottomSheet(
      onDismissRequest = onDismissRequest,
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(
          "B站登录",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
        body()
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebLoginBody(
  miuix: Boolean,
  onDismissRequest: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
) {
  val context = LocalContext.current
  val cookieManager = remember {
    CookieManager.getInstance().apply { setAcceptCookie(true) }
  }
  val webView = remember(context) {
    WebView(context).apply {
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      settings.userAgentString = settings.userAgentString + " DTV-Mobile"
    }
  }
  var status by remember { mutableStateOf("请在网页登录 B站 账号") }
  var lastCookie by remember { mutableStateOf<String?>(null) }

  fun probeAndMaybeFinish() {
    val merged = listOfNotNull(
      cookieManager.getCookie(BILIBILI_COOKIE_PROBE_URL)?.trim()?.takeIf { it.isNotBlank() },
      cookieManager.getCookie(BILIBILI_COOKIE_PROBE_URL_2)?.trim()?.takeIf { it.isNotBlank() },
    ).distinct().joinToString("; ").trim().ifBlank { null }

    if (merged != null && merged != lastCookie) {
      lastCookie = merged
    }

    if (hasRequiredBilibiliCookies(merged)) {
      status = "已获取登录 Cookie"
      onCookieCaptured(merged!!)
      onDismissRequest()
    }
  }

  DisposableEffect(Unit) {
    webView.webViewClient = object : WebViewClient() {
      override fun onPageFinished(view: WebView?, url: String?) {
        probeAndMaybeFinish()
      }
    }
    runCatching { cookieManager.setAcceptThirdPartyCookies(webView, true) }
    webView.loadUrl(BILIBILI_LOGIN_URL)
    onDispose {
      runCatching { webView.stopLoading() }
      runCatching { webView.destroy() }
    }
  }

  if (miuix) {
    top.yukonga.miuix.kmp.basic.Text(status, fontSize = 15.sp, color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary)
  } else {
    Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  AndroidView(
    factory = { webView },
    modifier = Modifier.fillMaxWidth().height(380.dp),
  )
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    if (miuix) {
      top.yukonga.miuix.kmp.basic.TextButton(text = "关闭", onClick = onDismissRequest)
      top.yukonga.miuix.kmp.basic.TextButton(text = "完成", onClick = { probeAndMaybeFinish() })
    } else {
      TextButton(onClick = onDismissRequest) { Text("关闭") }
      TextButton(onClick = { probeAndMaybeFinish() }) { Text("完成") }
    }
  }
  Spacer(Modifier.height(12.dp))
}

@Composable
private fun QrLoginBody(miuix: Boolean, state: AppState, onLoggedIn: () -> Unit) {
  var qrUrl by remember { mutableStateOf<String?>(null) }
  var status by remember { mutableStateOf("正在生成二维码…") }
  var error by remember { mutableStateOf<String?>(null) }
  var retryNonce by remember { mutableIntStateOf(0) }

  LaunchedEffect(retryNonce) {
    qrUrl = null
    error = null
    status = "正在生成二维码…"
    val code = state.api.generateBilibiliQrCode()
    if (code == null) {
      error = "二维码生成失败，请检查网络后重试"
      return@LaunchedEffect
    }
    qrUrl = code.url
    status = "请使用 B站 App 扫码登录"
    while (true) {
      delay(2000)
      val r = state.api.pollBilibiliQrCode(code.qrcodeKey) ?: continue
      when (r.status.name) {
        "Waiting" -> status = "等待扫码…"
        "Scanned" -> status = "已扫码，请在手机上确认"
        "Expired" -> { status = "二维码已过期，请重新打开"; break }
        "Confirmed" -> { status = "登录成功"; onLoggedIn(); break }
        "Failed" -> { status = "登录失败：${r.message ?: "未知错误"}"; break }
      }
    }
  }

  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    val url = qrUrl
    if (url != null) {
      val bmp = remember(url) {
        runCatching {
          val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 1)
          val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 420, 420, hints)
          val w = matrix.width
          val h = matrix.height
          val pixels = IntArray(w * h)
          for (y in 0 until h) for (x in 0 until w) {
            pixels[y * w + x] = if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
          }
          android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888)
        }.getOrNull()
      }
      if (bmp != null) {
        Image(bitmap = bmp.asImageBitmap(), contentDescription = "B站登录二维码", modifier = Modifier.size(220.dp))
      }
    }
    if (miuix) {
      top.yukonga.miuix.kmp.basic.Text(status, fontSize = 13.sp, color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary)
    } else {
      Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    error?.let {
      if (miuix) top.yukonga.miuix.kmp.basic.Text(it, fontSize = 12.sp, color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error)
      else Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    if (error != null || status.contains("过期") || status.contains("失败")) {
      if (miuix) top.yukonga.miuix.kmp.basic.TextButton(text = "重试", onClick = { retryNonce += 1 })
      else TextButton(onClick = { retryNonce += 1 }) { Text("重试") }
    }
  }
}
