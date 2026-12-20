package com.dtvg.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.dtvg.glass.official.LiquidBottomTab
import com.dtvg.glass.official.LiquidBottomTabs
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Movie
import top.yukonga.miuix.kmp.icon.symbol.RecentTasks
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt


/** How long a pager->dock sync may suppress its own onTabSelected callback.
 * Generous vs the capsule spring, short enough to never eat a later tap. */
private const val SYNC_SUPPRESS_TIMEOUT_MS = 800L

/**
 * Half-expand behaviour for content-heavy Miuix sheets (GlassBottomSheet has no
 * partially-expanded API): starts at about half screen, drag the top strip up to
 * near-full height (status bar left clear), drag down past the half point to dismiss.
 * Scrim tap / sheet drag dismissal stay with GlassBottomSheet itself.
 *
 * No drag pill is drawn here: GlassBottomSheet already draws its own handle and
 * rc06 exposes no way to hide it (only `dragHandleColor`, and the sheet itself is
 * owned by callers), so a second pill only duplicated it. The strip below stays
 * as the invisible expand-drag area; the sheet's own handle remains the single
 * visible affordance.
 */
@Composable
fun ExpandableSheetContent(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val screenH = LocalConfiguration.current.screenHeightDp.toFloat()
    val density = LocalDensity.current
    var fraction by remember { mutableFloatStateOf(0.42f) }
    var dragging by remember { mutableStateOf(false) }
    val animated by androidx.compose.animation.core.animateFloatAsState(
        targetValue = fraction,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 400f),
        label = "sheetFraction",
    )
    val shown = if (dragging) fraction else animated
    Column(Modifier.fillMaxWidth().height((screenH * shown).dp)) {
        Box(
            Modifier.fillMaxWidth().height(28.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            dragging = false
                            when {
                                fraction < 0.32f -> onDismiss()
                                fraction < 0.62f -> fraction = 0.42f
                                else -> fraction = 0.84f
                            }
                        },
                        onDragCancel = { dragging = false; fraction = if (fraction < 0.62f) 0.42f else 0.84f },
                    ) { change, dragAmount ->
                        change.consume()
                        val delta = with(density) { dragAmount.toDp().value } / screenH
                        fraction = (fraction - delta).coerceIn(0.18f, 0.84f)
                    }
                },
        ) {
            // Intentionally empty: see the KDoc above (no duplicate drag pill).
        }
        Box(Modifier.fillMaxSize()) { content() }
    }
}

@Composable
fun CoverGradient(key: String, modifier: Modifier = Modifier) {
    val colors = androidx.compose.runtime.remember(key) { DemoData.gradientFor(key) }
    val brush = androidx.compose.runtime.remember(colors) { Brush.linearGradient(colors) }
    Box(modifier = modifier.background(brush))
}

/**
 * Miuix-style swipe-to-delete row (recent list). Miuix only: the Material style
 * has its own implementation (MaterialSwipeToDeleteRow in MaterialUi.kt), so the
 * two styles never share this UI. Colours/type come from MiuixTheme; the 16dp
 * radius matches the MiuixListRow card it slides over.
 */
