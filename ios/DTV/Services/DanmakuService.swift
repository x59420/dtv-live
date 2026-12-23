import Compression
import CryptoKit
import Foundation
import JavaScriptCore
import Observation

enum DanmakuPhase: String {
    case connecting = "连接中"
    case authenticating = "认证中"
    case ready = "已连接"
    case reconnecting = "重连中"
    case degraded = "弹幕异常，重连中"
}

/// 五平台弹幕 + 重连监督：哔哩哔哩/斗鱼/虎牙/抖音为 WebSocket，照安卓
/// DanmakuConnectionSupervisor 与各平台 DanmakuClientAndroid 移植；快手为
/// feed 接口轮询（cursor + pullCycleSeconds，见 KuaishouService）。
/// 启动超时 15s、稳定 60s 重置退避、退避 1s→30s 带抖动、
/// 连续 3 次启动失败报 degraded、看门狗 90s、斗鱼 135s（只认入站流量）。
/// 虎牙礼物（WUP 协议）与醒目留言未做：太复杂，只解聊天弹幕。
@MainActor
@Observable
final class DanmakuService {
    var messages: [DanmakuMessage] = []
    /// 礼物/进场小提示（最新在后，界面只露最近几条）。
    var notices: [DanmakuMessage] = []
    /// 在线人数（弹幕通道推送，0 表示还没拿到）。
    var onlineCount = 0
    var phase: DanmakuPhase = .connecting
    var lastError: String?

    private var task: Task<Void, Never>?
    private var activeSocket: DanmakuSocket?
    private var lastInboundAt = Date.distantPast
    private var readyAt: Date?
    private var generation = 0
    private var protocolErrors = 0
    /// 斗鱼礼物目录（gfid -> 名称/图标），进房时异步拉。
    fileprivate var douyuGiftCatalog: [String: (name: String, iconURL: URL?)] = [:]

    func start(_ streamer: Streamer) {
        generation += 1
        stop()
        messages = []
        notices = []
        onlineCount = 0
        phase = .connecting
        lastError = nil
        let currentGeneration = generation
        task = Task { [weak self] in await self?.supervise(streamer, generation: currentGeneration) }
    }

    func stop() {
        generation += 1
        task?.cancel()
        task = nil
        activeSocket?.close()
        activeSocket = nil
    }

    private func supervise(_ streamer: Streamer, generation: Int) async {
        var attempt = 0
        var consecutiveStartupFailures = 0
        var hasConnected = false
        let watchdogTimeout: TimeInterval = streamer.platform == .douyu ? 135 : 90

        while !Task.isCancelled {
            attempt += 1
            phase = (!hasConnected && attempt == 1) ? .connecting : .reconnecting
            lastInboundAt = .distantPast
            readyAt = nil
            let startedAt = Date()

            let session = Task { [weak self] () throws -> Void in
                guard let self else { return }
                try await self.runSession(streamer, generation: generation)
            }
            let watchdog = Task { [weak self] in
                while !Task.isCancelled {
                    try? await Task.sleep(for: .seconds(3))
                    guard let self, !Task.isCancelled else { return }
                    let now = Date()
                    if self.readyAt == nil, now.timeIntervalSince(startedAt) > 15 {
                        self.activeSocket?.close()
                        session.cancel()
                        return
                    }
                    if self.readyAt != nil, self.lastInboundAt != .distantPast,
                       now.timeIntervalSince(self.lastInboundAt) > watchdogTimeout {
                        self.activeSocket?.close()
                        session.cancel()
                        return
                    }
                }
            }

            do {
                try await session.value
                if Task.isCancelled { watchdog.cancel(); return }
                lastError = "弹幕连接已关闭"
            } catch is CancellationError {
                watchdog.cancel()
                session.cancel()
                if Task.isCancelled { return }
                lastError = readyAt == nil ? "弹幕启动超时" : "弹幕看门狗超时"
            } catch {
                if Task.isCancelled { watchdog.cancel(); return }
                lastError = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
            }
            watchdog.cancel()
            activeSocket?.close()
            activeSocket = nil

            let wasReady = readyAt != nil
            if wasReady {
                hasConnected = true
                consecutiveStartupFailures = 0
                if let readyAt, Date().timeIntervalSince(readyAt) >= 60 { attempt = 0 }
            } else {
                consecutiveStartupFailures += 1
                if consecutiveStartupFailures >= 3 { phase = .degraded }
            }
            if phase != .degraded { phase = .reconnecting }
            let exponent = min(max(attempt, 1), 5) - 1
            let base = min(1.0 * pow(2.0, Double(exponent)), 30.0)
            let delay = min(base * Double.random(in: 0.8...1.2), 30.0)
            try? await Task.sleep(for: .seconds(delay))
        }
    }

    // MARK: sink（安卓 DanmakuProtocolSink）

    fileprivate func onAuthenticating() { if readyAt == nil { phase = .authenticating } }
    fileprivate func onInbound() { lastInboundAt = Date() }
    fileprivate func onReady() {
        if readyAt == nil { readyAt = Date() }
        if lastInboundAt == .distantPast { lastInboundAt = Date() }
        phase = .ready
    }
    fileprivate func onProtocolError() {
        protocolErrors += 1
        if protocolErrors >= 5 { phase = .degraded }
    }
    fileprivate func onNotice(user: String, content: String, kind: DanmakuMessage.Kind,
                              iconURL: URL? = nil) {
        onInbound()
        guard !content.isEmpty else { return }
        notices.append(DanmakuMessage(user: user.isEmpty ? "匿名" : user, content: content,
                                      kind: kind, iconURL: iconURL))
        if notices.count > 30 { notices.removeFirst(notices.count - 30) }
    }
    fileprivate func onOnline(_ count: Int) {
        onInbound()
        if count > 0 { onlineCount = count }
    }
    fileprivate func onMessage(user: String, content: String) {
        onInbound()
        guard !content.isEmpty else { return }
        messages.append(DanmakuMessage(user: user.isEmpty ? "匿名" : user, content: content))
        // 省电模式少留历史弹幕，飘屏层也降帧/限条（PlayerView）。
        let cap = UserDefaults.standard.bool(forKey: "danmakuPowerSave") ? 100 : 300
        if messages.count > cap { messages.removeFirst(messages.count - cap) }
    }

    /// 发弹幕：哔哩哔哩 msg/send + csrf；斗鱼同接收 WS 发 chatmessage（照安卓）。
    /// 虎牙/抖音/快手发送协议未接，直接说明不假装能发。
    func sendChat(_ streamer: Streamer, text: String) async throws {
        let content = text.trimmingCharacters(in: .whitespaces)
        guard !content.isEmpty else { throw APIError.unsupported("弹幕不能为空") }
        if streamer.platform == .douyu {
            try await sendDouyuChat(roomId: streamer.roomId, content: content)
            onMessage(user: "我", content: content)
            return
        }
        guard streamer.platform == .bilibili else {
            throw APIError.unsupported("\(streamer.platform.rawValue)发弹幕协议未接；目前哔哩哔哩、斗鱼登录后可发")
        }
        guard let csrf = LoginService.shared.bilibiliCsrf(),
              let cookie = LoginService.shared.bilibiliCookieHeader() else {
            throw APIError.unsupported("先在 More 里扫码登录哔哩哔哩才能发弹幕")
        }
        func encode(_ value: String) -> String {
            var allowed = CharacterSet.alphanumerics
            allowed.insert(charactersIn: "-._~")
            return value.addingPercentEncoding(withAllowedCharacters: allowed) ?? value
        }
        let params: [(String, String)] = [
            ("bubble", "0"), ("msg", content), ("color", "16777215"), ("mode", "1"),
            ("fontsize", "25"), ("rnd", String(Int64(Date().timeIntervalSince1970))),
            ("roomid", streamer.roomId), ("csrf", csrf), ("csrf_token", csrf),
        ]
        let body = params.map { "\($0.0)=\(encode($0.1))" }.joined(separator: "&")
        guard let url = URL(string: "https://api.live.bilibili.com/msg/send") else {
            throw APIError.badURL
        }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.httpBody = Data(body.utf8)
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.setValue(cookie, forHTTPHeaderField: "Cookie")
        request.setValue("https://live.bilibili.com/\(streamer.roomId)", forHTTPHeaderField: "Referer")
        request.setValue("Mozilla/5.0", forHTTPHeaderField: "User-Agent")
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
            throw APIError.http(http.statusCode)
        }
        let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
        guard root.int("code") == 0 else {
            throw APIError.unsupported(root.string("message").isEmpty
                ? "弹幕发送失败（\(root.int("code"))）" : root.string("message"))
        }
        onMessage(user: "我", content: content)
    }

    private func sendDouyuChat(roomId: String, content: String) async throws {
        guard DouyuCookieStore.shared.hasLogin() else {
            throw APIError.unsupported("先在 More 里扫码登录斗鱼才能发弹幕")
        }
        let escaped = content.replacingOccurrences(of: "@", with: "@A")
            .replacingOccurrences(of: "/", with: "@S")
        var request = URLRequest(url: URL(string: "wss://danmuproxy.douyu.com:8506/")!)
        request.setValue(DouyuCookieStore.shared.requestCookie(), forHTTPHeaderField: "Cookie")
        let socket = DanmakuSocket(request: request, protocols: ["binary"])
        socket.resume()
        defer { socket.cancel() }
        try await socket.waitOpen()
        try await socket.send(Self.douyuEncode("type@=loginreq/roomid@=\(roomId)/"))
        try await socket.send(Self.douyuEncode("type@=joingroup/rid@=\(roomId)/gid@=1/"))
        try await socket.send(Self.douyuEncode("type@=chatmessage/rid@=\(roomId)/txt@=\(escaped)/"))
        // 协议无 ack，等 600ms 按成功（照安卓）。
        try? await Task.sleep(for: .milliseconds(600))
    }

    private func runSession(_ streamer: Streamer, generation: Int) async throws {
        switch streamer.platform {
        case .bilibili: try await bilibiliSession(roomId: streamer.roomId)
        case .douyu: try await douyuSession(roomId: streamer.roomId)
        case .huya: try await huyaSession(roomId: streamer.roomId)
        case .douyin: try await douyinSession(webRid: streamer.roomId)
        case .kuaishou: try await kuaishouSession(authorId: streamer.roomId, generation: generation)
        }
    }

    fileprivate func openSocket(_ urlString: String, headers: [String: String] = [:],
                                protocols: [String]? = nil) throws -> DanmakuSocket {
        if Task.isCancelled { throw CancellationError() }
        guard let url = URL(string: urlString) else { throw APIError.badURL }
        var request = URLRequest(url: url)
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        let socket = DanmakuSocket(request: request, protocols: protocols)
        activeSocket = socket
        socket.resume()
        return socket
    }
}

