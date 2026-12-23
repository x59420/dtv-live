package dtv.mobile.platform.kuaishou

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One playable rendition from a Kuaishou `playUrls` adaptation set. */
data class KuaishouRepresentation(
  val name: String,
  val level: Int,
  val bitrate: Int,
  val url: String,
)

/**
 * Anonymous Kuaishou web session.
 *
 * The live site issues `did`/`clientid` cookies to anonymous visitors;
 * list/search/room/feed calls carry them so the requests look like one
 * browsing session instead of unrelated hits. Cookies are merged from
 * every response (home, room page, APIs) and re-bootstrapped after
 * 30 minutes. Also caches the latest liveStreamId + renditions seen in
 * list payloads per author, so entering a room from a list can start
 * danmaku / fall back for playback without depending solely on the
 * room page (which rate-limits anonymous scraping aggressively).
 */
class KuaishouSessionAndroid(
  private val loginCookieProvider: () -> String? = { null },
) {
  private val mutex = Mutex()
  private val cookies = linkedMapOf<String, String>()
  private var bootstrappedAtMs = 0L

  data class CachedRoom(
    val liveStreamId: String,
    val representations: List<KuaishouRepresentation>,
    val atMs: Long,
  )

  private val roomCache = mutableMapOf<String, CachedRoom>()

  suspend fun ensure(client: HttpClient, force: Boolean = false) {
    val now = System.currentTimeMillis()
    if (!force && cookies.containsKey("did") && now - bootstrappedAtMs < SESSION_TTL_MS) return
    mutex.withLock {
      val now2 = System.currentTimeMillis()
      if (!force && cookies.containsKey("did") && now2 - bootstrappedAtMs < SESSION_TTL_MS) return
      runCatching {
        val resp = client.get("https://live.kuaishou.com/") {
          headers {
            append(HttpHeaders.UserAgent, KUAISHOU_USER_AGENT)
            append("Referer", "https://live.kuaishou.com/")
            cookieHeader()?.let { append(HttpHeaders.Cookie, it) }
          }
        }
        mergeSetCookies(resp.headers.getAll(HttpHeaders.SetCookie).orEmpty())
        resp.bodyAsText()
      }
      if (cookies.containsKey("did")) bootstrappedAtMs = System.currentTimeMillis()
    }
  }

  fun cookieHeader(): String? {
    val anonymous = cookies.entries.takeIf { it.isNotEmpty() }
      ?.joinToString("; ") { "${it.key}=${it.value}" }
    return dtv.mobile.platform.common.WebLoginConfig
      .mergeCookieHeaders(anonymous, loginCookieProvider())
  }

  fun mergeSetCookies(setCookies: List<String>) {
    for (header in setCookies) {
      val pair = header.substringBefore(';').trim()
      val eq = pair.indexOf('=')
      if (eq <= 0) continue
      val name = pair.substring(0, eq).trim()
      val value = pair.substring(eq + 1).trim()
      if (name.isNotBlank() && value.isNotBlank() && value != "deleted") {
        cookies[name] = value
      }
    }
    if (cookies.containsKey("did") && bootstrappedAtMs == 0L) {
      bootstrappedAtMs = System.currentTimeMillis()
    }
  }

  fun primeRoom(authorId: String, liveStreamId: String, representations: List<KuaishouRepresentation>) {
    if (authorId.isBlank() || liveStreamId.isBlank()) return
    synchronized(roomCache) {
      roomCache[authorId] = CachedRoom(liveStreamId, representations, System.currentTimeMillis())
      while (roomCache.size > 64) roomCache.remove(roomCache.keys.first())
    }
  }

  fun cachedRoom(authorId: String, maxAgeMs: Long = ROOM_CACHE_TTL_MS): CachedRoom? =
    synchronized(roomCache) {
      roomCache[authorId]?.takeIf { System.currentTimeMillis() - it.atMs < maxAgeMs }
    }

  companion object {
    const val SESSION_TTL_MS = 30 * 60 * 1000L
    const val ROOM_CACHE_TTL_MS = 10 * 60 * 1000L
  }
}

const val KUAISHOU_USER_AGENT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
const val KUAISHOU_MOBILE_USER_AGENT =
  "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
