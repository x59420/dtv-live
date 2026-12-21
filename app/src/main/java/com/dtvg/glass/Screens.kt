@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.dtvg.glass

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.heightIn
import com.kyant.backdrop.effects.blur
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.VolumeOff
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
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.LinearProgressIndicator as MaterialLinearProgressIndicator
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun groupIdx(sel: Int, groups: List<CategoryGroup>) = sel.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
fun cateIdx(sel: Int, group: CategoryGroup) = sel.coerceIn(0, (group.cates.size - 1).coerceAtLeast(0))

// ---------------- Player ----------------
@Composable
fun PlayerScreen(state: AppState, onExit: () -> Unit) {
    // Dispatch only: the Miuix interface wraps the player in MiuixPlayerStyle
    // (LocalMiuixStyle=true) and gets the complete Miuix shell; the Material
    // interface does not and gets the complete Material shell. The two shells
    // share no layout, colour or type spec -- only the pure playback logic in
    // PlayerLogic / rememberPlayerLogic below (stream loading, exoPlayer
    // lifecycle, danmaku connection; no UI of any kind).
    val s = state.currentStreamer ?: return
    val logic = rememberPlayerLogic(state, s)
    if (LocalMiuixStyle.current) {
        MiuixPlayerScreen(state, s, logic, onExit)
    } else {
        MaterialPlayerScreen(state, s, logic, onExit)
    }
}

/** Pure playback state/logic shared by the two player shells. Holds every
 * player state field plus the stream reload/refresh and HUD-timing actions;
 * contains no layout, colour, typography or component of either style.
 * One instance per streamer key (see rememberPlayerLogic). */
private class PlayerLogic(
    val state: AppState,
    val streamer: Streamer,
    val scope: kotlinx.coroutines.CoroutineScope,
    val ctx: android.content.Context,
    val sysControls: SystemControls,
) {
    var showSheet by mutableStateOf(false)
    var showDanmaku by mutableStateOf(state.danmakuOn)
    // System-style on-screen indicator for the brightness/volume drag: picture
    // in the middle, icon + progress bar. (kind 0 = brightness, 1 = volume)
    var hudLevel by mutableStateOf<Float?>(null)
    var hudKind by mutableStateOf(0)
    var hudSeq by mutableStateOf(0)
    var streamUrl by mutableStateOf<String?>(null)
    var streamError by mutableStateOf<String?>(null)
    // One http retry per room for the CDN-host '_' IDN failure (StreamPlayer
    // reports it as "__retry_http__:<url>"); never shown to the user as text.
    var httpRetried by mutableStateOf(false)
    var streamLoading by mutableStateOf(true)
    var exoPlayer by mutableStateOf<androidx.media3.common.Player?>(null)
    var playbackOptions by mutableStateOf<dtv.mobile.repo.PlaybackOptions?>(null)
    var selectedLine by mutableStateOf<String?>(null)
    var selectedQuality by mutableStateOf<String?>(null)
    var paused by mutableStateOf(false)
    var autoPaused by mutableStateOf(false)
    var muted by mutableStateOf(false)
    var videoAspect by mutableStateOf<Float?>(null)
    // The video control buttons auto-hide 5s after the last touch; tapping
    // the picture toggles them at once.
    var controlsVisible by mutableStateOf(true)
    var controlsTick by androidx.compose.runtime.mutableIntStateOf(0)
    val liveDanmaku = androidx.compose.runtime.mutableStateListOf<String>()
    // (user, content) pairs for the list under a landscape stream, like the upstream overlay
    val liveDanmakuList = androidx.compose.runtime.mutableStateListOf<Pair<String, String>>()
    var danmakuError by mutableStateOf<String?>(null)
    var danmakuConnected by mutableStateOf(false)
    var danmakuPhase by mutableStateOf<String?>(null)
    var danmakuRetry by mutableStateOf(0)
    // Picture-in-picture must show the picture only. Refreshed every
    // composition by rememberPlayerLogic (state.inPiP can lag one frame if
    // the activity was recreated on the transition, so the activity itself
    // is consulted too).
    var inPip by mutableStateOf(false)

    fun sanitizeStreamError(msg: String?): String {
        val m = msg?.trim().orEmpty()
        // Raw stream URLs / internal retry markers are not user-facing errors.
        return if (m.isEmpty() || m.contains("://") || m.startsWith("__")) "播放失败，请重试" else m
    }

    fun pokeControls() { controlsTick += 1 }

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

    fun reloadWith(line: String?, quality: String?) {
        selectedLine = line; selectedQuality = quality
        streamLoading = true; streamError = null; streamUrl = null
        scope.launch {
            val r = state.api.resolvePlaybackWith(streamer.platform, streamer.roomId, quality, line)
            r.onSuccess { streamUrl = it; streamLoading = false }
                .onFailure { streamError = it.message ?: "播放地址获取失败"; streamLoading = false }
        }
    }

    fun refreshStream() {
        streamLoading = true
        streamError = null
        streamUrl = null
        scope.launch {
            val options = state.api.fetchPlaybackOptions(streamer.platform, streamer.roomId)
            playbackOptions = options
            if (selectedLine == null) selectedLine = options?.defaultLineId
            if (selectedQuality == null) selectedQuality = options?.defaultQualityId
            val result = if (selectedLine != null || selectedQuality != null) {
                state.api.resolvePlaybackWith(streamer.platform, streamer.roomId, selectedQuality, selectedLine)
            } else {
                state.api.resolvePlaybackUrl(streamer.platform, streamer.roomId)
            }
            result.onSuccess { streamUrl = it; streamLoading = false; paused = false }
                .onFailure { streamError = it.message ?: "播放地址获取失败"; streamLoading = false }
        }
    }
}

/** Shared pure-logic effects for both player shells: stream URL loading,
 * exoPlayer foreground/background lifecycle, danmaku connection, control
 * auto-hide timing and the fullscreen system effect. Renders nothing. */
