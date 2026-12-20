package com.dtvg.glass

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

enum class Screen { HOME, PLATFORM, RECENT, SETTINGS, SEARCH, PLAYER, THEME }

/** Interface style, KernelSU's UiMode: Miuix (default) / Material, switchable live. */
enum class UiModePref { Miuix, Material }

/** Floating bottom bar style, KernelSU's wording: 默认 (Miuix glass bar) / Liquid (liquid glass dock). */
enum class DockPref(val label: String) { STANDARD("默认"), FLOATING("Liquid") }

/** Colour mode, aligned with KernelSU's ColorMode. */
enum class ColorModePref {
    SYSTEM, LIGHT, DARK,
    MONET_SYSTEM, MONET_LIGHT, MONET_DARK,
    DARK_AMOLED;

    val isSystem: Boolean get() = this == SYSTEM || this == MONET_SYSTEM
    val isDark: Boolean get() = this == DARK || this == MONET_DARK || this == DARK_AMOLED
    val isAmoled: Boolean get() = this == DARK_AMOLED
    val isMonet: Boolean get() = this == MONET_SYSTEM || this == MONET_LIGHT || this == MONET_DARK
}

/** Palette style, aligned with KernelSU's PaletteStyle. */
enum class PalettePref {
    TonalSpot, Neutral, Vibrant, Expressive,
    Rainbow, FruitSalad, Monochrome, Fidelity,
    Content, Cmf,
}

enum class ColorSpecPref { SPEC_2021, SPEC_2025 }

/** KernelSU ColorMode conversions: Monet on/off keeps the light/dark/system choice. */
fun ColorModePref.toMonetMode(): ColorModePref = when (this) {
    ColorModePref.SYSTEM -> ColorModePref.MONET_SYSTEM
    ColorModePref.LIGHT -> ColorModePref.MONET_LIGHT
    ColorModePref.DARK -> ColorModePref.MONET_DARK
    else -> this
}

fun ColorModePref.toNonMonetMode(): ColorModePref = when (this) {
    ColorModePref.MONET_SYSTEM -> ColorModePref.SYSTEM
    ColorModePref.MONET_LIGHT -> ColorModePref.LIGHT
    ColorModePref.MONET_DARK, ColorModePref.DARK_AMOLED -> ColorModePref.DARK
    else -> this
}

data class CatSel(val group: Int = 0, val cate: Int = 0, val sub: Int? = null)

class AppState(context: Context) {
    val localContext: Context = context.applicationContext
    private val prefs = context.getSharedPreferences("dtv_glass", Context.MODE_PRIVATE)
    /** Constructed off the main thread (warmed up during init); first use blocks only until ready. */
    val api: PlatformApi by lazy { PlatformApi(localContext) }
    val remoteCategories = mutableStateListOf<CategoryGroup>()
    val remoteRooms = mutableStateListOf<Streamer>()
    var remoteLoading by mutableStateOf(false)
    var remoteError by mutableStateOf<String?>(null)
    val remoteSubs = mutableStateListOf<Category>()
    var subsLoading by mutableStateOf(false)

