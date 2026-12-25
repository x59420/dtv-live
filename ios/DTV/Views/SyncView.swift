import AVFoundation
import Darwin
import Foundation
import Network
import Observation
import SwiftUI
import UniformTypeIdentifiers
import VisionKit

/// 局域网导入/共享，协议与安卓 LanSync.kt（上游 dtv_mobile / 桌面 DTV）一致：
/// 同 kind、version、固定端口、HTTP 路径、Bonjour 服务类型与 payload entries，
/// 可与安卓端互导。导入只增量合并关注与弹幕屏蔽词，永不删除。
enum LanSync {
    static let kind = "dtv-lan-sync"
    static let version = 1
    static let fixedPort = 38999
    static let httpPath = "/dtv-sync"
    static let payloadPath = "/dtv-sync/payload"
    static let defaultToken = "dtv"
    static let serviceType = "_dtv-lan-sync._tcp"
    private static let maxPayloadChars = 5_000_000

    struct ImportData: Sendable {
        var streamers: [Streamer]
        var keywords: [String]
    }

    struct Peer: Identifiable, Hashable, Sendable {
        var name: String
        var host: String
        var port: Int
        var token: String?
        var id: String { "\(name)-\(host)-\(port)" }
        var baseUrl: String { "http://\(host):\(port)" }
    }

    struct ShareInfo: Sendable {
        var port: Int
        var hosts: [String]
        var token: String
        /// 别的设备真正能连上的第一个局域网地址。
        var lanHost: String? { hosts.first { $0 != "127.0.0.1" && $0 != "localhost" } }
        func shareUrl(host: String) -> String { "http://\(host):\(port)\(httpPath)?token=\(token)" }
    }

    struct SyncError: LocalizedError {
        var message: String
        var errorDescription: String? { message }
    }

    // MARK: payload 构建 / 解析

    @MainActor
    static func buildPayload(library: LibraryStore) -> [String: Any] {
        let followed: [[String: Any]] = library.follows.map { streamer in
            [
                "id": streamer.roomId,
                "platform": platformName(streamer.platform),
                "nickname": streamer.name,
                "avatarUrl": streamer.avatarURL?.absoluteString ?? "",
                "roomTitle": streamer.title.isEmpty ? NSNull() : streamer.title,
                "currentRoomId": streamer.roomId,
                "liveStatus": streamer.isLive ? "LIVE" : "OFFLINE",
            ]
        }
        let entries: [String: Any] = [
            "followedStreamers": jsonText(followed),
            "danmu_block_keywords": jsonText(library.currentBlockKeywords()),
        ]
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.1.0"
        return [
            "kind": kind,
            "version": version,
            "exportedAt": isoTimestamp(),
            "source": ["client": "mobile", "appVersion": appVersion],
            "entries": entries,
        ]
    }

    static func buildManifest(payload: [String: Any]) -> [String: Any] {
        let entries = payload["entries"] as? [String: Any] ?? [:]
        func count(_ key: String) -> Int {
            guard let raw = entries[key] as? String, !raw.isEmpty,
                  let array = (try? JSONSerialization.jsonObject(with: Data(raw.utf8))) as? [Any]
            else { return 0 }
            return array.count
        }
        let total = entries.reduce(0) { $0 + $1.key.count + (($1.value as? String)?.count ?? 0) }
        return [
            "kind": payload["kind"] as? String ?? kind,
            "version": payload["version"] as? Int ?? version,
            "exportedAt": payload["exportedAt"] as? String ?? "",
            "source": payload["source"] as? [String: Any] ?? ["client": "mobile"],
            "summary": [
                "followedStreamers": count("followedStreamers"),
                "followFolders": count("followFolders"),
                "followListOrder": count("followListOrder"),
                "customCategories": count("dtv_custom_categories_v1"),
                "totalBytes": total,
            ],
        ]
    }

    /// 解析并校验对方 payload，失败抛人话错误（照安卓 parseLanSyncPayload）。
    static func parsePayload(_ data: Data) throws -> ImportData {
        guard let payload = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            throw SyncError(message: "对方返回的数据看不懂，不是 DTV 的共享数据")
        }
        let payloadKind = payload["kind"] as? String ?? ""
        guard payloadKind == kind else { throw SyncError(message: "不支持的同步数据类型：\(payloadKind)") }
        let payloadVersion = payload["version"] as? Int ?? -1
        guard payloadVersion == version else { throw SyncError(message: "不支持的同步协议版本：\(payloadVersion)") }
        let entries = payload["entries"] as? [String: Any] ?? [:]
        let chars = entries.reduce(0) { $0 + $1.key.count + (($1.value as? String)?.count ?? 0) }
        guard chars <= maxPayloadChars else { throw SyncError(message: "同步数据过大：\(chars) 字符") }

