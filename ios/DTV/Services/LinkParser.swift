import Foundation

/// 链接直达：粘贴各平台直播间链接（或 dtv:// 深链）直接进播放页。
/// 识别规则与安卓 parseLiveLink 对齐并收紧：只认直播间形态的地址
/// （哔哩哔哩/斗鱼房间号纯数字、抖音只认 live 子域、快手只认 /u/），
/// 视频页/主页等非直播链接不再误认成房间号进播放页播不了。
/// 分享文案里夹带的链接（带中文、没协议头）也能认；
/// 短链（b23.tv、v.douyin.com、v.kuaishou.com 等）先跟随跳转再解析。
enum LinkParser {
    static func parse(_ text: String) -> Streamer? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasPrefix("dtv://"), let url = URL(string: trimmed) {
            return parse(url: url)
        }
        // 先按直播间形态在整段文本里找（分享文案、裸域名都覆盖）。
        if let streamer = parsePatterns(trimmed) { return streamer }
        // 形态没命中再试 URL 查询参数（?room_id= / ?rid= / ?web_rid= 等）。
        if let url = extractURL(trimmed) { return queryFallback(url) }
        return nil
    }

    static func parse(url: URL) -> Streamer? {
        if url.scheme == "dtv" {
            // dtv://player?platform=KUAISHOU&room=123（小组件/快捷方式用）
            let query = queryItems(url)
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
        // 普通链接同样走严格形态，避免 www 站视频页被误认。
        if let streamer = parsePatterns(url.absoluteString) { return streamer }
        return queryFallback(url)
    }

    private static func parsePatterns(_ text: String) -> Streamer? {
        for entry in patterns {
            let platform = entry.platform
            guard let regex = try? NSRegularExpression(pattern: entry.regex),
                  let match = regex.firstMatch(
                    in: text, range: NSRange(text.startIndex..., in: text)),
                  match.numberOfRanges > 1,
                  let range = Range(match.range(at: 1), in: text) else { continue }
            let roomId = String(text[range])
            if platform == .huya, reservedHuyaPaths.contains(roomId.lowercased()) { continue }
            return make(platform, roomId)
        }
        return nil
    }

    /// 查询参数兜底：各平台分享落地页常把房间号放 query 里。
    private static func queryFallback(_ url: URL) -> Streamer? {
        let host = (url.host ?? "").lowercased()
        let query = queryItems(url)
        if host.contains("bilibili.com"), let id = query["room_id"] ?? query["roomId"] {
            return make(.bilibili, id)
        }
        if host.contains("douyu.com"), let id = query["rid"] ?? query["room_id"] {
            return make(.douyu, id)
        }
        if host.contains("douyin.com"), let id = query["web_rid"] ?? query["room_id"] {
            return make(.douyin, id)
        }
        if host.contains("kuaishou.com"), let id = query["authorId"] ?? query["userId"] {
            return make(.kuaishou, id)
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

    // MARK: - 识别规则

    /// 直播间形态（顺序即优先级，与安卓一致）。
    private struct Pattern: Sendable {
        let platform: Platform
        let regex: String
    }
    private static let patterns: [Pattern] = [
        Pattern(platform: .kuaishou, regex: #"(?:live\.)?kuaishou\.com/u/([A-Za-z0-9_\-]+)"#),
        Pattern(platform: .bilibili, regex: #"live\.bilibili\.com/(\d+)"#),
        Pattern(platform: .douyin, regex: #"live\.douyin\.com/([A-Za-z0-9_\-]+)"#),
        Pattern(platform: .douyu, regex: #"(?:www\.|m\.)?douyu\.com/(?:room/)?(\d+)"#),
        Pattern(platform: .huya, regex: #"(?:www\.|m\.)?huya\.com/([A-Za-z0-9_\-]+)"#),
    ]

    /// 虎牙站内非房间路径，长得像房间号也不能认。
    private static let reservedHuyaPaths: Set<String> = [
        "l", "g", "video", "search", "my", "index", "download", "act", "live",
    ]

    private static func make(_ platform: Platform, _ roomId: String) -> Streamer? {
        let id = roomId.trimmingCharacters(in: .whitespaces)
            .removingPercentEncoding ?? roomId
        guard !id.isEmpty else { return nil }
        return Streamer(platform: platform, roomId: id,
                        name: "\(platform.rawValue)主播", title: "直播中", isLive: true)
    }

    private static func queryItems(_ url: URL) -> [String: String] {
        Dictionary(uniqueKeysWithValues:
            (URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? [])
                .map { ($0.name, $0.value ?? "") })
    }

    private static func extractURL(_ text: String) -> URL? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasPrefix("dtv://") { return URL(string: trimmed) }
        // 分享文案里找第一个链接；没协议头的短链域名也认。
        let pattern = #"https?://[^\s]+|(?:b23\.tv|v\.douyin\.com|v\.kuaishou\.com|live\.[a-z]+\.com|(?:www\.|m\.)?(?:douyu|huya)\.com)/[^\s]+"#
        guard let regex = try? NSRegularExpression(pattern: pattern),
              let match = regex.firstMatch(
                in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)),
              let range = Range(match.range, in: trimmed) else { return nil }
        var link = String(trimmed[range])
        // 去掉分享文案粘连的尾部标点。
        while let last = link.last, ")）】，。！？、\"'".contains(last) { link.removeLast() }
        if !link.hasPrefix("http") { link = "https://" + link }
        return URL(string: link)
    }
}