    var screen by mutableStateOf(Screen.HOME)
    // persistent scroll states so returning from player keeps the previous position
    val homeGridState = androidx.compose.foundation.lazy.grid.LazyGridState()
    val platformGridState = androidx.compose.foundation.lazy.grid.LazyGridState()
    val platformGridStates = mutableStateMapOf<Platform, androidx.compose.foundation.lazy.grid.LazyGridState>()
    // scroll position per platform category key (level-1/2/3 combination)
    val platformScrollPositions = mutableStateMapOf<String, Pair<Int, Int>>()
    val recentListState = androidx.compose.foundation.lazy.LazyListState()
    val searchListState = androidx.compose.foundation.lazy.LazyListState()
    val settingsScrollState = androidx.compose.foundation.ScrollState(0)
    val homeFilterRowState = androidx.compose.foundation.lazy.LazyListState()
    val recentFilterRowState = androidx.compose.foundation.lazy.LazyListState()
    val searchPlatformRowState = androidx.compose.foundation.lazy.LazyListState()
    val platformGroupRowState = androidx.compose.foundation.lazy.LazyListState()
    val platformCateRowState = androidx.compose.foundation.lazy.LazyListState()
    val platformSubRowState = androidx.compose.foundation.lazy.LazyListState()
    var loadedRoomsKey by mutableStateOf<String?>(null)
    val backStack = mutableStateListOf<Screen>()
    var playerReturnScreen by mutableStateOf(Screen.HOME)
    fun navigate(target: Screen) {
        if (target == screen) return
        // main tabs are pager pages now; only subpages (search / theme) go on the back stack
        if (target == Screen.SEARCH || target == Screen.THEME) {
            backStack.add(screen)
            if (backStack.size > 20) backStack.removeAt(0)
        }
        screen = target
    }
    fun goBack(): Boolean {
        if (backStack.isNotEmpty()) {
            screen = backStack.removeAt(backStack.lastIndex)
            return true
        }
        if (screen != Screen.HOME && screen != Screen.PLAYER) {
            screen = Screen.HOME
            return true
        }
        return false
    }
    var platform by mutableStateOf(Platform.DOUYU)
    var uiMode by mutableStateOf(UiModePref.Miuix)
    var dockPref by mutableStateOf(DockPref.STANDARD)
    var colorModePref by mutableStateOf(ColorModePref.SYSTEM)
    var palettePref by mutableStateOf(PalettePref.TonalSpot)
    var colorSpecPref by mutableStateOf(ColorSpecPref.SPEC_2021)
    /** KernelSU-style custom key colour (0 = none, use preset/accent). */
    var keyColorArgb by mutableStateOf(0)
    /** Miuix-mode blur switch (KernelSU's enableBlur). */
    var miuixBlur by mutableStateOf(true)
    /** KernelSU miuixMonet / miuixPureBlack: separate switches, colour mode follows them. */
    var miuixMonet by mutableStateOf(false)
    var miuixPureBlack by mutableStateOf(false)
    /** KernelSU pageScale (界面缩放), 0.8..1.1. */
    var pageScale by mutableStateOf(1f)
    /** KernelSU navigation gestures (theme page, 导航 group). */
    var enablePredictiveBack by mutableStateOf(false)
    var enableSwipeDismiss by mutableStateOf(true)
    /** 0 = 默认 (native pager gesture), 1 = 跨轴拦截 (KernelSU default). */
    var pagerInterceptionMode by mutableStateOf(1)
    /** KernelSU setThemeMode: light/dark/system choice, Monet variant kept while Monet is on. */
    fun setThemeMode(mode: ColorModePref) {
        colorModePref = if (miuixMonet) mode.toMonetMode() else mode.toNonMonetMode()
        persist()
    }

    /** KernelSU updateMiuixMonet: toggling converts the colour mode to/from its Monet variant. */
    fun updateMiuixMonet(on: Boolean) {
        miuixMonet = on
        colorModePref = if (on) colorModePref.toMonetMode() else colorModePref.toNonMonetMode()
        persist()
    }

    var allowPip by mutableStateOf(true)
    var allowBackground by mutableStateOf(true)
    var defaultRatio by mutableStateOf("自动")
    var defaultDmArea by mutableStateOf(2)

