package com.dtvg.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.squircle.squircleClip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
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
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Movie
import top.yukonga.miuix.kmp.icon.symbol.RecentTasks
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.folmeSpring


/** How long a pager->dock sync may suppress its own onTabSelected callback.
 * Generous vs the capsule spring, short enough to never eat a later tap. */
private const val SYNC_SUPPRESS_TIMEOUT_MS = 800L

@Composable
fun CoverGradient(key: String, modifier: Modifier = Modifier) {
    val colors = androidx.compose.runtime.remember(key) { DemoData.gradientFor(key) }
    val brush = androidx.compose.runtime.remember(colors) { Brush.linearGradient(colors) }
    Box(modifier = modifier.background(brush))
}

/**
 * Miuix-style swipe-to-delete row (recent list). Miuix only: the Material style
 * has its own implementation (MaterialSwipeToDeleteRow in MaterialUi.kt), so the
 * two styles never share this UI.
 *
 * miuix 0.9.5-rc06 has no SwipeToDismiss / swipe-action component (checked the
 * miuix-ui and miuix-glass sources: no such API), so this follows the closest
 *规范 shape instead: a spring-settled reveal (Animatable, like the foundation
 * anchored-draggable pattern) with the Miuix Symbol Delete icon + label on the
 * theme error colour. Swipe LEFT to reveal the delete action on the right
 * (same direction the user performs and Material's EndToStart uses), tap the
 * revealed action to delete, swipe far past the reveal to delete directly,
 * tap the open row to close it.
 */
