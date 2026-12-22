import Foundation
import JavaScriptCore
import Security

/// 斗鱼服务，照安卓版 dtv-glass `dtv/mobile/platform/douyu/` 移植：
/// 搜索（DouyuSearchApiAndroid + DouyuResponseParsers）、getH5Play 签名取流
/// （DouyuStreamUrlResolverAndroid + DouyuJsSignerAndroid，Rhino 换 JSContext）、
/// 扫码登录与 safeAuth 续期（DouyuAuthApiAndroid）、登录 Cookie 与设备 id 持久化
/// （DouyuCookieStoreAndroid，SharedPreferences 换 Keychain，失败回退 UserDefaults）。
///
/// 签名脚本 homeH5Enc 内部只用 CryptoJS.MD5（藏在 eval 字符串里），安卓带整包
/// cryptojs.min.js；iOS 这里只注入等价的最小 MD5 垫片（已用 node 对照
/// crypto.createHash('md5') 及真实 homeH5Enc + getH5Play 游客态验证通过）。

// MARK: - Keychain（登录 Cookie 持久化，LoginService 的哔哩哔哩 Cookie 共用）

enum KeychainStore {
    static func get(service: String, account: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var item: CFTypeRef?
        if SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess,
           let data = item as? Data,
           let value = String(data: data, encoding: .utf8), !value.isEmpty {
            return value
        }
        // 未签名/无 entitlement 时 Keychain 可能不可用，回退 UserDefaults。
        return UserDefaults.standard.string(forKey: "\(service).\(account)")
    }

    static func set(_ value: String, service: String, account: String) {
        let base: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(base as CFDictionary)
        var add = base
        add[kSecValueData as String] = Data(value.utf8)
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
        if SecItemAdd(add as CFDictionary, nil) == errSecSuccess {
            UserDefaults.standard.removeObject(forKey: "\(service).\(account)")
        } else {
            UserDefaults.standard.set(value, forKey: "\(service).\(account)")
        }
    }

    static func delete(service: String, account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
        UserDefaults.standard.removeObject(forKey: "\(service).\(account)")
    }
}

// MARK: - Cookie 与设备 id（DouyuCookieStoreAndroid）

/// 登录态约 7 天，靠 safeAuth 续期。登录 Cookie 里的 dy_did 必须与取流签名、
/// 请求头用的是同一个设备 id，否则斗鱼按游客处理、画质降级（安卓版规则）。
/// 所以 did 生成一次后持久化，扫码登录请求就带上它，登录 Cookie 带回 did 时以它为准。
final class DouyuCookieStore: @unchecked Sendable {
    static let shared = DouyuCookieStore()
    private let service = "com.dtvg.dtv.douyu"
    private let lock = NSLock()

    func cookie() -> String? {
        KeychainStore.get(service: service, account: "cookie")?.takeIfNonBlank
    }

    /// 稳定的本机设备 id（32 位十六进制，和网页端一致）。
    func did() -> String {
        lock.lock()
        defer { lock.unlock() }
        if let saved = KeychainStore.get(service: service, account: "did")?.takeIfNonBlank {
            return saved
        }
        let did = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
        KeychainStore.set(did, service: service, account: "did")
        return did
    }

    func saveCookie(_ cookie: String) {
        KeychainStore.set(cookie, service: service, account: "cookie")
        let fields = Self.parseCookieFields(cookie)
        if let did = fields["dy_did"]?.takeIfNonBlank ?? fields["acf_did"]?.takeIfNonBlank {
            lock.lock()
            KeychainStore.set(did, service: service, account: "did")
            lock.unlock()
        }
    }

    func clear() {
        // did 是设备身份不是登录态，保留。
        KeychainStore.delete(service: service, account: "cookie")
    }

    func hasLogin() -> Bool { Self.cookieHasLogin(cookie() ?? "") }

    func userName() -> String { Self.cookieUserName(cookie() ?? "") }

