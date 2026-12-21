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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.view.WindowCompat

private var appStateHolder: AppState? = null
private var crashHandlerInstalled = false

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
    var offset by remember(mini.key) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var dragOffset by remember(mini.key) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var url by remember(mini.key) { mutableStateOf<String?>(null) }
    var collapsed by remember(mini.key) { mutableStateOf(false) }
    var muted by remember(mini.key) { mutableStateOf(false) }
    var miniPlayer by remember(mini.key) { mutableStateOf<androidx.media3.common.Player?>(null) }
    LaunchedEffect(mini.key) {
        url = runCatching { state.api.resolvePlaybackUrl(mini.platform, mini.roomId).getOrNull() }.getOrNull()
    }
    // 98dp bottom clearance keeps the mini window above the floating dock (functional).
    Box(
        Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 98.dp, start = 16.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        val miuix = LocalMiuixStyle.current
        // 190dp mini width is functional; corner follows each style's card default.
        val miniShape: androidx.compose.ui.graphics.Shape = if (miuix) {
            RoundedCornerShape(top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius)
        } else {
            MaterialTheme.shapes.large
        }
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
        val content: @Composable () -> Unit = {
            Column {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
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
                            if (miuix) {
                                top.yukonga.miuix.kmp.basic.Text(
                                    "加载中…",
                                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            } else {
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
                        if (miuix) {
                            MiuixMiniButton(miuixSym(if (muted) "volume_off" else "volume_up"), if (muted) "取消静音" else "静音", muted) {
                                muted = !muted
                                miniPlayer?.volume = if (muted) 0f else 1f
                            }
                            MiuixMiniButton(miuixSym("fullscreen"), if (collapsed) "展开" else "收起", false) {
                                collapsed = !collapsed
                                if (collapsed) miniPlayer?.pause() else miniPlayer?.play()
                            }
                            MiuixMiniButton(miuixSym("close"), "关闭小窗", false) {
                                state.miniStreamer = null
                                val c = state.localContext
                                c.stopService(android.content.Intent(c, PlaybackService::class.java))
                            }
                        } else {
                            MaterialMiniButton(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, if (muted) "取消静音" else "静音", muted) {
                                muted = !muted
                                miniPlayer?.volume = if (muted) 0f else 1f
                            }
                            MaterialMiniButton(if (collapsed) Icons.Filled.Fullscreen else Icons.Filled.FullscreenExit, if (collapsed) "展开" else "收起", false) {
                                collapsed = !collapsed
                                if (collapsed) miniPlayer?.pause() else miniPlayer?.play()
                            }
                            MaterialMiniButton(Icons.Filled.Close, "关闭小窗", false) {
                                state.miniStreamer = null
                                val c = state.localContext
                                c.stopService(android.content.Intent(c, PlaybackService::class.java))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (miuix) {
                            val cx = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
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
                        } else {
                            val mcs = MaterialTheme.colorScheme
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
        if (miuix) {
            // Miuix Card at its defaults (corner radius, surfaceContainer colours)
            top.yukonga.miuix.kmp.basic.Card(
                modifier = miniMod,
                insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) { content() }
        } else {
            // Material Card at its defaults (shapes.large corner, filled-card colours)
            androidx.compose.material3.Card(
                modifier = miniMod,
                shape = MaterialTheme.shapes.large,
            ) { content() }
        }
    }
}

/** Miuix mini button: GlassIconButton at mini size; red only for the muted state. */
@Composable
private fun MiuixMiniButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, mutedRed: Boolean, onClick: () -> Unit) {
    top.yukonga.miuix.kmp.glass.GlassIconButton(onClick = onClick, size = 32.dp) {
        Icon(
            icon, contentDescription = label,
            tint = if (mutedRed) Color(0xFFFF2D55) else top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Material mini button: FilledTonal defaults (secondaryContainer); red only muted. */
@Composable
private fun MaterialMiniButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, mutedRed: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(32.dp),
        colors = if (mutedRed) IconButtonDefaults.filledTonalIconButtonColors(contentColor = Color(0xFFFF2D55))
            else IconButtonDefaults.filledTonalIconButtonColors(),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}