@Composable
fun SwipeToDeleteRow(
    streamer: Streamer,
    followed: Boolean,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val revealPx = with(density) { 92.dp.toPx() }
    val deletePx = revealPx + with(density) { 72.dp.toPx() }
    val offsetX = remember(streamer.key) { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // CardDefaults.CornerRadius; clip with the same squircle silhouette as the Card itself.
    val rowRadius = top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius
    fun settle(target: Float) {
        scope.launch {
            offsetX.animateTo(
                target,
                folmeSpring(damping = 0.85f, response = 0.35f),
            )
        }
    }
    Box(modifier = Modifier.fillMaxWidth().squircleClip(rowRadius)) {
        // Delete action underneath, anchored to the RIGHT edge: it is
        // uncovered as the card slides left. It is its own button with the
        // same squircle silhouette and corner radius as the card on ALL
        // four corners (not a full-row red layer whose left corners were
        // cut straight by the sliding card), same height as the card.
        Box(modifier = Modifier.matchParentSize()) {
            Box(
                modifier = Modifier.align(Alignment.CenterEnd)
                    .width(92.dp).fillMaxHeight()
                    .squircleClip(rowRadius)
                    .background(MiuixTheme.colorScheme.error)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
            if (offsetX.value < -4f) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                        contentDescription = "删除",
                        tint = MiuixTheme.colorScheme.onError,
                        modifier = Modifier.size(24.dp),
                    )
                    top.yukonga.miuix.kmp.basic.Text(
                        "删除",
                        color = MiuixTheme.colorScheme.onError,
                        style = MiuixTheme.textStyles.footnote2,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth()
                // offset must come BEFORE background: modifiers apply
                // outside-in, so a background placed before the offset is
                // drawn at the unshifted bounds and stays behind covering
                // the delete action while only the row content slides.
                // Display offset is clamped at 0: the card can only move
                // LEFT, so neither a rightward drag nor the close spring
                // overshooting past 0 can shift it right and expose
                // anything on the left.
                .offset { IntOffset(minOf(0f, offsetX.value).roundToInt(), 0) }
                .squircleClip(rowRadius)
                .background(MiuixTheme.colorScheme.surface)
                .pointerInput(streamer.key) {
                    detectHorizontalDragGestures(
                        onDragStart = { scope.launch { offsetX.stop() } },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = offsetX.value + dragAmount
                            // Left only: rightward movement is clamped
                            // strictly at 0, no rubber-band reveal.
                            val resisted = when {
                                next > 0f -> 0f
                                next < -deletePx -> -deletePx + (next + deletePx) * 0.22f
                                else -> next
                            }
                            scope.launch { offsetX.snapTo(resisted) }
                        },
                        onDragEnd = {
                            when {
                                offsetX.value < -deletePx -> onDelete()
                                offsetX.value < -revealPx * 0.45f -> settle(-revealPx)
                                else -> settle(0f)
                            }
                        },
                        onDragCancel = {
                            settle(if (offsetX.value < -revealPx * 0.45f) -revealPx else 0f)
                        },
                    )
                },
        ) {
            MiuixListRow(
                streamer, followed,
                onOpen = {
                    // Tapping an open row closes it instead of opening the room.
                    if (offsetX.value < -4f) settle(0f) else onOpen()
                },
                onToggleFollow = onToggleFollow,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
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
    onButtonBounds: (Rect) -> Unit = {},
    buttonHidden: () -> Boolean = { false },
    buttonRebound: GraphicsLayerScope.() -> Unit = {},
) {
    // Same light/dark decision as LiquidBottomTabs (system theme), so the
    // button glass cannot pick the opposite container colour from the dock
    // when the app theme differs from the system theme.
    val light = !isSystemInDarkTheme()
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
    // Only a *change* of the pager-driven index may sync the capsule. Re-running
    // this effect with the same (stale) index after a tap moved dockIndex used
    // to drag the capsule back to the old tab, so the tap bounced and the page
    // never switched.
    val prevSelectedIndex = remember { androidx.compose.runtime.mutableIntStateOf(selectedIndex) }
    androidx.compose.runtime.LaunchedEffect(selectedIndex) {
        val changed = selectedIndex != prevSelectedIndex.intValue
        prevSelectedIndex.intValue = selectedIndex
        if (changed && selectedIndex in tabs.indices && selectedIndex != dockIndex.intValue) {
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
    // Identical to LiquidBottomTabs' container colour (0.4 alpha): the
    // button previously used 0.78, which made it read far more solid
    // than the dock capsule beside it.
    val containerColor = if (light) Color(0xFFFAFAFA).copy(0.4f) else Color(0xFF121212).copy(0.4f)

    Box(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Only the all-platforms button morphs: its whole 64dp glass
        // circle is the anchor (below), so the button glass itself
        // collapses/grows into the menu like the Miuix button. The
        // tabs capsule is not anchored and stays put.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                        // A tap already navigated immediately (see LiquidBottomTab
                        // below); the capsule-settle callback for that same tab
                        // must not navigate again (that would read as a re-tap
                        // and scroll the page to top). Capsule drags still land
                        // here with a different screen and navigate normally.
                        if (!isSyncEcho && tabs.getOrNull(index)?.screen != state.screen) {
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
                            // Navigate at once instead of waiting for the capsule
                            // animation to settle: waiting let a pager sync drag
                            // the capsule back before onTabSelected ever fired.
                            pendingSync.value = -1 to 0L
                            dockIndex.intValue = index
                            onNavigate(tab.screen)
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
            // Exactly level with the Liquid dock: the circle's diameter is
            // the dock capsule's full 64dp height. No Miuix popup anchor:
            // the Liquid all-platforms panel is a hand-written Kyant morph
            // (LiquidPlatformMorphPanel) that grows from this button's
            // window bounds with the dock's own backdrop, so the button
            // only reports its bounds and hides while the morph surface
            // (identical glass, identical rect at progress 0) replaces it.
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .onGloballyPositioned { onButtonBounds(it.boundsInWindow()) }
                    .graphicsLayer {
                        alpha = if (buttonHidden()) 0f else 1f
                        // Close rebound handed back from the morph panel,
                        // mirroring GlassPopupAnchorNode: once the panel
                        // drops below the visibility threshold the button
                        // itself carries the springs' undershoot.
                        if (!buttonHidden()) buttonRebound()
                    }
                    // Same Kyant sampling and glass parameters as the
                    // LiquidBottomTabs capsule: same backdrop instance,
                    // vibrancy + blur 8dp + lens 24/24, no highlight and
                    // no shadow (the capsule passes neither; backdrop
                    // 2.0.2 defaults both to null). Only the shape is
                    // the 64dp circle (Capsule at 64x64), matching the
                    // capsule's continuous-corner family.
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = { vibrancy(); blur(8.dp.toPx()); lens(24.dp.toPx(), 24.dp.toPx()) },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .clip(Capsule())
                    .clickable { onAllPlatforms() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(allPlatformsSymbolIcon(), contentDescription = "全部平台", tint = activeTint, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/**
 * Follow heart dispatcher: keeps the existing public signature for callers in
 * MiuixUi/MaterialUi, but the two styles have separate implementations below
 * (own size, icon, tint and motion spec; nothing shared but the signature).
 */
@Composable
fun FollowHeart(followed: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, iconSize: androidx.compose.ui.unit.Dp = 24.dp) {
    if (LocalMiuixStyle.current) {
        MiuixFollowHeart(followed, onToggle, modifier, iconSize)
    } else {
        MaterialFollowHeart(followed, onToggle, modifier, iconSize)
    }
}

/** Miuix follow heart: Miuix IconButton defaults (40dp min touch target),
 * Symbol Favorites icon, GlassMotion scale-in spring for the toggle pop. */
@Composable
private fun MiuixFollowHeart(followed: Boolean, onToggle: () -> Unit, modifier: Modifier, iconSize: androidx.compose.ui.unit.Dp) {
    var nonce by remember { mutableStateOf(0) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(nonce) {
        if (nonce > 0) {
            scale.snapTo(0.6f)
            scale.animateTo(1f, top.yukonga.miuix.kmp.glass.GlassMotion.scaleIn())
        }
    }
    val tint by androidx.compose.animation.animateColorAsState(
        if (followed) Color(0xFFFF2D55) else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        animationSpec = top.yukonga.miuix.kmp.glass.GlassMotion.default(),
        label = "miuixHeartTint",
    )
    top.yukonga.miuix.kmp.basic.IconButton(
        onClick = { nonce += 1; onToggle() },
        modifier = modifier,
    ) {
        Icon(
            imageVector = (if (followed) MiuixIcons.Symbol.FavoritesFill else MiuixIcons.Symbol.Favorites).toImageVector(),
            contentDescription = if (followed) "取消关注" else "关注",
            tint = tint,
            modifier = Modifier.size(iconSize).graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
    }
}

/** Material follow heart: 48dp touch target (Material minimum), Material
 * Favorite icon, expressive MotionScheme spatial spec for the toggle pop. */
@Composable
private fun MaterialFollowHeart(followed: Boolean, onToggle: () -> Unit, modifier: Modifier, iconSize: androidx.compose.ui.unit.Dp) {
    var nonce by remember { mutableStateOf(0) }
    val scale = remember { Animatable(1f) }
    val popSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(nonce) {
        if (nonce > 0) {
            scale.snapTo(0.6f)
            scale.animateTo(1f, popSpec)
        }
    }
    val tint by androidx.compose.animation.animateColorAsState(
        if (followed) Color(0xFFFF2D55) else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "materialHeartTint",
    )
    androidx.compose.material3.IconButton(
        onClick = { nonce += 1; onToggle() },
        modifier = modifier.size(48.dp),
    ) {
        androidx.compose.material3.Icon(
            imageVector = if (followed) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = if (followed) "取消关注" else "关注",
            tint = tint,
            modifier = Modifier.size(iconSize).graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
    }
}
