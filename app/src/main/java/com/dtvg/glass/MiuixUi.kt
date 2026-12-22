@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class, top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi::class)
package com.dtvg.glass

import android.app.Activity
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SearchClearButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import androidx.compose.foundation.layout.widthIn
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialog as MiuixGlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassMotion
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ArrowDown
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

/** Same 15 seed colours as KernelSU's keyColorOptions (Colors.kt). */
val MiuixKeyColors = listOf(
    0xFFF44336.toInt(), 0xFFE91E63.toInt(), 0xFF9C27B0.toInt(), 0xFF673AB7.toInt(),
    0xFF3F51B5.toInt(), 0xFF2196F3.toInt(), 0xFF00BCD4.toInt(), 0xFF009688.toInt(),
    0xFF4FAF50.toInt(), 0xFFFFEB3B.toInt(), 0xFFFFC107.toInt(), 0xFFFF9800.toInt(),
    0xFF795548.toInt(), 0xFF607D8F.toInt(), 0xFFFF9CA8.toInt(),
)
val MiuixKeyColorLabels = listOf(
    "红色", "粉色", "紫色", "深紫", "靛青", "蓝色", "青色", "青绿",
    "绿色", "黄色", "琥珀", "橙色", "棕色", "灰蓝", "樱花",
)

@Composable
private fun miuixColors() = MiuixTheme.colorScheme

private fun Modifier.overScrollTopAppBar(scrollBehavior: ScrollBehavior): Modifier {
    val state = scrollBehavior.state
    return overScrollVertical(onOffsetChanged = { state.overscrollOffset = it })
}

private fun Modifier.miuixList(scrollBehavior: ScrollBehavior): Modifier =
    this.scrollEndHaptic().overScrollTopAppBar(scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection)

/** Force the large title back to fully expanded (programmatic scroll-to-top and
 *  tab switches produce no nested-scroll delta, so the bar would stay collapsed). */
private fun ScrollBehavior.expandTopBar() {
    state.heightOffset = 0f
    state.contentOffset = 0f
}

/** Whenever the page list is at its very top, the large title must be expanded. */
@Composable
private fun ExpandTopBarAtTop(scrollBehavior: ScrollBehavior, atTop: () -> Boolean) {
    LaunchedEffect(scrollBehavior) {
        androidx.compose.runtime.snapshotFlow { atTop() }.collect { top ->
            if (top) scrollBehavior.expandTopBar()
        }
    }
}

private fun icon(i: ImageVector) = i

/** KernelSU miuixSafeInsets: system bars + caption bar + display cutout. */
@Composable
private fun miuixSafeInsets(): WindowInsets =
    WindowInsets.systemBars.union(WindowInsets.captionBar).union(WindowInsets.displayCutout)

/** KernelSU miuixPageHorizontalInsets (no navigation rail in DTV). */
@Composable
private fun miuixPageHorizontalInsets(): WindowInsets =
    miuixSafeInsets().only(WindowInsetsSides.Horizontal)

/** KernelSU Modifier.miuixPageTopBarInsets, paired with defaultWindowInsetsPadding = false. */
@Composable
private fun Modifier.miuixPageTopBarInsets(): Modifier =
    windowInsetsPadding(miuixPageHorizontalInsets())
        .windowInsetsPadding(miuixSafeInsets().only(WindowInsetsSides.Top))

/**
 * Category selector. Two options use the library GlassSegmentedTabRow (KernelSU
 * ModuleRepoMiuix usage); more options scroll horizontally with adaptive-width
 * capsules so long category names are never truncated (basic.TabRow is equal-width).
 */