@Composable
private fun rememberPlayerLogic(state: AppState, s: Streamer): PlayerLogic {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sysControls = remember(ctx) { SystemControls(ctx) }
    val scope = rememberCoroutineScope()
    val logic = remember(s.key) { PlayerLogic(state, s, scope, ctx, sysControls) }
    logic.inPip = state.inPiP || (ctx as? android.app.Activity)?.isInPictureInPictureMode == true
    LaunchedEffect(s.key) { state.layoutSeg = state.defaultRatio; state.dmArea = state.defaultDmArea }
    LaunchedEffect(logic.controlsVisible, logic.controlsTick) {
        if (logic.controlsVisible) {
            kotlinx.coroutines.delay(5000)
            logic.controlsVisible = false
        }
    }
    // Entering fullscreen shows the controls and restarts the auto-hide
    // countdown; leaving it restores the always-visible portrait chrome.
    LaunchedEffect(state.playerFullscreen) {
        logic.controlsVisible = true
        logic.pokeControls()
    }
    androidx.compose.runtime.LaunchedEffect(s.key) { DebugLog.append(ctx, "PLAYER enter ${s.key} ${s.name}") }
    LaunchedEffect(s.key, state.useRealStream) {
        if (!state.useRealStream) {
            logic.streamLoading = false
            logic.streamError = null
            logic.streamUrl = null
            return@LaunchedEffect
        }
        logic.streamLoading = true
        logic.streamError = null
        val options = state.api.fetchPlaybackOptions(s.platform, s.roomId)
        logic.playbackOptions = options
        logic.selectedLine = options?.defaultLineId
        logic.selectedQuality = options?.defaultQualityId
        val result = if (logic.selectedLine != null || logic.selectedQuality != null) {
            state.api.resolvePlaybackWith(s.platform, s.roomId, logic.selectedQuality, logic.selectedLine)
        } else {
            state.api.resolvePlaybackUrl(s.platform, s.roomId)
        }
        result.onSuccess { logic.streamUrl = it; logic.streamLoading = false }
            .onFailure { logic.streamError = it.message ?: "播放地址获取失败"; logic.streamLoading = false }
    }
    LaunchedEffect(s.key, logic.showDanmaku, logic.danmakuRetry, state.appInForeground) {
        if (!logic.showDanmaku) return@LaunchedEffect
        // Same trigger conditions as the upstream player: only while foreground and live.
        if (!state.appInForeground || !s.isLive) return@LaunchedEffect
        logic.danmakuError = null
        logic.danmakuConnected = false
        logic.danmakuPhase = null
        try {
            state.api.danmakuEvents(s.platform, s.roomId).collect { ev ->
                logic.danmakuPhase = ev.phase.name
                // A failure carried by a Reconnecting event is for the session that just ended;
                // once the new session is Ready (or messages arrive) it is no longer an error.
                if (ev.phase == dtv.mobile.repo.DanmakuPhase.Ready) {
                    logic.danmakuError = null
                } else if (ev.failure != null && ev.phase == dtv.mobile.repo.DanmakuPhase.Degraded) {
                    // The supervisor reconnects on its own; only surface a failure
                    // once it has degraded (repeated startup failures), not on
                    // every transient reconnect.
                    logic.danmakuError = "弹幕连接失败：${danmakuFailureText(ev.failure)}"
                }
                val line = ev.message?.content
                if (!line.isNullOrBlank()) {
                    logic.danmakuError = null
                    if (!logic.danmakuConnected) {
                        logic.danmakuConnected = true
                        DebugLog.append(ctx, "danmaku connected ${s.key}")
                    }
                    if (!state.isBlockedDanmaku(line)) {
                        logic.liveDanmaku.add(line)
                        while (logic.liveDanmaku.size > 60) logic.liveDanmaku.removeAt(0)
                        val user = ev.message?.user?.trim().orEmpty()
                        logic.liveDanmakuList.add(user to line)
                        while (logic.liveDanmakuList.size > 200) logic.liveDanmakuList.removeAt(0)
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            logic.danmakuError = t.message ?: t.javaClass.simpleName
            DebugLog.append(ctx, "danmaku error ${s.key}: ${t.stackTraceToString()}")
        }
    }
    androidx.compose.runtime.DisposableEffect(s.key) {
        onDispose { PlaybackBridge.player = null }
    }
    LaunchedEffect(state.appInForeground, state.allowBackground, logic.exoPlayer != null, s.key) {
        val p = logic.exoPlayer ?: return@LaunchedEffect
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
            logic.paused = true
            logic.autoPaused = true
        } else if (state.appInForeground && logic.autoPaused) {
            p.play()
            logic.paused = false
            logic.autoPaused = false
        }
    }
    // Landscape streams rotate to landscape in fullscreen; portrait streams stay portrait.
    val landscapeVideo = (logic.videoAspect ?: (16f / 9f)) >= 1f
    dtv.mobile.ui.system.FullscreenEffect(
        enabled = state.playerFullscreen,
        landscapeVideo = landscapeVideo,
    )
    return logic
}

/** Complete Miuix player shell: own video stage, glass top capsule / title
 * pill, side control columns, loading/error arrangement, gesture HUD and
 * settings sheet. Renders no Material component, colour or type spec. */
@Composable
private fun MiuixPlayerScreen(state: AppState, s: Streamer, logic: PlayerLogic, onExit: () -> Unit) {
    val landscapeVideo = (logic.videoAspect ?: (16f / 9f)) >= 1f
    // Brightness (left) / volume (right) drags live on the video surface only, so scrolling
    // the danmaku list below a landscape stream never triggers them (split layout).
    val videoGestures: Modifier = if (logic.inPip) Modifier else Modifier.pointerInput(s.key) {
        detectDragGestures(
            onDrag = { change, amount ->
                change.consume()
                if (!logic.controlsVisible) logic.controlsVisible = true
                logic.pokeControls()
                // only vertical drags do anything now (left half brightness, right half volume);
                // horizontal seek gestures were removed
                if (kotlin.math.abs(amount.y) < kotlin.math.abs(amount.x)) return@detectDragGestures
                if (change.position.x < size.width / 2f) {
                    val next = (logic.sysControls.currentBrightness() - amount.y / size.height * 1.2f)
                    logic.sysControls.setBrightness(next)
                    logic.hudLevelShow(0, logic.sysControls.currentBrightness())
                } else {
                    val next = (logic.sysControls.currentVolume() - amount.y / size.height * 1.2f)
                    logic.sysControls.setVolume(next)
                    if (logic.muted) logic.muted = false
                    logic.exoPlayer?.volume = 1f
                    logic.hudLevelShow(1, logic.sysControls.currentVolume())
                }
            },
        )
    }
    // Keyed on fullscreen: a fresh backdrop forces a full re-record at the new
    // size/orientation. Reusing the landscape recording after exiting
    // fullscreen left the top buttons sampling a stale, half-height texture
    // (lower half black).
    val playerBackdrop = androidx.compose.runtime.key(state.playerFullscreen) {
        top.yukonga.miuix.kmp.blur.rememberLayerBackdrop(
            backgroundColor = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface,
        )
    }
    // video-only recording for the glass control buttons: excludes the buttons
    // themselves (docs: record opaque background without the glass surface).
    // Recorded over the full screen (see the wrapper below) so buttons above
    // the split-layout video still sample a real texture, not the black fill.
    val videoBackdrop = androidx.compose.runtime.key(state.playerFullscreen, landscapeVideo) {
        top.yukonga.miuix.kmp.blur.rememberLayerBackdrop(
            backgroundColor = if (state.playerFullscreen) Color.Black
                else top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface,
        )
    }
    @Composable
    fun MiuixLeftControls() {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Column.spacedBy also adds a 10dp gap after the spacer, so 30dp + gap makes
            // the left column the same total height as the right one (150dp); centred,
            // mute then lines up with refresh and play/pause with fullscreen.
            if (logic.videoAspect != null && logic.videoAspect!! >= 1f) Spacer(Modifier.height(30.dp))
            MiuixPlayerFab(
                miuixSym(if (logic.muted) "volume_off" else "volume_up"),
                if (logic.muted) "取消静音" else "静音",
                tint = if (logic.muted) Color(0xFFFF2D55) else Color.White, backdrop = videoBackdrop,
            ) {
                logic.pokeControls()
                logic.muted = !logic.muted
                val p = logic.exoPlayer
                if (p != null) p.volume = if (logic.muted) 0f else 1f
            }
            MiuixPlayerFab(
                miuixSym(if (logic.paused) "play" else "pause"),
                if (logic.paused) "播放" else "暂停",
                tint = Color.Unspecified, backdrop = videoBackdrop,
            ) {
                logic.pokeControls()
                logic.paused = !logic.paused
                val p = logic.exoPlayer
                if (p != null) { if (logic.paused) p.pause() else p.play() }
            }
        }
    }
    @Composable
    fun MiuixRightControls() {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MiuixPlayerFab(miuixSym("settings"), "设置", tint = Color.Unspecified, backdrop = videoBackdrop) { logic.pokeControls(); logic.showSheet = true }
            MiuixPlayerFab(miuixSym("refresh"), "刷新", tint = Color.Unspecified, backdrop = videoBackdrop) { logic.pokeControls(); logic.refreshStream() }
            if (logic.videoAspect != null && logic.videoAspect!! >= 1f) {
                MiuixPlayerFab(miuixSym("fullscreen"), "全屏", tint = Color.Unspecified, backdrop = videoBackdrop) {
                    logic.pokeControls()
                    state.playerFullscreen = !state.playerFullscreen
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).miuixLayerBackdrop(playerBackdrop),
    ) {
        // 16:9 or 4:3 or full aspect surface
        val aspect = when (state.layoutSeg) { "16:9" -> 16f / 9f; "4:3" -> 4f / 3f; else -> null }
        // Landscape streams watched in portrait: video pinned to the top at 16:9 and the
        // danmaku shown as a list underneath instead of scrolling over the video.
        val splitLayout = !logic.inPip && !state.playerFullscreen && landscapeVideo && aspect == null
        // keep the picture clear of the status bar, the avatar/name bar and the title pill
        val splitTop = androidx.compose.foundation.layout.WindowInsets.statusBars
            .asPaddingValues().calculateTopPadding() + 100.dp
        val videoModifier = when {
            splitLayout -> Modifier.fillMaxWidth().padding(top = splitTop).aspectRatio(16f / 9f).align(Alignment.TopCenter)
            aspect != null -> Modifier.fillMaxWidth().aspectRatio(aspect).align(Alignment.Center)
            else -> Modifier.fillMaxSize()
        }
        Box(Modifier.fillMaxSize().miuixLayerBackdrop(videoBackdrop)) {
        Box(
            modifier = videoModifier
                .then(videoGestures)
                .pointerInput(s.key) {
                    detectTapGestures(
                        onTap = {
                            logic.controlsVisible = !logic.controlsVisible
                            logic.pokeControls()
                        },
                        onDoubleTap = {
                            logic.pokeControls()
                            logic.paused = !logic.paused
                            val p = logic.exoPlayer
                            if (p != null) { if (logic.paused) p.pause() else p.play() }
                        },
                    )
                },
        ) {
            val currentUrl = logic.streamUrl
            if (currentUrl != null) {
                dtv.mobile.ui.player.StreamPlayer(
                    url = currentUrl,
                    fullscreen = state.playerFullscreen,
                    liveMode = true,
                    zoomToFill = false,
                    onVideoAspectRatioChanged = { logic.videoAspect = it },
                    onError = { msg ->
                        if (msg.startsWith("__retry_http__:") && !logic.httpRetried) {
                            // Play the http variant instead of displaying the
                            // marker+URL as an error over a black picture.
                            logic.httpRetried = true
                            logic.streamError = null
                            logic.streamLoading = false
                            logic.streamUrl = msg.removePrefix("__retry_http__:")
                        } else {
                            logic.streamError = logic.sanitizeStreamError(msg)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onControllerReady = { logic.exoPlayer = it; PlaybackBridge.player = it },
                )
            } else {
                RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x99000000)))))
            }
            if (!logic.inPip) {
            if (!state.useRealStream) {
                Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 12.dp)) {
                    top.yukonga.miuix.kmp.basic.Text("已关闭真实直播流（演示模式）", color = Color.White.copy(alpha = 0.7f), style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2)
                }
            } else if (logic.streamLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    top.yukonga.miuix.kmp.basic.Text("加载播放地址中…", color = Color.White, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1)
                }
            } else if (logic.streamError != null && logic.streamUrl == null) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    top.yukonga.miuix.kmp.basic.Text("播放失败", color = Color.White, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                    top.yukonga.miuix.kmp.basic.Text(logic.sanitizeStreamError(logic.streamError), color = Color.White.copy(alpha = 0.75f), style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    top.yukonga.miuix.kmp.basic.TextButton(text = "重试", onClick = {
                        logic.streamLoading = true; logic.streamError = null; logic.streamUrl = null
                        logic.scope.launch {
                            val r = state.api.resolvePlaybackUrl(s.platform, s.roomId)
                            r.onSuccess { logic.streamUrl = it; logic.streamLoading = false }
                                .onFailure { logic.streamError = it.message ?: "播放地址获取失败"; logic.streamLoading = false }
                        }
                    })
                }
            } else if (logic.streamError != null && logic.streamUrl != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // Error over a playing picture: generic text + retry, never
                    // the raw stream address.
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        top.yukonga.miuix.kmp.basic.Text(logic.sanitizeStreamError(logic.streamError), color = Color.White, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1)
                        top.yukonga.miuix.kmp.basic.TextButton(text = "重试", onClick = { logic.httpRetried = false; logic.refreshStream() })
                    }
                }
            }
            }
            if (!logic.inPip && s.isLive && logic.showDanmaku && !splitLayout) {
                if (!state.useRealStream) {
                    // explicit demo mode: simulated danmaku
                    SimulatedDanmaku(state, s, Modifier.fillMaxSize())
                } else if (logic.liveDanmaku.isNotEmpty()) {
                    LiveDanmakuOverlay(logic.liveDanmaku, state, Modifier.fillMaxSize())
                } else {
                    val phase = logic.danmakuPhase
                    val msg = when {
                        logic.danmakuError != null -> logic.danmakuError!!
                        phase == "Reconnecting" -> "弹幕重连中…"
                        phase == "Degraded" -> "弹幕已降级，可能收不到消息"
                        else -> "弹幕连接中…"
                    }
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        top.yukonga.miuix.kmp.basic.Text(msg, color = Color.White.copy(alpha = 0.7f), style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2)
                        if (logic.danmakuError != null || phase == "Reconnecting" || phase == "Degraded") {
                            top.yukonga.miuix.kmp.basic.TextButton(text = "重试", onClick = { logic.danmakuRetry += 1 })
                        }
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
                if (logic.controlsVisible) {
                    Box(Modifier.align(Alignment.CenterStart).padding(start = 12.dp)) { MiuixLeftControls() }
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) { MiuixRightControls() }
                }
            }
            Box(
                Modifier.align(Alignment.TopStart).fillMaxSize().padding(top = splitTop + splitVideoHeight),
            ) {
                DanmakuListPanel(
                    lines = logic.liveDanmakuList,
                    state = state,
                    showDanmaku = logic.showDanmaku,
                    phase = logic.danmakuPhase,
                    error = logic.danmakuError,
                    useRealStream = state.useRealStream,
                    onRetry = { logic.danmakuRetry += 1 },
                )
            }
        }
        // Top chrome (back / name / heart, title pill): landscape fullscreen
        // syncs with the tap/countdown controlsVisible, portrait always shows it.
        val topChromeVisible = !state.playerFullscreen || !landscapeVideo || logic.controlsVisible
        if (state.playerFullscreen && !logic.inPip && topChromeVisible) {
            top.yukonga.miuix.kmp.glass.GlassCard(
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp),
                cornerRadius = 999.dp, // pill
                insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
                colors = top.yukonga.miuix.kmp.glass.GlassCardDefaults.colors(
                    color = Color.Black.copy(alpha = 0.55f),
                    contentColor = Color.White,
                ),
            ) { top.yukonga.miuix.kmp.basic.Text("全屏播放中", color = Color.White, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
        }
        if (!logic.inPip && topChromeVisible) {
        // top controls: glass capsule
        Row(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            top.yukonga.miuix.kmp.glass.GlassIconButton(onClick = onExit, backdrop = videoBackdrop) {
                MiuixIcon(miuixSym("back"), contentDescription = "返回", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            val hostText = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceContainer
            val hostSub = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary
            val followedNow = state.isFollowed(s)
            val heartScale = remember { androidx.compose.animation.core.Animatable(1f) }
            var heartNonce by remember { mutableStateOf(0) }
            val heartPopSpec = top.yukonga.miuix.kmp.glass.GlassMotion.scaleIn<Float>()
            LaunchedEffect(heartNonce) {
                if (heartNonce > 0) {
                    heartScale.snapTo(0.6f)
                    heartScale.animateTo(1f, heartPopSpec)
                }
            }
            val heartIcon = miuixSym(if (followedNow) "fav_fill" else "fav")
            val heartTint = if (followedNow) Color(0xFFFF2D55) else hostText
            // Adaptive-width capsule (never stretched across the screen, in
            // either orientation): avatar + name/status + follow heart at
            // the capsule's right edge with standard inside margins. No
            // separate heart button outside the capsule.
            top.yukonga.miuix.kmp.glass.GlassCard(
                modifier = Modifier.height(44.dp)
                    .widthIn(max = 320.dp),
                cornerRadius = 22.dp,
                insideMargin = androidx.compose.foundation.layout.PaddingValues(start = 6.dp, end = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RemoteImage(s.avatar, s.key, s.name, Modifier.size(32.dp).clip(CircleShape))
                    Column(Modifier.weight(1f, fill = false)) {
                        top.yukonga.miuix.kmp.basic.Text(s.name, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2, color = hostText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        top.yukonga.miuix.kmp.basic.Text(if (s.isLive) "直播中 · ${formatViewerText(s.viewer)}" else "未开播", style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2, color = hostSub, maxLines = 1)
                    }
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape).clickable {
                            heartNonce += 1
                            state.toggleFollow(s)
                            logic.pokeControls()
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        MiuixIcon(
                            heartIcon,
                            contentDescription = if (followedNow) "取消关注" else "关注",
                            tint = heartTint,
                            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = heartScale.value; scaleY = heartScale.value },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
        // title pill
        Row(
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 64.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.glass.GlassCard(
                cornerRadius = 999.dp,
                insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                top.yukonga.miuix.kmp.basic.Text(s.title, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1, color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceContainer, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!splitLayout && logic.controlsVisible) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 12.dp)) { MiuixLeftControls() }
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) { MiuixRightControls() }
        }
        // gesture indicator: brightness / volume, centred on the picture (system style)
        val level = logic.hudLevel
        if (level != null && !logic.inPip) {
            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
            val surfaceModifier = if (splitLayout) {
                Modifier.align(Alignment.TopStart).padding(top = splitTop).fillMaxWidth()
                    .height(cfg.screenWidthDp.dp * 9f / 16f)
            } else Modifier.align(Alignment.Center).fillMaxWidth().height(120.dp)
            Box(surfaceModifier, contentAlignment = Alignment.Center) {
                top.yukonga.miuix.kmp.glass.GlassCard(
                    cornerRadius = 16.dp,
                    insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    colors = top.yukonga.miuix.kmp.glass.GlassCardDefaults.colors(
                        color = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiuixIcon(
                            imageVector = when {
                                logic.hudKind == 0 -> miuixSym("brightness")
                                level <= 0f -> miuixSym("volume_off")
                                else -> miuixSym("volume_up")
                            },
                            contentDescription = if (logic.hudKind == 0) "亮度" else "音量",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                        // 140dp is the HUD width; track/height/colours are the component's defaults
                        top.yukonga.miuix.kmp.basic.LinearProgressIndicator(
                            progress = { level },
                            modifier = Modifier.width(140.dp),
                        )
                    }
                }
            }
        }
        }
    }
        if (logic.showSheet && !logic.inPip) {
            // Half-screen open, handle pulls up to expand: the cap lives
            // here so the drag-handle overlay below and the settings
            // content share it. Read inside layout/pointer code only,
            // never in composition, so dragging does not recompose.
            val sheetScreenHeightDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat()
            val sheetHalfCapDp = (sheetScreenHeightDp * 0.5f - 72f).coerceAtLeast(160f)
            val sheetMaxCapDp = (sheetScreenHeightDp * 0.86f - 72f).coerceAtLeast(sheetHalfCapDp + 80f)
            val sheetCapDp = remember(sheetHalfCapDp) { mutableFloatStateOf(sheetHalfCapDp) }
            val sheetDensity = androidx.compose.ui.platform.LocalDensity.current
            val sheetExpandScope = rememberCoroutineScope()
            top.yukonga.miuix.kmp.glass.GlassBottomSheet(
                show = true,
                onDismissRequest = { logic.showSheet = false },
                backdrop = playerBackdrop,
                title = "播放设置",
                headerBottomContent = {
                    // Transparent strip over the official drag-handle area
                    // (full width, 24dp, above the title row). It only
                    // takes upward drags to expand the sheet 1:1;
                    // downward drags are left unconsumed so the official
                    // handle drag-to-close underneath still runs.
                    Box(Modifier.fillMaxWidth().height(0.dp)) {
                        Box(
                            Modifier.offset(y = (-62).dp).fillMaxWidth().requiredHeight(24.dp)
                                .pointerInput(sheetHalfCapDp, sheetMaxCapDp) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val down = awaitPointerEvent().changes
                                                .firstOrNull { it.pressed } ?: continue
                                            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                                            tracker.addPosition(down.uptimeMillis, down.position)
                                            var lastY = down.position.y
                                            var totalDy = 0f
                                            var expanding = false
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes
                                                    .firstOrNull { it.id == down.id } ?: break
                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                if (!change.pressed) break
                                                val dy = change.position.y - lastY
                                                lastY = change.position.y
                                                totalDy += dy
                                                if (!expanding && totalDy < -viewConfiguration.touchSlop) {
                                                    expanding = true
                                                    val growDp = -totalDy / sheetDensity.density
                                                    sheetCapDp.floatValue =
                                                        (sheetCapDp.floatValue + growDp)
                                                            .coerceAtMost(sheetMaxCapDp)
                                                } else if (expanding) {
                                                    val growDp = -dy / sheetDensity.density
                                                    sheetCapDp.floatValue =
                                                        (sheetCapDp.floatValue + growDp)
                                                            .coerceIn(sheetHalfCapDp, sheetMaxCapDp)
                                                }
                                                if (expanding) change.consume()
                                            }
                                            // Settle a part-grown sheet like before:
                                            // fling up finishes expanding, otherwise
                                            // back to half. Fully expanded is left
                                            // alone; pulling down closes via the
                                            // official handle, never back to half.
                                            if (expanding &&
                                                sheetCapDp.floatValue > sheetHalfCapDp &&
                                                sheetCapDp.floatValue < sheetMaxCapDp
                                            ) {
                                                val target =
                                                    if (tracker.calculateVelocity().y < 0f) sheetMaxCapDp
                                                    else sheetHalfCapDp
                                                sheetExpandScope.launch {
                                                    androidx.compose.animation.core.animate(
                                                        initialValue = sheetCapDp.floatValue,
                                                        targetValue = target,
                                                        animationSpec = top.yukonga.miuix.kmp.anim.folmeSpring(damping = 0.85f, response = 0.35f),
                                                    ) { value, _ -> sheetCapDp.floatValue = value }
                                                }
                                            }
                                        }
                                    }
                                },
                        )
                    }
                },
            ) {
                MiuixPlayerSettings(
                    state, { logic.showSheet = false }, logic.playbackOptions, logic.selectedLine, logic.selectedQuality, logic::reloadWith,
                    capDp = sheetCapDp,
                    backdrop = playerBackdrop,
                    showDanmaku = logic.showDanmaku,
                    onShowDanmakuChange = { on ->
                        logic.showDanmaku = on
                        state.danmakuOn = on
                        state.persist()
                    },
                )
            }
        }
    }
}

