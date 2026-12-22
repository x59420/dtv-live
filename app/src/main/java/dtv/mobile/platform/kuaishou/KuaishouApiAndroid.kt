package dtv.mobile.platform.kuaishou

import dtv.mobile.model.Platform
import dtv.mobile.model.Streamer
import dtv.mobile.platform.common.jsonBooleanOrNull
import dtv.mobile.platform.common.jsonLongOrNull
import dtv.mobile.platform.common.jsonObjects
import dtv.mobile.platform.common.jsonStringOrNull
import dtv.mobile.platform.common.objectAt
import dtv.mobile.repo.KuaishouCate1
import dtv.mobile.repo.KuaishouCate2
import dtv.mobile.util.normalizeHttpUrl
import dtv.mobile.util.runSuspendCatching
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import java.net.URLEncoder
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

data class KuaishouRoomDetail(
  val authorId: String,
  val name: String,
  val avatarUrl: String?,
  val title: String,
  val coverUrl: String?,
  val viewerText: String,
  val isLiving: Boolean,
  val liveStreamId: String,
  val representations: List<KuaishouRepresentation>,
  /** False when the room page came back rate-limited / empty. */
  val hasAuthor: Boolean,
)

/**
 * Kuaishou live web APIs (anonymous cookie session, see
 * [KuaishouSessionAndroid]). A streamer's roomId everywhere in the app
 * is the author id (the `/u/{id}` handle); the per-broadcast
 * liveStreamId is resolved from the room page or primed list payloads.
 */