// MARK: - WebSocket 封装

final class DanmakuSocket: NSObject, URLSessionWebSocketDelegate, @unchecked Sendable {
    private var session: URLSession!
    private var task: URLSessionWebSocketTask!
    private var openContinuation: CheckedContinuation<Void, Error>?
    private var opened = false

    init(request: URLRequest, protocols: [String]? = nil) {
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        super.init()
        session = URLSession(configuration: config, delegate: self, delegateQueue: nil)
        // 带 protocols 时也不能丢 request 头（斗鱼 Cookie/抖音 UA 靠它），
        // 协议名手动写进 Sec-WebSocket-Protocol 头。
        var request = request
        if let protocols, !protocols.isEmpty {
            request.setValue(protocols.joined(separator: ", "),
                             forHTTPHeaderField: "Sec-WebSocket-Protocol")
        }
        task = session.webSocketTask(with: request)
        task.maximumMessageSize = 16 * 1024 * 1024
    }
    func urlSession(_ session: URLSession, webSocketTask: URLSessionWebSocketTask,
                    didOpenWithProtocol protocol: String?) {
        opened = true
        openContinuation?.resume()
        openContinuation = nil
    }
    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        if !opened, let error {
            openContinuation?.resume(throwing: error)
            openContinuation = nil
        }
    }
    /// 等握手完成才算连接（斗鱼/虎牙/抖音 ready 时机照安卓 onOpen）。
    func waitOpen() async throws {
        if opened { return }
        try await withCheckedThrowingContinuation { openContinuation = $0 }
    }
    func resume() { task.resume() }
    func cancel() { task.cancel(with: .normalClosure, reason: nil) }
    func send(_ data: Data) async throws { try await task.send(.data(data)) }
    func receive() async throws -> Data {
        switch try await task.receive() {
        case .data(let data): return data
        case .string(let string): return Data(string.utf8)
        @unknown default: return Data()
        }
    }
    func close() {
        task.cancel(with: .normalClosure, reason: nil)
        session.invalidateAndCancel()
    }
}

enum DanmakuHTTP {
    static func json(_ urlString: String, headers: [String: String] = [:]) async throws -> [String: Any] {
        let (data, response) = try await raw(urlString, headers: headers)
        if let response, !(200..<300).contains(response.statusCode) { throw APIError.http(response.statusCode) }
        return (try JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
    }
    static func text(_ urlString: String, headers: [String: String] = [:]) async throws -> String {
        let (data, response) = try await raw(urlString, headers: headers)
        if let response, !(200..<300).contains(response.statusCode) { throw APIError.http(response.statusCode) }
        return String(data: data, encoding: .utf8) ?? ""
    }
    static func raw(_ urlString: String, headers: [String: String] = [:]) async throws -> (Data, HTTPURLResponse?) {
        guard let url = URL(string: urlString) else { throw APIError.badURL }
        var request = URLRequest(url: url)
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        request.applyBilibiliLoginCookie()
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        let session = URLSession(configuration: config)
        defer { session.finishTasksAndInvalidate() }
        let (data, response) = try await session.data(for: request)
        return (data, response as? HTTPURLResponse)
    }
    static func md5Hex(_ string: String) -> String {
        Insecure.MD5.hash(data: Data(string.utf8)).map { String(format: "%02x", $0) }.joined()
    }
}

/// zlib（B站 ver=2）/ gzip（抖音 PushFrame）解压：剥头后用 Compression 的 raw deflate。
enum DanmakuInflate {
    static func zlib(_ data: Data) -> Data? {
        guard data.count > 2 else { return nil }
        return rawDeflate(data.dropFirst(2)) // 2 字节 zlib 头，尾部 adler32 由解码器忽略
    }
    static func gzip(_ data: Data) -> Data? {
        let bytes = [UInt8](data)
        guard bytes.count > 18, bytes[0] == 0x1F, bytes[1] == 0x8B else { return nil }
        var offset = 10
        let flags = bytes[3]
        if flags & 0x04 != 0 { // FEXTRA
            guard offset + 2 <= bytes.count else { return nil }
            offset += 2 + Int(bytes[offset]) + (Int(bytes[offset + 1]) << 8)
        }
        if flags & 0x08 != 0 { while offset < bytes.count, bytes[offset] != 0 { offset += 1 }; offset += 1 } // FNAME
        if flags & 0x10 != 0 { while offset < bytes.count, bytes[offset] != 0 { offset += 1 }; offset += 1 } // FCOMMENT
        if flags & 0x02 != 0 { offset += 2 } // FHCRC
        guard offset < bytes.count else { return nil }
        return rawDeflate(data.dropFirst(offset))
    }
    private static func rawDeflate(_ data: Data) -> Data? {
        guard !data.isEmpty else { return nil }
        var capacity = max(data.count * 4, 65_536)
        for _ in 0..<6 {
            var dst = [UInt8](repeating: 0, count: capacity)
            let written = dst.withUnsafeMutableBufferPointer { dstPtr in
                data.withUnsafeBytes { srcPtr in
                    compression_decode_buffer(dstPtr.baseAddress!, capacity,
                                              srcPtr.baseAddress!.assumingMemoryBound(to: UInt8.self),
                                              data.count, nil, COMPRESSION_ZLIB)
                }
            }
            if written == 0 { return nil }
            if written < capacity { return Data(dst.prefix(written)) }
            capacity *= 4
        }
        return nil
    }
}

// MARK: - 哔哩哔哩（WBI 签名 + 二进制包，BilibiliDanmakuClientAndroid）

extension DanmakuService {
    private static let biliMixinTab = [
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
        37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
        22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52,
    ]

    fileprivate func bilibiliSession(roomId: String) async throws {
        let info = try await bilibiliDanmuInfo(roomId: roomId)
        let authJson = "{\"uid\":\(max(info.uid, 0)),\"roomid\":\(info.roomId),\"protover\":1,\"platform\":\"web\",\"type\":2,\"key\":\"\(info.token)\"}"
        let authPacket = Self.biliPacket(op: 7, body: Data(authJson.utf8))
        let heartbeatPacket = Self.biliPacket(op: 2, body: Data())
        var lastError: Error = APIError.unsupported("B站弹幕 WebSocket 握手失败")
        for endpoint in info.endpoints {
            let wsUrl = endpoint.port == 443 ? "wss://\(endpoint.host)/sub" : "wss://\(endpoint.host):\(endpoint.port)/sub"
            do {
                try await bilibiliEndpoint(wsUrl: wsUrl, authPacket: authPacket, heartbeatPacket: heartbeatPacket)
                return
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                // 已就绪后断开交给监督重连；未就绪才换下一个端点（安卓同逻辑）。
                if readyAt != nil { throw error }
                lastError = error
            }
        }
        throw lastError
    }

