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
    @AppStorage("blockedUsers") private var blockedUsers: String = ""
    @AppStorage("danmakuMerge") private var danmakuMerge = true
    @State private var showSendDanmaku = false
    @State private var danmakuDraft = ""
    @State private var sendingDanmaku = false
    @State private var sendStatus: String?
    @AppStorage("autoRecover") private var autoRecover = true
    @AppStorage("autoSwitchStreamer") private var autoSwitchStreamer = true
    @AppStorage("playerVolume") private var playerVolume = 1.0
    @State private var recoveryTask: Task<Void, Never>?
    @State private var recoveryCount = 0
    @State private var lastFailureAt = Date.distantPast
    @State private var sleepMinutes = 0
    @State private var sleepTask: Task<Void, Never>?
    @State private var audioOnly = false
    @State private var toast: String?
    @State private var toastTask: Task<Void, Never>?
    @State private var screenshotURL: URL?
    @State private var showScreenshot = false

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
        let users = Set(blockedUsers.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty })
        let filtered = danmakuService.messages.filter { message in
            !users.contains(message.user) && !words.contains { message.content.contains($0) }
        }
        guard danmakuMerge else { return filtered }
        // 合并相同弹幕：同内容只留最新一条并标 ×n，避免刷屏占满飘屏。
        var counts: [String: Int] = [:]
        for message in filtered { counts[message.content, default: 0] += 1 }
        var seen = Set<String>()
        var merged: [DanmakuMessage] = []
        for message in filtered.reversed() where seen.insert(message.content).inserted {
            var copy = message
            if let count = counts[message.content], count > 1 {
                copy.content = "\(message.content) ×\(count)"
            }
            merged.append(copy)
        }
        return merged.reversed()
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
        .ignoresSafeArea(edges: isFullscreen ? .all : [])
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
                        Toggle("纯音频", isOn: $audioOnly)
                        VStack(alignment: .leading) {
                            LabeledContent("音量", value: "\(Int(playerVolume * 100))%")
                            Slider(value: $playerVolume, in: 0...1)
                                .accessibilityLabel("音量")
                        }
                        Picker("定时关闭", selection: $sleepMinutes) {
                            Text("关闭").tag(0)
                            Text("15 分钟").tag(15)
                            Text("30 分钟").tag(30)
                            Text("45 分钟").tag(45)
                            Text("60 分钟").tag(60)
                            Text("90 分钟").tag(90)
                        }
                        Button("截当前帧") { Task { await captureFrame() } }
                    }
                    Section {
                        Toggle("断流自动恢复", isOn: $autoRecover)
                        Toggle("恢复不了自动换台", isOn: $autoSwitchStreamer)
                    } header: {
                        Text("续流自愈")
                    } footer: {
                        Text("播放失败时依次重连、换线路、重新取流；还不行且开了自动换台时切到推荐直播。纯音频在 HLS 线路关视频轨，FLV 线路只遮画面不省流量；截帧 HLS 取视频帧、FLV 渲染当前画面。")
                    }
                    BlockWordsEditor()
                }
                .navigationTitle("播放设置")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) { Button("完成") { showSettings = false } }
                }
            }
            .presentationDetents([.medium, .large])
        }
        .task(id: current.id) { await load() }
        .task(id: current.id) { await loadRecommendations() }
        .onChange(of: danmakuEnabled) { _, enabled in
            if enabled { danmakuService.start(current) } else { danmakuService.stop() }
        }
        .onChange(of: engine.failure) { _, failure in
            if failure != nil { scheduleRecovery() }
        }
        .onChange(of: engine.videoAspect) { _, _ in
            // 进全屏时还没拿到视频尺寸（默认 16:9 先横屏），
            // 尺寸后到若是竖屏流，立即转回竖屏，反之亦然。
            if isFullscreen { applyOrientation() }
        }
        .onChange(of: playerVolume) { _, value in engine.setVolume(Float(value)) }
        .onChange(of: audioOnly) { _, value in engine.setAudioOnly(value) }
        .onChange(of: sleepMinutes) { _, minutes in setSleepTimer(minutes: minutes) }
        .sheet(isPresented: $showSendDanmaku) {
            NavigationStack {
                Form {
                    Section {
                        TextField("发条弹幕…", text: $danmakuDraft, axis: .vertical)
                            .lineLimit(1...3)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 10) {
                                ForEach(Self.danmakuEmojis, id: \.self) { emoji in
                                    Button(emoji) { danmakuDraft += emoji }
                                        .font(.title3)
                                }
                            }
                        }
                        Button {
                            Task { await sendDanmaku() }
                        } label: {
                            if sendingDanmaku {
                                HStack { ProgressView(); Text("发送中…") }
                            } else {
                                Label("发送", systemImage: "paperplane.fill")
                            }
                        }
                        .disabled(sendingDanmaku
                                  || danmakuDraft.trimmingCharacters(in: .whitespaces).isEmpty)
                    } footer: {
                        Text(current.platform == .kuaishou
                             ? "快手发弹幕协议未接；哔哩哔哩、斗鱼、虎牙、抖音登录后可发。"
                             : "\(current.platform.rawValue)登录后可发（More 里登录）。表情可点选插入。")
                    }
                    if let sendStatus {
                        Section { Text(sendStatus).font(.footnote) }
                    }
                }
                .navigationTitle("发弹幕")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") { showSendDanmaku = false }
                    }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showScreenshot) {
            NavigationStack {
                VStack(spacing: 16) {
                    if let screenshotURL, let image = UIImage(contentsOfFile: screenshotURL.path) {
                        Image(uiImage: image).resizable().scaledToFit()
                        ShareLink(item: screenshotURL) {
                            Label("分享截图", systemImage: "square.and.arrow.up")
                        }
                    } else {
                        ContentUnavailableView("截图不可用", systemImage: "camera")
                    }
                }
                .padding()
                .navigationTitle("截图")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("完成") { showScreenshot = false }
                    }
                }
            }
            .presentationDetents([.medium, .large])
        }
        .background {
            // iPad 键盘快捷键：空格播放/暂停、D 弹幕、F 全屏、A 纯音频。
            Group {
                Button("") { engine.togglePlay() }.keyboardShortcut(.space, modifiers: [])
                Button("") { danmakuEnabled.toggle() }.keyboardShortcut("d", modifiers: [])
                Button("") { setFullscreen(!isFullscreen) }.keyboardShortcut("f", modifiers: [])
                Button("") { audioOnly.toggle() }.keyboardShortcut("a", modifiers: [])
            }
            .opacity(0)
            .accessibilityHidden(true)
        }
        .onAppear {
            stopTask?.cancel(); scheduleHideControls()
            engine.setVolume(Float(playerVolume))
        }
        .onDisappear {
            recoveryTask?.cancel(); recoveryTask = nil
            sleepTask?.cancel(); sleepTask = nil
            danmakuService.stop()
            if isFullscreen { setFullscreen(false) }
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
            if danmakuEnabled, !audioOnly { DanmakuOverlay(messages: visibleDanmaku) }
            if switching { ProgressView().tint(.white) }
            if let failure = engine.failure ?? error {
                ContentUnavailableView {
                    Label("播放失败", systemImage: "play.slash").foregroundStyle(.white)
                } description: {
                    Text(failure).foregroundStyle(.white.opacity(0.8))
                } actions: {
                    HStack {
                        Button("重试") {
                            recoveryCount = 0
                            Task { await load() }
                        }.buttonStyle(.glassProminent)
                        if let options, options.lines.count > 1 {
                            Button("换线路") { switchToNextLine() }.buttonStyle(.glass)
                        }
                    }
                }
            }
            if audioOnly {
                ZStack {
                    Color.black
                    VStack(spacing: 10) {
                        Image(systemName: "music.note").font(.largeTitle).foregroundStyle(.white)
                        Text("纯音频 · \(current.name)").foregroundStyle(.white)
                            .font(.subheadline.weight(.semibold)).lineLimit(1)
                    }
                }
            }
            if let toast {
                VStack {
                    Text(toast)
                        .font(.caption.weight(.semibold)).foregroundStyle(.white)
                        .padding(.horizontal, 12).padding(.vertical, 7)
                        .background(.ultraThinMaterial, in: Capsule())
                        .padding(.top, 10)
                    Spacer()
                }
                .allowsHitTesting(false)
            }
            VStack {
                Spacer()
                HStack {
                    noticeStack
                    Spacer()
                }
                .padding(.leading, 12)
                .padding(.bottom, controlsVisible ? 52 : 12)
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
        .frame(maxWidth: .infinity, maxHeight: isFullscreen ? .infinity : nil)
        .clipped()
        .contentShape(Rectangle())
        .onTapGesture {
            withAnimation { controlsVisible.toggle() }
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
        // 胶囊矮版：图标按钮 34x38、间距收紧，给清晰度留够横向宽度；
        // 清晰度/线路文字固定单行不换行（此前被挤成竖排并撑高胶囊）。
        HStack(spacing: 2) {
            Button(engine.isPlaying ? "暂停" : "播放",
                   systemImage: engine.isPlaying ? "pause.fill" : "play.fill") {
                engine.togglePlay()
                scheduleHideControls()
            }
            .labelStyle(.iconOnly)
            .frame(width: 34, height: 38)
            if let line = currentLine, !line.qualities.isEmpty {
                Menu {
                    Picker("画质", selection: qualityBinding) {
                        ForEach(line.qualities) { quality in Text(quality.label).tag(quality.id) }
                    }
                } label: {
                    Text(qualityLabel)
                        .font(.caption.weight(.semibold))
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                }
                .frame(height: 38)
                .layoutPriority(1)
                .disabled(switching)
            }
            if let options, options.lines.count > 1 {
                Menu {
                    Picker("线路", selection: lineBinding) {
                        ForEach(options.lines) { line in Text(line.label).tag(line.id) }
                    }
                } label: {
                    Text(currentLine?.label ?? "线路")
                        .font(.caption.weight(.semibold))
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                }
                .frame(height: 38)
                .layoutPriority(1)
                .disabled(switching)
            }
            Spacer(minLength: 4)
            Button("发弹幕", systemImage: "paperplane") {
                showSendDanmaku = true
                scheduleHideControls()
            }
            .labelStyle(.iconOnly).frame(width: 34, height: 38)
            Button(danmakuEnabled ? "关弹幕" : "开弹幕",
                   systemImage: danmakuEnabled ? "captions.bubble.fill" : "captions.bubble") {
                danmakuEnabled.toggle()
                scheduleHideControls()
            }
            .labelStyle(.iconOnly).frame(width: 34, height: 38)
            Button("小窗", systemImage: "pip") { engine.startPiP() }
                .labelStyle(.iconOnly).frame(width: 34, height: 38)
            Button("播放设置", systemImage: "slider.horizontal.3") { showSettings = true }
                .labelStyle(.iconOnly).frame(width: 34, height: 38)
            Button(isFullscreen ? "退出全屏" : "全屏",
                   systemImage: isFullscreen ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right") {
                setFullscreen(!isFullscreen)
                scheduleHideControls()
            }
            .labelStyle(.iconOnly).frame(width: 34, height: 38)
        }
        .foregroundStyle(.white)
        .frame(height: 38)
        .padding(.horizontal, 6)
        .background(.ultraThinMaterial, in: Capsule())
        .padding(.horizontal, 10).padding(.bottom, 8)
    }

    private var onlineText: String {
        danmakuService.onlineCount > 0
            ? "\(Streamer(platform: current.platform, roomId: current.roomId, name: "", title: "", viewers: danmakuService.onlineCount).viewerText) 在线"
            : "\(current.viewerText) 人气"
    }
    private var streamerRow: some View {
        HStack(spacing: 12) {
            Color.clear.overlay {
                AsyncImage(url: current.avatarURL ?? current.coverURL) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Circle().fill(.quaternary)
                        .overlay { Image(systemName: "person.fill").foregroundStyle(.secondary) }
                }
            }
            .frame(width: 44, height: 44)
            .clipped()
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
            // 关注三态循环：关注 -> 已关注（点变特别关注）-> 特别关注（点取消）。
            switch library.followState(current) {
            case .none:
                Button("关注") { library.cycleFollowState(current) }
                    .buttonStyle(.borderedProminent).controlSize(.small)
            case .following:
                Button("已关注", systemImage: "heart.fill") { library.cycleFollowState(current) }
                    .buttonStyle(.bordered).controlSize(.small)
            case .special:
                Button("特别关注", systemImage: "star.fill") { library.cycleFollowState(current) }
                    .buttonStyle(.bordered).controlSize(.small)
            }
        }
        .padding(.horizontal).padding(.top, 12)
    }

    /// 同平台随机推荐；点卡片替换当前房间，不叠新页。
    private var recommendationGrid: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("推荐直播").font(.title3.weight(.semibold))
            LazyVGrid(columns: streamerColumns(sizeClass: sizeClass, dynamicType: dynamicType), alignment: .top, spacing: 20) {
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
        applyOrientation()
    }

    /// 全屏方向按流宽高：横屏流（宽>高）才横屏，竖屏流保持竖屏铺满；
    /// 非全屏一律竖屏。方向白名单在 Info.plist/project.yml 含横屏，
    /// 实际允许范围由 AppDelegate.orientationMask 收窄。
    private func applyOrientation() {
        let landscape = isFullscreen && engine.videoAspect > 1
        let mask: UIInterfaceOrientationMask = landscape ? .landscape : .portrait
        AppDelegate.orientationMask = mask
        for scene in UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }) {
            scene.keyWindow?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
            scene.requestGeometryUpdate(.iOS(interfaceOrientations: mask))
        }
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
            let detail = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
            self.error = "暂时拿不到播放地址：\(detail)"
            scheduleRecovery()
        }
    }

    // MARK: 续流自愈 / 自动换台

    private func scheduleRecovery() {
        guard autoRecover, recoveryTask == nil else { return }
        if Date().timeIntervalSince(lastFailureAt) > 120 { recoveryCount = 0 }
        lastFailureAt = Date()
        recoveryTask = Task {
            await runRecovery()
            recoveryTask = nil
        }
    }

    private func runRecovery() async {
        while autoRecover, recoveryCount < 4, !Task.isCancelled {
            recoveryCount += 1
            lastFailureAt = Date()
            showToast("播放中断，正在恢复（第 \(recoveryCount) 次）…")
            try? await Task.sleep(for: .seconds(2))
            if Task.isCancelled { return }
            switch recoveryCount {
            case 1:
                await load()
            case 2:
                if let next = nextLineId() {
                    await switchPlayback(qualityId: nil, lineId: next)
                } else {
                    await load()
                }
            case 3:
                await switchPlayback(qualityId: nil, lineId: nil)
            default:
                await load()
            }
            try? await Task.sleep(for: .seconds(3))
            if Task.isCancelled { return }
            if error == nil, engine.failure == nil { return }
        }
        guard autoSwitchStreamer, !Task.isCancelled else {
            if autoRecover { showToast("自动恢复失败，可手动重试或换线路") }
            return
        }
        if let next = recommendations.first(where: { $0.id != current.id && $0.isLive }) {
            recoveryCount = 0
            showToast("已自动换台到 \(next.name)")
            current = next
        } else {
            showToast("自动恢复失败，暂无可换的直播")
        }
    }

    private func nextLineId() -> String? {
        guard let options, options.lines.count > 1 else { return nil }
        let index = options.lines.firstIndex { $0.id == (lineId ?? options.defaultLineId) } ?? 0
        return options.lines[(index + 1) % options.lines.count].id
    }

    // MARK: 定时关闭 / 截图 / 提示

    private func setSleepTimer(minutes: Int) {
        sleepTask?.cancel()
        sleepTask = nil
        guard minutes > 0 else { return }
        showToast("\(minutes) 分钟后自动关闭播放")
        sleepTask = Task {
            try? await Task.sleep(for: .seconds(Double(minutes) * 60))
            guard !Task.isCancelled else { return }
            engine.pause()
            danmakuService.stop()
            sleepMinutes = 0
            showToast("定时关闭已暂停播放")
        }
    }

    private func captureFrame() async {
        guard let image = await engine.currentFrameImage(),
              let data = image.pngData() else {
            showToast("当前画面截不了帧，稍后再试")
            return
        }
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("dtv-\(current.platform.rawValue)-\(current.roomId).png")
        do {
            try data.write(to: url)
            screenshotURL = url
            showScreenshot = true
        } catch {
            showToast("截图保存失败")
        }
    }

    /// 常用表情（unicode + B站表情词），点选插入草稿。
    private static let danmakuEmojis = [
        "😀", "😂", "🤣", "😍", "👍", "👏", "🔥", "❤️", "🎉", "😱",
        "🤔", "😴", "💯", "✨", "[doge]", "[妙啊]", "[打call]", "[OK]",
    ]

    private func sendDanmaku() async {
        guard !sendingDanmaku else { return }
        sendingDanmaku = true
        defer { sendingDanmaku = false }
        do {
            try await danmakuService.sendChat(current, text: danmakuDraft)
            danmakuDraft = ""
            sendStatus = "已发送"
            showSendDanmaku = false
            showToast("弹幕已发送")
        } catch {
            sendStatus = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
        }
    }

    private func showToast(_ text: String) {
        toast = text
        toastTask?.cancel()
        toastTask = Task {
            try? await Task.sleep(for: .seconds(3))
            if !Task.isCancelled { toast = nil }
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
            engine.setVolume(Float(playerVolume))
            if audioOnly { engine.setAudioOnly(true) }
        } catch {
            let detail = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
            self.error = "播放失败：\(detail)"
        }
    }
}

