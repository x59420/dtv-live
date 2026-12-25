import AVFoundation
import MediaPlayer
import Observation
import SwiftUI
import UIKit

struct PlayerView: View {
    let streamer: Streamer
    /// 以弹层方式打开（深链 / 粘贴链接）时，导航栏左上角给关闭按钮。
    var modal = false
    @Environment(\.dismiss) private var dismiss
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
    // 播放手势：左半屏上下滑调亮度、右半屏上下滑调系统音量，
    // 双击暂停/播放，单击显隐控件（双击优先，单击等双击判定失败才触发）。
    @State private var videoSize: CGSize = .zero
    @State private var dragAdjust: DragAdjust?
    @State private var adjustIndicator: AdjustIndicator?
    @State private var indicatorTask: Task<Void, Never>?
    @State private var playPauseFlash: Bool?
    @State private var flashTask: Task<Void, Never>?
    @State private var originalBrightness: CGFloat?
    @State private var volumeControl = SystemVolumeControl()

    private enum AdjustKind { case brightness, volume }
    private struct DragAdjust { let kind: AdjustKind; let startValue: CGFloat }
    private struct AdjustIndicator { let kind: AdjustKind; let value: CGFloat }

    init(streamer: Streamer, modal: Bool = false) {
        self.streamer = streamer
        self.modal = modal
        _current = State(initialValue: streamer)
    }