    private func bilibiliEndpoint(wsUrl: String, authPacket: Data, heartbeatPacket: Data) async throws {
        var wsHeaders = [
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
            "Referer": "https://live.bilibili.com/",
            "Origin": "https://live.bilibili.com",
        ]
        if let cookie = LoginService.shared.bilibiliCookieHeader() { wsHeaders["Cookie"] = cookie }
        let socket = try openSocket(wsUrl, headers: wsHeaders)
        onAuthenticating()
        try await socket.send(authPacket)
        var heartbeat: Task<Void, Never>?
        defer { heartbeat?.cancel() }
        while !Task.isCancelled {
            let data = try await socket.receive()
            onInbound()
            for packet in Self.biliParsePackets(data) {
                switch packet.op {
                case 8:
                    onReady()
                    heartbeat?.cancel()
                    heartbeat = Task {
                        while !Task.isCancelled {
                            try? await Task.sleep(for: .seconds(30))
                            if Task.isCancelled { return }
                            try? await socket.send(heartbeatPacket)
                        }
                    }
                case 5:
                    if packet.ver == 2 {
                        guard let inflated = DanmakuInflate.zlib(packet.body) else { continue }
                        for inner in Self.biliParsePackets(inflated) where inner.op == 5 {
                            if let msg = Self.biliDecodeChat(inner.body) { onMessage(user: msg.0, content: msg.1) }
                            else { biliHandleEvent(inner.body) }
                        }
                    } else if let msg = Self.biliDecodeChat(packet.body) {
                        onMessage(user: msg.0, content: msg.1)
                    } else {
                        biliHandleEvent(packet.body)
                    }
                default: break
                }
            }
        }
        throw CancellationError()
    }

    fileprivate struct BiliDanmuInfo { var roomId: Int, uid: Int64, token: String, endpoints: [(host: String, port: Int)] }

    private func bilibiliDanmuInfo(roomId: String) async throws -> BiliDanmuInfo {
        let nav = try await bilibiliNav()
        let mixin = Self.biliMixinKey(nav.imgKey + nav.subKey)
        let wts = String(Int64(Date().timeIntervalSince1970))
        let params = [("id", roomId), ("type", "0"), ("web_location", "444.8"), ("wts", wts)]
            .sorted { $0.0 < $1.0 }
        let query = params.map { "\(Self.wbiEncode($0.0))=\(Self.wbiEncode($0.1))" }.joined(separator: "&")
        let signed = "\(query)&w_rid=\(DanmakuHTTP.md5Hex(query + mixin))"
        let root = try await DanmakuHTTP.json(
            "https://api.live.bilibili.com/xlive/web-room/v1/index/getDanmuInfo?\(signed)",
            headers: ["User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
                      "Referer": "https://live.bilibili.com/"])
        guard root.int("code") == 0 else { throw APIError.unsupported("B站弹幕参数获取失败(code=\(root.int("code")))") }
        let data = root.dict("data")
        let token = data.string("token").trimmingCharacters(in: .whitespaces)
        guard !token.isEmpty else { throw APIError.unsupported("B站弹幕 token 为空") }
        var seen = Set<String>()
        var endpoints = data.array("host_list").compactMap { obj -> (host: String, port: Int)? in
            let host = obj.string("host").trimmingCharacters(in: .whitespaces)
            let port = obj.int("wss_port")
            guard !host.isEmpty, port > 0, seen.insert("\(host):\(port)").inserted else { return nil }
            return (host, port)
        }
        endpoints.sort { ($0.port == 443 ? 0 : 1, $0.host) < ($1.port == 443 ? 0 : 1, $1.host) }
        if endpoints.isEmpty { endpoints = [("broadcastlv.chat.bilibili.com", 443)] }
        let realRoomId = data.int("roomid") != 0 ? data.int("roomid") : (Int(roomId) ?? 0)
        return BiliDanmuInfo(roomId: realRoomId, uid: nav.mid ?? 0, token: token, endpoints: endpoints)
    }

    private func bilibiliNav() async throws -> (imgKey: String, subKey: String, mid: Int64?) {
        if let cached = Self.biliNavCache, Date().timeIntervalSince(cached.at) < 6 * 3600 {
            return (cached.imgKey, cached.subKey, cached.mid)
        }
        let root = try await DanmakuHTTP.json("https://api.bilibili.com/x/web-interface/nav", headers: [
            "User-Agent": "Mozilla/5.0 (X11; Linux x86_64; rv:138.0) Gecko/20100101 Firefox/138.0",
            "Referer": "https://www.bilibili.com/",
        ])
        let data = root.dict("data")
        let wbi = data.dict("wbi_img")
        guard let imgKey = Self.biliFilename(wbi.string("img_url")),
              let subKey = Self.biliFilename(wbi.string("sub_url")) else {
            throw APIError.unsupported("B站 wbi key 解析失败")
        }
        let mid = (data["mid"] as? NSNumber)?.int64Value
        Self.biliNavCache = (imgKey, subKey, mid, Date())
        return (imgKey, subKey, mid)
    }
    // MainActor 隔离下用静态缓存（本类 @MainActor，访问都在主线程）。
    fileprivate static var biliNavCache: (imgKey: String, subKey: String, mid: Int64?, at: Date)?

    private static func biliFilename(_ url: String) -> String? {
        guard let slash = url.lastIndex(of: "/") else { return nil }
        let tail = url[url.index(after: slash)...]
        guard let dot = tail.lastIndex(of: "."), dot != tail.startIndex else { return nil }
        return String(tail[..<dot])
    }
    private static func biliMixinKey(_ orig: String) -> String {
        let bytes = Array(orig.utf8)
        return String(bytes: biliMixinTab.prefix(32).map { $0 < bytes.count ? bytes[$0] : 0 }, encoding: .utf8) ?? ""
    }
    private static func wbiEncode(_ input: String) -> String {
        var out = ""
        for ch in input {
            if ch.isLetter || ch.isNumber || "-_.~".contains(ch) { out.append(ch) }
            else if "!'()*".contains(ch) { continue }
            else { for b in String(ch).utf8 { out += String(format: "%%%02X", b) } }
        }
        return out
    }
    fileprivate static func biliPacket(op: Int, body: Data) -> Data {
        var data = Data()
        func be32(_ v: Int) { data += Data([UInt8((v >> 24) & 0xFF), UInt8((v >> 16) & 0xFF), UInt8((v >> 8) & 0xFF), UInt8(v & 0xFF)]) }
        func be16(_ v: Int) { data += Data([UInt8((v >> 8) & 0xFF), UInt8(v & 0xFF)]) }
        be32(16 + body.count); be16(16); be16(1); be32(op); be32(1)
        data += body
        return data
    }
    fileprivate static func biliParsePackets(_ data: Data) -> [(ver: Int, op: Int, body: Data)] {
        let bytes = [UInt8](data)
        var out: [(Int, Int, Data)] = []
        var offset = 0
        func be32(_ i: Int) -> Int { (Int(bytes[i]) << 24) | (Int(bytes[i + 1]) << 16) | (Int(bytes[i + 2]) << 8) | Int(bytes[i + 3]) }
        func be16(_ i: Int) -> Int { (Int(bytes[i]) << 8) | Int(bytes[i + 1]) }
        while offset + 16 <= bytes.count {
            let len = be32(offset)
            guard len > 0, offset + len <= bytes.count else { break }
            let headerLen = be16(offset + 4), ver = be16(offset + 6), op = be32(offset + 8)
            let bodyStart = offset + headerLen, bodyEnd = offset + len
            let body = (bodyStart >= offset && bodyStart <= bodyEnd) ? Data(bytes[bodyStart..<bodyEnd]) : Data()
            out.append((ver, op, body))
            offset += len
        }
        return out
    }
    fileprivate func biliHandleEvent(_ body: Data) {
        guard let root = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any] else { return }
        let cmd = root.string("cmd")
        let data = root.dict("data")
        if cmd.hasPrefix("SUPER_CHAT_MESSAGE") {
            // 醒目留言：突出提示（界面橙底、停留更久），带金额与正文。
            let message = data.string("message").trimmingCharacters(in: .whitespaces)
            guard !message.isEmpty else { return }
            let price = data.int("price")
            let user = data.dict("user_info").string("uname").ifEmpty(data.string("uname"))
            onNotice(user: user,
                     content: price > 0 ? "醒目留言 ¥\(price)：\(message)" : "醒目留言：\(message)",
                     kind: .superChat)
        } else if cmd.hasPrefix("SEND_GIFT") {
            let num = max(data.int("num"), 1)
            onNotice(user: data.string("uname"),
                     content: "送出 \(data.string("giftName")) ×\(num)", kind: .gift)
        } else if cmd.hasPrefix("INTERACT_WORD") {
            onNotice(user: data.string("uname"), content: "进入直播间", kind: .entry)
        } else if cmd.hasPrefix("WATCHED_CHANGE") {
            onOnline(data.int("num"))
        } else if cmd.hasPrefix("ONLINE_RANK_COUNT") {
            onOnline(data.int("count"))
        }
    }
    fileprivate static func biliDecodeChat(_ body: Data) -> (String, String)? {
        guard let root = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any],
              root.string("cmd").hasPrefix("DANMU_MSG"),
              let info = root["info"] as? [Any], info.count > 2,
              let content = (info[1] as? String)?.trimmingCharacters(in: .whitespaces), !content.isEmpty
        else { return nil }
        let user = ((info[2] as? [Any])?.dropFirst().first as? String)?.trimmingCharacters(in: .whitespaces) ?? ""
        return (user.isEmpty ? "匿名" : user, content)
    }
}

