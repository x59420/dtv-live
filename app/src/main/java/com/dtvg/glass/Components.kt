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
import androidx.compose.foundation.layout.heightIn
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
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import kotlin.math.roundToInt
import kotlinx.coroutines.launch


/** How long a pager->dock sync may suppress its own onTabSelected callback.
 * Generous vs the capsule spring, short enough to never eat a later tap. */
private const val SYNC_SUPPRESS_TIMEOUT_MS = 800L

/**
 * Half-expand behaviour for content-heavy Miuix sheets (GlassBottomSheet has no
 * partially-expanded API): the sheet height is capped at about half the screen
 * and drags up to near-full height (status bar left clear); dragging down past
 * the dismiss threshold dismisses. Scrim tap / sheet drag dismissal stay with
 * GlassBottomSheet itself.
 *
 * The cap is a maximum, not a fixed height: short content wraps to its natural
 * height (no empty sheet area), long scrollable content fills the cap and can
 * be pulled up. Callers must therefore NOT wrap this in fillMaxSize or give the
 * content fillMaxSize/fillMaxHeight -- that forces GlassBottomSheet to measure
 * a full-screen sheet and the cap never applies.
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
    var fraction by remember { mutableFloatStateOf(0.5f) }
    var dragging by remember { mutableStateOf(false) }
    val animated by androidx.compose.animation.core.animateFloatAsState(
        targetValue = fraction,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 400f),
        label = "sheetFraction",
    )
    val shown = if (dragging) fraction else animated
    Column(Modifier.fillMaxWidth().heightIn(max = (screenH * shown).dp)) {
        Box(
            Modifier.fillMaxWidth().height(40.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            dragging = false
                            when {
                                fraction < 0.34f -> onDismiss()
                                fraction < 0.62f -> fraction = 0.5f
                                else -> fraction = 0.86f
                            }
                        },
                        onDragCancel = { dragging = false; fraction = if (fraction < 0.68f) 0.5f else 0.86f },
                    ) { change, dragAmount ->
                        change.consume()
                        val delta = with(density) { dragAmount.toDp().value } / screenH
                        fraction = (fraction - delta).coerceIn(0.2f, 0.86f)
                    }
                },
        ) {
            // Intentionally empty: see the KDoc above (no duplicate drag pill).
        }
        // fill=false: short content keeps its natural height instead of
        // stretching to the cap; long content is capped and scrolls/pulls up.
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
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
 * two styles never share this UI.
 *
 * miuix 0.9.5-rc06 has no SwipeToDismiss / swipe-action component (checked the
 * miuix-ui and miuix-glass sources: no such API), so this follows the closest
 *规范 shape instead: a spring-settled reveal (Animatable, like the foundation
 * anchored-draggable pattern) with the Miuix Symbol Delete icon + label on the
 * theme error colour. Swipe RIGHT to reveal the delete action on the left
 * (same direction the user performs and Material's StartToEnd uses), tap the
 * revealed action to delete, swipe far past the reveal to delete directly,
 * tap the open row to close it. Previously this only revealed on a left
 * swipe, so a right swipe just dragged the card right over empty space.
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
    val rowRadius = 16.dp
    fun settle(target: Float) {
        scope.launch {
            offsetX.animateTo(
                target,
                androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 500f),
            )
        }
    }
    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(rowRadius))) {
        // Delete action layer underneath, anchored to the LEFT edge: it is
        // uncovered as the card slides right.
        Box(
            modifier = Modifier.matchParentSize().background(MiuixTheme.colorScheme.error),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (offsetX.value > 4f) {
                Column(
                    modifier = Modifier.size(width = 92.dp, height = 64.dp)
                        .clickable(onClick = onDelete),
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
        Box(
            modifier = Modifier.fillMaxWidth()
                .background(MiuixTheme.colorScheme.surface)
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(streamer.key) {
                    detectHorizontalDragGestures(
                        onDragStart = { scope.launch { offsetX.stop() } },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = offsetX.value + dragAmount
                            val resisted = when {
                                next < 0f -> next * 0.25f
                                next > deletePx -> deletePx + (next - deletePx) * 0.22f
                                else -> next
                            }
                            scope.launch { offsetX.snapTo(resisted) }
                        },
                        onDragEnd = {
                            when {
                                offsetX.value > deletePx -> onDelete()
                                offsetX.value > revealPx * 0.45f -> settle(revealPx)
                                else -> settle(0f)
                            }
                        },
                        onDragCancel = {
                            settle(if (offsetX.value > revealPx * 0.45f) revealPx else 0f)
                        },
                    )
                },
        ) {
            MiuixListRow(
                streamer, followed,
                onOpen = {
                    // Tapping an open row closes it instead of opening the room.
                    if (offsetX.value > 4f) settle(0f) else onOpen()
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
    val containerColor = if (light) Color(0xFFFAFAFA).copy(0.78f) else Color(0xFF121212).copy(0.78f)
    var showPlatformPopup by remember { mutableStateOf(false) }
    val platformAnchor = rememberGlassPopupAnchor()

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
            // Optically level with the Liquid dock (64dp): a circle at the
            // full bar height reads larger than the wide capsule beside it,
            // so the button is inset to 56dp to look the same height.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = { vibrancy(); blur(8.dp.toPx()); lens(28.dp.toPx(), 28.dp.toPx()) },
                        highlight = { Highlight.Default },
                        shadow = { Shadow(radius = 14.dp, alpha = if (dark) 0.8f else 0.5f) },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .clip(CircleShape)
                    .glassPopupAnchor(platformAnchor, cornerRadius = 28.dp)
                    .clickable { showPlatformPopup = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(allPlatformsSymbolIcon(), contentDescription = "全部平台", tint = activeTint, modifier = Modifier.size(24.dp).glassPopupAnchorContent(platformAnchor))
            }
        }
        // Optically level Liquid glass button morphs/grows into the platform menu.
        GlassTransformPopup(
            show = showPlatformPopup,
            onDismissRequest = { showPlatformPopup = false },
            anchor = platformAnchor,
            backdrop = null,
            anchorContent = {
                Icon(allPlatformsSymbolIcon(), contentDescription = "全部平台", tint = activeTint, modifier = Modifier.size(24.dp))
            },
        ) {
            Platform.entries.forEach { p ->
                GlassPopupItem(text = p.title, onClick = {
                    showPlatformPopup = false
                    state.platform = p
                    onNavigate(Screen.PLATFORM)
                })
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
