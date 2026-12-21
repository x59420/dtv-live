package com.dtvg.glass

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Both styles are adaptive -- the pane is exactly as tall as the visible
// body's content, animated with each style's own motion spec. Content
// follows upstream dtv_mobile's 数据同步 page.

/**
 * 数据同步抽屉：顶部切换「导出共享 / 导入」，上游 dtv_mobile 的局域网同步。
 * Two styles, own sheet/tab/text/buttons each (Miuix: GlassBottomSheet +
 * GlassSegmentedTabRow; Material: ModalBottomSheet + PrimaryTabRow); only
 * the sync logic holder below is shared, never UI.
 */
@Composable
fun LanSyncSheet(
    state: AppState,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null,
    onDismissRequest: () -> Unit,
) {
    if (state.uiMode == UiModePref.Miuix) {
        MiuixLanSyncSheet(state, backdrop, onDismissRequest)
    } else {
        MaterialLanSyncSheet(state, onDismissRequest)
    }
}

// ---------------- shared sync logic (no UI) ----------------

private class LanSyncHolder(private val state: AppState) {
    var peers by mutableStateOf<List<LanSyncPeer>>(emptyList())
    var searching by mutableStateOf(false)
    var importing by mutableStateOf(false)
    var scanning by mutableStateOf(false)
    var importStatus by mutableStateOf<String?>(null)
    var importError by mutableStateOf<String?>(null)
    var shareInfo by mutableStateOf<LanSyncShareInfo?>(LanSyncShareServer.status())
    var shareBusy by mutableStateOf(false)
    var shareError by mutableStateOf<String?>(null)

    suspend fun searchDevices(context: android.content.Context) {
        if (searching) return
        searching = true
        importError = null
        importStatus = null
        runCatching { discoverLanSyncPeers(context) }
            .onSuccess { peers = it }
            .onFailure { importError = it.message ?: "局域网搜索失败" }
        searching = false
    }

    fun clearImport() {
        if (searching) return
        peers = emptyList()
        importStatus = null
        importError = null
    }

    suspend fun importFrom(target: String) {
        if (importing) return
        importing = true
        importError = null
        importStatus = null
        runCatching {
            val (baseUrl, token) = normalizeImportTarget(target)
            val data = fetchLanSyncPayload(baseUrl, token)
            state.mergeImportedSync(data.streamers, data.keywords)
        }.onSuccess { (addedFollows, addedKeywords) ->
            importStatus = "导入成功：新增关注 $addedFollows，新增屏蔽词 $addedKeywords（重复的已跳过）"
        }.onFailure {
            importError = it.message ?: "导入失败，确认对方已开始共享且在同一局域网"
        }
        importing = false
    }

    /** Decode a photo of the upstream share QR code; returns its text. */
    suspend fun scanQrFile(file: File): String? {
        scanning = true
        importError = null
        importStatus = null
        val text = withContext(Dispatchers.IO) { decodeQrText(file) }
        scanning = false
        if (text.isNullOrBlank()) {
            importError = "没扫到二维码，把二维码对准画面再试一次"
            return null
        }
        return text
    }

    fun scanLaunchFailed() {
        scanning = false
        importError = "打不开系统相机，确认相机可用后重试"
    }

    suspend fun toggleShare(context: android.content.Context) {
        if (shareBusy) return
        shareBusy = true
        shareError = null
        if (shareInfo != null) {
            LanSyncShareServer.stop()
            shareInfo = null
        } else {
            runCatching { LanSyncShareServer.start(context, buildLanSyncPayload(state)) }
                .onSuccess { shareInfo = it }
                .onFailure { shareError = it.message ?: "开始共享失败" }
        }
        shareBusy = false
    }

    fun refreshShareStatus() {
        if (shareBusy) return
        shareInfo = LanSyncShareServer.status()
        shareError = null
    }
}

@Composable
private fun rememberLanSyncHolder(state: AppState): LanSyncHolder =
    remember(state) { LanSyncHolder(state) }

/**
 * 扫码导入 via the system camera: TakePicture delegates to the camera app
 * (no CAMERA permission, no camera library), the full-size photo lands in
 * cache through FileProvider and the already-packaged ZXing core decodes
 * the upstream share QR code from it.
 */
@Composable
private fun rememberLanSyncQrScanner(
    holder: LanSyncHolder,
    onScanned: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photoFile by remember { mutableStateOf<File?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = photoFile
        photoFile = null
        if (!success || file == null) {
            file?.delete()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val text = holder.scanQrFile(file)
            file.delete()
            if (text != null) onScanned(text)
        }
    }
    return {
        if (!holder.scanning && !holder.importing) {
            runCatching {
                val dir = File(context.cacheDir, "lan-sync-scan").apply { mkdirs() }
                val file = File(dir, "qr-${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(
                    context,
                    context.packageName + ".fileprovider",
                    file,
                )
                photoFile = file
                launcher.launch(uri)
            }.onFailure {
                photoFile?.delete()
                photoFile = null
                holder.scanLaunchFailed()
            }
        }
    }
}

