@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.dtvg.glass

import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VolumeOff
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.view.WindowCompat

private var appStateHolder: AppState? = null
private var crashHandlerInstalled = false

class MainActivity : ComponentActivity() {
    /** Link/key from VIEW intents, notifications and shortcuts, applied
     * once the AppState exists (cold start) or immediately (warm). */
    private var pendingOpen: String? = null

    private fun handleOpenIntent(intent: android.content.Intent?) {
        val link = intent?.dataString
        val key = intent?.getStringExtra(LiveCheckWorker.EXTRA_OPEN_KEY)
        val action = intent?.getStringExtra(EXTRA_SHORTCUT_ACTION)
        val target = when {
            !link.isNullOrBlank() -> link
            !key.isNullOrBlank() -> "key:$key"
            !action.isNullOrBlank() -> "action:$action"
            else -> null
        } ?: return
        val state = appStateHolder
        if (state == null) {
            pendingOpen = target
        } else {
            applyOpenTarget(state, target)
        }
    }

    private fun applyOpenTarget(state: AppState, target: String) {
        when {
            target.startsWith("key:") -> {
                val key = target.removePrefix("key:")
                val s = state.rooms.firstOrNull { it.key == key }
                    ?: state.followedSnapshots().firstOrNull { it.key == key }
                if (s != null) state.openPlayer(s)
            }
            target.startsWith("action:") -> {
                when (target.removePrefix("action:")) {
                    "search" -> state.navigate(Screen.SEARCH)
                    "followed" -> state.navigate(Screen.HOME)
                    "continue" -> {
                        val key = state.recent.firstOrNull()
                        val s = key?.let { k ->
                            state.rooms.firstOrNull { it.key == k }
                                ?: state.followedSnapshots().firstOrNull { it.key == k }
                        }
                        if (s != null) state.openPlayer(s) else state.navigate(Screen.RECENT)
                    }
                }
            }
            else -> state.openLink(target)
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenIntent(intent)
    }

    companion object {
        const val EXTRA_SHORTCUT_ACTION = "shortcut_action"
    }

    override fun onPictureInPictureModeChanged(isInPiP: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPiP, newConfig)
        appStateHolder?.inPiP = isInPiP
        // keep auto-enter armed whenever we are back in the full player (or inside PiP)
        val st = appStateHolder
        if (st != null && android.os.Build.VERSION.SDK_INT >= 31) {
            updatePipAutoEnter(st.allowPip && st.screen == Screen.PLAYER)
        }
    }

    private fun pipParams(autoEnter: Boolean): android.app.PictureInPictureParams {
        val b = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational(16, 9))
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            // Android 12+: the system enters PiP itself for ANY leave (home, recents,
            // gesture to another app), with a smooth animation instead of the old
            // onUserLeaveHint-only path.
            b.setAutoEnterEnabled(autoEnter)
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    /** Keeps the system's auto-PiP in sync with whether a live video is on screen. */
    fun updatePipAutoEnter(enabled: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            runCatching { setPictureInPictureParams(pipParams(enabled)) }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = appStateHolder ?: return
        // Android 12+ auto-enters PiP by itself (auto-enter enabled by setPictureInPictureParams).
        // Manually entering here used to pass pipParams(false), which turned auto-enter back off
        // and broke PiP for every later leave. Only the pre-12 fallback still enters manually,
        // and even then with auto-enter left on.
        if (android.os.Build.VERSION.SDK_INT < 31) {
            if (state.allowPip && state.screen == Screen.PLAYER && state.currentStreamer != null && !isInPictureInPictureMode) {
                enterPipSafe()
            }
        }
    }