    /// 当前窗口所在屏幕：iOS 26 起 UIScreen.main 废弃，按前台窗口场景取屏。
    private var activeScreen: UIScreen? {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }?.screen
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
        return Array(merged.reversed())
    }
    @State private var recommendations: [Streamer] = []
    @State private var recommendationPage = 0
    @State private var recommendationHasMore = true
    @State private var recommendationLoadingMore = false
    @State private var recommendationLoadMoreError: String?
    @State private var recommendationGeneration = 0

    /// 视频宽高比显式标注类型，免大 body 里三目推断拖慢类型检查。
    private var videoRatio: CGFloat? {
        isFullscreen ? nil : min(max(engine.videoAspect, CGFloat(0.3)), CGFloat(3))
    }

    var body: some View {
        VStack(spacing: 0) {
            videoArea
            if !isFullscreen {
                // 头像块连着播放器固定，不进滚动区：下拉刷新、上下滑推荐时
                // 它都不动，也不会从播放器下方划过去。
                streamerRow
                    .padding(.top, 12)
                if !recommendations.isEmpty {
                    Divider().padding(.horizontal).padding(.top, 12)
                }
                ScrollView {
                    if !recommendations.isEmpty {
                        recommendationGrid
                            .padding(.top, 12)
                            .padding(.bottom, 24)
                    }
                }
                // 下拉只刷新下面同平台推荐，不重拉播放流/弹幕。
                // 内容不够一屏（推荐为空）时也要能下拉重试，故 always 回弹。
                .scrollBounceBehavior(.always)
                .refreshable { await loadRecommendations() }
            } else {
                Color.black.ignoresSafeArea()
            }
        }
        .background(isFullscreen ? Color.black : Color(.systemBackground))
        .ignoresSafeArea(edges: isFullscreen ? .all : [])
        .navigationTitle(current.name)
        .navigationBarTitleDisplayMode(.inline)
        .toolbarVisibility(.hidden, for: .tabBar)
        .toolbar(isFullscreen ? .hidden : .visible, for: .navigationBar)
        .toolbar {
            if modal {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
        .statusBarHidden(isFullscreen)
        .sheet(isPresented: $showSettings) {
            NavigationStack {
                Form {
                    Section("播放") {
                        if let options, options.lines.count > 1 {
                            Picker("线路", selection: lineBinding) {
                                ForEach(options.lines) { line in Text(line.label).tag(line.id) }
                            }
                            .disabled(switching)
                        } else if let line = currentLine {
                            LabeledContent("线路", value: line.label)
                        }
                        Toggle("显示弹幕", isOn: $danmakuEnabled)
                        Toggle("纯音频", isOn: $audioOnly)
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
        .task(id: current.id) { await refreshDouyinRoomInfo() }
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
                                        .frame(width: 44, height: 44)
                                        .contentShape(Rectangle())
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
            CrashLog.log("进播放页 \(current.platform.rawValue) \(current.name)")
            stopTask?.cancel(); scheduleHideControls()
        }
        .onDisappear {
            // 亮度手势只在播放页内生效，离开恢复进页前的系统亮度。
            if let originalBrightness { activeScreen?.brightness = originalBrightness }
            originalBrightness = nil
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
            // 画面层单独一组：单击显隐、双击暂停、上下滑调亮度/音量的手势
            // 只挂在画面这一层。挂到整个 ZStack 上会被外层手势抢走
            // 控件条按钮的点按（实测只有系统 Menu 的画质还能点）。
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
            }
            .contentShape(Rectangle())
            .gesture(
                TapGesture(count: 2).onEnded { doubleTapTogglePlay() }
                    .exclusively(before: TapGesture(count: 1).onEnded {
                        withAnimation { controlsVisible.toggle() }
                        if controlsVisible { scheduleHideControls() }
                    })
            )
            .simultaneousGesture(
                DragGesture(minimumDistance: 12)
                    .onChanged { handleAdjustDrag($0) }
                    .onEnded { _ in endAdjustDrag() }
            )
            if danmakuEnabled, !audioOnly {
                DanmakuOverlay(messages: visibleDanmaku,
                               roomKey: "\(current.platform.rawValue)-\(current.roomId)")
            }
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
                        .glassEffect(.regular, in: Capsule())
                        .padding(.top, 10)
                    Spacer()
                }
                .allowsHitTesting(false)
            }
            if let adjustIndicator {
                VStack(spacing: 8) {
                    Image(systemName: adjustIndicator.kind == .brightness
                          ? "sun.max.fill"
                          : (adjustIndicator.value <= 0 ? "speaker.slash.fill" : "speaker.wave.2.fill"))
                        .font(.title2)
                    Text("\(Int((adjustIndicator.value * 100).rounded()))%")
                        .font(.caption.weight(.semibold))
                    ZStack(alignment: .leading) {
                        Capsule().fill(.white.opacity(0.25)).frame(width: 72, height: 4)
                        Capsule().fill(.white)
                            .frame(width: 72 * adjustIndicator.value, height: 4)
                    }
                }
                .foregroundStyle(.white)
                .padding(.horizontal, 16).padding(.vertical, 12)
                .glassEffect(.regular, in: DTVRadius.rect(DTVRadius.card))
                .allowsHitTesting(false)
            }
            if let playPauseFlash {
                Image(systemName: playPauseFlash ? "play.fill" : "pause.fill")
                    .font(.largeTitle)
                    .foregroundStyle(.white)
                    .padding(22)
                    .glassEffect(.regular, in: Circle())
                    .transition(.opacity.combined(with: .scale(scale: 0.8)))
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
        .aspectRatio(videoRatio, contentMode: .fit)
        .frame(maxWidth: .infinity, maxHeight: isFullscreen ? .infinity : nil)
        .clipped()
        .onGeometryChange(for: CGSize.self, of: { $0.size }, action: { videoSize = $0 })
        .background {
            // 隐藏的系统音量视图：右半屏滑动靠它改系统音量，
            // 在层级里系统就不再弹自己的音量 HUD，只显示上面的指示器。
            SystemVolumeView(control: volumeControl)
                .frame(width: 1, height: 1).opacity(0.01)
                .accessibilityHidden(true)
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
                    noticeRow(notice)
                }
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// 单条礼物/进场/醒目留言提示：醒目留言橙底突出，其余用系统液态玻璃。
    @ViewBuilder
    private func noticeRow(_ notice: DanmakuMessage) -> some View {
        let row = HStack(spacing: 6) {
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
        if notice.kind == .superChat {
            row.glassEffect(.regular.tint(.orange), in: Capsule())
        } else {
            row.glassEffect(.regular, in: Capsule())
        }
    }

    /// 控件条图标按钮：统一 44pt 触控区（HIG 最小点按尺寸）+ 系统图标样式。
    private func barButton(_ title: String, _ systemImage: String,
                           action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Label(title, systemImage: systemImage)
                .labelStyle(.iconOnly)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
    }

    private var controlsBar: some View {
        // 胶囊控件条：图标按钮 44pt 触控区（HIG 最小点按尺寸），间距收紧。
        // 控件条只显示清晰度文字，线路在播放设置里选；
        // 清晰度限宽截断，整条不许被长文字撑出屏幕。
        HStack(spacing: 0) {
            barButton(engine.isPlaying ? "暂停" : "播放",
                      engine.isPlaying ? "pause.fill" : "play.fill") {
                engine.togglePlay()
                scheduleHideControls()
            }
            if let line = currentLine, !line.qualities.isEmpty {
                Menu {
                    Picker("画质", selection: qualityBinding) {
                        ForEach(line.qualities) { quality in Text(quality.label).tag(quality.id) }
                    }
                } label: {
                    Text(qualityLabel)
                        .font(.caption.weight(.semibold))
                        .lineLimit(1)
                        .truncationMode(.tail)
                        .frame(maxWidth: 76)
                        .frame(height: 44)
                        .contentShape(Rectangle())
                }
                .layoutPriority(1)
                .disabled(switching)
            }
            Spacer(minLength: 4)
            barButton("发弹幕", "paperplane") {
                showSendDanmaku = true
                scheduleHideControls()
            }
            barButton(danmakuEnabled ? "关弹幕" : "开弹幕",
                      danmakuEnabled ? "captions.bubble.fill" : "captions.bubble") {
                danmakuEnabled.toggle()
                scheduleHideControls()
            }
            // 小窗：只有 VLC（FLV）这条走视频通话小窗能手动起；
            // HLS 的 AVPlayerViewController 是离开应用时自动小窗，
            // 这里不放一颗点了没反应的按钮。
            if engine.kind == .vlc {
                barButton("小窗", "pip") { engine.startPiP() }
            }
            barButton("播放设置", "slider.horizontal.3") { showSettings = true }
            barButton(isFullscreen ? "退出全屏" : "全屏",
                      isFullscreen ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right") {
                setFullscreen(!isFullscreen)
                scheduleHideControls()
            }
        }
        .foregroundStyle(.white)
        .frame(height: 44)
        .padding(.horizontal, 6)
        .glassEffect(.regular, in: Capsule())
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
                    .buttonStyle(.glassProminent).controlSize(.small)
            case .following:
                Button("已关注", systemImage: "heart.fill") { library.cycleFollowState(current) }
                    .buttonStyle(.glass).controlSize(.small)
            case .special:
                Button("特别关注", systemImage: "star.fill") { library.cycleFollowState(current) }
                    .buttonStyle(.glass).controlSize(.small)
            }
        }
        .padding(12)
        .background(Color(.secondarySystemGroupedBackground),
                    in: DTVRadius.rect(DTVRadius.card))
        .padding(.horizontal)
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
                        .onAppear {
                            if item.id == recommendations.last?.id {
                                Task { await loadMoreRecommendations() }
                            }
                        }
                }
            }
            if recommendationLoadingMore {
                ProgressView().frame(maxWidth: .infinity)
            } else if recommendationLoadMoreError != nil {
                Button("加载更多失败，点按重试") { Task { await loadMoreRecommendations() } }
                    .buttonStyle(.glass).controlSize(.small)
                    .frame(maxWidth: .infinity)
            }
        }
        .padding(.horizontal)
    }

    private func doubleTapTogglePlay() {
        // 播放失败时双击不切播放状态，避免把失败态切成假播放。
        guard engine.failure == nil, error == nil else { return }
        engine.togglePlay()
        flashTask?.cancel()
        withAnimation(.easeOut(duration: 0.15)) { playPauseFlash = engine.isPlaying }
        flashTask = Task {
            try? await Task.sleep(for: .seconds(0.6))
            if !Task.isCancelled { withAnimation { playPauseFlash = nil } }
        }
        // 暂停时控件常驻，恢复播放后照常自动隐藏。
        withAnimation { controlsVisible = true }
        if engine.isPlaying { scheduleHideControls() } else { hideTask?.cancel() }
    }

    private func handleAdjustDrag(_ value: DragGesture.Value) {
        guard videoSize.width > 0 else { return }
        let range = max(videoSize.height, 160)
        if dragAdjust == nil {
            // 先确认是上下滑再锁定调哪一个，横滑不误调。
            guard abs(value.translation.height) > abs(value.translation.width) else { return }
            let kind: AdjustKind = value.startLocation.x < videoSize.width / 2 ? .brightness : .volume
            let current: CGFloat = kind == .brightness
                ? (activeScreen?.brightness ?? 0.5)
                : CGFloat(AVAudioSession.sharedInstance().outputVolume)
            if kind == .brightness, originalBrightness == nil {
                originalBrightness = activeScreen?.brightness
            }
            // 锁定前手指已经滑了一段，把这段算进起点，数值不跳。
            dragAdjust = DragAdjust(kind: kind,
                                    startValue: current + value.translation.height / range)
        }
        guard let dragAdjust else { return }
        let newValue = min(max(dragAdjust.startValue - value.translation.height / range, 0), 1)
        switch dragAdjust.kind {
        case .brightness: activeScreen?.brightness = newValue
        case .volume: volumeControl.setVolume(Float(newValue))
        }
        indicatorTask?.cancel()
        adjustIndicator = AdjustIndicator(kind: dragAdjust.kind, value: newValue)
    }

    private func endAdjustDrag() {
        dragAdjust = nil
        indicatorTask?.cancel()
        indicatorTask = Task {
            try? await Task.sleep(for: .seconds(0.8))
            if !Task.isCancelled { withAnimation { adjustIndicator = nil } }
        }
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
        // 方向没变就不发请求：重复/退后台时发 requestGeometryUpdate 容易踩
        // UIKit 的场景断言。只在真的换方向、且场景在前台时才动。
        guard AppDelegate.orientationMask != mask else { return }
        AppDelegate.orientationMask = mask
        for scene in UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }) {
            guard scene.activationState == .foregroundActive else { continue }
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

    /// 首次进房和下拉刷新共用：重拉同平台第一页随机排，
    /// 下拉能刷到新开播/换一批；之后滑到底逐页无限加载。
    /// 刷新失败（拿不到新数据）保留旧推荐，不把已显示的推荐清掉；
    /// 刷新途中切了房间则丢弃这次结果，避免旧房间的推荐盖掉新房间的。
    private func loadRecommendations() async {
        recommendationGeneration += 1
        let generation = recommendationGeneration
        recommendationLoadingMore = false
        let target = current
        guard let batch = try? await PlatformService.shared.home(target.platform, page: 1) else { return }
        guard generation == recommendationGeneration, current.id == target.id else { return }
        let candidates = deduplicatedRecommendations(batch, excluding: target)
        guard !candidates.isEmpty else {
            if recommendations.isEmpty { recommendationHasMore = false }
            return
        }
        recommendations = candidates.shuffled()
        recommendationPage = 1
        recommendationHasMore = true
        recommendationLoadMoreError = nil
    }

    /// 滑到底自动加载下一页同平台推荐，去重后追加；
    /// 某页拿不到新房间（空页或全是已显示的，如不分页的推荐流）就停，
    /// 不再反复请求。加载途中切房间/下拉刷新则丢弃这次结果。
    private func loadMoreRecommendations() async {
        guard recommendationHasMore, !recommendationLoadingMore, !recommendations.isEmpty else { return }
        let generation = recommendationGeneration
        let target = current
        let nextPage = recommendationPage + 1
        recommendationLoadingMore = true
        defer { if generation == recommendationGeneration { recommendationLoadingMore = false } }
        do {
            let batch = try await PlatformService.shared.home(target.platform, page: nextPage)
            guard generation == recommendationGeneration, current.id == target.id else { return }
            let known = Set(recommendations.map(\.id))
            let fresh = deduplicatedRecommendations(batch, excluding: target)
                .filter { !known.contains($0.id) }
            recommendations += fresh.shuffled()
            recommendationPage = nextPage
            recommendationHasMore = !batch.isEmpty && !fresh.isEmpty
            recommendationLoadMoreError = nil
        } catch {
            guard generation == recommendationGeneration, current.id == target.id else { return }
            recommendationLoadMoreError = error.localizedDescription
        }
    }

    private func deduplicatedRecommendations(_ batch: [Streamer], excluding target: Streamer) -> [Streamer] {
        var seen = Set<String>()
        return batch.filter {
            $0.id != target.id && !$0.roomId.isEmpty && seen.insert($0.id).inserted
        }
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

    /// 抖音进房刷新真实主播信息：深链/链接直达和旧关注条目带的是
    /// 占位名「抖音主播」、占位标题「直播中」、无头像，进房后用
    /// enter 接口的 room.owner 纠正头像块和导航标题，并回写
    /// 关注/置顶/最近，灵动岛/锁屏信息也跟着更新。只动抖音。
    private func refreshDouyinRoomInfo() async {
        guard current.platform == .douyin else { return }
        let roomKey = current.id
        guard let info = try? await DouyinService.shared.fetchEnter(
            webRid: current.roomId, retryWhenNoStream: false),
              info.hasRoomInfo, current.id == roomKey else { return }
        var updated = current
        if let name = info.anchorName, !name.isEmpty { updated.name = name }
        if let title = info.title, !title.isEmpty { updated.title = title }
        if let avatar = info.avatarURL.flatMap(URL.init(string:)) { updated.avatarURL = avatar }
        if let cover = info.coverURL.flatMap(URL.init(string:)) { updated.coverURL = cover }
        if let viewers = info.viewerCountStr {
            let count = DouyinService.parseViewerCount(viewers)
            if count > 0 { updated.viewers = count }
        }
        updated.isLive = info.isLive
        guard updated != current else { return }
        current = updated
        library.updateSnapshot(updated)
        engine.updateStreamerInfo(updated)
    }

    /// 任务取消（切房间/退出页面）引起的失败不是播放错误，不能弹错误、
    /// 更不能触发自愈循环（否则页面走了还在后台反复取流起播）。
    private func isCancellation(_ error: Error) -> Bool {
        if error is CancellationError { return true }
        if let urlError = error as? URLError, urlError.code == .cancelled { return true }
        return Task.isCancelled
    }

    private func load() async {
        library.record(current)
        error = nil
        if danmakuEnabled { danmakuService.start(current) }
        do {
            let fetched = try await PlaybackService.shared.fetchOptions(current)
            if Task.isCancelled { return }
            options = fetched
            await switchPlayback(qualityId: fetched.defaultQualityId, lineId: fetched.defaultLineId)
        } catch {
            if isCancellation(error) { return }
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
                if isCancellation(error) { return }
                resolved = try await PlaybackService.shared.resolve(
                    current, qualityId: nil, lineId: nil)
            }
            if Task.isCancelled { return }
            qualityId = resolved.qualityId ?? newQualityId
            lineId = resolved.lineId ?? newLineId
            error = nil
            engine.play(resolved, streamer: current)
            if audioOnly { engine.setAudioOnly(true) }
        } catch {
            if isCancellation(error) { return }
            let detail = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
            self.error = "播放失败：\(detail)"
        }
    }
}