        var streamers: [Streamer] = []
        let followed = jsonArray(entries["followedStreamers"] as? String)
        if !followed.isEmpty {
            for object in followed {
                guard let platform = platform(named: object.string("platform")) else { continue }
                let roomId = [object.string("currentRoomId"), object.string("id")]
                    .first { !$0.trimmingCharacters(in: .whitespaces).isEmpty }?
                    .trimmingCharacters(in: .whitespaces) ?? ""
                guard !roomId.isEmpty else { continue }
                let nickname = object.string("nickname")
                streamers.append(Streamer(
                    platform: platform, roomId: roomId,
                    name: nickname.isEmpty ? roomId : nickname,
                    title: object.string("roomTitle"),
                    avatarURL: object.url("avatarUrl"),
                    isLive: object.string("liveStatus").uppercased() == "LIVE"
                ))
            }
        } else {
            // 桌面端 payload 没有 followedStreamers 时，关注键在分组/排序里，照安卓一并导入。
            var seen = Set<String>()
            func addKey(platformRaw: String, idRaw: String) {
                guard let platform = platform(named: platformRaw) else { return }
                let id = idRaw.trimmingCharacters(in: .whitespaces)
                guard !id.isEmpty, seen.insert("\(platformName(platform)):\(id)").inserted else { return }
                streamers.append(Streamer(platform: platform, roomId: id, name: id, title: "", isLive: true))
            }
            for folder in jsonArray(entries["followFolders"] as? String) {
                for key in folder["streamerIds"] as? [String] ?? [] {
                    let parts = key.split(separator: ":", maxSplits: 1).map(String.init)
                    if parts.count >= 2 { addKey(platformRaw: parts[0], idRaw: parts[1]) }
                }
            }
            for item in jsonArray(entries["followListOrder"] as? String) where item.string("type") == "streamer" {
                let data = item.dict("data")
                addKey(platformRaw: data.string("platform"), idRaw: data.string("id"))
            }
        }
        let keywords = (jsonValue(entries["danmu_block_keywords"] as? String) as? [String]) ?? []
        return ImportData(streamers: streamers, keywords: keywords)
    }

    // MARK: 导入客户端

    /// 接受裸 IP、host:port 或完整共享链接，返回 base URL 与 token（照安卓 normalizeImportTarget）。
    static func normalizeImportTarget(_ input: String) throws -> (baseUrl: String, token: String) {
        let raw = input.trimmingCharacters(in: .whitespaces)
        guard !raw.isEmpty else { throw SyncError(message: "请输入共享端 IP 或地址") }
        let withScheme: String
        if raw.contains("://") {
            withScheme = raw
        } else if raw.contains("/") || raw.contains("?") || raw.contains(":") {
            withScheme = "http://" + raw
        } else {
            withScheme = "http://\(raw):\(fixedPort)"
        }
        guard let components = URLComponents(string: withScheme), let host = components.host else {
            throw SyncError(message: "地址看不懂，请输入共享端 IP 或完整链接")
        }
        let token = components.queryItems?.first { $0.name == "token" }?.value.flatMap {
            $0.isEmpty ? nil : $0
        } ?? defaultToken
        return ("http://\(host):\(components.port ?? fixedPort)", token)
    }

    static func fetchPayload(baseUrl: String, token: String) async throws -> ImportData {
        guard let url = URL(string: "\(baseUrl)\(payloadPath)?token=\(token)") else {
            throw SyncError(message: "地址看不懂，请输入共享端 IP 或完整链接")
        }
        var request = URLRequest(url: url, timeoutInterval: 10)
        request.httpMethod = "GET"
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, http.statusCode != 200 {
            throw SyncError(message: "对方共享端返回了 \(http.statusCode)，确认对方已开始共享")
        }
        return try parsePayload(data)
    }

    /// 互推：把我的关注 payload 主动推给对方共享端（对方需支持 /dtv-sync/push，
    /// 本应用新版支持；安卓旧版会回 404/405，这里报人话）。
    @MainActor
    static func pushPayload(baseUrl: String, token: String, library: LibraryStore) async throws -> (addedFollows: Int, addedKeywords: Int) {
        guard let url = URL(string: "\(baseUrl)/dtv-sync/push?token=\(token)") else {
            throw SyncError(message: "地址看不懂")
        }
        var request = URLRequest(url: url, timeoutInterval: 15)
        request.httpMethod = "POST"
        request.httpBody = Data(jsonText(buildPayload(library: library)).utf8)
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, http.statusCode == 200 else {
            throw SyncError(message: "对方不支持互推或没开共享（\((response as? HTTPURLResponse)?.statusCode ?? 0)），让对方更新应用并开始局域网共享")
        }
        let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
        return (root.int("addedFollows"), root.int("addedKeywords"))
    }

    // MARK: 工具

    static func platformName(_ platform: Platform) -> String {
        switch platform {
        case .douyu: "DOUYU"
        case .huya: "HUYA"
        case .douyin: "DOUYIN"
        case .bilibili: "BILIBILI"
        case .kuaishou: "KUAISHOU"
        }
    }

    private static func platform(named raw: String) -> Platform? {
        switch raw.trimmingCharacters(in: .whitespaces).uppercased() {
        case "DOUYU": .douyu
        case "HUYA": .huya
        case "DOUYIN": .douyin
        case "BILIBILI": .bilibili
        case "KUAISHOU": .kuaishou
        default: Platform(rawValue: raw.trimmingCharacters(in: .whitespaces))
        }
    }

    static func jsonText(_ object: Any) -> String {
        guard let data = try? JSONSerialization.data(withJSONObject: object),
              let text = String(data: data, encoding: .utf8) else { return "{}" }
        return text
    }

    private static func jsonValue(_ raw: String?) -> Any? {
        guard let raw, !raw.isEmpty else { return nil }
        return try? JSONSerialization.jsonObject(with: Data(raw.utf8))
    }

    private static func jsonArray(_ raw: String?) -> [[String: Any]] {
        jsonValue(raw) as? [[String: Any]] ?? []
    }

    private static func isoTimestamp() -> String {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return formatter.string(from: Date())
    }

    /// 本机局域网 IPv4 地址（照安卓 lanHosts，含回环）。
    static func lanHosts() -> [String] {
        var hosts = ["127.0.0.1", "localhost"]
        var interfaces: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&interfaces) == 0, let first = interfaces else { return hosts }
        defer { freeifaddrs(interfaces) }
        var pointer: UnsafeMutablePointer<ifaddrs>? = first
        while let current = pointer {
            defer { pointer = current.pointee.ifa_next }
            guard let address = current.pointee.ifa_addr,
                  address.pointee.sa_family == UInt8(AF_INET) else { continue }
            var hostname = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            if getnameinfo(address, socklen_t(address.pointee.sa_len),
                           &hostname, socklen_t(hostname.count), nil, 0, NI_NUMERICHOST) == 0 {
                let ip = String(decoding: hostname.prefix { $0 != 0 }.map { UInt8(bitPattern: $0) },
                                as: UTF8.self)
                if ip != "127.0.0.1" { hosts.append(ip) }
            }
        }
        return Array(Set(hosts)).sorted()
    }

    /// 只接受私有网段来源（照安卓 isPrivateIp）。
    static func isPrivateIp(_ host: String) -> Bool {
        let value = host.lowercased()
        if value == "localhost" || value == "::1" { return true }
        if value.hasPrefix("fe80:") || value.hasPrefix("fc") || value.hasPrefix("fd") { return true }
        let parts = value.split(separator: ".").compactMap { Int($0) }
        guard parts.count == 4 else { return false }
        return parts[0] == 127 || parts[0] == 10
            || (parts[0] == 172 && (16...31).contains(parts[1]))
            || (parts[0] == 192 && parts[1] == 168)
            || (parts[0] == 169 && parts[1] == 254)
    }
}

