package com.dtvg.glass

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * LAN import/share, wire-compatible with upstream dtv_mobile / desktop DTV:
 * same kind, version, fixed port, HTTP paths, mDNS service type and payload
 * entries, so this app can import from and share to the upstream apps.
 * Incremental merge only: importing adds follows and danmaku block
 * keywords that are not already here and never removes anything.
 *
 * The upstream server runs on Ktor Server; here a plain ServerSocket
 * answers the same two GET routes so no extra dependency is packaged.
 */
const val LAN_SYNC_KIND = "dtv-lan-sync"
const val LAN_SYNC_VERSION = 1
const val LAN_SYNC_FIXED_PORT = 38999
const val LAN_SYNC_HTTP_PATH = "/dtv-sync"
const val LAN_SYNC_PAYLOAD_PATH = "/dtv-sync/payload"
const val LAN_SYNC_PUSH_PATH = "/dtv-sync/push"
const val LAN_SYNC_DEFAULT_TOKEN = "dtv"
private const val NSD_SERVICE_TYPE = "_dtv-lan-sync._tcp."
private const val LAN_SYNC_MAX_PAYLOAD_CHARS = 5_000_000L

data class LanSyncPeer(val name: String, val host: String, val port: Int, val token: String?) {
    val baseUrl: String get() = "http://$host:$port"
}

data class LanSyncShareInfo(val port: Int, val hosts: List<String>, val token: String) {
    /** First LAN address another device can actually reach. */
    val lanHost: String? get() = hosts.firstOrNull { it != "127.0.0.1" && it != "localhost" }
    fun shareUrl(host: String): String = "http://$host:$port$LAN_SYNC_HTTP_PATH?token=$token"
}

private fun isoTimestamp(): String {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    format.timeZone = TimeZone.getTimeZone("UTC")
    return format.format(Date())
}

// ---------------- payload build / parse ----------------

fun buildLanSyncPayload(state: AppState): JSONObject {
    val followed = JSONArray()
    for (s in state.followedSnapshots()) {
        followed.put(
            JSONObject()
                .put("id", s.roomId)
                .put("platform", s.platform.name)
                .put("nickname", s.name)
                .put("avatarUrl", s.avatar ?: "")
                .put("roomTitle", s.title.ifBlank { JSONObject.NULL })
                .put("currentRoomId", s.roomId)
                .put("liveStatus", if (s.isLive) "LIVE" else "OFFLINE"),
        )
    }
    val keywords = JSONArray()
    for (k in state.danmuBlockKeywords) keywords.put(k)
    val special = JSONArray()
    for (k in state.specialFollowed) special.put(k)
    val blockedUsers = JSONArray()
    for (k in state.danmuBlockedUsers) blockedUsers.put(k)
    val entries = JSONObject()
        .put("followedStreamers", followed.toString())
        .put("danmu_block_keywords", keywords.toString())
        // Extra entries only this app reads; upstream importers ignore
        // unknown entry keys, so wire compatibility is kept.
        .put("dtv_special_followed", special.toString())
        .put("dtv_remarks", JSONObject(state.remarks as Map<*, *>).toString())
        .put("dtv_blocked_users", blockedUsers.toString())
    return JSONObject()
        .put("kind", LAN_SYNC_KIND)
        .put("version", LAN_SYNC_VERSION)
        .put("exportedAt", isoTimestamp())
        .put("source", JSONObject().put("client", "mobile").put("appVersion", "1.1.9"))
        .put("entries", entries)
}

private fun buildLanSyncManifest(payload: JSONObject): JSONObject {
    val entries = payload.optJSONObject("entries") ?: JSONObject()
    fun count(key: String): Int {
        val raw = entries.optString(key)
        if (raw.isBlank()) return 0
        return runCatching { JSONArray(raw).length() }.getOrDefault(0)
    }
    var total = 0
    val keys = entries.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        total += k.length + entries.optString(k).length
    }
    return JSONObject()
        .put("kind", payload.optString("kind", LAN_SYNC_KIND))
        .put("version", payload.optInt("version", LAN_SYNC_VERSION))
        .put("exportedAt", payload.optString("exportedAt"))
        .put("source", payload.optJSONObject("source") ?: JSONObject().put("client", "mobile"))
        .put(
            "summary",
            JSONObject()
                .put("followedStreamers", count("followedStreamers"))
                .put("followFolders", count("followFolders"))
                .put("followListOrder", count("followListOrder"))
                .put("customCategories", count("dtv_custom_categories_v1"))
                .put("totalBytes", total),
        )
}

