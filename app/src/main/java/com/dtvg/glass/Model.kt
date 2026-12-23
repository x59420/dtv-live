package com.dtvg.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class Platform(val title: String) {
    DOUYU("斗鱼"), HUYA("虎牙"), DOUYIN("抖音"), BILIBILI("哔哩哔哩"), KUAISHOU("快手")
}

@Immutable
data class Category(val name: String, val subs: List<String> = emptyList(), val id: String = name, val extra: String = "")
@Immutable
data class CategoryGroup(val name: String, val cates: List<Category>, val id: String = name)

@Immutable
data class Streamer(
    val platform: Platform,
    val roomId: String,
    val name: String,
    val title: String,
    val viewer: String,
    val isLive: Boolean,
    val tag: String,
    val avatar: String? = null,
    val cover: String? = null,
    /** User remark (备注名); shown instead of [name] when set. */
    val remark: String = "",
    /** 特别关注 (third follow state, above plain follow). */
    val special: Boolean = false,
) {
    val key: String get() = "${platform.name}:$roomId"
    val displayName: String get() = remark.ifBlank { name }
}

/** Three-state follow: not followed / followed / special （特别关注）. */
enum class FollowState { NONE, FOLLOWED, SPECIAL }

object DemoData {

    val tree: Map<Platform, List<CategoryGroup>> = mapOf(
        Platform.DOUYU to listOf(
            CategoryGroup("热门游戏", listOf(
                Category("英雄联盟", listOf("全部","LPL","S赛","排位")),
                Category("王者荣耀", listOf("全部","巅峰赛","KPL")),
                Category("CS2"), Category("绝地求生"), Category("DOTA2")
            )),
            CategoryGroup("手游休闲", listOf(Category("王者荣耀"), Category("和平精英"), Category("原神"))),
            CategoryGroup("娱乐天地", listOf(Category("户外"), Category("美食"), Category("音乐"))),
            CategoryGroup("颜值", listOf(Category("颜值"), Category("二次元"))),
            CategoryGroup("科技文化", listOf(Category("单机"), Category("聊天")))
        ),
        Platform.HUYA to listOf(
            CategoryGroup("网游竞技", listOf(Category("英雄联盟"), Category("王者荣耀"), Category("CS2"))),
            CategoryGroup("娱乐天地", listOf(Category("户外"), Category("颜值"), Category("聊天"))),
            CategoryGroup("单机游戏", listOf(Category("单机")))
        ),
        Platform.DOUYIN to listOf(
            CategoryGroup("推荐分区", listOf(Category("推荐"))),
            CategoryGroup("游戏", listOf(Category("英雄联盟"), Category("游戏"))),
            CategoryGroup("生活", listOf(Category("户外"), Category("美食"), Category("生活"))),
            CategoryGroup("音乐", listOf(Category("音乐"), Category("聊天")))
        ),
        Platform.KUAISHOU to listOf(
            CategoryGroup("推荐", listOf(Category("热门直播", id = "home"))),
            CategoryGroup("热门", listOf(Category("王者荣耀"), Category("和平精英"))),
            CategoryGroup("娱乐", listOf(Category("才艺"), Category("音乐"), Category("颜值")))
        ),
        Platform.BILIBILI to listOf(
            CategoryGroup("网游", listOf(Category("英雄联盟"), Category("CS2"))),
            CategoryGroup("手游", listOf(Category("王者荣耀"))),
            CategoryGroup("单机游戏", listOf(Category("单机"), Category("主机游戏"))),
            CategoryGroup("娱乐", listOf(Category("虚拟主播"), Category("音乐"), Category("聊天"))),
            CategoryGroup("电台", listOf(Category("电台"))),
            CategoryGroup("生活", listOf(Category("生活")))
        )
    )

    private fun hash(s: String): Int {
        var h = 7
        for (c in s) h = h * 31 + c.code
        return kotlin.math.abs(h)
    }

    private val gradColors = listOf(
        listOf(Color(0xFFFF9A9E), Color(0xFFFAD0C4)),
        listOf(Color(0xFFA1C4FD), Color(0xFFC2E9FB)),
        listOf(Color(0xFF84FAB0), Color(0xFF8FD3F4)),
        listOf(Color(0xFFFBC2EB), Color(0xFFA6C1EE)),
        listOf(Color(0xFFFFECD2), Color(0xFFFCB69F)),
        listOf(Color(0xFFD4FC79), Color(0xFF96E6A1)),
        listOf(Color(0xFF667EEA), Color(0xFF764BA2)),
        listOf(Color(0xFFF6D365), Color(0xFFFDA085)),
        listOf(Color(0xFFF093FB), Color(0xFFF5576C)),
        listOf(Color(0xFF4FACFE), Color(0xFF00F2FE)),
    )

    fun gradientFor(key: String): List<Color> {
        val c = gradColors[hash(key) % gradColors.size]
        // darken toward bottom-right for cover legibility
        return listOf(c[0], c[1], Color(0xFF1A1A1E))
    }
}

/** Raw counts (Douyu followed snapshot: "3436585") -> "343.7万"; already-formatted text untouched. */
fun formatViewerText(raw: String): String {
    val t = raw.trim()
    val n = t.toLongOrNull() ?: return raw
    if (n < 10000) return t
    val w = n / 10000.0
    val ws = String.format(java.util.Locale.US, "%.1f", w).trimEnd('0').trimEnd('.')
    return ws + "万"
}
