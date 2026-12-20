package com.dtvg.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp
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
import top.yukonga.miuix.kmp.icon.symbol.ShortVideo
import top.yukonga.miuix.kmp.icon.symbol.Tv
import top.yukonga.miuix.kmp.icon.symbol.Video
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun CoverGradient(key: String, modifier: Modifier = Modifier) {
    val colors = androidx.compose.runtime.remember(key) { DemoData.gradientFor(key) }
    val brush = androidx.compose.runtime.remember(colors) { Brush.linearGradient(colors) }
    Box(modifier = modifier.background(brush))
}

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
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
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
 * 首页 HomeScreen / 平台 Tv·Video·ShortVideo·Movie / 最近 RecentTasks / 设置 AppSettings.
 */
fun dockSymbolIcons(platform: Platform): List<ImageVector> = listOf(
    MiuixIcons.Symbol.HomeScreen.toImageVector(weight = SymbolWeights.Max),
    when (platform) {
        Platform.DOUYU -> MiuixIcons.Symbol.Tv.toImageVector(weight = SymbolWeights.Max)
        Platform.HUYA -> MiuixIcons.Symbol.Video.toImageVector(weight = SymbolWeights.Max)
        Platform.DOUYIN -> MiuixIcons.Symbol.ShortVideo.toImageVector(weight = SymbolWeights.Max)
        Platform.BILIBILI -> MiuixIcons.Symbol.Movie.toImageVector(weight = SymbolWeights.Max)
    },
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
    val cs = MaterialTheme.colorScheme
    val activeTint = cs.primary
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
    val dockIndex = remember {
        androidx.compose.runtime.mutableIntStateOf(
            if (selectedIndex in tabs.indices) selectedIndex else 0
        )
    }
    val suppressOnTabSelected = remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(selectedIndex) {
        if (selectedIndex in tabs.indices && selectedIndex != dockIndex.intValue) {
            suppressOnTabSelected.value = true
            dockIndex.intValue = selectedIndex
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
                        if (suppressOnTabSelected.value) {
                            suppressOnTabSelected.value = false
                        } else {
                            onNavigate(tabs.getOrNull(index)?.screen ?: Screen.HOME)
                        }
                    },
                    backdrop = backdrop,
                    tabsCount = tabs.size,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    val contentColor = cs.onBackground
                    val icons = dockSymbolIcons(state.platform)
                    tabs.forEachIndexed { index, tab ->
                        LiquidBottomTab({
                            if (index == dockIndex.intValue) onNavigate(tab.screen)
                            else dockIndex.intValue = index
                        }) {
                            Icon(
                                imageVector = icons[index],
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                tab.label,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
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
                Icon(allPlatformsSymbolIcon(), contentDescription = "全部平台", tint = activeTint, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Follow heart: red fill + spring bounce on toggle. Icon per interface style:
 * Miuix Symbol Favorites in the Miuix interface, Material Favorite in Material. */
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