@Composable
private fun CategoryTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val selected = selectedIndex.coerceIn(0, tabs.lastIndex)
    if (tabs.size == 2) {
        // KernelSU passes its page backdrop; these lists have none in scope, so a
        // local layer backdrop with surfaceAlpha 0 keeps the segmented glass look.
        val tabBackdrop = rememberLayerBackdrop()
        GlassSegmentedTabRow(
            backdrop = tabBackdrop,
            surfaceAlpha = 0f,
            tabs = tabs,
            selectedIndex = selected,
            onSelect = onSelect,
            modifier = modifier.fillMaxWidth(),
        )
        return
    }
    // GlassScrollableTabRow: unselected pills are glass, selected is solid
    // primary; each pill sizes to its label and the row scrolls (no truncation).
    GlassScrollableTabRow(
        tabs = tabs,
        selectedIndex = selected,
        onSelect = onSelect,
        backdrop = null,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Selection tick: the Miuix Symbol Ok glyph (KernelSU GlassListMenu tick, Max weight,
 * GlassPopupDefaults.ItemTickSize) drawn in with a spring clip-reveal + overshoot
 * scale when selected. Always composed so rows never shift width.
 */
@Composable
private fun AnimatedCheck(selected: Boolean) {
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        // Glass popup spec spring (folmeSpring via GlassMotion), no hand-tuned spring.
        animationSpec = GlassMotion.popupEnter(),
        label = "checkDraw",
    )
    Icon(
        imageVector = MiuixIcons.Symbol.Ok.toImageVector(weight = SymbolWeights.Max),
        contentDescription = if (selected) "已选中" else null,
        tint = miuixColors().primary,
        modifier = Modifier
            .size(GlassPopupDefaults.ItemTickSize)
            .drawWithContent {
                val p = progress.coerceIn(0f, 1f)
                if (p > 0f) {
                    clipRect(right = size.width * p) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
            .graphicsLayer {
                val p = progress.coerceIn(0f, 1.15f)
                scaleX = 0.6f + 0.4f * p
                scaleY = 0.6f + 0.4f * p
                alpha = progress.coerceIn(0f, 1f)
            },
    )
}

/** Root of the Miuix interface: same skeleton as KernelSU's Miuix layout. */

/** Miuix long-press text menu: the system floating toolbar (粘贴/全选/自动填充
 *  in the OEM skin) is replaced by a Miuix pill menu for every input field in
 *  this style. Material has its own equivalent in MaterialUi.kt. */
private class MiuixTextToolbar : TextToolbar {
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
private fun MiuixTextToolbarHost(content: @Composable () -> Unit) {
    val toolbar = remember { MiuixTextToolbar() }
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
                val c = miuixColors()
                // Glass popup form (GlassPopupDefaults): 24dp corner,
                // 8dp vertical content padding, 44dp minimum item height.
                Row(
                    modifier = Modifier
                        .shadow(8.dp, RoundedCornerShape(GlassPopupDefaults.CornerRadius))
                        .squircleClip(GlassPopupDefaults.CornerRadius)
                        .background(c.surfaceVariant)
                        .padding(
                            horizontal = GlassPopupDefaults.ItemPressInset,
                            vertical = GlassPopupDefaults.ContentPaddingVertical,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    @Composable
                    fun Item(label: String, action: (() -> Unit)?, keepOpen: Boolean = false) {
                        if (action == null) return
                        Box(
                            modifier = Modifier
                                .heightIn(min = GlassPopupDefaults.ItemMinHeight)
                                .squircleClip(GlassPopupDefaults.ItemPressRadius)
                                .clickable(role = Role.Button) {
                                    action()
                                    if (!keepOpen) toolbar.hide()
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MiuixTheme.textStyles.body2,
                                color = c.onSurface,
                            )
                        }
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

@Composable
fun MiuixApp(state: AppState) {
    MiuixTextToolbarHost { MiuixAppContent(state) }
}

@Composable
private fun MiuixAppContent(state: AppState) {
    val surface = miuixColors().surface
    val snackbarHostState = remember { top.yukonga.miuix.kmp.basic.SnackbarHostState() }
    LaunchedEffect(state.pendingSnackbar) {
        val msg = state.pendingSnackbar ?: return@LaunchedEffect
        state.pendingSnackbar = null
        runCatching { snackbarHostState.showSnackbar(msg, duration = top.yukonga.miuix.kmp.basic.SnackbarDuration.Short) }
    }
    // Backdrops are per-Shell (see Shell below), NOT shared here: NavDisplay
    // composes the covered tab page and the subpage at the same time, and a
    // single shared layerBackdrop recorded by both shells ended up holding
    // whichever shell drew last -- the top (current) page. The revealed
    // underlay's glass top bar/dock then sampled the CURRENT page, so the
    // page underneath read as the current page padded below itself
    // (预测性返回垫当前页). Material has no backdrop recording, which is
    // why only Miuix showed it.
    // All-platforms morph menu state lives at page level: GlassTransformPopup
    // must be the last child of a full-page Box (its placement is resolved in
    // window coordinates against that host). Inside the dock's wrap-content
    // Box it enlarged the bottom bar, dragging the dock to mid-screen, and
    // its collapsed base landed offset from the button.
    var showPlatformPopup by remember { mutableStateOf(false) }
    // The morph menu stays composed with show=false (upstream wiring):
    // GlassTransformPopup drives its transition from the show flag, so
    // composing it only once show is already true starts the transition
    // at its end state and the opening morph never plays. While closed
    // it returns before drawing its surface, so no dismiss layer lingers
    // in the touch path; closing keeps the shrink-back exit.
    val platformAnchor = rememberGlassPopupAnchor()
    // Liquid all-platforms morph (hand-written Kyant panel, see
    // LiquidPlatformMorphPanel): the button's window bounds anchor the
    // morph, and the bounds/centre Animatable pair (the two upstream
    // GlassTransformPopup springs) is hoisted here so the button can
    // hide exactly while the morph surface replaces it, until both
    // springs have settled back onto it. The default Miuix dock keeps
    // using GlassTransformPopup + platformAnchor.
    var liquidButtonBounds by remember { mutableStateOf<Rect?>(null) }
    val liquidMorphBounds = remember { Animatable(0f) }
    val liquidMorphCenter = remember { Animatable(0f) }
    // Close rebound, mirroring GlassPopupAnchor: when the morph springs
    // fall below the visibility threshold the panel unmounts and the
    // button itself carries the remaining undershoot (scale/offset on
    // the same two springs, seeded with the panel's value+velocity).
    val liquidReboundBounds = remember { Animatable(0f) }
    val liquidReboundCenter = remember { Animatable(0f) }
    var liquidReboundScaleX by remember { mutableFloatStateOf(0f) }
    var liquidReboundScaleY by remember { mutableFloatStateOf(0f) }
    var liquidReboundOffsetX by remember { mutableFloatStateOf(0f) }
    var liquidReboundOffsetY by remember { mutableFloatStateOf(0f) }
    val liquidScope = rememberCoroutineScope()
    // Home pinned-row add button morphs into the picker popup the same
    // way (GlassTransformPopup, always composed with show=false while
    // closed, last child of the full-page Box). Pending pins reset on
    // every open/close toggle: checks are staged until 完成 saves them,
    // closing directly discards them.
    val pickerAnchor = rememberGlassPopupAnchor()
    // Platform category button morphs into the category popup the same
    // way (GlassTransformPopup, always composed with show=false while
    // closed, last child of the full-page Box).
    val cateAnchor = rememberGlassPopupAnchor()
    var pendingPins by remember(state.showPicker) { mutableStateOf(state.pinned.toList()) }
    // The platform back-to-top button is rendered by the shell OUTSIDE the
    // page layerBackdrop capture (see Shell): LayerBackdrop deliberately
    // skips sampling for consumers inside its own capture, which left the
    // button as a solid fill. The platform page only publishes visibility
    // and its scroll action here; the glass surface itself lives outside.
    val platformBackToTop = remember { mutableStateOf<Pair<Boolean, (() -> Unit)?>>(false to null) }
    // KernelSU wiring: every screen owns its scrollBehavior (created in the screen
    // composable there); one shared behavior carried the collapsed state across tabs,
    // so a page whose list was already at the top kept a collapsed large title.
    val homeScrollBehaviorState = rememberTopAppBarState()
    val homeScrollBehavior = MiuixScrollBehavior(homeScrollBehaviorState)
    val platformScrollBehaviorState = rememberTopAppBarState()
    val platformScrollBehavior = MiuixScrollBehavior(platformScrollBehaviorState)
    val recentScrollBehaviorState = rememberTopAppBarState()
    val recentScrollBehavior = MiuixScrollBehavior(recentScrollBehaviorState)
    val settingsScrollBehaviorState = rememberTopAppBarState()
    val settingsScrollBehavior = MiuixScrollBehavior(settingsScrollBehaviorState)
    val searchScrollBehaviorState = rememberTopAppBarState()
    val searchScrollBehavior = MiuixScrollBehavior(searchScrollBehaviorState)
    val themeScrollBehaviorState = rememberTopAppBarState()
    val themeScrollBehavior = MiuixScrollBehavior(themeScrollBehaviorState)
    fun scrollBehaviorFor(screen: Screen): ScrollBehavior = when (screen) {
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
    // KernelSU main pager: the four tabs are swipeable pages, dock taps animate to the page
    val pagerState = rememberPagerState(
        initialPage = tabScreens.indexOf(state.screen).coerceAtLeast(0),
        pageCount = { tabScreens.size },
    )
    // Only a user-dragged swipe may drive state.screen from the pager. A tap
    // sets state.screen first and animates the pager after it; letting the
    // still-settled old page write back during that animation bounced the
    // dock capsule back and the page never switched.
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
    // Keyed on isScrollInProgress too: if a tap's pager animation is cancelled
    // (interrupted touch, snap guard), retry once the pager rests instead of
    // leaving state.screen and the visible page disagreeing.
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
    // The tab page underneath a subpage (垫底) is the page the user actually came
    // from: AppState.backStack recorded it on navigate(). Seeding from it (not
    // HOME) keeps the underlay right after activity recreate (predictive-back
    // toggle) and after switching interface style back to Miuix, where this
    // composition restarts while state.screen is already SEARCH/THEME -- the
    // old HOME seed padded the wrong (card) page underneath.
    var lastTabScreen by remember {
        mutableStateOf(
            state.backStack.lastOrNull { it in tabScreens }
                ?: if (state.screen in tabScreens) state.screen else Screen.HOME
        )
    }
    // Push/pop the NavDisplay stack SYNCHRONOUSLY with the screen change, in
    // the same event that caused it. NavDisplay's contract is that onBack()
    // pops before it returns (its commit path then converges animatedTop to
    // the new top); the old code only changed state.screen in onBack and let
    // a LaunchedEffect pop the stack a frame later, so on commit the driver
    // first sprang back toward the subpage top and only then popped -- the
    // current page came back on top instead of sliding away over the
    // previous page. Same on entry: the subpage route is pushed with the tap,
    // not a frame after it.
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
                // lastTabScreen was captured in navigateSubpage from the tab
                // actually on screen; do not re-derive it from
                // state.backStack here -- that list can hold stale entries
                // from earlier subpage trips exited by other paths.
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
    // Entry points into the two subpages go through here so the route push
    // happens with the tap, not in a later effect.
    val navigateSubpage: (Screen) -> Unit = { target ->
        // Capture the underlay (垫底) tab synchronously from the page on
        // screen now, before navigate() changes it.
        if (state.screen in tabScreens) lastTabScreen = state.screen
        state.navigate(target)
        syncNavStack()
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
                // Pop in the same call: NavDisplay commit expects onBack to
                // have popped already (see syncNavStack).
                syncNavStack()
            }
            else -> {
                state.screen = Screen.HOME
                syncNavStack()
            }
        }
    }
    // Reconciliation only, for changes that did not come through the handlers
    // above: activity recreate after the predictive-back toggle, switching
    // interface style back to Miuix, returning from the player. Normal
    // entry/exit already synced synchronously, so this is a no-op then.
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
    // Liquid all-platforms morph panel handles back itself with a
    // PredictiveBackHandler inside the panel (progress collapses the
    // morph, as GlassTransformPopup does); it composes after the page
    // BackHandler above, so it wins while open.
    // Backdrops hoisted to page level, one fixed pair per NavDisplay entry
    // kind (Main tab page vs subpage). They must NOT be remembered inside
    // the local Shell composable: Shell is recreated with every MiuixApp
    // recomposition (any touch), and a fresh remember slot there allocated
    // a new full-screen GraphicsLayer each time -- touching anything for a
    // few seconds exhausted graphics memory and the process died. Fixed
    // page-level instances keep the per-entry separation (预测性返回垫底
    // 页玻璃只采垫底页) with zero reallocation.
    val mainPageBackdrop = rememberLayerBackdrop(backgroundColor = surface)
    val subPageBackdrop = rememberLayerBackdrop(backgroundColor = surface)
    val mainKyantBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    val subKyantBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    if (state.screen == Screen.PLAYER) {
        // The player needs a Miuix Scaffold ancestor even though it has no bars:
        // GlassBottomSheet (播放设置) registers itself with the Scaffold's dialog
        // host, and without one the sheet was silently never rendered -- tapping
        // 设置 appeared to do nothing. Zero insets: the player lays out edge to
        // edge and applies its own status-bar padding.
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = Color.Black,
            snackbarHost = { top.yukonga.miuix.kmp.basic.SnackbarHost(state = snackbarHostState) },
        ) { _ ->
            Box(Modifier.fillMaxSize()) {
                MiuixPlayerStyle {
                PlayerScreen(state, onExit = {
                    val c = state.localContext
                    c.stopService(android.content.Intent(c, PlaybackService::class.java))
                    state.backFromPlayer()
                })
                }
            }
        }
    } else {
        // One shell per NavDisplay entry. forced pins a subpage entry to its own screen so
        // it does not switch early during the transition; the Main entry follows the tab
        // screen, falling back to the last tab while a subpage is on top so the page
        // underneath stays the real tab page.
        @Composable
        fun Shell(forced: Screen?) {
            // Each NavDisplay entry records and samples its OWN backdrop:
            // the covered tab page's glass must sample the tab page, the
            // subpage's glass the subpage (see MiuixApp backdrop note).
            val pageBackdrop = if (forced == null) mainPageBackdrop else subPageBackdrop
            val backdrop: LayerBackdrop? = if (state.miuixBlur) pageBackdrop else null
            val kyantBackdrop = if (forced == null) mainKyantBackdrop else subKyantBackdrop
            val shellScreen = forced ?: when {
                state.screen in tabScreens -> state.screen
                // Predictive back off: Main renders the subpage itself, no underlay.
                !state.enablePredictiveBack && (state.screen == Screen.SEARCH || state.screen == Screen.THEME) -> state.screen
                // Underneath is the tab page captured in navigateSubpage
                // when the subpage was pushed; it stays fixed for the whole
                // gesture/transition and is never re-derived mid-flight.
                else -> lastTabScreen
            }
            // Overlays/mini player/snackbar live only in the top entry's shell, otherwise
            // both entries would compose them (two sheets, two mini players) mid-transition.
            val shellActive = if (forced == null) {
                state.screen in tabScreens ||
                    (!state.enablePredictiveBack && (state.screen == Screen.SEARCH || state.screen == Screen.THEME))
            } else state.screen == forced
            // Tap selection follows state.screen at once (see pager sync
            // above). A user swipe previews with currentPage (flips as the
            // page crosses halfway) and keeps previewing after release until
            // the pager settles (pagerWasDragged): targetPage only updated
            // late and dropping the preview on release snapped the capsule
            // back to the old tab, then jumped -- the tab felt dull, then went.
            val dockSelected =
                if (shellScreen in tabScreens && (pagerDragged || pagerWasDragged)) pagerState.currentPage else dockIndex
            // Each page's scrollBehavior state is resident
            // (rememberTopAppBarState at shell level) and every page gets
            // its own keyed bar below, initialised from that page's saved
            // collapsed state -- directly the original position, no jump.
            val topBarScreen = shellScreen
            Box(Modifier.fillMaxSize().background(surface)) {
                Scaffold(
                    containerColor = surface,
                    contentWindowInsets = miuixPageHorizontalInsets(),
                    topBar = {
                        if (shellScreen in tabScreens) {
                            // KernelSU keeps each pager page's own top bar
                            // inside the page, so the title (and the
                            // platform search button) travels with the
                            // page while swiping. Our bar lives in the
                            // Scaffold slot, so emulate that: compose the
                            // neighbouring pages' bars side by side and
                            // translate each by its pager offset -- the old
                            // title slides out with its page from the
                            // first movement instead of lingering until
                            // halfway/settle, and the incoming title is
                            // already at its saved collapsed position.
                            // Reported height interpolates between the two
                            // bars by pager fraction, so the content top
                            // padding glides instead of jumping when the
                            // pages' collapsed states differ.
                            val centerPage = pagerState.currentPage
                            val barPages = (centerPage - 1..centerPage + 1)
                                .filter { it in tabScreens.indices }
                            Layout(
                                modifier = Modifier.fillMaxWidth(),
                                content = {
                                    barPages.forEach { page ->
                                        key(tabScreens[page]) {
                                            MiuixTopBar(
                                                state = state,
                                                screenOverride = tabScreens[page],
                                                scrollBehavior = scrollBehaviorFor(tabScreens[page]),
                                                backdrop = backdrop,
                                                onAllPlatforms = { showPlatformPopup = true },
                                                onSearch = { navigateSubpage(Screen.SEARCH) },
                                                onBack = { if (state.screen == shellScreen) handleBack() },
                                            )
                                        }
                                    }
                                },
                            ) { measurables, constraints ->
                                val placeables = measurables.map {
                                    it.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                }
                                val width = constraints.constrainWidth(
                                    placeables.maxOfOrNull { it.width } ?: 0
                                )
                                // Offset read in the layout phase: relayout
                                // follows the pager without recomposing bars.
                                val offsets = barPages.map {
                                    pagerState.getOffsetDistanceInPages(it)
                                }
                                var weightedHeight = 0f
                                var totalWeight = 0f
                                placeables.forEachIndexed { i, placeable ->
                                    val weight = (1f - kotlin.math.abs(offsets[i]))
                                        .coerceIn(0f, 1f)
                                    weightedHeight += placeable.height * weight
                                    totalWeight += weight
                                }
                                val height = if (totalWeight > 0f) {
                                    kotlin.math.round(weightedHeight / totalWeight).toInt()
                                } else {
                                    placeables.maxOfOrNull { it.height } ?: 0
                                }
                                layout(width, constraints.constrainHeight(height)) {
                                    placeables.forEachIndexed { i, placeable ->
                                        placeable.placeRelative(
                                            x = kotlin.math.round(offsets[i] * width).toInt(),
                                            y = 0,
                                        )
                                    }
                                }
                            }
                        } else {
                            key(topBarScreen) {
                                MiuixTopBar(
                                    state = state,
                                    screenOverride = topBarScreen,
                                    scrollBehavior = scrollBehaviorFor(topBarScreen),
                                    backdrop = backdrop,
                                    onAllPlatforms = { showPlatformPopup = true },
                                    onSearch = { navigateSubpage(Screen.SEARCH) },
                                    onBack = { if (state.screen == shellScreen) handleBack() },
                                )
                            }
                        }
                    },
                    snackbarHost = {
                        if (shellActive) top.yukonga.miuix.kmp.basic.SnackbarHost(state = snackbarHostState)
                    },
                    bottomBar = {
                        if (shellScreen != Screen.SEARCH && shellScreen != Screen.THEME) {
                            // Both docks live in the Scaffold bottom-bar slot:
                            // the Scaffold popup host (GlassBottomSheet /
                            // GlassDialog: B站登录、清理缓存、清空最近播放)
                            // is placed after the bottom bar, so those sheets
                            // render above the dock. Drawing the Liquid dock
                            // outside/after the Scaffold put it above that
                            // host and covered the sheets. The all-platforms
                            // morph menu below is outside the Scaffold, so it
                            // still grows over the dock without hiding it.
                            MiuixDock(
                                state = state,
                                tabs = tabs,
                                selected = dockSelected,
                                onNavigate = onNavigate,
                                onAllPlatforms = { showPlatformPopup = true },
                                platformAnchor = platformAnchor,
                                pageBackdrop = pageBackdrop,
                                kyantBackdrop = kyantBackdrop,
                                onLiquidButtonBounds = { liquidButtonBounds = it },
                                liquidButtonHidden = {
                                    // Upstream active threshold: the anchor
                                    // reappears (with rebound) once both
                                    // springs fall to 0.0015, not at exact 0.
                                    showPlatformPopup ||
                                        liquidMorphBounds.value > 0.0015f ||
                                        liquidMorphCenter.value > 0.0015f
                                },
                                liquidButtonRebound = {
                                    scaleX = (1f + liquidReboundScaleX * liquidReboundBounds.value)
                                        .coerceAtLeast(0.5f)
                                    scaleY = (1f + liquidReboundScaleY * liquidReboundBounds.value)
                                        .coerceAtLeast(0.5f)
                                    translationX = liquidReboundOffsetX * liquidReboundCenter.value
                                    translationY = liquidReboundOffsetY * liquidReboundCenter.value
                                },
                            )
                        }
                    },
                ) { innerPadding ->
                  Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.fillMaxSize()
                            // Liquid dock samples Kyant, top bar/sheets sample
                            // Miuix: both must record or Liquid loses top blur.
                            // Fixed page-level layers (no realloc) keep this
                            // from the old freeze/crash; blur off records none.
                            .then(if (state.dockPref == DockPref.FLOATING) Modifier.kyantLayerBackdrop(kyantBackdrop) else Modifier)
                            .then(if (state.miuixBlur || state.dockPref == DockPref.FLOATING) Modifier.layerBackdrop(pageBackdrop) else Modifier)
                            .background(surface),
                    ) {
                        // scaffold content insets: top bar height already includes status bar
                        val contentPad = innerPadding
                        when (shellScreen) {
                            Screen.SEARCH -> MiuixSearch(state, contentPad, searchScrollBehavior, onOpen = { state.openPlayer(it) })
                            Screen.THEME -> MiuixThemeSettings(state, contentPad, themeScrollBehavior, backdrop)
                            else -> {
                                // KernelSU 页面切换手势: 默认 = native pager gesture,
                                // 跨轴拦截 = miuix pagerGestureOverride + nested-scroll connection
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
                                        Screen.HOME -> MiuixHome(state, contentPad, homeScrollBehavior, pickerAnchor)
                                        Screen.PLATFORM -> MiuixPlatform(state, contentPad, platformScrollBehavior, platformBackToTop, cateAnchor, onOpen = { state.openPlayer(it) })
                                        Screen.RECENT -> MiuixRecent(state, contentPad, recentScrollBehavior, onOpen = { state.openPlayer(it) })
                                        else -> MiuixSettings(state, contentPad, settingsScrollBehavior, backdrop, onOpenTheme = { navigateSubpage(Screen.THEME) })
                                    }
                                }
                            }
                        }
                        if (shellActive) {
                        if (state.miniStreamer != null && state.allowPip) {
                            MiuixPlayerStyle { MiniPlayerWindow(state, onOpen = { state.openPlayer(state.miniStreamer!!) }) }
                        }
                    if (state.showSyncSheet) {
                        LanSyncSheet(
                            state = state,
                            backdrop = backdrop,
                            onDismissRequest = { state.showSyncSheet = false },
                        )
                    }
                    if (state.showCreditsSheet) {
                        CreditsSheet(
                            state = state,
                            backdrop = backdrop,
                            onDismissRequest = { state.showCreditsSheet = false },
                        )
                    }
                    if (state.showDouyuLoginSheet) {
                        DouyuLoginSheet(
                            state = state,
                            backdrop = backdrop,
                            onDismissRequest = { state.showDouyuLoginSheet = false },
                            onLoggedIn = {
                                state.douyuLoginNonce += 1
                                state.showDouyuLoginSheet = false
                            },
                        )
                    }
                    if (state.showBiliLoginSheet) {
                        BilibiliWebLoginSheet(
                            state = state,
                            backdrop = backdrop,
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
                    if (forced == null) {
                        // Outside the layerBackdrop capture above, like the
                        // top-bar search button and the dock all-platforms
                        // button: a glass consumer inside its own capture
                        // gets its sampling skipped and renders solid.
                        // Liquid is only this style's floating-dock option;
                        // the button is the same Miuix glass button either
                        // way and samples the same page backdrop.
                        MiuixPlatformBackToTop(
                            visible = platformBackToTop.value.first,
                            onClick = platformBackToTop.value.second,
                            backdrop = backdrop,
                            innerPadding = innerPadding,
                            pageOffset = { pagerState.getOffsetDistanceInPages(tabScreens.indexOf(Screen.PLATFORM)) },
                        )
                    }
                  }
                }
                // Morph menu last in the full-page Box, pinned to the
                // all-platforms button: it grows upward from the button
                // (no room below at the screen bottom) while the dock
                // itself never moves. Always composed (show=false while
                // closed) so the opening morph transition can run; the
                // popup draws nothing and takes no touches while closed.
                if (forced == null) {
                    if (state.dockPref == DockPref.FLOATING) {
                        // Liquid: hand-written Kyant morph panel. The
                        // button, the growing glass and the expanded
                        // panel all sample the dock's own Kyant backdrop
                        // with the dock's glass parameters, instead of
                        // handing over to Miuix GlassTransformPopup
                        // (which can only sample the Miuix LayerBackdrop).
                        LiquidPlatformMorphPanel(
                            show = showPlatformPopup,
                            boundsProgress = liquidMorphBounds,
                            centerProgress = liquidMorphCenter,
                            buttonBounds = liquidButtonBounds,
                            backdrop = kyantBackdrop,
                            current = state.platform,
                            onDismissRequest = { showPlatformPopup = false },
                            onSelect = { p ->
                                showPlatformPopup = false
                                state.platform = p
                                onNavigate(Screen.PLATFORM)
                            },
                            onCloseRebound = { boundsValue, boundsVelocity, centerValue, centerVelocity, scaleX, scaleY, offsetX, offsetY ->
                                liquidReboundScaleX = scaleX
                                liquidReboundScaleY = scaleY
                                liquidReboundOffsetX = offsetX
                                liquidReboundOffsetY = offsetY
                                if ((boundsValue < 0f || boundsVelocity < 0f) && (scaleX > 0f || scaleY > 0f)) {
                                    liquidScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                        liquidReboundBounds.snapTo(boundsValue)
                                        liquidReboundBounds.animateTo(
                                            0f,
                                            GlassMotion.transformBounds(false),
                                            initialVelocity = boundsVelocity,
                                        )
                                    }
                                }
                                if ((centerValue < 0f || centerVelocity < 0f) && (offsetX != 0f || offsetY != 0f)) {
                                    liquidScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                        liquidReboundCenter.snapTo(centerValue)
                                        liquidReboundCenter.animateTo(
                                            0f,
                                            GlassMotion.transformCenter(false),
                                            initialVelocity = centerVelocity,
                                        )
                                    }
                                }
                            },
                            onCancelRebound = {
                                liquidScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                    liquidReboundBounds.snapTo(0f)
                                }
                                liquidScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                    liquidReboundCenter.snapTo(0f)
                                }
                            },
                        )
                    } else {
                        GlassTransformPopup(
                            show = showPlatformPopup,
                            onDismissRequest = { showPlatformPopup = false },
                            anchor = platformAnchor,
                            backdrop = backdrop,
                            // Bottom and end edges exactly on the
                            // button's: placeGlassPopup already wants
                            // that, but the default 12dp safe margin
                            // clamps the panel up/left of the button
                            // (the dock sits closer than 12dp to the
                            // safe-area bottom). Zero margin leaves
                            // only the safe-area clamp itself.
                            sizing = GlassPopupSizing(safeMargin = 0.dp),
                            anchorContent = {
                                // Button-only morph: the popup panel
                                // starts at the all-platforms button's
                                // glass bounds; only its glyph is redrawn.
                                Icon(
                                    allPlatformsSymbolIcon(),
                                    contentDescription = "全部平台",
                                    tint = miuixColors().onBackground,
                                    modifier = Modifier.size(GlassNavigationBarDefaults.IconSize),
                                )
                            },
                        ) {
                            Platform.entries.forEach { p ->
                                GlassPopupItem(text = p.title, selected = state.platform == p, onClick = {
                                    showPlatformPopup = false
                                    state.platform = p
                                    onNavigate(Screen.PLATFORM)
                                })
                            }
                        }
                    }
                    // Pinned-picker morph popup, anchored to the home
                    // add button. Default GlassPopupSizing (official
                    // spec): width 200-288dp, height follows content up
                    // to 416dp, 12dp safe margin, 24dp panel corner.
                    // Always composed with show=false while closed so
                    // the opening morph plays and the close shrink-back
                    // runs; while closed it draws nothing and takes no
                    // touches. Placed after the Scaffold, so it grows
                    // over the top bar and dock instead of being covered
                    // by them, and placement clamps it inside the window
                    // safe area against the add button's bounds.
                    // Scrollbar deviation (user decision): the popup's
                    // built-in scroll hardcodes a resident scrollbar
                    // (isFadeEnabled=false, no parameter), so the list
                    // scrolls in its own capped column below a fixed
                    // title row instead. Total content then never
                    // exceeds the 416dp panel (400dp cap + 8dp vertical
                    // content padding each side), the built-in scroll
                    // never engages and its resident bar never draws,
                    // and the list's own verticalScrollBar keeps the
                    // default fade: shown while scrolling, gone about
                    // a second after stopping.
                    GlassTransformPopup(
                        show = state.showPicker,
                        onDismissRequest = { state.showPicker = false },
                        anchor = pickerAnchor,
                        backdrop = backdrop,
                        anchorContent = {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Add.toImageVector(),
                                contentDescription = "添加置顶",
                                tint = miuixColors().onSurfaceVariantSummary,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                    ) {
                        // 400dp cap + the popup's 8dp vertical content
                        // padding top and bottom = the 416dp panel max,
                        // so the popup's own scroll (and its resident
                        // scrollbar) never engages; see above. The
                        // title row stays fixed and only the list below
                        // it scrolls, in a shorter window the weighted
                        // list shrinks to whatever height is left.
                        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "选择置顶主播",
                                    style = MiuixTheme.textStyles.body1,
                                    color = miuixColors().onBackground,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(text = "完成", onClick = {
                                    state.setPinnedOrder(pendingPins)
                                    state.showPicker = false
                                })
                            }
                            // Back to the top on open; resetting on
                            // close instead would snap the list while
                            // the shrink-back morph is still playing.
                            val pickerScrollState = remember { ScrollState(0) }
                            LaunchedEffect(state.showPicker) {
                                if (state.showPicker) pickerScrollState.scrollTo(0)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScrollBar(pickerScrollState)
                                    .verticalScroll(pickerScrollState),
                            ) {
                                val followed = state.rooms.filter { it.key in state.followed }
                                if (followed.isEmpty()) {
                                    Text("还没有关注的主播", style = MiuixTheme.textStyles.body2, color = miuixColors().onSurfaceVariantSummary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                                }
                                followed.forEach { streamer ->
                                    val on = streamer.key in pendingPins
                                    // Official popup row, all defaults:
                                    // 44dp min height, 20/10dp padding,
                                    // body1 title, body2 summary, built-in
                                    // 16dp tick and press inset. Its only
                                    // leading slot is an ImageVector icon,
                                    // which cannot hold the avatar image,
                                    // so the 40dp avatar overlays the row's
                                    // leading edge and the row is inset by
                                    // avatar + icon gap (40 + 8dp) to keep
                                    // the text clear of it. Clicking only
                                    // toggles the staged selection: the
                                    // item has no auto-dismiss, 完成 saves
                                    // and closes, outside tap / back
                                    // closes without saving.
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        GlassPopupItem(
                                            text = streamer.name,
                                            summary = "${streamer.platform.title} · ${if (streamer.isLive) "直播中" else "未开播"}",
                                            selected = on,
                                            onClick = { pendingPins = if (on) pendingPins - streamer.key else pendingPins + streamer.key },
                                            modifier = Modifier.padding(start = 48.dp),
                                        )
                                        // Real avatar (gradient only as its
                                        // fallback), same RemoteImage the
                                        // cards use.
                                        RemoteImage(
                                            streamer.avatar,
                                            streamer.key,
                                            streamer.name,
                                            Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(start = 20.dp)
                                                .size(40.dp)
                                                .clip(CircleShape),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // Platform category morph popup, anchored to the
                    // grid button beside the category tabs. Default
                    // GlassPopupSizing (official spec): width
                    // 200-288dp, height follows content up to 416dp,
                    // 12dp safe margin, 24dp panel corner. Always
                    // composed with show=false while closed so the
                    // opening morph plays and the close shrink-back
                    // runs. Content is the current group's categories
                    // only (the group and sub levels stay as tab rows
                    // on the page, as before); picking one closes and
                    // switches, like the all-platforms menu. Scrollbar
                    // deviation (user decision, same as the pinned
                    // picker): the list scrolls in its own capped
                    // column below a fixed title instead of the
                    // popup's built-in scroll, so its scrollbar keeps
                    // the default fade instead of the official
                    // resident bar.
                    GlassTransformPopup(
                        show = state.showCateSheet,
                        onDismissRequest = { state.showCateSheet = false },
                        anchor = cateAnchor,
                        backdrop = backdrop,
                        anchorContent = {
                            Icon(
                                MiuixIcons.Symbol.GridView.toImageVector(),
                                contentDescription = "全部类型",
                                tint = miuixColors().onBackground,
                                modifier = Modifier.size(28.dp),
                            )
                        },
                    ) {
                        val platform = state.platform
                        val groups = state.remoteCategories.ifEmpty { DemoData.tree[platform].orEmpty() }
                        val sel = state.catSel[platform] ?: CatSel()
                        val group = groups.getOrElse(sel.group) { groups.firstOrNull() }
                        val cateScrollState = remember { ScrollState(0) }
                        LaunchedEffect(state.showCateSheet) {
                            if (state.showCateSheet) cateScrollState.scrollTo(0)
                        }
                        if (group != null) {
                            // 400dp cap + the popup's 8dp vertical
                            // content padding top and bottom = the
                            // 416dp panel max, so the popup's own
                            // scroll (and its resident scrollbar) never
                            // engages; the title stays fixed and only
                            // the list below it scrolls, with the
                            // default fading scrollbar.
                            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                                Text(
                                    "${group.name} · 全部分类",
                                    style = MiuixTheme.textStyles.body1,
                                    color = miuixColors().onBackground,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                        .verticalScrollBar(cateScrollState)
                                        .verticalScroll(cateScrollState),
                                ) {
                                    group.cates.forEachIndexed { idx, c ->
                                        GlassPopupItem(
                                            text = c.name,
                                            selected = idx == cateIdx(sel.cate, group),
                                            onClick = {
                                                state.catSel = state.catSel + (platform to CatSel(
                                                    groups.indexOfFirst { it.id == group.id }.coerceAtLeast(0), idx, null
                                                ))
                                                state.showCateSheet = false
                                            },
                                        )
                                    }
                                }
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
            effects = NavDisplayEffects(
                cornerClipRadius = rememberNavSystemCornerRadius(),
                // Revealed previous page sits on the theme surface, never on
                // transparent/black, while the top page slides away.
                backdropColor = surface,
            ),
            // handleBack moves state.screen and pops the stack in the same
            // call, as NavDisplay's commit path requires.
            onBack = handleBack,
        ) {
            entry<DtvRoute.Main>(swipeDismiss = NavSwipeDirection.None) { Shell(null) }
            entry<DtvRoute.Search>(swipeDismiss = swipeDismiss) { Shell(Screen.SEARCH) }
            entry<DtvRoute.Theme>(swipeDismiss = swipeDismiss) { Shell(Screen.THEME) }
        }
    }
}

@Composable
private fun MiuixTopBar(
    state: AppState,
    screenOverride: Screen? = null,
    scrollBehavior: ScrollBehavior,
    backdrop: LayerBackdrop?,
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
    GlassTopAppBar(
        contentModifier = Modifier.miuixPageTopBarInsets(),
        defaultWindowInsetsPadding = false,
        expandable = true,
        backdrop = backdrop,
        progressiveBlur = true,
        title = title,
        scrollBehavior = scrollBehavior,
        navigationIcon = {
            if (showBack) {
                // onBack (from the shell) ignores taps on the exiting entry
                // mid-transition and pops the NavDisplay stack synchronously.
                GlassIconButton(onClick = onBack) {
                    if (screen == Screen.THEME) {
                        // KernelSU subpage back: ChevronBackward 28dp in a glass round button
                        Icon(
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            contentDescription = "返回",
                            tint = miuixColors().onBackground,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Back.toImageVector(),
                            contentDescription = "返回",
                            tint = miuixColors().onBackground,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        },
        actions = {
            if (screen == Screen.PLATFORM) {
                GlassIconButton(onClick = onSearch) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                        contentDescription = "搜索",
                        tint = miuixColors().onBackground,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        },
    )
}

@Composable
private fun MiuixDock(
    state: AppState,
    tabs: List<DockTab>,
    selected: Int,
    onNavigate: (Screen) -> Unit,
    onAllPlatforms: () -> Unit,
    platformAnchor: GlassPopupAnchor,
    pageBackdrop: LayerBackdrop,
    kyantBackdrop: com.kyant.backdrop.Backdrop,
    onLiquidButtonBounds: (Rect) -> Unit = {},
    liquidButtonHidden: () -> Boolean = { false },
    liquidButtonRebound: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {},
) {
    if (state.dockPref == DockPref.FLOATING) {
        // the app's original Liquid Glass dock (LiquidBottomTabs + round all-platforms button)
        Box(Modifier.fillMaxWidth().navigationBarsPadding()) {
            FloatingDock(
                backdrop = kyantBackdrop,
                state = state,
                selectedIndex = selected,
                onNavigate = onNavigate,
                onAllPlatforms = onAllPlatforms,
                onButtonBounds = onLiquidButtonBounds,
                buttonHidden = liquidButtonHidden,
                buttonRebound = liquidButtonRebound,
            )
        }
        return
    }
    // default Miuix dock: KernelSU's GlassNavigationBar (glass capsule that floats at the bottom)
    val icons = dockSymbolIcons()
    // No outer bottom padding: GlassNavigationBar applies its own floating
    // bottom margin (defaultWindowInsetsPadding); adding 8dp double-counted it.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        GlassNavigationBar(
            items = tabs.mapIndexed { i, tab ->
                GlassNavigationItem(icon = icons[i], label = tab.label, contentDescription = tab.label)
            },
            selectedIndex = selected,
            onSelect = { idx -> tabs.getOrNull(idx)?.let { onNavigate(it.screen) } },
            backdrop = if (state.miuixBlur) pageBackdrop else null,
            // Fixed at the component's own default height. The all-platforms
            // circle uses that same height as its diameter, so it is exactly
            // as tall as the dock capsule beside it.
            // height omitted: GlassNavigationBarDefaults.Height (54dp) is the
            // component default minimum; captions must not wrap taller.
            modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 400.dp),
            trailingAction = {
                GlassIconButton(
                    onClick = onAllPlatforms,
                    backdrop = if (state.miuixBlur) pageBackdrop else null,
                    size = GlassNavigationBarDefaults.Height,
                    modifier = Modifier.glassPopupAnchor(platformAnchor, cornerRadius = GlassNavigationBarDefaults.Height / 2),
                ) {
                    Icon(
                        imageVector = allPlatformsSymbolIcon(),
                        contentDescription = "全部平台",
                        tint = miuixColors().onBackground,
                        modifier = Modifier.size(GlassNavigationBarDefaults.IconSize)
                            .glassPopupAnchorContent(platformAnchor),
                    )
                }
            },
        )
    }
}

/**
 * Liquid all-platforms morph panel, hand-written so the whole morph stays
 * on the Liquid dock's own glass: the resting 64dp button, the growing
 * surface and the expanded panel all sample the same Kyant [backdrop]
 * instance with the dock capsule's parameters (vibrancy + blur 8dp
 * + lens 24/24 -- the same drawBackdrop call the capsule and the
 * button make; the official popup shadow/edge stroke fade in over
 * it with morph progress), except solidity: like the
 * Miuix popup, which is more solid than the Miuix bar (popup material
 * tint alpha 0.72 vs the bar's 0.6 in miuix-glass 0.9.5-rc06), the
 * container alpha springs 0.4 (resting button, identical to the dock)
 * -> 0.72 (expanded panel) with morph progress and back on collapse,
 * so the panel reads clearly more solid than the dock glass while the
 * resting handoff stays seamless. Miuix
 * GlassTransformPopup cannot do this: it only accepts the Miuix
 * LayerBackdrop, so the panel used to switch glass engines mid-morph.
 * The default Miuix dock still uses GlassTransformPopup; this panel is
 * Liquid-only.
 *
 * Animation and final placement mirror GlassTransformPopup in
 * miuix-glass 0.9.5-rc06 (GlassMotion / placeGlassPopup /
 * GlassPopupSurface), so the Liquid morph moves and lands exactly
 * like the Miuix dock's:
 * - Size and centre run on separate springs: bounds damping 0.8,
 *   response 0.4s opening / 0.28s closing; centre damping 0.8,
 *   response 0.25s opening / 0.4s closing (the panel arrives before
 *   it finishes growing, and leaves the other way round). Neither
 *   fraction is clamped, so the spring overshoot past the panel and
 *   the undershoot past the button both show, as upstream.
 * - The button glyph and the panel rows cross-dissolve on 80ms
 *   linear ramps staggered by 50ms (glyph first opening, rows first
 *   closing), each blurring up to 50px as it dissolves. The rows are
 *   laid out at the final panel size and scaled by
 *   currentWidth / panelWidth from the panel's top-start corner; the
 *   glyph travels with the centre spring and scales by
 *   currentWidth / buttonWidth around its own centre.
 * - Corner radius interpolates on the bounds fraction from the
 *   button's half-height (32dp circle) to the 24dp panel corner;
 *   RoundedCornerShape is used because lens() only supports
 *   RoundedRectangularShape/CornerBasedShape.
 * - Placement is placeGlassPopup with the default gap of 0 and
 *   Alignment.End: the panel's end edge aligns with the button's end
 *   edge, clamped inside the window safe area (system bars union
 *   display cutout, intersected with this host) with the 12dp safe
 *   margin. Vertically it opens downward from the button's top when
 *   the panel fits below (or below is the roomier side), otherwise
 *   upward with its bottom edge on the button's bottom edge -- the
 *   dock case, so the expanded panel covers the button's place
 *   instead of floating above it. Panel width is the 200dp
 *   GlassPopup minimum (the four short platform rows never reach it
 *   intrinsically), height follows content (8dp vertical padding +
 *   44dp rows) capped by the 416dp maximum and the safe area minus
 *   twice the safe margin, scrolling past that.
 * - No scrim colour: upstream only dims for a stacked secondary
 *   menu, so the dismiss layer here stays transparent.
 *
 * The panel lives outside the Scaffold content capture that feeds
 * [backdrop], so it never samples itself; page content scrolling under
 * it keeps updating the sampled layer. While closed (both springs
 * settled at 0) it draws nothing and intercepts no touches; while
 * open a transparent scrim covers the page and the dock, so tapping
 * the dock closes the panel instead of switching tabs and the dock
 * stays visible.
 */
@Composable
private fun LiquidPlatformMorphPanel(
    show: Boolean,
    boundsProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    centerProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    buttonBounds: Rect?,
    backdrop: com.kyant.backdrop.Backdrop,
    current: Platform,
    onDismissRequest: () -> Unit,
    onSelect: (Platform) -> Unit,
    onCloseRebound: (
        boundsValue: Float,
        boundsVelocity: Float,
        centerValue: Float,
        centerVelocity: Float,
        scaleXFactor: Float,
        scaleYFactor: Float,
        offsetX: Float,
        offsetY: Float,
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onCancelRebound: () -> Unit = {},
) {
    // Glyph / row dissolve fractions, internal: only the bounds and
    // centre springs are hoisted, because the dock button must stay
    // hidden until both have settled back onto it.
    val iconMaterial = remember { Animatable(0f) }
    val contentMaterial = remember { Animatable(0f) }
    // Predictive-back fraction, upstream rememberGlassPopupBackProgress:
    // every morph fraction is scaled by (1 - backProgress) while the
    // gesture runs, retained through the exit on completion, and
    // sprung back to 0 on cancellation.
    val backProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // Start the four animations in the same frame show flips, like
    // upstream updateTransition, instead of a LaunchedEffect frame
    // later; explicit initialVelocity carries momentum across a
    // mid-flight reversal exactly as the transition springs do.
    var lastShow by remember { mutableStateOf(show) }
    SideEffect {
        if (lastShow != show) {
            lastShow = show
            if (show) {
                onCancelRebound()
                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    backProgress.snapTo(0f)
                }
            }
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                boundsProgress.animateTo(
                    if (show) 1f else 0f,
                    GlassMotion.transformBounds(show),
                    initialVelocity = boundsProgress.velocity,
                )
            }
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                centerProgress.animateTo(
                    if (show) 1f else 0f,
                    GlassMotion.transformCenter(show),
                    initialVelocity = centerProgress.velocity,
                )
            }
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                iconMaterial.animateTo(if (show) 1f else 0f, GlassMotion.transformIconMaterial(show))
            }
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                contentMaterial.animateTo(if (show) 1f else 0f, GlassMotion.transformContentMaterial(show))
            }
        }
    }
    androidx.activity.compose.PredictiveBackHandler(enabled = show) { progress ->
        try {
            progress.collect { event ->
                backProgress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            onDismissRequest()
        } catch (e: kotlinx.coroutines.CancellationException) {
            scope.launch {
                backProgress.animateTo(0f, GlassMotion.transformBounds(true))
            }
            throw e
        }
    }
    // Travel geometry of the last laid-out frame, for the close
    // rebound handoff (upstream TransformTravel).
    val travel = remember {
        object {
            var endCenterX = 0f
            var endCenterY = 0f
            var endWidth = 0f
            var endHeight = 0f
            var btnCenterX = 0f
            var btnCenterY = 0f
            var btnWidth = 0f
            var btnHeight = 0f
        }
    }
    var wasActive by remember { mutableStateOf(false) }
    // Progress is read only in layout/draw/layer lambdas below, never in
    // composition (the official GlassTransformPopup discipline): reading
    // the springs here recomposed the whole panel -- rows, scrollbar,
    // scrim -- and rebuilt the Kyant backdrop element (new shape/effects
    // lambdas -> render-effect chain rebuilt) on every animation frame,
    // which is what made the Liquid morph visibly less fluid than the
    // Miuix popup. Only these two booleans cross into composition, so
    // the panel recomposes when it mounts/unmounts, not per frame.
    val active by remember(show, boundsProgress, centerProgress, backProgress) {
        derivedStateOf {
            val back = backProgress.value.coerceIn(0f, 1f)
            show || boundsProgress.value * (1f - back) > 0.0015f ||
                centerProgress.value * (1f - back) > 0.0015f
        }
    }
    val iconVisible by remember(iconMaterial, backProgress) {
        derivedStateOf {
            iconMaterial.value * (1f - backProgress.value.coerceIn(0f, 1f)) < 0.999f
        }
    }
    val panelScrollState = rememberScrollState()
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned {
                val bounds = it.boundsInWindow()
                if (rootBounds != bounds) rootBounds = bounds
            },
    ) {
        val button = buttonBounds ?: return@Box
        val root = rootBounds
        val density = LocalDensity.current
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        val containerSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
        // Button rect in this overlay's coordinates. The overlay is the
        // full-page Box, so before its first layout the window coords are
        // already (nearly) local; the measured root corrects any offset
        // from the NavDisplay transition transform.
        val originX = root?.left ?: 0f
        val originY = root?.top ?: 0f
        val btnLeft = button.left - originX
        val btnRight = button.right - originX
        val btnTop = button.top - originY
        val btnBottom = button.bottom - originY
        val btnWidth = btnRight - btnLeft
        val btnHeight = btnBottom - btnTop

        // Placement bounds, upstream GlassPopupSurface: the window safe
        // area (system bars union display cutout) intersected with the
        // popup host, here in overlay coordinates.
        val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val safeLeft = safeInsets.getLeft(density, layoutDirection).coerceIn(0, containerSize.width)
        val safeTop = safeInsets.getTop(density).coerceIn(0, containerSize.height)
        val safeRight = (containerSize.width - safeInsets.getRight(density, layoutDirection))
            .coerceIn(safeLeft, containerSize.width)
        val safeBottom = (containerSize.height - safeInsets.getBottom(density))
            .coerceIn(safeTop, containerSize.height)
        val placementLeft = maxOf(safeLeft.toFloat(), originX) - originX
        val placementTop = maxOf(safeTop.toFloat(), originY) - originY
        val placementRight = minOf(
            safeRight.toFloat(),
            root?.right ?: containerSize.width.toFloat(),
        ).coerceAtLeast(placementLeft + originX) - originX
        val placementBottom = minOf(
            safeBottom.toFloat(),
            root?.bottom ?: containerSize.height.toFloat(),
        ).coerceAtLeast(placementTop + originY) - originY

        val safeMarginPx = with(density) { GlassPopupDefaults.SafeMargin.toPx() }
        // Upstream sizing: width is the content intrinsic clamped to
        // 200-288dp and to the placement width minus twice the safe
        // margin; the four short rows stay under the minimum, so the
        // width is the minimum unless the window itself is narrower.
        // Height follows content, capped by the 416dp maximum and the
        // placement height minus twice the safe margin.
        // Intrinsic size, upstream measured from the rows: short titles
        // stay at the 200dp minimum, but large font scale widens/tallens
        // the panel instead of clipping (body1 16sp, tick + gaps 64dp).
        val fontScale = density.fontScale
        val intrinsicWidthDp = (Platform.entries.maxOf { it.title.length } * 16f * fontScale + 64f)
            .coerceIn(GlassPopupDefaults.MinWidth.value, GlassPopupDefaults.MaxWidth.value).dp
        val panelWidthPx = minOf(
            with(density) { intrinsicWidthDp.toPx() },
            (placementRight - placementLeft - safeMarginPx * 2f).coerceAtLeast(0f),
        )
        val rowHeightDp = maxOf(
            GlassPopupDefaults.ItemMinHeight,
            (GlassPopupDefaults.ItemPaddingVertical * 2) + (24f * fontScale).dp,
        )
        val desiredHeightDp = GlassPopupDefaults.ContentPaddingVertical * 2 +
            rowHeightDp * Platform.entries.size
        val panelHeightPx = minOf(
            with(density) { desiredHeightDp.toPx() },
            with(density) { GlassPopupDefaults.MaxHeight.toPx() },
            (placementBottom - placementTop - safeMarginPx * 2f).coerceAtLeast(0f),
        )
        val panelWidthDp = with(density) { panelWidthPx.toDp() }
        val panelHeightDp = with(density) { panelHeightPx.toDp() }

        // placeGlassPopup with gap 0 and Alignment.End, safe margin
        // zero like the Miuix dock's popup: the panel's bottom and
        // end edges land exactly on the button's, clamped only by
        // the placement (safe-area) bounds themselves.
        val alignedLeft = if (layoutDirection == LayoutDirection.Ltr) btnRight - panelWidthPx else btnLeft
        val panelLeft = alignedLeft.coerceIn(
            placementLeft,
            maxOf(placementLeft, placementRight - panelWidthPx),
        )
        val panelRight = panelLeft + panelWidthPx
        val minTop = minOf(placementTop, btnTop).coerceAtLeast(placementTop)
        val below = placementBottom - btnTop
        val above = btnBottom - minTop
        val alignTop = panelHeightPx <= below || below >= above
        val wantedTop = if (alignTop) btnTop else btnBottom - panelHeightPx
        val panelTop = wantedTop.coerceIn(
            minTop,
            maxOf(minTop, placementBottom - panelHeightPx),
        )
        val panelBottom = panelTop + panelHeightPx
        travel.endCenterX = (panelLeft + panelRight) / 2f
        travel.endCenterY = (panelTop + panelBottom) / 2f
        travel.endWidth = panelWidthPx
        travel.endHeight = panelHeightPx
        travel.btnCenterX = (btnLeft + btnRight) / 2f
        travel.btnCenterY = (btnTop + btnBottom) / 2f
        travel.btnWidth = btnWidth
        travel.btnHeight = btnHeight
        // Upstream active: show, or either spring above the visibility
        // threshold (derived above). Below it the panel unmounts and
        // the button carries the rebound; the scrim goes with the panel.
        SideEffect {
            if (active) {
                wasActive = true
            } else if (wasActive) {
                wasActive = false
                val back = backProgress.value.coerceIn(0f, 1f)
                val bounds = boundsProgress.value * (1f - back)
                val center = centerProgress.value * (1f - back)
                val momentum = kotlin.math.sqrt(1f - back)
                onCloseRebound(
                    bounds,
                    boundsProgress.velocity * momentum,
                    center,
                    centerProgress.velocity * momentum,
                    if (travel.btnWidth > 0f && travel.endWidth > travel.btnWidth) {
                        travel.endWidth / travel.btnWidth - 1f
                    } else {
                        0f
                    },
                    if (travel.btnHeight > 0f && travel.endHeight > travel.btnHeight) {
                        travel.endHeight / travel.btnHeight - 1f
                    } else {
                        0f
                    },
                    if (travel.btnWidth > 0f) travel.endCenterX - travel.btnCenterX else 0f,
                    if (travel.btnHeight > 0f) travel.endCenterY - travel.btnCenterY else 0f,
                )
                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    backProgress.snapTo(0f)
                }
            }
        }
        if (!active) return@Box

        // transformFrame geometry (size on the bounds spring, centre
        // on the centre spring, neither fraction clamped) is computed
        // inside the layout/layer/draw lambdas below from these static
        // endpoints, so a spring frame only relayouts/redraws the
        // panel surface instead of recomposing it.
        val startRadiusDp = with(density) { btnHeight.toDp().value } / 2f
        val darkTheme = isSystemInDarkTheme()
        // Stable drawBackdrop lambdas: DrawBackdropElement compares
        // them by reference, so fresh lambdas per recomposition made
        // Kyant rebuild the vibrancy+blur+lens render-effect chain
        // every frame. These read the springs at draw time instead.
        val panelShape = remember(startRadiusDp, boundsProgress, backProgress) {
            {
                val back = backProgress.value.coerceIn(0f, 1f)
                val bounds = boundsProgress.value * (1f - back)
                RoundedCornerShape(
                    (startRadiusDp +
                        (GlassPopupDefaults.CornerRadius.value - startRadiusDp) * bounds)
                        .coerceAtLeast(0f).dp,
                )
            }
        }
        val panelEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember {
            {
                vibrancy()
                blur(8.dp.toPx())
                lens(24.dp.toPx(), 24.dp.toPx())
            }
        }
        // Same light/dark decision and container colour as the dock
        // capsule and the resting button (system theme). Solidity is
        // the one deliberate difference: alpha springs 0.4 -> 0.72
        // with morph progress (Miuix popup material tint alpha vs its
        // bar's 0.6), so the expanded panel is more solid than the
        // dock glass; at progress 0 it matches the button exactly.
        val panelSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
            remember(darkTheme, boundsProgress, backProgress) {
                {
                    val back = backProgress.value.coerceIn(0f, 1f)
                    val bounds = boundsProgress.value * (1f - back)
                    val containerAlpha = 0.4f + (0.72f - 0.4f) * bounds.coerceIn(0f, 1f)
                    drawRect(
                        if (!darkTheme) {
                            Color(0xFFFAFAFA).copy(containerAlpha)
                        } else {
                            Color(0xFF121212).copy(containerAlpha)
                        },
                    )
                }
            }

        // Transparent dismiss scrim above page and dock, upstream
        // gesture: consume the down, dismiss on the matching up
        // (system cancellation is a consumed up and does not dismiss).
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val released = change.changedToUp()
                        change.consume()
                        if (!change.pressed) {
                            if (released) onDismissRequest()
                            break
                        }
                    }
                }
            },
        )
        Box(
            modifier = Modifier
                // Fractional translation, not rounded offset: upstream
                // places the panel at rounded bounds but compensates the
                // foreground by the fractional remainder, so motion has
                // no 1px stepping. Translating the whole panel by the
                // exact float is the same net geometry. Computed in the
                // layer block from the springs (draw phase).
                .graphicsLayer {
                    val back = backProgress.value.coerceIn(0f, 1f)
                    val bounds = boundsProgress.value * (1f - back)
                    val center = centerProgress.value * (1f - back)
                    val widthPx = btnWidth + (panelWidthPx - btnWidth) * bounds
                    val heightPx = btnHeight + (panelHeightPx - btnHeight) * bounds
                    val centerX = (btnLeft + btnRight) / 2f +
                        ((panelLeft + panelRight) / 2f - (btnLeft + btnRight) / 2f) * center
                    val centerY = (btnTop + btnBottom) / 2f +
                        ((panelTop + panelBottom) / 2f - (btnTop + btnBottom) / 2f) * center
                    translationX = centerX - widthPx / 2f
                    translationY = centerY - heightPx / 2f
                }
                // Animated size in the measure pass (layout phase),
                // like upstream's frame lambda: only the panel surface
                // relayouts per frame; the rows keep their settled
                // final size and are scaled in their layer below.
                .layout { measurable, _ ->
                    val back = backProgress.value.coerceIn(0f, 1f)
                    val bounds = boundsProgress.value * (1f - back)
                    val widthPx = btnWidth + (panelWidthPx - btnWidth) * bounds
                    val heightPx = btnHeight + (panelHeightPx - btnHeight) * bounds
                    val placeable = measurable.measure(
                        Constraints.fixed(
                            widthPx.coerceAtLeast(0f).roundToInt(),
                            heightPx.coerceAtLeast(0f).roundToInt(),
                        ),
                    )
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
                // Official panel shadow (GlassShadows.Regular, black
                // 5%) fading in with morph progress; the resting Liquid
                // button has none, so progress 0 must stay shadowless.
                // Layer parameters instead of Modifier.shadow with an
                // animated elevation/shape from composition.
                .graphicsLayer {
                    val back = backProgress.value.coerceIn(0f, 1f)
                    val bounds = boundsProgress.value * (1f - back)
                    shadowElevation = (16f * bounds.coerceIn(0f, 1f)).dp.toPx()
                    shape = panelShape()
                    clip = false
                    ambientShadowColor = Color.Black.copy(alpha = 0.05f)
                    spotShadowColor = Color.Black.copy(alpha = 0.05f)
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = panelShape,
                    effects = panelEffects,
                    onDrawSurface = panelSurface,
                )
                .drawWithContent {
                    val back = backProgress.value.coerceIn(0f, 1f)
                    val bounds = boundsProgress.value * (1f - back)
                    val radiusPx = (startRadiusDp +
                        (GlassPopupDefaults.CornerRadius.value - startRadiusDp) * bounds)
                        .coerceAtLeast(0f).dp.toPx()
                    // Clip the rows to the animated silhouette in the
                    // draw pass (was Modifier.clip(shape) with a
                    // composition-phase shape).
                    val clip = Path().apply {
                        addRoundRect(
                            RoundRect(
                                0f,
                                0f,
                                size.width,
                                size.height,
                                CornerRadius(radiusPx, radiusPx),
                            ),
                        )
                    }
                    val contentScope = this
                    clipPath(clip) { with(contentScope) { drawContent() } }
                    // Official bloom edge stroke (Small light/dark),
                    // approximated as its base rim fading in with
                    // progress over the Liquid lens edge.
                    val strokeAlpha = 0.14f * bounds.coerceIn(0f, 1f)
                    if (strokeAlpha > 0.001f) {
                        val inset = 0.4.dp.toPx()
                        drawRoundRect(
                            color = Color.White.copy(alpha = strokeAlpha),
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2f, size.height - inset * 2f),
                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx()),
                        )
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            // Rows laid out at the final panel size from the panel's
            // top-start corner, scaled by currentWidth / panelWidth
            // and dissolved in on the content material ramp, exactly
            // the upstream contentLayer. Content padding is vertical
            // only upstream; the rows carry their own press inset.
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .requiredSize(panelWidthDp, panelHeightDp)
                    .graphicsLayer {
                        val back = backProgress.value.coerceIn(0f, 1f)
                        val bounds = boundsProgress.value * (1f - back)
                        val widthPx = btnWidth + (panelWidthPx - btnWidth) * bounds
                        val fraction = contentMaterial.value * (1f - back)
                        val scale = if (panelWidthPx > 0f) {
                            (widthPx / panelWidthPx).coerceAtLeast(0f)
                        } else {
                            1f
                        }
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        alpha = fraction
                        val blurPx = GlassMotion.TRANSFORM_BLUR_PX * (1f - fraction)
                        renderEffect = if (blurPx > 0.5f) {
                            androidx.compose.ui.graphics.BlurEffect(
                                blurPx,
                                blurPx,
                                androidx.compose.ui.graphics.TileMode.Decal,
                            )
                        } else {
                            null
                        }
                    }
                    .then(
                        // Official resident scrollbar when content
                        // exceeds the capped panel height.
                        Modifier.verticalScrollBar(
                            state = panelScrollState,
                            trackPadding = PaddingValues(vertical = 16.dp),
                            isFadeEnabled = false,
                            interactive = false,
                        ),
                    )
                    .verticalScroll(panelScrollState)
                    .padding(vertical = GlassPopupDefaults.ContentPaddingVertical),
            ) {
                Platform.entries.forEach { platform ->
                    GlassPopupItem(
                        text = platform.title,
                        selected = current == platform,
                        onClick = {
                            // Rows accept input while open, as upstream
                            // (interactive = show); a tap mid-morph
                            // still lands on the row it hits.
                            if (show) onSelect(platform)
                        },
                    )
                }
            }
        }
        // Button glyph dissolving out while travelling with the centre
        // spring and scaling with the growing width, the upstream
        // anchor-content copy.
        if (iconVisible) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer {
                        val back = backProgress.value.coerceIn(0f, 1f)
                        val bounds = boundsProgress.value * (1f - back)
                        val center = centerProgress.value * (1f - back)
                        val widthPx = btnWidth + (panelWidthPx - btnWidth) * bounds
                        val iconFraction = iconMaterial.value * (1f - back)
                        // Fractional placement like the panel: exact
                        // button centre plus centre-spring travel.
                        translationX = (btnLeft + btnRight) / 2f - 14.dp.toPx() +
                            ((panelLeft + panelRight) / 2f - (btnLeft + btnRight) / 2f) * center
                        translationY = (btnTop + btnBottom) / 2f - 14.dp.toPx() +
                            ((panelTop + panelBottom) / 2f - (btnTop + btnBottom) / 2f) * center
                        val growth = if (btnWidth > 0f) widthPx / btnWidth else 1f
                        scaleX = growth
                        scaleY = growth
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
                        alpha = 1f - iconFraction
                        val blurPx = GlassMotion.TRANSFORM_BLUR_PX * iconFraction
                        renderEffect = if (blurPx > 0.5f) {
                            androidx.compose.ui.graphics.BlurEffect(
                                blurPx,
                                blurPx,
                                androidx.compose.ui.graphics.TileMode.Decal,
                            )
                        } else {
                            null
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    allPlatformsSymbolIcon(),
                    contentDescription = "全部平台",
                    tint = miuixColors().primary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

// ---------------- shared cards ----------------

@Composable
fun MiuixCoverCard(s: Streamer, showPlatform: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = miuixColors()
    // Miuix card form: cover on top, title/name in their own info area
    // below it (card surface), not overlaid on the photo.
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (s.isLive) {
                        top.yukonga.miuix.kmp.basic.Badge()
                    }
                    if (s.viewer.isNotBlank() && s.viewer != "—") {
                        Text(formatViewerText(s.viewer), color = Color.White, style = MiuixTheme.textStyles.footnote2, maxLines = 1)
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(s.title, color = c.onSurface, style = MiuixTheme.textStyles.body2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RemoteImage(s.avatar, s.key, s.name, Modifier.size(18.dp).clip(CircleShape))
                    Text(if (s.special) "★ " + s.displayName else s.displayName, color = c.onSurfaceVariantSummary, style = MiuixTheme.textStyles.footnote1, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (showPlatform) {
                        Text(s.platform.title, color = c.primary, style = MiuixTheme.textStyles.footnote1, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
fun MiuixListRow(
    s: Streamer,
    followed: Boolean,
    showPlatform: Boolean = true,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = miuixColors()
    // Popularity capsule uses footnote2 at its spec size (no extra scaling
    // below the smallest type step).
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
        onClick = onOpen,
    ) {
      Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(width = 110.dp, height = 68.dp).clip(RoundedCornerShape(12.dp))) {
                RemoteImage(s.cover ?: s.avatar, s.key, s.name, Modifier.fillMaxSize())
                Row(
                    Modifier.align(Alignment.TopStart).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (s.isLive) top.yukonga.miuix.kmp.basic.Badge()
                    if (s.isLive && s.viewer.isNotBlank() && s.viewer != "—") {
                        Text(formatViewerText(s.viewer), color = Color.White, style = MiuixTheme.textStyles.footnote2, maxLines = 1)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(s.title, style = MiuixTheme.textStyles.body1, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (s.isLive) (if (s.special) "★ " + s.displayName else s.displayName) else "${s.displayName} · 未开播",
                        style = MiuixTheme.textStyles.body2,
                        color = c.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (showPlatform) {
                        Text(s.platform.title, color = c.primary, style = MiuixTheme.textStyles.body2, maxLines = 1, softWrap = false)
                    }
                }
            }
            FollowHeart(followed = followed, onToggle = onToggleFollow)
        }
      }
    }
}

// ---------------- Home ----------------

@Composable
fun MiuixHome(state: AppState, innerPadding: PaddingValues, scrollBehavior: ScrollBehavior, pickerAnchor: GlassPopupAnchor) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val followedRooms = state.rooms.filter { it.key in state.followed }
    val filtered = followedRooms.filter { s ->
        (state.homeFilter == null || s.platform == state.homeFilter) &&
            (state.homeStateFilter != 1 || s.isLive) &&
            (state.homeStateFilter != 2 || s.key in state.specialFollowed) &&
            (state.homeQuery.isBlank() ||
                s.name.contains(state.homeQuery.trim(), ignoreCase = true) ||
                s.displayName.contains(state.homeQuery.trim(), ignoreCase = true) ||
                s.title.contains(state.homeQuery.trim(), ignoreCase = true))
    }
    val sorted = filtered.sortedWith(
        compareByDescending<Streamer> { it.key in state.specialFollowed }
            .thenByDescending { it.isLive },
    )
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
                Text("还没有关注的主播", style = MiuixTheme.textStyles.headline1, color = miuixColors().onBackground)
                Text("去斗鱼、虎牙、抖音、B站或快手逛逛，点 ♡ 关注喜欢的主播", style = MiuixTheme.textStyles.body2, color = miuixColors().onSurfaceVariantSummary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        return
    }
    PullToRefresh(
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
        topAppBarScrollBehavior = scrollBehavior,
        refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新成功"),
        contentPadding = innerPadding,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).miuixList(scrollBehavior),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 6.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            overscrollEffect = null,
        ) {
            item(span = { GridItemSpan(2) }) {
                CategoryTabs(
                    tabs = listOf("全部") + Platform.entries.map { it.title },
                    selectedIndex = state.homeFilter?.let { Platform.entries.indexOf(it) + 1 } ?: 0,
                    onSelect = { idx -> state.homeFilter = if (idx == 0) null else Platform.entries[idx - 1] },
                )
            }
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryTabs(
                        tabs = listOf("全部", "直播中", "特别关注"),
                        selectedIndex = state.homeStateFilter,
                        onSelect = { state.homeStateFilter = it },
                    )
                    val homeQueryState = androidx.compose.foundation.text.input.rememberTextFieldState(state.homeQuery)
                    LaunchedEffect(homeQueryState.text) { state.homeQuery = homeQueryState.text.toString() }
                    top.yukonga.miuix.kmp.glass.GlassTextField(
                        state = homeQueryState,
                        label = "过滤关注（主播 / 备注 / 标题）",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallTitle("置顶主播")
                    MiuixPinnedRow(state, pinnedRooms, pickerAnchor, onOpen = { state.openPlayer(it) })
                }
            }
            if (live.isNotEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    SmallTitle("正在直播 · ${live.size}")
                }
                gridItems(live, key = { it.key }) { s ->
                    MiuixCoverCard(s, showPlatform = true, onClick = { state.openPlayer(s) })
                }
            }
            if (offline.isNotEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    SmallTitle("未开播 · ${offline.size}")
                }
                gridItems(offline, key = { it.key }) { s ->
                    MiuixCoverCard(s, showPlatform = true, onClick = { state.openPlayer(s) })
                }
            }
        }
    }
}

@Composable
private fun MiuixPinnedRow(state: AppState, pinnedRooms: List<Streamer>, pickerAnchor: GlassPopupAnchor, onOpen: (Streamer) -> Unit) {
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    // Slot pitch in px from dp (60dp column + 12dp spacing); a hard-coded px
    // step would change sensitivity with screen density.
    val slotPx = with(LocalDensity.current) { 72.dp.toPx() }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        itemsIndexed(pinnedRooms, key = { _, it -> it.key }) { itemIndex, st ->
            val dragging = draggingKey == st.key
            val dragIdx = state.pinned.indexOf(draggingKey)
            val slot = if (draggingKey != null) (dragX / slotPx).toInt() else 0
            val targetIdx = if (dragIdx >= 0) (dragIdx + slot).coerceIn(0, (pinnedRooms.size - 1).coerceAtLeast(0)) else -1
            val neighborShift = if (!dragging && dragIdx in 0 until pinnedRooms.size) {
                when {
                    dragIdx < targetIdx && itemIndex > dragIdx && itemIndex <= targetIdx -> -1f
                    dragIdx > targetIdx && itemIndex < dragIdx && itemIndex >= targetIdx -> 1f
                    else -> 0f
                }
            } else 0f
            val shiftPx by androidx.compose.animation.core.animateFloatAsState(neighborShift * slotPx, animationSpec = GlassMotion.default(), label = "pinShift")
            Column(
                modifier = Modifier.width(60.dp)
                    .offset { IntOffset(if (dragging) dragX.toInt() else shiftPx.toInt(), 0) }
                    .pointerInput(st.key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { draggingKey = st.key; dragX = 0f },
                            onDrag = { change: androidx.compose.ui.input.pointer.PointerInputChange, amount: androidx.compose.ui.geometry.Offset -> change.consume(); dragX += amount.x },
                            onDragEnd = {
                                val shift = (dragX / slotPx).toInt()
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
                            .background(miuixColors().surfaceVariant)
                            .padding(2.5.dp)
                            .clickable(role = Role.Button) { onOpen(st) },
                        contentAlignment = Alignment.Center,
                    ) {
                        RemoteImage(st.avatar, st.key, st.name, Modifier.fillMaxSize().clip(CircleShape))
                    }
                    if (st.isLive) {
                        top.yukonga.miuix.kmp.basic.Badge(
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }
                Text(st.name, style = MiuixTheme.textStyles.footnote1, color = miuixColors().onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Same morph wiring as the dock all-platforms button:
                // GlassIconButton + glassPopupAnchor on the button and
                // glassPopupAnchorContent on the glyph, so the whole
                // glass circle grows into the picker popup and shrinks
                // back on close. No backdrop: the button sits inside the
                // page layerBackdrop capture, where sampling is skipped
                // (same as the in-page category GlassIconButton); the
                // popup panel itself samples the page backdrop. Size
                // stays 58dp so the pinned row layout is unchanged.
                GlassIconButton(
                    onClick = { state.showPicker = true },
                    size = 58.dp,
                    modifier = Modifier.glassPopupAnchor(pickerAnchor, cornerRadius = 29.dp),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Add.toImageVector(),
                        contentDescription = "添加置顶",
                        tint = miuixColors().onSurfaceVariantSummary,
                        modifier = Modifier.size(24.dp).glassPopupAnchorContent(pickerAnchor),
                    )
                }
                Text("添加", style = MiuixTheme.textStyles.footnote1, color = miuixColors().onSurfaceVariantSummary)
            }
        }
    }
}

/**
 * Platform back-to-top glass button, hosted by the shell outside the page
 * layerBackdrop capture so it can sample the cards scrolling beneath it
 * (consumers inside the capture are skipped by LayerBackdrop). Same 44dp
 * GlassIconButton and 28dp up arrow as the top-bar search button, right
 * edge aligned with it, bottom edge 12dp above the dock slot top (both
 * the default GlassNavigationBar and the Liquid FloatingDock sit flush
 * with that slot top). [pageOffset] shifts it with the pager page so it
 * slides away with the platform page instead of floating over neighbours.
 * Blur off passes a null backdrop, exactly like the top bar and the dock
 * all-platforms button, so the button falls back to the solid fill.
 */
@Composable
private fun MiuixPlatformBackToTop(
    visible: Boolean,
    onClick: (() -> Unit)?,
    backdrop: LayerBackdrop?,
    innerPadding: PaddingValues,
    pageOffset: () -> Float,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible && onClick != null,
            modifier = Modifier.align(Alignment.BottomEnd)
                .offset { IntOffset((pageOffset() * constraints.maxWidth).roundToInt(), 0) }
                .windowInsetsPadding(miuixPageHorizontalInsets())
                .padding(end = 12.dp, bottom = innerPadding.calculateBottomPadding() + 12.dp),
            enter = scaleIn(animationSpec = GlassMotion.scaleIn(), initialScale = 0.6f) +
                fadeIn(animationSpec = GlassMotion.fadeIn()),
            exit = scaleOut(animationSpec = GlassMotion.scaleOut(), targetScale = 0.6f) +
                fadeOut(animationSpec = GlassMotion.fadeOut()),
        ) {
            GlassIconButton(
                onClick = { onClick?.invoke() },
                backdrop = backdrop,
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.ArrowDown.toImageVector(),
                    contentDescription = "回顶部",
                    tint = miuixColors().onBackground,
                    modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = 180f },
                )
            }
        }
    }
}

// ---------------- Platform ----------------

@Composable
fun MiuixPlatform(state: AppState, innerPadding: PaddingValues, scrollBehavior: ScrollBehavior, backToTopState: MutableState<Pair<Boolean, (() -> Unit)?>>, cateAnchor: GlassPopupAnchor, onOpen: (Streamer) -> Unit) {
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
        SideEffect { backToTopState.value = false to null }
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Text(if (state.remoteLoading) "加载分类中…" else state.remoteError ?: "暂无分类数据", style = MiuixTheme.textStyles.body2, color = miuixColors().onSurfaceVariantSummary)
        }
        return
    }
    val cate = group.cates.getOrNull(sel.cate) ?: group.cates.firstOrNull() ?: run {
        SideEffect { backToTopState.value = false to null }
        return
    }
    LaunchedEffect(platform, cate.id, state.remoteCategories.isNotEmpty()) {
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
    // restore the saved position once the grid has enough laid-out items; save on scroll stop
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
    // The button itself is rendered by the shell outside the page backdrop
    // capture (a consumer inside the capture cannot sample it); this page
    // only publishes whether it shows and what it does.
    val backToTopAction = remember(gridState, scope) {
        { scope.launch { gridState.scrollToItem(0) }; Unit }
    }
    SideEffect { backToTopState.value = showBackToTop to backToTopAction }
    androidx.compose.runtime.DisposableEffect(backToTopState, backToTopAction) {
        onDispose {
            if (backToTopState.value.second === backToTopAction) {
                backToTopState.value = false to null
            }
        }
    }
    PullToRefresh(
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
        topAppBarScrollBehavior = scrollBehavior,
        refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新成功"),
        contentPadding = innerPadding,
    ) {
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).miuixList(scrollBehavior),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 6.dp,
                    bottom = innerPadding.calculateBottomPadding() + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                overscrollEffect = null,
            ) {
                item(span = { GridItemSpan(2) }) {
                    CategoryTabs(
                        tabs = groups.map { it.name },
                        selectedIndex = groupIdx(sel.group, groups),
                        onSelect = { idx -> state.catSel = state.catSel + (platform to CatSel(idx, 0, null)) },
                    )
                }
                item(span = { GridItemSpan(2) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryTabs(
                            tabs = group.cates.map { it.name },
                            selectedIndex = cateIdx(sel.cate, group),
                            onSelect = { idx ->
                                state.catSel = state.catSel + (platform to CatSel(groupIdx(sel.group, groups), idx, null))
                            },
                            modifier = Modifier.weight(1f),
                        )
                        // Morph anchor, same wiring as the home add
                        // button: whole glass circle grows into the
                        // category popup and shrinks back on close. No
                        // backdrop: inside the page layerBackdrop
                        // capture sampling is skipped; the popup panel
                        // itself samples the page backdrop.
                        GlassIconButton(
                            onClick = { state.showCateSheet = true },
                            modifier = Modifier.glassPopupAnchor(cateAnchor, cornerRadius = 22.dp),
                        ) {
                            Icon(
                                MiuixIcons.Symbol.GridView.toImageVector(),
                                contentDescription = "全部类型",
                                tint = miuixColors().onBackground,
                                modifier = Modifier.size(28.dp).glassPopupAnchorContent(cateAnchor),
                            )
                        }
                    }
                }
                val douyuSubs = if (platform == Platform.DOUYU && state.remoteSubs.isNotEmpty()) listOf("全部") + state.remoteSubs.map { it.name } else emptyList()
                if (douyuSubs.isNotEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        CategoryTabs(
                            tabs = douyuSubs,
                            selectedIndex = (sel.sub ?: -1) + 1,
                            onSelect = { idx ->
                                state.catSel = state.catSel + (platform to CatSel(
                                    groupIdx(sel.group, groups), cateIdx(sel.cate, group), if (idx == 0) -1 else idx - 1
                                ))
                            },
                        )
                    }
                }
                gridItems(shown, key = { it.key }) { s -> MiuixCoverCard(s, showPlatform = false, onClick = { onOpen(s) }) }
                if (state.remoteCategories.isNotEmpty() || rooms.size > shown.size) {
                    item(span = { GridItemSpan(2) }) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            TextButton(text = if (state.remoteLoading) "加载中…" else "加载更多", onClick = {
                                if (!state.remoteLoading) {
                                    scope.launch {
                                        val subCat = if (platform == Platform.DOUYU) {
                                            sel.sub?.let { idx -> state.remoteSubs.getOrNull(idx)?.let { if (it.id == "c3:") null else it } }
                                        } else null
                                        state.loadCategoryRooms(platform, group, cate, subCat, reset = false, offset = state.remoteRooms.size, cacheKey = listKey)
                                    }
                                }
                            })
                        }
                    }
                } else if (shown.isNotEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text("已经到底啦 · 共 ${shown.size} 个", style = MiuixTheme.textStyles.footnote1, color = miuixColors().onSurfaceVariantSummary)
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Recent ----------------

@Composable
fun MiuixRecent(state: AppState, innerPadding: PaddingValues, scrollBehavior: ScrollBehavior, onOpen: (Streamer) -> Unit) {
    var confirmClearRecent by remember { mutableStateOf(false) }
    val listState = remember { state.recentListState }
    ExpandTopBarAtTop(scrollBehavior) { !listState.canScrollBackward }
    val all = state.recent.mapNotNull { key -> state.rooms.firstOrNull { it.key == key } }
    val items = all.filter { state.recentFilter == null || it.platform == state.recentFilter }
    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("还没有最近播放", style = MiuixTheme.textStyles.headline1)
                Text("进入任意直播间后，会记录在这里，方便下次接着看", color = miuixColors().onSurfaceVariantSummary, style = MiuixTheme.textStyles.body2)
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
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).miuixList(scrollBehavior),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        overscrollEffect = null,
    ) {
        item {
            CategoryTabs(
                tabs = listOf("全部") + Platform.entries.map { it.title },
                selectedIndex = state.recentFilter?.let { Platform.entries.indexOf(it) + 1 } ?: 0,
                onSelect = { idx -> state.recentFilter = if (idx == 0) null else Platform.entries[idx - 1] },
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SmallTitle("最近播放 · ${items.size} 条") }
                IconButton(onClick = { confirmClearRecent = true }) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                        contentDescription = if (state.recentFilter == null) "清空最近播放" else "清空${state.recentFilter?.title ?: ""}最近播放",
                        tint = miuixColors().onSurfaceVariantSummary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        items(items, key = { it.key }) { s ->
            SwipeToDeleteRow(
                streamer = s,
                followed = state.isFollowed(s),
                onOpen = { onOpen(s) },
                onToggleFollow = { state.toggleFollow(s) },
                onDelete = { state.removeRecent(s) },
            )
        }
    }
    if (confirmClearRecent) {
        MiuixGlassDialog(
            backdrop = null,
            show = true,
            title = "清空最近播放",
            summary = if (state.recentFilter == null) "将清空全部最近播放记录，关注和设置不受影响。" else "将清空${state.recentFilter?.title ?: ""}的最近播放记录。",
            onDismissRequest = { confirmClearRecent = false },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = { confirmClearRecent = false },
                ) { Text("取消", style = MiuixTheme.textStyles.button) }
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (state.recentFilter == null) {
                            state.recent.clear()
                        } else {
                            state.recent.removeAll { key -> state.rooms.firstOrNull { it.key == key }?.platform == state.recentFilter }
                        }
                        state.persist()
                        confirmClearRecent = false
                    },
                    role = GlassDialogButtonRole.Destructive,
                ) { Text("清空", style = MiuixTheme.textStyles.button) }
            }
        }
    }
}