data class LanSyncImportData(
    val streamers: List<Streamer>,
    val keywords: List<String>,
    val specialKeys: List<String> = emptyList(),
    val remarks: Map<String, String> = emptyMap(),
    val blockedUsers: List<String> = emptyList(),
)

/** Parse + validate an upstream payload. Throws with a plain-words message. */
fun parseLanSyncPayload(raw: String): LanSyncImportData {
    val payload = runCatching { JSONObject(raw) }.getOrElse {
        throw IllegalStateException("对方返回的数据看不懂，不是 DTV 的共享数据")
    }
    val kind = payload.optString("kind")
    require(kind == LAN_SYNC_KIND) { "不支持的同步数据类型：$kind" }
    val version = payload.optInt("version", -1)
    require(version == LAN_SYNC_VERSION) { "不支持的同步协议版本：$version" }
    val entries = payload.optJSONObject("entries") ?: JSONObject()
    var chars = 0L
    val keys = entries.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        chars += k.length + entries.optString(k).length
    }
    require(chars <= LAN_SYNC_MAX_PAYLOAD_CHARS) { "同步数据过大：$chars 字符" }

    val streamers = ArrayList<Streamer>()
    val followedRaw = entries.optString("followedStreamers")
    val followed = runCatching { JSONArray(followedRaw) }.getOrNull()
    if (followed != null && followed.length() > 0) {
        for (i in 0 until followed.length()) {
            val obj = followed.optJSONObject(i) ?: continue
            val platform = Platform.entries.firstOrNull {
                it.name == obj.optString("platform").trim().uppercase()
            } ?: continue
            val roomId = obj.optString("currentRoomId").ifBlank { obj.optString("id") }.trim()
            if (roomId.isBlank()) continue
            streamers.add(
                Streamer(
                    platform = platform,
                    roomId = roomId,
                    name = obj.optString("nickname").ifBlank { roomId },
                    title = obj.optString("roomTitle"),
                    viewer = "",
                    isLive = obj.optString("liveStatus").uppercase() == "LIVE",
                    tag = "",
                    avatar = obj.optString("avatarUrl").takeIf { it.isNotBlank() },
                ),
            )
        }
    } else {
        // Desktop payloads without followedStreamers still carry the keys in
        // follow folders / follow list order; upstream imports those too.
        val seen = HashSet<String>()
        fun addKey(platformRaw: String, idRaw: String) {
            val platform = Platform.entries.firstOrNull {
                it.name == platformRaw.trim().uppercase()
            } ?: return
            val id = idRaw.trim()
            if (id.isBlank() || !seen.add("${platform.name}:$id")) return
            streamers.add(Streamer(platform, id, id, "", "", true, ""))
        }
        val folders = runCatching { JSONArray(entries.optString("followFolders")) }.getOrNull()
        if (folders != null) {
            for (i in 0 until folders.length()) {
                val ids = folders.optJSONObject(i)?.optJSONArray("streamerIds") ?: continue
                for (j in 0 until ids.length()) {
                    val parts = ids.optString(j).split(":")
                    if (parts.size >= 2) addKey(parts[0], parts[1])
                }
            }
        }
        val order = runCatching { JSONArray(entries.optString("followListOrder")) }.getOrNull()
        if (order != null) {
            for (i in 0 until order.length()) {
                val item = order.optJSONObject(i) ?: continue
                if (item.optString("type") != "streamer") continue
                val data = item.optJSONObject("data") ?: continue
                addKey(data.optString("platform"), data.optString("id"))
            }
        }
    }

    val keywords = ArrayList<String>()
    val kw = runCatching { JSONArray(entries.optString("danmu_block_keywords")) }.getOrNull()
    if (kw != null) for (i in 0 until kw.length()) keywords.add(kw.optString(i))
    fun stringList(key: String): List<String> {
        val arr = runCatching { JSONArray(entries.optString(key)) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }
    val remarks = runCatching {
        val obj = JSONObject(entries.optString("dtv_remarks"))
        obj.keys().asSequence().associateWith { obj.optString(it) }
            .filterValues { it.isNotBlank() }
    }.getOrDefault(emptyMap())
    return LanSyncImportData(
        streamers = streamers,
        keywords = keywords,
        specialKeys = stringList("dtv_special_followed"),
        remarks = remarks,
        blockedUsers = stringList("dtv_blocked_users"),
    )
}