struct DanmakuOverlay: View {
    let messages: [DanmakuMessage]
    @AppStorage("danmakuOpacity") private var opacity = 0.9
    @AppStorage("danmakuFontSize") private var fontSize = 15.0
    @AppStorage("danmakuSpeed") private var speed = 8.0
    @AppStorage("danmakuPosition") private var position = "top"
    @AppStorage("danmakuStyle") private var style = "shadow"
    @AppStorage("danmakuColor") private var colorName = "white"
    @AppStorage("danmakuPowerSave") private var powerSave = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var textColor: Color {
        switch colorName {
        case "yellow": .yellow
        case "cyan": .cyan
        case "pink": .pink
        default: .white
        }
    }
    private var savingPower: Bool {
        powerSave || ProcessInfo.processInfo.isLowPowerModeEnabled
    }

    var body: some View {
        GeometryReader { proxy in
            let laneHeight = fontSize + 10
            let areaHeight: CGFloat = switch position {
            case "full": proxy.size.height * 0.9
            case "bottom": proxy.size.height * 0.35
            default: proxy.size.height * 0.6
            }
            let laneCount = max(3, Int(areaHeight / laneHeight))
            let topOffset: CGFloat = position == "bottom" ? proxy.size.height * 0.6 : 0
            let shown = Array(messages.suffix(savingPower ? 8 : 18))
            TimelineView(.animation(minimumInterval: reduceMotion ? 1 : (savingPower ? 0.5 : nil),
                                    paused: reduceMotion)) { timeline in
                ForEach(shown) { message in
                    let age = timeline.date.timeIntervalSince(message.date)
                    let progress = reduceMotion ? 0.5 : min(max(age / speed, 0), 1)
                    Text(message.content)
                        .font(.system(size: fontSize, weight: .semibold))
                        .foregroundStyle(textColor.opacity(opacity))
                        .shadow(color: style == "none" ? .clear : .black.opacity(0.8),
                                radius: style == "stroke" ? 0 : 2,
                                x: style == "stroke" ? 1 : 0, y: style == "stroke" ? 1 : 0)
                        .lineLimit(1)
                        .fixedSize()
                        .position(x: proxy.size.width * (1.1 - 1.2 * progress),
                                  y: topOffset + laneHeight / 2
                                    + CGFloat(abs(message.id.hashValue) % laneCount) * laneHeight)
                        .opacity(age > speed && !reduceMotion ? 0 : 1)
                }
            }
        }
        .allowsHitTesting(false)
        .clipped()
        .accessibilityHidden(true)
    }
}