// MARK: - 共享服务端（Bonjour 广播 + HTTP，照安卓 LanSyncShareServer）

@MainActor
@Observable
final class LanSyncShareServer {
    static let shared = LanSyncShareServer()
    private(set) var shareInfo: LanSync.ShareInfo?
    private(set) var lastError: String?
    /// 最近一次收到互推的结果，界面展示。
    private(set) var lastPushMessage: String?
    private weak var library: LibraryStore?
    private var listener: NWListener?
    private var manifestText = ""
    private var payloadText = ""
    private var triedFixedPort = false

    var isRunning: Bool { shareInfo != nil }

    /// payload 在开始共享时定格，再次开始会按当前数据重建（照安卓）。
    func start(library: LibraryStore) {
        stop()
        self.library = library
        lastError = nil
        lastPushMessage = nil
        let payload = LanSync.buildPayload(library: library)
        manifestText = LanSync.jsonText(LanSync.buildManifest(payload: payload))
        payloadText = LanSync.jsonText(payload)
        triedFixedPort = true
        listen(on: NWEndpoint.Port(integerLiteral: UInt16(LanSync.fixedPort)))
    }

    func stop() {
        listener?.cancel()
        listener = nil
        shareInfo = nil
    }

    private func listen(on port: NWEndpoint.Port) {
        do {
            let listener = try NWListener(using: .tcp, on: port)
            self.listener = listener
            listener.service = NWListener.Service(
                name: Self.serviceName(port: Int(port.rawValue)),
                type: LanSync.serviceType,
                txtRecord: NWTXTRecord([
                    "kind": LanSync.kind,
                    "ver": String(LanSync.version),
                    "path": LanSync.httpPath,
                    "token": LanSync.defaultToken,
                ])
            )
            listener.stateUpdateHandler = { [weak self] state in
                MainActor.assumeIsolated {
                guard let self else { return }
                switch state {
                case .ready:
                    let actualPort = Int(listener.port?.rawValue ?? port.rawValue)
                    self.shareInfo = LanSync.ShareInfo(port: actualPort, hosts: LanSync.lanHosts(),
                                                  token: LanSync.defaultToken)
                case .failed(let error):
                    if self.triedFixedPort {
                        // 固定端口被占就退到随机端口，Bonjour TXT 里带实际端口（照安卓）。
                        self.triedFixedPort = false
                        self.listen(on: .any)
                    } else {
                        self.lastError = "开始共享失败：\(error.localizedDescription)"
                        self.stop()
                    }
                default:
                    break
                }
                }
            }
            listener.newConnectionHandler = { [weak self] connection in
                MainActor.assumeIsolated { self?.handle(connection) }
            }
            listener.start(queue: .main)
        } catch {
            if triedFixedPort {
                triedFixedPort = false
                listen(on: .any)
            } else {
                lastError = "开始共享失败：\(error.localizedDescription)"
            }
        }
    }

