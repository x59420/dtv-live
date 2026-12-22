import SwiftUI
import UIKit

struct PlayerView: View {
    let streamer: Streamer
    @Environment(LibraryStore.self) private var library
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var dynamicType
    @State private var current: Streamer
    @State private var engine = PlayerEngine()
    @State private var danmakuService = DanmakuService()
    @State private var options: PlaybackOptions?
    @State private var qualityId: String?
    @State private var lineId: String?
    @State private var error: String?
    @State private var switching = false
    @State private var showSettings = false
    @State private var stopTask: Task<Void, Never>?
    @State private var controlsVisible = true
    @State private var hideTask: Task<Void, Never>?
    @State private var isFullscreen = false
    @AppStorage("danmakuEnabled") private var danmakuEnabled: Bool = true
    @AppStorage("blockWords") private var blockWords: String = ""

    init(streamer: Streamer) {
        self.streamer = streamer
        _current = State(initialValue: streamer)
    }

    private var currentLine: PlaybackLine? { options?.line(lineId) }
    private var qualityLabel: String {
        currentLine?.qualities.first { $0.id == (qualityId ?? "") }?.label ?? qualityId ?? "画质"
    }
    private var visibleDanmaku: [DanmakuMessage] {
        let words = blockWords.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        return danmakuService.messages.filter { message in !words.contains { message.content.contains($0) } }
    }
    @State private var recommendations: [Streamer] = []

