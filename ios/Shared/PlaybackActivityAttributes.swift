import ActivityKit
import AppIntents
import Foundation

/// 灵动岛 / 锁屏实时活动：主应用和 Widget 扩展共用同一份定义
/// （project.yml 把 Shared/ 同时编进两个 target）。
struct PlaybackActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var isPlaying: Bool
    }
    var streamerName: String
    var title: String
    var platform: String
    var roomId: String
}

extension Notification.Name {
    /// 灵动岛播放/暂停按钮经 LiveActivityIntent 在主应用进程发出的通知，
    /// PlayerEngine 监听后切换播放状态。
    static let dtvTogglePlayback = Notification.Name("dtv.togglePlayback")
}

/// 灵动岛上的播放/暂停按钮。LiveActivityIntent 的 perform 在主应用
/// 进程执行，发通知给正在播放的 PlayerEngine；应用被杀时按钮无效果
/// （点活动本身会打开应用）。
struct TogglePlaybackIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "播放/暂停"
    func perform() async throws -> some IntentResult {
        NotificationCenter.default.post(name: .dtvTogglePlayback, object: nil)
        return .result()
    }
}