    private static func serviceName(port: Int) -> String {
        let model = ProcessInfo.processInfo.hostName.lowercased()
        let sanitized = model.map { character -> Character in
            character.isLetter || character.isNumber || character == "-" || character == "_"
                ? character : "-"
        }
        return "dtv-sync-\(String(sanitized))-\(port)"
    }

    private func handle(_ connection: NWConnection) {
        connection.start(queue: .main)
        receive(on: connection, buffer: Data())
    }

    private func receive(on connection: NWConnection, buffer: Data) {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 65536) { [weak self] data, _, isComplete, _ in
            MainActor.assumeIsolated {
                guard let self else { connection.cancel(); return }
                var buffer = buffer
                if let data { buffer.append(data) }
                let headerEnd = buffer.range(of: Data("\r\n\r\n".utf8))
                // POST 互推 body 可能分片到达：按 Content-Length 收全再处理（上限 5MB）。
                var expected = 0
                if let headerEnd {
                    let head = String(decoding: buffer[..<headerEnd.lowerBound], as: UTF8.self)
                    for line in head.split(separator: "\r\n") {
                        let kv = line.split(separator: ":", maxSplits: 1).map {
                            $0.trimmingCharacters(in: .whitespaces)
                        }
                        if kv.count == 2, kv[0].lowercased() == "content-length" {
                            expected = headerEnd.upperBound + (Int(kv[1]) ?? 0)
                        }
                    }
                }
                if !isComplete, buffer.count < 5_000_000,
                   headerEnd == nil || buffer.count < expected {
                    self.receive(on: connection, buffer: buffer)
                    return
                }
                self.respond(connection, request: String(decoding: buffer, as: UTF8.self))
            }
        }
    }

    private func respond(_ connection: NWConnection, request: String) {
        let requestLine = request.split(separator: "\r\n", maxSplits: 1).first.map(String.init) ?? ""
        let parts = requestLine.split(separator: " ").map(String.init)
        let target = parts.count > 1 ? parts[1] : ""
        let path = target.split(separator: "?", maxSplits: 1).first.map(String.init) ?? ""
        let query = target.split(separator: "?", maxSplits: 1).dropFirst().first.map(String.init) ?? ""
        let providedToken = query.split(separator: "&").compactMap { pair -> String? in
            let kv = pair.split(separator: "=", maxSplits: 1).map(String.init)
            guard kv.count == 2, kv[0] == "token" else { return nil }
            return kv[1].removingPercentEncoding ?? kv[1]
        }.first ?? ""
        let remoteHost = Self.remoteHost(connection)

        let code: Int
        let body: String
        let type: String
        if parts.first == "POST", path == "/dtv-sync/push" {
            // 互推接收：校验 token 与私网后增量合并，永不删除（与导入同规则）。
            if providedToken != LanSync.defaultToken {
                (code, body, type) = (401, "Unauthorized.", "text/plain")
            } else if !LanSync.isPrivateIp(remoteHost) {
                (code, body, type) = (403, "Forbidden: non-private network.", "text/plain")
            } else if let library,
                      let bodyStart = request.range(of: "\r\n\r\n"),
                      let payload = try? LanSync.parsePayload(Data(request[bodyStart.upperBound...].utf8)) {
                let result = library.mergeImported(streamers: payload.streamers, keywords: payload.keywords)
                lastPushMessage = "收到互推：新增关注 \(result.addedFollows)，新增屏蔽词 \(result.addedKeywords)"
                (code, body, type) = (200,
                    "{\"addedFollows\":\(result.addedFollows),\"addedKeywords\":\(result.addedKeywords)}",
                    "application/json; charset=utf-8")
            } else {
                (code, body, type) = (400, "Bad payload.", "text/plain")
            }
        } else if parts.first != "GET" {
            (code, body, type) = (405, "Method Not Allowed", "text/plain")
        } else if providedToken != LanSync.defaultToken {
            (code, body, type) = (401, "Unauthorized.", "text/plain")
        } else if !LanSync.isPrivateIp(remoteHost) {
            (code, body, type) = (403, "Forbidden: non-private network.", "text/plain")
        } else if path == LanSync.httpPath {
            (code, body, type) = (200, manifestText, "application/json; charset=utf-8")
        } else if path == LanSync.payloadPath {
            (code, body, type) = (200, payloadText, "application/json; charset=utf-8")
        } else {
            (code, body, type) = (404, "Not Found", "text/plain")
        }
        let bodyData = Data(body.utf8)
        let head = "HTTP/1.1 \(code) \(code == 200 ? "OK" : "Error")\r\n"
            + "Content-Type: \(type)\r\nContent-Length: \(bodyData.count)\r\nConnection: close\r\n\r\n"
        connection.send(content: Data(head.utf8) + bodyData, completion: .contentProcessed { _ in
            connection.cancel()
        })
    }

    private static func remoteHost(_ connection: NWConnection) -> String {
        guard case .hostPort(let host, _) = connection.currentPath?.remoteEndpoint else { return "" }
        switch host {
        case .ipv4(let address): return address.debugDescription
        case .ipv6(let address): return address.debugDescription
        case .name(let name, _): return name
        @unknown default: return "\(host)"
        }
    }
}

