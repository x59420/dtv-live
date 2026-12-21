package com.dtvg.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.squircle.squircleClip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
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
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.folmeSpring


/** How long a pager->dock sync may suppress its own onTabSelected callback.
 * Generous vs the capsule spring, short enough to never eat a later tap. */
private const val SYNC_SUPPRESS_TIMEOUT_MS = 800L

/**
 * Half-expand behaviour for content-heavy Miuix sheets (GlassBottomSheet has no
 * partially-expanded API): the sheet height is capped at about half the screen
 * and drags up to near-full height (status bar left clear). Once it has been
 * pulled up to expanded, dragging down dismisses it directly -- it never
 * settles back at the half-open height. Scrim tap / sheet drag dismissal stay
 * with GlassBottomSheet itself.
 *
 * The cap is a maximum, not a fixed height: short content wraps to its natural
 * height (no empty sheet area), long scrollable content fills the cap and can
 * be pulled up. Callers must therefore NOT wrap this in fillMaxSize or give the
 * content fillMaxSize/fillMaxHeight -- that forces GlassBottomSheet to measure
 * a full-screen sheet and the cap never applies.
 *
 * Sheets that pass [title] render their own handle + title here (callers null
 * the sheet title and set its dragHandleColor transparent): GlassBottomSheet's
 * own handle damps upward drags to zero, so only an owned header lets the
 * visible 横条 drag up to expand. Without a title the invisible strip below
 * stays as the expand-drag area and the sheet's handle remains visible.
 */
