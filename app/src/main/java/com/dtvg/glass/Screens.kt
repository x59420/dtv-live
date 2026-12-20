@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.dtvg.glass

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.kyant.backdrop.drawBackdrop
import com.kyant.shapes.RoundedRectangle
import com.kyant.backdrop.effects.colorControls
import com.kyant.shapes.Capsule
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.ArrowBack
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp as MxVolumeUp
import top.yukonga.miuix.kmp.icon.symbol.VolumeOff as MxVolumeOff
import top.yukonga.miuix.kmp.icon.symbol.Play as MxPlay
import top.yukonga.miuix.kmp.icon.symbol.Pause as MxPause
import top.yukonga.miuix.kmp.icon.symbol.Settings as MxSettings
import top.yukonga.miuix.kmp.icon.symbol.Refresh as MxRefresh
import top.yukonga.miuix.kmp.icon.symbol.FullScreen as MxFullScreen
import top.yukonga.miuix.kmp.icon.symbol.Back as MxBack
import top.yukonga.miuix.kmp.icon.symbol.Favorites as MxFavorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill as MxFavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.DisplayBrightness as MxDisplayBrightness
import top.yukonga.miuix.kmp.icon.symbol.Close1 as MxClose
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

fun groupIdx(sel: Int, groups: List<CategoryGroup>) = sel.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
fun cateIdx(sel: Int, group: CategoryGroup) = sel.coerceIn(0, (group.cates.size - 1).coerceAtLeast(0))