// ---------------- import client ----------------

/**
 * Upstream target normalisation: accepts a bare IP, host:port, or a full
 * share URL (with or without scheme) and returns base URL + token.
 */
fun normalizeImportTarget(input: String): Pair<String, String> {
    val raw = input.trim()
    require(raw.isNotEmpty()) { "请输入共享端 IP 或地址" }
    val withScheme = when {
        raw.contains("://") -> raw
        raw.contains("/") || raw.contains("?") -> "http://$raw"
        raw.contains(":") -> "http://$raw"
        else -> "http://$raw:$LAN_SYNC_FIXED_PORT"
    }
    val url = URL(withScheme)
    val token = url.query?.split("&")?.firstNotNullOfOrNull { part ->
        val kv = part.split("=", limit = 2)
        if (kv.size == 2 && kv[0] == "token" && kv[1].isNotBlank()) kv[1] else null
    } ?: LAN_SYNC_DEFAULT_TOKEN
    val port = if (url.port > 0) url.port else LAN_SYNC_FIXED_PORT
    return "http://${url.host}:$port" to token
}

suspend fun fetchLanSyncPayload(baseUrl: String, token: String): LanSyncImportData =
    withContext(Dispatchers.IO) {
        val url = URL("$baseUrl$LAN_SYNC_PAYLOAD_PATH?token=$token")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 10000
            requestMethod = "GET"
        }
        try {
            val code = conn.responseCode
            if (code != 200) throw IllegalStateException("对方共享端返回了 $code，确认对方已开始共享")
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            parseLanSyncPayload(text)
        } finally {
            conn.disconnect()
        }
    }

// ---------------- share server ----------------

private fun isPrivateIp(addr: InetAddress): Boolean {
    if (addr.isLoopbackAddress) return true
    if (addr is Inet4Address) {
        val b = addr.address
        val b0 = b[0].toInt() and 0xFF
        val b1 = b[1].toInt() and 0xFF
        return b0 == 10 || (b0 == 172 && b1 in 16..31) || (b0 == 192 && b1 == 168) ||
            (b0 == 169 && b1 == 254)
    }
    return addr.isLinkLocalAddress || addr.isSiteLocalAddress
}

private fun lanHosts(): List<String> {
    val out = ArrayList<String>()
    out.add("127.0.0.1")
    out.add("localhost")
    val ifaces = runCatching { Collections.list(NetworkInterface.getNetworkInterfaces()) }
        .getOrDefault(emptyList())
    for (iface in ifaces) {
        val addrs = runCatching { Collections.list(iface.inetAddresses) }.getOrDefault(emptyList())
        for (addr in addrs) {
            if (addr is Inet4Address && !addr.isLoopbackAddress) {
                addr.hostAddress?.let { out.add(it) }
            }
        }
    }
    return out.distinct().sorted()
}

/**
 * One running share server at a time, like upstream. The payload is built
 * when sharing starts; starting again rebuilds it from current data.
 */
object LanSyncShareServer {
    /** Set while sharing: receives pushed payloads （互推） and merges them. */
    @Volatile
    var onPush: ((LanSyncImportData) -> Pair<Int, Int>)? = null
    private val lock = Any()
    private var serverSocket: ServerSocket? = null
    private var worker: Thread? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var info: LanSyncShareInfo? = null

    fun status(): LanSyncShareInfo? = synchronized(lock) { info }

