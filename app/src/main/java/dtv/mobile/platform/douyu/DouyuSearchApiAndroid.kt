package dtv.mobile.platform.douyu

import dtv.mobile.model.Streamer
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText

class DouyuSearchApiAndroid(
  private val client: HttpClient,
  private val cookieStore: DouyuCookieStoreAndroid,
) {
  suspend fun searchAnchors(keyword: String): List<Streamer> {
    val trimmed = keyword.trim()
    if (trimmed.isEmpty()) return emptyList()

    val text = client.get("https://www.douyu.com/japi/search/api/searchUser") {
      parameter("kw", trimmed)
      parameter("page", "1")
      parameter("pageSize", "20")
      parameter("filterType", "0")
      headers {
        append("Referer", "https://www.douyu.com/search/")
        // Login cookie (with the stable device id) when logged in.
        append("Cookie", cookieStore.requestCookie())
      }
    }.bodyAsText()

    return DouyuResponseParsers.parseSearchResponse(text)
  }
}