// MARK: - Bonjour 发现（照安卓 discoverLanSyncPeers）

/// NetServiceBrowser 委托都在主运行循环回调，状态只在主线程碰。
@MainActor
private final class LanSyncDiscovery: NSObject, @preconcurrency NetServiceBrowserDelegate, @preconcurrency NetServiceDelegate {
    private let browser = NetServiceBrowser()
    private var services: [String: NetService] = [:]
    private var peers: [String: LanSync.Peer] = [:]
    private var continuation: CheckedContinuation<[LanSync.Peer], Error>?
    private var finished = false

    func discover(timeout: TimeInterval = 3) async throws -> [LanSync.Peer] {
        try await withCheckedThrowingContinuation { continuation in
            MainActor.assumeIsolated {
                self.continuation = continuation
                browser.delegate = self
                browser.searchForServices(ofType: LanSync.serviceType + ".", inDomain: "local.")
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + timeout) { [weak self] in
                MainActor.assumeIsolated {
                    self?.finish(with: .success(self?.sortedPeers ?? []))
                }
            }
        }
    }

    private var sortedPeers: [LanSync.Peer] { peers.values.sorted { $0.name < $1.name } }

    private func finish(with result: Result<[LanSync.Peer], Error>) {
        guard !finished else { return }
        finished = true
        browser.stop()
        services.values.forEach { $0.stop() }
        continuation?.resume(with: result)
        continuation = nil
    }

    func netServiceBrowser(_ browser: NetServiceBrowser, didNotSearch errorDict: [String: NSNumber]) {
        let code = errorDict[NetService.errorCode]?.intValue ?? -1
        finish(with: .failure(LanSync.SyncError(message: "局域网搜索失败：\(code)")))
    }

    func netServiceBrowser(_ browser: NetServiceBrowser, didFind service: NetService, moreComing: Bool) {
        guard services[service.name] == nil else { return }
        services[service.name] = service
        service.delegate = self
        service.resolve(withTimeout: 2)
    }

    func netServiceBrowser(_ browser: NetServiceBrowser, didRemove service: NetService, moreComing: Bool) {
        services[service.name]?.stop()
        services[service.name] = nil
        peers[service.name] = nil
    }

    func netServiceDidResolveAddress(_ sender: NetService) {
        guard var host = sender.hostName, sender.port > 0 else { return }
        if host.hasSuffix(".") { host.removeLast() }
        var txt: [String: String] = [:]
        if let data = sender.txtRecordData() {
            for (key, value) in NetService.dictionary(fromTXTRecord: data) {
                txt[key] = String(decoding: value, as: UTF8.self)
            }
        }
        guard txt["kind"] == LanSync.kind, txt["path"] == LanSync.httpPath else { return }
        peers[sender.name] = LanSync.Peer(name: sender.name, host: host, port: sender.port,
                                          token: txt["token"])
    }

    func netService(_ sender: NetService, didNotResolve errorDict: [String: NSNumber]) {
        services[sender.name] = nil
    }
}

// MARK: - 界面

/// 旧版 iOS 导出格式，文件导入时兼容。
private struct LegacySyncPayload: Codable {
    var follows: [Streamer]
    var pinned: [Streamer]
    var recent: [Streamer]
}

struct SyncView: View {
    @Environment(LibraryStore.self) private var library
    @Environment(\.dismiss) private var dismiss
    @State private var tab = 0
    @State private var target = ""
    @State private var message: String?
    @State private var messageIsError = false
    @State private var importingFile = false
    @State private var peers: [LanSync.Peer] = []
    @State private var searching = false
    @State private var importing = false
    @State private var scanning = false
    @State private var webdavURL = ""
    @State private var webdavUser = ""
    @State private var webdavPassword = ""
    @State private var backupPassword = ""
    @State private var backupBusy = false
    @State private var encryptedFileURL: URL?
    private var server: LanSyncShareServer { .shared }