    suspend fun start(context: Context, payload: JSONObject): LanSyncShareInfo =
        withContext(Dispatchers.IO) {
            stop()
            val token = LAN_SYNC_DEFAULT_TOKEN
            val socket = runCatching { ServerSocket(LAN_SYNC_FIXED_PORT) }
                .getOrElse { ServerSocket(0) }
            val port = socket.localPort
            val manifest = buildLanSyncManifest(payload).toString()
            val payloadText = payload.toString()
            val thread = Thread {
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    Thread { handle(client, token, manifest, payloadText) }.apply {
                        isDaemon = true
                        start()
                    }
                }
            }.apply { isDaemon = true; start() }
            val shareInfo = LanSyncShareInfo(port = port, hosts = lanHosts(), token = token)
            synchronized(lock) {
                serverSocket = socket
                worker = thread
                info = shareInfo
            }
            registerMdns(context.applicationContext, port, token)
            shareInfo
        }

    fun stop() {
        val (socket, listener) = synchronized(lock) {
            val s = serverSocket
            val l = registrationListener
            serverSocket = null
            worker = null
            registrationListener = null
            info = null
            s to l
        }
        runCatching { socket?.close() }
        // Listener unregistration needs the manager that registered it; the
        // registration itself is tied to the app process and re-registering
        // the same service replaces it, so a failed unregister is harmless.
        listener?.let { runCatching { lastNsdManager?.unregisterService(it) } }
    }

    private var lastNsdManager: NsdManager? = null

    private fun handle(client: Socket, token: String, manifest: String, payload: String) {
        runCatching {
            client.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine().orEmpty()
            var contentLength = 0
            while (true) {
                val line = reader.readLine()
                if (line.isNullOrEmpty()) break
                if (line.lowercase().startsWith("content-length:")) {
                    contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                }
            }
            val parts = requestLine.split(" ")
            val method = parts.firstOrNull().orEmpty()
            val target = parts.getOrNull(1).orEmpty()
            val path = target.substringBefore("?")
            val query = target.substringAfter("?", "")
            val providedToken = query.split("&").firstNotNullOfOrNull { part ->
                val kv = part.split("=", limit = 2)
                if (kv.size == 2 && kv[0] == "token") kv[1] else null
            }.orEmpty()
            val out = client.getOutputStream()
            fun respond(code: Int, body: String, type: String = "application/json; charset=utf-8") {
                val bytes = body.toByteArray(Charsets.UTF_8)
                val head = "HTTP/1.1 $code ${if (code == 200) "OK" else "Error"}\r\n" +
                    "Content-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                out.write(head.toByteArray(Charsets.UTF_8))
                out.write(bytes)
                out.flush()
            }
            when {
                providedToken != token -> respond(401, "Unauthorized.", "text/plain")
                !isPrivateIp(client.inetAddress) ->
                    respond(403, "Forbidden: non-private network.", "text/plain")
                method == "GET" && path == LAN_SYNC_HTTP_PATH -> respond(200, manifest)
                method == "GET" && path == LAN_SYNC_PAYLOAD_PATH -> respond(200, payload)
                method == "POST" && path == LAN_SYNC_PUSH_PATH -> {
                    val handler = onPush
                    if (handler == null) {
                        respond(503, "对方未开启接收推送", "text/plain; charset=utf-8")
                    } else {
                        val body = CharArray(contentLength.coerceIn(0, 6_000_000))
                        var read = 0
                        while (read < body.size) {
                            val n = reader.read(body, read, body.size - read)
                            if (n < 0) break
                            read += n
                        }
                        val result = runCatching {
                            handler(parseLanSyncPayload(String(body, 0, read)))
                        }
                        result.onSuccess { (follows, keywords) ->
                            respond(
                                200,
                                JSONObject()
                                    .put("addedFollows", follows)
                                    .put("addedKeywords", keywords)
                                    .toString(),
                            )
                        }.onFailure {
                            respond(400, it.message ?: "推送数据看不懂", "text/plain; charset=utf-8")
                        }
                    }
                }
                else -> respond(404, "Not Found", "text/plain")
            }
        }
        runCatching { client.close() }
    }

    private fun registerMdns(context: Context, port: Int, token: String) {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        lastNsdManager = nsdManager
        val model = android.os.Build.MODEL?.ifBlank { null } ?: "android"
        val sanitized = model.lowercase(Locale.ROOT)
            .map { c -> if (c.isLetterOrDigit() || c == '-' || c == '_') c else '-' }
            .joinToString("")
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "dtv-sync-$sanitized-$port"
            serviceType = NSD_SERVICE_TYPE
            this.port = port
            setAttribute("kind", LAN_SYNC_KIND)
            setAttribute("ver", LAN_SYNC_VERSION.toString())
            setAttribute("path", LAN_SYNC_HTTP_PATH)
            setAttribute("token", token)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        synchronized(lock) { registrationListener = listener }
        Handler(Looper.getMainLooper()).post {
            runCatching { nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener) }
        }
    }
}