// ---------------- Search ----------------

@Composable
fun MiuixSearch(state: AppState, innerPadding: PaddingValues, scrollBehavior: ScrollBehavior, onOpen: (Streamer) -> Unit) {
    var remoteResults by remember { mutableStateOf<List<Streamer>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var confirmClearSearchHistory by remember { mutableStateOf(false) }
    var pendingDeleteSearchHistory by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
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
    // Glass search field (KernelSU GlassTextField form); TextFieldState is the IME
    // buffer, state.query stays the source of truth for filtering/history.
    val queryField = remember { TextFieldState(state.query) }
    LaunchedEffect(queryField) {
        androidx.compose.runtime.snapshotFlow { queryField.text.toString() }.collect { text ->
            if (text != state.query) state.query = text
        }
    }
    LaunchedEffect(state.query) {
        if (queryField.text.toString() != state.query) {
            queryField.edit { replace(0, length, state.query) }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp).miuixList(scrollBehavior),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        overscrollEffect = null,
    ) {
        item {
            GlassTextField(
                state = queryField,
                label = "搜索直播、主播",
                // Miuix glass search spec: placeholder shares the input line;
                // 16dp field inset, 28dp search icon, 8dp icon-to-text gap.
                useLabelAsPlaceholder = true,
                modifier = Modifier.fillMaxWidth(),
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                leadingIcon = {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                        contentDescription = null,
                        tint = miuixColors().onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp).size(28.dp),
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        SearchClearButton(
                            onClick = { queryField.clearText(); state.query = "" },
                            modifier = Modifier.padding(end = 16.dp).size(24.dp),
                        )
                    }
                },
            )
        }
        item {
            CategoryTabs(
                tabs = listOf("全部") + Platform.entries.map { it.title },
                selectedIndex = state.searchPlatform?.let { Platform.entries.indexOf(it) + 1 } ?: 0,
                onSelect = { idx -> state.searchPlatform = if (idx == 0) null else Platform.entries[idx - 1] },
            )
        }
        if (state.query.trim().isEmpty()) {
            if (state.searchHistory.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SmallTitle("搜索历史") }
                        IconButton(onClick = { confirmClearSearchHistory = true }) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                                contentDescription = "清空搜索历史",
                                tint = miuixColors().onSurfaceVariantSummary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.searchHistory) { h ->
                            // No chip component in Miuix/KSU: default-radius Card;
                            // the delete cross sits inside the chip at its right
                            // edge (nested clickable wins over the chip click).
                            Card(
                                insideMargin = PaddingValues(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                onClick = { state.query = h; state.addSearchHistoryOnce(h) },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(h, style = MiuixTheme.textStyles.body2, color = miuixColors().onSurface, maxLines = 1, softWrap = false)
                                    Box(
                                        modifier = Modifier.size(28.dp).clip(CircleShape).clickable(role = Role.Button) {
                                            pendingDeleteSearchHistory = h
                                        },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = MiuixIcons.Symbol.Close1.toImageVector(),
                                            contentDescription = "删除这条历史",
                                            tint = miuixColors().onSurfaceVariantSummary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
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
                        Text("搜索主播或直播间", style = MiuixTheme.textStyles.headline1)
                        Text("支持斗鱼、虎牙、抖音、B站、快手", style = MiuixTheme.textStyles.body2, color = miuixColors().onSurfaceVariantSummary)
                    }
                }
            }
        } else {
            if (searching && results.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        Text("搜索中…", style = MiuixTheme.textStyles.body2, color = miuixColors().onSurfaceVariantSummary)
                    }
                }
            } else if (results.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        Text("没有找到相关直播间", style = MiuixTheme.textStyles.body2, color = miuixColors().onSurfaceVariantSummary)
                    }
                }
            } else {
                items(results.distinctBy { it.key }, key = { it.key }) { s ->
                    MiuixListRow(
                        s, state.isFollowed(s),
                        onOpen = { state.addSearchHistoryOnce(state.query); onOpen(s) },
                        onToggleFollow = { state.toggleFollow(s) },
                    )
                }
            }
        }
    }
    if (confirmClearSearchHistory) {
        MiuixGlassDialog(
            backdrop = null,
            show = true,
            title = "清空搜索历史",
            summary = "将清空全部搜索历史记录。",
            onDismissRequest = { confirmClearSearchHistory = false },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = { confirmClearSearchHistory = false },
                ) { Text("取消", style = MiuixTheme.textStyles.button) }
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.clearSearchHistory()
                        confirmClearSearchHistory = false
                    },
                    role = GlassDialogButtonRole.Destructive,
                ) { Text("清空", style = MiuixTheme.textStyles.button) }
            }
        }
    }
    pendingDeleteSearchHistory?.let { history ->
        MiuixGlassDialog(
            backdrop = null,
            show = true,
            title = "删除搜索历史",
            summary = "将删除“$history”这条搜索历史记录。",
            onDismissRequest = { pendingDeleteSearchHistory = null },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = { pendingDeleteSearchHistory = null },
                ) { Text("取消", style = MiuixTheme.textStyles.button) }
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.searchHistory.remove(history)
                        state.persist()
                        pendingDeleteSearchHistory = null
                    },
                    role = GlassDialogButtonRole.Destructive,
                ) { Text("删除", style = MiuixTheme.textStyles.button) }
            }
        }
    }
}

