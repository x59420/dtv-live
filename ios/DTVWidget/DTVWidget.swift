import ActivityKit
import DTVShared
import AppIntents
import SwiftUI
import UIKit
import WidgetKit

/// 关注小组件：显示关注主播直播状态（直播中优先、特别关注优先），
/// 点一行用 dtv:// 深链直达播放页。数据由主应用写 App Group 共享区
/// （group.com.dtvg.dtv，见 LibraryStore.publishWidgetSnapshot）；
/// 拿不到共享数据时显示占位（侧载签名没给 App Group 时会这样）。
struct WidgetStreamer: Codable, Identifiable {
    var name: String
    var title: String
    var platform: String
    var roomId: String
    var isLive: Bool
    var special: Bool
    /// 旧快照没有这个字段，可选以兼容解码。
    var pinned: Bool?
    var id: String { "\(platform)-\(roomId)" }
    var deepLink: URL? {
        URL(string: "dtv://player?platform=\(platform)&room=\(roomId)")
    }
}

struct FollowsEntry: TimelineEntry {
    var date: Date
    var streamers: [WidgetStreamer]
}

struct FollowsProvider: TimelineProvider {
    func placeholder(in context: Context) -> FollowsEntry {
        // 占位样本（系统会自动打码），别让添加小组件时一片空白。
        let sample = (1...3).map {
            WidgetStreamer(name: "主播\($0)", title: "直播标题", platform: "DOUYU",
                           roomId: "\($0)", isLive: $0 == 1, special: $0 == 1, pinned: $0 == 1)
        }
        return FollowsEntry(date: Date(), streamers: sample)
    }
    func getSnapshot(in context: Context, completion: @escaping (FollowsEntry) -> Void) {
        completion(FollowsEntry(date: Date(), streamers: Self.load()))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<FollowsEntry>) -> Void) {
        let entry = FollowsEntry(date: Date(), streamers: Self.load())
        // 半小时后让系统再刷；主应用刷新关注时也会主动 reload。
        let next = Date(timeIntervalSinceNow: 30 * 60)
        completion(Timeline(entries: [entry], policy: .after(next)))
    }
    static func load() -> [WidgetStreamer] {
        guard let defaults = UserDefaults(suiteName: "group.com.dtvg.dtv"),
              let data = defaults.data(forKey: "widgetFollows"),
              let list = try? JSONDecoder().decode([WidgetStreamer].self, from: data)
        else { return [] }
        return list
    }
}

struct FollowsWidgetView: View {
    var entry: FollowsEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 5) {
                Image(systemName: "heart.fill").foregroundStyle(.pink)
                Text("关注直播").font(.headline)
                Spacer()
                Text("\(entry.streamers.filter(\.isLive).count) 直播中")
                    .font(.caption).foregroundStyle(.secondary)
            }
            if entry.streamers.isEmpty {
                Text("打开 DTV 刷新关注后这里会显示直播状态")
                    .font(.caption).foregroundStyle(.secondary)
                    .frame(maxHeight: .infinity, alignment: .center)
            } else {
                ForEach(entry.streamers.prefix(rowLimit)) { streamer in
                    if let link = streamer.deepLink {
                        Link(destination: link) { row(streamer) }
                    } else {
                        row(streamer)
                    }
                }
                Spacer(minLength: 0)
            }
        }
        .containerBackground(.background, for: .widget)
    }

    private var rowLimit: Int {
        switch family {
        case .systemSmall: 3
        case .systemLarge: 10
        default: 5
        }
    }

    private func row(_ streamer: WidgetStreamer) -> some View {
        HStack(spacing: 6) {
            Circle().fill(streamer.isLive ? .red : .gray).frame(width: 7, height: 7)
            if streamer.pinned == true {
                Image(systemName: "pin.fill").font(.caption2).foregroundStyle(.orange)
            }
            if streamer.special {
                Image(systemName: "star.fill").font(.caption2).foregroundStyle(.yellow)
            }
            Text(streamer.name).font(.subheadline.weight(.semibold)).lineLimit(1)
            Text(streamer.isLive ? streamer.title : "未开播")
                .font(.caption).foregroundStyle(.secondary).lineLimit(1)
            Spacer(minLength: 0)
        }
        .foregroundStyle(.primary)
    }
}

struct DTVFollowsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "DTVFollowsWidget", provider: FollowsProvider()) { entry in
            FollowsWidgetView(entry: entry)
        }
        .configurationDisplayName("关注直播")
        .description("关注主播的直播状态，点按直达播放页")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}