    /// www.douyu.com 业务请求（取流签名、播放、搜索）用的 Cookie。
    /// 一次扫码发两套会话：网页 dy_auth 与 H5 的 acf_auth + acf_jwt_token。
    /// H5 播放接口只认 acf_*，混入 dy_auth 会被边缘节点 403，所以：
    /// 有 H5 那套就只发 acf_*，否则回退 dy_auth。LTP0 是 passport 续期钥匙，
    /// 永不发给业务接口。
    func requestCookie() -> String {
        let did = did()
        let fields = Self.parseCookieFields(cookie() ?? "")
        let h5 = fields["acf_auth"]?.takeIfNonBlank != nil
            && fields["acf_jwt_token"]?.takeIfNonBlank != nil
        var filtered = ["dy_did": did, "acf_did": did]
        if h5 {
            for (name, value) in fields where name.hasPrefix("acf_") && name != "acf_did" {
                if value.takeIfNonBlank != nil { filtered[name] = value }
            }
            return Self.buildCookieString(filtered, order: [
                "dy_did", "acf_did", "acf_auth", "acf_jwt_token",
                "acf_uid", "acf_stk", "acf_username", "acf_nickname",
            ])
        }
        if let dyAuth = fields["dy_auth"]?.takeIfNonBlank { filtered["dy_auth"] = dyAuth }
        return Self.buildCookieString(filtered, order: ["dy_did", "acf_did", "dy_auth"])
    }

    /// 游客 Cookie：只带设备 id、不带任何登录字段。带登录态取流失败时降游客重试用。
    func guestCookie() -> String {
        let did = did()
        return Self.buildCookieString(["dy_did": did, "acf_did": did],
                                      order: ["dy_did", "acf_did"])
    }

    /// 完整 Cookie（含 LTP0），只给 passport safeAuth 续期用。
    func fullCookie() -> String {
        var fields = Self.parseCookieFields(cookie() ?? "")
        fields["dy_did"] = did()
        fields["acf_did"] = did()
        return Self.buildCookieString(fields, order: [
            "dy_auth", "acf_auth", "acf_jwt_token", "dy_did", "acf_did", "LTP0",
        ])
    }

    static func parseCookieFields(_ raw: String) -> [String: String] {
        guard !raw.trimmingCharacters(in: .whitespaces).isEmpty else { return [:] }
        var fields: [String: String] = [:]
        for part in raw.split(separator: ";") {
            guard let eq = part.firstIndex(of: "="), eq > part.startIndex else { continue }
            let name = part[..<eq].trimmingCharacters(in: .whitespaces)
            guard !name.isEmpty else { continue }
            fields[name] = part[part.index(after: eq)...].trimmingCharacters(in: .whitespaces)
        }
        return fields
    }

    static func cookieHasLogin(_ raw: String) -> Bool {
        let fields = parseCookieFields(raw)
        let h5 = fields["acf_auth"]?.takeIfNonBlank != nil
            && fields["acf_jwt_token"]?.takeIfNonBlank != nil
        return h5 || fields["dy_auth"]?.takeIfNonBlank != nil
    }

    static func cookieUserName(_ raw: String) -> String {
        let fields = parseCookieFields(raw)
        guard let name = fields["acf_nickname"]?.takeIfNonBlank
            ?? fields["acf_username"]?.takeIfNonBlank else { return "" }
        return (name.removingPercentEncoding ?? name).trimmingCharacters(in: .whitespaces)
    }

    static func buildCookieString(_ fields: [String: String], order: [String]) -> String {
        var parts: [String] = []
        var seen = Set<String>()
        for name in order {
            if let value = fields[name]?.takeIfNonBlank {
                parts.append("\(name)=\(value)")
                seen.insert(name)
            }
        }
        for name in fields.keys.filter({ !seen.contains($0) }).sorted() {
            if let value = fields[name]?.takeIfNonBlank { parts.append("\(name)=\(value)") }
        }
        return parts.joined(separator: "; ")
    }
}

extension String {
    var takeIfNonBlank: String? {
        trimmingCharacters(in: .whitespaces).isEmpty ? nil : self
    }
}

// MARK: - 画质/线路

struct DouyuPlayVariant: Identifiable, Hashable {
    var name: String
    var rate: Int
    var bit: Int?
    var id: Int { rate }
}

struct DouyuPlayInfo {
    var cdns: [String]
    var variants: [DouyuPlayVariant]
}

enum DouyuQrStatus { case waiting, scanned, confirmed, expired, failed }

// MARK: - 服务本体

struct DouyuService {
    static let shared = DouyuService()
    private let cookieStore = DouyuCookieStore.shared

    /// 不带系统 Cookie 罐：登录态全靠手动拼 Cookie 头、手动收 Set-Cookie，
    /// 和安卓版 Ktor（无 Cookie 插件）一致，避免 URLSession 自动带/存串话。
    static let session: URLSession = {
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        return URLSession(configuration: config)
    }()

    private static let desktopUA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36 Edg/114.0.1823.43"
    private static let passportUA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    private static let webVer = "Douyu_223061205"
    private static let defaultCdn = "ws-h5"

    // MARK: 搜索（DouyuSearchApiAndroid + DouyuResponseParsers）