@Composable
fun ExpandableSheetContent(onDismiss: () -> Unit, title: String? = null, content: @Composable () -> Unit) {
    val screenH = LocalConfiguration.current.screenHeightDp.toFloat()
    val density = LocalDensity.current
    val screenHPx = with(density) { screenH.dp.toPx() }
    // Logical fraction, updated synchronously by drag/nested-scroll callbacks
    // for consumption maths. It is never read in composition, so dragging
    // does not recompose the sheet content every frame.
    var fraction by remember { mutableFloatStateOf(0.5f) }
    // Displayed fraction, read only in the layout phase below (the upstream
    // BottomSheetContentLayout pattern: Animatable offset + conflated snap
    // channel), so the sheet tracks the finger 1:1 with relayout only.
    // Previously content drags went through animateFloatAsState, whose
    // spring chased the finger and felt laggy/insensitive.
    val fractionAnim = remember { Animatable(0.5f) }
    val snapChannel = remember { Channel<Float>(capacity = Channel.CONFLATED) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(snapChannel) {
        for (target in snapChannel) {
            // A snap queued just before release must not cancel the settle.
            if (settleJob?.isActive != true) fractionAnim.snapTo(target)
        }
    }
    // Set once the sheet reaches the expanded height; from then on a
    // pull-down closes the sheet instead of returning to half-open.
    var expandedOnce by remember { mutableStateOf(false) }
    // Upstream DragHandleArea press animation (BottomSheetContentLayout):
    // press scale 1 -> 1.15 and width 45 -> 55dp over 100ms, release back
    // over 150ms. The half/expanded fractions below are the intentional
    // drawer deviation (adaptive half sheet, pull up to expand, pull down
    // to dismiss) and are not upstream BottomSheet geometry.
    val handlePressScale = remember { Animatable(1f) }
    val handlePressWidth = remember { Animatable(45f) }
    fun animateHandlePressDown() {
        scope.launch { handlePressScale.animateTo(1.15f, tween(durationMillis = 100)) }
        scope.launch { handlePressWidth.animateTo(55f, tween(durationMillis = 100)) }
    }
    fun animateHandlePressRelease() {
        scope.launch { handlePressScale.animateTo(1f, tween(durationMillis = 150)) }
        scope.launch { handlePressWidth.animateTo(45f, tween(durationMillis = 150)) }
    }

    fun snapFraction(value: Float) {
        fraction = value
        snapChannel.trySend(value)
    }
    // Settle on the Glass sheet spec (SheetMotion.Glass settleSpec:
    // folmeSpring damping 0.85, response 0.35), carrying release velocity.
    fun settle(target: Float, velocityPxPerSec: Float = 0f) {
        fraction = target
        settleJob?.cancel()
        settleJob = scope.launch {
            fractionAnim.animateTo(
                target,
                animationSpec = folmeSpring(damping = 0.85f, response = 0.35f),
                initialVelocity = -velocityPxPerSec / screenHPx,
            )
        }
    }
    fun interruptSettle() {
        if (settleJob?.isActive == true) {
            settleJob?.cancel()
            fraction = fractionAnim.value
        }
    }
    fun onRelease(velocityPxPerSec: Float) {
        when {
            fraction < 0.34f -> onDismiss()
            // Expanded then pulled down: close directly, no half-open
            // stop. A short tug (<0.08 of the screen) still springs back
            // to expanded below.
            expandedOnce && fraction < 0.78f -> onDismiss()
            fraction < 0.62f -> settle(0.5f, velocityPxPerSec)
            else -> { expandedOnce = true; settle(0.86f, velocityPxPerSec) }
        }
    }
    // Dragging the sheet's own handle can never expand it: GlassBottomSheet
    // damps upward handle drags to zero (it only knows dismiss). Sheets that
    // pass a title therefore render their own handle + title inside this
    // content (callers null the sheet title and make its handle transparent)
    // so the visible 横条 itself drags up to expand and down to dismiss.
    // Content scroll does the same via nested scroll: pulling the list up
    // expands the sheet first; once expanded, pulling down past the list
    // top dismisses directly instead of collapsing back to half.
    // Header drag uses Modifier.draggable like the upstream handle area,
    // so deltas and release velocity follow the finger directly.
    val dragState = rememberDraggableState { deltaPx ->
        snapFraction((fraction - deltaPx / screenHPx).coerceIn(0.2f, 0.86f))
    }
    val dragModifier = Modifier.draggable(
        orientation = Orientation.Vertical,
        state = dragState,
        onDragStarted = { interruptSettle(); animateHandlePressDown() },
        onDragStopped = { velocity -> animateHandlePressRelease(); onRelease(velocity) },
    )
    val expandConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            interruptSettle()
            val delta = available.y
            if (delta >= 0f || fraction >= 0.86f) return Offset.Zero
            val next = (fraction - delta / screenHPx).coerceAtMost(0.86f)
            val consumed = (next - fraction) * screenHPx
            snapFraction(next)
            if (next >= 0.86f) expandedOnce = true
            return Offset(0f, -consumed)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val delta = available.y
            // Before expansion the sheet only shrinks back to half; once
            // expanded it follows the finger all the way down and the
            // release (onPreFling) dismisses it instead of stopping at half.
            val floor = if (expandedOnce) 0.2f else 0.5f
            if (delta <= 0f || fraction <= floor) return Offset.Zero
            val next = (fraction - delta / screenHPx).coerceAtLeast(floor)
            val used = (fraction - next) * screenHPx
            snapFraction(next)
            return Offset(0f, used)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (fraction >= 0.86f) return Velocity.Zero
            if (expandedOnce) {
                // Release after pulling down from expanded: dismiss
                // directly unless it was only a short tug back near the
                // expanded height with no downward fling.
                if (available.y > 0f || fraction < 0.78f) onDismiss()
                else settle(0.86f, available.y)
                return available
            }
            if (fraction <= 0.5f) return Velocity.Zero
            if (available.y < 0f || fraction > 0.68f) {
                expandedOnce = true
                settle(0.86f, available.y)
            } else {
                settle(0.5f, available.y)
            }
            return available
        }
    }
    Column(
        Modifier.fillMaxWidth()
            // Title mode shifts up over the sheet's (transparent) handle area
            // and grows the cap by the same 24dp so the bottom stays aligned.
            .then(if (title != null) Modifier.offset(y = (-24).dp) else Modifier)
            // Height cap read in the layout phase only: dragging relayouts
            // without recomposing the content.
            .layout { measurable, constraints ->
                val capPx = ((screenH * fractionAnim.value).dp +
                    if (title != null) 24.dp else 0.dp).roundToPx()
                val maxHeight = capPx.coerceIn(0, constraints.maxHeight)
                val placeable = measurable.measure(
                    constraints.copy(minHeight = minOf(constraints.minHeight, maxHeight), maxHeight = maxHeight),
                )
                layout(placeable.width, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            }
            .nestedScroll(expandConnection),
    ) {
        if (title != null) {
            Column(
                Modifier.fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            animateHandlePressDown()
                            tryAwaitRelease()
                            animateHandlePressRelease()
                        })
                    }
                    .then(dragModifier),
            ) {
                Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(width = handlePressWidth.value.dp, height = 4.dp)
                            .graphicsLayer { scaleY = handlePressScale.value }
                            .clip(RoundedCornerShape(2.dp))
                            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.2f)),
                    )
                }
                Box(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    top.yukonga.miuix.kmp.basic.Text(
                        title,
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().height(40.dp).then(dragModifier))
        }
        // fill=false: short content keeps its natural height instead of
        // stretching to the cap; long content is capped and scrolls/pulls up.
        Box(Modifier.fillMaxWidth().weight(1f, fill = false)) { content() }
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
        // Delete action layer underneath, anchored to the RIGHT edge: it is
        // uncovered as the card slides left.
        Box(
            modifier = Modifier.matchParentSize().background(MiuixTheme.colorScheme.error),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (offsetX.value < -4f) {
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
                // offset must come BEFORE background: modifiers apply
                // outside-in, so a background placed before the offset is
                // drawn at the unshifted bounds and stays behind covering
                // the delete action while only the row content slides.
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .background(MiuixTheme.colorScheme.surface)
                .pointerInput(streamer.key) {
                    detectHorizontalDragGestures(
                        onDragStart = { scope.launch { offsetX.stop() } },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = offsetX.value + dragAmount
                            val resisted = when {
                                next > 0f -> next * 0.25f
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
    platformAnchor: GlassPopupAnchor,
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

    Box(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Only the all-platforms button morphs: its whole 56dp glass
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
            // Optically level with the Liquid dock (64dp): a circle at the
            // full bar height reads larger than the wide capsule beside it,
            // so the button is inset to 56dp to look the same height.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .glassPopupAnchor(platformAnchor, cornerRadius = 28.dp, floating = true)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = { vibrancy(); blur(8.dp.toPx()); lens(28.dp.toPx(), 28.dp.toPx()) },
                        highlight = { Highlight.Default },
                        shadow = { Shadow(radius = 14.dp, alpha = if (dark) 0.8f else 0.5f) },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .clip(CircleShape)
                    .clickable { onAllPlatforms() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(allPlatformsSymbolIcon(), contentDescription = "全部平台", tint = activeTint, modifier = Modifier.size(24.dp).glassPopupAnchorContent(platformAnchor))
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