/// 灵动岛/锁屏实时活动：播放中显示主播与标题，按钮经
/// TogglePlaybackIntent 在主应用进程切换播放；点活动回播放页。
struct DTVPlaybackActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: PlaybackActivityAttributes.self) { context in
            // 背景交给系统液态玻璃，不再手搓 activityBackgroundTint；
            // 文字用 .primary/.secondary 随系统外观自适应。
            PlaybackActivityLockView(context: context)
                .widgetURL(deepLink(context.attributes))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    ActivityAvatar(fileName: context.state.avatarFileName, avatarData: context.state.avatarData, size: 36)
                }
                DynamicIslandExpandedRegion(.center) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(context.attributes.streamerName)
                            .font(.subheadline.weight(.semibold)).lineLimit(1)
                        Text(context.attributes.title)
                            .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                    }
                }
                DynamicIslandExpandedRegion(.trailing) {
                    PlaybackToggleButton(isPlaying: context.state.isPlaying)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Text("\(context.attributes.platform) · \(context.state.isPlaying ? "直播中" : "已暂停")")
                        .font(.caption).foregroundStyle(.secondary)
                }
            } compactLeading: {
                ActivityAvatar(fileName: context.state.avatarFileName, avatarData: context.state.avatarData, size: 20)
            } compactTrailing: {
                Image(systemName: context.state.isPlaying ? "pause.fill" : "play.fill")
            } minimal: {
                ActivityAvatar(fileName: context.state.avatarFileName, avatarData: context.state.avatarData, size: 20)
            }
            .widgetURL(deepLink(context.attributes))
        }
    }
    private func deepLink(_ attributes: PlaybackActivityAttributes) -> URL? {
        let code: String = switch attributes.platform {
        case "哔哩哔哩": "BILIBILI"
        case "抖音": "DOUYIN"
        case "斗鱼": "DOUYU"
        case "虎牙": "HUYA"
        case "快手": "KUAISHOU"
        default: attributes.platform
        }
        return URL(string: "dtv://player?platform=\(code)&room=\(attributes.roomId)")
    }
}

/// 灵动岛/锁屏头像：圆头像，读主应用放进 App Group 共享区的
/// 本地小图。Widget 扩展里 AsyncImage 拉网络图拉不到（真机一直
/// 显示红色图标占位），所以绝不在这里拉网络。没头像/文件不在
/// 时显示人像占位。不用封面做背景（规范灵动岛黑底，内容是
/// 头像+主播名+标题+播放暂停控件，直播没有进度控件）。
struct ActivityAvatar: View {
    var fileName: String?
    /// 随状态带过来的小头像：App Group 读不到文件时用它兜底。
    var avatarData: Data? = nil
    var size: CGFloat
    private var image: UIImage? {
        if let fileName,
           let url = LiveActivityAvatarStore.fileURL(fileName: fileName),
           let shared = UIImage(contentsOfFile: url.path) {
            return shared
        }
        if let avatarData {
            return UIImage(data: avatarData)
        }
        return nil
    }
    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                Circle().fill(.quaternary)
                    .overlay {
                        Image(systemName: "person.fill")
                            .font(.system(size: size * 0.55))
                            .foregroundStyle(.secondary)
                    }
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .accessibilityHidden(true)
    }
}

struct PlaybackToggleButton: View {
    var isPlaying: Bool
    var body: some View {
        Button(intent: TogglePlaybackIntent()) {
            Image(systemName: isPlaying ? "pause.circle.fill" : "play.circle.fill")
                .font(.title2)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(isPlaying ? "暂停" : "播放")
    }
}

struct PlaybackActivityLockView: View {
    var context: ActivityViewContext<PlaybackActivityAttributes>
    var body: some View {
        HStack(spacing: 10) {
            ActivityAvatar(fileName: context.state.avatarFileName, avatarData: context.state.avatarData, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(context.attributes.streamerName)
                    .font(.headline).lineLimit(1)
                Text(context.attributes.title)
                    .font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
                Text("\(context.attributes.platform) · \(context.state.isPlaying ? "直播中" : "已暂停")")
                    .font(.caption).foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
            PlaybackToggleButton(isPlaying: context.state.isPlaying)
        }
        .padding(12)
    }
}

@main
struct DTVWidgetBundle: WidgetBundle {
    var body: some Widget {
        DTVFollowsWidget()
        DTVPlaybackActivity()
    }
}
