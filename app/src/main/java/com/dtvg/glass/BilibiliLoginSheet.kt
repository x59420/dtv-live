package com.dtvg.glass

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
 * The two interface styles each get their own sheet, tab row, text and buttons
 * (Miuix: GlassBottomSheet + GlassSegmentedTabRow; Material: ModalBottomSheet +
 * PrimaryTabRow); only the login logic holders below are shared, never UI.
 *
 * Keyboard: the Miuix sheet applies its own official IME insets and the
 * content adds navigation-bar padding only; the Material sheet keeps its
 * content-side ime ∪ navigationBars insets. Either way IME padding is
 * applied exactly once, never double-counted.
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
  if (state.uiMode == UiModePref.Miuix) {
    MiuixBilibiliLoginSheet(backdrop, onDismissRequest, onLoggedIn, onCookieCaptured, state)
  } else {
    MaterialBilibiliLoginSheet(onDismissRequest, onLoggedIn, onCookieCaptured, state)
  }
}

@Composable
private fun MiuixBilibiliLoginSheet(
  backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
  onDismissRequest: () -> Unit,
  onLoggedIn: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
  state: AppState,
) {
  var tab by remember { mutableIntStateOf(0) }
  var qrVisited by remember { mutableStateOf(false) }
  val focusManager = LocalFocusManager.current
  // KernelSU GlassSegmentedTabRow usage: the page backdrop when there is one,
  // otherwise an empty LayerBackdrop with surfaceAlpha 0 so the track wears
  // its opaque resting colour instead of sampling nothing (the old basic
  // TabRow track was the black-edged bar).
  val tabBackdrop = backdrop ?: top.yukonga.miuix.kmp.blur.rememberLayerBackdrop()
  top.yukonga.miuix.kmp.glass.GlassBottomSheet(
    show = true,
    onDismissRequest = onDismissRequest,
    backdrop = backdrop,
    title = "B站登录",
  ) {
    Column(
      modifier = Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        // GlassBottomSheet insideMargin is 12dp; +12 here = 24dp sheet margin.
        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow(
        tabs = listOf("网页登录", "扫码登录"),
        selectedIndex = tab,
        onSelect = {
          if (it != tab) focusManager.clearFocus()
          if (it == 1) qrVisited = true
          tab = it
        },
        backdrop = tabBackdrop,
        surfaceAlpha = if (backdrop != null) 1f else 0f,
        modifier = Modifier.fillMaxWidth(),
      )
      // Adaptive height: the pane area is exactly as tall as the visible
      // body's own content (web taller, QR shorter), and animateContentSize
      // with GlassMotion moves the sheet smoothly between the two instead
      // of jumping in one frame. Both visited bodies stay composed (the
      // hidden one is measured but does not size the area), so returning
      // to a method neither reloads the WebView nor regenerates the QR
      // code -- together those were the visible flash on every switch.
      Layout(
        content = {
          MiuixLoginPane(visible = tab == 0) {
            MiuixWebLoginBody(onDismissRequest, onCookieCaptured)
          }
          if (qrVisited) {
            MiuixLoginPane(visible = tab == 1) {
              MiuixQrLoginBody(state, onLoggedIn)
            }
          }
        },
        modifier = Modifier.fillMaxWidth()
          .animateContentSize(top.yukonga.miuix.kmp.glass.GlassMotion.default())
          .clipToBounds(),
      ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val visible = placeables[tab.coerceAtMost(placeables.lastIndex)]
        layout(visible.width, visible.height) {
          placeables.forEach { it.placeRelative(0, 0) }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialBilibiliLoginSheet(
  onDismissRequest: () -> Unit,
  onLoggedIn: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
  state: AppState,
) {
  var tab by remember { mutableIntStateOf(0) }
  var qrVisited by remember { mutableStateOf(false) }
  val focusManager = LocalFocusManager.current
  val loginSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
  MaterialSheetDismissOnCollapse(loginSheetState, onDismissRequest)
  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    sheetState = loginSheetState,
    // Default ModalBottomSheet container (surfaceContainerLow per M3 spec);
    // the tab row below uses the same colour so it sits flush in the sheet.
    // Insets are applied on the content below, not by the sheet.
    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
        .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        "B站登录",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      // KernelSU ExpressiveTabRow norm: PrimaryTabRow on the sheet container,
      // titleSmall labels, onSurface / onSurfaceVariant content colours.
      PrimaryTabRow(
        selectedTabIndex = tab,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ) {
        listOf("网页登录", "扫码登录").forEachIndexed { index, label ->
          Tab(
            selected = tab == index,
            onClick = {
              if (index != tab) focusManager.clearFocus()
              if (index == 1) qrVisited = true
              tab = index
            },
            selectedContentColor = MaterialTheme.colorScheme.onSurface,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text(label, style = MaterialTheme.typography.titleSmall) },
          )
        }
      }
      // Adaptive height: the pane area is exactly as tall as the visible
      // body's own content (web taller, QR shorter), and animateContentSize
      // with the Material expressive spatial spec moves the sheet smoothly
      // between the two. Visited bodies stay composed (no crossfade -- the
      // visible body swaps at once; the hidden one is measured but does
      // not size the area) so the height animation never reveals a blank,
      // reloaded WebView or a regenerated QR code.
      Layout(
        content = {
          MaterialLoginPane(visible = tab == 0) {
            MaterialWebLoginBody(onDismissRequest, onCookieCaptured)
          }
          if (qrVisited) {
            MaterialLoginPane(visible = tab == 1) {
              MaterialQrLoginBody(state, onLoggedIn)
            }
          }
        },
        modifier = Modifier.fillMaxWidth()
          .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
          .clipToBounds(),
      ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val visible = placeables[tab.coerceAtMost(placeables.lastIndex)]
        layout(visible.width, visible.height) {
          placeables.forEach { it.placeRelative(0, 0) }
        }
      }
    }
  }
}

// ---------------- shared login logic (no UI) ----------------

private class WebLoginHolder(
  val webView: WebView,
  private val cookieManager: CookieManager,
  private val onDismissRequest: () -> Unit,
  private val onCookieCaptured: (cookieHeader: String) -> Unit,
) {
  var status by mutableStateOf("请在网页登录 B站 账号")
  private var lastCookie: String? = null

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
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun rememberWebLogin(
  onDismissRequest: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
): WebLoginHolder {
  val context = LocalContext.current
  val holder = remember(context) {
    val cookieManager = CookieManager.getInstance().apply { setAcceptCookie(true) }
    val webView = WebView(context).apply {
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      settings.userAgentString = settings.userAgentString + " DTV-Mobile"
    }
    WebLoginHolder(webView, cookieManager, onDismissRequest, onCookieCaptured)
  }

  DisposableEffect(holder) {
    holder.webView.webViewClient = object : WebViewClient() {
      override fun onPageFinished(view: WebView?, url: String?) {
        holder.probeAndMaybeFinish()
      }
    }
    runCatching {
      CookieManager.getInstance().setAcceptThirdPartyCookies(holder.webView, true)
    }
    holder.webView.loadUrl(BILIBILI_LOGIN_URL)
    onDispose {
      runCatching { holder.webView.stopLoading() }
      runCatching { holder.webView.destroy() }
    }
  }
  return holder
}

private class QrLoginHolder {
  var qrUrl by mutableStateOf<String?>(null)
  var status by mutableStateOf("正在生成二维码…")
  var error by mutableStateOf<String?>(null)
  var retryNonce by mutableIntStateOf(0)
}

@Composable
private fun rememberQrLogin(state: AppState, onLoggedIn: () -> Unit): QrLoginHolder {
  val holder = remember { QrLoginHolder() }
  LaunchedEffect(holder.retryNonce) {
    holder.qrUrl = null
    holder.error = null
    holder.status = "正在生成二维码…"
    val code = state.api.generateBilibiliQrCode()
    if (code == null) {
      holder.error = "二维码生成失败，请检查网络后重试"
      return@LaunchedEffect
    }
    holder.qrUrl = code.url
    holder.status = "请使用 B站 App 扫码登录"
    while (true) {
      delay(2000)
      val r = state.api.pollBilibiliQrCode(code.qrcodeKey) ?: continue
      when (r.status.name) {
        "Waiting" -> holder.status = "等待扫码…"
        "Scanned" -> holder.status = "已扫码，请在手机上确认"
        "Expired" -> { holder.status = "二维码已过期，请重新打开"; break }
        "Confirmed" -> { holder.status = "登录成功"; onLoggedIn(); break }
        "Failed" -> { holder.status = "登录失败：${r.message ?: "未知错误"}"; break }
      }
    }
  }
  return holder
}

@Composable
private fun qrBitmap(url: String) = remember(url) {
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

// ---------------- Miuix bodies ----------------

/**
 * One retained login body in the Miuix sheet. Fades with GlassMotion while
 * staying composed, so the WebView page and the QR code survive a switch
 * away and back. The hidden pane is removed from semantics and swallows
 * touches instead of letting them reach the invisible body underneath.
 */
@Composable
private fun MiuixLoginPane(visible: Boolean, content: @Composable () -> Unit) {
  val alpha by animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = if (visible) {
      top.yukonga.miuix.kmp.glass.GlassMotion.fadeIn()
    } else {
      top.yukonga.miuix.kmp.glass.GlassMotion.fadeOut()
    },
    label = "miuixLoginPaneAlpha",
  )
  Box(
    modifier = Modifier.fillMaxWidth()
      .zIndex(if (visible) 1f else 0f)
      .graphicsLayer { this.alpha = alpha }
      .then(if (visible) Modifier else Modifier.clearAndSetSemantics {}),
  ) {
    content()
    if (!visible) {
      Box(
        modifier = Modifier.matchParentSize().pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent().changes.forEach { it.consume() }
            }
          }
        },
      )
    }
  }
}