/// 弹幕轨道调度：新弹幕进场时预订轨道和出发时间，轨道入口没空就排队
/// 等待（出发时间顺延），排队超过上限直接丢弃新来的。已经出发的弹幕
/// 永远飘完整程，不会被新弹幕顶掉——旧实现只显示最后 18 条
/// （suffix(18)），新弹幕一来就把还在飘的旧弹幕挤出窗口，且轨道按
/// id 哈希随机分，同轨道会重叠。全部弹幕同速（速度只随画面宽度变），
/// 同轨道只要入口间隔够就不会追尾。
@MainActor
@Observable
final class DanmakuScheduler {
    struct Item: Identifiable {
        let id: UUID
        var content: String
        let lane: Int
        /// 预订出发时刻（排队时在未来），到点才从右边缘进场。
        let start: Date
        let textWidth: CGFloat
        /// 过了这个时刻必已飘出画面，可清理（留了旋转变窄的余量）。
        let expiry: Date
    }

    private(set) var items: [Item] = []
    private var seen: Set<UUID> = []
    /// 每条轨道入口下次空闲的时刻：上一条的尾巴完全进场并留出间隔后。
    private var laneReadyAt: [Date] = []

    /// 换房间/重新出现时清掉旧弹幕，现有消息只标记已见、不重播，
    /// 避免一进房就把历史弹幕成批刷上屏。
    func reset(seenMessages: [DanmakuMessage]) {
        items = []
        laneReadyAt = []
        seen = Set(seenMessages.map(\.id))
    }