// ---------------- mDNS discovery ----------------

suspend fun discoverLanSyncPeers(context: Context, timeoutMs: Long = 3000): List<LanSyncPeer> =
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val nsdManager = context.applicationContext
                .getSystemService(Context.NSD_SERVICE) as NsdManager
            val found = ConcurrentHashMap<String, LanSyncPeer>()
            val mainHandler = Handler(Looper.getMainLooper())
            val pending = java.util.ArrayDeque<NsdServiceInfo>()
            val seen = HashSet<String>()
            var resolving = false

            fun resolveNext() {
                if (resolving || !cont.isActive) return
                val next = pending.pollFirst() ?: return
                resolving = true
                val resolveListener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        mainHandler.post { resolving = false; resolveNext() }
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        mainHandler.post {
                            val host = serviceInfo.host?.hostAddress
                            val kind = serviceInfo.attributes["kind"]?.toString(Charsets.UTF_8)
                            val path = serviceInfo.attributes["path"]?.toString(Charsets.UTF_8)
                            if (host != null && kind == LAN_SYNC_KIND && path == LAN_SYNC_HTTP_PATH) {
                                val name = serviceInfo.serviceName ?: host
                                found[name] = LanSyncPeer(
                                    name = name,
                                    host = host,
                                    port = serviceInfo.port,
                                    token = serviceInfo.attributes["token"]?.toString(Charsets.UTF_8),
                                )
                            }
                            resolving = false
                            resolveNext()
                        }
                    }
                }
                runCatching { nsdManager.resolveService(next, resolveListener) }
                    .onFailure { resolving = false; mainHandler.post { resolveNext() } }
            }

            val discoveryListener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { nsdManager.stopServiceDiscovery(this) }
                    if (cont.isActive) {
                        cont.resumeWith(Result.failure(IllegalStateException("局域网搜索失败：$errorCode")))
                    }
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { nsdManager.stopServiceDiscovery(this) }
                }

                override fun onDiscoveryStarted(serviceType: String) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (serviceInfo.serviceType != NSD_SERVICE_TYPE) return
                    mainHandler.post {
                        val name = serviceInfo.serviceName.orEmpty()
                        if (seen.add(name)) {
                            pending.addLast(serviceInfo)
                            resolveNext()
                        }
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            }

            runCatching {
                nsdManager.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
            }.onFailure {
                if (cont.isActive) cont.resumeWith(Result.failure(it))
                return@suspendCancellableCoroutine
            }
            cont.invokeOnCancellation {
                mainHandler.post { runCatching { nsdManager.stopServiceDiscovery(discoveryListener) } }
            }
            mainHandler.postDelayed({
                runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
                if (cont.isActive) cont.resume(found.values.sortedBy { it.name })
            }, timeoutMs.coerceIn(300, 5000))
        }
    }

// ---------------- push client （互推） ----------------

/** Push our payload to a peer that is sharing (its server merges it). */
suspend fun pushLanSyncPayload(baseUrl: String, token: String, payload: JSONObject): Pair<Int, Int> =
    withContext(Dispatchers.IO) {
        val url = URL("$baseUrl$LAN_SYNC_PUSH_PATH?token=$token")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 10000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = runCatching {
                (if (code == 200) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
            }.getOrDefault("")
            if (code != 200) {
                throw IllegalStateException(
                    text.ifBlank { "对方返回了 $code，确认对方已开始共享（新版才支持接收推送）" },
                )
            }
            val obj = runCatching { JSONObject(text) }.getOrNull()
            (obj?.optInt("addedFollows") ?: 0) to (obj?.optInt("addedKeywords") ?: 0)
        } finally {
            conn.disconnect()
        }
    }

// ---------------- encrypted backup ----------------

/**
 * Password-encrypted sync payload (AES-256-GCM, PBKDF2-HMAC-SHA256).
 * Envelope: {kind:"dtv-sync-encrypted", version:1, salt, iv, data}
 * with base64 fields, so WebDAV/cloud copies are not readable plain.
 */
object SyncCrypto {
    const val ENCRYPTED_KIND = "dtv-sync-encrypted"
    private const val ITERATIONS = 120_000

