import Foundation

enum Platform: String, CaseIterable, Codable, Identifiable, Sendable {
    case bilibili = "哔哩哔哩", douyin = "抖音", douyu = "斗鱼", huya = "虎牙"
    var id: String { rawValue }
    var symbol: String {
        switch self {
        case .bilibili: "play.tv.fill"
        case .douyin: "music.note"
        case .douyu: "fish.fill"
        case .huya: "pawprint.fill"
        }
    }
}

struct Streamer: Identifiable, Codable, Hashable, Sendable {
    var platform: Platform
    var roomId: String
    var name: String
    var title: String
    var coverURL: URL?
    var avatarURL: URL?
    var viewers: Int = 0
    var isLive: Bool = true
    var id: String { "\(platform.rawValue)-\(roomId)" }
    /// 人气照安卓 ViewerCountFormatter：过万显示 x.x万。
    var viewerText: String {
        viewers >= 10000 ? String(format: "%.1f万", Double(viewers) / 10000) : "\(viewers)"
    }
}

/// 去掉搜索接口返回的高亮标签（<em class="keyword"> 等）与常见 HTML 实体。
func stripHighlightTags(_ value: String) -> String {
    value.replacingOccurrences(of: "</?em[^>]*>", with: "", options: .regularExpression)
        .replacingOccurrences(of: "&amp;", with: "&")
        .replacingOccurrences(of: "&lt;", with: "<")
        .replacingOccurrences(of: "&gt;", with: ">")
        .replacingOccurrences(of: "&quot;", with: "\"")
        .trimmingCharacters(in: .whitespaces)
}

struct LiveCategory: Identifiable, Hashable {
    var id: String
    var name: String
    var children: [LiveCategory] = []
}

struct DanmakuMessage: Identifiable {
    let id = UUID()
    var user: String
    var content: String
    var date = Date()
}
