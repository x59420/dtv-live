package com.dtvg.glass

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 斗鱼登录抽屉：只有扫码登录一种方式（桌面上游同款）。
 * Each style gets its own sheet/text/buttons (Miuix GlassBottomSheet,
 * Material ModalBottomSheet); only the login logic holder is shared.
 * Height adapts to the QR content, same as the Bilibili QR pane.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DouyuLoginSheet(
  state: AppState,
  backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null,
  onDismissRequest: () -> Unit,
  onLoggedIn: () -> Unit,
) {
  if (state.uiMode == UiModePref.Miuix) {
    top.yukonga.miuix.kmp.glass.GlassBottomSheet(
      show = true,
      onDismissRequest = onDismissRequest,
      backdrop = backdrop,
      title = "斗鱼登录",
    ) {
      Column(
        modifier = Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
      ) {
        MiuixDouyuQrBody(state, onLoggedIn)
      }
    }
  } else {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
      onDismissRequest = onDismissRequest,
      sheetState = sheetState,
      contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
      Column(
        modifier = Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
          .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          "斗鱼登录",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        MaterialDouyuQrBody(state, onLoggedIn)
      }
    }
  }
}

// ---------------- shared login logic (no UI) ----------------

private class DouyuQrHolder {
  var qrUrl by mutableStateOf<String?>(null)
  var status by mutableStateOf("正在生成二维码…")
  var error by mutableStateOf<String?>(null)
  var retryNonce by mutableIntStateOf(0)
}

@Composable
private fun rememberDouyuQrLogin(state: AppState, onLoggedIn: () -> Unit): DouyuQrHolder {
  val holder = remember { DouyuQrHolder() }
  LaunchedEffect(holder.retryNonce) {
    holder.qrUrl = null
    holder.error = null
    holder.status = "正在生成二维码…"
    val code = state.api.generateDouyuQrCode()
    if (code == null) {
      holder.error = "二维码生成失败，请检查网络后重试"
      return@LaunchedEffect
    }
    holder.qrUrl = code.url
    holder.status = "请使用斗鱼 App 扫码登录"
    while (true) {
      delay(2000)
      val r = state.api.pollDouyuQrCode(code.code) ?: continue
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
private fun douyuQrBitmap(url: String) = remember(url) {
  runCatching {
    val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 1)
    val matrix = com.google.zxing.qrcode.QRCodeWriter()
      .encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 420, 420, hints)
    val pixels = IntArray(matrix.width * matrix.height)
    for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
      pixels[y * matrix.width + x] =
        if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    android.graphics.Bitmap.createBitmap(
      pixels, matrix.width, matrix.height, android.graphics.Bitmap.Config.ARGB_8888,
    )
  }.getOrNull()
}

// ---------------- Miuix body ----------------

@Composable
private fun MiuixDouyuQrBody(state: AppState, onLoggedIn: () -> Unit) {
  val holder = rememberDouyuQrLogin(state, onLoggedIn)
  val showRetry = holder.error != null ||
    holder.status.contains("过期") || holder.status.contains("失败")
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
      holder.qrUrl?.let { url ->
        douyuQrBitmap(url)?.let { bmp ->
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "斗鱼登录二维码",
            modifier = Modifier.size(220.dp),
          )
        }
      }
    }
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
        top.yukonga.miuix.kmp.basic.TextButton(
          text = "重试",
          onClick = { holder.retryNonce += 1 },
        )
      }
    }
  }
}

// ---------------- Material body ----------------

@Composable
private fun MaterialDouyuQrBody(state: AppState, onLoggedIn: () -> Unit) {
  val holder = rememberDouyuQrLogin(state, onLoggedIn)
  val showRetry = holder.error != null ||
    holder.status.contains("过期") || holder.status.contains("失败")
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
      holder.qrUrl?.let { url ->
        douyuQrBitmap(url)?.let { bmp ->
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "斗鱼登录二维码",
            modifier = Modifier.size(220.dp),
          )
        }
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth().height(40.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        holder.error ?: holder.status,
        style = MaterialTheme.typography.bodySmall,
        color = if (showRetry) {
          MaterialTheme.colorScheme.error
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f),
      )
      if (showRetry) {
        TextButton(onClick = { holder.retryNonce += 1 }) { Text("重试") }
      }
    }
  }
}
