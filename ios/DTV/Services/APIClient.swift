import Foundation

enum APIError: LocalizedError {
    case badURL, http(Int), unsupported(String)
    var errorDescription: String? {
        switch self {
        case .badURL: "接口地址无效"
        case .http(let code): "请求失败（\(code)）"
        case .unsupported(let message): message
        }
    }
}

struct APIClient {
    static let shared = APIClient()
    func json(_ urlString: String, headers: [String: String] = [:]) async throws -> Any {
        guard let url = URL(string: urlString) else { throw APIError.badURL }
        var request = URLRequest(url: url)
        request.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 27_0 like Mac OS X) AppleWebKit/605.1.15", forHTTPHeaderField: "User-Agent")
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        request.applyBilibiliLoginCookie()
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
            throw APIError.http(http.statusCode)
        }
        return try JSONSerialization.jsonObject(with: data)
    }
}

extension URLRequest {
    /// B站带登录态请求：只给 bilibili.com 域名拼已持久化的登录 Cookie
    /// （SESSDATA 等，见 LoginService），不泄漏到 CDN/第三方域名；
    /// 调用方已显式带 Cookie 时不覆盖。未登录则不加，照常访客请求。
    mutating func applyBilibiliLoginCookie() {
        guard value(forHTTPHeaderField: "Cookie") == nil,
              let host = url?.host?.lowercased(),
              host == "bilibili.com" || host.hasSuffix(".bilibili.com"),
              let cookie = LoginService.shared.bilibiliCookieHeader()
        else { return }
        setValue(cookie, forHTTPHeaderField: "Cookie")
    }
}

extension Dictionary where Key == String, Value == Any {
    func dict(_ key: String) -> [String: Any] { self[key] as? [String: Any] ?? [:] }
    func array(_ key: String) -> [[String: Any]] { self[key] as? [[String: Any]] ?? [] }
    func string(_ key: String) -> String {
        if let value = self[key] as? String { return value }
        if let value = self[key] as? NSNumber { return value.stringValue }
        return ""
    }
    func int(_ key: String) -> Int { (self[key] as? NSNumber)?.intValue ?? Int(string(key)) ?? 0 }
    func url(_ key: String) -> URL? {
        var value = string(key)
        if value.hasPrefix("//") { value = "https:" + value }
        return URL(string: value)
    }
}