    func ingest(_ messages: [DanmakuMessage], width: CGFloat, laneCount: Int,
                fontSize: Double, speed: Double, savingPower: Bool) {
        let now = Date()
        prune(now: now)
        let lanes = max(1, savingPower ? min(laneCount, 4) : laneCount)
        if laneReadyAt.count != lanes {
            // 轨道数随画面高度/位置设置变化：保留已有轨道的空闲时刻，
            // 新增轨道立即可用，被砍掉的轨道上已出发弹幕照常飘完。
            laneReadyAt = (0..<lanes).map { $0 < laneReadyAt.count ? laneReadyAt[$0] : .distantPast }
        }
        let velocity = max(width, 1) * 1.2 / CGFloat(max(speed, 1))
        // 排队上限：等太久的弹幕已经过时，丢新来的也不顶旧的。
        let maxWait = savingPower ? 2.5 : min(max(speed * 0.6, 3), 6)
        let gap: CGFloat = 40
        for message in messages {
            if seen.contains(message.id) {
                // 合并相同弹幕时 ×n 会变：只更新文字，不重新排队；
                // 宽度按首次进场算，gap 余量足够吸收 ×n 的增宽。
                if let index = items.firstIndex(where: { $0.id == message.id }),
                   items[index].content != message.content {
                    items[index].content = message.content
                }
                continue
            }
            seen.insert(message.id)
            // 选入口最早空闲的轨道；都空闲时选最久没用的，摊开分布。
            guard let lane = laneReadyAt.indices.min(by: { laneReadyAt[$0] < laneReadyAt[$1] })
            else { continue }
            let start = max(now, laneReadyAt[lane])
            guard start.timeIntervalSince(now) <= maxWait else { continue }
            let textWidth = Self.measure(message.content, fontSize: fontSize)
            items.append(Item(id: message.id, content: message.content, lane: lane,
                              start: start, textWidth: textWidth,
                              expiry: start.addingTimeInterval(
                                Double(width + textWidth) / Double(velocity) + 2)))
            laneReadyAt[lane] = start.addingTimeInterval(Double(textWidth + gap) / Double(velocity))
        }
        if seen.count > 600 {
            seen = Set(messages.map(\.id)).union(items.map(\.id))
        }
    }