/** Complete Material player shell: own video stage, top title row over a
 * scrim, bottom floating-toolbar controls, loading/error arrangement,
 * gesture HUD and settings sheet. No Miuix component and no glass sampling
 * layer is created or attached here. */
@Composable
private fun MaterialPlayerScreen(state: AppState, s: Streamer, logic: PlayerLogic, onExit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val landscapeVideo = (logic.videoAspect ?: (16f / 9f)) >= 1f
    // Brightness (left) / volume (right) drags live on the video surface only, so scrolling
    // the danmaku list below a landscape stream never triggers them (split layout).
    val videoGestures: Modifier = if (logic.inPip) Modifier else Modifier.pointerInput(s.key) {
        detectDragGestures(
            onDrag = { change, amount ->
                change.consume()
                if (!logic.controlsVisible) logic.controlsVisible = true
                logic.pokeControls()
                // only vertical drags do anything now (left half brightness, right half volume);
                // horizontal seek gestures were removed
                if (kotlin.math.abs(amount.y) < kotlin.math.abs(amount.x)) return@detectDragGestures
                if (change.position.x < size.width / 2f) {
                    val next = (logic.sysControls.currentBrightness() - amount.y / size.height * 1.2f)
                    logic.sysControls.setBrightness(next)
                    logic.hudLevelShow(0, logic.sysControls.currentBrightness())
                } else {
                    val next = (logic.sysControls.currentVolume() - amount.y / size.height * 1.2f)
                    logic.sysControls.setVolume(next)
                    if (logic.muted) logic.muted = false
                    logic.exoPlayer?.volume = 1f
                    logic.hudLevelShow(1, logic.sysControls.currentVolume())
                }
            },
        )
    }
    // Media controls: one bottom control bar. Play/pause is the emphasised
    // primary button in the middle; mute/refresh/settings/fullscreen are
    // tonal buttons.
    @Composable
    fun MaterialBottomControls() {
        // Expressive floating toolbar at component defaults (container
        // colour/shape/elevation/padding); play/pause is the emphasised
        // primary button in the middle.
        HorizontalFloatingToolbar(expanded = true) {
            MaterialPlayerFab(
                if (logic.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                if (logic.muted) "取消静音" else "静音",
                tint = if (logic.muted) Color(0xFFFF2D55) else Color.Unspecified,
                emphasis = false,
            ) {
                logic.pokeControls()
                logic.muted = !logic.muted
                val p = logic.exoPlayer
                if (p != null) p.volume = if (logic.muted) 0f else 1f
            }
            MaterialPlayerFab(Icons.Filled.Refresh, "刷新", tint = Color.Unspecified, emphasis = false) { logic.pokeControls(); logic.refreshStream() }
            MaterialPlayerFab(
                if (logic.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                if (logic.paused) "播放" else "暂停",
                tint = Color.Unspecified,
                emphasis = true,
            ) {
                logic.pokeControls()
                logic.paused = !logic.paused
                val p = logic.exoPlayer
                if (p != null) { if (logic.paused) p.pause() else p.play() }
            }
            MaterialPlayerFab(Icons.Filled.Settings, "设置", tint = Color.Unspecified, emphasis = false) { logic.pokeControls(); logic.showSheet = true }
            if (logic.videoAspect != null && logic.videoAspect!! >= 1f) {
                MaterialPlayerFab(
                    if (state.playerFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    "全屏",
                    tint = Color.Unspecified,
                    emphasis = false,
                ) {
                    logic.pokeControls()
                    state.playerFullscreen = !state.playerFullscreen
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier.fillMaxSize().background(cs.surface),
    ) {
        // 16:9 or 4:3 or full aspect surface
        val aspect = when (state.layoutSeg) { "16:9" -> 16f / 9f; "4:3" -> 4f / 3f; else -> null }
        // Landscape streams watched in portrait: video pinned to the top at 16:9 and the
        // danmaku shown as a list underneath instead of scrolling over the video.
        val splitLayout = !logic.inPip && !state.playerFullscreen && landscapeVideo && aspect == null
        // keep the picture clear of the status bar, the avatar/name bar and the title pill:
        // the title pill's bottom edge sits 100dp below the status bar (64dp offset +
        // 36dp pill), then the Material-standard 16dp gap before the picture
        val splitTop = androidx.compose.foundation.layout.WindowInsets.statusBars
            .asPaddingValues().calculateTopPadding() + 116.dp
        val videoModifier = when {
            splitLayout -> Modifier.fillMaxWidth().padding(top = splitTop).aspectRatio(16f / 9f).align(Alignment.TopCenter)
            aspect != null -> Modifier.fillMaxWidth().aspectRatio(aspect).align(Alignment.Center)
            else -> Modifier.fillMaxSize()
        }
        Box(
            modifier = videoModifier
                .then(videoGestures)
                .pointerInput(s.key) {
                    detectTapGestures(
                        onTap = {
                            logic.controlsVisible = !logic.controlsVisible
                            logic.pokeControls()
                        },
                        onDoubleTap = {
                            logic.pokeControls()
                            logic.paused = !logic.paused
                            val p = logic.exoPlayer
                            if (p != null) { if (logic.paused) p.pause() else p.play() }
                        },
                    )
                },
        ) {
            val currentUrl = logic.streamUrl
            if (currentUrl != null) {
                dtv.mobile.ui.player.StreamPlayer(
                    url = currentUrl,
                    fullscreen = state.playerFullscreen,
                    liveMode = true,
                    zoomToFill = false,
                    onVideoAspectRatioChanged = { logic.videoAspect = it },
                    onError = { msg ->
                        if (msg.startsWith("__retry_http__:") && !logic.httpRetried) {
                            // Play the http variant instead of displaying the
                            // marker+URL as an error over a black picture.
                            logic.httpRetried = true
                            logic.streamError = null
                            logic.streamLoading = false
                            logic.streamUrl = msg.removePrefix("__retry_http__:")
                        } else {
                            logic.streamError = logic.sanitizeStreamError(msg)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onControllerReady = { logic.exoPlayer = it; PlaybackBridge.player = it },
                )
            } else {
                RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x99000000)))))
            }
            if (!logic.inPip) {
            if (!state.useRealStream) {
                Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 112.dp)) {
                    Text("已关闭真实直播流（演示模式）", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                }
            } else if (logic.streamLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("加载播放地址中…", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
            } else if (logic.streamError != null && logic.streamUrl == null) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("播放失败", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(logic.sanitizeStreamError(logic.streamError), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        logic.streamLoading = true; logic.streamError = null; logic.streamUrl = null
                        logic.scope.launch {
                            val r = state.api.resolvePlaybackUrl(s.platform, s.roomId)
                            r.onSuccess { logic.streamUrl = it; logic.streamLoading = false }
                                .onFailure { logic.streamError = it.message ?: "播放地址获取失败"; logic.streamLoading = false }
                        }
                    }) { Text("重试") }
                }
            } else if (logic.streamError != null && logic.streamUrl != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // Error over a playing picture: generic text + retry, never
                    // the raw stream address.
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(logic.sanitizeStreamError(logic.streamError), color = Color.White, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { logic.httpRetried = false; logic.refreshStream() }) { Text("重试") }
                    }
                }
            }
            }
            if (!logic.inPip && s.isLive && logic.showDanmaku && !splitLayout) {
                if (!state.useRealStream) {
                    // explicit demo mode: simulated danmaku
                    SimulatedDanmaku(state, s, Modifier.fillMaxSize())
                } else if (logic.liveDanmaku.isNotEmpty()) {
                    LiveDanmakuOverlay(logic.liveDanmaku, state, Modifier.fillMaxSize())
                } else {
                    val phase = logic.danmakuPhase
                    val msg = when {
                        logic.danmakuError != null -> logic.danmakuError!!
                        phase == "Reconnecting" -> "弹幕重连中…"
                        phase == "Degraded" -> "弹幕已降级，可能收不到消息"
                        else -> "弹幕连接中…"
                    }
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 112.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(msg, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                        if (logic.danmakuError != null || phase == "Reconnecting" || phase == "Degraded") {
                            TextButton(onClick = { logic.danmakuRetry += 1 }) { Text("重试") }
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
                if (logic.controlsVisible) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { MaterialBottomControls() }
                }
            }
            Box(
                Modifier.align(Alignment.TopStart).fillMaxSize().padding(top = splitTop + splitVideoHeight),
            ) {
                DanmakuListPanel(
                    lines = logic.liveDanmakuList,
                    state = state,
                    showDanmaku = logic.showDanmaku,
                    phase = logic.danmakuPhase,
                    error = logic.danmakuError,
                    useRealStream = state.useRealStream,
                    onRetry = { logic.danmakuRetry += 1 },
                )
            }
        }
        // Top chrome (back / name / heart, title pill): landscape fullscreen
        // syncs with the tap/countdown controlsVisible, portrait always shows it.
        val topChromeVisible = !state.playerFullscreen || !landscapeVideo || logic.controlsVisible
        if (state.playerFullscreen && !logic.inPip && topChromeVisible) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp),
                shape = RoundedCornerShape(999.dp), // pill
                color = cs.surfaceContainerHigh,
                shadowElevation = 6.dp,
            ) { Text("全屏播放中", color = cs.onSurface, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
        }
        if (!logic.inPip && topChromeVisible) {
        // top scrim so the title row stays readable over the picture
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(132.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))),
        )
        // top controls: title row
        Row(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // FilledTonal defaults: secondaryContainer / onSecondaryContainer, 24dp icon
            FilledTonalIconButton(onClick = onExit) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            val followedNow = state.isFollowed(s)
            val heartScale = remember { androidx.compose.animation.core.Animatable(1f) }
            var heartNonce by remember { mutableStateOf(0) }
            val heartPopSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
            LaunchedEffect(heartNonce) {
                if (heartNonce > 0) {
                    heartScale.snapTo(0.6f)
                    heartScale.animateTo(1f, heartPopSpec)
                }
            }
            val heartIcon = if (followedNow) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
            val heartTint = if (followedNow) Color(0xFFFF2D55) else cs.onSurfaceVariant
            // Adaptive width (never stretched across the screen): avatar +
            // name/status, then the follow heart right beside the name
            // with the row's standard 8dp spacing — not pushed to the
            // screen's far right edge. Long names ellipsize at the cap.
            Row(
                modifier = Modifier.widthIn(max = 320.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RemoteImage(s.avatar, s.key, s.name, Modifier.size(40.dp).clip(CircleShape))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(
                        s.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (s.isLive) "直播中 · ${formatViewerText(s.viewer)}" else "未开播",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                    )
                }
            }
            // FilledTonal defaults (secondaryContainer); only the followed red is overridden
            FilledTonalIconButton(
                onClick = { heartNonce += 1; state.toggleFollow(s); logic.pokeControls() },
                colors = if (followedNow) IconButtonDefaults.filledTonalIconButtonColors(contentColor = heartTint)
                    else IconButtonDefaults.filledTonalIconButtonColors(),
            ) {
                Icon(
                    heartIcon,
                    contentDescription = "关注",
                    tint = heartTint,
                    modifier = Modifier.graphicsLayer { scaleX = heartScale.value; scaleY = heartScale.value },
                )
            }
        }
        // title pill
        Row(
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 64.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainerHigh,
            ) {
                Text(
                    s.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        if (!splitLayout && logic.controlsVisible) {
            Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            ) { MaterialBottomControls() }
        }
        // gesture indicator: brightness / volume, centred on the picture (system style)
        val level = logic.hudLevel
        if (level != null && !logic.inPip) {
            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
            val surfaceModifier = if (splitLayout) {
                Modifier.align(Alignment.TopStart).padding(top = splitTop).fillMaxWidth()
                    .height(cfg.screenWidthDp.dp * 9f / 16f)
            } else Modifier.align(Alignment.Center).fillMaxWidth().height(120.dp)
            Box(surfaceModifier, contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerHigh,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                logic.hudKind == 0 -> Icons.Filled.BrightnessMedium
                                level <= 0f -> Icons.Filled.VolumeOff
                                else -> Icons.Filled.VolumeUp
                            },
                            contentDescription = if (logic.hudKind == 0) "亮度" else "音量",
                            tint = cs.onSurface,
                            modifier = Modifier.size(36.dp),
                        )
                        // 140dp is the HUD width; track/height/colours are the component's defaults
                        MaterialLinearProgressIndicator(
                            progress = { level },
                            modifier = Modifier.width(140.dp),
                        )
                    }
                }
            }
        }
        }
    }
        if (logic.showSheet && !logic.inPip) {
            val playerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
            MaterialSheetDismissOnCollapse(playerSheetState) { logic.showSheet = false }
            val playerSheetScope = rememberCoroutineScope()
            // Pulling the settings content up expands the half sheet
            // first; without this the scrollable column eats the drag
            // and the sheet never leaves PartiallyExpanded.
            val playerExpandConnection = remember(playerSheetState) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                        // Trigger expansion once, then let the native sheet drag /
                        // content scroll follow the finger: consuming every delta
                        // and re-launching expand() made the sheet chase an
                        // animation instead of the finger (not 规范 behaviour).
                        if (playerSheetState.targetValue == androidx.compose.material3.SheetValue.PartiallyExpanded) {
                            playerSheetScope.launch { playerSheetState.expand() }
                        }
                        return Offset.Zero
                    }
                }
            }
            ModalBottomSheet(
                onDismissRequest = { logic.showSheet = false },
                sheetState = playerSheetState,
                modifier = Modifier.nestedScroll(playerExpandConnection),
            ) {
                Text(
                    "播放设置",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                MaterialPlayerSettings(
                    state, logic.playbackOptions, logic.selectedLine, logic.selectedQuality, logic::reloadWith,
                    showDanmaku = logic.showDanmaku,
                    onShowDanmakuChange = { on ->
                        logic.showDanmaku = on
                        state.danmakuOn = on
                        state.persist()
                    },
                )
            }
        }
    }
}