// MARK: - 斗鱼（STT 文本协议，DouyuDanmakuClientAndroid + Codec）

extension DanmakuService {
    /// 拉斗鱼礼物目录，拉不到就用 dgb 自带 gfn，不阻塞弹幕连接。
    fileprivate func loadDouyuGiftCatalog(roomId: String) async {
        // gift.douyucdn.cn/api/gift/v3/web/list?rid=，data.giftList 按 gfid 索引。
        guard let root = try? await DanmakuHTTP.json(
            "https://gift.douyucdn.cn/api/gift/v3/web/list?rid=\(roomId)",
            headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://www.douyu.com/\(roomId)"])
        else { return }
        var list = root.dict("data").array("giftList")
        if list.isEmpty { list = root.array("giftList") }
        if list.isEmpty, let dataList = root["data"] as? [[String: Any]] { list = dataList }
        var catalog: [String: (name: String, iconURL: URL?)] = [:]
        for item in list {
            let giftId = [item.string("gfid"), item.string("id"), item.string("giftId")]
                .first { !$0.isEmpty } ?? ""
            guard !giftId.isEmpty else { continue }
            let name = [item.string("name"), item.string("giftName"), item.string("gfn")]
                .first { !$0.isEmpty } ?? ""
            var icon = [item.string("icon"), item.string("iconUrl"), item.string("pic"),
                        item.string("img"), item.string("giftIcon")]
                .first { !$0.isEmpty } ?? ""
            if icon.hasPrefix("//") { icon = "https:" + icon }
            catalog[giftId] = (name, icon.hasPrefix("http") ? URL(string: icon) : nil)
        }
        if !catalog.isEmpty { douyuGiftCatalog = catalog }
    }

    fileprivate func douyuSession(roomId: String) async throws {
        Task { [weak self] in await self?.loadDouyuGiftCatalog(roomId: roomId) }
        let socket = try openSocket("wss://danmuproxy.douyu.com:8506/",
                                    headers: ["Cookie": DouyuCookieStore.shared.requestCookie()],
                                    protocols: ["binary"])
        onAuthenticating()
        try await socket.waitOpen()
        try await socket.send(Self.douyuEncode("type@=loginreq/roomid@=\(roomId)/"))
        try await socket.send(Self.douyuEncode("type@=joingroup/rid@=\(roomId)/gid@=1/"))
        onReady()
        let heartbeat = Task {
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(45))
                if Task.isCancelled { return }
                try? await socket.send(Self.douyuEncode("type@=mrkl/"))
            }
        }
        defer { heartbeat.cancel() }
        while !Task.isCancelled {
            let data = try await socket.receive()
            onInbound()
            for msg in douyuDecode(data) {
                switch msg.2 {
                case .chat: onMessage(user: msg.0, content: msg.1)
                default: onNotice(user: msg.0, content: msg.1, kind: msg.2, iconURL: msg.3)
                }
            }
        }
        throw CancellationError()
    }

    fileprivate static func douyuEncode(_ message: String) -> Data {
        let body = Data(message.utf8)
        let declared = body.count + 9
        var data = Data()
        for _ in 0..<2 {
            data += Data([UInt8(declared & 0xFF), UInt8((declared >> 8) & 0xFF),
                          UInt8((declared >> 16) & 0xFF), UInt8((declared >> 24) & 0xFF)])
        }
        data += Data([UInt8(689 & 0xFF), UInt8((689 >> 8) & 0xFF), 0, 0])
        data += body
        data.append(0)
        return data
    }

    fileprivate func douyuDecode(_ data: Data) -> [(String, String, DanmakuMessage.Kind, URL?)] {
        let bytes = [UInt8](data)
        var out: [(String, String, DanmakuMessage.Kind, URL?)] = []
        var offset = 0
        while offset + 4 <= bytes.count {
            let declared = Int(bytes[offset]) | (Int(bytes[offset + 1]) << 8)
                | (Int(bytes[offset + 2]) << 16) | (Int(bytes[offset + 3]) << 24)
            let packetSize = declared + 4
            guard packetSize >= 13, offset + packetSize <= bytes.count else { break }
            let payload = Data(bytes[(offset + 12)..<(offset + packetSize - 1)])
            if let text = String(data: payload, encoding: .utf8) {
                var map: [String: String] = [:]
                for item in text.split(separator: "/") where !item.isEmpty {
                    guard let sep = item.range(of: "@="), sep.lowerBound != item.startIndex else { continue }
                    map[String(item[..<sep.lowerBound])] = String(item[sep.upperBound...])
                        .replacingOccurrences(of: "@S", with: "/")
                        .replacingOccurrences(of: "@A", with: "@")
                }
                let nick = map["nn"] ?? ""
                let name = nick.isEmpty ? "匿名" : nick
                if map["type"] == "chatmsg", let txt = map["txt"], !txt.isEmpty {
                    out.append((name, txt, .chat, nil))
                } else if map["type"] == "dgb" {
                    // gfn 可能为空/不准：按 gfid 查礼物目录补名称与图标。
                    let catalogGift = map["gfid"].flatMap { douyuGiftCatalog[$0] }
                    let gift = [map["gfn"] ?? "", catalogGift?.name ?? ""]
                        .first { !$0.isEmpty } ?? "礼物"
                    let hits = map["hits"] ?? "1"
                    out.append((name, "送出 \(gift) ×\(hits)", .gift, catalogGift?.iconURL))
                } else if map["type"] == "uenter" {
                    out.append((name, "进入直播间", .entry, nil))
                }
            }
            offset += packetSize
        }
        return out
    }
}

// MARK: - 虎牙（TARS/JCE，HuyaDanmakuClientAndroid + HuyaDtvHerouiAlgo + Tars）
// 未做：虎牙礼物提示（WUP 协议）与醒目留言，太复杂，本批只解聊天弹幕。

extension DanmakuService {
    private static let huyaUA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    // 安卓原样心跳包（onlineuif OnUserHeartBeat）。
    private static let huyaHeartbeat: [UInt8] = [
        0x00, 0x03, 0x1d, 0x00, 0x00, 0x69, 0x00, 0x00, 0x00, 0x69, 0x10, 0x03, 0x2c, 0x3c, 0x4c, 0x56,
        0x08, 0x6f, 0x6e, 0x6c, 0x69, 0x6e, 0x65, 0x75, 0x69, 0x66, 0x0f, 0x4f, 0x6e, 0x55, 0x73, 0x65,
        0x72, 0x48, 0x65, 0x61, 0x72, 0x74, 0x42, 0x65, 0x61, 0x74, 0x7d, 0x00, 0x00, 0x3c, 0x08, 0x00,
        0x01, 0x06, 0x04, 0x74, 0x52, 0x65, 0x71, 0x1d, 0x00, 0x00, 0x2f, 0x0a, 0x0a, 0x0c, 0x16, 0x00,
        0x26, 0x00, 0x36, 0x07, 0x61, 0x64, 0x72, 0x5f, 0x77, 0x61, 0x70, 0x46, 0x00, 0x0b, 0x12, 0x03,
        0xae, 0xf0, 0x0f, 0x22, 0x03, 0xae, 0xf0, 0x0f, 0x3c, 0x42,
        0x6d, 0x52, 0x02, 0x60, 0x5c, 0x60, 0x01, 0x7c, 0x82, 0x00, 0x0b, 0xb0, 0x1f,
        0x9c, 0xac, 0x0b, 0x8c, 0x98, 0x0c, 0xa8, 0x0c,
    ]

