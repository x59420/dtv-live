import ActivityKit
import AppIntents
import Foundation

/// 灵动岛 / 锁屏实时活动：定义在 DTVShared 静态库里，
/// 主应用和 Widget 扩展都链接同一份，意图只注册一份。
/// 类型必须 public，跨模块使用。
public struct PlaybackActivityAttributes: ActivityAttributes, Sendable {
    public struct ContentState: Codable, Hashable, Sendable {
        public var isPlaying: Bool
        /// 头像在 App Group 共享区里的文件名。灵动岛/锁屏由 Widget
        /// 扩展渲染，扩展里 AsyncImage 拉网络图拉不到（真机一直是
        /// 图标占位），规范做法是主应用下载好小图放共享区，扩展
        /// 只读本地文件。放 ContentState 是为了头像下载完能 update
        /// 刷新，不用重建整个活动。
        public var avatarFileName: String?
        /// 直接随状态带过去的小头像（JPEG，≤ 1.8KB）。侧载签名拿不到
        /// App Group 时共享区文件读不到，靠它保证灵动岛/锁屏一定画出人像；
        /// 共享区可用时优先用文件（更清晰）。
        public var avatarData: Data?
        public init(isPlaying: Bool, avatarFileName: String? = nil, avatarData: Data? = nil) {
            self.isPlaying = isPlaying
            self.avatarFileName = avatarFileName
            self.avatarData = avatarData
        }
    }
    public var streamerName: String
    public var title: String
    public var platform: String
    public var roomId: String
    /// 主播头像地址，只作活动身份比对（头像纠正后重建活动）；
    /// 灵动岛实际显示的头像走 ContentState.avatarFileName 本地文件，
    /// 不用封面做背景（黑底是规范）。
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

/// 灵动岛头像共享区：主应用写、Widget 扩展读，同一 App Group。
public enum LiveActivityAvatarStore {
    public static let appGroupID = "group.com.dtvg.dtv"
    public static func fileURL(fileName: String) -> URL? {
        FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: appGroupID)?
            .appendingPathComponent(fileName)
    }
}
