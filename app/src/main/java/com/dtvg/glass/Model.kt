package com.dtvg.glass

import androidx.compose.ui.graphics.Color

enum class Platform(val title: String) {
    DOUYU("斗鱼"), HUYA("虎牙"), DOUYIN("抖音"), BILIBILI("B站")
}

data class Category(val name: String, val subs: List<String> = emptyList(), val id: String = name, val extra: String = "")
data class CategoryGroup(val name: String, val cates: List<Category>, val id: String = name)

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
) {
    val key: String get() = "${platform.name}:$roomId"
}

object DemoData {
    private val names = listOf("甜妹小鹿","老张说车","阿哲的吉他","米娅Mia","深夜食堂","阿杰","小北","Kiki","电竞老马","小晴呀","龙虾大叔","白茶清欢","阿森","Coco","星野Hoshi","木木","安安","七月","子墨","南风","一诺","小橙","阿洛","晴天","大熊","柚子","小满","阿彻")
    private val titles = listOf("晚上好 随便聊聊","上分冲段位中","点歌台 欢迎点歌","周末整活现场","夜宵时间到","深夜电台陪伴","新赛季上分","一起看比赛","户外走走","练习室日常","回忆局","聊天摸鱼","今日份快乐","连麦互动中","精彩集锦回放")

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

    fun rooms(platform: Platform, groupIdx: Int, cateIdx: Int, subIdx: Int?, tag: String): List<Streamer> {
        val base = hash("$platform-$groupIdx-$cateIdx-${subIdx ?: -1}")
        val activeTag = if (subIdx != null && subIdx > 0) {
            val cate = tree[platform]?.getOrNull(groupIdx)?.cates?.getOrNull(cateIdx)
            cate?.subs?.getOrNull(subIdx)?.takeIf { it != "全部" } ?: tag
        } else tag
        val list = mutableListOf<Streamer>()
        val count = 14 + (base % 8)
        for (i in 0 until count) {
            val seed = hash("$base-$i")
            val live = seed % 7 != 0
            val name = names[(seed + i) % names.size] + if (i > 2) (i + 1).toString() else ""
            var title = titles[(seed + i) % titles.size]
            if (activeTag != "推荐") title = "$activeTag · $title"
            val viewerNum = 1000 + (seed % 90000)
            val viewer = if (!live) "—" else if (viewerNum >= 10000) {
                val w = viewerNum / 10000.0
                val ws = String.format("%.1f", w).trimEnd('0').trimEnd('.')
                "${ws}万"
            } else viewerNum.toString()
            list.add(Streamer(platform, "${platform.name.lowercase()}-$i-$seed", name, title, viewer, live, activeTag))
        }
        return list
    }

    fun allRooms(): List<Streamer> {
        val out = mutableListOf<Streamer>()
        for ((platform, groups) in tree) {
            groups.forEachIndexed { gi, g ->
                g.cates.forEachIndexed { ci, c ->
                    out.addAll(rooms(platform, gi, ci, null, c.name))
                }
            }
        }
        return out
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