/** Player control button dispatcher (signature kept for existing callers);
 * each style has its own implementation, icon renderer and pop motion. */
@Composable
fun PlayerFab(icon: ImageVector, label: String, tint: Color = Color.Unspecified, backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null, emphasis: Boolean = false, onClick: () -> Unit) {
    if (LocalMiuixStyle.current) {
        MiuixPlayerFab(icon, label, tint, backdrop, onClick)
    } else {
        MaterialPlayerFab(icon, label, tint, emphasis, onClick)
    }
}

/** Miuix player button: GlassIconButton over the video backdrop, Miuix Icon,
 * GlassMotion scale-in pop when the icon swaps (mute/play). */
@Composable
private fun MiuixPlayerFab(icon: ImageVector, label: String, tint: Color, backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?, onClick: () -> Unit) {
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(icon) {
        pop.snapTo(0.7f)
        pop.animateTo(1f, top.yukonga.miuix.kmp.glass.GlassMotion.scaleIn())
    }
    top.yukonga.miuix.kmp.glass.GlassIconButton(onClick = onClick, backdrop = backdrop) {
        MiuixIcon(
            icon, contentDescription = label,
            tint = if (tint == Color.Unspecified) Color.White else tint,
            modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
        )
    }
}

/** Material player button: Filled (emphasis) / FilledTonal, both at the
 * component-default size (40dp container, 24dp icon) so all five buttons
 * share one centre line inside the 64dp floating toolbar; emphasis is
 * colour only, never a hand-enlarged size. Expressive MotionScheme spatial
 * pop on icon swap. Only the muted red overrides the content colour. */