    fun enterPipSafe() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && !isInPictureInPictureMode) {
            runCatching { enterPictureInPictureMode(pipParams(true)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : LifecycleEventObserver {
            override fun onStateChanged(source: androidx.lifecycle.LifecycleOwner, event: Lifecycle.Event) {
                when (event) {
                    Lifecycle.Event.ON_START -> appStateHolder?.appInForeground = true
                    Lifecycle.Event.ON_STOP -> appStateHolder?.appInForeground = false
                    else -> Unit
                }
            }
        })
        // Install once: re-installing on every recreate captured our own
        // handler as "previous" and recursed forever on a crash.
        if (!crashHandlerInstalled) {
            crashHandlerInstalled = true
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                runCatching { DebugLog.appendSync(applicationContext, "CRASH ${java.util.Date()}\n${e.stackTraceToString()}") }
                previous?.uncaughtException(t, e)
            }
        }
        DebugLog.append(applicationContext, "MAIN onCreate screen=${appStateHolder?.screen}")
        handleOpenIntent(intent)
        LiveNotifyScheduler.schedule(applicationContext, appStateHolder?.liveNotify ?: false)
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001) }
        }
        setContent {
            val state = remember {
                appStateHolder ?: AppState(applicationContext).also { appStateHolder = it }
            }
            appStateHolder = state
            LaunchedEffect(Unit) {
                pendingOpen?.let { applyOpenTarget(state, it); pendingOpen = null }
                LiveNotifyScheduler.schedule(applicationContext, state.liveNotify)
            }
            LaunchedEffect(state.screen, state.allowPip) {
                updatePipAutoEnter(state.allowPip && state.screen == Screen.PLAYER)
            }
            // Interface style (KernelSU UiMode): Miuix or Material, switchable live in settings
            DtvAppTheme(state) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (state.uiMode == UiModePref.Material) MaterialApp(state) else MiuixApp(state)
                }
            }
        }
    }
}

/**
 * Pure mini-window playback/drag state shared by the two style shells below.
 * Only data and player handles live here; every visual (card, buttons, text,
 * touch targets) is implemented separately per style.
 */
private class MiniPlayerLogic {
    var offset by mutableStateOf(Offset.Zero)
    var dragOffset by mutableStateOf(Offset.Zero)
    var url by mutableStateOf<String?>(null)
    var collapsed by mutableStateOf(false)
    var muted by mutableStateOf(false)
    var player by mutableStateOf<androidx.media3.common.Player?>(null)
}

@Composable
fun MiniPlayerWindow(state: AppState, onOpen: () -> Unit) {
    val mini = state.miniStreamer ?: return
    val logic = remember(mini.key) { MiniPlayerLogic() }
    LaunchedEffect(mini.key) {
        logic.url = runCatching { state.api.resolvePlaybackUrl(mini.platform, mini.roomId).getOrNull() }.getOrNull()
    }
    if (LocalMiuixStyle.current) {
        MiuixMiniPlayerWindow(state, mini, logic, onOpen)
    } else {
        MaterialMiniPlayerWindow(state, mini, logic, onOpen)
    }
}

private fun Modifier.miniDragAndOpen(logic: MiniPlayerLogic, key: String, onOpen: () -> Unit): Modifier =
    offset { IntOffset((logic.offset.x + logic.dragOffset.x).roundToInt(), (logic.offset.y + logic.dragOffset.y).roundToInt()) }
        .width(190.dp)
        .pointerInput(key) {
            detectDragGestures(
                onDragStart = {
                    logic.offset = Offset(logic.offset.x + logic.dragOffset.x, logic.offset.y + logic.dragOffset.y)
                    logic.dragOffset = Offset.Zero
                },
                onDrag = { change, amount ->
                    change.consume()
                    logic.dragOffset = Offset(
                        (logic.dragOffset.x + amount.x).coerceIn(-120f, 320f),
                        (logic.dragOffset.y + amount.y).coerceIn(-900f, 0f),
                    )
                },
                onDragEnd = {
                    logic.offset = Offset(
                        (logic.offset.x + logic.dragOffset.x).coerceIn(-120f, 320f),
                        (logic.offset.y + logic.dragOffset.y).coerceIn(-900f, 0f),
                    )
                    logic.dragOffset = Offset.Zero
                },
            )
        }
        .clickable(onClick = onOpen)

private fun closeMini(state: AppState) {
    state.miniStreamer = null
    val c = state.localContext
    c.stopService(android.content.Intent(c, PlaybackService::class.java))
}