    var body: some View {
        VStack(spacing: 0) {
            videoArea
            if !isFullscreen {
                ScrollView {
                    VStack(spacing: 16) {
                        streamerRow
                        if !recommendations.isEmpty { recommendationGrid }
                    }
                    .padding(.bottom, 24)
                }
            } else {
                Color.black.ignoresSafeArea()
            }
        }
        .background(isFullscreen ? Color.black : Color(.systemBackground))
        .navigationTitle(current.name)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .toolbar(isFullscreen ? .hidden : .visible, for: .navigationBar)
        .statusBarHidden(isFullscreen)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button(library.isPinned(current) ? "取消置顶" : "置顶",
                       systemImage: library.isPinned(current) ? "pin.fill" : "pin") {
                    library.togglePin(current)
                }
                .labelStyle(.iconOnly)
            }
        }
        .sheet(isPresented: $showSettings) {
            NavigationStack {
                Form {
                    Section("播放") {
                        Toggle("显示弹幕", isOn: $danmakuEnabled)
                    }
                    BlockWordsEditor()
                }
                .navigationTitle("播放设置")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("关闭") { showSettings = false } }
                }
            }
            .presentationDetents([.medium, .large])
        }
        .task(id: current.id) { await load() }
        .task(id: current.id) { await loadRecommendations() }
        .onChange(of: danmakuEnabled) { _, enabled in
            if enabled { danmakuService.start(current) } else { danmakuService.stop() }
        }
        .onAppear { stopTask?.cancel(); scheduleHideControls() }
        .onDisappear {
            danmakuService.stop()
            setFullscreen(false)
            stopTask?.cancel()
            stopTask = Task {
                try? await Task.sleep(for: .seconds(1))
                if !Task.isCancelled { engine.stop() }
            }
        }
    }

    /// 视频固定顶部：弹幕飘屏 + 一套浮动玻璃控件，点按显隐自动隐藏。
    private var videoArea: some View {
        ZStack {
            Color.black
            switch engine.kind {
            case .avPlayer:
                if let player = engine.avPlayer {
                    AVPlayerControllerView(player: player)
                } else if error == nil {
                    ProgressView().tint(.white)
                }
            case .vlc:
                #if canImport(VLCKit)
                if let player = engine.vlcPlayer {
                    VLCPlayerView(player: player, engine: engine)
                } else {
                    ProgressView().tint(.white)
                }
                #else
                ProgressView().tint(.white)
                #endif
            }
            if danmakuEnabled { DanmakuOverlay(messages: visibleDanmaku) }
            if switching { ProgressView().tint(.white) }
            if let failure = engine.failure ?? error {
                ContentUnavailableView {
                    Label("播放失败", systemImage: "play.slash").foregroundStyle(.white)
                } description: {
                    Text(failure).foregroundStyle(.white.opacity(0.8))
                } actions: {
                    HStack {
                        Button("重试") { Task { await load() } }.buttonStyle(.glassProminent)
                        if let options, options.lines.count > 1 {
                            Button("换线路") { switchToNextLine() }.buttonStyle(.glass)
                        }
                    }
                }
            }
            VStack {
                Spacer()
                HStack {
                    noticeStack
                    Spacer()
                }
                .padding(.leading, 12)
                .padding(.bottom, controlsVisible ? 64 : 12)
            }
            if controlsVisible {
                VStack {
                    Spacer()
                    controlsBar
                }
                .transition(.opacity)
            }
        }
        .aspectRatio(isFullscreen ? nil : engine.videoAspect, contentMode: .fit)
        .frame(maxHeight: isFullscreen ? .infinity : nil)
        .clipped()
        .contentShape(Rectangle())
        .onTapGesture {
            withAnimation { controlsVisible.toggle() }
            VStack {
                Spacer()
                HStack {
                    noticeStack
                    Spacer()
                }
                .padding(.leading, 12)
                .padding(.bottom, controlsVisible ? 64 : 12)
            }
            if controlsVisible { scheduleHideControls() }
        }
    }

    /// 礼物/进场/醒目留言小提示：视频左下最近 3 条；普通 5 秒淡出，
    /// 醒目留言橙底突出、停留 15 秒；礼物有图标图就显示图标。
    private var noticeStack: some View {
        TimelineView(.periodic(from: .now, by: 1)) { timeline in
            let visible = danmakuService.notices.filter { notice in
                let limit: TimeInterval = notice.kind == .superChat ? 15 : 5
                return timeline.date.timeIntervalSince(notice.date) < limit
            }.suffix(3)
            VStack(alignment: .leading, spacing: 6) {
                ForEach(Array(visible)) { notice in
                    HStack(spacing: 6) {
                        if let iconURL = notice.iconURL {
                            AsyncImage(url: iconURL) { image in
                                image.resizable().scaledToFit()
                            } placeholder: {
                                Image(systemName: "gift.fill").foregroundStyle(.pink)
                            }
                            .frame(width: 18, height: 18)
                        } else {
                            Image(systemName: notice.kind == .gift ? "gift.fill"
                                  : notice.kind == .superChat ? "megaphone.fill"
                                  : "person.fill.checkmark")
                                .foregroundStyle(notice.kind == .gift ? .pink
                                                 : notice.kind == .superChat ? .white : .green)
                        }
                        Text("\(notice.user) \(notice.content)")
                            .lineLimit(notice.kind == .superChat ? 2 : 1)
                    }
                    .font(.caption.weight(.semibold)).foregroundStyle(.white)
                    .padding(.horizontal, 10).padding(.vertical, 6)
                    .background(notice.kind == .superChat
                                ? AnyShapeStyle(Color.orange.opacity(0.9))
                                : AnyShapeStyle(.ultraThinMaterial),
                                in: Capsule())
                }
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private var controlsBar: some View {
        HStack(spacing: 16) {
            Button(engine.isPlaying ? "暂停" : "播放",
                   systemImage: engine.isPlaying ? "pause.fill" : "play.fill") {
                engine.togglePlay()
                scheduleHideControls()
            }
            .labelStyle(.iconOnly)
            .frame(minWidth: 44, minHeight: 44)
            if let line = currentLine, !line.qualities.isEmpty {
                Menu {
                    Picker("画质", selection: qualityBinding) {
                        ForEach(line.qualities) { quality in Text(quality.label).tag(quality.id) }
                    }
                } label: {
                    Text(qualityLabel).font(.caption.weight(.semibold))
                }
                .frame(minHeight: 44)
                .disabled(switching)
            }
            if let options, options.lines.count > 1 {
                Menu {
                    Picker("线路", selection: lineBinding) {
                        ForEach(options.lines) { line in Text(line.label).tag(line.id) }
                    }
                } label: {
                    Text(currentLine?.label ?? "线路").font(.caption.weight(.semibold))
                }
                .frame(minHeight: 44)
                .disabled(switching)
            }
            Spacer()
            Button(danmakuEnabled ? "关弹幕" : "开弹幕",
                   systemImage: danmakuEnabled ? "captions.bubble.fill" : "captions.bubble") {
                danmakuEnabled.toggle()
                scheduleHideControls()
            }
            .labelStyle(.iconOnly).frame(minWidth: 44, minHeight: 44)
            Button("播放设置", systemImage: "slider.horizontal.3") { showSettings = true }
                .labelStyle(.iconOnly).frame(minWidth: 44, minHeight: 44)
            Button(isFullscreen ? "退出全屏" : "全屏",
                   systemImage: isFullscreen ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right") {
                setFullscreen(!isFullscreen)
                scheduleHideControls()
            }
            .labelStyle(.iconOnly).frame(minWidth: 44, minHeight: 44)
        }
        .foregroundStyle(.white)
        .padding(.horizontal, 12)
        .background(.ultraThinMaterial, in: Capsule())
        .padding(.horizontal, 12).padding(.bottom, 10)
    }

    private var onlineText: String {
        danmakuService.onlineCount > 0
            ? "\(Streamer(platform: current.platform, roomId: current.roomId, name: "", title: "", viewers: danmakuService.onlineCount).viewerText) 在线"
            : "\(current.viewerText) 人气"
    }
    private var streamerRow: some View {
        HStack(spacing: 12) {
            AsyncImage(url: current.avatarURL ?? current.coverURL) { image in
                image.resizable().scaledToFill()
            } placeholder: {
                Circle().fill(.quaternary)
                    .overlay { Image(systemName: "person.fill").foregroundStyle(.secondary) }
            }
            .frame(width: 44, height: 44)
            .clipShape(Circle())
            .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(current.name).font(.headline).lineLimit(1)
                Text(current.title).font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
                HStack(spacing: 5) {
                    Circle().fill(current.isLive ? .red : .gray).frame(width: 7, height: 7)
                    Text("\(current.platform.rawValue) · \(current.isLive ? "直播中 · \(onlineText)" : "未开播")")
                }
                .font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            if library.isFollowing(current) {
                Button("已关注") { library.toggleFollow(current) }
                    .buttonStyle(.bordered).controlSize(.small)
            } else {
                Button("关注") { library.toggleFollow(current) }
                    .buttonStyle(.borderedProminent).controlSize(.small)
            }
        }
        .padding(.horizontal).padding(.top, 12)
    }

    /// 同平台随机推荐；点卡片替换当前房间，不叠新页。
    private var recommendationGrid: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("推荐直播").font(.title3.weight(.semibold))
            LazyVGrid(columns: streamerColumns(sizeClass: sizeClass, dynamicType: dynamicType), spacing: 20) {
                ForEach(recommendations) { item in
                    Button { current = item } label: { StreamerCard(streamer: item) }
                        .buttonStyle(.plain)
                        .streamerContextMenu(item)
                }
            }
        }
        .padding(.horizontal)
    }

    private func scheduleHideControls() {
        hideTask?.cancel()
        hideTask = Task {
            try? await Task.sleep(for: .seconds(3))
            if !Task.isCancelled { withAnimation { controlsVisible = false } }
        }
    }

    private func setFullscreen(_ fullscreen: Bool) {
        isFullscreen = fullscreen
        AppDelegate.orientationMask = fullscreen ? .landscape : .portrait
        guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene else { return }
        scene.requestGeometryUpdate(.iOS(interfaceOrientations: fullscreen ? .landscape : .portrait))
        scene.keyWindow?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
    }

    private func switchToNextLine() {
        guard let options, options.lines.count > 1 else { return }
        let index = options.lines.firstIndex { $0.id == (lineId ?? options.defaultLineId) } ?? 0
        let next = options.lines[(index + 1) % options.lines.count]
        Task { await switchPlayback(qualityId: nil, lineId: next.id) }
    }

    private func loadRecommendations() async {
        var pool: [Streamer] = []
        for page in 1...3 {
            let batch = (try? await PlatformService.shared.home(current.platform, page: page)) ?? []
            pool.append(contentsOf: batch)
            if batch.isEmpty { break }
        }
        var seen = Set<String>()
        let candidates = pool.filter {
            $0.id != current.id && !$0.roomId.isEmpty && seen.insert($0.id).inserted
        }
        recommendations = Array(candidates.shuffled().prefix(10))
    }

    private var qualityBinding: Binding<String> {
        Binding(get: { qualityId ?? currentLine?.qualities.first?.id ?? "" },
                set: { newValue in Task { await switchPlayback(qualityId: newValue, lineId: lineId) } })
    }
    private var lineBinding: Binding<String> {
        Binding(get: { lineId ?? options?.defaultLineId ?? "" },
                set: { newValue in
                    let line = options?.line(newValue)
                    let keptQuality = (line?.qualities.contains { $0.id == (qualityId ?? "") } ?? false) ? qualityId : nil
                    Task { await switchPlayback(qualityId: keptQuality, lineId: newValue) }
                })
    }

    private func load() async {
        library.record(current)
        error = nil
        if danmakuEnabled { danmakuService.start(current) }
        do {
            let fetched = try await PlaybackService.shared.fetchOptions(current)
            options = fetched
            await switchPlayback(qualityId: fetched.defaultQualityId, lineId: fetched.defaultLineId)
        } catch {
            self.error = "暂时拿不到播放地址，检查网络后重试。"
        }
    }

    private func switchPlayback(qualityId newQualityId: String?, lineId newLineId: String?) async {
        guard !switching else { return }
        switching = true
        defer { switching = false }
        do {
            let resolved: ResolvedPlayback
            do {
                resolved = try await PlaybackService.shared.resolve(
                    current, qualityId: newQualityId, lineId: newLineId)
            } catch {
                resolved = try await PlaybackService.shared.resolve(
                    current, qualityId: nil, lineId: nil)
            }
            qualityId = resolved.qualityId ?? newQualityId
            lineId = resolved.lineId ?? newLineId
            error = nil
            engine.play(resolved, streamer: current)
        } catch {
            self.error = "播放失败，可重试或换线路。"
        }
    }
}