// ---------------- Player ----------------
@Composable
fun PlayerScreen(state: AppState, onExit: () -> Unit) {
    // UI layer split by interface style; playback logic/gestures/data below are shared.
    // Miuix interface wraps the player in MiuixPlayerStyle (LocalMiuixStyle=true);
    // Material interface does not, so this renders the Material player.
    val miuixStyle = LocalMiuixStyle.current
    val cs = MaterialTheme.colorScheme
    val s = state.currentStreamer ?: return
    var showSheet by remember { mutableStateOf(false) }
    LaunchedEffect(s.key) { state.layoutSeg = state.defaultRatio; state.dmArea = state.defaultDmArea }
    var showDanmaku by remember { mutableStateOf(state.danmakuOn) }
    var prevDanmakuOn by remember { mutableStateOf(state.danmakuOn) }
    var hud by remember { mutableStateOf<String?>(null) }
    // System-style on-screen indicator for the brightness/volume drag: picture in the middle,
    // icon + progress bar. (kind 0 = brightness, 1 = volume)
    var hudLevel by remember { mutableStateOf<Float?>(null) }
    var hudKind by remember { mutableStateOf(0) }
    var hudSeq by remember { mutableStateOf(0) }
    var streamUrl by remember(s.key) { mutableStateOf<String?>(null) }
    var streamError by remember(s.key) { mutableStateOf<String?>(null) }
    var streamLoading by remember(s.key) { mutableStateOf(true) }
    var exoPlayer by remember(s.key) { mutableStateOf<androidx.media3.common.Player?>(null) }
    var playbackOptions by remember(s.key) { mutableStateOf<dtv.mobile.repo.PlaybackOptions?>(null) }
    var selectedLine by remember(s.key) { mutableStateOf<String?>(null) }
    var selectedQuality by remember(s.key) { mutableStateOf<String?>(null) }
    var paused by remember(s.key) { mutableStateOf(false) }
    var autoPaused by remember(s.key) { mutableStateOf(false) }
    var muted by remember(s.key) { mutableStateOf(false) }
    var videoAspect by remember(s.key) { mutableStateOf<Float?>(null) }
    // The five video control buttons (mute / play-pause / settings / refresh / fullscreen)
    // auto-hide 5s after the last touch; tapping the picture toggles them at once.
    var controlsVisible by remember(s.key) { mutableStateOf(true) }
    var controlsTick by remember(s.key) { androidx.compose.runtime.mutableIntStateOf(0) }
    fun pokeControls() { controlsTick += 1 }
    LaunchedEffect(controlsVisible, controlsTick) {
        if (controlsVisible) {
            kotlinx.coroutines.delay(5000)
            controlsVisible = false
        }
    }
    val liveDanmaku = remember(s.key) { androidx.compose.runtime.mutableStateListOf<String>() }
    // (user, content) pairs for the list under a landscape stream, like the upstream overlay
    val liveDanmakuList = remember(s.key) { androidx.compose.runtime.mutableStateListOf<Pair<String, String>>() }
    var danmakuError by remember(s.key) { mutableStateOf<String?>(null) }
    var danmakuConnected by remember(s.key) { mutableStateOf(false) }
    var danmakuPhase by remember(s.key) { mutableStateOf<String?>(null) }
    var danmakuRetry by remember(s.key) { mutableStateOf(0) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Picture-in-picture must show the picture only. state.inPiP is set from
    // onPictureInPictureModeChanged, but if the activity was recreated on the transition the
    // flag can lag one frame, so also consult the activity itself.
    val inPip = state.inPiP || (ctx as? android.app.Activity)?.isInPictureInPictureMode == true
    val sysControls = remember(ctx) { SystemControls(ctx) }
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(s.key) { DebugLog.append(ctx, "PLAYER enter ${s.key} ${s.name}") }
    fun hudShow(text: String) {
        hud = text
        scope.launch { kotlinx.coroutines.delay(800); if (hud == text) hud = null }
    }
    fun hudLevelShow(kind: Int, level: Float) {
        hudKind = kind
        hudLevel = level.coerceIn(0f, 1f)
        hudSeq += 1
        val seq = hudSeq
        scope.launch {
            kotlinx.coroutines.delay(1200)
            if (hudSeq == seq) hudLevel = null
        }
    }
    LaunchedEffect(s.key, state.useRealStream) {
        if (!state.useRealStream) {
            streamLoading = false
            streamError = null
            streamUrl = null
            return@LaunchedEffect
        }
        streamLoading = true
        streamError = null
        val options = state.api.fetchPlaybackOptions(s.platform, s.roomId)
        playbackOptions = options
        selectedLine = options?.defaultLineId
        selectedQuality = options?.defaultQualityId
        val result = if (selectedLine != null || selectedQuality != null) {
            state.api.resolvePlaybackWith(s.platform, s.roomId, selectedQuality, selectedLine)
        } else {
            state.api.resolvePlaybackUrl(s.platform, s.roomId)
        }
        result.onSuccess { streamUrl = it; streamLoading = false }
            .onFailure { streamError = it.message ?: "播放地址获取失败"; streamLoading = false }
    }
    fun reloadWith(line: String?, quality: String?) {
        selectedLine = line; selectedQuality = quality
        streamLoading = true; streamError = null; streamUrl = null
        scope.launch {
            val r = state.api.resolvePlaybackWith(s.platform, s.roomId, quality, line)
            r.onSuccess { streamUrl = it; streamLoading = false }
                .onFailure { streamError = it.message ?: "播放地址获取失败"; streamLoading = false }
        }
    }

    fun refreshStream() {
        streamLoading = true
        streamError = null
        streamUrl = null
        scope.launch {
            val options = state.api.fetchPlaybackOptions(s.platform, s.roomId)
            playbackOptions = options
            if (selectedLine == null) selectedLine = options?.defaultLineId
            if (selectedQuality == null) selectedQuality = options?.defaultQualityId
            val result = if (selectedLine != null || selectedQuality != null) {
                state.api.resolvePlaybackWith(s.platform, s.roomId, selectedQuality, selectedLine)
            } else {
                state.api.resolvePlaybackUrl(s.platform, s.roomId)
            }
            result.onSuccess { streamUrl = it; streamLoading = false; paused = false }
                .onFailure { streamError = it.message ?: "播放地址获取失败"; streamLoading = false }
        }
    }
    LaunchedEffect(s.key, showDanmaku, danmakuRetry, state.appInForeground) {
        if (!showDanmaku) return@LaunchedEffect
        // Same trigger conditions as the upstream player: only while foreground and live.
        if (!state.appInForeground || !s.isLive) return@LaunchedEffect
        danmakuError = null
        danmakuConnected = false
        danmakuPhase = null
        try {
            state.api.danmakuEvents(s.platform, s.roomId).collect { ev ->
                danmakuPhase = ev.phase.name
                // A failure carried by a Reconnecting event is for the session that just ended;
                // once the new session is Ready (or messages arrive) it is no longer an error.
                if (ev.phase == dtv.mobile.repo.DanmakuPhase.Ready) {
                    danmakuError = null
                } else if (ev.failure != null && ev.phase == dtv.mobile.repo.DanmakuPhase.Degraded) {
                    // The supervisor reconnects on its own; only surface a failure
                    // once it has degraded (repeated startup failures), not on
                    // every transient reconnect.
                    danmakuError = "弹幕连接失败：${danmakuFailureText(ev.failure)}"
                }
                val line = ev.message?.content
                if (!line.isNullOrBlank()) {
                    danmakuError = null
                    if (!danmakuConnected) {
                        danmakuConnected = true
                        DebugLog.append(ctx, "danmaku connected ${s.key}")
                    }
                    if (!state.isBlockedDanmaku(line)) {
                        liveDanmaku.add(line)
                        while (liveDanmaku.size > 60) liveDanmaku.removeAt(0)
                        val user = ev.message?.user?.trim().orEmpty()
                        liveDanmakuList.add(user to line)
                        while (liveDanmakuList.size > 200) liveDanmakuList.removeAt(0)
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            danmakuError = t.message ?: t.javaClass.simpleName
            DebugLog.append(ctx, "danmaku error ${s.key}: ${t.stackTraceToString()}")
        }
    }
    androidx.compose.runtime.DisposableEffect(s.key) {
        onDispose { PlaybackBridge.player = null }
    }
    LaunchedEffect(state.appInForeground, state.allowBackground, exoPlayer != null, s.key) {
        val p = exoPlayer ?: return@LaunchedEffect
        // Start the media foreground service as soon as playback is ready (while still in the
        // foreground, to satisfy Android 12+ background-FGS rules) so the MediaSession is
        // registered and HyperOS can render it on the Super Island / media notification.
        runCatching {
            if (state.allowBackground) {
                ctx.startService(
                    android.content.Intent(ctx, PlaybackService::class.java)
                        .putExtra(PlaybackService.EXTRA_TITLE, s.name.ifBlank { s.title })
                        .putExtra(PlaybackService.EXTRA_ARTIST, s.platform.title + " 直播")
                        .putExtra(PlaybackService.EXTRA_ART, s.avatar ?: s.cover),
                )
            } else {
                ctx.stopService(android.content.Intent(ctx, PlaybackService::class.java))
            }
        }
        if (!state.appInForeground && !state.allowBackground) {
            p.pause()
            paused = true
            autoPaused = true
        } else if (state.appInForeground && autoPaused) {
            p.play()
            paused = false
            autoPaused = false
        }
    }
    // Landscape streams rotate to landscape in fullscreen; portrait streams stay portrait.
    val landscapeVideo = (videoAspect ?: (16f / 9f)) >= 1f
    dtv.mobile.ui.system.FullscreenEffect(
        enabled = state.playerFullscreen,
        landscapeVideo = landscapeVideo,
    )
    // Brightness (left) / volume (right) drags live on the video surface only, so scrolling
    // the danmaku list below a landscape stream never triggers them (split layout).
    val videoGestures: Modifier = if (inPip) Modifier else Modifier.pointerInput(s.key) {
        detectDragGestures(
            onDrag = { change, amount ->
                change.consume()
                if (!controlsVisible) controlsVisible = true
                pokeControls()
                // only vertical drags do anything now (left half brightness, right half volume);
                // horizontal seek gestures were removed
                if (kotlin.math.abs(amount.y) < kotlin.math.abs(amount.x)) return@detectDragGestures
                if (change.position.x < size.width / 2f) {
                    val next = (sysControls.currentBrightness() - amount.y / size.height * 1.2f)
                    sysControls.setBrightness(next)
                    hudLevelShow(0, sysControls.currentBrightness())
                } else {
                    val next = (sysControls.currentVolume() - amount.y / size.height * 1.2f)
                    sysControls.setVolume(next)
                    if (muted) muted = false
                    exoPlayer?.volume = 1f
                    hudLevelShow(1, sysControls.currentVolume())
                }
            },
        )
    }
    val playerBackdrop = top.yukonga.miuix.kmp.blur.rememberLayerBackdrop(
        backgroundColor = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface,
    )
    // video-only recording for the glass control buttons: excludes the buttons
    // themselves (docs: record opaque background without the glass surface)
    val videoBackdrop = top.yukonga.miuix.kmp.blur.rememberLayerBackdrop(
        backgroundColor = Color.Black,
    )
    Box(Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).miuixLayerBackdrop(playerBackdrop),
    ) {
        // 16:9 or 4:3 or full aspect surface
        val aspect = when (state.layoutSeg) { "16:9" -> 16f / 9f; "4:3" -> 4f / 3f; else -> null }
        // Landscape streams watched in portrait: video pinned to the top at 16:9 and the
        // danmaku shown as a list underneath instead of scrolling over the video.
        val splitLayout = !inPip && !state.playerFullscreen && landscapeVideo && aspect == null
        // keep the picture clear of the status bar, the avatar/name bar and the title pill
        val splitTop = androidx.compose.foundation.layout.WindowInsets.statusBars
            .asPaddingValues().calculateTopPadding() + 100.dp
        val videoModifier = when {
            splitLayout -> Modifier.fillMaxWidth().padding(top = splitTop).aspectRatio(16f / 9f).align(Alignment.TopCenter)
            aspect != null -> Modifier.fillMaxWidth().aspectRatio(aspect).align(Alignment.Center)
            else -> Modifier.fillMaxSize()
        }
        @Composable
        fun PlayerLeftControls() {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Column.spacedBy also adds a 10dp gap after the spacer, so 30dp + gap makes
                // the left column the same total height as the right one (150dp); centred,
                // mute then lines up with refresh and play/pause with fullscreen.
                if (videoAspect != null && videoAspect!! >= 1f) Spacer(Modifier.height(30.dp))
                PlayerFab(
                    miuixOr(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, miuixSym(if (muted) "volume_off" else "volume_up")),
                    if (muted) "取消静音" else "静音",
                    tint = if (muted) Color(0xFFFF2D55) else Color.White, backdrop = videoBackdrop,
                ) {
                    pokeControls()
                    muted = !muted
                    val p = exoPlayer
                    if (p != null) p.volume = if (muted) 0f else 1f
                }
                PlayerFab(
                    miuixOr(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, miuixSym(if (paused) "play" else "pause")),
                    if (paused) "播放" else "暂停",
                    tint = Color.White, backdrop = videoBackdrop,
                ) {
                    pokeControls()
                    paused = !paused
                    val p = exoPlayer
                    if (p != null) { if (paused) p.pause() else p.play() }
                }
            }
        }
        @Composable
        fun PlayerRightControls() {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayerFab(miuixOr(Icons.Filled.Settings, miuixSym("settings")), "设置", backdrop = videoBackdrop) { pokeControls(); showSheet = true }
                PlayerFab(miuixOr(Icons.Filled.Refresh, miuixSym("refresh")), "刷新", backdrop = videoBackdrop) { pokeControls(); refreshStream() }
                if (videoAspect != null && videoAspect!! >= 1f) {
                    PlayerFab(miuixOr(if (state.playerFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, miuixSym("fullscreen")), "全屏", backdrop = videoBackdrop) {
                        pokeControls()
                        state.playerFullscreen = !state.playerFullscreen
                    }
                }
            }
        }
        Box(
            modifier = videoModifier
                .miuixLayerBackdrop(videoBackdrop)
                .then(videoGestures)
                .pointerInput(s.key) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            pokeControls()
                        },
                        onDoubleTap = {
                            pokeControls()
                            paused = !paused
                            val p = exoPlayer
                            if (p != null) { if (paused) p.pause() else p.play() }
                        },
                    )
                },
        ) {
            val currentUrl = streamUrl
            if (currentUrl != null) {
                dtv.mobile.ui.player.StreamPlayer(
                    url = currentUrl,
                    fullscreen = state.playerFullscreen,
                    liveMode = true,
                    zoomToFill = false,
                    onVideoAspectRatioChanged = { videoAspect = it },
                    onError = { streamError = it },
                    modifier = Modifier.fillMaxSize(),
                    onControllerReady = { exoPlayer = it; PlaybackBridge.player = it },
                )
            } else {
                RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x99000000)))))
            }
            if (!inPip) {
            if (!state.useRealStream) {
                Box(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                    PText("已关闭真实直播流（演示模式）", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                }
            } else if (streamLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PText("加载播放地址中…", color = Color.White, fontSize = 13.sp)
                }
            } else if (streamError != null && streamUrl == null) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    PText("播放失败", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    PText(streamError ?: "", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    PTextButton("重试") {
                        streamLoading = true; streamError = null; streamUrl = null
                        scope.launch {
                            val r = state.api.resolvePlaybackUrl(s.platform, s.roomId)
                            r.onSuccess { streamUrl = it; streamLoading = false }
                                .onFailure { streamError = it.message ?: "播放地址获取失败"; streamLoading = false }
                        }
                    }
                }
            } else if (streamError != null && streamUrl != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PText(streamError ?: "", color = Color.White, fontSize = 12.sp)
                }
            }
            }
            if (!inPip && s.isLive && showDanmaku && !splitLayout) {
                if (!state.useRealStream) {
                    // explicit demo mode: simulated danmaku
                    SimulatedDanmaku(state, s, Modifier.fillMaxSize())
                } else if (liveDanmaku.isNotEmpty()) {
                    LiveDanmakuOverlay(liveDanmaku, state, Modifier.fillMaxSize())
                } else {
                    val phase = danmakuPhase
                    val msg = when {
                        danmakuError != null -> danmakuError!!
                        phase == "Reconnecting" -> "弹幕重连中…"
                        phase == "Degraded" -> "弹幕已降级，可能收不到消息"
                        else -> "弹幕连接中…"
                    }
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PText(msg, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        if (danmakuError != null || phase == "Reconnecting" || phase == "Degraded") {
                            PText(
                                "重试",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.18f))
                                    .clickable { danmakuRetry += 1 }.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
        if (splitLayout) {
            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
            val splitVideoHeight = cfg.screenWidthDp.dp * 9f / 16f
            // controls stay on the picture (it is tall enough), not over the danmaku list below
            Box(
                Modifier.align(Alignment.TopStart).fillMaxWidth().padding(top = splitTop).height(splitVideoHeight),
            ) {
                if (controlsVisible) {
                    Box(Modifier.align(Alignment.CenterStart).padding(start = 14.dp)) { PlayerLeftControls() }
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp)) { PlayerRightControls() }
                }
            }
            Box(
                Modifier.align(Alignment.TopStart).fillMaxSize().padding(top = splitTop + splitVideoHeight),
            ) {
                DanmakuListPanel(
                    lines = liveDanmakuList,
                    state = state,
                    showDanmaku = showDanmaku,
                    phase = danmakuPhase,
                    error = danmakuError,
                    useRealStream = state.useRealStream,
                    onRetry = { danmakuRetry += 1 },
                )
            }
        }
        if (state.playerFullscreen && !inPip) {
            PScrim(
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp),
                corner = 999.dp,
            ) { PText("全屏播放中", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
        }
        if (!inPip) {
        // top glass controls
        Row(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (miuixStyle) {
                top.yukonga.miuix.kmp.glass.GlassIconButton(onClick = onExit, backdrop = videoBackdrop) {
                    Icon(miuixSym("back"), contentDescription = "返回", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            } else {
                IconButton(
                    onClick = onExit,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = cs.surfaceContainerHighest.copy(alpha = 0.86f),
                        contentColor = cs.onSurface,
                    ),
                ) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回", modifier = Modifier.size(22.dp))
                }
            }
            val hostText = if (miuixStyle) top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceContainer else cs.onSurface
            val hostSub = if (miuixStyle) top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary else cs.onSurfaceVariant
            run {
                val capsuleColor = if (miuixStyle) {
                    top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
                } else {
                    cs.surfaceContainerHighest.copy(alpha = 0.86f)
                }
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50))
                        .background(capsuleColor),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RemoteImage(s.avatar, s.key, s.name, Modifier.size(32.dp).clip(CircleShape))
                        Column {
                            PText(s.name, color = hostText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            PText(if (s.isLive) "直播中 · ${formatViewerText(s.viewer)}" else "未开播", color = hostSub, fontSize = 11.sp)
                        }
                    }
                }
            }
            val followedNow = state.isFollowed(s)
            val heartScale = remember { androidx.compose.animation.core.Animatable(1f) }
            var heartNonce by remember { mutableStateOf(0) }
            LaunchedEffect(heartNonce) {
                if (heartNonce > 0) {
                    heartScale.snapTo(0.6f)
                    heartScale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f))
                }
            }
            val heartIcon = if (miuixStyle) {
                miuixSym(if (followedNow) "fav_fill" else "fav")
            } else if (followedNow) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
            val heartTint = if (followedNow) Color(0xFFFF2D55) else if (miuixStyle) Color.White else cs.onSurface
            if (miuixStyle) {
                top.yukonga.miuix.kmp.glass.GlassIconButton(onClick = { heartNonce += 1; state.toggleFollow(s) }, backdrop = videoBackdrop) {
                    Icon(
                        heartIcon,
                        contentDescription = "关注",
                        tint = heartTint,
                        modifier = Modifier.size(22.dp).graphicsLayer { scaleX = heartScale.value; scaleY = heartScale.value },
                    )
                }
            } else {
                IconButton(
                    onClick = { heartNonce += 1; state.toggleFollow(s) },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = cs.surfaceContainerHighest.copy(alpha = 0.86f),
                        contentColor = heartTint,
                    ),
                ) {
                    Icon(
                        heartIcon,
                        contentDescription = "关注",
                        tint = heartTint,
                        modifier = Modifier.size(22.dp).graphicsLayer { scaleX = heartScale.value; scaleY = heartScale.value },
                    )
                }
            }
        }
        // title pills
        Row(
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 64.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val pillColor = if (miuixStyle) {
                top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f)
            } else {
                cs.surfaceContainerHighest.copy(alpha = 0.82f)
            }
            val pillText = if (miuixStyle) top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurface else cs.onSurface
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(pillColor)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                PText(s.title, color = pillText, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        if (!splitLayout && controlsVisible) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 14.dp)) { PlayerLeftControls() }
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp)) { PlayerRightControls() }
        }
        // gesture indicator: brightness / volume, centred on the picture (system style)
        val level = hudLevel
        if (level != null && !inPip) {
            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
            val surfaceModifier = if (splitLayout) {
                Modifier.align(Alignment.TopStart).padding(top = splitTop).fillMaxWidth()
                    .height(cfg.screenWidthDp.dp * 9f / 16f)
            } else Modifier.align(Alignment.Center).fillMaxWidth().height(120.dp)
            Box(surfaceModifier, contentAlignment = Alignment.Center) {
                PScrim(corner = 20.dp) {
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                hudKind == 0 -> miuixOr(Icons.Filled.BrightnessMedium, miuixSym("brightness"))
                                level <= 0f -> miuixOr(Icons.Filled.VolumeOff, miuixSym("volume_off"))
                                else -> miuixOr(Icons.Filled.VolumeUp, miuixSym("volume_up"))
                            },
                            contentDescription = if (hudKind == 0) "亮度" else "音量",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                        Box(
                            Modifier.width(140.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.28f)),
                        ) {
                            Box(
                                Modifier.fillMaxHeight().fillMaxWidth(level).clip(RoundedCornerShape(4.dp)).background(Color.White),
                            )
                        }
                    }
                }
            }
        }
        if (hud != null && !inPip) {
            PScrim(modifier = Modifier.align(Alignment.Center), corner = 16.dp) {
                PText(hud ?: "", color = Color.White, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
            }
        }
    }
    }
        if (showSheet && !inPip) {
            if (miuixStyle) {
                top.yukonga.miuix.kmp.glass.GlassBottomSheet(
                    show = true,
                    onDismissRequest = { showSheet = false },
                    backdrop = playerBackdrop,
                    title = "播放设置",
                ) {
                    MiuixPlayerSettings(
                        state, { showSheet = false }, playbackOptions, selectedLine, selectedQuality, ::reloadWith,
                        showDanmaku = showDanmaku,
                        onShowDanmakuChange = { on ->
                            showDanmaku = on
                            state.danmakuOn = on
                            state.persist()
                        },
                    )
                }
            } else {
                ModalBottomSheet(
                    onDismissRequest = { showSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = cs.surfaceContainerLow,
                ) {
                    Text(
                        "播放设置",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    MaterialPlayerSettings(
                        state, playbackOptions, selectedLine, selectedQuality, ::reloadWith,
                        showDanmaku = showDanmaku,
                        onShowDanmakuChange = { on ->
                            showDanmaku = on
                            state.danmakuOn = on
                            state.persist()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun PlayerFab(icon: ImageVector, label: String, tint: Color = Color.White, backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null, onClick: () -> Unit) {
    // icon swaps (mute/unmute, play/pause) pop with a spring instead of hard-cutting
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(icon) {
        pop.snapTo(0.7f)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 600f))
    }
    if (LocalMiuixStyle.current) {
        top.yukonga.miuix.kmp.glass.GlassIconButton(onClick = onClick, backdrop = backdrop) {
            Icon(
                icon, contentDescription = label, tint = tint,
                modifier = Modifier.size(20.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
    } else {
        IconButton(
            onClick = onClick,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Color.Black.copy(alpha = 0.45f),
                contentColor = tint,
            ),
        ) {
            Icon(
                icon, contentDescription = label, tint = tint,
                modifier = Modifier.size(20.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
    }
}

/** Miuix-version of the player settings sheet: cards + Miuix preference rows + TabRow chips. */
@Composable
private fun MiuixPlayerSettings(
    state: AppState,
    onDismiss: () -> Unit,
    opts: dtv.mobile.repo.PlaybackOptions?,
    selectedLine: String?,
    selectedQuality: String?,
    reload: (String?, String?) -> Unit,
    showDanmaku: Boolean = true,
    onShowDanmakuChange: (Boolean) -> Unit = {},
) {
    val c = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    var newKw by remember { mutableStateOf("") }
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        top.yukonga.miuix.kmp.basic.SmallTitle("画面比例")
        top.yukonga.miuix.kmp.basic.TabRow(
            tabs = listOf("自动", "16:9", "4:3"),
            selectedTabIndex = listOf("自动", "16:9", "4:3").indexOf(state.layoutSeg).coerceAtLeast(0),
            onTabSelected = { state.layoutSeg = listOf("自动", "16:9", "4:3")[it]; state.persist() },
        )
        val o = opts
        if (o != null && o.lines.isNotEmpty()) {
            top.yukonga.miuix.kmp.basic.SmallTitle("清晰度")
            val line = o.lines.firstOrNull { it.id == selectedLine } ?: o.lines.firstOrNull()
            val qs = line?.qualities.orEmpty()
            top.yukonga.miuix.kmp.basic.TabRow(
                tabs = qs.map { it.label },
                selectedTabIndex = qs.indexOfFirst { it.id == selectedQuality }.coerceAtLeast(0),
                onTabSelected = { reload(selectedLine, qs.getOrNull(it)?.id) },
            )
            top.yukonga.miuix.kmp.basic.SmallTitle("线路")
            top.yukonga.miuix.kmp.basic.TabRow(
                tabs = o.lines.map { it.label },
                selectedTabIndex = o.lines.indexOfFirst { it.id == selectedLine }.coerceAtLeast(0),
                onTabSelected = { idx ->
                    val l = o.lines.getOrNull(idx) ?: return@TabRow
                    val q = l.qualities.firstOrNull { it.id == selectedQuality }?.id ?: l.qualities.firstOrNull()?.id
                    reload(l.id, q)
                },
            )
        }
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕")
        top.yukonga.miuix.kmp.preference.SwitchPreference(
            title = "显示弹幕",
            summary = "关闭后视频上不绘制滚动弹幕，下方列表也不显示",
            checked = showDanmaku,
            onCheckedChange = onShowDanmakuChange,
        )
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕屏蔽关键词")
        top.yukonga.miuix.kmp.basic.TextField(
            value = newKw,
            onValueChange = { newKw = it },
            label = "输入关键词",
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                if (newKw.isNotBlank()) {
                    top.yukonga.miuix.kmp.basic.TextButton(text = "添加", onClick = { state.addBlockKeyword(newKw); newKw = "" })
                }
            },
        )
        if (state.danmuBlockKeywords.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.danmuBlockKeywords) { kw ->
                    top.yukonga.miuix.kmp.basic.Card(
                        cornerRadius = 999.dp,
                        insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        onClick = { state.removeBlockKeyword(kw) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            top.yukonga.miuix.kmp.basic.Text(kw, fontSize = 13.sp, color = c.onSurface)
                            top.yukonga.miuix.kmp.basic.Text("✕", fontSize = 11.sp, color = c.onSurfaceVariantSummary)
                        }
                    }
                }
            }
        }
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕字号")
        val sizes = listOf(12f to "小", 15f to "中", 18f to "大", 22f to "特大")
        top.yukonga.miuix.kmp.basic.TabRow(
            tabs = sizes.map { it.second },
            selectedTabIndex = sizes.indexOfFirst { it.first == state.dmSize }.coerceAtLeast(0),
            onTabSelected = { state.dmSize = sizes[it].first; state.persist() },
        )
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕不透明度")
        val opacities = listOf(1f to "100%", 0.8f to "80%", 0.6f to "60%", 0.4f to "40%")
        top.yukonga.miuix.kmp.basic.TabRow(
            tabs = opacities.map { it.second },
            selectedTabIndex = opacities.indexOfFirst { it.first == state.dmOpacity }.coerceAtLeast(0),
            onTabSelected = { state.dmOpacity = opacities[it].first; state.persist() },
        )
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕区域")
        val areas = listOf(1 to "上1/4", 2 to "上1/2", 3 to "上3/4", 4 to "全屏")
        top.yukonga.miuix.kmp.basic.TabRow(
            tabs = areas.map { it.second },
            selectedTabIndex = areas.indexOfFirst { it.first == state.dmArea }.coerceAtLeast(0),
            onTabSelected = { state.dmArea = areas[it].first; state.persist() },
        )
        Spacer(Modifier.height(20.dp))
    }
}


/** Material-version of the player settings sheet: Material rows/tabs/fields throughout,
 * same options and state as MiuixPlayerSettings. */
@Composable
private fun MaterialPlayerSettings(
    state: AppState,
    opts: dtv.mobile.repo.PlaybackOptions?,
    selectedLine: String?,
    selectedQuality: String?,
    reload: (String?, String?) -> Unit,
    showDanmaku: Boolean = true,
    onShowDanmakuChange: (Boolean) -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    var newKw by remember { mutableStateOf("") }

    @Composable
    fun SectionTabs(title: String, tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
        Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = cs.primary)
        PrimaryScrollableTabRow(
            selectedTabIndex = selected.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)),
            containerColor = Color.Transparent,
            divider = {},
            edgePadding = 0.dp,
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(selected = idx == selected, onClick = { onSelect(idx) }, text = { Text(label, maxLines = 1) })
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTabs(
            "画面比例", listOf("自动", "16:9", "4:3"),
            listOf("自动", "16:9", "4:3").indexOf(state.layoutSeg).coerceAtLeast(0),
        ) { state.layoutSeg = listOf("自动", "16:9", "4:3")[it]; state.persist() }
        val o = opts
        if (o != null && o.lines.isNotEmpty()) {
            val line = o.lines.firstOrNull { it.id == selectedLine } ?: o.lines.firstOrNull()
            val qs = line?.qualities.orEmpty()
            if (qs.isNotEmpty()) {
                SectionTabs(
                    "清晰度", qs.map { it.label },
                    qs.indexOfFirst { it.id == selectedQuality }.coerceAtLeast(0),
                ) { reload(selectedLine, qs.getOrNull(it)?.id) }
            }
            SectionTabs(
                "线路", o.lines.map { it.label },
                o.lines.indexOfFirst { it.id == selectedLine }.coerceAtLeast(0),
            ) { idx ->
                val l = o.lines.getOrNull(idx)
                if (l != null) {
                    val q = l.qualities.firstOrNull { it.id == selectedQuality }?.id ?: l.qualities.firstOrNull()?.id
                    reload(l.id, q)
                }
            }
        }
        Text("弹幕", style = MaterialTheme.typography.titleSmallEmphasized, color = cs.primary)
        ListItem(
            headlineContent = { Text("显示弹幕") },
            supportingContent = { Text("关闭后视频上不绘制滚动弹幕，下方列表也不显示") },
            trailingContent = { Switch(checked = showDanmaku, onCheckedChange = onShowDanmakuChange) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { onShowDanmakuChange(!showDanmaku) },
        )
        Text("弹幕屏蔽关键词", style = MaterialTheme.typography.titleSmallEmphasized, color = cs.primary)
        OutlinedTextField(
            value = newKw,
            onValueChange = { newKw = it },
            label = { Text("输入关键词") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                if (newKw.isNotBlank()) {
                    TextButton(onClick = { state.addBlockKeyword(newKw); newKw = "" }) { Text("添加") }
                }
            },
        )
        if (state.danmuBlockKeywords.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.danmuBlockKeywords) { kw ->
                    AssistChip(
                        onClick = { state.removeBlockKeyword(kw) },
                        label = { Text(kw) },
                        trailingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = "删除关键词", modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
        }
        val sizes = listOf(12f to "小", 15f to "中", 18f to "大", 22f to "特大")
        SectionTabs(
            "弹幕字号", sizes.map { it.second },
            sizes.indexOfFirst { it.first == state.dmSize }.coerceAtLeast(0),
        ) { state.dmSize = sizes[it].first; state.persist() }
        val opacities = listOf(1f to "100%", 0.8f to "80%", 0.6f to "60%", 0.4f to "40%")
        SectionTabs(
            "弹幕不透明度", opacities.map { it.second },
            opacities.indexOfFirst { it.first == state.dmOpacity }.coerceAtLeast(0),
        ) { state.dmOpacity = opacities[it].first; state.persist() }
        val areas = listOf(1 to "上1/4", 2 to "上1/2", 3 to "上3/4", 4 to "全屏")
        SectionTabs(
            "弹幕区域", areas.map { it.second },
            areas.indexOfFirst { it.first == state.dmArea }.coerceAtLeast(0),
        ) { state.dmArea = areas[it].first; state.persist() }
        Spacer(Modifier.height(20.dp))
    }
}

/** Danmaku list shown under the video for landscape streams watched in portrait. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DanmakuListPanel(
    lines: List<Pair<String, String>>,
    state: AppState,
    showDanmaku: Boolean,
    phase: String?,
    error: String?,
    useRealStream: Boolean,
    onRetry: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val mx = LocalMiuixStyle.current
    val mc = if (mx) top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme else null
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = if (mx) 12.dp else 16.dp, vertical = if (mx) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (mx) 8.dp else 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (mx) {
                top.yukonga.miuix.kmp.basic.Text(
                    "弹幕", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = mc!!.onBackground,
                )
            } else Text("弹幕", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            Spacer(Modifier.width(8.dp))
            val count = if (state.danmuBlockKeywords.isEmpty()) lines.size else lines.count { !state.isBlockedDanmaku(it.second) }
            if (mx) {
                top.yukonga.miuix.kmp.basic.Text(
                    "$count 条", fontSize = 12.sp, color = mc!!.onSurfaceVariantSummary, modifier = Modifier.weight(1f),
                )
            } else Text("$count 条", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            val status = when {
                !showDanmaku -> "已关闭"
                !useRealStream -> "演示模式"
                error != null -> error
                phase == "Reconnecting" -> "重连中…"
                phase == "Degraded" -> "已降级"
                else -> null
            }
            if (status != null) {
                if (mx) {
                    top.yukonga.miuix.kmp.basic.Text(status, fontSize = 11.sp, color = mc!!.onSurfaceVariantSummary)
                    if (showDanmaku && (error != null || phase == "Reconnecting" || phase == "Degraded")) {
                        top.yukonga.miuix.kmp.basic.TextButton(text = "重试", onClick = onRetry)
                    }
                } else {
                    Text(status, fontSize = 11.sp, color = cs.onSurfaceVariant)
                    if (showDanmaku && (error != null || phase == "Reconnecting" || phase == "Degraded")) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "重试",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onRetry)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
        val visible = if (state.danmuBlockKeywords.isEmpty()) lines else lines.filter { !state.isBlockedDanmaku(it.second) }
        if (visible.isEmpty()) {
            val hint = when {
                !showDanmaku -> "弹幕已关闭"
                !useRealStream -> "演示模式下没有真实弹幕"
                phase == "Degraded" -> "弹幕连接异常，正在自动重试"
                else -> "弹幕连接中…"
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (mx) top.yukonga.miuix.kmp.basic.Text(hint, fontSize = 13.sp, color = mc!!.onSurfaceVariantSummary)
                else Text(hint, fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
        } else if (mx) {
            // B scheme: faint fill only, no card border/box
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(mc!!.surfaceContainer.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    reverseLayout = true,
                ) {
                    items(visible.takeLast(120)) { (user, content) ->
                        val alpha = state.dmOpacity
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            if (user.isNotBlank()) {
                                top.yukonga.miuix.kmp.basic.Text(
                                    user,
                                    color = mc!!.primary.copy(alpha = alpha),
                                    fontSize = (state.dmSize - 2f).coerceAtLeast(11f).sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            top.yukonga.miuix.kmp.basic.Text(
                                content,
                                color = mc!!.onSurface.copy(alpha = 0.9f * alpha),
                                fontSize = state.dmSize.sp,
                            )
                        }
                    }
                }
            }
        } else {
            // B scheme: faint fill only, no card border/box
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cs.surfaceContainerLow.copy(alpha = 0.55f)),
            ) {
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                reverseLayout = true,
            ) {
                // upstream style: "user  content"; anonymous senders show only the content
                items(visible.takeLast(120)) { (user, content) ->
                    val alpha = state.dmOpacity
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (user.isNotBlank()) {
                            Text(
                                user,
                                color = cs.primary.copy(alpha = alpha),
                                fontSize = (state.dmSize - 2f).coerceAtLeast(11f).sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            content,
                            color = cs.onSurface.copy(alpha = 0.9f * alpha),
                            fontSize = state.dmSize.sp,
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
fun SimulatedDanmaku(state: AppState, s: Streamer, modifier: Modifier) {
    val msgs = listOf("今晚状态不错","来了来了","主播好厉害","这波操作可以","666","稳住能赢","冲鸭","关注了","几点下播呀")
    val count = 12
    val progress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(s.key) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    progress.value = (progress.value + dt * 0.22f) % 1f
                }
                last = now
            }
        }
    }
    val area = (state.dmArea.coerceIn(1, 4)) / 4f
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        val w = maxWidth
        val h = maxHeight
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wPx = with(density) { w.toPx() }
        val items = remember { List(count) { i -> Triple(i, ((i * 37) % 100) / 100f, 0.75f + (i % 5) * 0.08f) } }
        items.forEach { (i, lane, speed) ->
            val top = h * (0.04f + lane * 0.90f * area)
            Box(
                Modifier
                    .offset(y = top)
                    .graphicsLayer {
                        // read progress in the draw/layer phase only: no recomposition per frame
                        val xf = 1.05f - ((progress.value * speed + i * 0.13f) % 1f) * 1.25f
                        translationX = wPx * xf
                    },
            ) {
                PText(
                    msgs[i % msgs.size],
                    color = Color.White.copy(alpha = 0.95f * state.dmOpacity),
                    fontSize = state.dmSize.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.22f * state.dmOpacity), RoundedCornerShape(4.dp)).padding(horizontal = 3.dp),
                )
            }
        }
    }
}

@Composable
fun LiveDanmakuOverlay(lines: List<String>, state: AppState, modifier: Modifier) {
    val progress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    progress.value = (progress.value + dt * 0.22f) % 1f
                }
                last = now
            }
        }
    }
    val area = (state.dmArea.coerceIn(1, 4)) / 4f
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        val w = maxWidth
        val h = maxHeight
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wPx = with(density) { w.toPx() }
        val visible = remember(lines) { lines.takeLast(14) }
        visible.forEachIndexed { i, line ->
            val lane = ((i * 37) % 100) / 100f
            val top = h * (0.04f + lane * 0.90f * area)
            val speed = 0.75f + (i % 5) * 0.08f
            Box(
                Modifier
                    .offset(y = top)
                    .graphicsLayer {
                        val xf = 1.05f - ((progress.value * speed + i * 0.13f) % 1f) * 1.25f
                        translationX = wPx * xf
                    },
            ) {
                PText(
                    line,
                    color = Color.White.copy(alpha = 0.95f * state.dmOpacity),
                    fontSize = state.dmSize.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.22f * state.dmOpacity), RoundedCornerShape(4.dp)).padding(horizontal = 3.dp),
                )
            }
        }
    }
}



private fun danmakuFailureText(f: dtv.mobile.repo.DanmakuFailure): String = when (f) {
    dtv.mobile.repo.DanmakuFailure.Network -> "网络异常"
    dtv.mobile.repo.DanmakuFailure.Http -> "服务异常"
    dtv.mobile.repo.DanmakuFailure.Authentication -> "认证失败"
    dtv.mobile.repo.DanmakuFailure.Protocol -> "连接超时"
    dtv.mobile.repo.DanmakuFailure.RoomUnavailable -> "直播间不可用"
    dtv.mobile.repo.DanmakuFailure.RateLimited -> "请求过于频繁"
    dtv.mobile.repo.DanmakuFailure.Unknown -> "未知错误"
}

/** Miuix symbol icons for the player controls when the Miuix style is active. */
@Composable
internal fun miuixOr(standard: androidx.compose.ui.graphics.vector.ImageVector, miuix: androidx.compose.ui.graphics.vector.ImageVector): androidx.compose.ui.graphics.vector.ImageVector =
    if (LocalMiuixStyle.current) miuix else standard

internal fun miuixSym(name: String): androidx.compose.ui.graphics.vector.ImageVector = when (name) {
    "volume_up" -> MiuixIcons.Symbol.MxVolumeUp.toImageVector()
    "volume_off" -> MiuixIcons.Symbol.MxVolumeOff.toImageVector()
    "play" -> MiuixIcons.Symbol.MxPlay.toImageVector()
    "pause" -> MiuixIcons.Symbol.MxPause.toImageVector()
    "settings" -> MiuixIcons.Symbol.MxSettings.toImageVector()
    "refresh" -> MiuixIcons.Symbol.MxRefresh.toImageVector()
    "fullscreen" -> MiuixIcons.Symbol.MxFullScreen.toImageVector()
    "back" -> MiuixIcons.Symbol.MxBack.toImageVector()
    "fav" -> MiuixIcons.Symbol.MxFavorites.toImageVector()
    "fav_fill" -> MiuixIcons.Symbol.MxFavoritesFill.toImageVector()
    "brightness" -> MiuixIcons.Symbol.MxDisplayBrightness.toImageVector()
    "close" -> MiuixIcons.Symbol.MxClose.toImageVector()
    else -> MiuixIcons.Symbol.MxSettings.toImageVector()
}

/** Player overlay helpers: Miuix components when the Miuix style is active. */
@Composable
private fun PText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (LocalMiuixStyle.current) {
        top.yukonga.miuix.kmp.basic.Text(
            text = text, modifier = modifier,
            color = if (color == Color.Unspecified) top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurface else color,
            fontSize = if (fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) 14.sp else fontSize,
            fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines,
        )
    } else {
        Text(text, modifier = modifier, color = color, fontSize = if (fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) 14.sp else fontSize, fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines)
    }
}

/** Miuix Card (dark scrim colour) replacing Material Surface in the Miuix player overlays. */
@Composable
private fun PScrim(
    modifier: Modifier = Modifier,
    corner: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    if (LocalMiuixStyle.current) {
        top.yukonga.miuix.kmp.basic.Card(
            modifier = modifier,
            cornerRadius = corner,
            insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
            colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
                color = Color.Black.copy(alpha = 0.55f),
                contentColor = Color.White,
            ),
        ) { content() }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(corner),
            color = Color.Black.copy(alpha = 0.55f), tonalElevation = 0.dp, shadowElevation = 0.dp,
        ) { content() }
    }
}

@Composable
private fun PTextButton(text: String, onClick: () -> Unit) {
    if (LocalMiuixStyle.current) {
        top.yukonga.miuix.kmp.basic.TextButton(text = text, onClick = onClick)
    } else {
        TextButton(onClick = onClick) { Text(text) }
    }
}
