import Foundation
import CoreImage.CIFilterBuiltins
import SwiftUI
import WebKit

enum LoginStatus: String { case waiting = "等待扫码", scanned = "已扫码，请确认", confirmed = "登录成功", expired = "二维码已过期", failed = "登录失败" }

/// 扫码登录 + 登录 Cookie 持久化，照安卓版移植：
/// 哔哩哔哩 BilibiliAuthApiAndroid + BilibiliCookieStoreAndroid（确认后收
/// Set-Cookie 合并持久化），斗鱼 DouyuAuthApiAndroid + DouyuCookieStoreAndroid
/// （实现在 DouyuService.swift，含 safeAuth 续期）。Cookie 存 Keychain，
/// 不可用时回退 UserDefaults（见 DouyuService.swift 的 KeychainStore）。
struct LoginService {
    static let shared = LoginService()

    func qrImage(_ text: String) -> Image? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(text.utf8)
        guard let output = filter.outputImage?.transformed(by: CGAffineTransform(scaleX: 10, y: 10)),
              let cg = CIContext().createCGImage(output, from: output.extent) else { return nil }
        return Image(decorative: cg, scale: 1)
    }

    // MARK: 哔哩哔哩

    private static let bilibiliKeychainService = "com.dtvg.dtv.bilibili"

    /// 已持久化的哔哩哔哩登录 Cookie（SESSDATA 等）。带登录态请求已接线：
    /// APIClient/PlaybackHTTP/DanmakuHTTP 对 bilibili.com 域名自动拼此 Cookie 头
    /// （见 URLRequest.applyBilibiliLoginCookie），弹幕 WS 握手手动带。
    func bilibiliCookieHeader() -> String? {
        KeychainStore.get(service: Self.bilibiliKeychainService, account: "cookie")?.takeIfNonBlank
    }

    func hasBilibiliLogin() -> Bool {
        let fields = DouyuCookieStore.parseCookieFields(bilibiliCookieHeader() ?? "")
        return fields["SESSDATA"]?.takeIfNonBlank != nil
    }

    /// 发弹幕要的 csrf（登录 Cookie 里的 bili_jct），未登录为 nil。
    func bilibiliCsrf() -> String? {
        DouyuCookieStore.parseCookieFields(bilibiliCookieHeader() ?? "")["bili_jct"]?.takeIfNonBlank
    }

    func clearBilibiliLogin() {
        KeychainStore.delete(service: Self.bilibiliKeychainService, account: "cookie")
    }

    func bilibiliQR() async throws -> (url: String, key: String) {
        let url = URL(string: "https://passport.bilibili.com/x/passport-login/web/qrcode/generate")!
        let (data, response) = try await DouyuService.shared.request(
            url: url, headers: ["User-Agent": "Mozilla/5.0"])
        // 生成二维码时下发的 buvid3/buvid4 先收下，确认后与 SESSDATA 合并。
        mergeBilibiliCookies(DouyuService.setCookieFields(response, url: url))
        let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
        let payload = root.dict("data")
        let qrUrl = payload.string("url")
        let key = payload.string("qrcode_key")
        guard !qrUrl.isEmpty, !key.isEmpty else {
            throw APIError.unsupported("B站二维码生成失败")
        }
        return (qrUrl, key)
    }

    func pollBilibili(key: String) async throws -> LoginStatus {
        var components = URLComponents(
            string: "https://passport.bilibili.com/x/passport-login/web/qrcode/poll")!
        components.queryItems = [URLQueryItem(name: "qrcode_key", value: key)]
        let url = components.url!
        let (data, response) = try await DouyuService.shared.request(
            url: url, headers: ["User-Agent": "Mozilla/5.0"])
        let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
        switch (root.dict("data")["code"] as? NSNumber)?.intValue ?? -1 {
        case 0:
            // 确认登录：收 Set-Cookie（SESSDATA/bili_jct/DedeUserID 等）合并持久化。
            mergeBilibiliCookies(DouyuService.setCookieFields(response, url: url))
            return .confirmed
        case 86090: return .scanned
        case 86038: return .expired
        case 86101: return .waiting
        default: return .failed
        }
    }

    private func mergeBilibiliCookies(_ newFields: [String: String]) {
        let usable = newFields.filter { !$0.key.isEmpty && $0.value.takeIfNonBlank != nil }
        guard !usable.isEmpty else { return }
        var fields = DouyuCookieStore.parseCookieFields(bilibiliCookieHeader() ?? "")
        for (name, value) in usable { fields[name] = value }
        let cookie = fields.sorted(by: { $0.key < $1.key })
            .map { "\($0.key)=\($0.value)" }
            .joined(separator: "; ")
        KeychainStore.set(cookie, service: Self.bilibiliKeychainService, account: "cookie")
    }

    // MARK: 斗鱼（实现见 DouyuService.swift）

    func douyuQR() async throws -> (url: String, code: String) {
        try await DouyuService.shared.generateQrCode()
    }

    func pollDouyu(code: String) async throws -> LoginStatus {
        let result = try await DouyuService.shared.pollQrCode(code: code)
        switch result.status {
        case .waiting: return .waiting
        case .scanned: return .scanned
        case .confirmed: return .confirmed
        case .expired: return .expired
        case .failed: return .failed
        }
    }

    func hasDouyuLogin() -> Bool { DouyuCookieStore.shared.hasLogin() }

    func douyuUserName() -> String { DouyuCookieStore.shared.userName() }

    func clearDouyuLogin() { DouyuCookieStore.shared.clear() }

    /// safeAuth 续期斗鱼登录态（约 7 天）：启动/回前台都会调，这里节流到
    /// 6 小时一次，避免每次切前台都打 passport；续期成功才记时间，
    /// 失败下次回前台再试。未登录直接跳过。
    func refreshDouyuCookie() async {
        guard hasDouyuLogin() else { return }
        let key = "douyuCookieRefreshedAt"
        let last = UserDefaults.standard.double(forKey: key)
        guard Date().timeIntervalSince1970 - last > 6 * 3600 else { return }
        if let refreshed = try? await DouyuService.shared.refreshCookie(),
           refreshed.takeIfNonBlank != nil {
            UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: key)
        }
    }

    // MARK: 网页登录（虎牙/抖音/快手，无扫码接口，走官网登录页抓 Cookie）

    /// 网页登录入口与登录成功标记 Cookie（Focus Live 同思路：WebView 登录后收 Cookie）。
    static func webLoginURL(_ platform: Platform) -> URL? {
        switch platform {
        case .huya: URL(string: "https://udb.huya.com/login")
        case .douyin: URL(string: "https://live.douyin.com/")
        case .kuaishou: URL(string: "https://live.kuaishou.com/")
        default: nil
        }
    }

    static func loginCookieMarkers(_ platform: Platform) -> [String] {
        switch platform {
        // 只认带签名凭据的标记：yyuid/userId 匿名访问也会下发，
        // 拿它当登录成功会把游客 Cookie 当登录态存下来。
        case .huya: ["udb_passdata", "udb_biztoken", "udb_oar", "udb_l", "udb_n"]
        case .douyin: ["sessionid", "sessionid_ss", "sid_tt"]
        case .kuaishou: ["kuaishou.live.web_st", "passToken"]
        default: []
        }
    }

    static func cookieDomain(_ platform: Platform) -> String {
        switch platform {
        case .bilibili: "bilibili.com"
        case .douyin: "douyin.com"
        case .douyu: "douyu.com"
        case .huya: "huya.com"
        case .kuaishou: "kuaishou.com"
        }
    }

    private func webKeychainService(_ platform: Platform) -> String {
        "com.dtvg.dtv.\(platform.rawValue)"
    }

    func webCookieHeader(_ platform: Platform) -> String? {
        KeychainStore.get(service: webKeychainService(platform), account: "cookie")?.takeIfNonBlank
    }

    func saveWebCookies(_ platform: Platform, cookie: String) {
        KeychainStore.set(cookie, service: webKeychainService(platform), account: "cookie")
    }

    func hasLogin(_ platform: Platform) -> Bool {
        switch platform {
        case .bilibili: return hasBilibiliLogin()
        case .douyu: return hasDouyuLogin()
        default:
            let fields = DouyuCookieStore.parseCookieFields(webCookieHeader(platform) ?? "")
            let signed = Self.loginCookieMarkers(platform)
                .contains { fields[$0]?.takeIfNonBlank != nil }
            guard signed else { return false }
            // 虎牙发弹幕/带登录态请求还要账号 uid，缺 uid 视为未登录完。
            if platform == .huya {
                return fields["yyuid"]?.takeIfNonBlank != nil
                    || fields["udb_uid"]?.takeIfNonBlank != nil
            }
            return true
        }
    }

    func clearLogin(_ platform: Platform) {
        switch platform {
        case .bilibili: clearBilibiliLogin()
        case .douyu: clearDouyuLogin()
        default: KeychainStore.delete(service: webKeychainService(platform), account: "cookie")
        }
        // 网页登录的 WKWebView Cookie 一并清掉，否则下次打开登录页
        // 会把旧登录态自动收回来，退出等于没退。
        let domain = Self.cookieDomain(platform)
        Task { @MainActor in
            let store = WKWebsiteDataStore.default().httpCookieStore
            for cookie in await store.allCookies() {
                let host = cookie.domain.hasPrefix(".")
                    ? String(cookie.domain.dropFirst()) : cookie.domain
                if host == domain || host.hasSuffix("." + domain) {
                    await store.deleteCookie(cookie)
                }
            }
        }
    }

    /// 合并 Cookie 头：base 打底，overlay 同名覆盖（登录态盖匿名态）。
    static func mergeCookieHeader(base: String?, overlay: String?) -> String? {
        var fields = DouyuCookieStore.parseCookieFields(base ?? "")
        for (name, value) in DouyuCookieStore.parseCookieFields(overlay ?? "") {
            fields[name] = value
        }
        guard !fields.isEmpty else { return nil }
        return fields.sorted(by: { $0.key < $1.key })
            .map { "\($0.key)=\($0.value)" }.joined(separator: "; ")
    }

    /// 按域名取已存登录 Cookie（APIClient 带登录态请求用）。
    func cookieHeader(forHost host: String) -> String? {
        for platform in Platform.allCases {
            let domain = Self.cookieDomain(platform)
            guard host == domain || host.hasSuffix("." + domain) else { continue }
            switch platform {
            case .bilibili: return bilibiliCookieHeader()
            case .douyu: return DouyuCookieStore.shared.cookie()
            default: return webCookieHeader(platform)
            }
        }
        return nil
    }
}