    // data — no demo rows; everything comes from upstream APIs
    // Demo rows are gone; the old demo keys only matter as "is this a legacy key" filter.
    // Instead of materialising every demo Streamer at startup (hundreds of allocations before
    // the first frame), recognise them by their generated "platform-i-seed" room-id shape.
    private val demoKeys = emptySet<String>()
    val rooms = mutableStateListOf<Streamer>()
    val followed = mutableStateListOf<String>().apply {
        addAll(prefs.getStringSet("followed", emptySet())!!.filter { !isLegacyDemoKey(it) })
    }
    val pinned = mutableStateListOf<String>().apply {
        addAll(prefs.getStringSet("pinned", emptySet())!!.filter { !isLegacyDemoKey(it) }.sorted())
    }
    val recent = mutableStateListOf<String>().apply {
        addAll(prefs.getString("recent", "")!!.split(",").filter { it.isNotBlank() && !isLegacyDemoKey(it) })
    }
    val searchHistory = mutableStateListOf<String>().apply {
        addAll(prefs.getString("history", "")!!.split("|").filter { it.isNotBlank() })
    }
    var query by mutableStateOf("")
    var searchPlatform by mutableStateOf<Platform?>(null) // null = all
    var homeFilter by mutableStateOf<Platform?>(null)
    var recentFilter by mutableStateOf<Platform?>(null)
    var pinnedEditing by mutableStateOf(false)
    var catSel by mutableStateOf(mapOf<Platform, CatSel>())
    var currentStreamer by mutableStateOf<Streamer?>(null)
    var miniStreamer by mutableStateOf<Streamer?>(null)
    var playerFullscreen by mutableStateOf(false)
    var appInForeground by mutableStateOf(true)
    var inPiP by mutableStateOf(false)
    var topScrollPx by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** Quantised 0..50 scroll progress; only changes when the bucket changes, so the top bar
     *  does not recompose (and re-run its backdrop blur) on every scroll frame. */
    var topScrollBucket by androidx.compose.runtime.mutableIntStateOf(0)
    /** 0f = at top, 1f = scrolled enough to show the frosted bar (same formula as upstream). */
    var topBlur by androidx.compose.runtime.mutableFloatStateOf(0f)
    var scrollTopRequest by androidx.compose.runtime.mutableIntStateOf(0)
    fun requestScrollTop() { scrollTopRequest += 1 }
    var layoutSeg by mutableStateOf("自动")
    var dmArea by mutableStateOf(2)
    var dmSize by mutableStateOf(15f)
    var dmOpacity by mutableStateOf(1f)
    var danmakuOn by mutableStateOf(true)
    val danmuBlockKeywords = mutableStateListOf<String>()
    var useRealStream by mutableStateOf(true)
    var pageLimits by mutableStateOf(mapOf<String, Int>())
    var lastHomeRefreshAt by androidx.compose.runtime.mutableLongStateOf(0L)
    var showBiliLoginSheet by mutableStateOf(false)
    var showCateSheet by mutableStateOf(false)
    var showPicker by mutableStateOf(false)
    var biliLoginNonce by androidx.compose.runtime.mutableIntStateOf(0)

    /** Old demo rows had roomIds like "douyu-3-123456"; real API room ids are numeric. */
    private fun isLegacyDemoKey(key: String): Boolean {
        val rid = key.substringAfter(":", "")
        return rid.contains("-")
    }