    fileprivate func huyaSession(roomId: String) async throws {
        let register = try await huyaRegisterPayload(roomId: roomId)
        let socket = try openSocket("wss://cdnws.api.huya.com", headers: [
            "Origin": "https://www.huya.com", "Referer": "https://www.huya.com/", "User-Agent": Self.huyaUA,
        ])
        onAuthenticating()
        try await socket.waitOpen()
        try await socket.send(register)
        onReady()
        let heartbeat = Task {
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(20))
                if Task.isCancelled { return }
                try? await socket.send(Data(Self.huyaHeartbeat))
            }
        }
        defer { heartbeat.cancel() }
        while !Task.isCancelled {
            let data = try await socket.receive()
            onInbound()
            if let chat = Self.huyaDecodeChat(data) { onMessage(user: chat.0, content: chat.1) }
        }
        throw CancellationError()
    }

    private func huyaRegisterPayload(roomId: String) async throws -> Data {
        let rid = roomId.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        let page = try await DanmakuHTTP.text("https://www.huya.com/\(rid)", headers: [
            "User-Agent": Self.huyaUA, "Referer": "https://www.huya.com/",
        ])
        let ayyuid = try await huyaAyyuid(rid: rid, page: page)
        var inner = TarsOutput()
        inner.writeStringList(tag: 0, ["live:\(ayyuid)", "chat:\(ayyuid)"])
        inner.writeString(tag: 1, "")
        var reg = TarsOutput()
        reg.writeInt32(tag: 0, 16)
        reg.writeBytes(tag: 1, inner.data)
        return reg.data
    }

    private func huyaAyyuid(rid: String, page: String) async throws -> String {
        func regexGroup(_ pattern: String, in text: String) -> String? {
            guard let regex = try? NSRegularExpression(pattern: pattern, options: [.dotMatchesLineSeparators]),
                  let match = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
                  match.numberOfRanges > 1, let range = Range(match.range(at: 1), in: text) else { return nil }
            return String(text[range])
        }
        if let raw = regexGroup("var\\s+TT_PROFILE_INFO\\s*=\\s*(\\{[\\s\\S]*?\\});", in: page),
           let obj = (try? JSONSerialization.jsonObject(with: Data(raw.utf8))) as? [String: Any] {
            let lp = obj.string("lp")
            if !lp.isEmpty { return lp }
        }
        for pattern in ["\"lp\"\\s*:\\s*\"?(\\d+)\"?", "\"ayyuid\"\\s*:\\s*\"?(\\d+)\"?", "\"yyuid\"\\s*:\\s*\"?(\\d+)\"?"] {
            if let found = regexGroup(pattern, in: page), !found.isEmpty { return found }
        }
        if let body = try? await DanmakuHTTP.text(
            "https://mp.huya.com/cache.php?m=Live&do=profileRoom&roomid=\(rid)",
            headers: ["User-Agent": Self.huyaUA]),
           let obj = (try? JSONSerialization.jsonObject(with: Data(body.utf8))),
           let uid = Self.huyaFindUid(obj) {
            return uid
        }
        return rid
    }

    private static func huyaFindUid(_ value: Any) -> String? {
        if let dict = value as? [String: Any] {
            for (key, v) in dict {
                if ["ayyuid", "yyuid", "lp", "uid"].contains(key.lowercased()) {
                    if let s = v as? String, !s.isEmpty { return s }
                    if let n = v as? NSNumber { return n.stringValue }
                }
                if let found = huyaFindUid(v) { return found }
            }
        }
        if let array = value as? [Any] {
            for v in array { if let found = huyaFindUid(v) { return found } }
        }
        return nil
    }

    fileprivate static func huyaDecodeChat(_ data: Data) -> (String, String)? {
        var top = TarsInput(data)
        guard top.readInt32(tag: 0, defaultValue: -1) == 7 else { return nil }
        let b1 = top.readBytes(tag: 1)
        guard !b1.isEmpty else { return nil }
        var inner = TarsInput(b1)
        let nested = inner.readInt32(tag: 1, defaultValue: -1)
        let b2 = inner.readBytes(tag: 2)
        guard nested == 1400, !b2.isEmpty else { return nil }
        var userInput = TarsInput(b2)
        let user = userInput.readStruct(tag: 0) { reader in
            decodeBestEffort(reader.readStringBytes(tag: 2))
        } ?? ""
        var textInput = TarsInput(b2)
        let text = decodeBestEffort(textInput.readStringBytes(tag: 3))
        guard !text.trimmingCharacters(in: .whitespaces).isEmpty else { return nil }
        return (user.isEmpty ? "匿名" : user, text)
    }

    private static func decodeBestEffort(_ bytes: Data) -> String {
        if bytes.isEmpty { return "" }
        let utf8 = String(data: bytes, encoding: .utf8) ?? ""
        if !utf8.contains("\u{FFFD}") { return utf8 }
        let gbkEncoding = String.Encoding(rawValue: CFStringConvertEncodingToNSStringEncoding(
            CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue)))
        let gbk = String(data: bytes, encoding: gbkEncoding) ?? ""
        let utf8Bad = utf8.filter { $0 == "\u{FFFD}" }.count
        let gbkBad = gbk.filter { $0 == "\u{FFFD}" }.count
        return gbkBad < utf8Bad ? gbk : utf8
    }
}

/// TARS/JCE 最小编解码（Tars.kt 子集：int32/string/list<string>/bytes/struct）。
struct TarsOutput {
    var data = Data()
    private mutating func writeHead(type: Int, tag: Int) {
        if tag < 15 { data.append(UInt8((tag << 4) | (type & 0x0F))) }
        else { data.append(UInt8((15 << 4) | (type & 0x0F))); data.append(UInt8(tag & 0xFF)) }
    }
    mutating func writeInt32(tag: Int, _ value: Int) {
        switch value {
        case 0: writeHead(type: 12, tag: tag)
        case -128...127: writeHead(type: 0, tag: tag); data.append(UInt8(value & 0xFF))
        case -32768...32767:
            writeHead(type: 1, tag: tag)
            data += Data([UInt8((value >> 8) & 0xFF), UInt8(value & 0xFF)])
        default:
            writeHead(type: 2, tag: tag)
            data += Data([UInt8((value >> 24) & 0xFF), UInt8((value >> 16) & 0xFF),
                          UInt8((value >> 8) & 0xFF), UInt8(value & 0xFF)])
        }
    }
    mutating func writeString(tag: Int, _ value: String) {
        let bytes = Data(value.utf8)
        if bytes.count < 255 {
            writeHead(type: 6, tag: tag); data.append(UInt8(bytes.count))
        } else {
            writeHead(type: 7, tag: tag)
            data += Data([UInt8((bytes.count >> 24) & 0xFF), UInt8((bytes.count >> 16) & 0xFF),
                          UInt8((bytes.count >> 8) & 0xFF), UInt8(bytes.count & 0xFF)])
        }
        data += bytes
    }
    mutating func writeBytes(tag: Int, _ value: Data) {
        writeHead(type: 13, tag: tag)
        writeHead(type: 0, tag: 0)
        writeInt32(tag: 0, value.count)
        data += value
    }
    mutating func writeStringList(tag: Int, _ values: [String]) {
        writeHead(type: 9, tag: tag)
        writeInt32(tag: 0, values.count)
        for value in values { writeString(tag: 0, value) }
    }
}

struct TarsInput {
    private let bytes: [UInt8]
    private var pos = 0
    init(_ data: Data) { bytes = [UInt8](data) }

