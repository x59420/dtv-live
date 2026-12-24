import ActivityKit
import AppIntents
import Foundation

/// 灵动岛 / 锁屏实时活动：定义在 DTVShared 静态库里，
/// 主应用和 Widget 扩展都链接同一份，意图只注册一份。
/// 类型必须 public，跨模块使用。
public struct PlaybackActivityAttributes: ActivityAttributes, Sendable {
    public struct ContentState: Codable, Hashable, Sendable {
        public var isPlaying: Bool
        public init(isPlaying: Bool) { self.isPlaying = isPlaying }
    }
    public var streamerName: String
    public var title: String
    public var platform: String
    public var roomId: String
    /// 主播头像（灵动岛/锁屏显示头像，不用封面做背景）；没有时显示图标占位。
    public var avatarURL: String?
    public init(streamerName: String, title: String, platform: String, roomId: String,
                avatarURL: String? = nil) {
        self.streamerName = streamerName
        self.title = title
        self.platform = platform
        self.roomId = roomId
        self.avatarURL = avatarURL
    }
}

public extension Notification.Name {
    /// 灵动岛播放/暂停按钮经 LiveActivityIntent 在主应用进程发出的通知，
    /// PlayerEngine 监听后切换播放状态。
    static let dtvTogglePlayback = Notification.Name("dtv.togglePlayback")
}

/// 灵动岛上的播放/暂停按钮。LiveActivityIntent 的 perform 在主应用
/// 进程执行，发通知给正在播放的 PlayerEngine；应用被杀时按钮无效果
/// （点活动本身会打开应用）。
public struct TogglePlaybackIntent: LiveActivityIntent {
    public static let title: LocalizedStringResource = "播放/暂停"
    public init() {}
    public func perform() async throws -> some IntentResult {
        NotificationCenter.default.post(name: .dtvTogglePlayback, object: nil)
        return .result()
    }
}
