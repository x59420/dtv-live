import Foundation

enum Platform: String, CaseIterable, Codable, Identifiable, Sendable {
    case bilibili = "哔哩哔哩", douyin = "抖音", douyu = "斗鱼", huya = "虎牙", kuaishou = "快手"
    var id: String { rawValue }
    /// 平台识别用文字，不用猜配的符号冒充品牌标识。
    var symbol: String { "rectangle.stack" }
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
    /// 直播间链接（分享用），与 LinkParser 解析的地址格式一致。
    var roomURL: URL {
        let base: String = switch platform {
        case .bilibili: "https://live.bilibili.com/"
        case .douyu: "https://www.douyu.com/"
        case .huya: "https://www.huya.com/"
        case .douyin: "https://live.douyin.com/"
        case .kuaishou: "https://live.kuaishou.com/u/"
        }
        return URL(string: base + roomId) ?? URL(string: base)!
    }
    /// 人气照安卓 ViewerCountFormatter：过万显示 x.x万。
    var accessibilityText: String {
        "\(name)，\(title)，\(platform.rawValue)，\(isLive ? "直播中，人气 \(viewerText)" : "未开播")"
    }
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

struct LiveCategory: Identifiable, Hashable, Sendable {
    var id: String
    var name: String
    var children: [LiveCategory] = []
}

struct DanmakuMessage: Identifiable {
    /// superChat 为 B站醒目留言（突出提示，停留更久）。
    enum Kind { case chat, gift, entry, superChat }
    let id = UUID()
    var user: String
    var content: String
    var kind: Kind = .chat
    /// 礼物图标（斗鱼礼物目录/快手 feed 给的图），没有则界面用系统符号。
    var iconURL: URL?
    var date = Date()
}
