@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.dtvg.glass

import android.app.Activity
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brightness1
import androidx.compose.material.icons.filled.Brightness3
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.outlined.Apps as OutlinedApps
import androidx.compose.material.icons.outlined.History as OutlinedHistory
import androidx.compose.material.icons.outlined.Home as OutlinedHome
import androidx.compose.material.icons.outlined.Settings as OutlinedSettings
import androidx.compose.material.icons.outlined.SmartDisplay as OutlinedSmartDisplay
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check as RoundedCheck
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.ripple
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

/** Force the large title back to fully expanded (programmatic scroll-to-top and
 *  tab switches produce no nested-scroll delta, so the bar would stay collapsed). */
private fun TopAppBarScrollBehavior.expandTopBar() {
    state.heightOffset = 0f
    state.contentOffset = 0f
}

/**
 * Whenever the page list rests at its very top, the large title must be
 * expanded — but never while a scroll is in progress. The exit-until-collapsed
 * behaviour collapses the bar in onPreScroll, before the list itself moves:
 * enforcing "at top => expanded" during the gesture reset heightOffset on
 * every delta, so the bar re-consumed the next delta forever and the list
 * could never scroll up at all (swiping down still worked, because expanding
 * happens in onPostScroll). Gating on !isScrollInProgress leaves the gesture
 * (collapse first, then the list scrolls; scroll back down and the bar
 * re-expands from the leftover delta) entirely to the scroll behaviour, and
 * only settles the title once scrolling stops — which also covers the
 * snap/fling animation still writing heightOffset after the list reaches
 * the top, and programmatic scroll-to-top / tab switches that produce no
 * nested-scroll delta. rememberUpdatedState keeps the checks on the current
 * list state — the platform page swaps its grid state per platform, and an
 * effect capturing the first one would watch a stale state forever.
 */
@Composable
private fun ExpandTopBarAtTop(
    scrollBehavior: TopAppBarScrollBehavior,
    atTop: () -> Boolean,
    isScrolling: () -> Boolean,
) {
    val currentAtTop by rememberUpdatedState(atTop)
    val currentIsScrolling by rememberUpdatedState(isScrolling)
    LaunchedEffect(scrollBehavior) {
        androidx.compose.runtime.snapshotFlow {
            Triple(currentAtTop(), currentIsScrolling(), scrollBehavior.state.heightOffset)
        }.collect { (top, scrolling, heightOffset) ->
            if (top && !scrolling && heightOffset != 0f) scrollBehavior.expandTopBar()
        }
    }
}

/**
 * Material interface style (KernelSU UiMode.Material): same screens, state and gestures
 * as the Miuix interface, Material components throughout, player included. Only the
 * navigation/pager gesture machinery is shared with Miuix, as in KernelSU.
 */

/** Material long-press text menu: the system floating toolbar is replaced by
 *  a Material floating pill (surfaceContainer, tonal elevation) for every
 *  input field in this style. Miuix has its own equivalent in MiuixUi.kt. */
private class MaterialTextToolbar : TextToolbar {
    var rect by mutableStateOf<Rect?>(null)
        private set
    var onCopy by mutableStateOf<(() -> Unit)?>(null)
        private set
    var onPaste by mutableStateOf<(() -> Unit)?>(null)
        private set
    var onCut by mutableStateOf<(() -> Unit)?>(null)
        private set
    var onSelectAll by mutableStateOf<(() -> Unit)?>(null)
        private set

    override val status: TextToolbarStatus
        get() = if (rect != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        this.rect = rect
        onCopy = onCopyRequested
        onPaste = onPasteRequested
        onCut = onCutRequested
        onSelectAll = onSelectAllRequested
    }

    override fun hide() {
        rect = null
        onCopy = null
        onPaste = null
        onCut = null
        onSelectAll = null
    }
}

@Composable
private fun MaterialTextToolbarHost(content: @Composable () -> Unit) {
    val toolbar = remember { MaterialTextToolbar() }
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTextToolbar provides toolbar) { content() }
        val rect = toolbar.rect
        if (rect != null) {
            val provider = remember(rect, gapPx) {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset {
                        val x = (rect.center.x - popupContentSize.width / 2f).toInt()
                            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                        val above = (rect.top - popupContentSize.height - gapPx).toInt()
                        val y = if (above >= 0) above else (rect.bottom + gapPx).toInt()
                        return IntOffset(x, y.coerceAtLeast(0))
                    }
                }
            }
            Popup(
                popupPositionProvider = provider,
                onDismissRequest = { toolbar.hide() },
                properties = PopupProperties(focusable = false),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 3.dp,
                    tonalElevation = 3.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        @Composable
                        fun Item(label: String, action: (() -> Unit)?, keepOpen: Boolean = false) {
                            if (action == null) return
                            TextButton(onClick = {
                                action()
                                if (!keepOpen) toolbar.hide()
                            }) { Text(label) }
                        }
                        Item("剪切", toolbar.onCut)
                        Item("复制", toolbar.onCopy)
                        Item("粘贴", toolbar.onPaste)
                        // Select-all re-shows the menu with fresh actions; keep it open.
                        Item("全选", toolbar.onSelectAll, keepOpen = true)
                    }
                }
            }
        }
    }
}

@Composable
fun MaterialApp(state: AppState) {
    MaterialTextToolbarHost { MaterialAppContent(state) }
}

