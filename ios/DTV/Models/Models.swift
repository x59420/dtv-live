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