/** Miuix mini window shell: Miuix Card, GlassIconButtons, Miuix text styles. */
@Composable
private fun MiuixMiniPlayerWindow(state: AppState, mini: Streamer, logic: MiniPlayerLogic, onOpen: () -> Unit) {
    val cx = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    // 98dp bottom clearance keeps the mini window above the floating dock (functional).
    Box(
        Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 98.dp, start = 16.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        top.yukonga.miuix.kmp.basic.Card(
            modifier = Modifier.miniDragAndOpen(logic, mini.key, onOpen),
            insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) {
            Column {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                    val u = logic.url
                    if (u != null && !logic.collapsed) {
                        dtv.mobile.ui.player.StreamPlayer(
                            url = u, fullscreen = false, liveMode = true, zoomToFill = false,
                            onVideoAspectRatioChanged = {}, onError = {},
                            modifier = Modifier.fillMaxSize(),
                            onControllerReady = { logic.player = it },
                        )
                    } else {
                        CoverGradient(mini.key, Modifier.fillMaxSize())
                        if (!logic.collapsed) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                top.yukonga.miuix.kmp.basic.Text(
                                    "加载中…",
                                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MiuixMiniButton(miuixSym(if (logic.muted) "volume_off" else "volume_up"), if (logic.muted) "取消静音" else "静音", logic.muted) {
                            logic.muted = !logic.muted
                            logic.player?.volume = if (logic.muted) 0f else 1f
                        }
                        MiuixMiniButton(miuixSym("fullscreen"), if (logic.collapsed) "展开" else "收起", false) {
                            logic.collapsed = !logic.collapsed
                            if (logic.collapsed) logic.player?.pause() else logic.player?.play()
                        }
                        MiuixMiniButton(miuixSym("close"), "关闭小窗", false) { closeMini(state) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        top.yukonga.miuix.kmp.basic.Text(
                            mini.name,
                            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2,
                            color = cx.onSurfaceContainer,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        top.yukonga.miuix.kmp.basic.Text(
                            mini.title,
                            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2,
                            color = cx.onSurfaceVariantSummary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Material mini window shell: Material Card (shapes.large), FilledTonal
 * buttons at the 48dp minimum touch target, Material typography. */
@Composable
private fun MaterialMiniPlayerWindow(state: AppState, mini: Streamer, logic: MiniPlayerLogic, onOpen: () -> Unit) {
    val mcs = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 98.dp, start = 16.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        androidx.compose.material3.Card(
            modifier = Modifier.miniDragAndOpen(logic, mini.key, onOpen),
            shape = MaterialTheme.shapes.large,
        ) {
            Column {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                    val u = logic.url
                    if (u != null && !logic.collapsed) {
                        dtv.mobile.ui.player.StreamPlayer(
                            url = u, fullscreen = false, liveMode = true, zoomToFill = false,
                            onVideoAspectRatioChanged = {}, onError = {},
                            modifier = Modifier.fillMaxSize(),
                            onControllerReady = { logic.player = it },
                        )
                    } else {
                        CoverGradient(mini.key, Modifier.fillMaxSize())
                        if (!logic.collapsed) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "加载中…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MaterialMiniButton(if (logic.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, if (logic.muted) "取消静音" else "静音", logic.muted) {
                            logic.muted = !logic.muted
                            logic.player?.volume = if (logic.muted) 0f else 1f
                        }
                        MaterialMiniButton(if (logic.collapsed) Icons.Filled.Fullscreen else Icons.Filled.FullscreenExit, if (logic.collapsed) "展开" else "收起", false) {
                            logic.collapsed = !logic.collapsed
                            if (logic.collapsed) logic.player?.pause() else logic.player?.play()
                        }
                        MaterialMiniButton(Icons.Filled.Close, "关闭小窗", false) { closeMini(state) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            mini.name, style = MaterialTheme.typography.titleSmall, color = mcs.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            mini.title, style = MaterialTheme.typography.bodySmall, color = mcs.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Miuix mini button: GlassIconButton at mini size, Miuix Icon; red only muted. */
@Composable
private fun MiuixMiniButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, mutedRed: Boolean, onClick: () -> Unit) {
    top.yukonga.miuix.kmp.glass.GlassIconButton(onClick = onClick, size = 32.dp) {
        MiuixIcon(
            icon, contentDescription = label,
            tint = if (mutedRed) Color(0xFFFF2D55) else top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Material mini button: FilledTonal at the 48dp minimum touch target. */
@Composable
private fun MaterialMiniButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, mutedRed: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        colors = if (mutedRed) IconButtonDefaults.filledTonalIconButtonColors(contentColor = Color(0xFFFF2D55))
            else IconButtonDefaults.filledTonalIconButtonColors(),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp))
    }
}