@Composable
private fun MaterialAppContent(state: AppState) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.pendingSnackbar) {
        val msg = state.pendingSnackbar ?: return@LaunchedEffect
        state.pendingSnackbar = null
        runCatching { snackbarHostState.showSnackbar(msg) }
    }
    var showPlatforms by remember { mutableStateOf(false) }
    // KernelSU wiring: every screen owns its scrollBehavior (created in the screen
    // composable there); one shared behavior carried the collapsed state across tabs,
    // so a page whose list was already at the top kept a collapsed large title.
    val homeScrollBehaviorState = rememberTopAppBarState()
    val homeScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(homeScrollBehaviorState)
    val platformScrollBehaviorState = rememberTopAppBarState()
    val platformScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(platformScrollBehaviorState)
    val recentScrollBehaviorState = rememberTopAppBarState()
    val recentScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(recentScrollBehaviorState)
    val settingsScrollBehaviorState = rememberTopAppBarState()
    val settingsScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(settingsScrollBehaviorState)
    val searchScrollBehaviorState = rememberTopAppBarState()
    val searchScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(searchScrollBehaviorState)
    val themeScrollBehaviorState = rememberTopAppBarState()
    val themeScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(themeScrollBehaviorState)
    fun scrollBehaviorFor(screen: Screen): TopAppBarScrollBehavior = when (screen) {
        Screen.HOME -> homeScrollBehavior
        Screen.PLATFORM -> platformScrollBehavior
        Screen.RECENT -> recentScrollBehavior
        Screen.SETTINGS -> settingsScrollBehavior
        Screen.SEARCH -> searchScrollBehavior
        Screen.THEME -> themeScrollBehavior
        else -> homeScrollBehavior
    }
    val tabs = listOf(
        DockTabFor(Screen.HOME, state.platform),
        DockTabFor(Screen.PLATFORM, state.platform),
        DockTabFor(Screen.RECENT, state.platform),
        DockTabFor(Screen.SETTINGS, state.platform),
    )
    val tabScreens = listOf(Screen.HOME, Screen.PLATFORM, Screen.RECENT, Screen.SETTINGS)
    val dockIndex = tabs.indexOfFirst { it.screen == state.screen }.let { if (it >= 0) it else 0 }
    val pagerState = rememberPagerState(
        initialPage = tabScreens.indexOf(state.screen).coerceAtLeast(0),
        pageCount = { tabScreens.size },
    )
    // Only a user-dragged swipe may drive state.screen from the pager. A tap
    // sets state.screen first and animates the pager after it; letting the
    // still-settled old page write back during that animation overwrote the
    // tap, so the tab occasionally bounced back and never switched.
    val pagerDragged by pagerState.interactionSource.collectIsDraggedAsState()
    var pagerWasDragged by remember { mutableStateOf(false) }
    // Tap intent: the tab a tap asked for, until the pager settles on it.
    // While it is pending, pager write-back must never overwrite the tap:
    // a far tap (page 0 -> 3) settles through intermediate pages, and a
    // stale "was dragged" flag used to write those intermediates into
    // state.screen, cancelling the tap (tab bounced back, no switch).
    var tapIntent by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pagerDragged) {
        if (pagerDragged) {
            // A real finger swipe supersedes any pending tap.
            pagerWasDragged = true
            tapIntent = null
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        val intent = tapIntent
        when {
            intent != null -> {
                if (pagerState.settledPage == intent) {
                    tapIntent = null
                    pagerWasDragged = false
                }
                // Intermediate settled pages during a tap animation are
                // ignored: the tap target stays in state.screen.
            }
            pagerWasDragged && state.screen in tabScreens -> {
                pagerWasDragged = false
                state.screen = tabScreens[pagerState.settledPage]
            }
        }
    }
    // Keyed on isScrollInProgress too: if a tap lands while the pager is still
    // scrolling/flinging, animateScrollToPage is cancelled; retry once the
    // pager rests instead of leaving state.screen and the page disagreeing.
    LaunchedEffect(state.screen) {
        val idx = tabScreens.indexOf(state.screen)
        // Also animate when idx == settledPage but the pager is parked mid-page:
        // rapid taps A->B->A cancel the first animation, and the old
        // settledPage != idx check then skipped the trip back, leaving half a page.
        if (idx >= 0 && !pagerDragged &&
            (pagerState.settledPage != idx || pagerState.currentPageOffsetFraction != 0f)
        ) {
            // Record intent before animating so settled-page write-back
            // cannot overwrite this tap mid-flight. animateScrollToPage
            // also cancels any competing snap-guard animation: latest
            // tap always wins.
            tapIntent = idx
            pagerState.animateScrollToPage(idx, animationSpec = PagerNavigationSpringSpec)
        }
    }
    // Tap-intent watchdog: if the tap animation was cancelled by anything
    // other than a finger swipe and the pager never settled on the target,
    // drive it there again instead of leaving the tap rejected.
    LaunchedEffect(tapIntent) {
        val intent = tapIntent ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1200)
        if (tapIntent == intent && pagerState.settledPage != intent && !pagerDragged) {
            runCatching { pagerState.animateScrollToPage(intent, animationSpec = PagerNavigationSpringSpec) }
        }
        // Always clear after the single retry: a stuck intent disabled the
        // snap guard and swipe write-back forever, so the pager could park
        // mid-page and taps/swipes stopped switching anything.
        if (tapIntent == intent) {
            tapIntent = null
            pagerWasDragged = false
        }
    }
    // Snap guard: if a swipe/animation is interrupted and the pager comes to rest
    // between pages, settle onto the nearest whole page instead of staying half-way.
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (tapIntent == null && !pagerState.isScrollInProgress && kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.01f) {
            kotlinx.coroutines.delay(80)
            if (tapIntent == null && !pagerState.isScrollInProgress && kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.01f) {
                pagerState.animateScrollToPage(pagerState.currentPage, animationSpec = PagerNavigationSpringSpec)
            }
        }
    }
    val onNavigate: (Screen) -> Unit = { target ->
        if (state.screen != Screen.PLAYER) {
            if (target == state.screen && target != Screen.PLATFORM) {
                state.requestScrollTop()
            } else {
                val idx = tabScreens.indexOf(target)
                if (idx >= 0) tapIntent = idx
                pagerWasDragged = false
                state.screen = target
            }
        }
    }
    // NavDisplay back stack mirrors state.screen (the single source of truth; navigate/
    // goBack semantics unchanged). Declared above the player branch so the stack survives
    // a trip to the player, which lives outside NavDisplay.
    val navBackStack = rememberNavBackStack<DtvRoute>(DtvRoute.Main)
    // Material predictive back was already correct on device; keep the
    // 1.1.1 wiring exactly (effect-driven stack sync below) and do not
    // mirror the Miuix-side changes here.
    var lastTabScreen by remember { mutableStateOf(Screen.HOME) }
    // Effect-driven stack sync (1.1.1 form, device-verified fine):
    // Predictive back on: the subpage is pushed over the Main entry, so the
    // previous tab page stays underneath (垫底) and is revealed by the gesture.
    // Off: the subpage is NOT pushed -- Main renders it directly with nothing
    // underneath (不垫), and an explicit BackHandler below handles back.
    // Only Search/Theme are routes; the player never enters NavDisplay.
    fun syncNavStack() {
        if (!state.enablePredictiveBack) {
            while (navBackStack.size > 1) navBackStack.removeAt(navBackStack.lastIndex)
            if (state.screen in tabScreens) lastTabScreen = state.screen
            return
        }
        when (state.screen) {
            Screen.SEARCH, Screen.THEME -> {
                val route = if (state.screen == Screen.SEARCH) DtvRoute.Search else DtvRoute.Theme
                if (navBackStack.lastOrNull() != route) {
                    // Replace a stale subpage entry instead of stacking two.
                    if (navBackStack.size > 1) navBackStack.removeAt(navBackStack.lastIndex)
                    navBackStack.add(route)
                }
            }
            // Player is not a route: leave the stack untouched so returning to a
            // subpage (search -> player -> back) lands back on that subpage entry.
            Screen.PLAYER -> Unit
            else -> {
                lastTabScreen = state.screen
                while (navBackStack.size > 1) navBackStack.removeAt(navBackStack.lastIndex)
            }
        }
    }
    val navigateSubpage: (Screen) -> Unit = { target -> state.navigate(target) }
    val handleBack: () -> Unit = {
        when (state.screen) {
            Screen.PLAYER -> {
                val c = state.localContext
                c.stopService(android.content.Intent(c, PlaybackService::class.java))
                state.backFromPlayer()
            }
            Screen.SEARCH, Screen.THEME -> {
                if (!state.goBack()) {
                    state.screen = if (state.screen == Screen.THEME) Screen.SETTINGS else Screen.PLATFORM
                }
            }
            else -> state.screen = Screen.HOME
        }
    }
    LaunchedEffect(state.screen, state.enablePredictiveBack) { syncNavStack() }
    // Subpage back (system gesture/button and swipe-dismiss) goes through NavDisplay
    // onBack, predictive transition included; only tab -> HOME and player exit keep an
    // explicit BackHandler. HOME keeps none so system back still exits the app.
    if (state.screen == Screen.PLAYER || (state.screen in tabScreens && state.screen != Screen.HOME) ||
        // Predictive back off: no NavDisplay entry to pop, so subpages need
        // their own back handling or system back would exit the app.
        (!state.enablePredictiveBack && (state.screen == Screen.SEARCH || state.screen == Screen.THEME))
    ) {
        androidx.activity.compose.BackHandler { handleBack() }
    }
    if (state.screen == Screen.PLAYER) {
        Box(Modifier.fillMaxSize()) {
            // Material player: no MiuixPlayerStyle wrapper, LocalMiuixStyle stays
            // false so Screens.kt renders the Material player UI.
            PlayerScreen(state, onExit = {
                val c = state.localContext
                c.stopService(android.content.Intent(c, PlaybackService::class.java))
                state.backFromPlayer()
            })
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    } else {
        // One shell per NavDisplay entry. forced pins a subpage entry to its own screen so
        // it does not switch early during the transition; the Main entry follows the tab
        // screen, falling back to the last tab while a subpage is on top so the page
        // underneath stays the real tab page.
        @Composable
        fun Shell(forced: Screen?) {
            val shellScreen = forced ?: when {
                state.screen in tabScreens -> state.screen
                // Predictive back off: Main renders the subpage itself, no underlay.
                !state.enablePredictiveBack && (state.screen == Screen.SEARCH || state.screen == Screen.THEME) -> state.screen
                else -> lastTabScreen
            }
            // Overlays/mini player/snackbar live only in the top entry's shell, otherwise
            // both entries would compose them (two sheets, two mini players) mid-transition.
            val shellActive = if (forced == null) {
                state.screen in tabScreens ||
                    (!state.enablePredictiveBack && (state.screen == Screen.SEARCH || state.screen == Screen.THEME))
            } else state.screen == forced
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    topBar = {
                        MaterialTopBar(
                            state = state,
                            screenOverride = shellScreen,
                            scrollBehavior = scrollBehaviorFor(shellScreen),
                            onAllPlatforms = { showPlatforms = true },
                            onSearch = { navigateSubpage(Screen.SEARCH) },
                            onBack = { if (state.screen == shellScreen) handleBack() },
                        )
                    },
                    snackbarHost = { if (shellActive) SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (shellScreen != Screen.SEARCH && shellScreen != Screen.THEME) {
                            MaterialBottomBar(
                                state = state,
                                tabs = tabs,
                                // Swipe preview follows currentPage and holds
                                // through release until settle (pagerWasDragged);
                                // targetPage + dropping on release made the tab
                                // snap back, pause, then jump.
                                selected = if (shellScreen in tabScreens && (pagerDragged || pagerWasDragged)) pagerState.currentPage else dockIndex,
                                onNavigate = onNavigate,
                                onAllPlatforms = { showPlatforms = true },
                            )
                        }
                    },
                ) { innerPadding ->
                    Box(
                        Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .nestedScroll(scrollBehaviorFor(shellScreen).nestedScrollConnection),
                    ) {
                        when (shellScreen) {
                            Screen.SEARCH -> MaterialSearch(state, innerPadding, searchScrollBehavior, onOpen = { state.openPlayer(it) })
                            Screen.THEME -> MaterialThemeSettings(state, innerPadding, themeScrollBehavior)
                            else -> {
                                val interceptPagerGestures = state.pagerInterceptionMode == 1
                                // Recent rows own horizontal drags (Material
                                // SwipeToDismissBox left-swipe delete); the
                                // pager must not steal them on that page.
                                val onRecentPage = tabScreens.getOrNull(pagerState.settledPage) == Screen.RECENT
                                val pagerFlingBehavior = PagerDefaults.flingBehavior(
                                    state = pagerState,
                                    snapAnimationSpec = PagerNavigationSpringSpec,
                                )
                                HorizontalPager(
                                    modifier = Modifier.pagerGestureOverride(
                                        pagerState = pagerState,
                                        flingBehavior = pagerFlingBehavior,
                                        mode = if (interceptPagerGestures) {
                                            PagerInterceptionMode.CrossAxis
                                        } else {
                                            PagerInterceptionMode.Native
                                        },
                                        enabled = !onRecentPage,
                                    ),
                                    state = pagerState,
                                    beyondViewportPageCount = 0,
                                    overscrollEffect = null,
                                    userScrollEnabled = !interceptPagerGestures && !onRecentPage,
                                    pageNestedScrollConnection = if (interceptPagerGestures) {
                                        PagerGestureNestedScrollConnection
                                    } else {
                                        PagerDefaults.pageNestedScrollConnection(
                                            state = pagerState,
                                            orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                                        )
                                    },
                                    flingBehavior = pagerFlingBehavior,
                                ) { page ->
                                    when (tabScreens[page]) {
                                        Screen.HOME -> MaterialHome(state, innerPadding, homeScrollBehavior)
                                        Screen.PLATFORM -> MaterialPlatform(state, innerPadding, platformScrollBehavior, onOpen = { state.openPlayer(it) })
                                        Screen.RECENT -> MaterialRecent(state, innerPadding, recentScrollBehavior, onOpen = { state.openPlayer(it) })
                                        else -> MaterialSettings(state, innerPadding, settingsScrollBehavior, onOpenTheme = { navigateSubpage(Screen.THEME) })
                                    }
                                }
                            }
                        }
                        if (shellActive) {
                        if (state.miniStreamer != null && state.allowPip) {
                            MiniPlayerWindow(state, onOpen = { state.openPlayer(state.miniStreamer!!) })
                        }
                        if (state.showCateSheet) MaterialCateSheet(state)
                        if (state.showPicker) MaterialPickerSheet(state)
                        if (showPlatforms) MaterialPlatformsSheet(state) { showPlatforms = false }
                            if (state.showBiliLoginSheet) {
                                BilibiliWebLoginSheet(
                                    state = state,
                                    onDismissRequest = { state.showBiliLoginSheet = false },
                                    onLoggedIn = {
                                        state.biliLoginNonce += 1
                                        state.showBiliLoginSheet = false
                                    },
                                    onCookieCaptured = { cookie ->
                                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                            state.api.saveBilibiliCookie(cookie)
                                            state.biliLoginNonce += 1
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        // Read outside the NavDisplay builder: the builder only reruns when its lambda
        // changes, so capturing the toggle here is what makes it take effect (KernelSU).
        val swipeDismiss = if (state.enablePredictiveBack && state.enableSwipeDismiss) NavSwipeDirection.LeftToRight else NavSwipeDirection.None
        NavDisplay(
            backStack = navBackStack,
            effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
            onBack = handleBack,
        ) {
            entry<DtvRoute.Main>(swipeDismiss = NavSwipeDirection.None) { Shell(null) }
            entry<DtvRoute.Search>(swipeDismiss = swipeDismiss) { Shell(Screen.SEARCH) }
            entry<DtvRoute.Theme>(swipeDismiss = swipeDismiss) { Shell(Screen.THEME) }
        }
    }
}


/** KernelSU SegmentedList defaultSegmentedColors: surfaceBright rows on the
 *  surfaceContainer page, supporting text onSurfaceVariant. */
@Composable
private fun materialSegmentedColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceBright,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
    supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** KernelSU defaultSingleSegmentedShape: segmentedShapes(index, count), a lone
 *  row takes shapes.large. */
@Composable
private fun materialSegmentedShapes(index: Int, count: Int): ListItemShapes {
    val base = ListItemDefaults.segmentedShapes(index, count)
    return if (count == 1) base.copy(shape = MaterialTheme.shapes.large) else base
}

/** KernelSU LocalListItemShapes: the group hands each row its segmented shape. */
private val LocalMaterialSegmentedShapes = compositionLocalOf<ListItemShapes?> { null }

/** KernelSU ExpressiveSwitch: check/close thumb icon + expressiveSwitchColors
 *  (full disabled set), row click toggles so onCheckedChange stays null and the
 *  interaction source is shared with the row. */
@Composable
private fun MaterialExpressiveSwitch(
    checked: Boolean,
    interactionSource: MutableInteractionSource,
) {
    val colors = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = null,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
        colors = SwitchDefaults.colors(
            checkedIconColor = colors.primary,
            uncheckedIconColor = colors.surfaceContainerHighest,
            disabledCheckedThumbColor = colors.surface.copy(alpha = 0.38f),
            disabledCheckedTrackColor = colors.onSurface.copy(alpha = 0.12f),
            disabledCheckedIconColor = colors.onSurface.copy(alpha = 0.12f),
            disabledUncheckedThumbColor = colors.outline.copy(alpha = 0.38f),
            disabledUncheckedTrackColor = colors.surfaceContainerHighest.copy(alpha = 0.12f),
            disabledUncheckedBorderColor = colors.onSurface.copy(alpha = 0.12f),
            disabledUncheckedIconColor = colors.surfaceContainerHighest,
        ),
        interactionSource = interactionSource,
    )
}

/**
 * Selection check with a draw-on + spring motion (pinned picker / category
 * sheet): the tick strokes itself in along its path while scaling up with a
 * slightly under-damped spring, and reverses on uncheck. Always composed so
 * both directions animate; 24dp box, primary stroke.
 */
@Composable
private fun MaterialAnimatedCheck(checked: Boolean, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "animatedCheck",
    )
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = modifier.size(24.dp).semantics {
            contentDescription = if (checked) "已选中" else "未选中"
        },
    ) {
        val drawn = progress.coerceIn(0f, 1f)
        if (drawn <= 0f) return@Canvas
        val scale = 0.7f + 0.3f * progress
        val center = Offset(size.width / 2f, size.height / 2f)
        val points = listOf(
            Offset(size.width * 0.20f, size.height * 0.55f),
            Offset(size.width * 0.42f, size.height * 0.76f),
            Offset(size.width * 0.82f, size.height * 0.28f),
        ).map { center + (it - center) * scale }
        val seg1 = (points[1] - points[0]).getDistance()
        val seg2 = (points[2] - points[1]).getDistance()
        var remaining = (seg1 + seg2) * drawn
        val path = Path().apply { moveTo(points[0].x, points[0].y) }
        for (i in 1 until points.size) {
            val seg = (points[i] - points[i - 1]).getDistance()
            if (remaining >= seg) {
                path.lineTo(points[i].x, points[i].y)
                remaining -= seg
            } else {
                val f = if (seg == 0f) 0f else remaining / seg
                val end = points[i - 1] + (points[i] - points[i - 1]) * f
                path.lineTo(end.x, end.y)
                remaining = 0f
                break
            }
        }
        drawPath(
            path = path,
            color = color,
            alpha = drawn,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Search field in KernelSU SearchBar form (pill shape, surfaceContainerHighest
 * container, leading search icon, trailing clear, IME search action) on an
 * OutlinedTextField with transparent borders, so the existing external query
 * state, results list and history below it keep working unchanged instead of
 * moving into a contained full-screen SearchBar. Used by the search page and
 * the all-platforms sheet alike.
 */
@Composable
private fun MaterialSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "清空")
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHighest,
            unfocusedContainerColor = colors.surfaceContainerHighest,
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
            focusedPlaceholderColor = colors.onSurfaceVariant,
            unfocusedPlaceholderColor = colors.onSurfaceVariant,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            focusManager.clearFocus()
            keyboardController?.hide()
        }),
    )
}

@Composable
private fun MaterialTopBar(
    state: AppState,
    screenOverride: Screen? = null,
    scrollBehavior: TopAppBarScrollBehavior,
    onAllPlatforms: () -> Unit,
    onSearch: () -> Unit,
    onBack: () -> Unit,
) {
    val screen = screenOverride ?: state.screen
    val title = when (screen) {
        Screen.HOME -> "关注列表"
        Screen.PLATFORM -> state.platform.title
        Screen.RECENT -> "最近播放"
        Screen.SETTINGS -> "设置"
        Screen.SEARCH -> "搜索"
        Screen.THEME -> "主题设置"
        else -> ""
    }
    val showBack = screen == Screen.SEARCH || screen == Screen.THEME
    LargeFlexibleTopAppBar(
        title = { Text(title) },
        navigationIcon = {
            if (showBack) {
                // KernelSU TopBarBackButton
                IconButton(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    // onBack (from the shell) ignores taps on the exiting entry
                    // mid-transition and pops the NavDisplay stack synchronously.
                    onClick = onBack,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
            }
        },
        actions = {
            if (screen == Screen.PLATFORM) {
                IconButton(onClick = onSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "搜索")
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        scrollBehavior = scrollBehavior,
    )
}

/** KernelSU BottomBarMaterial: ShortNavigationBar with Material icons
 * (the Miuix docks keep their Symbol set; the two styles do not share icons). */
@Composable
private fun MaterialBottomBar(
    state: AppState,
    tabs: List<DockTab>,
    selected: Int,
    onNavigate: (Screen) -> Unit,
    onAllPlatforms: () -> Unit,
) {
    // Platform tab icon is fixed (SmartDisplay, the Huya glyph); no per-platform
    // switching. KernelSU BottomBarMaterial pairs: filled selected, outlined not.
    val icons = listOf(
        Icons.Filled.Home to Icons.Outlined.OutlinedHome,
        Icons.Filled.SmartDisplay to Icons.Outlined.OutlinedSmartDisplay,
        Icons.Filled.History to Icons.Outlined.OutlinedHistory,
        Icons.Filled.Settings to Icons.Outlined.OutlinedSettings,
    )
    ShortNavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        windowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
        ),
    ) {
        tabs.forEachIndexed { index, tab ->
            ShortNavigationBarItem(
                selected = selected == index,
                onClick = { onNavigate(tab.screen) },
                icon = {
                    Icon(
                        if (selected == index) icons[index].first else icons[index].second,
                        contentDescription = tab.label,
                    )
                },
                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
        ShortNavigationBarItem(
            selected = false,
            onClick = onAllPlatforms,
            icon = { Icon(Icons.Outlined.OutlinedApps, contentDescription = "全部平台") },
            label = { Text("全部平台", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
    }
}

// ---------------- sheets ----------------

/**
 * Material drawer rule (all ModalBottomSheet drawers): once a sheet has
 * been pulled up to Expanded, pulling it down closes it directly instead
 * of settling back at PartiallyExpanded (the half-open height). The
 * half anchor stays for the opening state; this only watches for the
 * Expanded -> PartiallyExpanded transition and turns it into a hide.
 * hide() alone does not call onDismissRequest, so [onDismiss] runs after
 * the hide animation to remove the sheet from composition.
 */
@Composable
internal fun MaterialSheetDismissOnCollapse(
    sheetState: androidx.compose.material3.SheetState,
    onDismiss: () -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(sheetState) {
        var expandedOnce = false
        snapshotFlow { sheetState.currentValue to sheetState.targetValue }
            .collect { (current, target) ->
                if (current == androidx.compose.material3.SheetValue.Expanded ||
                    target == androidx.compose.material3.SheetValue.Expanded
                ) {
                    expandedOnce = true
                } else if (expandedOnce &&
                    target == androidx.compose.material3.SheetValue.PartiallyExpanded
                ) {
                    sheetState.hide()
                    currentOnDismiss()
                }
            }
    }
}

@Composable
private fun MaterialPlatformsSheet(state: AppState, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    val platformsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    MaterialSheetDismissOnCollapse(platformsSheetState, onDismiss)
    val platforms = Platform.entries.filter { filter.isBlank() || it.title.contains(filter.trim(), ignoreCase = true) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Content at/under half screen hugs its natural height; taller
        // content opens half-expanded and pulls up (skipPartiallyExpanded
        // = false, no fillMaxHeight forcing full height). imePadding keeps
        // its bottom on the keyboard instead of hiding behind it.
        sheetState = platformsSheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.86f).dp).imePadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Text("全部平台", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            MaterialSearchField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = "搜索平台",
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            )
            platforms.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    row.forEach { p ->
                        val current = state.platform == p && state.screen == Screen.PLATFORM
                        // KernelSU TonalCard form: surfaceBright, shapes.large.
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceBright,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            onClick = {
                                state.platform = p
                                state.navigate(Screen.PLATFORM)
                                onDismiss()
                            },
                        ) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    p.title,
                                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                val liveCount = state.rooms.count { it.platform == p && it.isLive }
                                Text(
                                    "直播中 $liveCount 个",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MaterialCateSheet(state: AppState) {
    val platform = state.platform
    val groups = state.remoteCategories.ifEmpty { DemoData.tree[platform].orEmpty() }
    val sel = state.catSel[platform] ?: CatSel()
    val group = groups.getOrElse(sel.group) { groups.firstOrNull() } ?: return
    val cateSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    MaterialSheetDismissOnCollapse(cateSheetState) { state.showCateSheet = false }
    val cateSheetScope = rememberCoroutineScope()
    // Pulling the category list up expands the half sheet first; without
    // this the LazyColumn eats the drag and the sheet never leaves
    // PartiallyExpanded.
    val cateExpandConnection = remember(cateSheetState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                // Trigger expansion once, then let the native sheet drag /
                // content scroll follow the finger: consuming every delta
                // and re-launching expand() made the sheet chase an
                // animation instead of the finger (not 规范 behaviour).
                if (cateSheetState.targetValue == androidx.compose.material3.SheetValue.PartiallyExpanded) {
                    cateSheetScope.launch { cateSheetState.expand() }
                }
                return Offset.Zero
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = { state.showCateSheet = false },
        sheetState = cateSheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.nestedScroll(cateExpandConnection),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text("${group.name} · 全部分类", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.8f).dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                itemsIndexed(group.cates) { idx, c ->
                    val on = idx == sel.cate.coerceIn(0, (group.cates.size - 1).coerceAtLeast(0))
                    SegmentedListItem(
                        selected = on,
                        onClick = {
                            state.catSel = state.catSel + (platform to CatSel(
                                groups.indexOfFirst { it.id == group.id }.coerceAtLeast(0), idx, null
                            ))
                            state.showCateSheet = false
                        },
                        shapes = materialSegmentedShapes(idx, group.cates.size),
                        colors = materialSegmentedColors(),
                        verticalAlignment = Alignment.CenterVertically,
                        trailingContent = { MaterialAnimatedCheck(checked = on) },
                        content = { Text(c.name) },
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun MaterialPickerSheet(state: AppState) {
    var pendingPins by remember(state.showPicker) { mutableStateOf(state.pinned.toList()) }
    val pickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    MaterialSheetDismissOnCollapse(pickerSheetState) { state.showPicker = false }
    val pickerSheetScope = rememberCoroutineScope()
    val pickerExpandConnection = remember(pickerSheetState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                // Trigger expansion once, then let the native sheet drag /
                // content scroll follow the finger: consuming every delta
                // and re-launching expand() made the sheet chase an
                // animation instead of the finger (not 规范 behaviour).
                if (pickerSheetState.targetValue == androidx.compose.material3.SheetValue.PartiallyExpanded) {
                    pickerSheetScope.launch { pickerSheetState.expand() }
                }
                return Offset.Zero
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = { state.showPicker = false },
        sheetState = pickerSheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.nestedScroll(pickerExpandConnection),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("选择置顶主播", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    state.setPinnedOrder(pendingPins)
                    state.showPicker = false
                }) { Text("完成") }
            }
            Spacer(Modifier.height(16.dp))
            val followed = state.rooms.filter { it.key in state.followed }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.8f).dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (followed.isEmpty()) {
                    item {
                        Text(
                            "还没有关注的主播",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                itemsIndexed(followed, key = { _, s -> s.key }) { idx, s ->
                    val on = s.key in pendingPins
                    SegmentedListItem(
                        checked = on,
                        onCheckedChange = {
                            pendingPins = if (on) pendingPins - s.key else pendingPins + s.key
                        },
                        shapes = materialSegmentedShapes(idx, followed.size),
                        colors = materialSegmentedColors(),
                        verticalAlignment = Alignment.CenterVertically,
                        supportingContent = { Text("${s.platform.title} · ${if (s.isLive) "直播中" else "未开播"}") },
                        leadingContent = {
                            // Real avatar; RemoteImage keeps the gradient
                            // (with initial) only as its fallback.
                            RemoteImage(s.avatar, s.key, s.name, Modifier.size(40.dp).clip(CircleShape))
                        },
                        trailingContent = { MaterialAnimatedCheck(checked = on) },
                        content = { Text(s.name) },
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

// ---------------- shared cards ----------------

@Composable
fun MaterialCoverCard(s: Streamer, showPlatform: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    // KernelSU TonalCard form: surfaceBright, shapes.large. Cover on top,
    // title/name in their own info area below it, not overlaid on the photo.
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = c.surfaceBright, contentColor = c.onSurface),
        onClick = onClick,
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f)) {
                RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
                Row(
                    Modifier.align(Alignment.TopStart).padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (s.isLive) Badge()
                    if (s.viewer.isNotBlank() && s.viewer != "—") {
                        Text(formatViewerText(s.viewer), color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(s.title, color = c.onSurface, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemoteImage(s.avatar, s.key, s.name, Modifier.size(20.dp).clip(CircleShape))
                    Text(s.name, color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (showPlatform) {
                        Text(s.platform.title, color = c.primary, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
fun MaterialListRow(
    s: Streamer,
    followed: Boolean,
    showPlatform: Boolean = true,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    // KernelSU TonalCard form: surfaceBright, shapes.large.
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = c.surfaceBright, contentColor = c.onSurface),
        onClick = onOpen,
    ) {
      Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(width = 110.dp, height = 68.dp).clip(MaterialTheme.shapes.medium)) {
                RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
                Row(
                    Modifier.align(Alignment.TopStart).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (s.isLive) Badge()
                    if (s.isLive && s.viewer.isNotBlank() && s.viewer != "—") {
                        // Viewer count scaled down with the small thumbnail
                        // card (labelSmall, tight 6dp inset). White on the
                        // cover photo itself: no theme colour stays legible
                        // over arbitrary imagery.
                        Text(formatViewerText(s.viewer), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.82f), maxLines = 1)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (s.isLive) s.name else "${s.name} · 未开播",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (showPlatform) {
                        Text(s.platform.title, color = c.primary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
                    }
                }
            }
            // Follow heart vertically centred on the card (the row is
            // CenterVertically), not pinned to the top.
            FollowHeart(followed = followed, onToggle = onToggleFollow)
        }
      }
    }
}

/**
 * Recent list swipe-to-delete, Material form: the Material3
 * SwipeToDismissBox with its default positional threshold and motion.
 * Only EndToStart (left swipe) is enabled; the record is removed after the
 * box settles dismissed so the Material dismiss animation completes. The
 * revealed background uses the error-container colour roles with the
 * Material Delete icon + label at the end edge, clipped to the card shape.
 */
@Composable
private fun MaterialSwipeToDeleteRow(
    streamer: Streamer,
    followed: Boolean,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val currentOnDelete by rememberUpdatedState(onDelete)
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            currentOnDelete()
        }
    }
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier.fillMaxSize()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier.padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        "删除",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
    ) {
        MaterialListRow(streamer, followed, onOpen = onOpen, onToggleFollow = onToggleFollow)
    }
}

/**
 * KernelSU ExpressiveTabRow form for every category row (home / recent /
 * search platform filters, platform groups, categories and sub-categories):
 * PrimaryScrollableTabRow on surfaceContainer so long labels stay complete
 * and the row scrolls, each tab a selectable box with an inset CircleShape
 * ripple (vertical 8dp), titleSmall text padded 16x8dp, selected in the
 * content colour and unselected onSurfaceVariant. edgePadding is zero because
 * the page already carries the 16dp margin; no divider, these rows sit inside
 * page content rather than under a top bar.
 */
@Composable
private fun MaterialExpressiveTabRow(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (tabs.isEmpty()) return
    val safeIndex = selected.coerceIn(0, tabs.lastIndex)
    PrimaryScrollableTabRow(
        selectedTabIndex = safeIndex,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        edgePadding = 0.dp,
        divider = {},
    ) {
        tabs.forEachIndexed { index, label ->
            val isSelected = safeIndex == index
            val interactionSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .selectable(
                        selected = isSelected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .clip(CircleShape)
                        .indication(interactionSource, ripple()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = if (isSelected) LocalContentColor.current
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** KernelSU SegmentedColumn section title: titleSmallEmphasized primary,
 *  start 16dp / bottom 8dp, used for every section heading in the app. */
@Composable
private fun MaterialSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
    )
}

// ---------------- Home ----------------

@Composable
fun MaterialHome(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val followedRooms = state.rooms.filter { it.key in state.followed }
    val filtered = followedRooms.filter { state.homeFilter == null || it.platform == state.homeFilter }
    val sorted = filtered.sortedWith(compareByDescending<Streamer> { it.isLive })
    val pinnedRooms = state.pinned.mapNotNull { key -> filtered.firstOrNull { it.key == key } }
    val rest = sorted.filterNot { it.key in state.pinned }
    val live = rest.filter { it.isLive }
    val offline = rest.filter { !it.isLive }
    val gridState = remember { state.homeGridState }
    ExpandTopBarAtTop(scrollBehavior, { !gridState.canScrollBackward }, { gridState.isScrollInProgress })
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            gridState.scrollToItem(0)
            state.scrollTopRequest = 0
        }
    }
    if (followedRooms.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("还没有关注的主播", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text("去斗鱼、虎牙、抖音或 B站逛逛，点 ♡ 关注喜欢的主播", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        return
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (!refreshing) {
                scope.launch {
                    refreshing = true
                    runCatching { state.refreshFollowed() }
                    refreshing = false
                }
            }
        },
        modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                MaterialExpressiveTabRow(
                    tabs = listOf("全部") + Platform.entries.map { it.title },
                    selected = state.homeFilter?.let { Platform.entries.indexOf(it) + 1 } ?: 0,
                    onSelect = { idx -> state.homeFilter = if (idx == 0) null else Platform.entries[idx - 1] },
                )
            }
            item(span = { GridItemSpan(2) }) {
                Column {
                    MaterialSectionTitle("置顶主播")
                    MaterialPinnedRow(state, pinnedRooms, onOpen = { state.openPlayer(it) })
                }
            }
            if (live.isNotEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    MaterialSectionTitle("正在直播 · ${live.size}")
                }
                gridItems(live, key = { it.key }) { s ->
                    MaterialCoverCard(s, showPlatform = true, onClick = { state.openPlayer(s) })
                }
            }
            if (offline.isNotEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    MaterialSectionTitle("未开播 · ${offline.size}")
                }
                gridItems(offline, key = { it.key }) { s ->
                    MaterialCoverCard(s, showPlatform = true, onClick = { state.openPlayer(s) })
                }
            }
        }
    }
}

@Composable
private fun MaterialPinnedRow(state: AppState, pinnedRooms: List<Streamer>, onOpen: (Streamer) -> Unit) {
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        itemsIndexed(pinnedRooms, key = { _, it -> it.key }) { itemIndex, st ->
            val dragging = draggingKey == st.key
            val dragIdx = state.pinned.indexOf(draggingKey)
            val slot = if (draggingKey != null) (dragX / 74f).toInt() else 0
            val targetIdx = if (dragIdx >= 0) (dragIdx + slot).coerceIn(0, (pinnedRooms.size - 1).coerceAtLeast(0)) else -1
            val neighborShift = if (!dragging && dragIdx in 0 until pinnedRooms.size) {
                when {
                    dragIdx < targetIdx && itemIndex > dragIdx && itemIndex <= targetIdx -> -1f
                    dragIdx > targetIdx && itemIndex < dragIdx && itemIndex >= targetIdx -> 1f
                    else -> 0f
                }
            } else 0f
            val shiftPx by androidx.compose.animation.core.animateFloatAsState(neighborShift * 74f, label = "pinShift")
            Column(
                modifier = Modifier.width(60.dp)
                    .offset { IntOffset(if (dragging) dragX.toInt() else shiftPx.toInt(), 0) }
                    .pointerInput(st.key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { draggingKey = st.key; dragX = 0f },
                            onDrag = { change: androidx.compose.ui.input.pointer.PointerInputChange, amount: androidx.compose.ui.geometry.Offset -> change.consume(); dragX += amount.x },
                            onDragEnd = {
                                val shift = (dragX / 74f).toInt()
                                val idx = state.pinned.indexOf(st.key)
                                if (idx >= 0 && shift != 0) {
                                    val list = state.pinned.toMutableList()
                                    list.removeAt(idx)
                                    list.add((idx + shift).coerceIn(0, list.size), st.key)
                                    state.setPinnedOrder(list)
                                }
                                draggingKey = null; dragX = 0f
                            },
                            onDragCancel = { draggingKey = null; dragX = 0f },
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(2.5.dp)
                            .clickable { onOpen(st) },
                        contentAlignment = Alignment.Center,
                    ) {
                        RemoteImage(st.avatar, st.key, st.name, Modifier.fillMaxSize().clip(CircleShape))
                    }
                    if (st.isLive) {
                        Badge(
                            modifier = Modifier.align(Alignment.BottomEnd),
                            containerColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(st.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Material tonal icon button (secondaryContainer), sized to sit
                // beside the 58dp pinned avatars; not the Miuix circle look.
                FilledTonalIconButton(
                    onClick = { state.showPicker = true },
                    modifier = Modifier.size(58.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "添加置顶",
                    )
                }
                Text("添加", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------- Platform ----------------

@Composable
fun MaterialPlatform(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior, onOpen: (Streamer) -> Unit) {
    val platform = state.platform
    val scope = rememberCoroutineScope()
    LaunchedEffect(platform) {
        state.ensureCategories(platform)
        if (platform !in state.catSel) {
            state.catSel = state.catSel + (platform to CatSel(0, 0, null))
        }
    }
    val groups = state.remoteCategories.ifEmpty { DemoData.tree[platform].orEmpty() }
    val sel = state.catSel[platform] ?: CatSel()
    val group = groups.getOrElse(sel.group) { groups.firstOrNull() } ?: run {
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Text(
                if (state.remoteLoading) "加载分类中…" else state.remoteError ?: "暂无分类数据",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        return
    }
    val cate = group.cates.getOrNull(sel.cate) ?: group.cates.firstOrNull() ?: return
    LaunchedEffect(platform, sel.cate, state.remoteCategories.size) {
        if (platform == Platform.DOUYU && state.remoteCategories.isNotEmpty()) {
            state.loadDouyuSubs(cate.id)
        }
    }
    val usingRemote = state.remoteCategories.isNotEmpty()
    val gridState = remember(platform) { state.platformGridStates.getOrPut(platform) { androidx.compose.foundation.lazy.grid.LazyGridState() } }
    ExpandTopBarAtTop(scrollBehavior, { !gridState.canScrollBackward }, { gridState.isScrollInProgress })
    val listKey = "${platform.name}-${sel.group}-${sel.cate}-${sel.sub ?: -1}"
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            gridState.scrollToItem(0)
            state.platformScrollPositions[listKey] = 0 to 0
            state.scrollTopRequest = 0
        }
    }
    LaunchedEffect(platform, listKey, usingRemote) {
        if (!usingRemote) return@LaunchedEffect
        if (state.loadedRoomsKey == listKey && state.remoteRooms.isNotEmpty()) return@LaunchedEffect
        if (state.roomCache[listKey].isNullOrEmpty()) state.remoteRooms.clear()
        val subCat = if (platform == Platform.DOUYU) {
            sel.sub?.let { idx -> state.remoteSubs.getOrNull(idx)?.let { if (it.id == "c3:") null else it } }
                ?: sel.sub?.let { idx -> cate.subs.getOrNull(idx)?.let { Category(it, emptyList(), it) } }
        } else sel.sub?.let { idx -> cate.subs.getOrNull(idx)?.let { Category(it, emptyList(), it) } }
        state.loadedRoomsKey = listKey
        state.loadCategoryRooms(platform, group, cate, subCat, reset = true, cacheKey = listKey)
    }
    val rooms = if (usingRemote) state.remoteRooms else state.visibleRooms(platform) { sel }
    val shown = if (usingRemote) rooms else rooms.take(state.pageLimits[listKey] ?: 200)
    var pendingRestore by remember(listKey) { mutableStateOf(true) }
    LaunchedEffect(listKey) {
        val pos = state.platformScrollPositions[listKey]
        if (pos != null && (pos.first > 0 || pos.second > 0)) {
            androidx.compose.runtime.snapshotFlow { gridState.layoutInfo.totalItemsCount }
                .first { it > pos.first }
            gridState.scrollToItem(pos.first, pos.second)
            androidx.compose.runtime.withFrameNanos { }
        }
        pendingRestore = false
    }
    LaunchedEffect(listKey, gridState) {
        androidx.compose.runtime.snapshotFlow { gridState.isScrollInProgress }
            .filter { !it }
            .collect {
                if (!pendingRestore) {
                    state.platformScrollPositions[listKey] =
                        gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
                }
            }
    }
    androidx.compose.runtime.DisposableEffect(listKey, gridState) {
        onDispose {
            state.platformScrollPositions[listKey] =
                gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }
    }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(gridState, platform, sel.group, sel.cate, sel.sub, usingRemote) {
        if (!usingRemote) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last to info.totalItemsCount
        }.collect { (last, total) ->
            if (total in 1 until 300 && last >= total - 4 && !state.remoteLoading) {
                val subCat = if (platform == Platform.DOUYU) {
                    sel.sub?.let { idx -> state.remoteSubs.getOrNull(idx)?.let { if (it.id == "c3:") null else it } }
                } else null
                state.loadCategoryRooms(platform, group, cate, subCat, reset = false, offset = state.remoteRooms.size, cacheKey = listKey)
            }
        }
    }
    var backToTopArmed by remember { mutableStateOf(false) }
    LaunchedEffect(gridState) {
        androidx.compose.runtime.snapshotFlow { gridState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                if (gridState.firstVisibleItemIndex > 12 || gridState.firstVisibleItemScrollOffset > 1500) backToTopArmed = true
            } else if (backToTopArmed) {
                kotlinx.coroutines.delay(5000)
                if (!gridState.isScrollInProgress) backToTopArmed = false
            }
        }
    }
    val showBackToTop = backToTopArmed && (gridState.firstVisibleItemIndex > 12 || gridState.firstVisibleItemScrollOffset > 1500)
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (!refreshing) {
                refreshing = true
                scope.launch {
                    val subCat = if (platform == Platform.DOUYU) {
                        sel.sub?.let { idx -> state.remoteSubs.getOrNull(idx)?.let { if (it.id == "c3:") null else it } }
                    } else sel.sub?.let { idx -> cate.subs.getOrNull(idx)?.let { Category(it, emptyList(), it) } }
                    state.loadCategoryRooms(platform, group, cate, subCat, reset = true, offset = 0, cacheKey = listKey)
                    refreshing = false
                }
            }
        },
        modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()),
    ) {
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(span = { GridItemSpan(2) }) {
                    MaterialExpressiveTabRow(
                        tabs = groups.map { it.name },
                        selected = groupIdx(sel.group, groups),
                        onSelect = { idx -> state.catSel = state.catSel + (platform to CatSel(idx, 0, null)) },
                    )
                }
                item(span = { GridItemSpan(2) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaterialExpressiveTabRow(
                            tabs = group.cates.map { it.name },
                            selected = cateIdx(sel.cate, group),
                            onSelect = { idx ->
                                state.catSel = state.catSel + (platform to CatSel(groupIdx(sel.group, groups), idx, null))
                            },
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { state.showCateSheet = true }) {
                            Icon(Icons.Filled.Apps, contentDescription = "全部类型")
                        }
                    }
                }
                val douyuSubs = if (platform == Platform.DOUYU && state.remoteSubs.isNotEmpty()) listOf("全部") + state.remoteSubs.map { it.name } else emptyList()
                if (douyuSubs.isNotEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        MaterialExpressiveTabRow(
                            tabs = douyuSubs,
                            selected = (sel.sub ?: -1) + 1,
                            onSelect = { idx ->
                                state.catSel = state.catSel + (platform to CatSel(
                                    groupIdx(sel.group, groups), cateIdx(sel.cate, group), if (idx == 0) -1 else idx - 1
                                ))
                            },
                        )
                    }
                }
                gridItems(shown, key = { it.key }) { s -> MaterialCoverCard(s, showPlatform = false, onClick = { onOpen(s) }) }
                if (state.remoteCategories.isNotEmpty() || rooms.size > shown.size) {
                    item(span = { GridItemSpan(2) }) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = {
                                if (!state.remoteLoading) {
                                    scope.launch {
                                        val subCat = if (platform == Platform.DOUYU) {
                                            sel.sub?.let { idx -> state.remoteSubs.getOrNull(idx)?.let { if (it.id == "c3:") null else it } }
                                        } else null
                                        state.loadCategoryRooms(platform, group, cate, subCat, reset = false, offset = state.remoteRooms.size, cacheKey = listKey)
                                    }
                                }
                            }) { Text(if (state.remoteLoading) "加载中…" else "加载更多") }
                        }
                    }
                } else if (shown.isNotEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text("已经到底啦 · 共 ${shown.size} 个", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            // Material side uses the stock Material3 small FAB (opaque
            // primaryContainer surface, default shape and elevation — no
            // glass imitation), and appearance uses the Material
            // expressive motion scheme (spatial spring for scale, effects
            // spec for fade), mirrored on hide.
            AnimatedVisibility(
                visible = showBackToTop,
                // Right edge aligned with the top search IconButton: the
                // top bar applies the safeDrawing horizontal insets plus
                // Material3's TopAppBarHorizontalPadding (4dp) to its
                // actions, mirrored here. Bottom edge rests 12dp above
                // the dock: innerPadding's bottom is the Scaffold
                // bottom-bar (ShortNavigationBar) slot height, whose top
                // is the dock's top.
                modifier = Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(end = 4.dp, bottom = innerPadding.calculateBottomPadding() + 12.dp),
                enter = scaleIn(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    initialScale = 0.6f,
                ) + fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = scaleOut(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    targetScale = 0.6f,
                ) + fadeOut(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
            ) {
                // 48dp matches the top search IconButton bounds (its icon is
                // likewise the default 24dp); SmallFloatingActionButton is
                // used because the regular FAB enforces a 56dp minimum.
                SmallFloatingActionButton(
                    onClick = { scope.launch { gridState.scrollToItem(0) } },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "回顶部",
                    )
                }
            }
        }
    }
}

// ---------------- Recent ----------------

@Composable
fun MaterialRecent(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior, onOpen: (Streamer) -> Unit) {
    var confirmClearRecent by remember { mutableStateOf(false) }
    val listState = remember { state.recentListState }
    ExpandTopBarAtTop(scrollBehavior, { !listState.canScrollBackward }, { listState.isScrollInProgress })
    val all = state.recent.mapNotNull { key -> state.rooms.firstOrNull { it.key == key } }
    val items = all.filter { state.recentFilter == null || it.platform == state.recentFilter }
    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text("还没有最近播放", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text("进入任意直播间后，会记录在这里，方便下次接着看", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            listState.scrollToItem(0)
            state.scrollTopRequest = 0
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            MaterialExpressiveTabRow(
                tabs = listOf("全部") + Platform.entries.map { it.title },
                selected = state.recentFilter?.let { Platform.entries.indexOf(it) + 1 } ?: 0,
                onSelect = { idx -> state.recentFilter = if (idx == 0) null else Platform.entries[idx - 1] },
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { MaterialSectionTitle("最近播放 · ${items.size} 条") }
                TextButton(onClick = { confirmClearRecent = true }) {
                    Text(if (state.recentFilter == null) "清空" else "清空${state.recentFilter?.title ?: ""}")
                }
            }
        }
        items(items, key = { it.key }) { s ->
            MaterialSwipeToDeleteRow(
                streamer = s,
                followed = state.isFollowed(s),
                onOpen = { onOpen(s) },
                onToggleFollow = { state.toggleFollow(s) },
                onDelete = { state.removeRecent(s) },
                modifier = Modifier.animateItem(),
            )
        }
    }
    if (confirmClearRecent) {
        // KernelSU ExpressiveDialog form: shapes.extraLarge, surfaceContainer.
        AlertDialog(
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            onDismissRequest = { confirmClearRecent = false },
            title = { Text("清空最近播放") },
            text = { Text(if (state.recentFilter == null) "将清空全部最近播放记录，关注和设置不受影响。" else "将清空${state.recentFilter?.title ?: ""}的最近播放记录。") },
            confirmButton = {
                TextButton(onClick = {
                    if (state.recentFilter == null) {
                        state.recent.clear()
                    } else {
                        state.recent.removeAll { key -> state.rooms.firstOrNull { it.key == key }?.platform == state.recentFilter }
                    }
                    state.persist()
                    confirmClearRecent = false
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearRecent = false }) { Text("取消") }
            },
        )
    }
}

// ---------------- Search ----------------

@Composable
fun MaterialSearch(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior, onOpen: (Streamer) -> Unit) {
    var remoteResults by remember { mutableStateOf<List<Streamer>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var confirmClearSearchHistory by remember { mutableStateOf(false) }
    var pendingDeleteSearchHistory by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.query, state.searchPlatform) {
        val q = state.query.trim()
        if (q.isEmpty()) {
            remoteResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        kotlinx.coroutines.delay(350)
        val remote = runCatching { state.searchRemote(state.searchPlatform, q) }.getOrElse { emptyList() }
        val local = state.rooms.filter { r ->
            (state.searchPlatform == null || r.platform == state.searchPlatform) &&
                (r.name + r.title + r.tag).lowercase().contains(q.lowercase())
        }
        remoteResults = (local + remote).distinctBy { it.key }
        state.addSearchHistoryOnce(q)
        searching = false
    }
    val results = remoteResults
    val listState = remember { state.searchListState }
    ExpandTopBarAtTop(scrollBehavior, { !listState.canScrollBackward }, { listState.isScrollInProgress })
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            listState.scrollToItem(0)
            state.scrollTopRequest = 0
        }
    }
    LazyColumn(
        state = listState,
        // imePadding keeps history/results above the keyboard.
        modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            MaterialSearchField(
                value = state.query,
                onValueChange = { state.query = it },
                placeholder = "搜索直播、主播",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            MaterialExpressiveTabRow(
                tabs = listOf("全部") + Platform.entries.map { it.title },
                selected = state.searchPlatform?.let { Platform.entries.indexOf(it) + 1 } ?: 0,
                onSelect = { idx -> state.searchPlatform = if (idx == 0) null else Platform.entries[idx - 1] },
            )
        }
        if (state.query.trim().isEmpty()) {
            if (state.searchHistory.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { MaterialSectionTitle("搜索历史") }
                        TextButton(onClick = { confirmClearSearchHistory = true }) { Text("清空") }
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.searchHistory) { h ->
                            AssistChip(
                                onClick = { state.query = h; state.addSearchHistoryOnce(h) },
                                label = { Text(h, maxLines = 1) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                                    )
                                },
                                trailingIcon = {
                                    // 32dp delete target (chip height) around the
                                    // standard chip icon, instead of the bare
                                    // 16dp glyph being the whole touch area.
                                    Box(
                                        modifier = Modifier.size(32.dp).clip(CircleShape)
                                            .clickable {
                                                pendingDeleteSearchHistory = h
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "删除这条历史",
                                            modifier = Modifier.size(AssistChipDefaults.IconSize),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 120.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("搜索主播或直播间", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text("支持斗鱼、虎牙、抖音、B站", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            if (searching && results.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        Text("搜索中…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (results.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        Text("没有找到相关直播间", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(results.distinctBy { it.key }, key = { it.key }) { s ->
                    MaterialListRow(
                        s, state.isFollowed(s),
                        onOpen = { state.addSearchHistoryOnce(state.query); onOpen(s) },
                        onToggleFollow = { state.toggleFollow(s) },
                    )
                }
            }
        }
    }
    if (confirmClearSearchHistory) {
        AlertDialog(
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            onDismissRequest = { confirmClearSearchHistory = false },
            title = { Text("清空搜索历史") },
            text = { Text("将清空全部搜索历史记录。") },
            confirmButton = {
                TextButton(onClick = {
                    state.clearSearchHistory()
                    confirmClearSearchHistory = false
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearSearchHistory = false }) { Text("取消") }
            },
        )
    }
    pendingDeleteSearchHistory?.let { history ->
        AlertDialog(
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            onDismissRequest = { pendingDeleteSearchHistory = null },
            title = { Text("删除搜索历史") },
            text = { Text("将删除“$history”这条搜索历史记录。") },
            confirmButton = {
                TextButton(onClick = {
                    state.searchHistory.remove(history)
                    state.persist()
                    pendingDeleteSearchHistory = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSearchHistory = null }) { Text("取消") }
            },
        )
    }
}

// ---------------- Settings ----------------

/**
 * KernelSU SegmentedColumn: optional title (start 16dp / bottom 8dp via
 * MaterialSectionTitle), rows 2dp apart, each row handed its
 * ListItemDefaults.segmentedShapes(index, count) through
 * LocalMaterialSegmentedShapes and rendered as a SegmentedListItem with
 * segmentedColors (surfaceBright). A lone row takes shapes.large.
 */
@Composable
private fun MaterialGroup(
    title: String? = null,
    rows: List<@Composable () -> Unit>,
) {
    if (rows.isEmpty()) return
    Column {
        if (title != null) MaterialSectionTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { index, row ->
                CompositionLocalProvider(
                    LocalMaterialSegmentedShapes provides materialSegmentedShapes(index, rows.size),
                ) {
                    row()
                }
            }
        }
    }
}

@Composable
private fun MaterialInfoRow(
    title: String,
    summary: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    SegmentedListItem(
        onClick = onClick ?: {},
        shapes = LocalMaterialSegmentedShapes.current ?: materialSegmentedShapes(0, 1),
        colors = materialSegmentedColors(),
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = if (summary != null) ({ Text(summary) }) else null,
        leadingContent = if (icon != null) ({ Icon(icon, contentDescription = title) }) else null,
        trailingContent = trailing,
        content = { Text(title) },
    )
}

@Composable
private fun MaterialSwitchRow(
    title: String,
    summary: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    SegmentedListItem(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
            onCheckedChange(!checked)
        },
        shapes = LocalMaterialSegmentedShapes.current ?: materialSegmentedShapes(0, 1),
        colors = materialSegmentedColors(),
        interactionSource = interactionSource,
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = if (icon != null) ({ Icon(icon, contentDescription = title) }) else null,
        trailingContent = {
            MaterialExpressiveSwitch(checked = checked, interactionSource = interactionSource)
        },
        content = { Text(title) },
    )
}

@Composable
private fun MaterialDropdownRow(
    title: String,
    summary: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    items: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    // KernelSU SegmentedDropdownItem: press-position anchored expressive menu,
    // trailing selected value in primary, selectable items with check + item shapes.
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    var anchorOffset by remember { mutableStateOf(IntOffset.Zero) }
    val safeIndex = if (items.isEmpty()) -1 else selectedIndex.coerceIn(0, items.lastIndex)
    Box(
        modifier = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                anchorOffset = IntOffset(down.position.x.roundToInt(), down.position.y.roundToInt())
            }
        },
    ) {
        SegmentedListItem(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                expanded = true
            },
            enabled = enabled,
            shapes = LocalMaterialSegmentedShapes.current ?: materialSegmentedShapes(0, 1),
            colors = materialSegmentedColors(),
            verticalAlignment = Alignment.CenterVertically,
            supportingContent = if (summary != null) ({ Text(summary) }) else null,
            leadingContent = if (icon != null) ({ Icon(icon, contentDescription = title) }) else null,
            trailingContent = {
                // KernelSU SegmentedDropdownItem trailing value: primary,
                // end-aligned in a 30%-width slot.
                Text(
                    text = if (safeIndex >= 0) items[safeIndex] else "",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(0.3f),
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            content = {
                Text(title, color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant)
            },
        )
        Box(
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints())
                val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
                layout(width, 0) { placeable.place(anchorOffset.x, anchorOffset.y) }
            },
        ) {
            DropdownMenuPopup(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(index = 0, count = 1),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    items.forEachIndexed { idx, label ->
                        SelectableDropdownMenuItem(
                            text = { Text(label) },
                            selected = idx == safeIndex,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                expanded = false
                                onSelect(idx)
                            },
                            shapes = MenuDefaults.itemShape(index = idx, count = items.size),
                            selectedLeadingIcon = {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MaterialSettings(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior, onOpenTheme: () -> Unit) {
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    var biliLogged by remember { mutableStateOf(false) }
    LaunchedEffect(state.biliLoginNonce) {
        biliLogged = !state.api.getBilibiliCookie().isNullOrBlank()
    }
    val listState = rememberLazyListState()
    ExpandTopBarAtTop(scrollBehavior, { !listState.canScrollBackward }, { listState.isScrollInProgress })
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            listState.animateScrollToItem(0)
            state.scrollTopRequest = 0
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item {
            MaterialGroup(rows = listOf(
                {
                    MaterialDropdownRow(
                        title = "界面风格",
                        summary = "选择应用的界面风格",
                        icon = Icons.Filled.DisplaySettings,
                        items = UiModePref.entries.map { it.name },
                        selectedIndex = UiModePref.entries.indexOf(state.uiMode),
                        onSelect = { idx ->
                            state.uiMode = UiModePref.entries[idx]
                            state.persist()
                        },
                    )
                },
                {
                    MaterialInfoRow(
                        title = "主题设置",
                        summary = "自定义更多主题选项",
                        icon = Icons.Filled.Palette,
                        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        onClick = onOpenTheme,
                    )
                },
            ))
        }
        item {
            MaterialGroup(title = "账号", rows = listOf(
                {
                    // Custom row instead of ListItem: the trailing 登录/退出登录
                    // must sit vertically centred against the multi-line summary
                    // with its right edge at the Material 16dp margin. ListItem's
                    // trailing slot is top-aligned for three-line rows and the old
                    // fixed-width centred slot pushed the text off the margin.
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceBright,
                        shape = LocalMaterialSegmentedShapes.current?.shape
                            ?: MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("B站账号", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (biliLogged) "已登录 · 已保存 Cookie" else "未登录 · 登录后搜索、直播列表和播放地址更稳定，仅保存在本机",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = if (biliLogged) "退出登录" else "登录",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .semantics { role = Role.Button }
                                .clickable {
                                    if (!biliLogged) {
                                        state.showBiliLoginSheet = true
                                    } else {
                                        scope.launch {
                                            state.api.clearBilibiliCookie()
                                            biliLogged = false
                                        }
                                    }
                                }
                                .padding(start = 8.dp, top = 14.dp, bottom = 14.dp),
                        )
                    }
                    }
                },
            ))
        }
        item {
            MaterialGroup(title = "播放", rows = listOf(
                {
                    MaterialSwitchRow(
                        title = "小窗播放",
                        checked = state.allowPip,
                        onCheckedChange = { state.allowPip = it; state.persist(); state.toast("小窗播放" + if (it) "已开启" else "已关闭") },
                    )
                },
                {
                    MaterialSwitchRow(
                        title = "后台播放",
                        checked = state.allowBackground,
                        onCheckedChange = { state.allowBackground = it; state.persist(); state.toast("后台播放" + if (it) "已开启" else "已关闭") },
                    )
                },
                {
                    MaterialSwitchRow(
                        title = "B站真实直播流（需网络）",
                        checked = state.useRealStream,
                        onCheckedChange = { state.useRealStream = it; state.persist(); state.toast("真实直播流" + if (it) "已开启" else "已关闭") },
                    )
                },
            ))
        }
        item {
            MaterialGroup(title = "数据", rows = listOf(
                {
                    MaterialInfoRow(
                        title = "清理缓存",
                        summary = "直播封面 · 头像图片",
                        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        onClick = { confirmClear = true },
                    )
                },
            ))
        }
        item {
            MaterialGroup(title = "关于", rows = listOf(
                {
                    MaterialInfoRow(
                        title = "DTV",
                        summary = "1.0.0",
                        trailing = { Text(state.uiMode.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    )
                },
                { MaterialInfoRow(title = "数据来源", summary = "斗鱼 / 虎牙 / 抖音 / B站 接口") },
                { MaterialInfoRow(title = "说明", summary = "直播内容来自第三方平台，本应用仅作演示") },
            ))
        }
    }
    if (confirmClear) {
        // KernelSU ExpressiveDialog form: shapes.extraLarge, surfaceContainer.
        AlertDialog(
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            onDismissRequest = { confirmClear = false },
            title = { Text("清理缓存") },
            text = { Text("将清空已下载的封面和头像图片，下次打开会重新加载；关注、最近播放、搜索历史和设置不受影响。") },
            confirmButton = {
                TextButton(onClick = { state.clearImageCache(); confirmClear = false }) { Text("清理") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

/**
 * Material theme settings, whole page aligned with KernelSU's
 * ColorPaletteScreenMaterial (same order, sizes and components): single phone
 * preview, accent colour-button row, four connected mode toggle buttons
 * （跟随系统/浅色/深色/纯黑）, 色彩风格/色彩标准 segmented dropdowns, predictive
 * back on its own, swipe-back + pager gesture, interface-scale tonal card.
 * No 导航栏角标 (no DTV function). DTV mapping kept: the colour buttons are the
 * Monet accent seeds (picking one enables Monet), the fourth toggle is
 * 纯黑背景 (Monet dark + pure black), and the Miuix-only rows （模糊， 悬浮底栏）
 * stay hidden here with their stored choices kept.
 */
@Composable
fun MaterialThemeSettings(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    ExpandTopBarAtTop(scrollBehavior, { !listState.canScrollBackward }, { listState.isScrollInProgress })
    val mode = state.colorModePref
    val systemDark = isSystemInDarkTheme()
    val isDark = mode.isDark || (mode.isSystem && systemDark)
    val isPureBlack = state.miuixPureBlack && state.miuixMonet && mode.isDark
    // KernelSU: swatch palettes computed off the main thread from each seed,
    // default seed = system dynamic colour (resolveDefaultSeedColor).
    val defaultSeed = remember(context, isDark) {
        (if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
    }
    var swatches by remember { mutableStateOf<Map<Int, MaterialColorButtonPalette>>(emptyMap()) }
    LaunchedEffect(defaultSeed, isDark, isPureBlack, state.palettePref, state.colorSpecPref) {
        swatches = withContext(Dispatchers.Default) {
            coroutineScope {
                val seeds = ArrayList<Pair<Int, Color>>(MiuixKeyColors.size + 1).apply {
                    add(0 to defaultSeed)
                    MiuixKeyColors.forEach { add(it to Color(it)) }
                }
                seeds.map { (key, seed) ->
                    async {
                        key to computeMaterialColorButtonPalette(
                            seedColor = seed,
                            dark = isDark,
                            pureBlack = isPureBlack,
                            palette = state.palettePref,
                            spec = state.colorSpecPref,
                        )
                    }
                }.awaitAll().toMap()
            }
        }
    }
    fun selectKeyColor(argb: Int) {
        state.keyColorArgb = argb
        // Colour buttons are the Monet accent seeds: picking one turns Monet on,
        // keeping the current light/dark/system choice.
        if (!state.miuixMonet) {
            state.miuixMonet = true
            state.colorModePref = state.colorModePref.toMonetMode()
        }
        state.persist()
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding(),
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item(key = "themePreview") {
            MaterialThemePreviewCard()
        }
        item(key = "accentColors") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = 0) {
                    MaterialColorButton(
                        palette = swatches[0],
                        isSelected = state.keyColorArgb == 0,
                        onClick = { selectKeyColor(0) },
                    )
                }
                items(MiuixKeyColors, key = { it }) { color ->
                    MaterialColorButton(
                        palette = swatches[color],
                        isSelected = state.keyColorArgb == color,
                        onClick = { selectKeyColor(color) },
                    )
                }
            }
        }
        item(key = "themeMode") {
            // KernelSU connected toggle buttons: SYSTEM / LIGHT / DARK / DARK_AMOLED,
            // mapped to 跟随系统 / 浅色 / 深色 / 纯黑背景.
            val options = listOf(
                Triple("跟随系统", Icons.Filled.Brightness4, mode.isSystem),
                Triple("浅色", Icons.Filled.Brightness7, mode == ColorModePref.LIGHT || mode == ColorModePref.MONET_LIGHT),
                Triple("深色", Icons.Filled.Brightness3, mode.isDark && !isPureBlack),
                Triple("纯黑背景", Icons.Filled.Brightness1, isPureBlack),
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    options.forEachIndexed { index, (label, icon, checked) ->
                        ToggleButton(
                            checked = checked,
                            onCheckedChange = { on ->
                                if (on) {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    when (index) {
                                        0 -> {
                                            state.miuixPureBlack = false
                                            state.setThemeMode(ColorModePref.SYSTEM)
                                        }
                                        1 -> {
                                            state.miuixPureBlack = false
                                            state.setThemeMode(ColorModePref.LIGHT)
                                        }
                                        2 -> {
                                            state.miuixPureBlack = false
                                            state.setThemeMode(ColorModePref.DARK)
                                        }
                                        else -> {
                                            // 纯黑背景: Monet dark + pure black, as in Miuix.
                                            state.miuixPureBlack = true
                                            state.miuixMonet = true
                                            state.colorModePref = ColorModePref.MONET_DARK
                                            state.persist()
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                            shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            colors = ToggleButtonDefaults.colors(
                                checkedContainerColor = MaterialTheme.colorScheme.primary,
                                checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(imageVector = icon, contentDescription = label)
                        }
                    }
                }
            }
        }
        item(key = "colorStyleSpec") {
            Box(Modifier.padding(horizontal = 16.dp)) {
                MaterialGroup(rows = listOf(
                    {
                        MaterialDropdownRow(
                            title = "色彩风格",
                            icon = Icons.Rounded.Style,
                            items = PalettePref.entries.map { it.name },
                            selectedIndex = state.palettePref.ordinal,
                            onSelect = { idx ->
                                state.palettePref = PalettePref.entries[idx]
                                state.persist()
                            },
                        )
                    },
                    {
                        val isCmf = state.palettePref == PalettePref.Cmf
                        MaterialDropdownRow(
                            title = "色彩标准",
                            icon = Icons.Rounded.DesignServices,
                            items = if (isCmf) listOf("SPEC_2026") else listOf("SPEC_2021", "SPEC_2025"),
                            selectedIndex = if (isCmf) 0 else state.colorSpecPref.ordinal,
                            enabled = !isCmf,
                            onSelect = { idx ->
                                state.colorSpecPref = ColorSpecPref.entries[idx]
                                state.persist()
                            },
                        )
                    },
                ))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            item(key = "predictiveBack") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    MaterialGroup(rows = listOf(
                        {
                            MaterialSwitchRow(
                                title = "预测性返回手势",
                                icon = Icons.AutoMirrored.Rounded.MenuOpen,
                                summary = "启用对预测性返回手势的支持",
                                checked = state.enablePredictiveBack,
                                onCheckedChange = { enabled ->
                                    state.enablePredictiveBack = enabled
                                    state.persist()
                                    // KernelSU: flip the system callback, then recreate
                                    DtvApplication.setEnableOnBackInvokedCallback(context.applicationInfo, enabled)
                                    (context as? Activity)?.recreate()
                                },
                            )
                        },
                    ))
                }
            }
        }
        item(key = "navigation") {
            Box(Modifier.padding(horizontal = 16.dp)) {
                MaterialGroup(rows = listOf(
                    {
                        MaterialSwitchRow(
                            title = "横移返回手势",
                            icon = Icons.Rounded.Swipe,
                            summary = "从屏幕边缘横移返回上一页",
                            checked = state.enableSwipeDismiss,
                            onCheckedChange = {
                                state.enableSwipeDismiss = it
                                state.persist()
                            },
                        )
                    },
                    {
                        MaterialDropdownRow(
                            title = "页面切换手势",
                            icon = Icons.Rounded.ViewCarousel,
                            items = listOf("默认", "跨轴拦截"),
                            selectedIndex = state.pagerInterceptionMode,
                            onSelect = { idx ->
                                state.pagerInterceptionMode = idx
                                state.persist()
                            },
                        )
                    },
                ))
            }
        }
        item(key = "interfaceScale") {
            // KernelSU TonalCard: surfaceBright, shapes.large, 16dp padding.
            Surface(
                color = MaterialTheme.colorScheme.surfaceBright,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                val sliderState = rememberSliderState(
                    value = state.pageScale,
                    trackRange = 0.8f..1.1f,
                )
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.AspectRatio,
                            contentDescription = "界面缩放",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "界面缩放",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "调整全局显示比例",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            "${(sliderState.value * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Slider(
                        state = sliderState,
                        onValueChange = { sliderState.value = it },
                        onValueChangeFinished = {
                            state.pageScale = sliderState.value
                            state.persist()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** Theme preview: silhouette of the actual home screen (top bar, category
 *  tabs, cover-card grid, original bottom bar) in current scheme colours. */
@Composable
private fun MaterialThemePreviewCard() {
    val configuration = LocalConfiguration.current
    val screenRatio = configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.toFloat()
    val colorScheme = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.4f).aspectRatio(screenRatio),
            color = colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, color = colorScheme.outlineVariant),
        ) {
            Column {
                // Top bar: page title + search action, like the real home page.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "首页",
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Filled.Search, null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
                // Category tabs row.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(true, false, false).forEach { selected ->
                        Surface(
                            color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.width(if (selected) 30.dp else 24.dp).height(12.dp),
                        ) {}
                    }
                }
                // Cover-card grid: two columns of one-piece cards at the
                // real home card ratio (4:3, same as MaterialCoverCard),
                // avatar/name line inside the same card surface, no
                // cover/info layering. Four rows fill the preview height
                // the way the scrolling home grid fills the screen.
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(4) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(2) {
                                Surface(
                                    color = colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).aspectRatio(4f / 3f),
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .padding(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Surface(
                                                color = colorScheme.surfaceContainerHighest,
                                                shape = CircleShape,
                                                modifier = Modifier.size(10.dp),
                                            ) {}
                                            Surface(
                                                color = colorScheme.surfaceContainerHighest,
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.weight(1f).height(6.dp),
                                            ) {}
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Surface(
                    color = colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.height(40.dp).fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Filled.Home, null, tint = colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

/** KernelSU ColorButtonMaterial: 72dp button, two half-arcs, selected ring + check. */
@Composable
private fun MaterialColorButton(
    palette: MaterialColorButtonPalette?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val resolvedPalette = palette ?: if (isSelected) {
        MaterialTheme.colorScheme.toMaterialColorButtonPalette()
    } else {
        null
    }
    val containerColor = resolvedPalette?.surfaceContainer ?: MaterialTheme.colorScheme.surfaceContainer
    val contentAlphaState = animateFloatAsState(targetValue = if (resolvedPalette != null) 1f else 0f)
    val selectedProgressState = animateFloatAsState(targetValue = if (isSelected) 1f else 0f)
    val showCheck by remember { derivedStateOf { selectedProgressState.value > 0f } }
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val colors = resolvedPalette ?: return@Canvas
            val alpha = contentAlphaState.value
            if (alpha <= 0f) return@Canvas
            val arcSize = 48.dp.toPx()
            val arcOffset = Offset((size.width - arcSize) / 2f, (size.height - arcSize) / 2f)
            val arcDim = Size(arcSize, arcSize)
            drawArc(
                color = colors.primaryContainer,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = arcOffset,
                size = arcDim,
                alpha = alpha,
            )
            drawArc(
                color = colors.tertiaryContainer,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = arcOffset,
                size = arcDim,
                alpha = alpha,
            )
            val progress = selectedProgressState.value.coerceIn(0f, 1f)
            val outerScale = 1f + 0.1f * progress
            val unselectedAlpha = (1f - progress) * alpha
            if (unselectedAlpha > 0f) {
                val unselectedScale = outerScale * (0.8f + 0.2f * (1f - progress))
                drawCircle(
                    color = colors.primary,
                    radius = 10.dp.toPx() * unselectedScale,
                    alpha = unselectedAlpha,
                )
            }
            val selectedAlpha = progress * alpha
            if (selectedAlpha > 0f) {
                val selectedScale = outerScale * (0.8f + 0.2f * progress)
                drawCircle(
                    color = colors.primary,
                    radius = 27.dp.toPx() * selectedScale,
                    style = Stroke(width = 2.dp.toPx() * selectedScale),
                    alpha = selectedAlpha,
                )
                drawCircle(
                    color = colors.primary,
                    radius = 12.dp.toPx() * selectedScale,
                    alpha = selectedAlpha,
                )
            }
        }
        if (resolvedPalette != null && showCheck) {
            Icon(
                imageVector = Icons.Rounded.RoundedCheck,
                contentDescription = null,
                tint = resolvedPalette.onPrimary,
                modifier = Modifier.size(16.dp).graphicsLayer {
                    val progress = selectedProgressState.value.coerceIn(0f, 1f)
                    val s = (1f + 0.1f * progress) * (0.8f + 0.2f * progress)
                    scaleX = s
                    scaleY = s
                    alpha = progress * contentAlphaState.value
                },
            )
        }
    }
}
