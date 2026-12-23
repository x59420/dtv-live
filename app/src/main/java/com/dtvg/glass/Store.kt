package com.dtvg.glass

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

enum class Screen { HOME, PLATFORM, RECENT, SETTINGS, SEARCH, PLAYER, THEME, CREDITS, MORE }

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

// All observable state is snapshot state, so readers still invalidate
// precisely; @Stable lets composables taking AppState skip when the
// instance is unchanged (the player settings sheet was recomposing
// its whole content on every player-screen recomposition).
@Stable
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

    var screen by mutableStateOf(Screen.PLATFORM)
    // persistent scroll states so returning from player keeps the previous position
    val homeGridState = androidx.compose.foundation.lazy.grid.LazyGridState()
    val platformGridStates = mutableStateMapOf<Platform, androidx.compose.foundation.lazy.grid.LazyGridState>()
    // scroll position per platform category key (level-1/2/3 combination)
    val platformScrollPositions = mutableStateMapOf<String, Pair<Int, Int>>()
    val recentListState = androidx.compose.foundation.lazy.LazyListState()
    // settings page likewise: without this its list (and therefore its
    // large-title collapsed state) reset whenever the pager disposed it
    val settingsListState = androidx.compose.foundation.lazy.LazyListState()
    val searchListState = androidx.compose.foundation.lazy.LazyListState()
    var loadedRoomsKey by mutableStateOf<String?>(null)
    val backStack = mutableStateListOf<Screen>()
    var playerReturnScreen by mutableStateOf(Screen.PLATFORM)
    fun navigate(target: Screen) {
        if (target == screen) return
        // main tabs are pager pages now; only subpages (search / theme) go on the back stack
        if (target == Screen.THEME || target == Screen.CREDITS || target == Screen.SETTINGS) {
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
        if (screen != Screen.PLATFORM && screen != Screen.PLAYER) {
            screen = Screen.PLATFORM
            return true
        }
        return false
    }
    var platform by mutableStateOf(Platform.DOUYU)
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
    // Instead of creating every demo Streamer at startup (hundreds of allocations before
    // the first frame), recognise them by their generated "platform-i-seed" room-id shape.
    val rooms = mutableStateListOf<Streamer>()
    val followed = mutableStateListOf<String>().apply {
        addAll(prefs.getStringSet("followed", emptySet())!!.filter { !isLegacyDemoKey(it) })
    }
    // 置顶顺序持久化：有序字符串存储（旧版 StringSet 无序，迁移时兜底读旧值）。
    val pinned = mutableStateListOf<String>().apply {
        val orderedRaw = prefs.getString("pinned_ordered", null)
        if (orderedRaw == null) {
            // Never migrated: fall back to the legacy unordered set once.
            addAll(prefs.getStringSet("pinned", emptySet())!!.filter { !isLegacyDemoKey(it) }.sorted())
        } else {
            // Migrated (possibly empty after unpinning all): ordered value wins.
            addAll(orderedRaw.split("\n").filter { it.isNotBlank() && !isLegacyDemoKey(it) })
        }
    }
    /** 特别关注 keys (subset of followed). */
    val specialFollowed = mutableStateListOf<String>().apply {
        addAll(prefs.getStringSet("special_followed", emptySet())!!.filter { !isLegacyDemoKey(it) })
    }
    /** Remark names by streamer key. */
    val remarks = mutableStateMapOf<String, String>()
    /** Home filter: 0 all / 1 live only / 2 special only. */
    var homeStateFilter by mutableStateOf(0)
    var homeEditMode by mutableStateOf(false)
    var homeQuery by mutableStateOf("")
    /** Notify when a followed (or special-only) streamer goes live. */
    var liveNotify by mutableStateOf(false)
    var liveNotifySpecialOnly by mutableStateOf(false)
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
    var catSel by mutableStateOf(mapOf<Platform, CatSel>())
    var currentStreamer by mutableStateOf<Streamer?>(null)
    var miniStreamer by mutableStateOf<Streamer?>(null)
    var playerFullscreen by mutableStateOf(false)
    var appInForeground by mutableStateOf(true)
    var inPiP by mutableStateOf(false)
    var scrollTopRequest by androidx.compose.runtime.mutableIntStateOf(0)
    fun requestScrollTop() { scrollTopRequest += 1 }
    var layoutSeg by mutableStateOf("自动")
    var dmArea by mutableStateOf(2)
    var dmSize by mutableStateOf(15f)
    var dmOpacity by mutableStateOf(1f)
    var danmakuOn by mutableStateOf(true)
    val danmuBlockKeywords = mutableStateListOf<String>()
    val danmuBlockedUsers = mutableStateListOf<String>()
    /** Danmaku scroll speed multiplier (0.7 slow / 1.0 normal / 1.4 fast). */
    var dmSpeed by mutableStateOf(1f)
    /** Merge repeated identical danmaku into one "text ×N" item. */
    var dmMerge by mutableStateOf(true)
    /** Power-save danmaku: fewer on-screen items, shorter list. */
    var dmPowerSave by mutableStateOf(false)
    /** Colourful danmaku text instead of plain white. */
    var dmColorful by mutableStateOf(false)
    /** Dark pill backing behind flowing danmaku text. */
    var dmBackdrop by mutableStateOf(true)
    /** Playback self-heal: re-resolve the stream automatically on error/stall. */
    var autoHeal by mutableStateOf(true)
    /** When healing keeps failing, switch line / drop quality automatically. */
    var autoSwitchLine by mutableStateOf(true)
    var useRealStream by mutableStateOf(true)
    var pageLimits by mutableStateOf(mapOf<String, Int>())
    var showBiliLoginSheet by mutableStateOf(false)
    var showDouyuLoginSheet by mutableStateOf(false)
    /** 虎牙/抖音/快手网页登录弹层当前平台，null 关闭。 */
    var webLoginPlatform by mutableStateOf<Platform?>(null)
    var showSyncSheet by mutableStateOf(false)
    var showCateSheet by mutableStateOf(false)
    var confirmClearRecent by mutableStateOf(false)
    var confirmClearSearchHistory by mutableStateOf(false)
    var showPicker by mutableStateOf(false)
    var biliLoginNonce by androidx.compose.runtime.mutableIntStateOf(0)
    var douyuLoginNonce by androidx.compose.runtime.mutableIntStateOf(0)
    var webLoginNonce by androidx.compose.runtime.mutableIntStateOf(0)

    // Snapshot refresh bookkeeping: one refresh at a time, each streamer at
    // most once per TTL unless the user pulls to refresh, and only a few
    // detail requests in flight so a long followed list cannot stampede
    // the four platform APIs (or starve image downloads).
    private val snapshotRefreshMutex = Mutex()
    private val snapshotRefreshedAt = mutableMapOf<String, Long>()
    private var lastSnapshotRefreshCompletedAt = 0L
    // Snapshot refresh runs in the background past the core wave (pinned +
    // live cards); pull-to-refresh only awaits that core, so the indicator
    // never waits for every followed/recent detail request to finish.
    private val appScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var snapshotRefreshRunning = false
    private var snapshotRefreshCore: Deferred<Unit>? = null
    private val categoryRefreshedAt = mutableMapOf<Platform, Long>()
    private val categoryRefreshing = mutableSetOf<Platform>()
    private val roomLoadsInFlight = mutableSetOf<String>()
    private var roomLoadGeneration = 0
    private val searchCache = mutableMapOf<String, Pair<Long, List<Streamer>>>()
    private val searchMutex = Mutex()
    // Per-platform category / subs cache so switching platforms is instant
    // instead of re-fetching on every switch. Declared here (before init)
    // because persisted caches are restored during init.
    private val categoryCache = mutableStateMapOf<Platform, List<CategoryGroup>>()
    private val subsCache = mutableStateMapOf<String, List<Category>>()
    // Per category key room cache: switching back shows the last list immediately.
    val roomCache = mutableStateMapOf<String, List<Streamer>>()

    /** Old demo rows had roomIds like "douyu-3-123456". Real ids can also
     * contain '-' (Kuaishou handles), so match the demo shape exactly. */
    private fun isLegacyDemoKey(key: String): Boolean {
        val rid = key.substringAfter(":", "")
        return rid.matches(Regex("[a-z]+-\\d+-\\d+"))
    }

    init {
        runCatching {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                // runCatching must wrap the body, not just launch(): an
                // exception inside a bare launch is uncaught and kills
                // the process right after opening.
                runCatching {
                    api
                    // Douyu login state lasts about 7 days; renew via
                    // passport safeAuth once at startup (no-op logged out).
                    api.refreshDouyuCookie()
                }
            }
        }
        dockPref = runCatching { DockPref.valueOf(prefs.getString("dock", "STANDARD")!!) }.getOrDefault(DockPref.STANDARD)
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
        danmuBlockedUsers.clear()
        danmuBlockedUsers.addAll(prefs.getString("danmu_block_users", "")!!.split("|").filter { it.isNotBlank() })
        dmSpeed = prefs.getFloat("dm_speed", 1f)
        dmMerge = prefs.getBoolean("dm_merge", true)
        dmPowerSave = prefs.getBoolean("dm_power_save", false)
        dmColorful = prefs.getBoolean("dm_colorful", false)
        dmBackdrop = prefs.getBoolean("dm_backdrop", true)
        autoHeal = prefs.getBoolean("auto_heal", true)
        autoSwitchLine = prefs.getBoolean("auto_switch_line", true)
        liveNotify = prefs.getBoolean("live_notify", false)
        liveNotifySpecialOnly = prefs.getBoolean("live_notify_special_only", false)
        runCatching {
            val obj = JSONObject(prefs.getString("remarks", "{}")!!)
            for (k in obj.keys()) remarks[k] = obj.optString(k)
        }
        useRealStream = prefs.getBoolean("use_real_stream", true)
        // Cards first, network second: restore the last known streamer
        // snapshots (name/title/platform/live state/avatar/cover) and the
        // last platform lists before the first frame, then refresh them in
        // the background. Nothing below blocks composition.
        loadPersistedStreamerSnapshots()
        loadPersistedListCaches()
        ensureSnapshotPlaceholders()
        prefetchStreamerImages(snapshotPriorityOrder(snapshotStreamersInDisplayOrder()))
        CoroutineScope(Dispatchers.Main).launch {
            runCatching { refreshSnapshots(force = false) }
        }
    }


    fun persist() {
        prefs.edit()
            .putString("dock", dockPref.name)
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
            .putStringSet("special_followed", specialFollowed.toSet())
            .putString("remarks", JSONObject(remarks as Map<*, *>).toString())
            .putBoolean("live_notify", liveNotify)
            .putBoolean("live_notify_special_only", liveNotifySpecialOnly)
            .putString("pinned_ordered", pinned.joinToString("\n"))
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
            .putString("danmu_block_users", danmuBlockedUsers.joinToString("|"))
            .putFloat("dm_speed", dmSpeed)
            .putBoolean("dm_merge", dmMerge)
            .putBoolean("dm_power_save", dmPowerSave)
            .putBoolean("dm_colorful", dmColorful)
            .putBoolean("dm_backdrop", dmBackdrop)
            .putBoolean("auto_heal", autoHeal)
            .putBoolean("auto_switch_line", autoSwitchLine)
            .putBoolean("use_real_stream", useRealStream)
            .putString("streamer_snapshots", encodeStreamerSnapshots())
            .apply()
    }

    // ---- Streamer snapshot cache (home / recent / pinned) ----
    // Followed/recent/pinned used to persist only keys, so after a restart
    // every card waited for a per-streamer detail request (serially!) before
    // its name/title/cover/avatar existed at all. Snapshots are now stored
    // and restored before the first frame; the network only refreshes them.

    private fun snapshotKeysInDisplayOrder(): List<String> =
        (recent.toList() + pinned.toList() + followed.toList()).distinct()

    private fun snapshotStreamersInDisplayOrder(): List<Streamer> =
        snapshotKeysInDisplayOrder().mapNotNull { key -> rooms.firstOrNull { it.key == key } }

    private fun streamerToJson(s: Streamer): JSONObject = JSONObject()
        .put("platform", s.platform.name)
        .put("roomId", s.roomId)
        .put("name", s.name)
        .put("title", s.title)
        .put("viewer", s.viewer)
        .put("isLive", s.isLive)
        .put("tag", s.tag)
        .put("avatar", s.avatar ?: JSONObject.NULL)
        .put("cover", s.cover ?: JSONObject.NULL)

    private fun streamerFromJson(obj: JSONObject): Streamer? {
        val platform = Platform.entries.firstOrNull { it.name == obj.optString("platform") } ?: return null
        val roomId = obj.optString("roomId").trim()
        if (roomId.isBlank()) return null
        return Streamer(
            platform = platform,
            roomId = roomId,
            name = obj.optString("name").ifBlank { roomId },
            title = obj.optString("title"),
            viewer = obj.optString("viewer"),
            isLive = obj.optBoolean("isLive", false),
            tag = obj.optString("tag"),
            avatar = obj.optString("avatar").takeIf { it.isNotBlank() && it != "null" },
            cover = obj.optString("cover").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    private fun encodeStreamerSnapshots(): String {
        val keep = snapshotKeysInDisplayOrder().toSet()
        val array = JSONArray()
        for (s in rooms) if (s.key in keep) array.put(streamerToJson(s))
        return array.toString()
    }

    private fun loadPersistedStreamerSnapshots() {
        val raw = prefs.getString("streamer_snapshots", null) ?: return
        val keep = snapshotKeysInDisplayOrder().toSet()
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val s = streamerFromJson(array.optJSONObject(i) ?: continue) ?: continue
                if (s.key in keep && rooms.none { it.key == s.key }) rooms.add(s)
            }
        }
    }

    /** Every followed/recent/pinned key gets a card immediately, even before its first detail response. */
    private fun ensureSnapshotPlaceholders() {
        for (key in snapshotKeysInDisplayOrder()) {
            if (rooms.any { it.key == key }) continue
            val platform = Platform.entries.firstOrNull { it.name == key.substringBefore(":") } ?: continue
            val rid = key.substringAfter(":", "")
            if (rid.isNotBlank()) rooms.add(Streamer(platform, rid, rid, "", "", false, ""))
        }
    }

    /**
     * Merge a fresh list/search/detail result into the known pool without
     * losing already-known card info when the fresh payload omits a field
     * (several search/list payloads have no cover, for example). Returns the
     * merged streamer so lists can display the completed card at once.
     */
    private fun mergeStreamer(fresh: Streamer): Streamer {
        val idx = rooms.indexOfFirst { it.key == fresh.key }
        if (idx < 0) {
            val withMeta = fresh.copy(
                remark = remarks[fresh.key].orEmpty(),
                special = fresh.key in specialFollowed,
            )
            rooms.add(withMeta)
            return withMeta
        }
        val old = rooms[idx]
        val merged = fresh.copy(
            name = fresh.name.takeIf { it.isNotBlank() && it != fresh.roomId } ?: old.name,
            title = fresh.title.ifBlank { old.title },
            viewer = fresh.viewer.ifBlank { old.viewer },
            tag = fresh.tag.ifBlank { old.tag },
            avatar = fresh.avatar?.takeIf { it.isNotBlank() } ?: old.avatar,
            cover = fresh.cover?.takeIf { it.isNotBlank() } ?: old.cover,
            remark = remarks[fresh.key].orEmpty(),
            special = fresh.key in specialFollowed,
        )
        if (merged != old) rooms[idx] = merged
        return merged
    }

    private fun cleanImageUrl(url: String?): String? =
        url?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("//") }
            ?.let { if (it.startsWith("//")) "https:$it" else it }

    /**
     * Warm Coil's disk/memory cache for card images before they scroll into
     * view. Requests are deduplicated by URL and capped; Coil's own queue
     * limits concurrency, and the diskCacheKey matches RemoteImage so the
     * visible request reuses exactly this download.
     */
    fun prefetchStreamerImages(streamers: List<Streamer>, limit: Int = 32) {
        if (streamers.isEmpty()) return
        runCatching {
            val loader = coil.Coil.imageLoader(localContext)
            val seen = HashSet<String>()
            var queued = 0
            for (s in streamers) {
                if (queued >= limit) break
                val cover = cleanImageUrl(s.cover ?: s.avatar)
                if (cover != null && seen.add("cover:$cover")) {
                    loader.enqueue(
                        coil.request.ImageRequest.Builder(localContext)
                            .data(cover)
                            .diskCacheKey(imageDiskCacheKey(cover))
                            .size(540, 405)
                            .build(),
                    )
                    queued++
                }
                if (queued >= limit) break
                val avatar = cleanImageUrl(s.avatar)
                if (avatar != null && avatar != cover && seen.add("avatar:$avatar")) {
                    loader.enqueue(
                        coil.request.ImageRequest.Builder(localContext)
                            .data(avatar)
                            .diskCacheKey(imageDiskCacheKey(avatar))
                            .size(128, 128)
                            .build(),
                    )
                    queued++
                }
            }
        }
    }

    /** Pull-to-refresh entry point: always re-check followed + recent + pinned. */
    suspend fun refreshFollowed() = refreshSnapshots(force = true)

    /**
     * Home display priority: pinned first, then live, then the rest of the
     * followed list, recent-only cards last. Refreshing in this order means
     * the cards on screen update first even when the followed list is long.
     */
    private fun snapshotPriorityOrder(streamers: List<Streamer>): List<Streamer> {
        val pinnedIndex = pinned.withIndex().associate { it.value to it.index }
        return streamers.sortedWith(
            compareBy<Streamer> { pinnedIndex[it.key] ?: Int.MAX_VALUE }
                .thenByDescending { it.isLive }
                .thenByDescending { it.key in followed },
        )
    }

    private suspend fun refreshSnapshots(force: Boolean) {
        val requestedAt = System.currentTimeMillis()
        var coreToAwait: Deferred<Unit>? = null
        snapshotRefreshMutex.withLock {
            if (snapshotRefreshRunning) {
                // A refresh is already in flight (startup or an earlier
                // pull): join its core wave instead of queueing a second
                // full pass behind it.
                coreToAwait = snapshotRefreshCore
            } else {
                ensureSnapshotPlaceholders()
                // A pull that arrived just after a completed refresh is
                // already satisfied by it; do not run the list again.
                val effectiveForce = force && requestedAt > lastSnapshotRefreshCompletedAt
                val now = System.currentTimeMillis()
                val ttlMs = 2 * 60 * 1000L
                val targets = snapshotPriorityOrder(snapshotStreamersInDisplayOrder().filter { s ->
                    effectiveForce ||
                        now - (snapshotRefreshedAt[s.key] ?: 0L) >= ttlMs ||
                        s.name.isBlank() || s.name == s.roomId ||
                        s.avatar.isNullOrBlank() || s.cover.isNullOrBlank()
                }.distinctBy { it.key })
                if (targets.isEmpty()) {
                    lastSnapshotRefreshCompletedAt = now
                    return
                }
                // Core wave = pinned + live cards (at least one screenful,
                // at most 16). Pull-to-refresh awaits only this wave, with
                // a hard cap, and the rest backfills in the background.
                val coreCount = targets.count { it.key in pinned || it.isLive }
                    .coerceIn(minOf(8, targets.size), minOf(16, targets.size))
                val core = CompletableDeferred<Unit>()
                snapshotRefreshRunning = true
                snapshotRefreshCore = core
                coreToAwait = core
                appScope.launch {
                    var changed = false
                    try {
                        // Detail endpoints are per-streamer on all four
                        // platforms (no batch snapshot API usable with only
                        // a room id), so run them in parallel and apply each
                        // result as soon as it lands. Eight in flight across
                        // four platforms stays gentle on each API; a single
                        // slow streamer is capped at 8s instead of holding a
                        // permit for the HTTP client's full 15s timeout.
                        val gate = Semaphore(8)
                        val jobs = targets.map { s ->
                            launch {
                                gate.withPermit {
                                    try {
                                        val snapshot = withTimeoutOrNull(8_000L) {
                                            runCatching { api.fetchFollowedSnapshot(s) }.getOrNull()
                                        }
                                        if (snapshot != null) {
                                            val oldCover = rooms.firstOrNull { it.key == s.key }?.cover
                                            val oldAvatar = rooms.firstOrNull { it.key == s.key }?.avatar
                                            val merged = mergeStreamer(snapshot)
                                            changed = true
                                            // Only prefetch images that actually
                                            // changed; re-queueing unchanged
                                            // covers steals bandwidth from the
                                            // detail requests still in flight.
                                            if (merged.cover != oldCover || merged.avatar != oldAvatar) {
                                                prefetchStreamerImages(listOf(merged), limit = 2)
                                            }
                                        }
                                    } finally {
                                        snapshotRefreshedAt[s.key] = System.currentTimeMillis()
                                    }
                                }
                            }
                        }
                        launch {
                            jobs.take(coreCount).forEach { it.join() }
                            core.complete(Unit)
                        }
                        jobs.forEach { it.join() }
                        lastSnapshotRefreshCompletedAt = System.currentTimeMillis()
                        if (changed) persist()
                    } finally {
                        core.complete(Unit)
                        snapshotRefreshMutex.withLock {
                            snapshotRefreshRunning = false
                            snapshotRefreshCore = null
                        }
                    }
                }
            }
        }
        // The indicator ends when the core wave lands, or after 3s at the
        // latest; remaining cards keep updating behind it. The startup
        // refresh (force = false) never blocks its caller at all.
        if (force) {
            withTimeoutOrNull(3_000L) { coreToAwait?.await() }
        }
    }

    /** Pending toast (sequence to text); the sequence makes a repeated
     * identical message retrigger instead of being swallowed. */
    var pendingSnackbar by mutableStateOf<Pair<Long, String>?>(null)
    private var toastSeq = 0L

    fun toast(msg: String) {
        pendingSnackbar = ++toastSeq to msg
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
    fun isBlockedDanmaku(text: String, user: String = ""): Boolean {
        if (user.isNotBlank() && danmuBlockedUsers.any { it.equals(user.trim(), ignoreCase = true) }) return true
        if (danmuBlockKeywords.isEmpty()) return false
        val low = text.lowercase()
        return danmuBlockKeywords.any { low.contains(it.lowercase()) }
    }
    fun blockDanmakuUser(user: String) {
        val v = user.trim()
        if (v.isEmpty() || danmuBlockedUsers.any { it.equals(v, ignoreCase = true) }) return
        danmuBlockedUsers.add(v)
        persist()
        toast("已屏蔽用户 $v")
    }
    fun unblockDanmakuUser(user: String) {
        danmuBlockedUsers.remove(user)
        persist()
    }

    fun isFollowed(s: Streamer) = s.key in followed
    fun toggleFollow(s: Streamer) {
        if (s.key in followed) {
            followed.remove(s.key)
            pinned.remove(s.key)
            specialFollowed.remove(s.key)
            toast("已取消关注")
        } else {
            followed.add(s.key)
            // Keep the card snapshot we already have so home can show it
            // immediately after a restart instead of re-fetching details.
            mergeStreamer(s)
            toast("已关注")
        }
        persist()
    }
    fun followState(s: Streamer): FollowState = when {
        s.key in specialFollowed -> FollowState.SPECIAL
        s.key in followed -> FollowState.FOLLOWED
        else -> FollowState.NONE
    }

    fun setFollowState(s: Streamer, target: FollowState) {
        when (target) {
            FollowState.NONE -> {
                followed.remove(s.key); pinned.remove(s.key); specialFollowed.remove(s.key)
                toast("已取消关注")
            }
            FollowState.FOLLOWED -> {
                if (s.key !in followed) followed.add(s.key)
                specialFollowed.remove(s.key)
                mergeStreamer(s)
                toast("已关注")
            }
            FollowState.SPECIAL -> {
                if (s.key !in followed) followed.add(s.key)
                if (s.key !in specialFollowed) specialFollowed.add(s.key)
                mergeStreamer(s)
                toast("已设为特别关注")
            }
        }
        // Refresh the pooled card so star/remark state shows at once.
        val idx = rooms.indexOfFirst { it.key == s.key }
        if (idx >= 0) rooms[idx] = rooms[idx].copy(special = s.key in specialFollowed)
        if (currentStreamer?.key == s.key) {
            currentStreamer = currentStreamer?.copy(special = s.key in specialFollowed)
        }
        persist()
    }

    fun setRemark(s: Streamer, remark: String) {
        val v = remark.trim()
        if (v.isEmpty()) remarks.remove(s.key) else remarks[s.key] = v
        val idx = rooms.indexOfFirst { it.key == s.key }
        if (idx >= 0) rooms[idx] = rooms[idx].copy(remark = v)
        if (currentStreamer?.key == s.key) currentStreamer = currentStreamer?.copy(remark = v)
        persist()
        toast(if (v.isEmpty()) "已清除备注" else "备注已保存")
    }

    /** Parse a live-room link from any of the five platforms and open it.
     * Returns true when the link was recognised. */
    fun openLink(raw: String): Boolean {
        val parsed = parseLiveLink(raw) ?: return false
        val (platform, roomId) = parsed
        val known = rooms.firstOrNull { it.platform == platform && it.roomId == roomId }
        val streamer = known ?: Streamer(
            platform = platform, roomId = roomId, name = roomId,
            title = "", viewer = "", isLive = true, tag = "",
        )
        openPlayer(streamer)
        // Fill in name/title/avatar behind the player.
        appScope.launch {
            runCatching { api.fetchFollowedSnapshot(streamer) }.getOrNull()?.let { fresh ->
                val merged = mergeStreamer(fresh)
                if (currentStreamer?.key == merged.key) currentStreamer = merged
                persist()
            }
        }
        return true
    }

    fun togglePinned(s: Streamer) {
        if (s.key in pinned) {
            pinned.remove(s.key)
            toast("已取消置顶")
        } else {
            if (s.key !in followed) followed.add(s.key)
            pinned.add(s.key)
            mergeStreamer(s)
            toast("已置顶")
        }
        persist()
    }

    fun setPinnedOrder(list: List<String>) {
        pinned.clear(); pinned.addAll(list); persist()
    }

    // ---- LAN import/share (upstream dtv_mobile sync) ----

    /** Followed streamers with the best snapshot we have, for export. */
    fun followedSnapshots(): List<Streamer> = followed.map { key ->
        rooms.firstOrNull { it.key == key }
            ?: Streamer(
                platform = Platform.entries.firstOrNull { it.name == key.substringBefore(":") } ?: Platform.DOUYU,
                roomId = key.substringAfter(":", ""),
                name = key.substringAfter(":", ""),
                title = "", viewer = "", isLive = false, tag = "",
            )
    }.filter { it.roomId.isNotBlank() }

    /**
     * Incremental import merge, same rule as upstream: only add follows and
     * block keywords that are not already here, never remove anything.
     * Returns (added follows, added keywords).
     */
    fun mergeImportedSync(
        streamers: List<Streamer>,
        keywords: List<String>,
        specialKeys: List<String> = emptyList(),
        importedRemarks: Map<String, String> = emptyMap(),
        blockedUsers: List<String> = emptyList(),
    ): Pair<Int, Int> {
        var addedFollows = 0
        for (s in streamers) {
            mergeStreamer(s)
            if (s.key !in followed) {
                followed.add(s.key)
                addedFollows++
            }
        }
        var addedKeywords = 0
        for (k in keywords) {
            val v = k.trim()
            if (v.isNotEmpty() && v !in danmuBlockKeywords) {
                danmuBlockKeywords.add(v)
                addedKeywords++
            }
        }
        var changed = addedFollows > 0 || addedKeywords > 0
        for (key in specialKeys) {
            if (key in followed && key !in specialFollowed) {
                specialFollowed.add(key)
                changed = true
            }
        }
        for ((key, remark) in importedRemarks) {
            if (key in followed && remarks[key].isNullOrBlank() && remark.isNotBlank()) {
                remarks[key] = remark
                changed = true
            }
        }
        for (user in blockedUsers) {
            if (user.isNotBlank() && danmuBlockedUsers.none { it.equals(user, ignoreCase = true) }) {
                danmuBlockedUsers.add(user)
                changed = true
            }
        }
        if (changed) {
            persist()
            ensureSnapshotPlaceholders()
            prefetchStreamerImages(snapshotPriorityOrder(snapshotStreamersInDisplayOrder()))
            appScope.launch { runCatching { refreshSnapshots(force = false) } }
        }
        return addedFollows to addedKeywords
    }
    fun openPlayer(s: Streamer) {
        playerReturnScreen = if (screen == Screen.PLAYER) Screen.PLATFORM else screen
        DebugLog.append(localContext, "openPlayer ${s.key} ${s.name}")
        currentStreamer = mergeStreamer(s)
        miniStreamer = null
        recent.remove(s.key)
        recent.add(0, s.key)
        updateContinueShortcut(currentStreamer ?: s)
        while (recent.size > 20) recent.removeAt(recent.lastIndex)
        persist()
        screen = Screen.PLAYER
    }
    /** Keep the launcher "继续观看" dynamic shortcut labelled with the
     * most recent streamer. */
    private fun updateContinueShortcut(s: Streamer) {
        runCatching {
            val manager = localContext.getSystemService(android.content.pm.ShortcutManager::class.java)
                ?: return
            val intent = android.content.Intent(localContext, MainActivity::class.java).apply {
                action = android.content.Intent.ACTION_VIEW
                putExtra(MainActivity.EXTRA_SHORTCUT_ACTION, "continue")
            }
            val shortcut = android.content.pm.ShortcutInfo.Builder(localContext, "continue")
                .setShortLabel("继续观看")
                .setLongLabel("继续观看 ${s.displayName}")
                .setIcon(android.graphics.drawable.Icon.createWithResource(localContext, R.drawable.ic_launcher))
                .setIntent(intent)
                .build()
            manager.dynamicShortcuts = listOf(shortcut)
        }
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
    }    suspend fun loadDouyuSubs(cate2Id: String) {
        // 上游按 cate2Id 变化重新拉三级分类；这里缓存只作即时占位，
        // 每次都后台刷新，避免整场会话停留在旧三级列表。
        val switched = cachedSubsCate != cate2Id
        cachedSubsCate = cate2Id
        val cached = subsCache[cate2Id]
        if (cached != null) {
            remoteSubs.clear(); remoteSubs.addAll(cached)
        } else if (switched) {
            // 切到没有缓存的二级分类时先清掉上一个分类的三级，
            // 不能让旧三级挂在新二级下面显示/取流。
            remoteSubs.clear()
        }
        subsLoading = true
        try {
            val subs = api.fetchDouyuThreeCateList(cate2Id)
            if (subs.isNotEmpty()) subsCache[cate2Id] = subs
            // 快速切换时慢响应不能覆盖当前分类的三级列表。
            if (cachedSubsCate == cate2Id) {
                remoteSubs.clear()
                remoteSubs.addAll(subs)
            }
        } catch (_: Throwable) {
            if (cachedSubsCate == cate2Id && cached == null) remoteSubs.clear()
        } finally {
            if (cachedSubsCate == cate2Id) subsLoading = false
        }
    }

    var cachedSubsCate by mutableStateOf<String?>(null)

    // ---- Persisted platform list caches ----
    // Categories and first-page room lists survive restart so a platform
    // page can show real cards (with cover/avatar URLs) immediately and
    // refresh behind them, instead of waiting for category + list requests
    // in series on every cold start.

    private fun loadPersistedListCaches() {
        runCatching {
            val raw = prefs.getString("category_cache", null) ?: return@runCatching
            val root = JSONObject(raw)
            for (platform in Platform.entries) {
                val groupsArray = root.optJSONArray(platform.name) ?: continue
                val groups = mutableListOf<CategoryGroup>()
                for (i in 0 until groupsArray.length()) {
                    val g = groupsArray.optJSONObject(i) ?: continue
                    val catesArray = g.optJSONArray("cates") ?: JSONArray()
                    val cates = mutableListOf<Category>()
                    for (j in 0 until catesArray.length()) {
                        val c = catesArray.optJSONObject(j) ?: continue
                        val subsArray = c.optJSONArray("subs") ?: JSONArray()
                        val subs = (0 until subsArray.length()).map { subsArray.optString(it) }
                        cates.add(Category(c.optString("name"), subs, c.optString("id", c.optString("name")), c.optString("extra")))
                    }
                    if (cates.isNotEmpty()) groups.add(CategoryGroup(g.optString("name"), cates, g.optString("id", g.optString("name"))))
                }
                if (groups.isNotEmpty()) categoryCache[platform] = groups
            }
        }
        runCatching {
            val raw = prefs.getString("room_list_cache", null) ?: return@runCatching
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val array = root.optJSONArray(key) ?: continue
                val list = mutableListOf<Streamer>()
                for (i in 0 until array.length()) {
                    streamerFromJson(array.optJSONObject(i) ?: continue)?.let { list.add(it) }
                }
                if (list.isNotEmpty()) roomCache[key] = list
            }
            while (roomCache.size > 12) roomCache.remove(roomCache.keys.first())
        }
    }

    private fun persistListCaches() {
        runCatching {
            val categoryRoot = JSONObject()
            for ((platform, groups) in categoryCache) {
                val groupsArray = JSONArray()
                for (g in groups) {
                    val catesArray = JSONArray()
                    for (c in g.cates) {
                        catesArray.put(
                            JSONObject()
                                .put("name", c.name)
                                .put("subs", JSONArray(c.subs))
                                .put("id", c.id)
                                .put("extra", c.extra),
                        )
                    }
                    groupsArray.put(JSONObject().put("name", g.name).put("id", g.id).put("cates", catesArray))
                }
                categoryRoot.put(platform.name, groupsArray)
            }
            val roomRoot = JSONObject()
            for ((key, list) in roomCache) {
                val array = JSONArray()
                // First page only: enough to paint instantly on restart
                // without turning SharedPreferences into a room database.
                for (s in list.take(30)) array.put(streamerToJson(s))
                roomRoot.put(key, array)
            }
            prefs.edit()
                .putString("category_cache", categoryRoot.toString())
                .putString("room_list_cache", roomRoot.toString())
                .apply()
        }
    }

    private fun scheduleCategoryRefresh(platform: Platform) {
        val now = System.currentTimeMillis()
        if (platform in categoryRefreshing) return
        if (now - (categoryRefreshedAt[platform] ?: 0L) < 10 * 60 * 1000L) return
        categoryRefreshing.add(platform)
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val groups = runCatching { api.fetchCategoryGroups(platform) }.getOrNull()
                if (!groups.isNullOrEmpty()) {
                    categoryCache[platform] = groups
                    categoryRefreshedAt[platform] = System.currentTimeMillis()
                    persistListCaches()
                    if (cachedPlatform == platform) {
                        remoteCategories.clear()
                        remoteCategories.addAll(groups)
                    }
                }
            } finally {
                categoryRefreshing.remove(platform)
            }
        }
    }

    suspend fun ensureCategories(platform: Platform) {
        if (remoteCategories.isNotEmpty() && cachedPlatform == platform) {
            scheduleCategoryRefresh(platform)
            return
        }
        cachedPlatform = platform
        categoryCache[platform]?.let { cached ->
            if (cached.isNotEmpty()) {
                // Show stored categories now, refresh behind them.
                remoteCategories.clear(); remoteCategories.addAll(cached)
                remoteLoading = false
                scheduleCategoryRefresh(platform)
                return
            }
        }
        remoteLoading = true
        remoteError = null
        try {
            val groups = api.fetchCategoryGroups(platform)
            if (groups.isNotEmpty()) {
                categoryCache[platform] = groups
                categoryRefreshedAt[platform] = System.currentTimeMillis()
                persistListCaches()
            }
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
        val requestKey = "${cacheKey ?: platform.name}|${group.id}|${cate.id}|${sub?.id}|$offset|$reset"
        if (!roomLoadsInFlight.add(requestKey)) return
        val generation = if (reset) ++roomLoadGeneration else roomLoadGeneration
        try {
            // Show the cached list right away when coming back to a
            // category/platform (or after restart), then refresh behind it.
            var shownCached = false
            if (reset && cacheKey != null) {
                val cached = roomCache[cacheKey]
                if (!cached.isNullOrEmpty()) {
                    shownCached = true
                    remoteRooms.clear(); remoteRooms.addAll(cached)
                    for (r in cached) if (rooms.none { it.key == r.key }) rooms.add(r)
                    prefetchStreamerImages(cached)
                }
            }
            remoteLoading = true
            remoteError = null
            val rawList = api.fetchRooms(platform, group, cate, sub, offset, 30)
            // A newer category selection superseded this request; its
            // response must not overwrite the newer list.
            if (generation != roomLoadGeneration) return
            // Complete each card with already-known info (a list payload may
            // omit cover/avatar) and update the shared pool in place.
            val list = rawList.distinctBy { it.key }.map { mergeStreamer(it) }
            if (reset) {
                // Keep showing the cached page if the refresh came back
                // empty (platform APIs swallow errors into empty lists).
                if (list.isEmpty() && shownCached) return
                remoteRooms.clear()
            }
            val existing = remoteRooms.mapTo(HashSet()) { it.key }
            val fresh = list.filter { existing.add(it.key) }
            // End of list / duplicate page: stop instead of re-adding,
            // re-persisting and re-laying-out on every bottom hit.
            if (!reset && fresh.isEmpty()) return
            remoteRooms.addAll(fresh.take((300 - remoteRooms.size).coerceAtLeast(0)))
            // rooms/roomCache grew without bound while browsing categories;
            // every filter/none scan and recomposition got slower until
            // taps froze. Keep followed/pinned/recent, cap the rest.
            if (rooms.size > 600) {
                val keep = followed + pinned + recent
                rooms.removeAll { it.key !in keep && rooms.size > 600 }
            }
            if (cacheKey != null && remoteRooms.isNotEmpty()) {
                roomCache[cacheKey] = remoteRooms.toList()
                while (roomCache.size > 12) roomCache.remove(roomCache.keys.first())
                persistListCaches()
            }
            prefetchStreamerImages(fresh)
            persist()
        } catch (t: Throwable) {
            if (generation == roomLoadGeneration) remoteError = t.message ?: "加载直播列表失败"
        } finally {
            roomLoadsInFlight.remove(requestKey)
            if (generation == roomLoadGeneration) remoteLoading = false
        }
    }

    suspend fun searchRemote(platform: Platform?, keyword: String): List<Streamer> {
        val cacheKey = "${platform?.name ?: "ALL"}|${keyword.trim().lowercase()}"
        val now = System.currentTimeMillis()
        searchMutex.withLock {
            searchCache[cacheKey]?.let { (at, cached) ->
                if (now - at < 2 * 60 * 1000L) return cached
            }
        }
        // Api.search queries the four platforms in parallel; results are
        // completed from the known pool and cached briefly so re-entering
        // the same search does not repeat the whole fan-out.
        val list = api.search(platform, keyword).distinctBy { it.key }.map { mergeStreamer(it) }
        searchMutex.withLock {
            searchCache[cacheKey] = System.currentTimeMillis() to list
            while (searchCache.size > 20) searchCache.remove(searchCache.keys.first())
        }
        prefetchStreamerImages(list)
        if (list.any { it.key in followed || it.key in recent || it.key in pinned }) persist()
        return list
    }

    var cachedPlatform by mutableStateOf<Platform?>(null)

    fun visibleRooms(platform: Platform, sel: (Platform) -> CatSel): List<Streamer> {
        val groups = DemoData.tree[platform] ?: return emptyList()
        val cs = sel(platform)
        val group = groups.getOrNull(cs.group) ?: groups.firstOrNull() ?: return emptyList()
        val cate = group.cates.getOrNull(cs.cate) ?: group.cates.firstOrNull() ?: return emptyList()
        val activeTag = if (cs.sub != null && cs.sub > 0) {
            cate.subs.getOrNull(cs.sub)?.takeIf { it != "全部" } ?: cate.name
        } else cate.name
        return rooms.filter { r ->
            r.platform == platform &&
                (group.name == "推荐分区" || r.tag == cate.name || r.tag == activeTag)
        }
    }
}

/** Recognise live-room URLs: douyu.com/{id}, huya.com/{id},
 * live.douyin.com/{id}, live.bilibili.com/{id}, live.kuaishou.com/u/{id}
 * (also bare host/path text pasted from share sheets). */
fun parseLiveLink(raw: String): Pair<Platform, String>? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    val patterns = listOf(
        Platform.KUAISHOU to Regex("""(?:live\.)?kuaishou\.com/u/([A-Za-z0-9_\-]+)"""),
        Platform.BILIBILI to Regex("""live\.bilibili\.com/(\d+)"""),
        Platform.DOUYIN to Regex("""live\.douyin\.com/([A-Za-z0-9_\-]+)"""),
        Platform.DOUYU to Regex("""(?:www\.|m\.)?douyu\.com/(\d+)"""),
        Platform.HUYA to Regex("""(?:www\.|m\.)?huya\.com/([A-Za-z0-9_\-]+)"""),
    )
    for ((platform, regex) in patterns) {
        val m = regex.find(text) ?: continue
        val roomId = m.groupValues[1].trim()
        if (roomId.isNotBlank()) return platform to roomId
    }
    return null
}
