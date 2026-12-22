package dtv.mobile.platform.kuaishou

import dtv.mobile.platform.common.jsonLongOrNull
import dtv.mobile.platform.common.jsonObjects
import dtv.mobile.platform.common.jsonStringOrNull
import dtv.mobile.platform.danmaku.DeferredDanmakuConnection
import dtv.mobile.repo.DanmakuConnectionException
import dtv.mobile.repo.DanmakuFailure
import dtv.mobile.repo.DanmakuMessage
import dtv.mobile.repo.DanmakuProtocolConnection
import dtv.mobile.repo.DanmakuProtocolConnector
import dtv.mobile.repo.DanmakuProtocolSink
import dtv.mobile.repo.DanmakuTermination
import dtv.mobile.repo.DanmakuTerminationKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * Kuaishou danmaku via the mobile live-feed polling endpoint
 * (`livev.m.chenzhongtech.com/wap/live/feed`, POST liveStreamId+cursor).
 * The response is a JSON string wrapping JSON; it returns the next
 * cursor, the suggested pull interval and comment/gift feeds.
 * Enter/online-count events have no channel in the shared danmaku
 * architecture (DanmakuMessage only), so only comments and gifts are
 * surfaced; gifts render as a plain message like other platforms' text.
 */
class KuaishouDanmakuClientAndroid(
  private val api: KuaishouApiAndroid,
  private val session: KuaishouSessionAndroid,
) : DanmakuProtocolConnector {
  override val watchdogTimeoutMs: Long = 30_000L
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  override suspend fun connect(
    roomId: String,
    sink: DanmakuProtocolSink,
  ): DanmakuProtocolConnection {
    val authorId = roomId.trim()
    val liveStreamId = session.cachedRoom(authorId)?.liveStreamId
      ?: api.fetchRoomDetail(authorId).liveStreamId
    if (liveStreamId.isBlank()) {
      throw DanmakuConnectionException(
        failure = DanmakuFailure.RoomUnavailable,
        message = "快手主播未开播，弹幕不可用",
      )
    }
    sink.onAuthenticating()
    // Validate with a first pull before reporting ready, so failures
    // go through the supervisor's reconnect/backoff path.
    var cursor = ""
    var cycleSeconds = 3L
    val first = poll(liveStreamId, cursor)
    cursor = first.cursor
    cycleSeconds = first.cycleSeconds
    sink.onInbound()
    first.messages.forEach { sink.onMessage(it.copy(roomId = authorId)) }

    val termination = CompletableDeferred<DanmakuTermination>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    scope.launch {
      var failures = 0
      try {
        while (isActive) {
          delay(cycleSeconds.coerceIn(1L, 10L) * 1000L)
          try {
            val page = poll(liveStreamId, cursor)
            failures = 0
            cursor = page.cursor
            cycleSeconds = page.cycleSeconds
            sink.onInbound()
            page.messages.forEach { sink.onMessage(it.copy(roomId = authorId)) }
          } catch (t: CancellationException) {
            throw t
          } catch (t: Throwable) {
            failures++
            sink.onProtocolError()
            if (failures >= 3) {
              termination.complete(
                DanmakuTermination(
                  kind = DanmakuTerminationKind.Failed,
                  failure = DanmakuFailure.Network,
                  detail = t.message,
                ),
              )
              break
            }
          }
        }
      } catch (_: CancellationException) {
        // Closed by supervisor.
      }
    }
    return DeferredDanmakuConnection(
      termination = termination,
      closeAction = { scope.cancel() },
    )
  }

  private data class FeedPage(
    val cursor: String,
    val cycleSeconds: Long,
    val messages: List<DanmakuMessage>,
  )

  private suspend fun poll(liveStreamId: String, cursor: String): FeedPage {
    val urls = listOf(
      "https://livev.m.chenzhongtech.com/wap/live/feed",
      "https://m.gifshow.com/wap/live/feed",
    )
    var lastError: Throwable? = null
    for (url in urls) {
      try {
        val text = api.postForm(
          url,
          mapOf("liveStreamId" to liveStreamId, "cursor" to cursor),
          mobile = true,
        )
        return parseFeed(text, cursor)
      } catch (t: CancellationException) {
        throw t
      } catch (t: Throwable) {
        lastError = t
      }
    }
    throw lastError ?: IllegalStateException("快手弹幕请求失败")
  }

  private fun parseFeed(text: String, previousCursor: String): FeedPage {
    val trimmed = text.trim()
    // The endpoint double-encodes: a JSON string containing JSON.
    val inner = if (trimmed.startsWith("\"")) {
      (runCatching { json.parseToJsonElement(trimmed) }.getOrNull() as? JsonPrimitive)?.content
        ?: trimmed
    } else {
      trimmed
    }
    val root = json.parseToJsonElement(inner).jsonObject
    val result = root["result"].jsonLongOrNull()
    if (result != null && result != 1L) {
      error("快手弹幕接口返回 result=$result")
    }
    val messages = root["liveStreamFeeds"].jsonObjects().mapNotNull { feed ->
      val author = feed["author"] as? JsonObject
      val user = author?.get("userName").jsonStringOrNull()?.trim().orEmpty().ifBlank { "匿名" }
      when (feed["type"].jsonStringOrNull()?.trim()?.lowercase()) {
        "comment" -> {
          val content = feed["content"].jsonStringOrNull()?.trim().orEmpty()
          if (content.isBlank()) null else DanmakuMessage(roomId = "", user = user, content = content)
        }
        "gift" -> {
          val giftName = feed["giftName"].jsonStringOrNull()?.trim()
            ?: feed["name"].jsonStringOrNull()?.trim()
            ?: (feed["gift"] as? JsonObject)?.get("name").jsonStringOrNull()?.trim()
            ?: "礼物"
          val count = feed["count"].jsonLongOrNull()
            ?: feed["comboCount"].jsonLongOrNull()
            ?: feed["giftCount"].jsonLongOrNull()
            ?: 1L
          DanmakuMessage(roomId = "", user = user, content = "送出 $giftName ×$count")
        }
        else -> null
      }
    }
    return FeedPage(
      cursor = root["cursor"].jsonStringOrNull()?.trim().orEmpty().ifBlank { previousCursor },
      cycleSeconds = root["pullCycleSeconds"].jsonLongOrNull() ?: 3L,
      messages = messages,
    )
  }
}
