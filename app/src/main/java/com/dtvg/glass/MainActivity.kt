@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.dtvg.glass

import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private var appStateHolder: AppState? = null

class MainActivity : ComponentActivity() {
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
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { DebugLog.append(applicationContext, "CRASH ${java.util.Date()}\n${e.stackTraceToString()}") }
            Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(t, e)
        }
        DebugLog.append(applicationContext, "MAIN onCreate screen=${appStateHolder?.screen}")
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

@Composable
fun MiniPlayerWindow(state: AppState, onOpen: () -> Unit) {
    val mini = state.miniStreamer ?: return
    val density = LocalDensity.current
    val maxW = with(density) { 200.dp.toPx() }
    var offset by remember(mini.key) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var dragOffset by remember(mini.key) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var url by remember(mini.key) { mutableStateOf<String?>(null) }
    var collapsed by remember(mini.key) { mutableStateOf(false) }
    var muted by remember(mini.key) { mutableStateOf(false) }
    var miniPlayer by remember(mini.key) { mutableStateOf<androidx.media3.common.Player?>(null) }
    LaunchedEffect(mini.key) {
        url = runCatching { state.api.resolvePlaybackUrl(mini.platform, mini.roomId).getOrNull() }.getOrNull()
    }
    Box(
        Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 98.dp, start = 16.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        val miniMiuixCard = LocalMiuixStyle.current
        val miniShape = RoundedCornerShape(if (miniMiuixCard) 24.dp else 16.dp)
        val miniMod = Modifier
            .offset { IntOffset((offset.x + dragOffset.x).roundToInt(), (offset.y + dragOffset.y).roundToInt()) }
            .width(190.dp)
            .clip(miniShape)
            .pointerInput(mini.key) {
                    detectDragGestures(
                        onDragStart = { offset = Offset(offset.x + dragOffset.x, offset.y + dragOffset.y); dragOffset = Offset.Zero },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffset = Offset((dragOffset.x + amount.x).coerceIn(-120f, 320f), (dragOffset.y + amount.y).coerceIn(-900f, 0f))
                        },
                        onDragEnd = { offset = Offset((offset.x + dragOffset.x).coerceIn(-120f, 320f), (offset.y + dragOffset.y).coerceIn(-900f, 0f)); dragOffset = Offset.Zero },
                    )
                }
                .clickable(onClick = onOpen)
        MiniCardSurface(miuix = miniMiuixCard, modifier = miniMod) {
            Column {
                Box(Modifier.fillMaxWidth().height(104.dp).background(Color.Black)) {
                    val u = url
                    if (u != null && !collapsed) {
                        dtv.mobile.ui.player.StreamPlayer(
                            url = u, fullscreen = false, liveMode = true, zoomToFill = false,
                            onVideoAspectRatioChanged = {}, onError = {},
                            modifier = Modifier.fillMaxSize(),
                            onControllerReady = { miniPlayer = it },
                        )
                    } else if (collapsed) {
                        CoverGradient(mini.key, Modifier.fillMaxSize())
                    } else {
                        CoverGradient(mini.key, Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("加载中…", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                    }
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MiniButton(miuixOr(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, miuixSym(if (muted) "volume_off" else "volume_up")), if (muted) "取消静音" else "静音") {
                            muted = !muted
                            miniPlayer?.volume = if (muted) 0f else 1f
                        }
                        MiniButton(miuixOr(if (collapsed) Icons.Filled.Fullscreen else Icons.Filled.FullscreenExit, miuixSym("fullscreen")), if (collapsed) "展开" else "收起") {
                            collapsed = !collapsed
                            if (collapsed) miniPlayer?.pause() else miniPlayer?.play()
                        }
                        MiniButton(miuixOr(Icons.Filled.Close, miuixSym("close")), "关闭小窗") {
                            state.miniStreamer = null
                            val c = state.localContext
                    c.stopService(android.content.Intent(c, PlaybackService::class.java))
                        }
                    }
                }
                val cx = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
                val miniMiuix = LocalMiuixStyle.current
                val mcs = MaterialTheme.colorScheme
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(mini.name, color = if (miniMiuix) cx.onSurfaceContainer else mcs.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(mini.title, color = if (miniMiuix) cx.onSurfaceVariantSummary else mcs.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}


@Composable
private fun MiniCardSurface(miuix: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    if (miuix) {
        top.yukonga.miuix.kmp.basic.Card(
            modifier = modifier,
            cornerRadius = 24.dp,
            insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) { content() }
    } else {
        // Material mini player: Material Card, not a hand-drawn dark box
        androidx.compose.material3.Card(
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            colors = androidx.compose.material3.CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        ) { content() }
    }
}

@Composable
private fun MiniButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    if (LocalMiuixStyle.current) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(14.dp)) }
    } else {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(26.dp),
            colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                containerColor = Color.Black.copy(alpha = 0.5f),
                contentColor = Color.White,
            ),
        ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(14.dp)) }
    }
}