@Composable
fun SwipeToDeleteRow(
    streamer: Streamer,
    followed: Boolean,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
    onDelete: () -> Unit,
) {
    var offsetX by remember(streamer.key) { mutableFloatStateOf(0f) }
    var dragging by remember(streamer.key) { mutableStateOf(false) }
    val density = LocalDensity.current
    val revealPx = with(density) { 92.dp.toPx() }
    val rowRadius = 16.dp
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.matchParentSize().background(MiuixTheme.colorScheme.error, RoundedCornerShape(rowRadius)),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (offsetX < -4f) {
                top.yukonga.miuix.kmp.basic.Text(
                    "删除",
                    color = MiuixTheme.colorScheme.onError,
                    style = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(end = 26.dp).clickable(onClick = onDelete),
                )
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth()
                .background(MiuixTheme.colorScheme.surface)
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .pointerInput(streamer.key) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = offsetX + dragAmount
                            offsetX = if (next < -revealPx) {
                                -revealPx + (next + revealPx) * 0.22f
                            } else next.coerceAtMost(0f)
                        },
                        onDragEnd = {
                            dragging = false
                            if (offsetX < -(revealPx + 48f)) onDelete()
                            else offsetX = if (offsetX < -(revealPx * 0.55f)) -revealPx else 0f
                        },
                        onDragCancel = {
                            dragging = false
                            offsetX = if (offsetX < -(revealPx * 0.55f)) -revealPx else 0f
                        },
                    )
                },
        ) {
            MiuixListRow(streamer, followed, onOpen = onOpen, onToggleFollow = onToggleFollow, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

data class DockTab(val screen: Screen, val label: String, val platform: Platform? = null)

@Composable
fun DockTabFor(screen: Screen, platform: Platform): DockTab = when (screen) {
    Screen.HOME -> DockTab(Screen.HOME, "首页")
    Screen.RECENT -> DockTab(Screen.RECENT, "最近")
    Screen.SETTINGS -> DockTab(Screen.SETTINGS, "设置")
    Screen.SEARCH -> DockTab(Screen.SEARCH, "搜索")
    else -> DockTab(Screen.PLATFORM, platform.title, platform = platform)
}

/**
 * One solid Symbol icon set for both docks （默认 Miuix bar and Liquid dock):
 * same glyphs, all at SymbolWeights.Max so they read as solid, KernelSU-style.
 * 首页 HomeScreen / 平台 Movie (fixed, the Bilibili glyph; no per-platform
 * switching) / 最近 RecentTasks / 设置 AppSettings.
 */
fun dockSymbolIcons(): List<ImageVector> = listOf(
    MiuixIcons.Symbol.HomeScreen.toImageVector(weight = SymbolWeights.Max),
    MiuixIcons.Symbol.Movie.toImageVector(weight = SymbolWeights.Max),
    MiuixIcons.Symbol.RecentTasks.toImageVector(weight = SymbolWeights.Max),
    MiuixIcons.Symbol.AppSettings.toImageVector(weight = SymbolWeights.Max),
)

/** 全部平台 round button, same solid Symbol style in both docks. */
fun allPlatformsSymbolIcon(): ImageVector =
    MiuixIcons.Symbol.GridView.toImageVector(weight = SymbolWeights.Max)

/** The app's original Liquid Glass dock (used by Miuix's "Liquid" dock option). */
@Composable
fun FloatingDock(
    backdrop: Backdrop,
    state: AppState,
    selectedIndex: Int = -1,
    onNavigate: (Screen) -> Unit,
    onAllPlatforms: () -> Unit,
) {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val light = !dark
    // Miuix style only (the Material dock lives in MaterialUi.kt): tint from the
    // Miuix scheme, never MaterialTheme.
    val activeTint = MiuixTheme.colorScheme.primary
    val tabs = listOf(
        DockTabFor(Screen.HOME, state.platform),
        DockTabFor(Screen.PLATFORM, state.platform),
        DockTabFor(Screen.RECENT, state.platform),
        DockTabFor(Screen.SETTINGS, state.platform),
    )
    // Kyant original driving: the dock owns the selected index. Tap/drag moves
    // the capsule first; onTabSelected (after the capsule animation) switches
    // the page. Page swipes sync in from selectedIndex (pager targetPage),
    // with the resulting onTabSelected suppressed so it cannot drive back.
    //
    // The suppression is keyed to the sync target and expires: LiquidBottomTabs
    // only calls onTabSelected once its capsule animation settles (and a newer
    // index cancels the pending call), so a bare boolean could stay armed and
    // swallow the next genuine tap, or be consumed by a tap that raced the
    // swipe sync. Only a callback for exactly the synced index, inside the
    // deadline, is suppressed; anything else is user intent and navigates.
    val dockIndex = remember {
        androidx.compose.runtime.mutableIntStateOf(
            if (selectedIndex in tabs.indices) selectedIndex else 0
        )
    }
    // (target index, deadline on SystemClock.uptimeMillis); index -1 = none.
    val pendingSync = remember { mutableStateOf(-1 to 0L) }
    androidx.compose.runtime.LaunchedEffect(selectedIndex) {
        if (selectedIndex in tabs.indices && selectedIndex != dockIndex.intValue) {
            pendingSync.value = selectedIndex to
                (android.os.SystemClock.uptimeMillis() + SYNC_SUPPRESS_TIMEOUT_MS)
            dockIndex.intValue = selectedIndex
        }
    }
    // Expire a sync whose callback never arrives (animation cancelled), so it
    // cannot suppress a later tap to the same tab.
    androidx.compose.runtime.LaunchedEffect(pendingSync.value) {
        val (target, deadline) = pendingSync.value
        if (target >= 0) {
            val waitMs = deadline - android.os.SystemClock.uptimeMillis()
            if (waitMs > 0) kotlinx.coroutines.delay(waitMs)
            if (pendingSync.value.first == target) pendingSync.value = -1 to 0L
        }
    }
    val containerColor = if (light) Color(0xFFFAFAFA).copy(0.78f) else Color(0xFF121212).copy(0.78f)

    Box(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                LiquidBottomTabs(
                    selectedTabIndex = { dockIndex.intValue },
                    onTabSelected = { index ->
                        val (syncTarget, syncDeadline) = pendingSync.value
                        val isSyncEcho = index == syncTarget &&
                            android.os.SystemClock.uptimeMillis() <= syncDeadline
                        // Consume the pending sync either way: a mismatched or
                        // late callback is the latest user intent, not an echo.
                        if (syncTarget >= 0) pendingSync.value = -1 to 0L
                        if (!isSyncEcho) {
                            onNavigate(tabs.getOrNull(index)?.screen ?: Screen.HOME)
                        }
                    },
                    backdrop = backdrop,
                    tabsCount = tabs.size,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    val contentColor = MiuixTheme.colorScheme.onBackground
                    val icons = dockSymbolIcons()
                    tabs.forEachIndexed { index, tab ->
                        LiquidBottomTab({
                            // A direct tap supersedes any in-flight pager sync,
                            // so its callback can never be suppressed as an echo.
                            pendingSync.value = -1 to 0L
                            if (index == dockIndex.intValue) onNavigate(tab.screen)
                            else dockIndex.intValue = index
                        }) {
                            Icon(
                                imageVector = icons[index],
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier.size(24.dp),
                            )
                            top.yukonga.miuix.kmp.basic.Text(
                                tab.label,
                                // Miuix navigation-label norm (GlassNavigationBar
                                // LabelSize 11dp), same as the default dock.
                                style = MiuixTheme.textStyles.footnote2,
                                color = contentColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = { vibrancy(); blur(8.dp.toPx()); lens(24.dp.toPx(), 24.dp.toPx()) },
                        highlight = { Highlight.Default },
                        shadow = { Shadow(radius = 14.dp, alpha = if (dark) 0.8f else 0.5f) },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .clip(CircleShape)
                    .clickable(onClick = onAllPlatforms),
                contentAlignment = Alignment.Center,
            ) {
                Icon(allPlatformsSymbolIcon(), contentDescription = "全部平台", tint = activeTint, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** Follow heart: red fill + spring bounce on toggle. Icon per interface style:
 * Miuix Symbol Favorites in the Miuix interface, Material Favorite in Material.
 * The followed red is a deliberate brand/functional colour (same in both
 * styles, like the player heart), not a theme colour; the unfollowed tint and
 * icon do follow the active style. */
@Composable
fun FollowHeart(followed: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, iconSize: androidx.compose.ui.unit.Dp = 24.dp) {
    var nonce by remember { mutableStateOf(0) }
    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(nonce) {
        if (nonce > 0) {
            scale.snapTo(0.6f)
            scale.animateTo(1f, androidx.compose.animation.core.spring(
                dampingRatio = 0.45f, stiffness = 500f,
            ))
        }
    }
    val miuix = LocalMiuixStyle.current
    val tint by androidx.compose.animation.animateColorAsState(
        if (followed) Color(0xFFFF2D55)
        else if (miuix) MiuixTheme.colorScheme.onSurfaceVariantSummary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "heartTint",
    )
    Box(
        modifier = modifier.size(40.dp).clip(CircleShape).clickable {
            nonce += 1
            onToggle()
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (miuix) {
                (if (followed) MiuixIcons.Symbol.FavoritesFill else MiuixIcons.Symbol.Favorites).toImageVector()
            } else if (followed) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = if (followed) "取消关注" else "关注",
            tint = tint,
            modifier = Modifier.size(iconSize).graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
    }
}
