import SwiftUI

struct PlayerView: View {
    let streamer: Streamer
    @Environment(LibraryStore.self) private var library
    @State private var engine = PlayerEngine()
    @State private var danmakuService = DanmakuService()
    @State private var options: PlaybackOptions?
    @State private var qualityId: String?
    @State private var lineId: String?
    @State private var error: String?
    @State private var switching = false
    @State private var showSettings = false
    @State private var stopTask: Task<Void, Never>?
    @AppStorage("danmakuEnabled") private var danmakuEnabled = true
    @AppStorage("blockWords") private var blockWords = ""

    private var currentLine: PlaybackLine? { options?.line(lineId) }
    private var qualityLabel: String {
        currentLine?.qualities.first { $0.id == qualityId }?.label ?? qualityId ?? "默认"
    }
    private var lineLabel: String { currentLine?.label ?? lineId ?? "默认" }

    private var visibleDanmaku: [DanmakuMessage] {
        let words = blockWords.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        return danmakuService.messages.filter { message in !words.contains { message.content.contains($0) } }
    }

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                Color.black
                switch engine.kind {
                case .avPlayer:
                    if let player = engine.avPlayer {
                        AVPlayerControllerView(player: player)
                    } else if let error {
                        ContentUnavailableView("播放失败", systemImage: "play.slash", description: Text(error))
                            .foregroundStyle(.white)
                    } else {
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
                if switching { ProgressView().tint(.white) }
                if let failure = engine.failure {
                    ContentUnavailableView("播放失败", systemImage: "play.slash", description: Text(failure))
                        .foregroundStyle(.white)
                }
                if danmakuEnabled { DanmakuOverlay(messages: visibleDanmaku) }
            }
            .aspectRatio(16 / 9, contentMode: .fit)
            List {
                Section {
                    LabeledContent("主播", value: streamer.name)
                    LabeledContent("平台", value: streamer.platform.rawValue)
                    LabeledContent("人气", value: streamer.viewerText)
                    LabeledContent("画质 / 线路", value: "\(qualityLabel) · \(lineLabel)")
                    LabeledContent("播放内核", value: engine.kind.rawValue)
                    if let note = engine.note {
                        Text(note).font(.footnote).foregroundStyle(.orange)
                    }
                    if let error {
                        Text(error).font(.footnote).foregroundStyle(.red)
                    }
                }
                Section("弹幕（\(danmakuService.phase.rawValue)）") {
                    if let danmakuError = danmakuService.lastError, danmakuService.phase != .ready {
                        Text(danmakuError).font(.footnote).foregroundStyle(.secondary)
                    }
                    ForEach(visibleDanmaku.suffix(50).reversed()) { message in
                        Text("\(message.user)：\(message.content)")
                    }
                }
            }
        }
        .navigationTitle(streamer.title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button(library.isPinned(streamer) ? "取消置顶" : "置顶",
                       systemImage: library.isPinned(streamer) ? "pin.fill" : "pin") {
                    library.togglePin(streamer)
                }
                Button(library.isFollowing(streamer) ? "已关注" : "关注",
                       systemImage: library.isFollowing(streamer) ? "heart.fill" : "heart") {
                    library.toggleFollow(streamer)
                }
                Button("播放设置", systemImage: "slider.horizontal.3") { showSettings = true }
            }
        }
        .sheet(isPresented: $showSettings) {
            NavigationStack {
                Form {
                    if let line = currentLine, !line.qualities.isEmpty {
                        Picker("画质", selection: qualityBinding) {
                            ForEach(line.qualities) { quality in
                                Text(quality.label).tag(quality.id)
                            }
                        }
                        .disabled(switching)
                    } else {
                        LabeledContent("画质", value: options == nil ? "加载中" : "该平台无画质档")
                    }
                    if let options, !options.lines.isEmpty {
                        Picker("线路", selection: lineBinding) {
                            ForEach(options.lines) { line in
                                Text(line.label).tag(line.id)
                            }
                        }
                        .disabled(switching)
                    } else {
                        LabeledContent("线路", value: "加载中")
                    }
                    Toggle("显示弹幕", isOn: $danmakuEnabled)
                    TextField("屏蔽词（逗号分隔）", text: $blockWords)
                }
                .navigationTitle("播放设置")
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) { Button("完成") { showSettings = false } }
                }
            }
            .presentationDetents([.medium, .large])
        }
        .task { await load() }
        .onChange(of: danmakuEnabled) { _, enabled in
            if enabled { danmakuService.start(streamer) } else { danmakuService.stop() }
        }
        .onAppear { stopTask?.cancel() }
        .onDisappear {
            danmakuService.stop()
            // 全屏模态也会触发 onDisappear：延迟停播，回来（onAppear）就取消。
            stopTask?.cancel()
            stopTask = Task {
                try? await Task.sleep(for: .seconds(1))
                if !Task.isCancelled { engine.stop() }
            }
        }
    }

    private var qualityBinding: Binding<String> {
        Binding(get: { qualityId ?? currentLine?.qualities.first?.id ?? "" },
                set: { newValue in Task { await switchPlayback(qualityId: newValue, lineId: lineId) } })
    }
    private var lineBinding: Binding<String> {
        Binding(get: { lineId ?? options?.defaultLineId ?? "" },
                set: { newValue in
                    // 新线路没有当前画质时按安卓 normalize：画质置空走该线路默认。
                    let line = options?.line(newValue)
                    let keptQuality = line?.qualities.contains { $0.id == qualityId } == true ? qualityId : nil
                    Task { await switchPlayback(qualityId: keptQuality, lineId: newValue) }
                })
    }

    private func load() async {
        library.record(streamer)
        if danmakuEnabled { danmakuService.start(streamer) }
        do {
            let fetched = try await PlaybackService.shared.fetchOptions(streamer)
            options = fetched
            await switchPlayback(qualityId: fetched.defaultQualityId, lineId: fetched.defaultLineId)
        } catch {
            self.error = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
        }
    }

    /// 画质/线路真实切换：重新取流拿到新地址再换内核播放；失败保留原播放与原选择。
    private func switchPlayback(qualityId newQualityId: String?, lineId newLineId: String?) async {
        guard !switching else { return }
        switching = true
        defer { switching = false }
        do {
            let resolved: ResolvedPlayback
            do {
                resolved = try await PlaybackService.shared.resolve(
                    streamer, qualityId: newQualityId, lineId: newLineId)
            } catch {
                // 线路/画质两次请求间轮换时以默认重试一次再报错。
                resolved = try await PlaybackService.shared.resolve(
                    streamer, qualityId: nil, lineId: nil)
            }
            qualityId = resolved.qualityId ?? newQualityId
            lineId = resolved.lineId ?? newLineId
            error = nil
            engine.play(resolved)
        } catch {
            self.error = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
        }
    }
}

struct DanmakuOverlay: View {
    let messages: [DanmakuMessage]
    @AppStorage("danmakuOpacity") private var opacity = 0.9
    @AppStorage("danmakuFontSize") private var fontSize = 15.0
    var body: some View {
        GeometryReader { proxy in
            TimelineView(.animation) { timeline in
                ForEach(Array(messages.suffix(18).enumerated()), id: \.element.id) { index, message in
                    let age = timeline.date.timeIntervalSince(message.date)
                    let progress = min(max(age / 8, 0), 1)
                    Text(message.content)
                        .font(.system(size: fontSize, weight: .semibold))
                        .foregroundStyle(.white.opacity(opacity))
                        .shadow(radius: 2)
                        .lineLimit(1)
                        .fixedSize()
                        .position(x: proxy.size.width * (1.1 - 1.2 * progress),
                                  y: 20 + CGFloat(index % 6) * (fontSize + 8))
                        .opacity(age > 8 ? 0 : 1)
                }
            }
        }
        .allowsHitTesting(false)
        .clipped()
    }
}