    init {
        runCatching {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { api }
        }
        dockPref = runCatching { DockPref.valueOf(prefs.getString("dock", "STANDARD")!!) }.getOrDefault(DockPref.STANDARD)
        uiMode = runCatching { UiModePref.valueOf(prefs.getString("ui_mode", "Miuix")!!) }.getOrDefault(UiModePref.Miuix)
        colorModePref = runCatching { ColorModePref.valueOf(prefs.getString("color_mode", "SYSTEM")!!) }.getOrDefault(ColorModePref.SYSTEM)
        palettePref = runCatching { PalettePref.valueOf(prefs.getString("palette", "TonalSpot")!!) }.getOrDefault(PalettePref.TonalSpot)
        colorSpecPref = runCatching { ColorSpecPref.valueOf(prefs.getString("color_spec", "SPEC_2021")!!) }.getOrDefault(ColorSpecPref.SPEC_2021)
        keyColorArgb = prefs.getInt("key_color", 0)
        miuixBlur = prefs.getBoolean("miuix_blur", true)
        // migrate the old single-dropdown colour mode to KernelSU's separate switches:
        // a stored Monet/AMOLED mode becomes Monet on (AMOLED also pure black on)
        miuixMonet = prefs.getBoolean("miuix_monet", colorModePref.isMonet || colorModePref.isAmoled)
        miuixPureBlack = prefs.getBoolean("miuix_pure_black", colorModePref.isAmoled)
        if (colorModePref.isAmoled) colorModePref = ColorModePref.MONET_DARK
        pageScale = prefs.getFloat("page_scale", 1f).coerceIn(0.8f, 1.1f)
        enablePredictiveBack = prefs.getBoolean("enable_predictive_back", false)
        enableSwipeDismiss = prefs.getBoolean("enable_swipe_dismiss", true)
        pagerInterceptionMode = if (prefs.getInt("pager_interception_mode", 1) == 1) 1 else 0
        defaultRatio = prefs.getString("default_ratio", "自动")!!
        defaultDmArea = prefs.getInt("default_dm_area", 2)
        layoutSeg = prefs.getString("layout_seg", "自动")!!
        dmArea = prefs.getInt("dm_area", 2)
        dmSize = prefs.getFloat("dm_size", 15f)
        dmOpacity = prefs.getFloat("dm_opacity", 1f)
        allowPip = prefs.getBoolean("allow_pip", true)
        allowBackground = prefs.getBoolean("allow_bg", true)
        danmakuOn = prefs.getBoolean("danmaku_on", true)
        danmuBlockKeywords.clear()
        danmuBlockKeywords.addAll(prefs.getString("danmu_block", "")!!.split("|").filter { it.isNotBlank() })
        useRealStream = prefs.getBoolean("use_real_stream", true)
    }


    fun persist() {
        prefs.edit()
            .putString("dock", dockPref.name)
            .putString("ui_mode", uiMode.name)
            .putString("color_mode", colorModePref.name)
            .putString("palette", palettePref.name)
            .putString("color_spec", colorSpecPref.name)
            .putInt("key_color", keyColorArgb)
            .putBoolean("miuix_blur", miuixBlur)
            .putBoolean("miuix_monet", miuixMonet)
            .putBoolean("miuix_pure_black", miuixPureBlack)
            .putFloat("page_scale", pageScale)
            .putBoolean("enable_predictive_back", enablePredictiveBack)
            .putBoolean("enable_swipe_dismiss", enableSwipeDismiss)
            .putInt("pager_interception_mode", pagerInterceptionMode)
            .putStringSet("followed", followed.toSet())
            .putStringSet("pinned", pinned.toSet())
            .putString("recent", recent.joinToString(","))
            .putString("history", searchHistory.joinToString("|"))
            .putString("default_ratio", defaultRatio)
            .putInt("default_dm_area", defaultDmArea)
            .putString("layout_seg", layoutSeg)
            .putInt("dm_area", dmArea)
            .putFloat("dm_size", dmSize)
            .putFloat("dm_opacity", dmOpacity)
            .putBoolean("allow_pip", allowPip)
            .putBoolean("allow_bg", allowBackground)
            .putBoolean("danmaku_on", danmakuOn)
            .putString("danmu_block", danmuBlockKeywords.joinToString("|"))
            .putBoolean("use_real_stream", useRealStream)
            .apply()
    }

    suspend fun refreshFollowed() {
        // ensure every followed key has a Streamer object so it can be refreshed/rendered
        for (key in followed.toList()) {
            if (rooms.none { it.key == key }) {
                val pName = key.substringBefore(":")
                val rid = key.substringAfter(":", "")
                val pl = Platform.entries.firstOrNull { it.name == pName } ?: continue
                if (rid.isNotBlank()) rooms.add(Streamer(pl, rid, rid, "", "", false, ""))
            }
        }
        val current = rooms.filter { it.key in followed }
        var changed = false
        for (s in current) {
            val snapshot = runCatching { api.fetchFollowedSnapshot(s) }.getOrNull() ?: continue
            val idx = rooms.indexOfFirst { it.key == s.key }
            if (idx >= 0 && rooms[idx] != snapshot) { rooms[idx] = snapshot; changed = true }
        }
        if (changed) persist()
    }