/** ZXing-core QR decode of a camera photo, trying rotations and inversion. */
private fun decodeQrText(file: File): String? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
    val bitmap = BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null
    try {
        val orientations = ArrayList<Bitmap>()
        orientations.add(bitmap)
        for (degrees in intArrayOf(90, 180, 270)) {
            val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
            runCatching {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }.getOrNull()?.let { orientations.add(it) }
        }
        try {
            for (image in orientations) {
                decodeQrBitmap(image)?.let { return it }
            }
            return null
        } finally {
            orientations.forEach { if (it !== bitmap) it.recycle() }
        }
    } finally {
        bitmap.recycle()
    }
}

private fun decodeQrBitmap(bitmap: Bitmap): String? {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val source = com.google.zxing.RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
    val hints = mapOf(
        com.google.zxing.DecodeHintType.POSSIBLE_FORMATS to
            listOf(com.google.zxing.BarcodeFormat.QR_CODE),
        com.google.zxing.DecodeHintType.TRY_HARDER to true,
    )
    val reader = com.google.zxing.MultiFormatReader().apply { setHints(hints) }
    val candidates = listOf(
        com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source)),
        com.google.zxing.BinaryBitmap(com.google.zxing.common.GlobalHistogramBinarizer(source)),
        com.google.zxing.BinaryBitmap(
            com.google.zxing.common.HybridBinarizer(
                com.google.zxing.InvertedLuminanceSource(source),
            ),
        ),
    )
    for (candidate in candidates) {
        val text = runCatching { reader.decodeWithState(candidate).text }.getOrNull()
        if (!text.isNullOrBlank()) return text.trim()
        reader.reset()
    }
    return null
}

// ---------------- Miuix ----------------