class KuaishouApiAndroid(
  private val client: HttpClient,
  private val session: KuaishouSessionAndroid,
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  private suspend fun getText(
    url: String,
    referer: String = "https://live.kuaishou.com/",
    params: Map<String, String> = emptyMap(),
  ): String {
    session.ensure(client)
    val resp = client.get(url) {
      params.forEach { (k, v) -> parameter(k, v) }
      headers {
        append(HttpHeaders.UserAgent, KUAISHOU_USER_AGENT)
        append(HttpHeaders.Referer, referer)
        append(HttpHeaders.Accept, "application/json, text/plain, */*")
        session.cookieHeader()?.let { append(HttpHeaders.Cookie, it) }
      }
    }
    session.mergeSetCookies(resp.headers.getAll(HttpHeaders.SetCookie).orEmpty())
    return resp.bodyAsText()
  }

  suspend fun postForm(url: String, fields: Map<String, String>, mobile: Boolean = false): String {
    session.ensure(client)
    val body = fields.entries.joinToString("&") { (k, v) ->
      "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
    }
    val resp = client.post(url) {
      headers {
        append(HttpHeaders.UserAgent, if (mobile) KUAISHOU_MOBILE_USER_AGENT else KUAISHOU_USER_AGENT)
        append(HttpHeaders.Referer, "https://live.kuaishou.com/")
        append(HttpHeaders.ContentType, "application/x-www-form-urlencoded")
        session.cookieHeader()?.let { append(HttpHeaders.Cookie, it) }
      }
      setBody(body)
    }
    session.mergeSetCookies(resp.headers.getAll(HttpHeaders.SetCookie).orEmpty())
    return resp.bodyAsText()
  }

  private fun parseObject(text: String): JsonObject? =
    runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

  // ---- categories ----

  suspend fun fetchCategories(): List<KuaishouCate1> = coroutineScope {
    val types = listOf(
      1 to "热门", 2 to "网游", 3 to "单机", 4 to "手游",
      5 to "棋牌", 6 to "娱乐", 7 to "综合", 8 to "文化",
    )
    val groups = types.map { (type, name) ->
      async {
        val cates = runSuspendCatching {
          val text = getText(
            "https://live.kuaishou.com/live_api/category/data",
            params = mapOf("type" to type.toString(), "page" to "1", "size" to "50"),
          )
          val list = parseObject(text)?.objectAt(listOf("data"))?.get("list")
          list.jsonObjects().mapNotNull { item ->
            val id = item["id"].jsonStringOrNull()?.trim().orEmpty()
            val cateName = item["name"].jsonStringOrNull()?.trim().orEmpty()
            if (id.isBlank() || cateName.isBlank()) null else KuaishouCate2(id = id, name = cateName)
          }.distinctBy { it.id }
        }.getOrElse { emptyList() }
        KuaishouCate1(name = name, cate2List = cates)
      }
    }.map { it.await() }.filter { it.cate2List.isNotEmpty() }
    // Landing group backed by home/list so the platform page opens on
    // currently-hot rooms instead of a single game category.
    listOf(
      KuaishouCate1(name = "推荐", cate2List = listOf(KuaishouCate2(id = HOME_CATE_ID, name = "热门直播"))),
    ) + groups
  }

  // ---- room lists ----

  /** [areaId] is a category id, or [HOME_CATE_ID] for the home feed. [page] is 0-based. */
  suspend fun fetchLiveList(areaId: String, page: Int, pageSize: Int): List<Streamer> {
    if (areaId == HOME_CATE_ID) {
      val all = fetchHomeRooms()
      val start = (page.coerceAtLeast(0) * pageSize).coerceAtMost(all.size)
      return all.subList(start, (start + pageSize).coerceAtMost(all.size))
    }
    // Game categories have short numeric ids; entertainment/etc. areas
    // are 7-digit ids served by the non-gameboard endpoint.
    val endpoint = if (areaId.length < 7) "gameboard" else "non-gameboard"
    val text = getText(
      "https://live.kuaishou.com/live_api/$endpoint/list",
      params = mapOf(
        "filterType" to "0",
        "pageSize" to pageSize.toString(),
        "gameId" to areaId,
        "page" to (page.coerceAtLeast(0) + 1).toString(),
      ),
    )
    val list = parseObject(text)?.objectAt(listOf("data"))?.get("list")
    return list.jsonObjects().mapNotNull { parseRoomItem(it) }.distinctBy { it.roomId }
  }

  suspend fun fetchHomeRooms(): List<Streamer> {
    val text = getText("https://live.kuaishou.com/live_api/home/list")
    val groups = parseObject(text)?.objectAt(listOf("data"))?.get("list").jsonObjects()
    val rooms = mutableListOf<Streamer>()
    for (group in groups) {
      for (sub in group["gameLiveInfo"].jsonObjects()) {
        for (item in sub["liveInfo"].jsonObjects()) {
          parseRoomItem(item)?.let { rooms.add(it) }
        }
      }
    }
    return rooms.distinctBy { it.roomId }
  }

  private fun parseRoomItem(item: JsonObject): Streamer? {
    val author = item["author"] as? JsonObject ?: return null
    val authorId = author["id"].jsonStringOrNull()?.trim().orEmpty()
    if (authorId.isBlank()) return null
    val liveStreamId = item["id"].jsonStringOrNull()?.trim().orEmpty()
    val representations = parseRepresentations(item["playUrls"] as? JsonArray)
    if (liveStreamId.isNotBlank()) session.primeRoom(authorId, liveStreamId, representations)
    return Streamer(
      platform = Platform.Kuaishou,
      roomId = authorId,
      name = author["name"].jsonStringOrNull()?.trim().orEmpty().ifBlank { "快手主播" },
      title = item["caption"].jsonStringOrNull()?.trim().orEmpty().ifBlank { "直播中" },
      viewerText = formatWatching(item["watchingCount"].jsonStringOrNull()),
      avatarUrl = normalizeHttpUrl(author["avatar"].jsonStringOrNull()),
      coverUrl = normalizeHttpUrl(item["poster"].jsonStringOrNull()),
      isLive = true,
    )
  }

  // ---- search ----

  suspend fun searchAuthors(keyword: String): List<Streamer> {
    val trimmed = keyword.trim()
    if (trimmed.isEmpty()) return emptyList()
    val text = getText(
      "https://live.kuaishou.com/live_api/search/author",
      params = mapOf("keyword" to trimmed, "page" to "1", "lssid" to ""),
    )
    val list = parseObject(text)?.objectAt(listOf("data"))?.get("list")
    return list.jsonObjects().mapNotNull { author ->
      val authorId = author["id"].jsonStringOrNull()?.trim().orEmpty()
      if (authorId.isBlank()) return@mapNotNull null
      val living = author["living"].jsonBooleanOrNull() ?: false
      Streamer(
        platform = Platform.Kuaishou,
        roomId = authorId,
        name = author["name"].jsonStringOrNull()?.trim().orEmpty().ifBlank { "快手主播" },
        title = if (living) {
          "直播中"
        } else {
          author["description"].jsonStringOrNull()?.lineSequence()?.firstOrNull()?.trim()
            .orEmpty().ifBlank { "未开播" }
        },
        viewerText = "",
        avatarUrl = normalizeHttpUrl(author["avatar"].jsonStringOrNull()),
        coverUrl = null,
        isLive = living,
      )
    }.distinctBy { it.roomId }
  }

  // ---- room detail / playback ----

  suspend fun fetchRoomDetail(authorId: String): KuaishouRoomDetail {
    val id = authorId.trim()
    val cached = session.cachedRoom(id)
    val detail = runSuspendCatching {
      val html = getText("https://live.kuaishou.com/u/$id")
      parseRoomPage(id, html)
    }.getOrNull()
    if (detail != null && (detail.hasAuthor || detail.representations.isNotEmpty())) {
      if (detail.liveStreamId.isNotBlank()) {
        session.primeRoom(id, detail.liveStreamId, detail.representations)
      }
      return detail
    }
    // Room page rate-limited/empty: fall back to what list payloads
    // primed recently so playback and danmaku still work from lists.
    if (cached != null) {
      return KuaishouRoomDetail(
        authorId = id, name = "", avatarUrl = null, title = "", coverUrl = null,
        viewerText = "", isLiving = cached.representations.isNotEmpty(),
        liveStreamId = cached.liveStreamId, representations = cached.representations,
        hasAuthor = false,
      )
    }
    return detail ?: KuaishouRoomDetail(
      authorId = id, name = "", avatarUrl = null, title = "", coverUrl = null,
      viewerText = "", isLiving = false, liveStreamId = "",
      representations = emptyList(), hasAuthor = false,
    )
  }

  private fun parseRoomPage(authorId: String, html: String): KuaishouRoomDetail? {
    val stateJson = extractInitialState(html) ?: return null
    val root = parseObject(stateJson) ?: return null
    val play = root.objectAt(listOf("liveroom"))?.get("playList").jsonObjects().firstOrNull()
      ?: return null
    val author = play["author"] as? JsonObject
    val liveStream = play["liveStream"] as? JsonObject
    val representations = parseRepresentations(liveStream?.get("playUrls") as? JsonArray)
    val isLiving = play["isLiving"].jsonBooleanOrNull() ?: representations.isNotEmpty()
    return KuaishouRoomDetail(
      authorId = author?.get("id").jsonStringOrNull()?.trim().orEmpty().ifBlank { authorId },
      name = author?.get("name").jsonStringOrNull()?.trim().orEmpty(),
      avatarUrl = normalizeHttpUrl(author?.get("avatar").jsonStringOrNull()),
      title = liveStream?.get("caption").jsonStringOrNull()?.trim().orEmpty(),
      coverUrl = normalizeHttpUrl(liveStream?.get("poster").jsonStringOrNull()),
      viewerText = formatWatching(liveStream?.get("watchingCount").jsonStringOrNull()),
      isLiving = isLiving && representations.isNotEmpty(),
      liveStreamId = liveStream?.get("id").jsonStringOrNull()?.trim().orEmpty(),
      representations = representations,
      hasAuthor = author?.get("id").jsonStringOrNull()?.isNotBlank() == true,
    )
  }

  /** Extract `window.__INITIAL_STATE__={...}` with brace balancing (strings/escapes aware). */
  private fun extractInitialState(html: String): String? {
    val marker = "__INITIAL_STATE__"
    val markerAt = html.indexOf(marker)
    if (markerAt < 0) return null
    val start = html.indexOf('{', markerAt)
    if (start < 0) return null
    var depth = 0
    var inString = false
    var escaped = false
    for (i in start until html.length) {
      val c = html[i]
      if (inString) {
        when {
          escaped -> escaped = false
          c == '\\' -> escaped = true
          c == '"' -> inString = false
        }
      } else {
        when (c) {
          '"' -> inString = true
          '{' -> depth++
          '}' -> {
            depth--
            if (depth == 0) return html.substring(start, i + 1)
          }
        }
      }
    }
    return null
  }

  suspend fun fetchRepresentations(authorId: String): List<KuaishouRepresentation> {
    val detail = fetchRoomDetail(authorId)
    if (detail.representations.isEmpty()) {
      error("快手主播未开播或取流失败，请稍后重试")
    }
    return detail.representations
  }

  companion object {
    const val HOME_CATE_ID = "home"

    /** Flatten playUrls[].adaptationSet.representation[], h264 first, best quality first. */
    fun parseRepresentations(playUrls: JsonArray?): List<KuaishouRepresentation> {
      val all = mutableListOf<KuaishouRepresentation>()
      for (playUrl in playUrls.jsonObjects()) {
        val reps = playUrl.objectAt(listOf("adaptationSet"))?.get("representation").jsonObjects()
        for (rep in reps) {
          val url = rep["url"].jsonStringOrNull()?.trim().orEmpty()
          if (url.isBlank()) continue
          if (rep["hidden"].jsonBooleanOrNull() == true) continue
          all.add(
            KuaishouRepresentation(
              name = rep["name"].jsonStringOrNull()?.trim().orEmpty().ifBlank { "默认" },
              level = rep["level"].jsonLongOrNull()?.toInt() ?: 0,
              bitrate = rep["bitrate"].jsonLongOrNull()?.toInt() ?: 0,
              url = url,
            ),
          )
        }
      }
      // Prefer h264 (AVC) renditions: HEVC-in-FLV often renders
      // audio-only through Media3 on Android.
      val h264 = all.filterNot { rep ->
        val u = rep.url.lowercase()
        "hevc" in u || "h265" in u || "265" in rep.name
      }
      val pool = if (h264.isNotEmpty()) h264 else all
      return pool
        .groupBy { it.level }
        .values
        .map { sameLevel -> sameLevel.maxByOrNull { it.bitrate } ?: sameLevel.first() }
        .sortedWith(compareByDescending<KuaishouRepresentation> { it.level }.thenByDescending { it.bitrate })
    }

    /** watchingCount arrives as "1.3万" / "984" / "1.3w" depending on endpoint. */
    fun formatWatching(raw: String?): String {
      val t = raw?.trim().orEmpty()
      if (t.isBlank() || t == "0") return ""
      return t.replace("w", "万").replace("W", "万")
    }
  }
}