@Composable
private fun MiuixWebLoginBody(
  onDismissRequest: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
) {
  val holder = rememberWebLogin(onDismissRequest, onCookieCaptured)
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.CenterStart) {
      top.yukonga.miuix.kmp.basic.Text(
        holder.status,
        style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
        color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
      )
    }
    AndroidView(
      factory = { holder.webView },
      // 380dp WebView viewport; the sheet height adapts to the content.
      modifier = Modifier.fillMaxWidth().height(380.dp),
    )
    Row(
      modifier = Modifier.fillMaxWidth().height(48.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      top.yukonga.miuix.kmp.basic.TextButton(text = "关闭", onClick = onDismissRequest)
      top.yukonga.miuix.kmp.basic.TextButton(text = "完成", onClick = { holder.probeAndMaybeFinish() })
    }
  }
}

@Composable
private fun MiuixQrLoginBody(state: AppState, onLoggedIn: () -> Unit) {
  val holder = rememberQrLogin(state, onLoggedIn)
  val showRetry = holder.error != null || holder.status.contains("过期") || holder.status.contains("失败")
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Reserve the QR area while the code is being generated so the status
    // text does not jump when the image arrives.
    Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
      holder.qrUrl?.let { url ->
        qrBitmap(url)?.let { bmp ->
          Image(bitmap = bmp.asImageBitmap(), contentDescription = "B站登录二维码", modifier = Modifier.size(220.dp))
        }
      }
    }
    // Status, error and retry share one 40dp row: the pane stays tight
    // under the code in the normal waiting state, and a failure appearing
    // in the same row never grows the adaptive QR pane.
    Row(
      modifier = Modifier.fillMaxWidth().height(40.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      top.yukonga.miuix.kmp.basic.Text(
        holder.error ?: holder.status,
        style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
        color = if (showRetry) {
          top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error
        } else {
          top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f),
      )
      if (showRetry) {
        top.yukonga.miuix.kmp.basic.TextButton(text = "重试", onClick = { holder.retryNonce += 1 })
      }
    }
  }
}