struct DanmakuOverlay: View {
    let messages: [DanmakuMessage]
    @AppStorage("danmakuOpacity") private var opacity = 0.9
    @AppStorage("danmakuFontSize") private var fontSize = 15.0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    var body: some View {
        GeometryReader { proxy in
            let laneHeight = fontSize + 10
            let laneCount = max(3, Int(proxy.size.height * 0.6 / laneHeight))
            TimelineView(.animation(minimumInterval: reduceMotion ? 1 : nil, paused: reduceMotion)) { timeline in
                ForEach(messages.suffix(18)) { message in
                    let age = timeline.date.timeIntervalSince(message.date)
                    let progress = reduceMotion ? 0.5 : min(max(age / 8, 0), 1)
                    Text(message.content)
                        .font(.system(size: fontSize, weight: .semibold))
                        .foregroundStyle(.white.opacity(opacity))
                        .shadow(radius: 2)
                        .lineLimit(1)
                        .fixedSize()
                        .position(x: proxy.size.width * (1.1 - 1.2 * progress),
                                  y: laneHeight / 2 + CGFloat(abs(message.id.hashValue) % laneCount) * laneHeight)
                        .opacity(age > 8 && !reduceMotion ? 0 : 1)
                }
            }
        }
        .allowsHitTesting(false)
        .clipped()
        .accessibilityHidden(true)
    }
}