    private func peekHead() -> (tag: Int, type: Int)? {
        guard pos < bytes.count else { return nil }
        let b = Int(bytes[pos])
        var tag = (b >> 4) & 0x0F
        if tag == 15 {
            guard pos + 1 < bytes.count else { return nil }
            tag = Int(bytes[pos + 1])
        }
        return (tag, b & 0x0F)
    }
    private mutating func readHead() -> (tag: Int, type: Int)? {
        guard pos < bytes.count else { return nil }
        let b = Int(bytes[pos]); pos += 1
        var tag = (b >> 4) & 0x0F
        if tag == 15 {
            guard pos < bytes.count else { return nil }
            tag = Int(bytes[pos]); pos += 1
        }
        return (tag, b & 0x0F)
    }
    private mutating func skipField(type: Int) -> Bool {
        switch type {
        case 0: pos += 1
        case 1: pos += 2
        case 2: pos += 4
        case 3: pos += 8
        case 4: pos += 4
        case 5: pos += 8
        case 6:
            guard pos < bytes.count else { return false }
            pos += 1 + Int(bytes[pos])
        case 7:
            guard let len = readI32Raw() else { return false }
            pos += len
        case 8: // map
            guard let count = readInt32Value(tag: 0) else { return false }
            for _ in 0..<(count * 2) {
                guard let head = readHead(), skipField(type: head.type) else { return false }
            }
        case 9:
            guard let count = readInt32Value(tag: 0) else { return false }
            for _ in 0..<count {
                guard let head = readHead(), skipField(type: head.type) else { return false }
            }
        case 10:
            while let head = readHead() {
                if head.type == 11 { return pos <= bytes.count }
                guard skipField(type: head.type) else { return false }
            }
            return false
        case 12: break
        case 13:
            guard let elem = readHead(), elem.type == 0, let len = readInt32Value(tag: 0) else { return false }
            pos += len
        default: return false
        }
        return pos <= bytes.count
    }
    private mutating func skipToTag(_ target: Int) -> Int? {
        while let head = peekHead() {
            if head.type == 11 { return nil }
            if head.tag < target {
                _ = readHead()
                guard skipField(type: head.type) else { return nil }
            } else if head.tag == target {
                return readHead()?.type
            } else { return nil }
        }
        return nil
    }
    private mutating func readI32Raw() -> Int? {
        guard pos + 4 <= bytes.count else { return nil }
        let value = (Int(bytes[pos]) << 24) | (Int(bytes[pos + 1]) << 16) | (Int(bytes[pos + 2]) << 8) | Int(bytes[pos + 3])
        pos += 4
        return value
    }
    private mutating func readInt32Value(tag: Int) -> Int? {
        guard let type = skipToTag(tag) else { return nil }
        return intValue(type: type)
    }
    private mutating func intValue(type: Int) -> Int? {
        switch type {
        case 12: return 0
        case 0:
            guard pos < bytes.count else { return nil }
            defer { pos += 1 }
            return Int(Int8(bitPattern: bytes[pos]))
        case 1:
            guard pos + 2 <= bytes.count else { return nil }
            let value = Int(Int16(bitPattern: (UInt16(bytes[pos]) << 8) | UInt16(bytes[pos + 1])))
            pos += 2
            return value
        case 2: return readI32Raw()
        default: return nil
        }
    }
    mutating func readInt32(tag: Int, defaultValue: Int) -> Int {
        readInt32Value(tag: tag) ?? defaultValue
    }
    mutating func readStringBytes(tag: Int) -> Data {
        guard let type = skipToTag(tag) else { return Data() }
        let len: Int
        switch type {
        case 6:
            guard pos < bytes.count else { return Data() }
            len = Int(bytes[pos]); pos += 1
        case 7:
            guard let value = readI32Raw() else { return Data() }
            len = value
        default: return Data()
        }
        guard len >= 0, pos + len <= bytes.count else { return Data() }
        defer { pos += len }
        return Data(bytes[pos..<(pos + len)])
    }
    mutating func readBytes(tag: Int) -> Data {
        guard let type = skipToTag(tag) else { return Data() }
        if type == 13 {
            guard let elem = readHead(), elem.type == 0, let len = readInt32Value(tag: 0),
                  len >= 0, pos + len <= bytes.count else { return Data() }
            defer { pos += len }
            return Data(bytes[pos..<(pos + len)])
        }
        if type == 9 {
            guard let count = readInt32Value(tag: 0) else { return Data() }
            var out = Data()
            for _ in 0..<count {
                guard let head = readHead(), head.type == 0, pos < bytes.count else { return Data() }
                out.append(bytes[pos]); pos += 1
            }
            return out
        }
        return Data()
    }
    mutating func readStruct<T>(tag: Int, _ reader: (inout TarsInput) -> T) -> T? {
        guard let type = skipToTag(tag), type == 10 else { return nil }
        let result = reader(&self)
        while let head = readHead() {
            if head.type == 11 { break }
            guard skipField(type: head.type) else { break }
        }
        return result
    }
}

// MARK: - 快手（feed 接口轮询，无 WebSocket）

extension DanmakuService {
    /// 轮询 wap/live/feed：cursor 续拉、pullCycleSeconds 定间隔（钳 1-5s）、
    /// currentWatchingCount 更新在线人数，liveStreamFeeds 分聊天/礼物/进场。
    /// generation 变化（切房/停弹幕）即退出，避免旧轮询继续写提示。
    fileprivate func kuaishouSession(authorId: String, generation sessionGeneration: Int) async throws {
        onAuthenticating()
        var liveStreamId = KuaishouRoomPrime.liveStreamId(authorId: authorId) ?? ""
        if liveStreamId.isEmpty {
            liveStreamId = try await KuaishouService.shared.roomInfo(authorId: authorId).liveStreamId
        }
        guard !liveStreamId.isEmpty else {
            throw APIError.unsupported("快手直播流 id 为空（可能未开播）")
        }
        var cursor = ""
        var ready = false
        while !Task.isCancelled, generation == sessionGeneration {
            let page = try await KuaishouService.shared.feed(liveStreamId: liveStreamId, cursor: cursor)
            guard generation == sessionGeneration else { throw CancellationError() }
            if !page.cursor.isEmpty { cursor = page.cursor }
            if !ready { ready = true; onReady() }
            onInbound()
            if page.watchingCount > 0 { onOnline(page.watchingCount) }
            for event in page.events {
                switch event {
                case .chat(let user, let content):
                    onMessage(user: user, content: content)
                case .gift(let user, let content, let iconURL):
                    onNotice(user: user, content: content, kind: .gift, iconURL: iconURL)
                case .entry(let user):
                    onNotice(user: user, content: "进入直播间", kind: .entry)
                }
            }
            let cycle = page.pullCycleSeconds > 0 ? page.pullCycleSeconds : 3
            try await Task.sleep(for: .seconds(min(max(cycle, 1), 5)))
        }
        throw CancellationError()
    }
}

// MARK: - 抖音（protobuf PushFrame + gzip + WebMsSDK 签名，DouyinDanmakuClientAndroid）

extension DanmakuService {
    private static let douyinUA = "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.5845.97 Safari/537.36 Core/1.116.567.400 QQBrowser/19.7.6764.400"
    private static let douyinCookie = "ttwid=1%7C2iDIYVmjzMcpZ20fcaFde0VghXAA3NaNXE_SLR68IyE%7C1761045455%7Cab35197d5cfb21df6cbb2fa7ef1c9262206b062c315b9d04da746d0b37dfbc7d"
    private static let douyinWsBases = [
        "wss://webcast5-ws-web-hl.douyin.com/webcast/im/push/v2/?",
        "wss://webcast3-ws-web-lq.douyin.com/webcast/im/push/v2/?",
        "wss://webcast5-ws-web-lf.douyin.com/webcast/im/push/v2/?",
    ]

    fileprivate func douyinSession(webRid: String) async throws {
        let trimmed = webRid.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { throw APIError.unsupported("抖音房间号为空") }
        let initInfo = try await douyinRoomInit(webRid: trimmed)
        var lastError: Error = APIError.unsupported("抖音弹幕 WebSocket 握手失败")
        for base in Self.douyinWsBases.shuffled() {
            let wsUrl = try douyinWsUrl(base: base, initInfo: initInfo)
            do {
                try await douyinEndpoint(webRid: trimmed, wsUrl: wsUrl, cookie: initInfo.cookie)
                return
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                if readyAt != nil { throw error }
                lastError = error
            }
        }
        throw lastError
    }

    private func douyinEndpoint(webRid: String, wsUrl: String, cookie: String) async throws {
        let socket = try openSocket(wsUrl, headers: [
            "accept": "application/json, text/plain, */*",
            "accept-language": "zh-CN,zh;q=0.9,en;q=0.8",
            "cache-control": "no-cache", "pragma": "no-cache",
            "User-Agent": Self.douyinUA, "Cookie": cookie,
            "Origin": "https://live.douyin.com", "Referer": "https://live.douyin.com/\(webRid)",
        ])
        onAuthenticating()
        try await socket.waitOpen()
        onReady()
        let heartbeat = DouyinProto.encodePushFrame(payloadType: "hb", logId: 0, payload: Data())
        let heartbeatTask = Task {
            while !Task.isCancelled {
                try? await socket.send(heartbeat)
                try? await Task.sleep(for: .seconds(10))
            }
        }
        defer { heartbeatTask.cancel() }
        while !Task.isCancelled {
            let data = try await socket.receive()
            onInbound()
            guard let push = DouyinProto.decodePushFrame(data), push.payloadType == "msg", !push.payload.isEmpty,
                  let decompressed = DanmakuInflate.gzip(push.payload),
                  let response = DouyinProto.decodeResponse(decompressed) else { continue }
            if response.needAck {
                let ack = DouyinProto.encodePushFrame(payloadType: "ack", logId: push.logId,
                                                      payload: Data(response.internalExt.utf8))
                try? await socket.send(ack)
            }
            for message in response.messages {
                switch message.method {
                case "WebcastChatMessage":
                    if let chat = DouyinProto.decodeChat(message.payload) {
                        onMessage(user: chat.0, content: chat.1)
                    }
                case "WebcastGiftMessage":
                    if let gift = DouyinProto.decodeGift(message.payload) {
                        onNotice(user: gift.0, content: gift.1, kind: .gift)
                    }
                case "WebcastMemberMessage":
                    if let member = DouyinProto.decodeMember(message.payload) {
                        onNotice(user: member.0, content: "进入直播间", kind: .entry)
                        onOnline(member.1)
                    }
                case "WebcastSocialMessage":
                    if let nick = DouyinProto.decodeSocial(message.payload) {
                        onNotice(user: nick, content: "关注了主播", kind: .entry)
                    }
                case "WebcastRoomUserSeqMessage":
                    onOnline(DouyinProto.decodeOnline(message.payload))
                default:
                    break
                }
            }
        }
        throw CancellationError()
    }

