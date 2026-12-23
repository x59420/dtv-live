import ActivityKit
import AppIntents
import SwiftUI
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

/// 播放实时活动：锁屏卡片 + 灵动岛（展开/紧凑/最小），带播放暂停按钮。
/// 由主应用 PlayerEngine 在播放时启动，停止时结束。
struct DTVPlaybackActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: PlaybackActivityAttributes.self) { context in
            HStack(spacing: 12) {
                Image(systemName: "dot.radiowaves.left.and.right")
                    .font(.title3).foregroundStyle(.red)
                VStack(alignment: .leading, spacing: 2) {
                    Text(context.attributes.streamerName)
                        .font(.headline).lineLimit(1)
                    Text(context.attributes.title.isEmpty
                         ? context.attributes.platform : context.attributes.title)
                        .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
                Spacer(minLength: 0)
                Text(context.state.isPlaying ? "直播中" : "已暂停")
                    .font(.caption).foregroundStyle(.secondary)
                playPauseButton(isPlaying: context.state.isPlaying)
                    .font(.title2)
            }
            .padding()
            .activityBackgroundTint(.black.opacity(0.6))
            .activitySystemActionForegroundColor(.white)
            .widgetURL(URL(string: "dtv://player"))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Image(systemName: "dot.radiowaves.left.and.right")
                        .foregroundStyle(.red)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    playPauseButton(isPlaying: context.state.isPlaying)
                        .font(.title3)
                }
                DynamicIslandExpandedRegion(.center) {
                    VStack(spacing: 2) {
                        Text(context.attributes.streamerName)
                            .font(.headline).lineLimit(1)
                        Text(context.attributes.title.isEmpty
                             ? context.attributes.platform : context.attributes.title)
                            .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                    }
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Text(context.state.isPlaying
                         ? "\(context.attributes.platform) · 直播中"
                         : "\(context.attributes.platform) · 已暂停")
                        .font(.caption).foregroundStyle(.secondary)
                }
            } compactLeading: {
                Image(systemName: "dot.radiowaves.left.and.right")
                    .foregroundStyle(.red)
            } compactTrailing: {
                Image(systemName: context.state.isPlaying ? "pause.fill" : "play.fill")
            } minimal: {
                Image(systemName: context.state.isPlaying
                      ? "dot.radiowaves.left.and.right" : "pause.fill")
                    .foregroundStyle(.red)
            }
            .keylineTint(.red)
        }
    }

    private func playPauseButton(isPlaying: Bool) -> some View {
        Button(intent: TogglePlaybackIntent()) {
            Image(systemName: isPlaying ? "pause.circle.fill" : "play.circle.fill")
        }
        .buttonStyle(.plain)
    }
}

@main
struct DTVWidgetBundle: WidgetBundle {
    var body: some Widget {
        DTVFollowsWidget()
        DTVPlaybackActivity()
    }
}