    func searchAnchors(keyword: String) async throws -> [Streamer] {
        let trimmed = keyword.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return [] }
        var components = URLComponents(string: "https://www.douyu.com/japi/search/api/searchUser")!
        components.queryItems = [
            URLQueryItem(name: "kw", value: trimmed),
            URLQueryItem(name: "page", value: "1"),
            URLQueryItem(name: "pageSize", value: "20"),
            URLQueryItem(name: "filterType", value: "0"),
        ]
        let (data, _) = try await request(
            url: components.url!,
            headers: [
                "Referer": "https://www.douyu.com/search/",
                // 登录 Cookie（含稳定设备 id），未登录时只有 did。
                "Cookie": cookieStore.requestCookie(),
                "User-Agent": Self.desktopUA,
            ])
        return Self.parseSearchResponse(data)
    }

    static func parseSearchResponse(_ data: Data) -> [Streamer] {
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              let list = findSearchList(root["data"]) else { return [] }
        return list.compactMap { item in
            if let type = (item["type"] as? NSNumber)?.intValue, type != 1 { return nil }
            let anchor = item.dict("anchorInfo").isEmpty ? item : item.dict("anchorInfo")
            let roomId = firstString(anchor, ["rid", "room_id", "roomId"])
                ?? anchor.string("bkUrl").trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                    .split(separator: "/").last.map(String.init)
                ?? ""
            guard !roomId.isEmpty else { return nil }
            let name = firstString(anchor, ["nickName", "nickname", "user_name", "userName"]) ?? ""
            guard !name.isEmpty else { return nil }
            let title = firstString(anchor, ["roomName", "room_name", "description", "title"])
                ?? "暂无标题"
            let avatar = firstString(anchor, ["avatar", "avatar_url", "avatarUrl"])
            let cover = firstString(anchor, ["coverSrc", "room_pic", "roomPic"])
                ?? anchor.string("room_src").takeIfNonBlank.map { raw in
                    if raw.hasPrefix("http://") || raw.hasPrefix("https://") || raw.hasPrefix("//") {
                        return raw
                    }
                    return raw.hasPrefix("/")
                        ? "https://rpic.douyucdn.cn\(raw)"
                        : "https://rpic.douyucdn.cn/\(raw)"
                }
            let isLive = resolveLiveStatus(
                showStatus: firstInt(anchor, ["isLive", "is_live"]),
                videoLoop: firstInt(anchor, ["videoLoop", "video_loop"]),
                isLoop: firstInt(anchor, ["isLoop", "is_loop"])) ?? true
            return Streamer(
                platform: .douyu, roomId: roomId, name: stripHighlightTags(name),
                title: stripHighlightTags(title).isEmpty ? "暂无标题" : stripHighlightTags(title),
                coverURL: normalizeURL(cover), avatarURL: normalizeURL(avatar),
                viewers: 0, isLive: isLive)
        }
    }

    private static func findSearchList(_ data: Any?) -> [[String: Any]]? {
        if let list = data as? [[String: Any]] { return list }
        guard let object = data as? [String: Any] else { return nil }
        for key in ["relateUser", "relate_user", "relate", "relateUserList", "relate_user_list"] {
            if let list = object[key] as? [[String: Any]] { return list }
        }
        return nil
    }

    /// show_status == 1 也可能是录播循环，循环不算直播（DouyuLiveStatus）。
    static func resolveLiveStatus(showStatus: Int?, videoLoop: Int?, isLoop: Int?) -> Bool? {
        if videoLoop == 1 || isLoop == 1 { return false }
        switch showStatus {
        case 1: return true
        case 0, 2: return false
        default: return nil
        }
    }

    // MARK: 取流（DouyuStreamUrlResolverAndroid）

    /// 返回可播地址（FLV，AVPlayer 播不了，需第三方内核，见 README）。
    func resolveStream(roomId: String, quality: String? = nil, cdn: String? = nil) async throws -> URL {
        let (realRoomId, isLive) = try await fetchRoomDetail(roomId)
        guard isLive else { throw APIError.unsupported("主播未开播") }
        let signData = try await buildSignParams(roomId: realRoomId)
        let playInfo = try await getPlayQualities(roomId: realRoomId, signData: signData)
        // rate=0 是「原画」（最好）；未指定画质按原画优先。
        let selectedRate = Self.resolveRate(quality: quality, variants: playInfo.variants)
            ?? playInfo.variants.first(where: { $0.rate == 0 })?.rate
            ?? playInfo.variants.map(\.rate).max()
            ?? 0
        let selectedCdn = Self.selectCdn(requested: cdn, available: playInfo.cdns)
        return try await getPlayUrl(
            roomId: realRoomId, signData: signData, rate: selectedRate, cdn: selectedCdn)
    }

    func fetchPlayInfo(roomId: String) async throws -> DouyuPlayInfo {
        let (realRoomId, isLive) = try await fetchRoomDetail(roomId)
        guard isLive else { throw APIError.unsupported("主播未开播") }
        let signData = try await buildSignParams(roomId: realRoomId)
        return try await getPlayQualities(roomId: realRoomId, signData: signData)
    }

    func isLive(roomId: String) async throws -> Bool {
        try await fetchRoomDetail(roomId).isLive
    }

    private func fetchRoomDetail(_ roomId: String) async throws -> (roomId: String, isLive: Bool) {
        let (data, _) = try await request(
            url: URL(string: "https://www.douyu.com/betard/\(roomId)")!,
            headers: douyuHeaders(roomId: roomId))
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              !root.dict("room").isEmpty else {
            throw APIError.unsupported("斗鱼房间信息缺失")
        }
        let room = root.dict("room")
        let realRoomId = room.string("room_id").trimmingCharacters(in: .whitespaces)
        guard !realRoomId.isEmpty else { throw APIError.unsupported("斗鱼房间号无效") }
        let live = Self.resolveLiveStatus(
            showStatus: Self.firstInt(room, ["show_status"]),
            videoLoop: Self.firstInt(room, ["videoLoop", "video_loop"]),
            isLoop: Self.firstInt(room, ["isLoop", "is_loop"])) == true
        return (realRoomId, live)
    }

    private func buildSignParams(roomId: String) async throws -> String {
        let script = try await getHomeH5Enc(roomId: roomId)
        let ts = Int64(Date().timeIntervalSince1970.rounded())
        // 签名 did 必须和登录 Cookie 的 dy_did 一致，否则按游客降画质。
        let did = cookieStore.did()
        do {
            return try await Task.detached(priority: .userInitiated) {
                try Self.signParams(script: script, roomId: roomId, did: did, tsSeconds: ts)
            }.value
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            throw APIError.unsupported("斗鱼签名失败: \(error.localizedDescription)")
        }
    }

    private func getHomeH5Enc(roomId: String) async throws -> String {
        let (data, _) = try await request(
            url: URL(string: "https://www.douyu.com/swf_api/homeH5Enc?rids=\(roomId)")!,
            headers: douyuHeaders(roomId: roomId))
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            throw APIError.unsupported("homeH5Enc 响应无法解析")
        }
        guard Self.errorCode(root) == 0 else {
            throw APIError.unsupported("homeH5Enc error: \(Self.errorCode(root))")
        }
        guard let script = root.dict("data")["room\(roomId)"] as? String, !script.isEmpty else {
            throw APIError.unsupported("homeH5Enc 数据缺失")
        }
        return script
    }

    /// JSContext 执行 homeH5Enc 脚本（安卓 Rhino 同流程）：先注入 CryptoJS.MD5
    /// 垫片，再执行脚本，最后调 ub98484234(rid, did, ts) 拿签名参数串。
    static func signParams(script: String, roomId: String, did: String, tsSeconds: Int64) throws -> String {
        guard let context = JSContext() else {
            throw APIError.unsupported("JSContext 创建失败")
        }
        var jsError: String?
        context.exceptionHandler = { _, exception in
            jsError = exception?.toString() ?? "未知 JS 错误"
        }
        _ = context.evaluateScript(cryptoJSMD5Shim)
        _ = context.evaluateScript(script)
        if let jsError { throw APIError.unsupported(jsError) }
        guard let function = context.objectForKeyedSubscript("ub98484234"),
              !function.isUndefined else {
            throw APIError.unsupported("homeH5Enc 未定义 ub98484234")
        }
        let result = function.call(withArguments: [roomId, did, NSNumber(value: tsSeconds)])
        if let jsError { throw APIError.unsupported(jsError) }
        guard let sign = result?.toString(), sign.contains("sign=") else {
            throw APIError.unsupported("签名结果无效")
        }
        return sign
    }

    private func getPlayQualities(roomId: String, signData: String) async throws -> DouyuPlayInfo {
        let payload = "\(signData)&cdn=&rate=-1&ver=\(Self.webVer)&iar=1&ive=1&hevc=0&fa=0"
        let data = try await postH5Play(roomId: roomId, payload: payload)
        let cdns = data.array("cdnsWithName")
            .map { $0.string("cdn").trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
            .sorted { ($0.hasPrefix("scdn") ? 1 : 0, $0) < ($1.hasPrefix("scdn") ? 1 : 0, $1) }
        let variants = data.array("multirates").compactMap { raw -> DouyuPlayVariant? in
            let name = raw.string("name").trimmingCharacters(in: .whitespaces)
            guard !name.isEmpty, let rate = (raw["rate"] as? NSNumber)?.intValue else { return nil }
            return DouyuPlayVariant(name: stripHighlightTags(name), rate: rate, bit: (raw["bit"] as? NSNumber)?.intValue)
        }
        return DouyuPlayInfo(cdns: cdns.isEmpty ? [Self.defaultCdn] : cdns, variants: variants)
    }

    private func getPlayUrl(roomId: String, signData: String, rate: Int, cdn: String) async throws -> URL {
        let data = try await postH5Play(roomId: roomId, payload: "\(signData)&cdn=\(cdn)&rate=\(rate)")
        guard let rtmpUrl = data.string("rtmp_url").takeIfNonBlank,
              let rtmpLive = data.string("rtmp_live").takeIfNonBlank,
              let url = URL(string: "\(rtmpUrl)/\(Self.decodeHtmlEntities(rtmpLive))") else {
            throw APIError.unsupported("斗鱼未返回播放地址")
        }
        return url
    }

    private func postH5Play(roomId: String, payload: String) async throws -> [String: Any] {
        var headers = douyuHeaders(roomId: roomId)
        headers["Content-Type"] = "application/x-www-form-urlencoded"
        let (data, _) = try await request(
            url: URL(string: "https://www.douyu.com/lapi/live/getH5Play/\(roomId)")!,
            method: "POST", body: payload, headers: headers)
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            throw APIError.unsupported("getH5Play 响应无法解析")
        }
        guard Self.errorCode(root) == 0 else {
            throw APIError.unsupported(
                "getH5Play error \(Self.errorCode(root)): \(root.string("msg").takeIfNonBlank ?? "failed")")
        }
        guard !root.dict("data").isEmpty else {
            throw APIError.unsupported("getH5Play 无 data")
        }
        return root.dict("data")
    }

    private func douyuHeaders(roomId: String) -> [String: String] {
        [
            "Referer": "https://www.douyu.com/\(roomId)",
            "User-Agent": Self.desktopUA,
            "Cookie": cookieStore.requestCookie(),
        ]
    }

    static func selectCdn(requested: String?, available: [String]) -> String {
        let target = (requested ?? "").trimmingCharacters(in: .whitespaces).lowercased()
        if !target.isEmpty, let match = available.first(where: { $0.lowercased() == target }) {
            return match
        }
        return available.first ?? defaultCdn
    }

    static func resolveRate(quality: String?, variants: [DouyuPlayVariant]) -> Int? {
        guard !variants.isEmpty else { return nil }
        let q = (quality ?? "").trimmingCharacters(in: .whitespaces)
        guard !q.isEmpty else { return nil }
        let lower = q.lowercased()
        if let requested = Int(q) {
            return variants.first(where: { $0.rate == requested })?.rate ?? requested
        }
        if let exact = variants.first(where: { $0.name.lowercased() == lower }) {
            return exact.rate
        }
        let canonical: String
        if q.contains("原") || lower == "origin" { canonical = "原画" }
        else if q.contains("高") || lower == "high" { canonical = "高清" }
        else if q.contains("标") || lower == "standard" { canonical = "标清" }
        else { canonical = q }
        if let exact = variants.first(where: { $0.name == canonical }) { return exact.rate }

        func findByKeyword(_ keywords: String...) -> Int? {
            for keyword in keywords {
                if let hit = variants.first(where: { $0.name.contains(keyword) }) { return hit.rate }
            }
            return nil
        }
        let nonZero: [DouyuPlayVariant] = variants.filter { $0.rate != 0 }
        switch canonical {
        case "原画":
            if let hit: Int = variants.first(where: { $0.rate == 0 })?.rate { return hit }
            if let hit: Int = findByKeyword("原画", "蓝光8M", "蓝光") { return hit }
            let rates: [Int] = variants.map(\.rate)
            return rates.min()
        case "高清":
            if let hit: Int = findByKeyword("高清") { return hit }
            if let hit: Int = variants.first(where: { $0.rate == 2 })?.rate { return hit }
            if let hit: Int = variants.first(where: { $0.rate == 4 })?.rate { return hit }
            if let hit: Int = findByKeyword("蓝光4M", "蓝光") { return hit }
            if let hit: Int = findByKeyword("超清") { return hit }
            let best: DouyuPlayVariant? = nonZero.max(by: { ($0.bit ?? 0) < ($1.bit ?? 0) })
            if let hit: Int = best?.rate { return hit }
            let rates: [Int] = nonZero.map(\.rate)
            return rates.max()
        case "标清":
            if let hit: Int = findByKeyword("标清") { return hit }
            if let hit: Int = findByKeyword("流畅") { return hit }
            if let hit: Int = findByKeyword("普清") { return hit }
            if let hit: Int = variants.first(where: { $0.rate == 1 })?.rate { return hit }
            let best: DouyuPlayVariant? = nonZero.min(by: { ($0.bit ?? Int.max) < ($1.bit ?? Int.max) })
            if let hit: Int = best?.rate { return hit }
            let rates: [Int] = nonZero.map(\.rate)
            return rates.min()
        default:
            return findByKeyword(canonical)
        }
    }

    static func decodeHtmlEntities(_ input: String) -> String {
        input
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&#39;", with: "'")
    }

    // MARK: 扫码登录与 safeAuth 续期（DouyuAuthApiAndroid）

    /// 1. POST passport.douyu.com/scan/generateCode 拿 code + 二维码 url；
    /// 2. 轮询 passport.douyu.com/japi/scan/auth（-2 等待、1 已扫码、
    ///    0 确认、-1 过期/取消）；
    /// 3. 确认后请求回调 url（JSONP）收集最终 Set-Cookie 并持久化；
    /// 4. safeAuth 续期（登录态约 7 天）。
    /// 二维码请求带本机 dy_did，登录态绑定的设备 id 与取流签名一致。
    func generateQrCode() async throws -> (url: String, code: String) {
        let (data, _) = try await request(
            url: URL(string: "https://passport.douyu.com/scan/generateCode")!,
            method: "POST", body: "client_id=1&isMultiAccount=0",
            headers: qrHeaders(contentTypeForm: true))
        guard let payload = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            throw APIError.unsupported("申请斗鱼登录二维码失败：响应无法解析")
        }
        guard Self.errorCode(payload) == 0 else {
            throw APIError.unsupported(
                "申请斗鱼登录二维码失败：error=\(Self.errorCode(payload)) (\(payload.string("msg")))")
        }
        let code = payload.dict("data").string("code").takeIfNonBlank
        let url = payload.dict("data").string("url").takeIfNonBlank
        guard let code, let url else {
            throw APIError.unsupported("斗鱼未返回有效的二维码内容")
        }
        return (url, code)
    }

    func pollQrCode(code: String) async throws -> (status: DouyuQrStatus, message: String, userName: String?) {
        var components = URLComponents(string: "https://passport.douyu.com/japi/scan/auth")!
        components.queryItems = [
            URLQueryItem(name: "time", value: String(Int64(Date().timeIntervalSince1970 * 1000))),
            URLQueryItem(name: "code", value: code),
        ]
        let (data, response) = try await request(url: components.url!, headers: qrHeaders())
        guard let payload = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            return (.failed, "查询斗鱼扫码状态失败", nil)
        }
        let message = payload.dict("data").string("msg").takeIfNonBlank
            ?? payload.string("msg").takeIfNonBlank
        switch Self.errorCode(payload) {
        case 0:
            guard let loginPath = payload.dict("data").string("url").takeIfNonBlank else {
                return (.failed, "斗鱼登录未返回回调地址", nil)
            }
            return try await finishLogin(
                rawUrl: loginPath,
                pollCookies: Self.setCookieFields(response, url: components.url!))
        case 1:
            return (.scanned, message ?? "已扫码，请在手机上确认登录", nil)
        case -1:
            return (.expired, message ?? "二维码已失效，请刷新", nil)
        case 9993, 9995, 9997, 9999:
            return (.failed, message ?? "斗鱼扫码登录失败", nil)
        default:
            return (.waiting, message ?? "等待手机扫码", nil)
        }
    }

    /// safeAuth 续期；返回（可能已刷新的）Cookie，未登录返回 nil。
    /// 安卓版在启动时调一次；iOS 调用方接线见回报（App 入口不在本次改动范围）。
    @discardableResult
    func refreshCookie() async throws -> String? {
        guard cookieStore.hasLogin() else { return nil }
        let url = URL(string: "https://passport.douyu.com/lapi/passport/iframe/safeAuth?client_id=1")!
        let (data, response) = try await request(url: url, headers: [
            "Accept": "application/json, text/plain, */*",
            "Referer": "https://www.douyu.com/directory/myFollow",
            "User-Agent": Self.passportUA,
            "X-Requested-With": "XMLHttpRequest",
            "Cookie": cookieStore.fullCookie(),
        ])
        guard let payload = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              Self.errorCode(payload) == 0 else {
            return cookieStore.cookie()
        }
        var fields = DouyuCookieStore.parseCookieFields(cookieStore.cookie() ?? "")
        for (name, value) in Self.setCookieFields(response, url: url) { fields[name] = value }
        if fields["dy_did"]?.takeIfNonBlank == nil { fields["dy_did"] = cookieStore.did() }
        if fields["acf_did"]?.takeIfNonBlank == nil { fields["acf_did"] = cookieStore.did() }
        let cookie = DouyuCookieStore.buildCookieString(fields, order: [
            "dy_auth", "acf_auth", "acf_jwt_token", "dy_did", "acf_did",
            "LTP0", "acf_uid", "acf_stk", "acf_username", "acf_nickname",
        ])
        if DouyuCookieStore.cookieHasLogin(cookie) {
            cookieStore.saveCookie(cookie)
            return cookie
        }
        return cookieStore.cookie()
    }

    private func finishLogin(
        rawUrl: String, pollCookies: [String: String]
    ) async throws -> (status: DouyuQrStatus, message: String, userName: String?) {
        let callbackUrl = Self.buildLoginCallbackUrl(rawUrl)
        let (data, response) = try await request(url: callbackUrl, headers: qrHeaders())
        guard let payload = Self.parseJsonpObject(data) else {
            return (.failed, "解析斗鱼登录回调失败", nil)
        }
        guard Self.errorCode(payload) == 0 else {
            return (.failed, payload.string("msg").takeIfNonBlank ?? "斗鱼登录失败", nil)
        }
        var fields: [String: String] = [:]
        for (name, value) in pollCookies where fields[name] == nil { fields[name] = value }
        for (name, value) in Self.setCookieFields(response, url: callbackUrl) {
            fields[name] = value
        }
        if fields["dy_did"]?.takeIfNonBlank == nil { fields["dy_did"] = cookieStore.did() }
        if fields["acf_did"]?.takeIfNonBlank == nil { fields["acf_did"] = cookieStore.did() }
        let cookie = DouyuCookieStore.buildCookieString(fields, order: [
            "dy_auth", "acf_auth", "acf_jwt_token", "dy_did", "acf_did",
            "LTP0", "acf_uid", "acf_stk", "acf_username", "acf_nickname",
        ])
        guard DouyuCookieStore.cookieHasLogin(cookie) else {
            return (.failed, "斗鱼登录成功但未拿到有效 Cookie，请重试", nil)
        }
        cookieStore.saveCookie(cookie)
        // 用 safeAuth 验证/续期一次（也补全 LTP0）；失败不撤销登录。
        _ = try? await refreshCookie()
        let userName = payload.dict("data").string("nickname").takeIfNonBlank
            ?? payload.dict("data").string("nickName").takeIfNonBlank
            ?? payload.dict("data").string("username").takeIfNonBlank
            ?? DouyuCookieStore.cookieUserName(cookie).takeIfNonBlank
        return (.confirmed, "登录成功", userName)
    }

    private func qrHeaders(contentTypeForm: Bool = false) -> [String: String] {
        let did = cookieStore.did()
        var headers = [
            "Accept": "application/json, text/plain, */*",
            "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.7",
            "Origin": "https://passport.douyu.com",
            "Referer": "https://passport.douyu.com/index/login?type=login&client_id=1",
            "User-Agent": Self.passportUA,
            "Cookie": "dy_did=\(did); acf_did=\(did)",
        ]
        if contentTypeForm { headers["Content-Type"] = "application/x-www-form-urlencoded" }
        return headers
    }

    static func buildLoginCallbackUrl(_ raw: String) -> URL {
        let login: String
        if raw.hasPrefix("//") { login = "https:\(raw)" }
        else if raw.hasPrefix("http://") || raw.hasPrefix("https://") { login = raw }
        else { login = "https://passport.douyu.com/" + raw.drop(while: { $0 == "/" }) }
        let separator = login.contains("?") ? "&" : "?"
        let stamp = Int64(Date().timeIntervalSince1970 * 1000)
        return URL(string: login + separator + "callback=appClient_json_callback&_=\(stamp)")!
    }

    static func parseJsonpObject(_ data: Data) -> [String: Any]? {
        guard let body = String(data: data, encoding: .utf8),
              let start = body.firstIndex(of: "{"),
              let end = body.lastIndex(of: "}"), end >= start else { return nil }
        let json = String(body[start...end])
        return (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any]
    }

    // MARK: 通用请求

    func request(
        url: URL, method: String = "GET", body: String? = nil,
        headers: [String: String] = [:]
    ) async throws -> (Data, HTTPURLResponse) {
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.httpShouldHandleCookies = false
        if let body { request.httpBody = Data(body.utf8) }
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        let (data, response) = try await Self.session.data(for: request)
        guard let http = response as? HTTPURLResponse else {
            throw APIError.unsupported("斗鱼请求无响应")
        }
        return (data, http)
    }

    static func setCookieFields(_ response: HTTPURLResponse, url: URL) -> [String: String] {
        var headerFields: [String: String] = [:]
        for (key, value) in response.allHeaderFields {
            if let key = key as? String, let value = value as? String {
                headerFields[key] = value
            }
        }
        var fields: [String: String] = [:]
        for cookie in HTTPCookie.cookies(withResponseHeaderFields: headerFields, for: url)
        where !cookie.name.isEmpty && !cookie.value.isEmpty {
            fields[cookie.name] = cookie.value
        }
        return fields
    }

    private static func errorCode(_ dict: [String: Any]) -> Int {
        (dict["error"] as? NSNumber)?.intValue ?? Int(dict.string("error")) ?? -1
    }

    private static func firstString(_ dict: [String: Any], _ keys: [String]) -> String? {
        for key in keys {
            if let value = dict.string(key).takeIfNonBlank { return value }
        }
        return nil
    }

    private static func firstInt(_ dict: [String: Any], _ keys: [String]) -> Int? {
        for key in keys {
            if let value = (dict[key] as? NSNumber)?.intValue { return value }
            if let value = Int(dict.string(key)) { return value }
        }
        return nil
    }

    private static func normalizeURL(_ raw: String?) -> URL? {
        guard var value = raw?.takeIfNonBlank else { return nil }
        if value.hasPrefix("//") { value = "https:" + value }
        return URL(string: value)
    }

    /// homeH5Enc 只用 CryptoJS.MD5(x).toString()，等价最小垫片（标准 MD5）。
    private static let cryptoJSMD5Shim = """
    var CryptoJS = { MD5: function (input) {
      var str = unescape(encodeURIComponent(String(input)));
      var bytes = [];
      for (var i = 0; i < str.length; i++) bytes.push(str.charCodeAt(i) & 0xff);
      var bitLen = bytes.length * 8;
      bytes.push(0x80);
      while (bytes.length % 64 !== 56) bytes.push(0);
      for (var i = 0; i < 8; i++) bytes.push(Math.floor(bitLen / Math.pow(2, 8 * i)) % 256);
      var S = [7,12,17,22,7,12,17,22,7,12,17,22,7,12,17,22,
               5,9,14,20,5,9,14,20,5,9,14,20,5,9,14,20,
               4,11,16,23,4,11,16,23,4,11,16,23,4,11,16,23,
               6,10,15,21,6,10,15,21,6,10,15,21,6,10,15,21];
      var K = [];
      for (var i = 0; i < 64; i++) K[i] = Math.floor(Math.abs(Math.sin(i + 1)) * 4294967296);
      var a0 = 0x67452301, b0 = 0xefcdab89, c0 = 0x98badcfe, d0 = 0x10325476;
      function rotl(x, c) { return (x << c) | (x >>> (32 - c)); }
      for (var chunk = 0; chunk < bytes.length; chunk += 64) {
        var M = [];
        for (var i = 0; i < 16; i++) {
          var j = chunk + i * 4;
          M[i] = bytes[j] | (bytes[j+1] << 8) | (bytes[j+2] << 16) | (bytes[j+3] << 24);
        }
        var A = a0, B = b0, C = c0, D = d0;
        for (var i = 0; i < 64; i++) {
          var F, g;
          if (i < 16)      { F = (B & C) | (~B & D); g = i; }
          else if (i < 32) { F = (D & B) | (~D & C); g = (5 * i + 1) % 16; }
          else if (i < 48) { F = B ^ C ^ D;          g = (3 * i + 5) % 16; }
          else             { F = C ^ (B | ~D);       g = (7 * i) % 16; }
          var sum = (A + F + K[i] + M[g]) | 0;
          A = D; D = C; C = B;
          B = (B + rotl(sum, S[i])) | 0;
        }
        a0 = (a0 + A) | 0; b0 = (b0 + B) | 0; c0 = (c0 + C) | 0; d0 = (d0 + D) | 0;
      }
      function hexLE(x) {
        var s = '';
        for (var i = 0; i < 4; i++) {
          var b = (x >>> (8 * i)) & 0xff;
          s += ('0' + b.toString(16)).slice(-2);
        }
        return s;
      }
      var digest = hexLE(a0) + hexLE(b0) + hexLE(c0) + hexLE(d0);
      return { toString: function () { return digest; } };
    } };
    """
}
