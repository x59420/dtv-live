@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.dtvg.glass

import android.app.Activity
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTopAppBarState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

/** Whenever the page list is at its very top, the large title must be expanded. */
@Composable
private fun ExpandTopBarAtTop(scrollBehavior: TopAppBarScrollBehavior, atTop: () -> Boolean) {
    LaunchedEffect(scrollBehavior) {
        androidx.compose.runtime.snapshotFlow { atTop() }.collect { top ->
            if (top) scrollBehavior.expandTopBar()
        }
    }
}

/**
 * Material interface style (KernelSU UiMode.Material): same screens, state and gestures
 * as the Miuix interface, Material components throughout, player included. Only the
 * navigation/pager gesture machinery is shared with Miuix, as in KernelSU.
 */
@Composable
fun MaterialApp(state: AppState) {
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
    val homeScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val platformScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val recentScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val settingsScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val searchScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val themeScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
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
    LaunchedEffect(pagerState.settledPage) {
        if (state.screen in tabScreens) state.screen = tabScreens[pagerState.settledPage]
    }
    LaunchedEffect(state.screen) {
        val idx = tabScreens.indexOf(state.screen)
        // Also animate when idx == settledPage but the pager is parked mid-page:
        // rapid taps A->B->A cancel the first animation, and the old
        // settledPage != idx check then skipped the trip back, leaving half a page.
        if (idx >= 0 && (pagerState.settledPage != idx || pagerState.currentPageOffsetFraction != 0f)) {
            pagerState.animateScrollToPage(idx, animationSpec = PagerNavigationSpringSpec)
        }
    }
    // Snap guard: if a swipe/animation is interrupted and the pager comes to rest
    // between pages, settle onto the nearest whole page instead of staying half-way.
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction != 0f) {
            kotlinx.coroutines.delay(80)
            if (!pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction != 0f) {
                pagerState.animateScrollToPage(pagerState.currentPage, animationSpec = PagerNavigationSpringSpec)
            }
        }
    }
    val onNavigate: (Screen) -> Unit = { target ->
        if (state.screen != Screen.PLAYER) {
            if (target == state.screen && target != Screen.PLATFORM) {
                state.requestScrollTop()
            } else {
                state.screen = target
            }
        }
    }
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
    // NavDisplay back stack mirrors state.screen (the single source of truth; navigate/
    // goBack semantics unchanged). Declared above the player branch so the stack survives
    // a trip to the player, which lives outside NavDisplay.
    val navBackStack = rememberNavBackStack<DtvRoute>(DtvRoute.Main)
    var lastTabScreen by remember {
        mutableStateOf(if (state.screen in tabScreens) state.screen else Screen.HOME)
    }
    LaunchedEffect(state.screen) {
        when (state.screen) {
            Screen.SEARCH -> if (navBackStack.lastOrNull() != DtvRoute.Search) navBackStack.add(DtvRoute.Search)
            Screen.THEME -> if (navBackStack.lastOrNull() != DtvRoute.Theme) navBackStack.add(DtvRoute.Theme)
            // Player is not a route: leave the stack untouched so returning to a
            // subpage (search -> player -> back) lands back on that subpage entry.
            Screen.PLAYER -> Unit
            else -> {
                lastTabScreen = state.screen
                while (navBackStack.size > 1) navBackStack.removeAt(navBackStack.lastIndex)
            }
        }
    }
    // Subpage back (system gesture/button and swipe-dismiss) goes through NavDisplay
    // onBack, predictive transition included; only tab -> HOME and player exit keep an
    // explicit BackHandler. HOME keeps none so system back still exits the app.
    if (state.screen == Screen.PLAYER || (state.screen in tabScreens && state.screen != Screen.HOME)) {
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
            val shellScreen = forced ?: if (state.screen in tabScreens) state.screen else lastTabScreen
            // Overlays/mini player/snackbar live only in the top entry's shell, otherwise
            // both entries would compose them (two sheets, two mini players) mid-transition.
            val shellActive = if (forced == null) state.screen in tabScreens else state.screen == forced
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    topBar = {
                        MaterialTopBar(
                            state = state,
                            screenOverride = shellScreen,
                            scrollBehavior = scrollBehaviorFor(shellScreen),
                            onAllPlatforms = { showPlatforms = true },
                        )
                    },
                    snackbarHost = { if (shellActive) SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (shellScreen != Screen.SEARCH && shellScreen != Screen.THEME) {
                            MaterialBottomBar(
                                state = state,
                                tabs = tabs,
                                selected = if (shellScreen in tabScreens) pagerState.targetPage else dockIndex,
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
                                        enabled = true,
                                    ),
                                    state = pagerState,
                                    beyondViewportPageCount = 0,
                                    overscrollEffect = null,
                                    userScrollEnabled = !interceptPagerGestures,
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
                                        else -> MaterialSettings(state, innerPadding, settingsScrollBehavior)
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
        val swipeDismiss = if (state.enableSwipeDismiss) NavSwipeDirection.LeftToRight else NavSwipeDirection.None
        NavDisplay(
            backStack = navBackStack,
            effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
            // goBack() moves state.screen; the sync effect above pops the stack.
            // Popping here as well would double-pop.
            onBack = handleBack,
        ) {
            entry<DtvRoute.Main>(swipeDismiss = NavSwipeDirection.None) { Shell(null) }
            entry<DtvRoute.Search>(swipeDismiss = swipeDismiss) { Shell(Screen.SEARCH) }
            entry<DtvRoute.Theme>(swipeDismiss = swipeDismiss) { Shell(Screen.THEME) }
        }
    }
}

@Composable
private fun MaterialTopBar(
    state: AppState,
    screenOverride: Screen? = null,
    scrollBehavior: TopAppBarScrollBehavior,
    onAllPlatforms: () -> Unit,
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
                    onClick = {
                        // ignore taps on the exiting entry mid-transition
                        if (state.screen == screen && !state.goBack()) {
                            state.screen = if (screen == Screen.THEME) Screen.SETTINGS else Screen.PLATFORM
                        }
                    },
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
                IconButton(onClick = { state.navigate(Screen.SEARCH) }) {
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
    val icons = listOf(
        Icons.Filled.Home,
        when (state.platform) {
            Platform.DOUYU -> Icons.Filled.Tv
            Platform.HUYA -> Icons.Filled.SmartDisplay
            Platform.DOUYIN -> Icons.Filled.OndemandVideo
            Platform.BILIBILI -> Icons.Filled.Movie
        },
        Icons.Filled.History,
        Icons.Filled.Settings,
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
                icon = { Icon(icons[index], contentDescription = tab.label) },
                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
        ShortNavigationBarItem(
            selected = false,
            onClick = onAllPlatforms,
            icon = { Icon(Icons.Filled.Apps, contentDescription = "全部平台") },
            label = { Text("全部平台", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
    }
}

// ---------------- sheets ----------------

@Composable
private fun MaterialPlatformsSheet(state: AppState, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    val platforms = Platform.entries.filter { filter.isBlank() || it.title.contains(filter.trim(), ignoreCase = true) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Text("全部平台", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                label = { Text("搜索平台") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
            platforms.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    row.forEach { p ->
                        val current = state.platform == p && state.screen == Screen.PLATFORM
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                            onClick = {
                                state.platform = p
                                state.navigate(Screen.PLATFORM)
                                onDismiss()
                            },
                        ) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
                                Text(
                                    p.title,
                                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val liveCount = state.rooms.count { it.platform == p && it.isLive }
                                Text("直播中 $liveCount 个", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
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
    ModalBottomSheet(
        onDismissRequest = { state.showCateSheet = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("${group.name} · 全部分类", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                itemsIndexed(group.cates) { idx, c ->
                    val on = idx == sel.cate.coerceIn(0, (group.cates.size - 1).coerceAtLeast(0))
                    ListItem(
                        headlineContent = { Text(c.name) },
                        trailingContent = {
                            if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            state.catSel = state.catSel + (platform to CatSel(
                                groups.indexOfFirst { it.id == group.id }.coerceAtLeast(0), idx, null
                            ))
                            state.showCateSheet = false
                        },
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
    ModalBottomSheet(
        onDismissRequest = { state.showPicker = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("选择置顶主播", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    state.setPinnedOrder(pendingPins)
                    state.showPicker = false
                }) { Text("完成") }
            }
            Spacer(Modifier.height(8.dp))
            val followed = state.rooms.filter { it.key in state.followed }
            LazyColumn(Modifier.fillMaxWidth()) {
                if (followed.isEmpty()) {
                    item { Text("还没有关注的主播", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
                }
                items(followed, key = { it.key }) { s ->
                    val on = s.key in pendingPins
                    ListItem(
                        headlineContent = { Text(s.name) },
                        supportingContent = { Text("${s.platform.title} · ${if (s.isLive) "直播中" else "未开播"}") },
                        leadingContent = {
                            Box(Modifier.size(40.dp).clip(CircleShape)) { CoverGradient(s.key, Modifier.fillMaxSize()) }
                        },
                        trailingContent = {
                            if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            pendingPins = if (on) pendingPins - s.key else pendingPins + s.key
                        },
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
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = c.surfaceBright),
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f)) {
            RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, c.surface.copy(alpha = 0.85f)))))
            Row(
                Modifier.align(Alignment.TopStart).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (s.isLive) Badge()
                if (s.viewer.isNotBlank() && s.viewer != "—") {
                    Text(formatViewerText(s.viewer), color = c.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(s.title, color = c.onBackground, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RemoteImage(s.avatar, s.key, s.name, Modifier.size(18.dp).clip(CircleShape))
                    Text(s.name, color = c.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (showPlatform) {
                        Text(s.platform.title, color = c.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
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
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = c.surfaceBright),
        onClick = onOpen,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(width = 110.dp, height = 68.dp).clip(RoundedCornerShape(12.dp))) {
                RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
                Row(
                    Modifier.align(Alignment.TopStart).padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (s.isLive) Badge()
                    if (s.isLive && s.viewer.isNotBlank() && s.viewer != "—") {
                        Text(formatViewerText(s.viewer), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(s.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (s.isLive) "${s.name} · ${s.platform.title}" else "${s.name} · 未开播 · ${s.platform.title}",
                    fontSize = 13.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FollowHeart(followed = followed, onToggle = onToggleFollow)
        }
    }
}

/** Material counterpart of SwipeToDeleteRow (recent list), same swipe-to-delete behaviour. */
@Composable
private fun MaterialSwipeToDeleteRow(
    streamer: Streamer,
    followed: Boolean,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
    onDelete: () -> Unit,
) {
    var offsetX by remember(streamer.key) { mutableFloatStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val revealPx = with(density) { 92.dp.toPx() }
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.matchParentSize()
                .background(MaterialTheme.colorScheme.error, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (offsetX < -4f) {
                Text(
                    "删除",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(end = 26.dp).clickable(onClick = onDelete),
                )
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth()
                .offset { IntOffset(offsetX.toInt(), 0) }
                .pointerInput(streamer.key) {
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var lastX = down.position.x
                            var dragging = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (dragging) {
                                        if (offsetX < -(revealPx + 48f)) onDelete()
                                        else offsetX = if (offsetX < -(revealPx * 0.55f)) -revealPx else 0f
                                    }
                                    break
                                }
                                val dxTotal = change.position.x - down.position.x
                                val dyTotal = change.position.y - down.position.y
                                if (!dragging && kotlin.math.abs(dxTotal) > viewConfiguration.touchSlop &&
                                    kotlin.math.abs(dxTotal) > kotlin.math.abs(dyTotal)
                                ) dragging = true
                                if (dragging) {
                                    change.consume()
                                    val next = offsetX + (change.position.x - lastX)
                                    offsetX = if (next < -revealPx) {
                                        -revealPx + (next + revealPx) * 0.22f
                                    } else next.coerceAtMost(0f)
                                }
                                lastX = change.position.x
                            }
                        }
                    }
                },
        ) {
            MaterialListRow(streamer, followed, onOpen = onOpen, onToggleFollow = onToggleFollow)
        }
    }
}

@Composable
private fun MaterialFilterTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selected,
        modifier = modifier,
        containerColor = Color.Transparent,
        divider = {},
        // Material's default 52dp start edge padding pushed home/recent/search
        // tabs right; the platform rows already zero it (MaterialScrollTabs).
        edgePadding = 0.dp,
    ) {
        tabs.forEachIndexed { idx, label ->
            Tab(
                selected = idx == selected,
                onClick = { onSelect(idx) },
                text = { Text(label, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun MaterialScrollTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selected,
        modifier = modifier,
        containerColor = Color.Transparent,
        divider = {},
        edgePadding = 0.dp,
    ) {
        tabs.forEachIndexed { idx, label ->
            Tab(
                selected = idx == selected,
                onClick = { onSelect(idx) },
                text = { Text(label, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun MaterialSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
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
    ExpandTopBarAtTop(scrollBehavior) { !gridState.canScrollBackward }
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            gridState.scrollToItem(0)
            state.scrollTopRequest = 0
        }
    }
    if (followedRooms.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(24.dp)) {
                Text("还没有关注的主播", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                Text("去斗鱼、虎牙、抖音或 B站逛逛，点 ♡ 关注喜欢的主播", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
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
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                MaterialFilterTabs(
                    tabs = listOf("全部") + Platform.entries.map { it.title },
                    selected = state.homeFilter?.let { Platform.entries.indexOf(it) + 1 } ?: 0,
                    onSelect = { idx -> state.homeFilter = if (idx == 0) null else Platform.entries[idx - 1] },
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(2.5.dp)
                            .clickable { onOpen(st) },
                        contentAlignment = Alignment.Center,
                    ) {
                        CoverGradient(st.key, Modifier.fillMaxSize().clip(CircleShape))
                    }
                    if (st.isLive) {
                        Badge(
                            modifier = Modifier.align(Alignment.BottomEnd),
                            containerColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(st.name, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Card(
                    modifier = Modifier.size(58.dp),
                    shape = CircleShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                    onClick = { state.showPicker = true },
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "添加置顶",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Text("添加", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text(if (state.remoteLoading) "加载分类中…" else state.remoteError ?: "暂无分类数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val cate = group.cates.getOrElse(sel.cate) { group.cates.first() }
    LaunchedEffect(platform, sel.cate, state.remoteCategories.size) {
        if (platform == Platform.DOUYU && state.remoteCategories.isNotEmpty()) {
            state.loadDouyuSubs(cate.id)
        }
    }
    val usingRemote = state.remoteCategories.isNotEmpty()
    val gridState = remember(platform) { state.platformGridStates.getOrPut(platform) { androidx.compose.foundation.lazy.grid.LazyGridState() } }
    ExpandTopBarAtTop(scrollBehavior) { !gridState.canScrollBackward }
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
            if (total > 0 && last >= total - 4 && !state.remoteLoading) {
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
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                contentPadding = PaddingValues(
                    top = 6.dp,
                    bottom = innerPadding.calculateBottomPadding() + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(span = { GridItemSpan(2) }) {
                    MaterialScrollTabs(
                        tabs = groups.map { it.name },
                        selected = groupIdx(sel.group, groups),
                        onSelect = { idx -> state.catSel = state.catSel + (platform to CatSel(idx, 0, null)) },
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                item(span = { GridItemSpan(2) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaterialScrollTabs(
                            tabs = group.cates.map { it.name },
                            selected = cateIdx(sel.cate, group),
                            onSelect = { idx ->
                                state.catSel = state.catSel + (platform to CatSel(groupIdx(sel.group, groups), idx, null))
                            },
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { state.showCateSheet = true }) {
                            Icon(Icons.Filled.Apps, contentDescription = "全部类型", modifier = Modifier.size(20.dp))
                        }
                    }
                }
                val douyuSubs = if (platform == Platform.DOUYU && state.remoteSubs.isNotEmpty()) listOf("全部") + state.remoteSubs.map { it.name } else emptyList()
                if (douyuSubs.isNotEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        MaterialScrollTabs(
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
                            Text("已经到底啦 · 共 ${shown.size} 个", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (showBackToTop) {
                FloatingActionButton(
                    onClick = { scope.launch { gridState.scrollToItem(0) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "回顶部",
                        modifier = Modifier.size(22.dp),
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
    ExpandTopBarAtTop(scrollBehavior) { !listState.canScrollBackward }
    val all = state.recent.mapNotNull { key -> state.rooms.firstOrNull { it.key == key } }
    val items = all.filter { state.recentFilter == null || it.platform == state.recentFilter }
    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("还没有最近播放", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("进入任意直播间后，会记录在这里，方便下次接着看", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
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
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            MaterialFilterTabs(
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
            )
        }
    }
    if (confirmClearRecent) {
        AlertDialog(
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
    ExpandTopBarAtTop(scrollBehavior) { !listState.canScrollBackward }
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            listState.scrollToItem(0)
            state.scrollTopRequest = 0
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                label = { Text("搜索直播、主播") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { state.query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "清空", modifier = Modifier.size(20.dp))
                        }
                    }
                },
            )
        }
        item {
            MaterialFilterTabs(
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
                        TextButton(onClick = { state.clearSearchHistory() }) { Text("清空") }
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.searchHistory) { h ->
                            AssistChip(
                                onClick = { state.query = h; state.addSearchHistoryOnce(h) },
                                label = { Text(h, maxLines = 1) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "删除这条历史",
                                        modifier = Modifier.size(16.dp).clickable {
                                            state.searchHistory.remove(h)
                                            state.persist()
                                        },
                                    )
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
                        Text("搜索主播或直播间", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("支持斗鱼、虎牙、抖音、B站", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            if (searching && results.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        Text("搜索中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (results.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        Text("没有找到相关直播间", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}

// ---------------- Settings ----------------

/** KernelSU SegmentedColumn look: surfaceBright rows, 16dp outer / 4dp inner corners, 2dp gaps. */
@Composable
private fun MaterialGroup(
    title: String? = null,
    rows: List<@Composable () -> Unit>,
) {
    Column {
        if (title != null) MaterialSectionTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { index, row ->
                val top = if (index == 0) 16.dp else 4.dp
                val bottom = if (index == rows.lastIndex) 16.dp else 4.dp
                Surface(
                    color = MaterialTheme.colorScheme.surfaceBright,
                    shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                    modifier = Modifier.fillMaxWidth(),
                ) { row() }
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
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (summary != null) ({ Text(summary) }) else null,
        leadingContent = if (icon != null) ({ Icon(icon, contentDescription = title) }) else null,
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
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
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = if (icon != null) ({ Icon(icon, contentDescription = title) }) else null,
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable { onCheckedChange(!checked) },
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
        ListItem(
            headlineContent = { Text(title, color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant) },
            supportingContent = if (summary != null) ({ Text(summary) }) else null,
            leadingContent = if (icon != null) ({ Icon(icon, contentDescription = title) }) else null,
            trailingContent = {
                Text(
                    text = if (safeIndex >= 0) items[safeIndex] else "",
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(0.3f),
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                expanded = true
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
fun MaterialSettings(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior) {
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    var biliLogged by remember { mutableStateOf(false) }
    LaunchedEffect(state.biliLoginNonce) {
        biliLogged = !state.api.getBilibiliCookie().isNullOrBlank()
    }
    val listState = rememberLazyListState()
    ExpandTopBarAtTop(scrollBehavior) { !listState.canScrollBackward }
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
            top = innerPadding.calculateTopPadding() + 6.dp,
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
                        onClick = { state.navigate(Screen.THEME) },
                    )
                },
            ))
        }
        item {
            MaterialGroup(title = "账号", rows = listOf(
                {
                    MaterialInfoRow(
                        title = "B站账号",
                        summary = if (biliLogged) "已登录 · 已保存 Cookie" else "未登录 · 登录后搜索、直播列表和播放地址更稳定，仅保存在本机",
                        trailing = {
                            // Fixed-width centred slot: the bare TextButton sat at the
                            // trailing edge with its own padding, so 登录 read off-centre
                            // against the two-line summary.
                            Box(
                                modifier = Modifier.width(72.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!biliLogged) {
                                    TextButton(
                                        onClick = { state.showBiliLoginSheet = true },
                                        contentPadding = PaddingValues(0.dp),
                                    ) { Text("登录", textAlign = TextAlign.Center) }
                                } else {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                state.api.clearBilibiliCookie()
                                                biliLogged = false
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                    ) { Text("退出登录", textAlign = TextAlign.Center) }
                                }
                            }
                        },
                    )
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
                        trailing = { Text(state.uiMode.name, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    )
                },
                { MaterialInfoRow(title = "数据来源", summary = "斗鱼 / 虎牙 / 抖音 / B站 接口") },
                { MaterialInfoRow(title = "说明", summary = "直播内容来自第三方平台，本应用仅作演示") },
            ))
        }
    }
    if (confirmClear) {
        AlertDialog(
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
 * Material theme settings: same options and conditional visibility as the Miuix page
 * (Monet on reveals 强调色/色彩风格/色彩标准/纯黑背景）, Material components. Following
 * KernelSU's ColorPaletteScreenMaterial, the Miuix-only rows （模糊， 悬浮底栏） are hidden
 * here; their stored choices are kept and apply again back in Miuix style.
 */
@Composable
fun MaterialThemeSettings(state: AppState, innerPadding: PaddingValues, scrollBehavior: TopAppBarScrollBehavior) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    ExpandTopBarAtTop(scrollBehavior) { !listState.canScrollBackward }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item(key = "themePreviews") {
            val isDark = state.colorModePref.isDark ||
                (state.colorModePref.isSystem && isSystemInDarkTheme())
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MaterialThemeModePreview(
                    title = "浅色",
                    dark = false,
                    colors = dtvPreviewColors(state, dark = false),
                    selected = !isDark,
                    onClick = { state.setThemeMode(ColorModePref.LIGHT) },
                    modifier = Modifier.weight(1f),
                )
                MaterialThemeModePreview(
                    title = "深色",
                    dark = true,
                    colors = dtvPreviewColors(state, dark = true),
                    selected = isDark,
                    onClick = { state.setThemeMode(ColorModePref.DARK) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item(key = "themePreferences") {
            val mode = state.colorModePref
            val isDark = mode.isDark || (mode.isSystem && isSystemInDarkTheme())
            MaterialGroup(rows = listOf(
                {
                    MaterialSwitchRow(
                        title = "跟随系统",
                        checked = mode.isSystem,
                        onCheckedChange = { followSystem ->
                            state.setThemeMode(
                                when {
                                    followSystem -> ColorModePref.SYSTEM
                                    isDark -> ColorModePref.DARK
                                    else -> ColorModePref.LIGHT
                                }
                            )
                        },
                    )
                },
                {
                    MaterialSwitchRow(
                        title = "启用 Monet 颜色",
                        checked = state.miuixMonet,
                        onCheckedChange = { state.updateMiuixMonet(it) },
                    )
                },
                {
                    AnimatedVisibility(visible = state.miuixMonet) {
                        Column {
                            val colorValues = listOf(0) + MiuixKeyColors
                            MaterialDropdownRow(
                                title = "强调色",
                                items = listOf("默认") + MiuixKeyColorLabels,
                                selectedIndex = colorValues.indexOf(state.keyColorArgb).takeIf { it >= 0 } ?: 0,
                                onSelect = { idx ->
                                    state.keyColorArgb = colorValues[idx]
                                    state.persist()
                                },
                            )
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
                            MaterialSwitchRow(
                                title = "纯黑背景",
                                summary = "深色模式下使用纯黑背景",
                                checked = state.miuixPureBlack,
                                onCheckedChange = {
                                    state.miuixPureBlack = it
                                    state.persist()
                                },
                            )
                        }
                    }
                },
            ))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            item(key = "predictiveBack") {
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
        item(key = "navigation") {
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
        item(key = "interface") {
            MaterialGroup(rows = listOf(
                {
                    var sliderValue by remember(state.pageScale) { mutableFloatStateOf(state.pageScale) }
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AspectRatio, contentDescription = "界面缩放", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("界面缩放", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("调整全局显示比例", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${(sliderValue * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Slider(
                            value = sliderValue,
                            onValueChange = { sliderValue = it },
                            onValueChangeFinished = {
                                state.pageScale = sliderValue
                                state.persist()
                            },
                            valueRange = 0.8f..1.1f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
            ))
        }
    }

}

@Composable
private fun MaterialThemeModePreview(
    title: String,
    dark: Boolean,
    colors: top.yukonga.miuix.kmp.theme.Colors?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(26.dp),
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
    ) {
        Column(Modifier.padding(bottom = 6.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (selected) accent else Color.Transparent)
                    .padding(if (selected) 3.dp else 0.dp)
            ) {
                ThemeModeIllustration(
                    dark = dark,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp)),
                )
            }
            Text(
                text = title,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