    var body: some View {
        NavigationStack {
            Form {
                Picker("方式", selection: $tab) {
                    Text("导出共享").tag(0)
                    Text("导入").tag(1)
                    Text("备份").tag(2)
                }
                .pickerStyle(.segmented)
                if tab == 0 {
                    exportSection
                } else if tab == 1 {
                    importSection
                } else {
                    backupSection
                }
                if let message {
                    Section {
                        Label(message, systemImage: messageIsError ? "exclamationmark.triangle.fill" : "checkmark.circle.fill")
                            .foregroundStyle(messageIsError ? .red : .green)
                    }
                }
            }
            .navigationTitle("数据同步")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("完成") { self.dismiss() } }
            }
            .sheet(isPresented: $scanning) {
                QRScannerView { code in
                    scanning = false
                    target = code
                    Task {
                        do {
                            let normalized = try LanSync.normalizeImportTarget(code)
                            await importFrom(baseUrl: normalized.baseUrl, token: normalized.token)
                        } catch { show("扫到的内容不是共享链接", isError: true) }
                    }
                }
            }
            .fileImporter(isPresented: $importingFile, allowedContentTypes: [.json]) { result in
                switch result {
                case .success(let url):
                    self.importFile(url)
                case .failure(let error):
                    self.show("导入失败：\(error.localizedDescription)", isError: true)
                }
            }
        }
        .presentationDetents([.medium, .large])
        .onAppear {
            let config = WebDAVClient.loadConfig()
            webdavURL = config.baseURL
            webdavUser = config.username
            webdavPassword = config.password
        }
    }

    @ViewBuilder
    private var backupSection: some View {
        Section {
            SecureField("加密密码", text: $backupPassword)
            Button("生成加密备份文件") {
                do {
                    let plain = Data(LanSync.jsonText(LanSync.buildPayload(library: library)).utf8)
                    let encrypted = try BackupCrypto.encrypt(plain, password: backupPassword)
                    let url = FileManager.default.temporaryDirectory
                        .appendingPathComponent("dtv-sync-encrypted.json")
                    try encrypted.write(to: url)
                    encryptedFileURL = url
                    show("加密备份已生成，点下面分享")
                } catch {
                    show((error as? LocalizedError)?.errorDescription ?? "加密失败", isError: true)
                }
            }
            .disabled(backupPassword.isEmpty)
            if let encryptedFileURL {
                ShareLink(item: encryptedFileURL) {
                    Label("分享加密备份", systemImage: "lock.doc")
                }
            }
        } header: {
            Text("加密备份")
        } footer: {
            Text("AES-GCM 加密，密码经 HKDF 派生密钥。导入加密文件前先在这里填同一密码，再去导入页选文件。密码忘了数据找不回。")
        }
        Section {
            TextField("WebDAV 地址 https://…", text: $webdavURL)
                .keyboardType(.URL)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            TextField("账号", text: $webdavUser)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            SecureField("密码", text: $webdavPassword)
            Button("保存并测试连接") { Task { await webdavTest() } }
                .disabled(backupBusy || webdavURL.isEmpty)
            Button("上传备份到 WebDAV") { Task { await webdavUpload(encrypted: false) } }
                .disabled(backupBusy || webdavURL.isEmpty)
            Button("上传加密备份到 WebDAV") { Task { await webdavUpload(encrypted: true) } }
                .disabled(backupBusy || webdavURL.isEmpty || backupPassword.isEmpty)
            Button("从 WebDAV 下载备份并导入") { Task { await webdavDownload(encrypted: false) } }
                .disabled(backupBusy || webdavURL.isEmpty)
            Button("从 WebDAV 下载加密备份并导入") { Task { await webdavDownload(encrypted: true) } }
                .disabled(backupBusy || webdavURL.isEmpty || backupPassword.isEmpty)
        } header: {
            Text("WebDAV")
        } footer: {
            Text("配置存系统钥匙串。文件名固定 dtv-sync.json / dtv-sync-encrypted.json，上传会覆盖同名文件。")
        }
    }

    private var webdavClient: WebDAVClient {
        WebDAVClient(baseURL: webdavURL, username: webdavUser, password: webdavPassword)
    }
    private func webdavTest() async {
        backupBusy = true; defer { backupBusy = false }
        webdavClient.saveConfig()
        do {
            try await webdavClient.test()
            show("WebDAV 连接成功")
        } catch {
            show((error as? LocalizedError)?.errorDescription ?? "连接失败", isError: true)
        }
    }
    private func webdavUpload(encrypted: Bool) async {
        backupBusy = true; defer { backupBusy = false }
        webdavClient.saveConfig()
        do {
            let plain = Data(LanSync.jsonText(LanSync.buildPayload(library: library)).utf8)
            let data = encrypted ? try BackupCrypto.encrypt(plain, password: backupPassword) : plain
            try await webdavClient.upload(data, filename: encrypted ? "dtv-sync-encrypted.json" : "dtv-sync.json")
            show(encrypted ? "加密备份已上传" : "备份已上传")
        } catch {
            show((error as? LocalizedError)?.errorDescription ?? "上传失败", isError: true)
        }
    }
    private func webdavDownload(encrypted: Bool) async {
        backupBusy = true; defer { backupBusy = false }
        webdavClient.saveConfig()
        do {
            var data = try await webdavClient.download(
                filename: encrypted ? "dtv-sync-encrypted.json" : "dtv-sync.json")
            if BackupCrypto.isEncrypted(data) {
                data = try BackupCrypto.decrypt(data, password: backupPassword)
            }
            apply(try LanSync.parsePayload(data))
        } catch {
            show((error as? LocalizedError)?.errorDescription ?? "下载导入失败", isError: true)
        }
    }

    @ViewBuilder
    private var exportSection: some View {
        Section {
            ShareLink(item: exportFileURL) {
                Label("共享数据文件", systemImage: "square.and.arrow.up")
            }
        } header: {
            Text("文件")
        } footer: {
            Text("关注 \(library.follows.count) 个、屏蔽词 \(library.currentBlockKeywords().count) 个。分享出去的是数据文件，对方可在本应用里导入。")
        }
        Section("局域网共享") {
            if let pushMessage = server.lastPushMessage {
                Label(pushMessage, systemImage: "tray.and.arrow.down.fill")
                    .foregroundStyle(.green)
            }
            if let info = server.shareInfo {
                if let host = info.lanHost {
                    ShareLink(item: info.shareUrl(host: host)) {
                        Label("共享链接", systemImage: "link")
                    }
                    LabeledContent("共享状态", value: "进行中")
                } else {
                    Text("没找到局域网地址，确认已连 Wi-Fi。")
                        .font(.footnote).foregroundStyle(.secondary)
                }
                Button("停止共享", role: .destructive) { self.server.stop() }
            } else {
                Button {
                    self.server.start(library: self.library)
                    if let error = self.server.lastError { self.show(error, isError: true) }
                } label: {
                    Label("开始局域网共享", systemImage: "wifi")
                }
            }
        }
    }

    @ViewBuilder
    private var importSection: some View {
        Section {
            Button {
                Task { await self.searchDevices() }
            } label: {
                if self.searching {
                    HStack { ProgressView(); Text("正在搜索局域网设备…") }
                } else {
                    Label("搜索局域网设备", systemImage: "magnifyingglass")
                }
            }
            .disabled(searching || importing)
            ForEach(peers) { peer in
                Button {
                    Task { await self.importFrom(baseUrl: peer.baseUrl, token: peer.token ?? LanSync.defaultToken) }
                } label: {
                    Label(peer.name, systemImage: "iphone")
                }
                .disabled(importing)
                .swipeActions {
                    Button("互推我的关注") {
                        Task { await self.pushTo(peer: peer) }
                    }
                }
            }
        }
        Section {
            Button { self.startScan() } label: {
                Label("扫码导入", systemImage: "qrcode.viewfinder")
            }
            .disabled(importing)
            Button { self.importingFile = true } label: {
                Label("文件导入", systemImage: "doc.badge.plus")
            }
            .disabled(importing)
        } footer: {
            Text("导入只新增本地没有的关注和屏蔽词，不会删除已有数据。")
        }
        Section("手动输入地址") {
            HStack {
                TextField("共享端地址", text: $target)
                    .keyboardType(.asciiCapable)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                Button("导入") {
                    Task {
                        do {
                            let normalized = try LanSync.normalizeImportTarget(self.target)
                            await self.importFrom(baseUrl: normalized.baseUrl, token: normalized.token)
                        } catch {
                            self.show(error.localizedDescription, isError: true)
                        }
                    }
                }
                .disabled(importing || target.trimmingCharacters(in: .whitespaces).isEmpty)
            }
        }
    }

    private var exportFileURL: URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("dtv-sync.json")
        try? LanSync.jsonText(LanSync.buildPayload(library: library)).write(to: url, atomically: true, encoding: .utf8)
        return url
    }

    /// 扫码入口：不支持/没权限都明说，不再点了没反应。
    private func startScan() {
        guard DataScannerViewController.isSupported else {
            show("此设备不支持扫码，可以用文件导入或手动输入地址", isError: true)
            return
        }
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            scanning = true
        case .notDetermined:
            // 用 async 版请求权限：completion 版回调由系统在非主线程触发，
            // Swift 6 下这个闭包会继承主线程隔离，回调一到就撞断言闪退。
            Task {
                let granted = await AVCaptureDevice.requestAccess(for: .video)
                if granted {
                    scanning = true
                } else {
                    show("没给相机权限，扫不了码。去系统设置里给本应用开相机，或用文件导入", isError: true)
                }
            }
        default:
            show("相机权限没开，扫不了码。去系统设置里给本应用开相机，或用文件导入", isError: true)
        }
    }

    private func show(_ text: String, isError: Bool = false) {
        message = text
        messageIsError = isError
    }

    private func searchDevices() async {
        guard !searching else { return }
        searching = true
        defer { searching = false }
        do {
            peers = try await LanSyncDiscovery().discover()
            show(peers.isEmpty ? "没搜到共享设备，确认对方已开始共享且在同一局域网" : "搜到 \(peers.count) 台共享设备")
        } catch {
            show(error.localizedDescription, isError: true)
        }
    }

    private func pushTo(peer: LanSync.Peer) async {
        guard !importing else { return }
        importing = true
        defer { importing = false }
        do {
            let result = try await LanSync.pushPayload(
                baseUrl: peer.baseUrl, token: peer.token ?? LanSync.defaultToken, library: library)
            show("已互推给 \(peer.name)：对方新增关注 \(result.addedFollows)，新增屏蔽词 \(result.addedKeywords)")
        } catch {
            show((error as? LocalizedError)?.errorDescription ?? "互推失败", isError: true)
        }
    }

    private func importFrom(baseUrl: String, token: String) async {
        guard !importing else { return }
        importing = true
        defer { importing = false }
        do {
            let data = try await LanSync.fetchPayload(baseUrl: baseUrl, token: token)
            apply(data)
        } catch {
            show("导入失败：\(error.localizedDescription)，确认对方已开始共享且在同一局域网", isError: true)
        }
    }

    private func importFile(_ url: URL) {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        guard var data = try? Data(contentsOf: url) else {
            show("导入失败：文件读不出来", isError: true)
            return
        }
        if BackupCrypto.isEncrypted(data) {
            do {
                data = try BackupCrypto.decrypt(data, password: backupPassword)
            } catch {
                show((error as? LocalizedError)?.errorDescription ?? "解密失败", isError: true)
                return
            }
        }
        if let payload = try? LanSync.parsePayload(data) {
            apply(payload)
        } else if let legacy = try? JSONDecoder().decode(LegacySyncPayload.self, from: data) {
            let result = library.mergeImported(streamers: legacy.follows, keywords: [])
            for streamer in legacy.pinned.reversed() where !library.isPinned(streamer) {
                library.togglePin(streamer)
            }
            for streamer in legacy.recent.reversed() {
                library.record(streamer)
            }
            show("导入成功：新增关注 \(result.addedFollows)（重复的已跳过）")
        } else {
            show("导入失败：文件不是 DTV 的共享数据", isError: true)
        }
    }

    private func apply(_ data: LanSync.ImportData) {
        let result = library.mergeImported(streamers: data.streamers, keywords: data.keywords)
        show("导入成功：新增关注 \(result.addedFollows)，新增屏蔽词 \(result.addedKeywords)（重复的已跳过）")
    }
}


