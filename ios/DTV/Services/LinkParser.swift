import Foundation

/// 链接直达：粘贴各平台直播间链接（或 dtv:// 深链）直接进播放页。
/// 短链（b23.tv、v.douyin.com 等）先跟随跳转拿到真实地址再解析。
enum LinkParser {
    static func parse(_ text: String) -> Streamer? {
        guard let url = extractURL(text) else { return nil }
        return parse(url: url)
    }

    static func parse(url: URL) -> Streamer? {
        let host = (url.host ?? "").lowercased()
        let parts = url.path.split(separator: "/").map(String.init)
        func make(_ platform: Platform, _ roomId: String) -> Streamer? {
            let id = roomId.trimmingCharacters(in: .whitespaces)
            guard !id.isEmpty else { return nil }
            return Streamer(platform: platform, roomId: id,
                            name: "\(platform.rawValue)主播", title: "直播中", isLive: true)
        }
        if url.scheme == "dtv" {
            // dtv://player?platform=KUAISHOU&room=123（小组件/快捷方式用）
            let query = Dictionary(uniqueKeysWithValues:
                (URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? [])
                    .map { ($0.name, $0.value ?? "") })
            let platform: Platform? = switch (query["platform"] ?? "").uppercased() {
            case "BILIBILI": .bilibili
            case "DOUYU": .douyu
            case "HUYA": .huya
            case "DOUYIN": .douyin
            case "KUAISHOU": .kuaishou
            default: Platform(rawValue: query["platform"] ?? "")
            }
            guard let platform else { return nil }
            return make(platform, query["room"] ?? "")
        }
        if host.contains("bilibili.com") {
            // live.bilibili.com/12345（短号也行，取流接口认）
            return parts.first.flatMap { make(.bilibili, $0) }
        }
        if host.contains("douyu.com") {
            return parts.first.flatMap { make(.douyu, $0) }
        }
        if host.contains("huya.com") {
            return parts.first.flatMap { make(.huya, $0) }
        }
        if host.contains("douyin.com") {
            // live.douyin.com/{web_rid}
            return parts.first.flatMap { make(.douyin, $0) }
        }
        if host.contains("kuaishou.com") {
            // live.kuaishou.com/u/{id}、www.kuaishou.com/profile/{id}
            if parts.count >= 2, ["u", "profile"].contains(parts[0]) {
                return make(.kuaishou, parts[1])
            }
            return parts.first.flatMap { make(.kuaishou, $0) }
        }
        return nil
    }

    /// 先直接解析；解析不了就请求一次跟随短链跳转再解析最终地址。
    static func resolve(_ text: String) async -> Streamer? {
        if let streamer = parse(text) { return streamer }
        guard let url = extractURL(text) else { return nil }
        var request = URLRequest(url: url)
        request.setValue("Mozilla/5.0", forHTTPHeaderField: "User-Agent")
        guard let (_, response) = try? await URLSession.shared.data(for: request),
              let final = response.url else { return nil }
        return parse(url: final)
    }

    private static func extractURL(_ text: String) -> URL? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasPrefix("dtv://") { return URL(string: trimmed) }
        guard let regex = try? NSRegularExpression(pattern: "https?://[^\\s]+"),
              let match = regex.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)),
              let range = Range(match.range, in: trimmed) else {
            // 没协议头时按域名补 https 再试（如 live.bilibili.com/123）。
            return URL(string: "https://\(trimmed)")
        }
        return URL(string: String(trimmed[range]))
    }
}