// ---------------- Settings ----------------

@Composable
fun MiuixSettings(state: AppState, innerPadding: PaddingValues, scrollBehavior: ScrollBehavior, backdrop: LayerBackdrop?, onOpenTheme: () -> Unit) {
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    var biliLogged by remember { mutableStateOf(false) }
    LaunchedEffect(state.biliLoginNonce) {
        biliLogged = !state.api.getBilibiliCookie().isNullOrBlank()
    }
    var douyuLogged by remember { mutableStateOf(false) }
    var douyuUserName by remember { mutableStateOf("") }
    LaunchedEffect(state.douyuLoginNonce) {
        douyuLogged = !state.api.getDouyuCookie().isNullOrBlank()
        douyuUserName = if (douyuLogged) state.api.getDouyuUserName() else ""
    }
    val listState = remember { state.settingsListState }
    ExpandTopBarAtTop(scrollBehavior) { !listState.canScrollBackward }
    LaunchedEffect(state.scrollTopRequest) {
        if (state.scrollTopRequest > 0) {
            listState.animateScrollToItem(0)
            state.scrollTopRequest = 0
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).miuixList(scrollBehavior),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        overscrollEffect = null,
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                GlassDropdownPreference(
                    backdrop = backdrop,
                    title = "界面风格",
                    summary = "选择应用的界面风格",
                    items = UiModePref.entries.map { it.name },
                    selectedIndex = UiModePref.entries.indexOf(state.uiMode),
                    onSelectedIndexChange = { idx ->
                        state.uiMode = UiModePref.entries[idx]
                        state.persist()
                    },
                )
                ArrowPreference(
                    title = "主题设置",
                    summary = "自定义更多主题选项",
                    onClick = onOpenTheme,
                )
            }
        }
        item {
            Column {
                SmallTitle("账号")
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "B站账号",
                        summary = if (biliLogged) "已登录 · 已保存 Cookie" else "未登录 · 登录后搜索、直播列表和播放地址更稳定，仅保存在本机",
                        endActions = {
                            if (!biliLogged) {
                                TextButton(text = "登录", onClick = { state.showBiliLoginSheet = true })
                            } else {
                                TextButton(text = "退出登录", onClick = {
                                    scope.launch {
                                        state.api.clearBilibiliCookie()
                                        biliLogged = false
                                    }
                                })
                            }
                        },
                    )
                    BasicComponent(
                        title = "斗鱼账号",
                        summary = if (douyuLogged) {
                            if (douyuUserName.isNotBlank()) "已登录 · $douyuUserName" else "已登录 · 已保存 Cookie"
                        } else {
                            "未登录 · 扫码登录后可拿到原画/蓝光画质，仅保存在本机"
                        },
                        endActions = {
                            if (!douyuLogged) {
                                TextButton(text = "登录", onClick = { state.showDouyuLoginSheet = true })
                            } else {
                                TextButton(text = "退出登录", onClick = {
                                    scope.launch {
                                        state.api.clearDouyuCookie()
                                        douyuLogged = false
                                        douyuUserName = ""
                                    }
                                })
                            }
                        },
                    )
                }
            }
        }
        item {
            Column {
                SmallTitle("播放")
                Card(Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "小窗播放",
                        checked = state.allowPip,
                        onCheckedChange = { state.allowPip = it; state.persist(); state.toast("小窗播放" + if (it) "已开启" else "已关闭") },
                    )
                    SwitchPreference(
                        title = "后台播放",
                        checked = state.allowBackground,
                        onCheckedChange = { state.allowBackground = it; state.persist(); state.toast("后台播放" + if (it) "已开启" else "已关闭") },
                    )
                    SwitchPreference(
                        title = "B站真实直播流（需网络）",
                        checked = state.useRealStream,
                        onCheckedChange = { state.useRealStream = it; state.persist(); state.toast("真实直播流" + if (it) "已开启" else "已关闭") },
                    )
                    SwitchPreference(
                        title = "开播提醒",
                        summary = "关注的主播开播时通知（约每30分钟检查）",
                        checked = state.liveNotify,
                        onCheckedChange = {
                            state.liveNotify = it; state.persist()
                            LiveNotifyScheduler.schedule(state.localContext, it)
                            state.toast("开播提醒" + if (it) "已开启" else "已关闭")
                        },
                    )
                    SwitchPreference(
                        title = "仅特别关注提醒",
                        summary = "只提醒特别关注的主播开播",
                        checked = state.liveNotifySpecialOnly,
                        onCheckedChange = { state.liveNotifySpecialOnly = it; state.persist() },
                    )
                }
            }
        }
        item {
            Column {
                SmallTitle("数据")
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "导入 / 共享",
                        summary = "局域网同步关注和弹幕屏蔽词",
                        onClick = { state.showSyncSheet = true },
                    )
                    ArrowPreference(
                        title = "清理缓存",
                        summary = "直播封面 · 头像图片",
                        onClick = { confirmClear = true },
                    )
                }
            }
        }
        item {
            Column {
                SmallTitle("关于")
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(title = "DTV", summary = "1.0.0", endActions = { Text(state.uiMode.name, style = MiuixTheme.textStyles.body2, color = miuixColors().onSurfaceVariantSummary) })
                    BasicComponent(title = "数据来源", summary = "斗鱼 / 虎牙 / 抖音 / B站 / 快手 接口")
                    ArrowPreference(
                        title = "鸣谢",
                        summary = "上游项目与所用开源库",
                        onClick = { state.showCreditsSheet = true },
                    )
                    BasicComponent(title = "说明", summary = "直播内容来自第三方平台，本应用仅作演示")
                }
            }
        }
    }
    if (confirmClear) {
        MiuixGlassDialog(
            backdrop = backdrop,
            show = true,
            title = "清理缓存",
            summary = "将清空已下载的封面和头像图片，下次打开会重新加载；关注、最近播放、搜索历史和设置不受影响。",
            onDismissRequest = { confirmClear = false },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = { confirmClear = false },
                ) { Text("取消", style = MiuixTheme.textStyles.button) }
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    onClick = { state.clearImageCache(); confirmClear = false },
                    role = GlassDialogButtonRole.Destructive,
                ) { Text("清理", style = MiuixTheme.textStyles.button) }
            }
        }
    }
}