    /** Pending toast text; the Miuix shell consumes this as a Miuix Snackbar, others as Android Toast. */
    var pendingSnackbar by mutableStateOf<String?>(null)

    fun toast(msg: String) {
        pendingSnackbar = msg
    }

    fun addBlockKeyword(k: String) {
        val v = k.trim()
        if (v.isEmpty() || v in danmuBlockKeywords) return
        danmuBlockKeywords.add(v)
        persist()
    }
    fun removeBlockKeyword(k: String) {
        danmuBlockKeywords.remove(k)
        persist()
    }
    fun isBlockedDanmaku(text: String): Boolean {
        if (danmuBlockKeywords.isEmpty()) return false
        val low = text.lowercase()
        return danmuBlockKeywords.any { low.contains(it.lowercase()) }
    }

    fun isFollowed(s: Streamer) = s.key in followed
    fun toggleFollow(s: Streamer) {
        if (s.key in followed) {
            followed.remove(s.key)
            pinned.remove(s.key)
            toast("已取消关注")
        } else {
            if (rooms.none { it.key == s.key }) rooms.add(s)
            followed.add(s.key)
            toast("已关注")
        }
        persist()
    }
    fun togglePin(key: String) {
        if (key in pinned) { pinned.remove(key); toast("已取消置顶") } else { pinned.add(key); toast("已置顶") }
        persist()
    }
    fun removePin(key: String) {
        pinned.remove(key)
        toast("已取消置顶")
        persist()
    }
    fun setPinnedOrder(list: List<String>) {
        pinned.clear(); pinned.addAll(list); persist()
    }
    fun openPlayer(s: Streamer) {
        playerReturnScreen = if (screen == Screen.PLAYER) Screen.HOME else screen
        DebugLog.append(localContext, "openPlayer ${s.key} ${s.name}")
        if (rooms.none { it.key == s.key }) rooms.add(s)
        currentStreamer = s
        miniStreamer = null
        recent.remove(s.key)
        recent.add(0, s.key)
        while (recent.size > 20) recent.removeAt(recent.lastIndex)
        persist()
        screen = Screen.PLAYER
    }
    fun backFromPlayer() {
        // Back (top-left arrow or system back) only returns to the previous page.
        currentStreamer = null
        playerFullscreen = false
        screen = playerReturnScreen
    }
    fun leavePlayerTo(path: Screen) {
        DebugLog.append(localContext, "leavePlayerTo $path\n" + Throwable().stackTraceToString())
        if (allowPip && currentStreamer != null) miniStreamer = currentStreamer
        currentStreamer = null
        playerFullscreen = false
        screen = path
    }
    fun removeRecent(s: Streamer) {
        recent.remove(s.key); persist()
    }
    fun addHistory(q: String) {
        val k = q.trim(); if (k.isEmpty()) return
        searchHistory.remove(k); searchHistory.add(0, k)
        while (searchHistory.size > 12) searchHistory.removeAt(searchHistory.lastIndex)
        persist()
    }
    fun clearSearchHistory() { searchHistory.clear(); persist() }
    fun addSearchHistoryOnce(q: String) {
        if (q.isNotEmpty() && !searchHistory.contains(q)) addHistory(q)
    }
    fun clearImageCache() {
        runCatching {
            val loader = coil.Coil.imageLoader(localContext)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        toast("已清理图片缓存")
    }
    fun clearData() {
        followed.clear(); pinned.clear(); recent.clear(); searchHistory.clear()
        persist()
        toast("已清除本地记录")
    }
    suspend fun loadDouyuSubs(cate2Id: String) {
        if (cachedSubsCate == cate2Id && remoteSubs.isNotEmpty()) return
        cachedSubsCate = cate2Id
        subsCache[cate2Id]?.let { cached ->
            remoteSubs.clear(); remoteSubs.addAll(cached)
            if (cached.isNotEmpty()) { subsLoading = false; return }
        }
        subsLoading = true
        try {
            val subs = api.fetchDouyuThreeCateList(cate2Id)
            if (subs.isNotEmpty()) subsCache[cate2Id] = subs
            remoteSubs.clear()
            remoteSubs.addAll(subs)
        } catch (_: Throwable) {
            remoteSubs.clear()
        } finally {
            subsLoading = false
        }
    }

    var cachedSubsCate by mutableStateOf<String?>(null)
    // per-platform category / subs cache so switching platforms is instant instead of
    // re-fetching (Douyu categories are a network call) on every switch
    private val categoryCache = mutableStateMapOf<Platform, List<CategoryGroup>>()
    private val subsCache = mutableStateMapOf<String, List<Category>>()
    // per category key room cache: switching back shows the last list immediately
    val roomCache = mutableStateMapOf<String, List<Streamer>>()

    suspend fun ensureCategories(platform: Platform) {
        if (remoteCategories.isNotEmpty() && cachedPlatform == platform) return
        cachedPlatform = platform
        categoryCache[platform]?.let { cached ->
            if (cached.isNotEmpty()) {
                remoteCategories.clear(); remoteCategories.addAll(cached)
                remoteLoading = false
                return
            }
        }
        remoteLoading = true
        remoteError = null
        try {
            val groups = api.fetchCategoryGroups(platform)
            if (groups.isNotEmpty()) categoryCache[platform] = groups
            remoteCategories.clear()
            remoteCategories.addAll(groups)
        } catch (t: Throwable) {
            remoteError = t.message ?: "加载分类失败"
        } finally {
            remoteLoading = false
        }
    }

    suspend fun loadCategoryRooms(platform: Platform, group: CategoryGroup, cate: Category, sub: Category?, reset: Boolean = true, offset: Int = 0, cacheKey: String? = null) {
        if (!reset && remoteLoading) return
        // show the cached list right away when coming back to a category/platform, then refresh
        if (reset && cacheKey != null) {
            val cached = roomCache[cacheKey]
            if (!cached.isNullOrEmpty()) {
                remoteRooms.clear(); remoteRooms.addAll(cached)
                for (r in cached) if (rooms.none { it.key == r.key }) rooms.add(r)
            }
        }
        remoteLoading = true
        remoteError = null
        try {
            val list = api.fetchRooms(platform, group, cate, sub, offset, 30)
            if (reset) remoteRooms.clear()
            val existing = remoteRooms.mapTo(HashSet()) { it.key }
            val fresh = list.filter { existing.add(it.key) }
            remoteRooms.addAll(fresh)
            for (r in list) {
                if (rooms.none { it.key == r.key }) rooms.add(r)
            }
            if (cacheKey != null) roomCache[cacheKey] = remoteRooms.toList()
            persist()
        } catch (t: Throwable) {
            remoteError = t.message ?: "加载直播列表失败"
        } finally {
            remoteLoading = false
        }
    }

    suspend fun searchRemote(platform: Platform?, keyword: String): List<Streamer> {
        val list = api.search(platform, keyword)
        for (r in list) if (rooms.none { it.key == r.key }) rooms.add(r)
        return list
    }

    var cachedPlatform by mutableStateOf<Platform?>(null)

    fun visibleRooms(platform: Platform, sel: (Platform) -> CatSel): List<Streamer> {
        val groups = DemoData.tree[platform] ?: return emptyList()
        val cs = sel(platform)
        val group = groups.getOrElse(cs.group) { groups.first() }
        val cate = group.cates.getOrElse(cs.cate) { group.cates.first() }
        val activeTag = if (cs.sub != null && cs.sub > 0) {
            cate.subs.getOrNull(cs.sub)?.takeIf { it != "全部" } ?: cate.name
        } else cate.name
        return rooms.filter { r ->
            r.platform == platform &&
                (group.name == "推荐分区" || r.tag == cate.name || r.tag == activeTag)
        }
    }
}
