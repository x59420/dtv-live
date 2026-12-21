package com.dtvg.glass

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

// Fixed content heights per tab, same arithmetic in both styles (each
// style animates between them with its own motion spec), like the Bilibili
// login sheet:
// import = 40 explain + 12 + 48 search row + 12 + 132 device list + 12 +
//          56 manual input + 12 + 48 actions + 12 + 40 status = 424dp.
// share  = 40 explain + 12 + 180 QR + 12 + 40 address/status + 12 +
//          48 actions = 344dp.
// The device list and QR areas are reserved at full size in every state
// (empty, searching, not sharing yet), so nothing jumps while switching.
private const val SYNC_IMPORT_HEIGHT_DP = 424f
private const val SYNC_SHARE_HEIGHT_DP = 344f

/**
 * 导入/共享抽屉：顶部切换「导入 / 共享」，上游 dtv_mobile 的局域网同步。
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
    var importStatus by mutableStateOf<String?>(null)
    var importError by mutableStateOf<String?>(null)
    var shareInfo by mutableStateOf<LanSyncShareInfo?>(LanSyncShareServer.status())
    var shareBusy by mutableStateOf(false)
    var shareError by mutableStateOf<String?>(null)

    suspend fun searchDevices(context: android.content.Context) {
        if (searching) return
        searching = true
        importError = null
        runCatching { discoverLanSyncPeers(context) }
            .onSuccess { peers = it }
            .onFailure { importError = it.message ?: "局域网搜索失败" }
        searching = false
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
}

@Composable
private fun rememberLanSyncHolder(state: AppState): LanSyncHolder =
    remember(state) { LanSyncHolder(state) }

private fun syncQrBitmap(url: String): Bitmap? = runCatching {
    val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 1)
    val matrix = com.google.zxing.qrcode.QRCodeWriter()
        .encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 420, 420, hints)
    val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    for (x in 0 until matrix.width) {
        for (y in 0 until matrix.height) {
            bitmap.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
        }
    }
    bitmap
}.getOrNull()

// ---------------- Miuix ----------------

@Composable
private fun MiuixLanSyncSheet(
    state: AppState,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
    onDismissRequest: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var shareVisited by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val holder = rememberLanSyncHolder(state)
    val tabBackdrop = backdrop ?: top.yukonga.miuix.kmp.blur.rememberLayerBackdrop()
    top.yukonga.miuix.kmp.glass.GlassBottomSheet(
        show = true,
        onDismissRequest = onDismissRequest,
        backdrop = backdrop,
        title = "导入 / 共享",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow(
                tabs = listOf("导入", "共享"),
                selectedIndex = tab,
                onSelect = {
                    if (it != tab) focusManager.clearFocus()
                    if (it == 1) shareVisited = true
                    tab = it
                },
                backdrop = tabBackdrop,
                surfaceAlpha = if (backdrop != null) 1f else 0f,
                modifier = Modifier.fillMaxWidth(),
            )
            val paneHeightDp by animateFloatAsState(
                targetValue = if (tab == 0) SYNC_IMPORT_HEIGHT_DP else SYNC_SHARE_HEIGHT_DP,
                animationSpec = top.yukonga.miuix.kmp.glass.GlassMotion.default(),
                label = "miuixSyncPaneHeight",
            )
            Box(
                modifier = Modifier.fillMaxWidth().height(paneHeightDp.dp).clipToBounds(),
            ) {
                MiuixSyncPane(visible = tab == 0, heightDp = SYNC_IMPORT_HEIGHT_DP) {
                    MiuixSyncImportBody(state, holder)
                }
                if (shareVisited) {
                    MiuixSyncPane(visible = tab == 1, heightDp = SYNC_SHARE_HEIGHT_DP) {
                        MiuixSyncShareBody(state, holder)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixSyncPane(visible: Boolean, heightDp: Float, content: @Composable () -> Unit) {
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
        modifier = Modifier.fillMaxWidth().height(heightDp.dp)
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
private fun MiuixSyncImportBody(state: AppState, holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val targetField = remember { TextFieldState("") }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                "从同一局域网的桌面端或另一台手机导入关注和弹幕屏蔽词，重复的自动跳过，不会删掉现有的。",
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.basic.TextButton(
                text = if (holder.searching) "搜索中…" else "搜索设备",
                onClick = { scope.launch { holder.searchDevices(context) } },
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(132.dp)) {
            if (holder.peers.isEmpty()) {
                top.yukonga.miuix.kmp.basic.Text(
                    if (holder.searching) "正在搜索同一局域网里共享的设备…" else "还没发现共享的设备，确认对方已开始共享，再点搜索设备。",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    holder.peers.forEach { peer ->
                        Row(
                            modifier = Modifier.fillMaxWidth().height(44.dp),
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
                            )
                        }
                    }
                }
            }
        }
        top.yukonga.miuix.kmp.glass.GlassTextField(
            state = targetField,
            label = "共享端 IP 或地址",
            modifier = Modifier.fillMaxWidth().height(56.dp),
            lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.basic.TextButton(
                text = if (holder.importing) "导入中…" else "手动导入",
                onClick = { scope.launch { holder.importFrom(targetField.text.toString()) } },
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            val message = holder.importError ?: holder.importStatus
            if (message != null) {
                top.yukonga.miuix.kmp.basic.Text(
                    message,
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = if (holder.importError != null) {
                        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error
                    } else {
                        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                )
            }
        }
    }
}

@Composable
private fun MiuixSyncShareBody(state: AppState, holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = holder.shareInfo
    val shareUrl = info?.lanHost?.let { info.shareUrl(it) }
    val qr = remember(shareUrl) { shareUrl?.let { syncQrBitmap(it) } }
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            top.yukonga.miuix.kmp.basic.Text(
                "开启后，同一局域网的桌面端或另一台手机可以导入这里的关注和弹幕屏蔽词。",
                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Box(modifier = Modifier.size(180.dp), contentAlignment = Alignment.Center) {
            if (qr != null) {
                Image(
                    bitmap = qr.asImageBitmap(),
                    contentDescription = "共享地址二维码",
                    modifier = Modifier.size(180.dp),
                )
            } else {
                top.yukonga.miuix.kmp.basic.Text(
                    if (info == null) "开始共享后这里显示二维码" else "没找到局域网地址，确认已连接 Wi-Fi",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
            top.yukonga.miuix.kmp.basic.Text(
                holder.shareError ?: shareUrl
                    ?: "关注 ${state.followed.size} 个 · 屏蔽词 ${state.danmuBlockKeywords.size} 个",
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
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.basic.TextButton(
                text = when {
                    holder.shareBusy -> "处理中…"
                    info != null -> "结束共享"
                    else -> "开始共享"
                },
                onClick = { scope.launch { holder.toggleShare(context) } },
            )
        }
    }
}

// ---------------- Material ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialLanSyncSheet(state: AppState, onDismissRequest: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var shareVisited by remember { mutableStateOf(false) }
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
                "导入 / 共享",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            PrimaryTabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                listOf("导入", "共享").forEachIndexed { index, label ->
                    Tab(
                        selected = tab == index,
                        onClick = {
                            if (index != tab) focusManager.clearFocus()
                            if (index == 1) shareVisited = true
                            tab = index
                        },
                        selectedContentColor = MaterialTheme.colorScheme.onSurface,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = { Text(label, style = MaterialTheme.typography.titleSmall) },
                    )
                }
            }
            val paneHeightDp by animateFloatAsState(
                targetValue = if (tab == 0) SYNC_IMPORT_HEIGHT_DP else SYNC_SHARE_HEIGHT_DP,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "materialSyncPaneHeight",
            )
            Box(
                modifier = Modifier.fillMaxWidth().height(paneHeightDp.dp).clipToBounds(),
            ) {
                MaterialSyncPane(visible = tab == 0, heightDp = SYNC_IMPORT_HEIGHT_DP) {
                    MaterialSyncImportBody(state, holder)
                }
                if (shareVisited) {
                    MaterialSyncPane(visible = tab == 1, heightDp = SYNC_SHARE_HEIGHT_DP) {
                        MaterialSyncShareBody(state, holder)
                    }
                }
            }
        }
    }
}

@Composable
private fun MaterialSyncPane(visible: Boolean, heightDp: Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(heightDp.dp)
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
private fun MaterialSyncImportBody(state: AppState, holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                "从同一局域网的桌面端或另一台手机导入关注和弹幕屏蔽词，重复的自动跳过，不会删掉现有的。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { scope.launch { holder.searchDevices(context) } },
                enabled = !holder.searching,
            ) {
                Text(if (holder.searching) "搜索中…" else "搜索设备")
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(132.dp)) {
            if (holder.peers.isEmpty()) {
                Text(
                    if (holder.searching) "正在搜索同一局域网里共享的设备…" else "还没发现共享的设备，确认对方已开始共享，再点搜索设备。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    holder.peers.forEach { peer ->
                        Row(
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                Text(
                                    "${peer.host}:${peer.port}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                enabled = !holder.importing,
                            ) { Text("导入") }
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = target,
            onValueChange = { target = it },
            label = { Text("共享端 IP 或地址") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { scope.launch { holder.importFrom(target) } },
                enabled = !holder.importing,
            ) {
                Text(if (holder.importing) "导入中…" else "手动导入")
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            val message = holder.importError ?: holder.importStatus
            if (message != null) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (holder.importError != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun MaterialSyncShareBody(state: AppState, holder: LanSyncHolder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = holder.shareInfo
    val shareUrl = info?.lanHost?.let { info.shareUrl(it) }
    val qr = remember(shareUrl) { shareUrl?.let { syncQrBitmap(it) } }
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                "开启后，同一局域网的桌面端或另一台手机可以导入这里的关注和弹幕屏蔽词。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(modifier = Modifier.size(180.dp), contentAlignment = Alignment.Center) {
            if (qr != null) {
                Image(
                    bitmap = qr.asImageBitmap(),
                    contentDescription = "共享地址二维码",
                    modifier = Modifier.size(180.dp),
                )
            } else {
                Text(
                    if (info == null) "开始共享后这里显示二维码" else "没找到局域网地址，确认已连接 Wi-Fi",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
            Text(
                holder.shareError ?: shareUrl
                    ?: "关注 ${state.followed.size} 个 · 屏蔽词 ${state.danmuBlockKeywords.size} 个",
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
            horizontalArrangement = Arrangement.Center,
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
        }
    }
}