/**
 * One retained Material login body at its own content height. Unlike
 * the Miuix pane there is no fade: the visible body swaps immediately
 * while the pane height animates, and the hidden body is removed from
 * semantics and swallows touches.
 */
@Composable
private fun MaterialLoginPane(visible: Boolean, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.fillMaxWidth()
      .zIndex(if (visible) 1f else 0f)
      .graphicsLayer { alpha = if (visible) 1f else 0f }
      .then(if (visible) Modifier else Modifier.clearAndSetSemantics {}),
  ) {
    content()
    if (!visible) {
      Box(
        modifier = Modifier.matchParentSize().pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent().changes.forEach { it.consume() }
            }
          }
        },
      )
    }
  }
}

// ---------------- Material bodies ----------------

@Composable
private fun MaterialWebLoginBody(
  onDismissRequest: () -> Unit,
  onCookieCaptured: (cookieHeader: String) -> Unit,
) {
  val holder = rememberWebLogin(onDismissRequest, onCookieCaptured)
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.CenterStart) {
      Text(
        holder.status,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    AndroidView(
      factory = { holder.webView },
      modifier = Modifier.fillMaxWidth().height(380.dp),
    )
    Row(
      modifier = Modifier.fillMaxWidth().height(48.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(onClick = onDismissRequest) { Text("关闭") }
      TextButton(onClick = { holder.probeAndMaybeFinish() }) { Text("完成") }
    }
  }
}

@Composable
private fun MaterialQrLoginBody(state: AppState, onLoggedIn: () -> Unit) {
  val holder = rememberQrLogin(state, onLoggedIn)
  val showRetry = holder.error != null || holder.status.contains("过期") || holder.status.contains("失败")
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Reserve the QR area while the code is being generated so the
    // status text does not jump when the image arrives.
    Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
      holder.qrUrl?.let { url ->
        qrBitmap(url)?.let { bmp ->
          Image(bitmap = bmp.asImageBitmap(), contentDescription = "B站登录二维码", modifier = Modifier.size(220.dp))
        }
      }
    }
    // Status, error and retry share one 40dp row: no empty reserved
    // row under the status, and a failure never grows the adaptive pane.
    Row(
      modifier = Modifier.fillMaxWidth().height(40.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        holder.error ?: holder.status,
        style = MaterialTheme.typography.bodySmall,
        color = if (showRetry) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f),
      )
      if (showRetry) {
        TextButton(onClick = { holder.retryNonce += 1 }) { Text("重试") }
      }
    }
  }
}