@Composable
private fun MaterialPlayerFab(icon: ImageVector, label: String, tint: Color, emphasis: Boolean, onClick: () -> Unit) {
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    val popSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(icon) {
        pop.snapTo(0.7f)
        pop.animateTo(1f, popSpec)
    }
    if (emphasis) {
        FilledIconButton(onClick = onClick) {
            Icon(
                icon, contentDescription = label,
                modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
    } else {
        FilledTonalIconButton(
            onClick = onClick,
            colors = if (tint == Color.Unspecified) IconButtonDefaults.filledTonalIconButtonColors()
                else IconButtonDefaults.filledTonalIconButtonColors(contentColor = tint),
        ) {
            Icon(
                icon, contentDescription = label,
                tint = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint,
                modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
    }
}

/** Miuix-version of the player settings sheet: SmallTitle groups, adaptive-width
 * scrollable option labels (basic.TabRow is equal-width and truncates long labels),
 * GlassSegmentedTabRow for two-option groups (quality always separate pills),
 * SwitchPreference inside a Card like
 * the settings page. imePadding keeps the sheet content hugging the keyboard. */
@Composable
private fun MiuixPlayerSettings(
    state: AppState,
    onDismiss: () -> Unit,
    opts: dtv.mobile.repo.PlaybackOptions?,
    selectedLine: String?,
    selectedQuality: String?,
    reload: (String?, String?) -> Unit,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    capDp: androidx.compose.runtime.MutableFloatState,
    showDanmaku: Boolean = true,
    onShowDanmakuChange: (Boolean) -> Unit = {},
) {
    val c = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    val newKwState = androidx.compose.foundation.text.input.rememberTextFieldState()
    // Drawer rule: tall content opens half-screen, the drag handle
    // pulls up to expand, pulling down closes. GlassBottomSheet itself
    // has no half state -- it sizes to content up to the top safe area,
    // so uncapped tall content opened near-fullscreen. The content
    // column is capped (cap state hoisted to the sheet caller, where
    // the handle overlay grows it); content drags only scroll, and at
    // scroll top a downward drag transfers to the sheet's own
    // drag-to-close, expanded or not.
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                val capPx = capDp.floatValue.dp.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(maxHeight = minOf(constraints.maxHeight, capPx)),
                )
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .imePadding()
            .padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        top.yukonga.miuix.kmp.basic.SmallTitle("画面比例")
        MiuixOptionTabs(
            tabs = listOf("自动", "16:9", "4:3"),
            selected = listOf("自动", "16:9", "4:3").indexOf(state.layoutSeg).coerceAtLeast(0),
            backdrop = backdrop,
        ) { state.layoutSeg = listOf("自动", "16:9", "4:3")[it]; state.persist() }
        val o = opts
        if (o != null && o.lines.isNotEmpty()) {
            val line = o.lines.firstOrNull { it.id == selectedLine } ?: o.lines.firstOrNull()
            val qs = line?.qualities.orEmpty()
            if (qs.isNotEmpty()) {
                top.yukonga.miuix.kmp.basic.SmallTitle("清晰度")
                MiuixOptionTabs(
                    tabs = qs.map { it.label },
                    selected = qs.indexOfFirst { it.id == selectedQuality }.coerceAtLeast(0),
                    backdrop = backdrop,
                    // Quality labels can be long and must look like the other
                    // groups in this sheet even when only two are offered:
                    // separate glass pills, never the joined segmented track.
                    separatePills = true,
                ) { reload(selectedLine, qs.getOrNull(it)?.id) }
            }
            top.yukonga.miuix.kmp.basic.SmallTitle("线路")
            MiuixOptionTabs(
                tabs = o.lines.map { it.label },
                selected = o.lines.indexOfFirst { it.id == selectedLine }.coerceAtLeast(0),
                backdrop = backdrop,
            ) { idx ->
                val l = o.lines.getOrNull(idx)
                if (l != null) {
                    val q = l.qualities.firstOrNull { it.id == selectedQuality }?.id ?: l.qualities.firstOrNull()?.id
                    reload(l.id, q)
                }
            }
        }
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕")
        top.yukonga.miuix.kmp.basic.Card(Modifier.fillMaxWidth()) {
            top.yukonga.miuix.kmp.preference.SwitchPreference(
                title = "显示弹幕",
                summary = "关闭后视频上不绘制滚动弹幕，下方列表也不显示",
                checked = showDanmaku,
                onCheckedChange = onShowDanmakuChange,
            )
        }
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕屏蔽关键词")
        top.yukonga.miuix.kmp.glass.GlassTextField(
            state = newKwState,
            label = "输入关键词",
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                if (newKwState.text.isNotBlank()) {
                    top.yukonga.miuix.kmp.basic.TextButton(text = "添加", onClick = { state.addBlockKeyword(newKwState.text.toString()); newKwState.setTextAndPlaceCursorAtEnd("") })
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
                            top.yukonga.miuix.kmp.basic.Text(kw, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1, color = c.onSurfaceContainer, maxLines = 1, softWrap = false)
                            MiuixIcon(miuixSym("close"), contentDescription = "删除关键词", tint = c.onSurfaceVariantSummary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕字号")
        val sizes = listOf(12f to "小", 15f to "中", 18f to "大", 22f to "特大")
        MiuixOptionTabs(
            tabs = sizes.map { it.second },
            selected = sizes.indexOfFirst { it.first == state.dmSize }.coerceAtLeast(0),
            backdrop = backdrop,
        ) { state.dmSize = sizes[it].first; state.persist() }
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕不透明度")
        val opacities = listOf(1f to "100%", 0.8f to "80%", 0.6f to "60%", 0.4f to "40%")
        MiuixOptionTabs(
            tabs = opacities.map { it.second },
            selected = opacities.indexOfFirst { it.first == state.dmOpacity }.coerceAtLeast(0),
            backdrop = backdrop,
        ) { state.dmOpacity = opacities[it].first; state.persist() }
        top.yukonga.miuix.kmp.basic.SmallTitle("弹幕区域")
        val areas = listOf(1 to "上1/4", 2 to "上1/2", 3 to "上3/4", 4 to "全屏")
        MiuixOptionTabs(
            tabs = areas.map { it.second },
            selected = areas.indexOfFirst { it.first == state.dmArea }.coerceAtLeast(0),
            backdrop = backdrop,
        ) { state.dmArea = areas[it].first; state.persist() }
        Spacer(Modifier.height(16.dp))
    }
}

/** Miuix option group: two options use GlassSegmentedTabRow (KernelSU module-repo
 * form) unless [separatePills] is set; otherwise options are adaptive-width
 * scrollable glass pills, so long quality/line names are never truncated. */
@Composable
private fun MiuixOptionTabs(
    tabs: List<String>,
    selected: Int,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    separatePills: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    if (tabs.isEmpty()) return
    val safe = selected.coerceIn(0, tabs.lastIndex)
    if (tabs.size == 2 && !separatePills) {
        top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow(
            tabs = tabs,
            selectedIndex = safe,
            onSelect = onSelect,
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    // GlassScrollableTabRow glass pills (unselected glass, selected solid),
    // adaptive width + horizontal scroll for long option labels.
    top.yukonga.miuix.kmp.glass.GlassScrollableTabRow(
        tabs = tabs,
        selectedIndex = safe,
        onSelect = onSelect,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
    )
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
        MaterialExpressiveTabRow(tabs = tabs, selected = selected, onSelect = onSelect)
    }

    Column(
        Modifier.fillMaxWidth().heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.86f).dp).imePadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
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
        // Settings-page hierarchy: surfaceBright 16dp group surface around the row.
        // KernelSU ExpressiveSwitch thumb icon; onCheckedChange=null so only the row
        // click toggles (no double trigger from tapping the switch itself).
        Surface(color = cs.surfaceBright, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = { Text("显示弹幕") },
                supportingContent = { Text("关闭后视频上不绘制滚动弹幕，下方列表也不显示") },
                trailingContent = {
                    Switch(
                        checked = showDanmaku,
                        onCheckedChange = null,
                        thumbContent = {
                            Icon(
                                imageVector = if (showDanmaku) Icons.Filled.Check else Icons.Filled.Close,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedIconColor = cs.primary,
                            uncheckedIconColor = cs.surfaceContainerHighest,
                        ),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { onShowDanmakuChange(!showDanmaku) },
            )
        }
        Text("弹幕屏蔽关键词", style = MaterialTheme.typography.titleSmallEmphasized, color = cs.primary)
        OutlinedTextField(
            value = newKw,
            onValueChange = { newKw = it },
            label = { Text("输入关键词") },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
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
                    InputChip(
                        selected = false,
                        onClick = { state.removeBlockKeyword(kw) },
                        label = { Text(kw) },
                        trailingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = "删除关键词", modifier = Modifier.size(InputChipDefaults.IconSize))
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
        Spacer(Modifier.height(16.dp))
    }
}

/** Material single-choice option group: SegmentedButton for short option
 * sets, FilterChip row for many/long labels (quality/line names must not
 * truncate in equal-width segments). No Tab component is used for options. */
@Composable
private fun MaterialExpressiveTabRow(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    if (tabs.isEmpty()) return
    val safe = selected.coerceIn(0, tabs.lastIndex)
    if (tabs.size <= 4 && tabs.all { it.length <= 6 }) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = idx == safe,
                    onClick = { onSelect(idx) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                    label = { Text(label, maxLines = 1, softWrap = false) },
                )
            }
        }
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tabs) { idx, label ->
                FilterChip(
                    selected = idx == safe,
                    onClick = { onSelect(idx) },
                    label = { Text(label, maxLines = 1, softWrap = false) },
                )
            }
        }
    }
}

/** Danmaku list dispatcher (signature kept); each style has its own panel
 * implementation below (container, type scale, colours, retry button). */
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
    if (LocalMiuixStyle.current) {
        MiuixDanmakuListPanel(lines, state, showDanmaku, phase, error, useRealStream, onRetry)
    } else {
        MaterialDanmakuListPanel(lines, state, showDanmaku, phase, error, useRealStream, onRetry)
    }
}

private fun danmakuStatusText(showDanmaku: Boolean, useRealStream: Boolean, phase: String?, error: String?): String? = when {
    !showDanmaku -> "已关闭"
    !useRealStream -> "演示模式"
    error != null -> error
    phase == "Reconnecting" -> "重连中…"
    phase == "Degraded" -> "已降级"
    else -> null
}

private fun danmakuEmptyHint(showDanmaku: Boolean, useRealStream: Boolean, phase: String?): String = when {
    !showDanmaku -> "弹幕已关闭"
    !useRealStream -> "演示模式下没有真实弹幕"
    phase == "Degraded" -> "弹幕连接异常，正在自动重试"
    else -> "弹幕连接中…"
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MiuixDanmakuListPanel(
    lines: List<Pair<String, String>>,
    state: AppState,
    showDanmaku: Boolean,
    phase: String?,
    error: String?,
    useRealStream: Boolean,
    onRetry: () -> Unit,
) {
    val mc = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    val visible = if (state.danmuBlockKeywords.isEmpty()) lines else lines.filter { !state.isBlockedDanmaku(it.second) }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.Text(
                "弹幕", style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.SemiBold, color = mc.onBackground,
            )
            Spacer(Modifier.width(8.dp))
            top.yukonga.miuix.kmp.basic.Text(
                "${visible.size} 条", style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                color = mc.onSurfaceVariantSummary, modifier = Modifier.weight(1f),
            )
            val status = danmakuStatusText(showDanmaku, useRealStream, phase, error)
            if (status != null) {
                top.yukonga.miuix.kmp.basic.Text(status, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2, color = mc.onSurfaceVariantSummary)
                if (showDanmaku && (error != null || phase == "Reconnecting" || phase == "Degraded")) {
                    top.yukonga.miuix.kmp.basic.TextButton(text = "重试", onClick = onRetry)
                }
            }
        }
        if (visible.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                top.yukonga.miuix.kmp.basic.Text(
                    danmakuEmptyHint(showDanmaku, useRealStream, phase),
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                    color = mc.onSurfaceVariantSummary,
                )
            }
        } else {
            // Faint fill only, no card border/box, at the Miuix Card corner radius.
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius))
                    .background(mc.surfaceContainer.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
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
                                    color = mc.primary.copy(alpha = alpha),
                                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2.copy(fontSize = (state.dmSize - 2f).coerceAtLeast(11f).sp),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            top.yukonga.miuix.kmp.basic.Text(
                                content,
                                color = mc.onSurface.copy(alpha = 0.9f * alpha),
                                style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2.copy(fontSize = state.dmSize.sp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MaterialDanmakuListPanel(
    lines: List<Pair<String, String>>,
    state: AppState,
    showDanmaku: Boolean,
    phase: String?,
    error: String?,
    useRealStream: Boolean,
    onRetry: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val visible = if (state.danmuBlockKeywords.isEmpty()) lines else lines.filter { !state.isBlockedDanmaku(it.second) }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("弹幕", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Spacer(Modifier.width(8.dp))
            Text("${visible.size} 条", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            val status = danmakuStatusText(showDanmaku, useRealStream, phase, error)
            if (status != null) {
                Text(status, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                if (showDanmaku && (error != null || phase == "Reconnecting" || phase == "Degraded")) {
                    TextButton(onClick = onRetry) { Text("重试") }
                }
            }
        }
        if (visible.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    danmakuEmptyHint(showDanmaku, useRealStream, phase),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            }
        } else {
            // surfaceContainerLow fill, extraLarge corner, no border.
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(cs.surfaceContainerLow),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    reverseLayout = true,
                ) {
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
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = (state.dmSize - 2f).coerceAtLeast(11f).sp),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                content,
                                color = cs.onSurface.copy(alpha = 0.9f * alpha),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = state.dmSize.sp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Pure danmaku scroll progress (no visuals): shared by both style overlays.
 * Inactive (no lines) stops the frame loop so glass sampling can idle. */
@Composable
private fun rememberDanmakuProgress(active: Boolean): androidx.compose.runtime.State<Float> {
    val progress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    progress.value = (progress.value + dt * 0.22f) % 1f
                }
                last = now
            }
        }
    }
    return progress
}

@Composable
fun SimulatedDanmaku(state: AppState, s: Streamer, modifier: Modifier) {
    val msgs = listOf("今晚状态不错", "来了来了", "主播好厉害", "这波操作可以", "666", "稳住能赢", "冲鸭", "关注了", "几点下播呀")
    if (LocalMiuixStyle.current) {
        MiuixDanmakuOverlay(msgs, state, modifier, simulated = true)
    } else {
        MaterialDanmakuOverlay(msgs, state, modifier, simulated = true)
    }
}

@Composable
fun LiveDanmakuOverlay(lines: List<String>, state: AppState, modifier: Modifier) {
    if (LocalMiuixStyle.current) {
        MiuixDanmakuOverlay(lines, state, modifier, simulated = false)
    } else {
        MaterialDanmakuOverlay(lines, state, modifier, simulated = false)
    }
}

/** Miuix danmaku overlay: white text over video (functional), Miuix text
 * style and squircle-backed pill container. */
@Composable
private fun MiuixDanmakuOverlay(lines: List<String>, state: AppState, modifier: Modifier, simulated: Boolean) {
    val progress = rememberDanmakuProgress(lines.isNotEmpty())
    val area = (state.dmArea.coerceIn(1, 4)) / 4f
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        val wPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
        val visible = if (simulated) List(12) { lines[it % lines.size] } else lines.takeLast(14)
        visible.forEachIndexed { i, line ->
            val lane = ((i * 37) % 100) / 100f
            // Not named `top`: that would shadow the top.yukonga package below.
            val laneTop = maxHeight * (0.04f + lane * 0.90f * area)
            val speed = 0.75f + (i % 5) * 0.08f
            Box(
                Modifier
                    .offset(y = laneTop)
                    .graphicsLayer {
                        val xf = 1.05f - ((progress.value * speed + i * 0.13f) % 1f) * 1.25f
                        translationX = wPx * xf
                    },
            ) {
                top.yukonga.miuix.kmp.basic.Text(
                    line,
                    color = Color.White.copy(alpha = 0.95f * state.dmOpacity),
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2.copy(fontSize = state.dmSize.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.22f * state.dmOpacity), RoundedCornerShape(top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius / 4))
                        .padding(horizontal = 3.dp),
                )
            }
        }
    }
}

/** Material danmaku overlay: white text over video (functional), Material
 * typography and shapes.extraSmall container. */
@Composable
private fun MaterialDanmakuOverlay(lines: List<String>, state: AppState, modifier: Modifier, simulated: Boolean) {
    val progress = rememberDanmakuProgress(lines.isNotEmpty())
    val area = (state.dmArea.coerceIn(1, 4)) / 4f
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        val wPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
        val visible = if (simulated) List(12) { lines[it % lines.size] } else lines.takeLast(14)
        visible.forEachIndexed { i, line ->
            val lane = ((i * 37) % 100) / 100f
            val top = maxHeight * (0.04f + lane * 0.90f * area)
            val speed = 0.75f + (i % 5) * 0.08f
            Box(
                Modifier
                    .offset(y = top)
                    .graphicsLayer {
                        val xf = 1.05f - ((progress.value * speed + i * 0.13f) % 1f) * 1.25f
                        translationX = wPx * xf
                    },
            ) {
                Text(
                    line,
                    color = Color.White.copy(alpha = 0.95f * state.dmOpacity),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = state.dmSize.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.22f * state.dmOpacity), MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 3.dp),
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