    fileprivate struct DouyinInit { var roomId: String, userUniqueId: String, cookie: String }

    private func douyinRoomInit(webRid: String) async throws -> DouyinInit {
        let (data, response) = try await DanmakuHTTP.raw("https://live.douyin.com/\(webRid)", headers: [
            "User-Agent": Self.douyinUA, "Referer": "https://live.douyin.com", "Cookie": Self.douyinCookie,
        ])
        let html = String(data: data, encoding: .utf8) ?? ""
        let setCookie = response?.value(forHTTPHeaderField: "Set-Cookie")
        let cookie = setCookie?.split(separator: ";").first.map { $0.trimmingCharacters(in: .whitespaces) }
            .flatMap { $0.isEmpty ? nil : $0 } ?? Self.douyinCookie
        let userUniqueId = Self.douyinExtract(html, patterns: [
            "\\\\\"user_unique_id\\\\\":\\\\\"(\\d+)\\\\\"",
            "\"user_unique_id\"\\s*:\\s*\"(\\d+)\"",
        ]) ?? String((0..<12).map { _ in Character(String(Int.random(in: 0...9))) })
        let roomId = DouyinRoomPrime.roomId(webRid: webRid)
            ?? Self.douyinExtract(html, patterns: [
                "\\\\\"roomInfo\\\\\":\\{\\\\\"room\\\\\":\\{\\\\\"id_str\\\\\":\\\\\"(\\d+)\\\\\"",
                "\"id_str\"\\s*:\\s*\"(\\d+)\"",
            ])
        guard let roomId, !roomId.isEmpty else {
            throw APIError.unsupported("抖音真实 roomId 解析失败(webRid=\(webRid))")
        }
        return DouyinInit(roomId: roomId, userUniqueId: userUniqueId, cookie: cookie)
    }

    private static func douyinExtract(_ html: String, patterns: [String]) -> String? {
        for pattern in patterns {
            guard let regex = try? NSRegularExpression(pattern: pattern),
                  let match = regex.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
                  match.numberOfRanges > 1, let range = Range(match.range(at: 1), in: html) else { continue }
            let value = String(html[range])
            if !value.isEmpty { return value }
        }
        return nil
    }

    private func douyinWsUrl(base: String, initInfo: DouyinInit) throws -> String {
        let ts = Int64(Date().timeIntervalSince1970 * 1000)
        let params: [(String, String)] = [
            ("app_name", "douyin_web"), ("version_code", "180800"), ("webcast_sdk_version", "1.3.0"),
            ("update_version_code", "1.3.0"), ("compress", "gzip"),
            ("cursor", "h-1_t-\(ts)_r-1_d-1_u-1"), ("host", "https://live.douyin.com"),
            ("aid", "6383"), ("live_id", "1"), ("did_rule", "3"), ("debug", "false"),
            ("maxCacheMessageNumber", "20"), ("endpoint", "live_pc"), ("support_wrds", "1"),
            ("im_path", "/webcast/im/fetch/"), ("user_unique_id", initInfo.userUniqueId),
            ("device_platform", "web"), ("cookie_enabled", "true"), ("screen_width", "1920"),
            ("screen_height", "1080"), ("browser_language", "zh-CN"), ("browser_platform", "Win32"),
            ("browser_name", "Mozilla"),
            ("browser_version", String(Self.douyinUA.dropFirst("Mozilla/".count))),
            ("browser_online", "true"), ("tz_name", "Asia/Shanghai"), ("identity", "audience"),
            ("room_id", initInfo.roomId), ("heartbeatDuration", "0"),
        ]
        // 安卓只对 cursor/host/im_path/browser_version/signature 做 URLEncoder，其余原样拼。
        let encodedKeys: Set<String> = ["cursor", "host", "im_path", "browser_version"]
        let query = params.map { key, value in
            "\(key)=\(encodedKeys.contains(key) ? Self.urlEncode(value) : value)"
        }.joined(separator: "&")
        let signature = try Self.douyinSignature(roomId: initInfo.roomId, userUniqueId: initInfo.userUniqueId)
        return "\(base)\(query)&signature=\(Self.urlEncode(signature))"
    }

    private static func urlEncode(_ string: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._*")
        return string.addingPercentEncoding(withAllowedCharacters: allowed)?
            .replacingOccurrences(of: "%20", with: "+") ?? string
    }

    static let douyinJsShim = """
    var window = this; var self = this; var module = { exports: {} }; var exports = module.exports;
    var navigator = { userAgent: '\(douyinUA)', platform: 'Win32', language: 'zh-CN',
      languages: ['zh-CN'], cookieEnabled: true, hardwareConcurrency: 8, deviceMemory: 8,
      maxTouchPoints: 0, vendor: 'Google Inc.', appName: 'Netscape', appVersion: '5.0',
      product: 'Gecko', onLine: true, plugins: [], mimeTypes: [] };
    var document = { cookie: '', referrer: 'https://live.douyin.com/', title: '',
      documentElement: {}, body: {}, head: {},
      createElement: function() { return { style: {}, getContext: function() { return null; },
        setAttribute: function() {}, appendChild: function() {} }; },
      getElementsByTagName: function() { return []; },
      querySelector: function() { return null; }, addEventListener: function() {} };
    var location = { href: 'https://live.douyin.com/', protocol: 'https:', host: 'live.douyin.com',
      hostname: 'live.douyin.com', origin: 'https://live.douyin.com', pathname: '/', search: '', hash: '' };
    var screen = { width: 1920, height: 1080, availWidth: 1920, availHeight: 1040, colorDepth: 24, pixelDepth: 24 };
    var localStorage = { getItem: function() { return null; }, setItem: function() {}, removeItem: function() {} };
    var sessionStorage = localStorage;
    var history = { length: 1 };
    var performance = { now: function() { return Date.now(); }, timing: {}, getEntriesByType: function() { return []; } };
    var XMLHttpRequest = function() {};
    """
    /// WebMsSDK signature：JavaScriptCore 跑 Bundle 里的 webmssdk.js
    /// （chenggx/douyin-parse-danmu bin/webmssdk.js，入口 getSignature）。
    private static func douyinSignature(roomId: String, userUniqueId: String) throws -> String {
        let keys = ["live_id", "aid", "version_code", "webcast_sdk_version", "room_id", "sub_room_id",
                    "sub_channel_id", "did_rule", "user_unique_id", "device_platform", "device_type",
                    "ac", "identity"]
        let values = ["live_id": "1", "aid": "6383", "version_code": "180800",
                      "webcast_sdk_version": "1.3.0", "room_id": roomId, "sub_room_id": "",
                      "sub_channel_id": "", "did_rule": "3", "user_unique_id": userUniqueId,
                      "device_platform": "web", "device_type": "", "ac": "", "identity": "audience"]
        let stub = DanmakuHTTP.md5Hex(keys.map { "\($0)=\(values[$0] ?? "")" }.joined(separator: ","))
        guard let url = Bundle.main.url(forResource: "webmssdk", withExtension: "js"),
              let js = try? String(contentsOf: url, encoding: .utf8) else {
            throw APIError.unsupported("抖音弹幕缺 webmssdk.js 签名资源")
        }
        guard let context = JSContext() else { throw APIError.unsupported("抖音签名 JSContext 创建失败") }
        // chenggx/douyin-parse-danmu 的 bin/webmssdk.js 入口是 getSignature(md5)，
        // 需要浏览器环境垫片（window/navigator/document/module）。
        context.evaluateScript(Self.douyinJsShim)
        context.evaluateScript(js)
        for _ in 0..<12 {
            let sig = context.objectForKeyedSubscript("getSignature")?
                .call(withArguments: [stub])?.toString()?
                .trimmingCharacters(in: .whitespaces) ?? ""
            if !sig.isEmpty, !sig.contains("-"), !sig.contains("="), sig != "undefined" { return sig }
        }
        throw APIError.unsupported("抖音 WebMsSDK signature 生成失败")
    }
}

/// 抖音 protobuf 最小编解码（DouyinProtoLite.kt）。
enum DouyinProto {
    struct PushFrame { var logId: Int64, payloadType: String, payload: Data }
    struct Response { var needAck: Bool, internalExt: String, messages: [(method: String, payload: Data)] }