@Composable
private fun MiuixLanSyncSheet(
    state: AppState,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
    onDismissRequest: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var importVisited by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val holder = rememberLanSyncHolder(state)
    val tabBackdrop = backdrop ?: top.yukonga.miuix.kmp.blur.rememberLayerBackdrop()
    top.yukonga.miuix.kmp.glass.GlassBottomSheet(
        show = true,
        onDismissRequest = onDismissRequest,
        backdrop = backdrop,
        title = "数据同步",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow(
                tabs = listOf("导出共享", "导入"),
                selectedIndex = tab,
                onSelect = {
                    if (it != tab) focusManager.clearFocus()
                    if (it == 1) importVisited = true
                    tab = it
                },
                backdrop = tabBackdrop,
                surfaceAlpha = if (backdrop != null) 1f else 0f,
                modifier = Modifier.fillMaxWidth(),
            )
            // Adaptive height: the pane area is exactly as tall as the
            // visible body's own content, animateContentSize with
            // GlassMotion moves the sheet smoothly between tabs. The
            // visited import body stays composed (measured, but it does
            // not size the area while hidden) so its input and results
            // survive a switch away and back.
            Layout(
                content = {
                    MiuixSyncPane(visible = tab == 0) {
                        MiuixSyncExportBody(holder)
                    }
                    if (importVisited) {
                        MiuixSyncPane(visible = tab == 1) {
                            MiuixSyncImportBody(holder)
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

@Composable
private fun MiuixSyncPane(visible: Boolean, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) {
            top.yukonga.miuix.kmp.glass.GlassMotion.fadeIn()
        } else {
            top.yukonga.miuix.kmp.glass.GlassMotion.fadeOut()
        },
        label = "miuixSyncPaneAlpha",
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
private fun MiuixSyncExportBody(holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = holder.shareInfo
    val shareUrl = info?.lanHost?.let { info.shareUrl(it) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                "一键导出（局域网共享）",
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.headline1,
                maxLines = 1,
            )
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                "开启后，桌面端或其他设备可通过局域网导入（增量导入，重复跳过）。",
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                when {
                    holder.shareError != null -> "状态：未共享\n${holder.shareError}"
                    info == null -> "状态：未共享"
                    shareUrl != null -> "状态：共享中 $shareUrl"
                    else -> "状态：共享中（没找到局域网地址，确认已连接 Wi-Fi）"
                },
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                color = if (holder.shareError != null) {
                    top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error
                } else {
                    top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                maxLines = 2,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.basic.TextButton(
                text = when {
                    holder.shareBusy -> "处理中…"
                    info != null -> "结束共享"
                    else -> "开始共享"
                },
                onClick = { scope.launch { holder.toggleShare(context) } },
                enabled = !holder.shareBusy,
                colors = if (info == null) {
                    top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary()
                } else {
                    top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColors()
                },
            )
            top.yukonga.miuix.kmp.basic.TextButton(
                text = "刷新状态",
                onClick = { holder.refreshShareStatus() },
                enabled = !holder.shareBusy,
            )
        }
    }
}

@Composable
private fun MiuixSyncImportBody(holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val targetField = remember { TextFieldState("") }
    val scanQr = rememberLanSyncQrScanner(holder) { text ->
        targetField.setTextAndPlaceCursorAtEnd(text)
        scope.launch { holder.importFrom(text) }
    }
    val busy = holder.searching || holder.importing || holder.scanning
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                "一键导入（局域网发现）",
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.headline1,
                maxLines = 1,
            )
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                "扫描同一局域网内正在共享的数据源（mDNS）。如果扫描不到，请使用下方手动导入。",
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.basic.TextButton(
                text = if (holder.searching) "搜索中…" else "搜索设备",
                onClick = { scope.launch { holder.searchDevices(context) } },
                enabled = !busy,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary(),
            )
            top.yukonga.miuix.kmp.basic.TextButton(
                text = "清空",
                onClick = {
                    holder.clearImport()
                    targetField.setTextAndPlaceCursorAtEnd("")
                },
                enabled = !holder.searching,
            )
        }
        // Status text keeps one row; the device list grows with the
        // peers found, capped at three rows and scrolling inside past
        // that, so the sheet height follows the content.
        val statusHeightDp = if (
            holder.importError == null && holder.importStatus == null &&
            !holder.searching && !holder.scanning && !holder.importing &&
            holder.peers.isNotEmpty()
        ) {
            minOf(holder.peers.size, 3) * 48
        } else {
            48
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(statusHeightDp.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val message = holder.importError ?: holder.importStatus
            when {
                message != null -> top.yukonga.miuix.kmp.basic.Text(
                    message,
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = if (holder.importError != null) {
                        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error
                    } else {
                        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    maxLines = 2,
                )
                holder.searching -> top.yukonga.miuix.kmp.basic.Text(
                    "正在搜索同一局域网里共享的设备…",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                holder.scanning -> top.yukonga.miuix.kmp.basic.Text(
                    "正在识别二维码…",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                holder.importing -> top.yukonga.miuix.kmp.basic.Text(
                    "正在导入…",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                holder.peers.isEmpty() -> top.yukonga.miuix.kmp.basic.Text(
                    "未发现共享端。",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                else -> Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    holder.peers.forEach { peer ->
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                top.yukonga.miuix.kmp.basic.Text(
                                    peer.name,
                                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body1,
                                    maxLines = 1,
                                )
                                top.yukonga.miuix.kmp.basic.Text(
                                    "${peer.host}:${peer.port}",
                                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                )
                            }
                            top.yukonga.miuix.kmp.basic.TextButton(
                                text = "导入",
                                onClick = {
                                    scope.launch {
                                        holder.importFrom(
                                            peer.baseUrl + LAN_SYNC_HTTP_PATH +
                                                "?token=" + (peer.token ?: LAN_SYNC_DEFAULT_TOKEN),
                                        )
                                    }
                                },
                                enabled = !busy,
                            )
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                "手动导入",
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.headline1,
                maxLines = 1,
            )
        }
        top.yukonga.miuix.kmp.glass.GlassTextField(
            state = targetField,
            label = "共享端 IP",
            modifier = Modifier.fillMaxWidth().height(56.dp),
            lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.basic.TextButton(
                text = if (holder.scanning) "识别中…" else "扫码导入",
                onClick = { scanQr() },
                enabled = !holder.importing && !holder.scanning,
            )
            top.yukonga.miuix.kmp.basic.TextButton(
                text = if (holder.importing) "导入中…" else "导入",
                onClick = { scope.launch { holder.importFrom(targetField.text.toString()) } },
                enabled = targetField.text.toString().isNotBlank() &&
                    !holder.importing && !holder.scanning,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

// ---------------- Material ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialLanSyncSheet(state: AppState, onDismissRequest: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var importVisited by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val holder = rememberLanSyncHolder(state)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    MaterialSheetDismissOnCollapse(sheetState, onDismissRequest)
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
                "数据同步",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            PrimaryTabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                listOf("导出共享", "导入").forEachIndexed { index, label ->
                    Tab(
                        selected = tab == index,
                        onClick = {
                            if (index != tab) focusManager.clearFocus()
                            if (index == 1) importVisited = true
                            tab = index
                        },
                        selectedContentColor = MaterialTheme.colorScheme.onSurface,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = { Text(label, style = MaterialTheme.typography.titleSmall) },
                    )
                }
            }
            // Adaptive height: the pane area is exactly as tall as the
            // visible body's own content, animateContentSize with the
            // Material expressive spatial spec moves the sheet smoothly
            // between tabs. The visited import body stays composed
            // (measured, but it does not size the area while hidden) so
            // its input and results survive a switch away and back.
            Layout(
                content = {
                    MaterialSyncPane(visible = tab == 0) {
                        MaterialSyncExportBody(holder)
                    }
                    if (importVisited) {
                        MaterialSyncPane(visible = tab == 1) {
                            MaterialSyncImportBody(holder)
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

@Composable
private fun MaterialSyncPane(visible: Boolean, content: @Composable () -> Unit) {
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

@Composable
private fun MaterialSyncExportBody(holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = holder.shareInfo
    val shareUrl = info?.lanHost?.let { info.shareUrl(it) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                "一键导出（局域网共享）",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                "开启后，桌面端或其他设备可通过局域网导入（增量导入，重复跳过）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                when {
                    holder.shareError != null -> "状态：未共享\n${holder.shareError}"
                    info == null -> "状态：未共享"
                    shareUrl != null -> "状态：共享中 $shareUrl"
                    else -> "状态：共享中（没找到局域网地址，确认已连接 Wi-Fi）"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (holder.shareError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (info != null) {
                OutlinedButton(
                    onClick = { scope.launch { holder.toggleShare(context) } },
                    enabled = !holder.shareBusy,
                ) { Text(if (holder.shareBusy) "处理中…" else "结束共享") }
            } else {
                Button(
                    onClick = { scope.launch { holder.toggleShare(context) } },
                    enabled = !holder.shareBusy,
                ) { Text(if (holder.shareBusy) "处理中…" else "开始共享") }
            }
            OutlinedButton(
                onClick = { holder.refreshShareStatus() },
                enabled = !holder.shareBusy,
            ) { Text("刷新状态") }
        }
    }
}

@Composable
private fun MaterialSyncImportBody(holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf("") }
    val scanQr = rememberLanSyncQrScanner(holder) { text ->
        target = text
        scope.launch { holder.importFrom(text) }
    }
    val busy = holder.searching || holder.importing || holder.scanning
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                "一键导入（局域网发现）",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                "扫描同一局域网内正在共享的数据源（mDNS）。如果扫描不到，请使用下方手动导入。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { scope.launch { holder.searchDevices(context) } },
                enabled = !busy,
            ) {
                Text(if (holder.searching) "搜索中…" else "搜索设备")
            }
            OutlinedButton(
                onClick = {
                    holder.clearImport()
                    target = ""
                },
                enabled = !holder.searching,
            ) { Text("清空") }
        }
        // Status text keeps one row; the device list grows with the
        // peers found, capped at three rows and scrolling inside past
        // that, so the sheet height follows the content.
        val statusHeightDp = if (
            holder.importError == null && holder.importStatus == null &&
            !holder.searching && !holder.scanning && !holder.importing &&
            holder.peers.isNotEmpty()
        ) {
            minOf(holder.peers.size, 3) * 48
        } else {
            48
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(statusHeightDp.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val message = holder.importError ?: holder.importStatus
            when {
                message != null -> Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (holder.importError != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                )
                holder.searching -> Text(
                    "正在搜索同一局域网里共享的设备…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                holder.scanning -> Text(
                    "正在识别二维码…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                holder.importing -> Text(
                    "正在导入…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                holder.peers.isEmpty() -> Text(
                    "未发现共享端。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    holder.peers.forEach { peer ->
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                Text(
                                    "${peer.host}:${peer.port}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        holder.importFrom(
                                            peer.baseUrl + LAN_SYNC_HTTP_PATH +
                                                "?token=" + (peer.token ?: LAN_SYNC_DEFAULT_TOKEN),
                                        )
                                    }
                                },
                                enabled = !busy,
                            ) { Text("导入") }
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                "手动导入",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        OutlinedTextField(
            value = target,
            onValueChange = { target = it },
            label = { Text("共享端 IP") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { scanQr() },
                enabled = !holder.importing && !holder.scanning,
            ) { Text(if (holder.scanning) "识别中…" else "扫码导入") }
            Button(
                onClick = { scope.launch { holder.importFrom(target) } },
                enabled = target.isNotBlank() && !holder.importing && !holder.scanning,
            ) {
                Text(if (holder.importing) "导入中…" else "导入")
            }
        }
    }
}
