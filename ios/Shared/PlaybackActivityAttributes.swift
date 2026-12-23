import ActivityKit
import AppIntents
import Foundation

/// 灵动岛 / 锁屏实时活动：主应用和 Widget 扩展共用同一份定义
/// （project.yml 把 Shared/ 同时编进两个 target）。
/// 类型必须 public：internal 类型在两个 target 各编一份时，
/// Release wholemodule 下 AppIntents 元数据按类型名解析会失败，
/// 构建以 exit 65 挂掉（2026-12-24 CI 实测）。
public struct PlaybackActivityAttributes: ActivityAttributes, Sendable {
    public struct ContentState: Codable, Hashable, Sendable {
        public var isPlaying: Bool
        public init(isPlaying: Bool) { self.isPlaying = isPlaying }
    }
    public var streamerName: String
    public var title: String
    public var platform: String
    public var roomId: String
    public init(streamerName: String, title: String, platform: String, roomId: String) {
        self.streamerName = streamerName
        self.title = title
        self.platform = platform
        self.roomId = roomId
    }
}

extension Notification.Name {
    /// 灵动岛播放/暂停按钮经 LiveActivityIntent 在主应用进程发出的通知，
    /// PlayerEngine 监听后切换播放状态。
    static let dtvTogglePlayback = Notification.Name("dtv.togglePlayback")
}

/// 灵动岛上的播放/暂停按钮。LiveActivityIntent 的 perform 在主应用
/// 进程执行，发通知给正在播放的 PlayerEngine；应用被杀时按钮无效果
/// （点活动本身会打开应用）。
public struct TogglePlaybackIntent: LiveActivityIntent {
    public static var title: LocalizedStringResource = "播放/暂停"
    public init() {}
    public func perform() async throws -> some IntentResult {
        NotificationCenter.default.post(name: .dtvTogglePlayback, object: nil)
        return .result()
    }
}