    private struct Reader {
        let bytes: [UInt8]
        var pos = 0
        var isEof: Bool { pos >= bytes.count }
        mutating func varint() -> Int64? {
            var shift = 0
            var out: Int64 = 0
            while shift < 64 {
                guard pos < bytes.count else { return nil }
                let b = bytes[pos]; pos += 1
                out |= Int64(b & 0x7F) << shift
                if b & 0x80 == 0 { return out }
                shift += 7
            }
            return nil
        }
        mutating func tag() -> (field: Int, wire: Int)? {
            guard !isEof, let key = varint() else { return nil }
            return (Int(key >> 3), Int(key & 0x07))
        }
        mutating func bytesValue() -> Data? {
            guard let len = varint(), len >= 0, pos + Int(len) <= bytes.count else { return nil }
            defer { pos += Int(len) }
            return Data(bytes[pos..<(pos + Int(len))])
        }
        mutating func stringValue() -> String? {
            bytesValue().flatMap { String(data: $0, encoding: .utf8) }
        }
        mutating func skip(wire: Int) -> Bool {
            switch wire {
            case 0: return varint() != nil
            case 1: pos += 8; return pos <= bytes.count
            case 2:
                guard let len = varint(), len >= 0 else { return false }
                pos += Int(len); return pos <= bytes.count
            case 5: pos += 4; return pos <= bytes.count
            default: return false
            }
        }
    }

    static func encodePushFrame(payloadType: String, logId: Int64, payload: Data) -> Data {
        var out = Data()
        func varint(_ value: Int64) {
            var v = UInt64(bitPattern: value)
            while true {
                let b = UInt8(v & 0x7F)
                v >>= 7
                if v == 0 { out.append(b); return }
                out.append(b | 0x80)
            }
        }
        func lenField(_ field: Int, _ bytes: Data) {
            varint(Int64((field << 3) | 2)); varint(Int64(bytes.count)); out += bytes
        }
        varint(Int64(2 << 3)); varint(logId)
        lenField(7, Data(payloadType.utf8))
        if !payload.isEmpty { lenField(8, payload) }
        return out
    }

    static func decodePushFrame(_ data: Data) -> PushFrame? {
        var reader = Reader(bytes: [UInt8](data))
        var logId: Int64 = 0
        var payloadType = ""
        var payload = Data()
        while let (field, wire) = reader.tag() {
            switch field {
            case 2: if wire == 0 { logId = reader.varint() ?? 0 } else if !reader.skip(wire: wire) { return nil }
            case 7: if wire == 2 { payloadType = reader.stringValue() ?? "" } else if !reader.skip(wire: wire) { return nil }
            case 8: if wire == 2 { payload = reader.bytesValue() ?? Data() } else if !reader.skip(wire: wire) { return nil }
            default: if !reader.skip(wire: wire) { return nil }
            }
        }
        guard !payloadType.isEmpty else { return nil }
        return PushFrame(logId: logId, payloadType: payloadType, payload: payload)
    }

    static func decodeResponse(_ data: Data) -> Response? {
        var reader = Reader(bytes: [UInt8](data))
        var messages: [(String, Data)] = []
        var needAck = false
        var internalExt = ""
        while let (field, wire) = reader.tag() {
            switch field {
            case 1:
                if wire == 2, let raw = reader.bytesValue(), let msg = decodeMessage(raw) { messages.append(msg) }
                else if wire != 2, !reader.skip(wire: wire) { return nil }
            case 5: if wire == 2 { internalExt = reader.stringValue() ?? "" } else if !reader.skip(wire: wire) { return nil }
            case 9: if wire == 0 { needAck = (reader.varint() ?? 0) != 0 } else if !reader.skip(wire: wire) { return nil }
            default: if !reader.skip(wire: wire) { return nil }
            }
        }
        return Response(needAck: needAck, internalExt: internalExt, messages: messages)
    }

    private static func decodeMessage(_ data: Data) -> (String, Data)? {
        var reader = Reader(bytes: [UInt8](data))
        var method = ""
        var payload = Data()
        while let (field, wire) = reader.tag() {
            switch field {
            case 1: if wire == 2 { method = reader.stringValue() ?? "" } else if !reader.skip(wire: wire) { return nil }
            case 2: if wire == 2 { payload = reader.bytesValue() ?? Data() } else if !reader.skip(wire: wire) { return nil }
            default: if !reader.skip(wire: wire) { return nil }
            }
        }
        guard !method.isEmpty, !payload.isEmpty else { return nil }
        return (method, payload)
    }

    static func decodeChat(_ data: Data) -> (String, String)? {
        var reader = Reader(bytes: [UInt8](data))
        var content = ""
        var nick = ""
        while let (field, wire) = reader.tag() {
            switch field {
            case 2:
                if wire == 2, let user = reader.bytesValue() { nick = decodeUserNick(user) }
                else if wire != 2, !reader.skip(wire: wire) { return nil }
            case 3: if wire == 2 { content = reader.stringValue() ?? "" } else if !reader.skip(wire: wire) { return nil }
            default: if !reader.skip(wire: wire) { return nil }
            }
        }
        guard !content.isEmpty else { return nil }
        return (nick.isEmpty ? "匿名" : nick, content)
    }

    /// 礼物：user=7、gift=15（name 在 gift 子消息里）、repeat_count=5。
    static func decodeGift(_ data: Data) -> (String, String)? {
        var reader = Reader(bytes: [UInt8](data))
        var nick = "", giftName = "", count: Int64 = 1
        while let (field, wire) = reader.tag() {
            switch field {
            case 5: if wire == 0 { count = reader.varint() ?? 1 } else if !reader.skip(wire: wire) { return nil }
            case 7:
                if wire == 2, let user = reader.bytesValue() { nick = decodeUserNick(user) }
                else if wire != 2, !reader.skip(wire: wire) { return nil }
            case 15:
                if wire == 2, let gift = reader.bytesValue() { giftName = decodeGiftName(gift) }
                else if wire != 2, !reader.skip(wire: wire) { return nil }
            default: if !reader.skip(wire: wire) { return nil }
            }
        }
        guard !nick.isEmpty else { return nil }
        return (nick, "送出 \(giftName.isEmpty ? "礼物" : giftName) ×\(max(count, 1))")
    }
    private static func decodeGiftName(_ data: Data) -> String {
        var reader = Reader(bytes: [UInt8](data))
        var best = ""
        while let (field, wire) = reader.tag() {
            if wire == 2, let value = reader.stringValue() {
                if !value.hasPrefix("http"), value.count >= 2, value.count <= 20,
                   best.isEmpty || field == 16 { best = value }
            } else if !reader.skip(wire: wire) { return best }
        }
        return best
    }
    /// 进场：user=2、member_count=3（在线人数）。
    static func decodeMember(_ data: Data) -> (String, Int)? {
        var reader = Reader(bytes: [UInt8](data))
        var nick = "", count: Int64 = 0
        while let (field, wire) = reader.tag() {
            switch field {
            case 2:
                if wire == 2, let user = reader.bytesValue() { nick = decodeUserNick(user) }
                else if wire != 2, !reader.skip(wire: wire) { return nil }
            case 3: if wire == 0 { count = reader.varint() ?? 0 } else if !reader.skip(wire: wire) { return nil }
            default: if !reader.skip(wire: wire) { return nil }
            }
        }
        guard !nick.isEmpty else { return nil }
        return (nick, Int(count))
    }
    static func decodeSocial(_ data: Data) -> String? {
        var reader = Reader(bytes: [UInt8](data))
        while let (field, wire) = reader.tag() {
            if field == 2, wire == 2, let user = reader.bytesValue() {
                let nick = decodeUserNick(user)
                return nick.isEmpty ? nil : nick
            }
            if !reader.skip(wire: wire) { return nil }
        }
        return nil
    }
    /// 在线人数：total=2，popularity=5 兜底。
    static func decodeOnline(_ data: Data) -> Int {
        var reader = Reader(bytes: [UInt8](data))
        var total: Int64 = 0, popularity: Int64 = 0
        while let (field, wire) = reader.tag() {
            if wire == 0, field == 2 || field == 5 {
                let value = reader.varint() ?? 0
                if field == 2 { total = value } else { popularity = value }
            } else if !reader.skip(wire: wire) { break }
        }
        return Int(total > 0 ? total : popularity)
    }
    private static func decodeUserNick(_ data: Data) -> String {
        var reader = Reader(bytes: [UInt8](data))
        while let (field, wire) = reader.tag() {
            if field == 3, wire == 2 { return reader.stringValue() ?? "" }
            if !reader.skip(wire: wire) { return "" }
        }
        return ""
    }
}