/// 扫码导入：系统 DataScanner 识别二维码（共享链接）。
struct QRScannerView: UIViewControllerRepresentable {
    let onCode: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    func makeUIViewController(context: Context) -> UIViewController {
        guard DataScannerViewController.isSupported, DataScannerViewController.isAvailable else {
            let controller = UIViewController()
            controller.view.backgroundColor = .systemBackground
            let label = UILabel()
            label.text = "此设备不支持扫码"
            label.textAlignment = .center
            label.translatesAutoresizingMaskIntoConstraints = false
            controller.view.addSubview(label)
            NSLayoutConstraint.activate([
                label.centerXAnchor.constraint(equalTo: controller.view.centerXAnchor),
                label.centerYAnchor.constraint(equalTo: controller.view.centerYAnchor),
            ])
            return controller
        }
        let scanner = DataScannerViewController(
            recognizedDataTypes: [.barcode(symbologies: [.qr])],
            qualityLevel: .balanced, recognizesMultipleItems: false,
            isHighFrameRateTrackingEnabled: false, isPinchToZoomEnabled: true,
            isGuidanceEnabled: true, isHighlightingEnabled: true)
        scanner.delegate = context.coordinator
        // 必须等界面出现后再 startScanning，提前调会静默失败、扫了没反应。
        return ScannerContainerViewController(scanner: scanner)
    }
    func updateUIViewController(_ controller: UIViewController, context: Context) { }