    func prune(now: Date) {
        items.removeAll { $0.expiry <= now }
    }

    private static func measure(_ text: String, fontSize: Double) -> CGFloat {
        let font = UIFont.systemFont(ofSize: CGFloat(fontSize), weight: .semibold)
        return (text as NSString).size(withAttributes: [.font: font]).width
    }
}

struct DanmakuOverlay: View {
    let messages: [DanmakuMessage]
    let roomKey: String
    @State private var scheduler = DanmakuScheduler()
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
            let laneHeight = CGFloat(min(max(fontSize, 11), 24)) + 10
            let areaHeight: CGFloat = switch position {
            case "full": proxy.size.height * 0.9
            case "bottom": proxy.size.height * 0.35
            default: proxy.size.height * 0.6
            }
            let laneCount = areaHeight.isFinite && laneHeight > 0 ? min(max(3, Int(areaHeight / laneHeight)), 12) : 3
            let topOffset: CGFloat = position == "bottom" ? proxy.size.height * 0.6 : 0
            let velocity = max(proxy.size.width, 1) * 1.2 / CGFloat(min(max(speed, 4), 14))
            TimelineView(.animation(minimumInterval: reduceMotion ? 1 : (savingPower ? 0.5 : nil),
                                    paused: reduceMotion)) { timeline in
                if reduceMotion {
                    // 减少动态效果时不飘屏：静态列最近几条，一轨道一条。
                    let staticShown = Array(messages.suffix(laneCount))
                    ForEach(staticShown) { message in
                        let index = staticShown.firstIndex(where: { $0.id == message.id }) ?? 0
                        danmakuText(message.content)
                            .position(x: proxy.size.width / 2,
                                      y: topOffset + laneHeight / 2 + CGFloat(index) * laneHeight)
                    }
                } else {
                    ForEach(scheduler.items) { item in
                        let age = timeline.date.timeIntervalSince(item.start)
                        // 头部从右边缘外进场，尾巴完全出左边缘才算飘完；
                        // age<0 是还在排队等轨道，不显示。
                        let centerX = proxy.size.width + item.textWidth / 2 - velocity * CGFloat(age)
                        if age >= 0, centerX + item.textWidth / 2 > 0 {
                            danmakuText(item.content)
                                .position(x: centerX,
                                          y: topOffset + laneHeight / 2
                                            + CGFloat(item.lane % laneCount) * laneHeight)
                        }
                    }
                }
            }
            .onAppear {
                scheduler.reset(seenMessages: messages)
                scheduler.ingest(messages, width: proxy.size.width, laneCount: laneCount,
                                 fontSize: fontSize, speed: speed, savingPower: savingPower)
            }
            .onChange(of: roomKey) {
                scheduler.reset(seenMessages: messages)
            }
            .onChange(of: messages.map(\.id)) {
                scheduler.ingest(messages, width: proxy.size.width, laneCount: laneCount,
                                 fontSize: fontSize, speed: speed, savingPower: savingPower)
            }
            .task(id: roomKey) {
                // 没新弹幕时也要清掉飘完的，免得静默房间里堆着过期项逐帧重绘。
                while !Task.isCancelled {
                    try? await Task.sleep(for: .seconds(1))
                    scheduler.prune(now: Date())
                }
            }
        }
        .allowsHitTesting(false)
        .clipped()
        .accessibilityHidden(true)
    }

    private func danmakuText(_ content: String) -> some View {
        Text(content)
            .font(.system(size: CGFloat(fontSize), weight: .semibold))
            .foregroundStyle(textColor.opacity(opacity))
            .shadow(color: style == "none" ? .clear : .black.opacity(0.8),
                    radius: style == "stroke" ? 0 : 2,
                    x: style == "stroke" ? 1 : 0, y: style == "stroke" ? 1 : 0)
            .lineLimit(1)
            .fixedSize()
    }
}

/// 系统音量控制：持有隐藏的 MPVolumeView，滑动时改它的 slider，
/// 系统音量随之变化且不弹系统 HUD。引用不进观察状态，不触发重绘。
/// 标 @MainActor：里面碰的是 UIKit（slider 的 setValue/sendActions），
/// 之前是普通类，Swift 6 下报「非隔离上下文访问主线程属性」告警。
@MainActor
final class SystemVolumeControl {
    weak var volumeView: MPVolumeView?

    func setVolume(_ value: Float) {
        guard let slider = volumeView?.subviews.compactMap({ $0 as? UISlider }).first
        else { return }
        slider.setValue(min(max(value, 0), 1), animated: false)
        slider.sendActions(for: .valueChanged)
    }
}

struct SystemVolumeView: UIViewRepresentable {
    let control: SystemVolumeControl

    func makeUIView(context: Context) -> MPVolumeView {
        let view = MPVolumeView(frame: .zero)
        view.showsRouteButton = false
        control.volumeView = view
        return view
    }

    func updateUIView(_ uiView: MPVolumeView, context: Context) {
        control.volumeView = uiView
    }
}