/**
 * Theme settings page, aligned with KernelSU's ColorPaletteScreenMiuix: same wording,
 * same order, same conditional visibility (Monet on reveals 强调色/色彩风格/色彩标准/纯黑背景).
 * KernelSU-only rows with no DTV function （导航栏角标， 模块描述最大行数） are not added.
 */
@Composable
fun MiuixThemeSettings(state: AppState, innerPadding: PaddingValues, scrollBehavior: ScrollBehavior, backdrop: LayerBackdrop?) {
    val context = LocalContext.current
    var showScaleDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    ExpandTopBarAtTop(scrollBehavior) { !listState.canScrollBackward }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).miuixList(scrollBehavior),
        contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        overscrollEffect = null,
    ) {
        item(key = "themePreviews") {
            val isDark = state.colorModePref.isDark ||
                (state.colorModePref.isSystem && isSystemInDarkTheme())
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ThemeModePreview(
                    title = "浅色",
                    dark = false,
                    colors = dtvPreviewColors(state, dark = false),
                    selected = !isDark,
                    onClick = { state.setThemeMode(ColorModePref.LIGHT) },
                    modifier = Modifier.weight(1f),
                )
                ThemeModePreview(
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
            Card(Modifier.fillMaxWidth()) {
                val mode = state.colorModePref
                val isDark = mode.isDark || (mode.isSystem && isSystemInDarkTheme())
                SwitchPreference(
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
                SwitchPreference(
                    title = "启用 Monet 颜色",
                    checked = state.miuixMonet,
                    onCheckedChange = { state.updateMiuixMonet(it) },
                )
                AnimatedVisibility(visible = state.miuixMonet) {
                    Column {
                        val colorValues = listOf(0) + MiuixKeyColors
                        GlassDropdownPreference(
                            backdrop = backdrop,
                            title = "强调色",
                            items = listOf("默认") + MiuixKeyColorLabels,
                            selectedIndex = colorValues.indexOf(state.keyColorArgb).takeIf { it >= 0 } ?: 0,
                            onSelectedIndexChange = { idx ->
                                state.keyColorArgb = colorValues[idx]
                                state.persist()
                            },
                        )
                        GlassDropdownPreference(
                            backdrop = backdrop,
                            title = "色彩风格",
                            items = PalettePref.entries.map { it.name },
                            selectedIndex = state.palettePref.ordinal,
                            onSelectedIndexChange = { idx ->
                                state.palettePref = PalettePref.entries[idx]
                                state.persist()
                            },
                        )
                        val isCmf = state.palettePref == PalettePref.Cmf
                        GlassDropdownPreference(
                            backdrop = backdrop,
                            title = "色彩标准",
                            items = if (isCmf) listOf("SPEC_2026") else listOf("SPEC_2021", "SPEC_2025"),
                            selectedIndex = if (isCmf) 0 else state.colorSpecPref.ordinal,
                            enabled = !isCmf,
                            onSelectedIndexChange = { idx ->
                                state.colorSpecPref = ColorSpecPref.entries[idx]
                                state.persist()
                            },
                        )
                        SwitchPreference(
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
            }
        }
        item(key = "interface") {
            Column {
                SmallTitle("界面")
                Card(Modifier.fillMaxWidth()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        SwitchPreference(
                            title = "模糊",
                            summary = "启用顶栏和底栏的模糊效果",
                            checked = state.miuixBlur,
                            onCheckedChange = {
                                state.miuixBlur = it
                                state.persist()
                            },
                        )
                    }
                    var sliderValue by remember(state.pageScale) { mutableFloatStateOf(state.pageScale) }
                    ArrowPreference(
                        title = "界面缩放",
                        summary = "调整全局显示比例",
                        endActions = {
                            Text(
                                text = "${(sliderValue * 100).toInt()}%",
                                color = miuixColors().onSurfaceVariantActions,
                                style = MiuixTheme.textStyles.body2,
                            )
                        },
                        onClick = { showScaleDialog = true },
                        holdDownState = showScaleDialog,
                        bottomAction = {
                            Slider(
                                value = sliderValue,
                                onValueChange = { sliderValue = it },
                                onValueChangeFinished = {
                                    state.pageScale = sliderValue
                                    state.persist()
                                },
                                valueRange = 0.8f..1.1f,
                                showKeyPoints = true,
                                keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                                magnetThreshold = 0.01f,
                                hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                            )
                        },
                    )
                }
            }
        }
        item(key = "navigation") {
            Column {
                SmallTitle("导航")
                Card(Modifier.fillMaxWidth()) {
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = "悬浮底栏",
                        items = DockPref.entries.map { it.label },
                        selectedIndex = DockPref.entries.indexOf(state.dockPref),
                        onSelectedIndexChange = { idx ->
                            state.dockPref = DockPref.entries[idx]
                            state.persist()
                        },
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        SwitchPreference(
                            title = "预测性返回手势",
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
                    }
                    SwitchPreference(
                        title = "横移返回手势",
                        summary = "从屏幕边缘横移返回上一页",
                        checked = state.enableSwipeDismiss,
                        onCheckedChange = {
                            state.enableSwipeDismiss = it
                            state.persist()
                        },
                    )
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = "页面切换手势",
                        items = listOf("默认", "跨轴拦截"),
                        selectedIndex = state.pagerInterceptionMode,
                        onSelectedIndexChange = { idx ->
                            state.pagerInterceptionMode = idx
                            state.persist()
                        },
                    )
                }
            }
        }
    }
    if (showScaleDialog) {
        // KernelSU ScaleDialog: numeric percent input, not a slider
        MiuixGlassDialog(
            backdrop = backdrop,
            show = true,
            title = "界面缩放",
            summary = "80% - 110%",
            onDismissRequest = { showScaleDialog = false },
        ) {
            val field = remember(showScaleDialog) {
                androidx.compose.foundation.text.input.TextFieldState((state.pageScale * 100).toInt().toString())
            }
            GlassTextField(
                modifier = Modifier.padding(bottom = 16.dp),
                state = field,
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                inputTransformation = androidx.compose.foundation.text.input.InputTransformation {
                    if (!asCharSequence().all(Char::isDigit)) revertAllChanges()
                },
                trailingIcon = {
                    Text(
                        text = "%",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MiuixTheme.textStyles.body1,
                        color = miuixColors().onSurfaceVariantActions,
                    )
                },
            )
            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                GlassDialogButton(
                    onClick = { showScaleDialog = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                Spacer(Modifier.width(20.dp))
                GlassDialogButton(
                    onClick = {
                        val parsed = field.text.toString().toIntOrNull()
                        val clamped = parsed?.coerceIn(80, 110) ?: (state.pageScale * 100).toInt()
                        state.pageScale = clamped / 100f
                        state.persist()
                        showScaleDialog = false
                    },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text("确定", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

/** KernelSU ThemeModePreview: light/dark illustration cards above the theme preferences. */
@Composable
private fun ThemeModePreview(
    title: String,
    dark: Boolean,
    colors: Colors?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = miuixColors().primary
    Card(
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(bottom = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
    ) {
        ThemeModeIllustration(
            dark = dark,
            colors = colors,
            modifier = Modifier
                .fillMaxWidth()
                .squircleBorder(3.dp, if (selected) accent else Color.Transparent, 26.dp)
                .padding(6.dp),
        )
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (selected) accent else miuixColors().onSurfaceSecondary,
            style = MiuixTheme.textStyles.body2,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ThemeModeIllustration(dark: Boolean, colors: Colors?, modifier: Modifier = Modifier) {
    val gradient = remember { Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))) }
    val panelColor = if (dark) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.2f)
    val lineColor = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .squircleClip(20.dp),
    ) {
        if (colors == null) drawRect(brush = gradient) else drawRect(color = colors.background)
        val unitX = size.width / 680f
        val unitY = size.height / 680f
        val cornerUnit = minOf(unitX, unitY)
        repeat(2) { panel ->
            val top = 148f + 208f * panel
            val containerColor = if (panel == 0) colors?.secondaryContainerVariant else colors?.surfaceContainer
            val contentColor = if (panel == 0) colors?.onSecondaryContainerVariant else colors?.onSurfaceContainer
            drawRoundRect(
                color = containerColor ?: panelColor,
                topLeft = Offset(48f * unitX, top * unitY),
                size = Size(584f * unitX, 176f * unitY),
                cornerRadius = CornerRadius(44f * cornerUnit),
            )
            repeat(2) { line ->
                drawRoundRect(
                    color = contentColor ?: lineColor,
                    topLeft = Offset(112f * unitX, (top + 52f + 48f * line) * unitY),
                    size = Size((if (line == 0) 460f else 312f) * unitX, 24f * unitY),
                    cornerRadius = CornerRadius(12f * cornerUnit),
                )
            }
        }
    }
}