    fun isEncrypted(raw: String): Boolean =
        runCatching { JSONObject(raw).optString("kind") == ENCRYPTED_KIND }.getOrDefault(false)

    private fun key(password: String, salt: ByteArray): javax.crypto.SecretKey {
        val spec = javax.crypto.spec.PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return javax.crypto.spec.SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    fun encrypt(plain: String, password: String): String {
        require(password.isNotBlank()) { "请先填写加密密码" }
        val random = java.security.SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            key(password, salt),
            javax.crypto.spec.GCMParameterSpec(128, iv),
        )
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val b64 = android.util.Base64.NO_WRAP
        return JSONObject()
            .put("kind", ENCRYPTED_KIND)
            .put("version", 1)
            .put("salt", android.util.Base64.encodeToString(salt, b64))
            .put("iv", android.util.Base64.encodeToString(iv, b64))
            .put("data", android.util.Base64.encodeToString(data, b64))
            .toString()
    }

    fun decrypt(raw: String, password: String): String {
        require(password.isNotBlank()) { "这份备份已加密，请填写加密密码" }
        val obj = JSONObject(raw)
        require(obj.optString("kind") == ENCRYPTED_KIND) { "不是加密备份数据" }
        val salt = android.util.Base64.decode(obj.optString("salt"), android.util.Base64.NO_WRAP)
        val iv = android.util.Base64.decode(obj.optString("iv"), android.util.Base64.NO_WRAP)
        val data = android.util.Base64.decode(obj.optString("data"), android.util.Base64.NO_WRAP)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.DECRYPT_MODE,
            key(password, salt),
            javax.crypto.spec.GCMParameterSpec(128, iv),
        )
        return try {
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (t: Throwable) {
            throw IllegalStateException("解密失败，加密密码不对或备份已损坏")
        }
    }
}

// ---------------- WebDAV backup ----------------

/**
 * Minimal WebDAV backup: PUT/GET one JSON file (dtv-sync.json under the
 * given directory URL, or the URL itself when it ends in .json) with
 * HTTP Basic auth. Works with 坚果云 / Nextcloud / NAS WebDAV services.
 */
object WebDavSync {
    fun fileUrl(rawUrl: String): String {
        val url = rawUrl.trim().trimEnd('/')
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "WebDAV 地址要以 http:// 或 https:// 开头"
        }
        return if (url.endsWith(".json")) url else "$url/dtv-sync.json"
    }

    private fun open(url: String, user: String, pass: String, method: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 15000
        conn.requestMethod = method
        if (user.isNotBlank()) {
            val auth = android.util.Base64.encodeToString(
                "$user:$pass".toByteArray(Charsets.UTF_8),
                android.util.Base64.NO_WRAP,
            )
            conn.setRequestProperty("Authorization", "Basic $auth")
        }
        return conn
    }

    suspend fun upload(rawUrl: String, user: String, pass: String, body: String) =
        withContext(Dispatchers.IO) {
            val url = fileUrl(rawUrl)
            fun put(): Int {
                val conn = open(url, user, pass, "PUT")
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                try {
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    return conn.responseCode
                } finally {
                    conn.disconnect()
                }
            }
            var code = put()
            if (code == 404 || code == 409) {
                // Parent collection missing: MKCOL it, then retry once.
                val parent = url.substringBeforeLast('/')
                runCatching {
                    val conn = open(parent, user, pass, "MKCOL")
                    try {
                        conn.responseCode
                    } finally {
                        conn.disconnect()
                    }
                }
                code = put()
            }
            if (code !in 200..299) {
                throw IllegalStateException(
                    when (code) {
                        401, 403 -> "WebDAV 账号或密码不对（$code）"
                        else -> "WebDAV 上传失败（$code），确认地址和目录权限"
                    },
                )
            }
        }

    suspend fun download(rawUrl: String, user: String, pass: String): String =
        withContext(Dispatchers.IO) {
            val conn = open(fileUrl(rawUrl), user, pass, "GET")
            try {
                val code = conn.responseCode
                if (code != 200) {
                    throw IllegalStateException(
                        when (code) {
                            401, 403 -> "WebDAV 账号或密码不对（$code）"
                            404 -> "WebDAV 上还没有备份，先上传一次"
                            else -> "WebDAV 下载失败（$code）"
                        },
                    )
                }
                conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            } finally {
                conn.disconnect()
            }
        }
}