    final class ScannerContainerViewController: UIViewController {
        private let scanner: DataScannerViewController
        init(scanner: DataScannerViewController) {
            self.scanner = scanner
            super.init(nibName: nil, bundle: nil)
        }
        @available(*, unavailable)
        required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }
        override func viewDidLoad() {
            super.viewDidLoad()
            addChild(scanner)
            scanner.view.frame = view.bounds
            scanner.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            view.addSubview(scanner.view)
            scanner.didMove(toParent: self)
        }
        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            guard !scanner.isScanning else { return }
            do { try scanner.startScanning() } catch {
                let label = UILabel()
                label.text = "相机打不开：\(error.localizedDescription)"
                label.textAlignment = .center
                label.numberOfLines = 0
                label.translatesAutoresizingMaskIntoConstraints = false
                view.addSubview(label)
                NSLayoutConstraint.activate([
                    label.centerXAnchor.constraint(equalTo: view.centerXAnchor),
                    label.centerYAnchor.constraint(equalTo: view.centerYAnchor),
                    label.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 24),
                    label.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -24),
                ])
            }
        }
        override func viewDidDisappear(_ animated: Bool) {
            super.viewDidDisappear(animated)
            scanner.stopScanning()
        }
    }
    func makeCoordinator() -> Coordinator { Coordinator(onCode: onCode) }

    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        let onCode: (String) -> Void
        private var delivered = false
        init(onCode: @escaping (String) -> Void) { self.onCode = onCode }
        func dataScanner(_ dataScanner: DataScannerViewController,
                         didAdd addedItems: [RecognizedItem], allItems: [RecognizedItem]) {
            guard !delivered else { return }
            for item in addedItems {
                if case .barcode(let barcode) = item, let payload = barcode.payloadStringValue {
                    delivered = true
                    dataScanner.stopScanning()
                    onCode(payload)
                    return
                }
            }
        }
    }
}
