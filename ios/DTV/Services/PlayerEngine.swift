@preconcurrency import ActivityKit
import DTVShared
import AVFoundation
import AVKit
import Observation
import Combine
import MediaPlayer
import SwiftUI
#if canImport(VLCKit)
import VLCKit
#endif

/// 播放内核切换：HLS 走 AVPlayer（系统 PiP），FLV 走 VLCKit（libVLC，SPM 官方包）。
/// 选 VLCKit 不选 KSPlayer 的原因：KSPlayer 默认 GPL 且其二进制版不含 iOS 真机切片；
/// VLCKit 官方 SPM（4.0.0-a22 起，LGPL-2.1）有 iOS 切片。见 project.yml。
@MainActor
@Observable
final class PlayerEngine {
    enum Kind: String {
        case avPlayer = "AVPlayer"
        case vlc = "VLCKit"
    }

    private(set) var kind: Kind = .avPlayer
    private(set) var avPlayer: AVPlayer?
    private(set) var note: String?
    private(set) var failure: String?
    private(set) var isPlaying = false
    /// 视频实际宽高比（竖屏直播不裁切），拿到尺寸后更新。
    private(set) var videoAspect: CGFloat = 16 / 9
    private var streamer: Streamer?
    /// 当前正在播放的房间 id（streamer.id）。灵动岛/锁屏点回应用时
    /// RootView 靠它认出「就是正在播的这个」，直接回到原播放页，
    /// 不再用占位主播叠一个新播放页。stop 时清掉。
    static var activeRoomKey: String?
    private var statusTask: Task<Void, Never>?
    private var pendingVLC: ResolvedPlayback?
    private weak var vlcView: UIView?
    private var pipController: AVPictureInPictureController?
    private var pipContentView: UIView?
    private var pipContentVC: AVPictureInPictureVideoCallViewController?
    private var pipDrawableView: UIView?
    private var pipDelegateStorage: PiPDelegate?
    private weak var pipSourceView: UIView?
    private var watchdogTask: Task<Void, Never>?
    @ObservationIgnored private var artwork: MPMediaItemArtwork?
    @ObservationIgnored private var artworkStreamerId: String?
    /// 灵动岛头像本地文件（App Group 共享区），下载完经 ContentState
    /// 推给活动；Widget 扩展拉不到网络图，只能读本地文件。
    @ObservationIgnored private var liveActivityAvatarFileName: String?
    @ObservationIgnored private var liveActivityAvatarStreamerId: String?
    @ObservationIgnored private var wasPlayingBeforeInterruption = false
    // Activity 不是 Sendable，捕获进 Task 跨并发域会报 sending 数据竞争。
    // 本类整体 @MainActor，此属性只在主线程读写，update/end 本身由
    // ActivityKit 内部同步，故标 nonisolated(unsafe) 放行发送。
    @ObservationIgnored nonisolated(unsafe) private var liveActivity: Activity<PlaybackActivityAttributes>?
    #if canImport(VLCKit)
    private(set) var vlcPlayer: VLCMediaPlayer?
    #endif

    var vlcAvailable: Bool {
        #if canImport(VLCKit)
        return true
        #else
        return false
        #endif
    }

    func play(_ resolved: ResolvedPlayback, streamer: Streamer? = nil) {
        CrashLog.log("起播 \(streamer?.platform.rawValue ?? "?") \(streamer?.name ?? "") FLV=\(resolved.isFLV)")
        if let streamer {
            self.streamer = streamer
            Self.activeRoomKey = streamer.id
        }
        setupRemoteCommands()
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .moviePlayback)
        try? session.setActive(true)

        if resolved.isFLV, vlcAvailable {
            playWithVLC(resolved)
        } else {
            if resolved.isFLV {
                note = "VLCKit 未链接，FLV 暂用 AVPlayer 兜底（大概率播不了）"
            } else {
                note = nil
            }
            playWithAVPlayer(resolved)
        }
        isPlaying = true
        updateNowPlaying()
    }

    private func playWithAVPlayer(_ resolved: ResolvedPlayback) {
        CrashLog.log("起播内核 AVPlayer")
        #if canImport(VLCKit)
        vlcPlayer?.stop()
        #endif
        kind = .avPlayer
        let asset = AVURLAsset(url: resolved.url, options: [
            "AVURLAssetHTTPHeaderFieldsKey": resolved.headers,
        ])
        failure = nil
        let item = AVPlayerItem(asset: asset)
        statusTask?.cancel()
        statusTask = Task { [weak self] in
            for await status in item.publisher(for: \.status).values {
                if status == .failed {
                    self?.failure = item.error?.localizedDescription ?? "播放失败（解码或线路问题）"
                    self?.note = "播放失败，可在播放设置换线路/画质"
                }
            }
        }
        if let avPlayer {
            avPlayer.replaceCurrentItem(with: item)
        } else {
            avPlayer = AVPlayer(playerItem: item)
        }
        avPlayer?.play()
        isPlaying = true
        observeAVSize(item)
        startAVWatchdog(item)
    }

    private func playWithVLC(_ resolved: ResolvedPlayback) {
        #if canImport(VLCKit)
        CrashLog.log("起播内核 VLCKit")
        avPlayer?.pause()
        kind = .vlc
        note = nil
        failure = nil
        let player = vlcPlayer ?? VLCMediaPlayer()
        vlcPlayer = player
        player.delegate = vlcDelegate
        // 两段式：drawable 还没绑时先存 pending，视图绑好再真正 play，
        // 否则 libVLC 无 drawable 启动 vout，斗鱼/虎牙 FLV 有声无画。
        if player.drawable == nil {
            pendingVLC = resolved
            return
        }
        startVLC(resolved)
        #endif
    }

    #if canImport(VLCKit)
    @ObservationIgnored private var vlcDelegateStorage: VLCDelegate?
    private var vlcDelegate: VLCDelegate {
        if let vlcDelegateStorage { return vlcDelegateStorage }
        let delegate = VLCDelegate(engine: self)
        vlcDelegateStorage = delegate
        return delegate
    }
    final class VLCDelegate: NSObject, VLCMediaPlayerDelegate {
        weak var engine: PlayerEngine?
        init(engine: PlayerEngine) { self.engine = engine }
        /// 签名照 VLCKit 头文件：`- (void)mediaPlayerStateChanged:(VLCMediaPlayerState)newState`。
        /// 旧写法把参数写成 Notification，只是「近似匹配」，这个回调从来没被调过
        /// （VLC 出错不上报），编译器还一直告警。VLCKit 默认在 libVLC 自己的线程
        /// 回调，所以这里只读状态、再切主执行器上报。
        func mediaPlayerStateChanged(_ newState: VLCMediaPlayerState) {
            guard newState == .error else { return }
            // 先取出 engine 再进 Task，避免把非 Sendable 的 delegate(self)
            // 发送进 @MainActor 闭包（sending 'self' risks data races）。
            let engine = engine
            Task { @MainActor in
                engine?.reportFailure("播放失败（线路或解码问题），可在播放设置换线路")
            }
        }
    }
    func reportFailure(_ message: String) { failure = message; note = message }

    private func startVLC(_ resolved: ResolvedPlayback) {
        guard let player = vlcPlayer else { return }
        guard let media = VLCMedia(url: resolved.url) else { note = "FLV 地址无效"; return }
        if let ua = resolved.headers["User-Agent"] { media.addOption(":http-user-agent=\(ua)") }
        if let referer = resolved.headers["Referer"] { media.addOption(":http-referrer=\(referer)") }
        if let cookie = resolved.headers["Cookie"] { media.addOption(":http-cookie=\(cookie)") }
        media.addOption(":network-caching=1500")
        media.addOption(":live-caching=1500")
        media.addOption(":clock-jitter=0")
        media.addOption(":http-continuous")
        player.stop()
        player.media = media
        player.play()
        isPlaying = true
        startWatchdog()
    }

    /// 无画面看门狗：每秒查视频尺寸，拿到即更新宽高比（全屏方向靠它
    /// 区分竖屏/横屏流，不能等 10 秒）；10 秒仍无尺寸判定黑屏提示换线。
    private func startWatchdog() {
        watchdogTask?.cancel()
        watchdogTask = Task { [weak self] in
            for _ in 0..<10 {
                try? await Task.sleep(for: .seconds(1))
                guard let self, !Task.isCancelled, self.kind == .vlc,
                      let player = self.vlcPlayer else { return }
                let size = player.videoSize
                if size.width > 0, size.height > 0 {
                    // 宽高比异常（0/NaN）会让 SwiftUI aspectRatio 布局崩，
                    // 只接受合理范围，竖屏流约 0.56、横屏约 1.78。
                    self.videoAspect = min(max(size.width / size.height, 0.3), 3)
                    return
                }
            }
            guard let self, !Task.isCancelled, self.kind == .vlc,
                  let player = self.vlcPlayer, player.isPlaying else { return }
            self.failure = "长时间无画面，可在播放设置换线路"
            self.note = self.failure
        }
    }
    #endif

    /// VLC 必须先有 drawable 再 play；视图晚于 play 创建时在这里补绑定并重播，
    /// 否则斗鱼/虎牙 FLV 只有声音没画面（黑屏）。
    func attachVLC(_ view: UIView) {
        if view !== pipDrawableView {
            vlcView = view
            prepareFLVPiP(sourceView: view)
            if pipController == nil {
                // 视图还没上屏时上面会跳过，下一帧补建（自动小窗靠预建）。
                DispatchQueue.main.async { [weak self, weak view] in
                    guard let self, let view, self.vlcView === view else { return }
                    self.prepareFLVPiP(sourceView: view)
                }
            }
            // PiP 进行中 SwiftUI 更新别把 drawable 从小窗抢回播放页。
            if pipController?.isPictureInPictureActive == true { return }
        }
        #if canImport(VLCKit)
        guard let player = vlcPlayer else { return }
        let isNewDrawable = (player.drawable as? UIView) !== view
        if isNewDrawable { player.drawable = view }
        if let pending = pendingVLC {
            pendingVLC = nil
            startVLC(pending)
        } else if isNewDrawable, player.media != nil, isPlaying {
            // drawable 换了新 view：强制重播让 vout 建在新 view 上。
            // 必须带 isPlaying：stop() 里关小窗会再走一次 attach，
            // 没有这个条件会在停播后又被重新起播（退出播放页还出声）。
            let media = player.media
            player.stop()
            player.media = media
            player.play()
            startWatchdog()
        }
        #endif
    }

    func togglePlay() {
        if isPlaying { pause() } else { resume() }
    }
    func resume() {
        try? AVAudioSession.sharedInstance().setActive(true)
        switch kind {
        case .avPlayer: avPlayer?.play()
        case .vlc:
            #if canImport(VLCKit)
            vlcPlayer?.play()
            #endif
        }
        isPlaying = true
        updateNowPlaying()
    }
    /// HLS 无画面看门狗：12 秒仍无视频尺寸或未进入播放，判失败触发自动恢复/换线，
    /// 不再无限黑屏转圈。
    private func startAVWatchdog(_ item: AVPlayerItem) {
        watchdogTask?.cancel()
        watchdogTask = Task { [weak self] in
            try? await Task.sleep(for: .seconds(12))
            guard let self, !Task.isCancelled, self.kind == .avPlayer,
                  self.avPlayer?.currentItem === item else { return }
            if item.presentationSize.width > 0, self.avPlayer?.timeControlStatus == .playing { return }
            if item.status == .failed { return }
            self.failure = "长时间无画面，可在播放设置换线路"
            self.note = self.failure
        }
    }
    private func observeAVSize(_ item: AVPlayerItem) {
        Task { [weak self] in
            for await size in item.publisher(for: \.presentationSize).values {
                guard let self, size.width > 0, size.height > 0 else { continue }
                self.videoAspect = min(max(size.width / size.height, 0.3), 3)
            }
        }
    }
    /// 同一房间的主播信息被纠正（抖音进房刷新名字/标题/头像）时
    /// 同步过来，锁屏 Now Playing 和灵动岛一起更新，不重起播放。
    func updateStreamerInfo(_ updated: Streamer) {
        guard streamer?.id == updated.id else { return }
        streamer = updated
        updateNowPlaying()
    }

    /// 锁屏/控制中心正在播放信息与远程控制，两种内核一致。
    private func updateNowPlaying() {
        guard let streamer else { return }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: streamer.title.isEmpty ? streamer.name : streamer.title,
            MPMediaItemPropertyArtist: "\(streamer.name) · \(streamer.platform.rawValue)",
            MPNowPlayingInfoPropertyIsLiveStream: true,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        if let artwork { info[MPMediaItemPropertyArtwork] = artwork }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
        MPNowPlayingInfoCenter.default().playbackState = isPlaying ? .playing : .paused
        syncLiveActivity(streamer)
        fetchArtworkIfNeeded(streamer)
        fetchLiveActivityAvatarIfNeeded(streamer)
    }
    /// 锁屏/灵动岛封面：优先封面图，没有用头像；每个主播只拉一次。
    private func fetchArtworkIfNeeded(_ streamer: Streamer) {
        guard artworkStreamerId != streamer.id,
              let url = streamer.coverURL ?? streamer.avatarURL else { return }
        artworkStreamerId = streamer.id
        artwork = nil
        Task { [weak self] in
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let image = UIImage(data: data) else { return }
            guard let self, self.artworkStreamerId == streamer.id,
                  image.size.width > 0, image.size.height > 0 else { return }
            CrashLog.log("封面图拉到 \(Int(image.size.width))x\(Int(image.size.height))")
            // 缩到 512 内再给系统：原图过大/异常尺寸时 Now Playing
            // 封面处理可能陷阱崩溃，锁屏/灵动岛也用不上大图。
            let scale = min(1, 512 / max(image.size.width, image.size.height))
            // 极端宽高比缩完可能不足 1 像素：UIGraphicsImageRenderer 尺寸
            // 必须至少 1x1，否则拿到的图无效。
            let target = CGSize(width: max(image.size.width * scale, 1),
                                height: max(image.size.height * scale, 1))
            let resized = UIGraphicsImageRenderer(size: target).image { _ in
                image.draw(in: CGRect(origin: .zero, size: target))
            }
            self.artwork = Self.makeArtwork(resized, bounds: target)
            CrashLog.log("锁屏封面已设")
            self.updateNowPlaying()
        }
    }
    /// Now Playing 封面的 requestHandler 由系统（MediaPlayer）在后台队列回调。
    /// Swift 6 下在 @MainActor 里写的闭包会继承主线程隔离，系统一回调就
    /// dispatch_assert_queue 断言失败直接 SIGTRAP 闪退（起播必崩）。
    /// 必须在 nonisolated 函数里建这个闭包，它才不会被绑到主执行器上。
    nonisolated private static func makeArtwork(_ image: UIImage,
                                                bounds: CGSize) -> MPMediaItemArtwork {
        MPMediaItemArtwork(boundsSize: bounds) { _ in image }
    }

    private var remoteConfigured = false
    private func setupRemoteCommands() {
        guard !remoteConfigured else { return }
        remoteConfigured = true
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.addTarget(handler: Self.remoteHandler { [weak self] in self?.resume() })
        center.pauseCommand.addTarget(handler: Self.remoteHandler { [weak self] in self?.pause() })
        center.togglePlayPauseCommand.addTarget(handler: Self.remoteHandler { [weak self] in self?.togglePlay() })
        // 直播没有切歌/进度，关掉免得锁屏出现点了没反应的按钮。
        center.nextTrackCommand.isEnabled = false
        center.previousTrackCommand.isEnabled = false
        center.changePlaybackPositionCommand.isEnabled = false
        center.seekForwardCommand.isEnabled = false
        center.seekBackwardCommand.isEnabled = false
        let nc = NotificationCenter.default
        // 灵动岛播放/暂停按钮（LiveActivityIntent 在主应用进程发通知）。
        nc.addObserver(forName: .dtvTogglePlayback, object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.togglePlay() }
        }
        // 后台播放开关关时切后台暂停；开时靠 audio 后台模式 + 播放会话续播
        // （小窗自动开启时画面进 PiP，声音同样不断）。
        nc.addObserver(forName: UIApplication.didEnterBackgroundNotification,
                       object: nil, queue: .main) { [weak self] _ in
            let backgroundPlay = UserDefaults.standard.object(forKey: "backgroundPlay") as? Bool ?? true
            if !backgroundPlay { Task { @MainActor in self?.pause() } }
        }
        // 来电/Siri 等音频中断：中断结束且系统建议恢复时自动续播。
        nc.addObserver(forName: AVAudioSession.interruptionNotification,
                       object: nil, queue: .main) { [weak self] note in
            guard let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: raw) else { return }
            let optionsRaw = note.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
            let shouldResume = AVAudioSession.InterruptionOptions(rawValue: optionsRaw)
                .contains(.shouldResume)
            let began = type == .began
            let ended = type == .ended
            Task { @MainActor in
                guard let self else { return }
                if began {
                    self.wasPlayingBeforeInterruption = self.isPlaying
                    if self.isPlaying {
                        self.isPlaying = false
                        self.updateNowPlaying()
                    }
                } else if ended {
                    if shouldResume, self.wasPlayingBeforeInterruption { self.resume() }
                    self.wasPlayingBeforeInterruption = false
                }
            }
        }
    }

    /// MPRemoteCommand 的回调同样可能被系统在非主线程触发。闭包在
    /// nonisolated 函数里建，回调里再切回主执行器执行实际动作；
    /// 直接在 @MainActor 里写会继承隔离，后台回调时撞断言闪退。
    nonisolated private static func remoteHandler(
        _ action: @escaping @MainActor () -> Void
    ) -> (MPRemoteCommandEvent) -> MPRemoteCommandHandlerStatus {
        { _ in
            Task { @MainActor in action() }
            return .success
        }
    }

    /// 当前活动状态：播放状态 + 已下载好的头像文件名（头像还没
    /// 下载完时为 nil，下载完再 update 一次，头像就出现了）。
    private func currentLiveActivityState() -> PlaybackActivityAttributes.ContentState {
        let fileName = streamer.map { liveActivityAvatarStreamerId == Self.liveActivityAvatarKey($0) } == true
            ? liveActivityAvatarFileName : nil
        return .init(isPlaying: isPlaying, avatarFileName: fileName)
    }

    /// 灵动岛头像：主应用下载头像（没有用封面），中心裁方、缩到
    /// 120 写进 App Group 共享区，Widget 扩展读本地文件显示。
    /// 每个主播只拉一次；侧载签名没给 App Group 时共享区不可用，
    /// 灵动岛保持人像占位并在日志明说，不假装能显示。
    private static func liveActivityAvatarKey(_ streamer: Streamer) -> String {
        "\(streamer.id)|\(streamer.avatarURL?.absoluteString ?? streamer.coverURL?.absoluteString ?? "")"
    }

    private func fetchLiveActivityAvatarIfNeeded(_ streamer: Streamer) {
        guard liveActivityAvatarStreamerId != Self.liveActivityAvatarKey(streamer),
              let url = streamer.avatarURL ?? streamer.coverURL else { return }
        liveActivityAvatarStreamerId = Self.liveActivityAvatarKey(streamer)
        liveActivityAvatarFileName = nil
        Task { [weak self] in
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let image = UIImage(data: data),
                  image.size.width > 0, image.size.height > 0 else { return }
            guard let self, self.liveActivityAvatarStreamerId == Self.liveActivityAvatarKey(streamer) else { return }
            let side: CGFloat = 120
            let scale = max(side / image.size.width, side / image.size.height)
            let drawn = CGSize(width: image.size.width * scale,
                               height: image.size.height * scale)
            let square = UIGraphicsImageRenderer(size: CGSize(width: side, height: side))
                .image { _ in
                    image.draw(in: CGRect(x: (side - drawn.width) / 2,
                                          y: (side - drawn.height) / 2,
                                          width: drawn.width, height: drawn.height))
                }
            guard let jpeg = square.jpegData(compressionQuality: 0.8) else { return }
            let safeId = streamer.id.map { $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" ? $0 : "_" }
            let fileName = "live-activity-avatar-\(String(safeId)).jpg"
            guard let fileURL = LiveActivityAvatarStore.fileURL(fileName: fileName) else {
                CrashLog.log("灵动岛头像共享区不可用（App Group 未生效）")
                return
            }
            do {
                try jpeg.write(to: fileURL, options: .atomic)
            } catch {
                CrashLog.log("灵动岛头像写共享区失败")
                return
            }
            self.liveActivityAvatarFileName = fileName
            CrashLog.log("灵动岛头像已备好 \(streamer.name)")
            // 活动已建好就直接 update 把头像推过去；还没建（延后
            // 1 秒请求）则请求时 currentLiveActivityState 会带上。
            if self.liveActivityMatches(streamer) {
                self.pushLiveActivity(self.currentLiveActivityState())
            }
        }
    }

    /// 灵动岛/锁屏实时活动：播放时启动，暂停/恢复更新状态，换主播重建，
    /// stop 时结束。侧载签名下系统可能拒绝启动，失败静默（锁屏 Now
    /// Playing 不受影响），真机验。
    private func syncLiveActivity(_ streamer: Streamer) {
        // 崩溃自愈：上次请求灵动岛后没等到成功清除标记就崩了，
        // 本次启动已停用灵动岛（CrashLog.install 里判定），保播放优先。
        guard !UserDefaults.standard.bool(forKey: "liveActivityDisabled"),
              ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        let state = currentLiveActivityState()
        if liveActivityMatches(streamer) {
            pushLiveActivity(state)
            return
        }
        endLiveActivity()
        // 进播放页/起播瞬间同步 request 实时活动，在侧载签名或扩展
        // 未就绪时会把进程带崩；延后一秒、确认还在播这个房间再启动。
        let roomId = streamer.roomId
        let platform = streamer.platform.rawValue
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) { [weak self] in
            guard let self, self.isPlaying,
                  self.streamer?.roomId == roomId,
                  self.streamer?.platform.rawValue == platform,
                  !self.liveActivityMatches(streamer)
            else { return }
            // 延后期间信息被纠正过、旧活动已先建好：先结束旧的再建，
            // 不留两个灵动岛。
            if self.liveActivity != nil { self.endLiveActivity() }
            self.requestLiveActivity(self.streamer ?? streamer)
        }
    }

    private func requestLiveActivity(_ streamer: Streamer) {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        let state = currentLiveActivityState()
        let attributes = PlaybackActivityAttributes(
            streamerName: streamer.name,
            title: streamer.title.isEmpty ? streamer.name : streamer.title,
            platform: streamer.platform.rawValue,
            roomId: streamer.roomId,
            avatarURL: streamer.avatarURL?.absoluteString)
        CrashLog.log("灵动岛请求前 \(streamer.platform.rawValue) \(streamer.name)")
        UserDefaults.standard.set(true, forKey: "liveActivityRequestPending")
        liveActivity = try? Activity.request(
            attributes: attributes,
            content: ActivityContent(state: state, staleDate: nil))
        CrashLog.log("灵动岛请求后 成功=\(liveActivity != nil)")
        // 请求后活过 3 秒才清标记；期间崩溃则下次启动停用灵动岛。
        DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
            UserDefaults.standard.set(false, forKey: "liveActivityRequestPending")
        }
    }
    /// 当前实时活动是不是这个直播间、且名字/标题/头像已是最新。
    /// attributes 建好后不可变，占位名纠正后必须重建活动才显示得对。
    /// 只读比对，不跨并发域。
    nonisolated private func liveActivityMatches(_ streamer: Streamer) -> Bool {
        guard let activity = liveActivity else { return false }
        let attributes = activity.attributes
        return attributes.roomId == streamer.roomId
            && attributes.platform == streamer.platform.rawValue
            && attributes.streamerName == streamer.name
            && attributes.title == (streamer.title.isEmpty ? streamer.name : streamer.title)
            && attributes.avatarURL == streamer.avatarURL?.absoluteString
    }

    /// 把状态推给实时活动。
    ///
    /// Activity 不是 Sendable，而 ActivityKit 的 update/end 是 @concurrent async：
    /// 在 @MainActor 里直接 await 会把主执行器隔离的引用送出去，Swift 6 报
    /// sending 数据竞争。所以「读引用 + 起 Task」都放进 nonisolated 方法里做，
    /// 这里拿到的引用不属于主执行器区域，发送才合法。
    nonisolated private func pushLiveActivity(_ state: PlaybackActivityAttributes.ContentState) {
        guard let activity = liveActivity else { return }
        Task {
            await activity.update(ActivityContent(state: state, staleDate: nil))
        }
    }

    nonisolated private func endLiveActivity() {
        guard let activity = liveActivity else { return }
        liveActivity = nil
        let state = PlaybackActivityAttributes.ContentState(isPlaying: false)
        Task {
            await activity.end(ActivityContent(state: state, staleDate: nil),
                               dismissalPolicy: .immediate)
        }
    }

    /// 纯音频：AVPlayer 关视频轨（真省解码/带宽），VLCKit 无可靠关轨接口，
    /// 只由界面遮画面（流量照常），界面文案已标注。
    func setAudioOnly(_ audioOnly: Bool) {
        guard let item = avPlayer?.currentItem else { return }
        for track in item.tracks where track.assetTrack?.mediaType == .video {
            track.isEnabled = !audioOnly
        }
    }

    /// FLV 小窗：系统 PiP 视频通话源模式。contentView 是真正进小窗的
    /// 视图，里面放一块专用 drawable；PiP 开始时把 VLC drawable 切到
    /// 它上面，停止时切回播放页的 view。旧实现 contentView 是空黑
    /// view，小窗里只有黑屏。控制器在 attachVLC 时预建，
    /// canStartPictureInPictureAutomaticallyFromInline 才能在切后台时
    /// 自动进小窗（临时建的控制器来不及）。
    private func prepareFLVPiP(sourceView: UIView) {
        // 源视图还没进窗口时建 PiP 控制器会抛异常闪退（进播放页即崩），
        // 等视图上屏后再预建；startPiP 时也会补建。
        // 视图没上屏或还没布局（bounds 为零）时建 PiP 控制器会抛
        // NSException 闪退，进播放页即崩；等上屏且有尺寸后再预建。
        guard sourceView.window != nil, sourceView.bounds.width > 0,
              sourceView.bounds.height > 0,
              AVPictureInPictureController.isPictureInPictureSupported() else { return }
        if pipController != nil, pipSourceView === sourceView { return }
        pipSourceView = sourceView
        let contentView = UIView()
        contentView.backgroundColor = .black
        let drawable = UIView()
        drawable.backgroundColor = .black
        drawable.translatesAutoresizingMaskIntoConstraints = false
        contentView.addSubview(drawable)
        NSLayoutConstraint.activate([
            drawable.leadingAnchor.constraint(equalTo: contentView.leadingAnchor),
            drawable.trailingAnchor.constraint(equalTo: contentView.trailingAnchor),
            drawable.topAnchor.constraint(equalTo: contentView.topAnchor),
            drawable.bottomAnchor.constraint(equalTo: contentView.bottomAnchor),
        ])
        pipContentView = contentView
        pipDrawableView = drawable
        let contentVC = AVPictureInPictureVideoCallViewController()
        contentVC.view = contentView
        pipContentVC = contentVC
        let source = AVPictureInPictureController.ContentSource(
            activeVideoCallSourceView: sourceView, contentViewController: contentVC)
        let controller = AVPictureInPictureController(contentSource: source)
        let delegate = PiPDelegate(engine: self)
        pipDelegateStorage = delegate
        controller.delegate = delegate
        controller.canStartPictureInPictureAutomaticallyFromInline =
            UserDefaults.standard.object(forKey: "autoPiP") as? Bool ?? true
        pipController = controller
    }

    func startPiP() {
        guard AVPictureInPictureController.isPictureInPictureSupported() else { return }
        if kind == .avPlayer {
            // HLS 由 AVPlayerViewController 的系统小窗按钮/自动小窗处理。
            return
        }
        if pipController == nil, let vlcView { prepareFLVPiP(sourceView: vlcView) }
        guard let pipController, !pipController.isPictureInPictureActive else { return }
        pipController.startPictureInPicture()
    }

    fileprivate func pipDidStart() {
        #if canImport(VLCKit)
        guard kind == .vlc, let pipDrawableView else { return }
        attachVLC(pipDrawableView)
        #endif
    }

    fileprivate func pipDidStop() {
        #if canImport(VLCKit)
        guard kind == .vlc, let vlcView,
              (vlcPlayer?.drawable as? UIView) !== vlcView else { return }
        attachVLC(vlcView)
        #endif
    }

    final class PiPDelegate: NSObject, AVPictureInPictureControllerDelegate {
        weak var engine: PlayerEngine?
        init(engine: PlayerEngine) { self.engine = engine }
        func pictureInPictureControllerDidStartPictureInPicture(
            _ pictureInPictureController: AVPictureInPictureController) {
            let engine = engine
            Task { @MainActor in engine?.pipDidStart() }
        }
        func pictureInPictureControllerDidStopPictureInPicture(
            _ pictureInPictureController: AVPictureInPictureController) {
            let engine = engine
            Task { @MainActor in engine?.pipDidStop() }
        }
        func pictureInPictureController(
            _ pictureInPictureController: AVPictureInPictureController,
            restoreUserInterfaceForPictureInPictureStopWithCompletionHandler completionHandler: @escaping (Bool) -> Void) {
            completionHandler(true)
        }
    }

    /// 截当前帧：HLS 用 AVAssetImageGenerator；FLV 渲染 VLC 画面 view。
    func currentFrameImage() async -> UIImage? {
        if kind == .vlc {
            guard let vlcView, vlcView.bounds.width > 0 else { return nil }
            let renderer = UIGraphicsImageRenderer(bounds: vlcView.bounds)
            return renderer.image { _ in
                vlcView.drawHierarchy(in: vlcView.bounds, afterScreenUpdates: false)
            }
        }
        guard let item = avPlayer?.currentItem else { return nil }
        let generator = AVAssetImageGenerator(asset: item.asset)
        generator.appliesPreferredTrackTransform = true
        let time = item.currentTime()
        let box = await withCheckedContinuation { (continuation: CheckedContinuation<FrameImageBox, Never>) in
            Self.generateFrameImage(generator, at: time, continuation)
        }
        return box.image
    }

    /// 取帧完成回调由 AVFoundation 在后台队列触发。闭包必须在 nonisolated
    /// 函数里建：在 @MainActor 里建会继承主线程隔离，回调一到就撞
    /// dispatch_assert_queue 断言闪退（同 Now Playing 封面那个坑）。
    nonisolated private static func generateFrameImage(
        _ generator: AVAssetImageGenerator, at time: CMTime,
        _ continuation: CheckedContinuation<FrameImageBox, Never>
    ) {
        generator.generateCGImageAsynchronously(for: time) { image, _, _ in
            continuation.resume(returning: FrameImageBox(image.map { UIImage(cgImage: $0) }))
        }
    }

    func pause() {
        isPlaying = false
        updateNowPlaying()
        avPlayer?.pause()
        #if canImport(VLCKit)
        vlcPlayer?.pause()
        #endif
    }

    func stop() {
        CrashLog.log("停播")
        UserDefaults.standard.set(false, forKey: "liveActivityRequestPending")
        statusTask?.cancel()
        statusTask = nil
        watchdogTask?.cancel()
        watchdogTask = nil
        if Self.activeRoomKey == streamer?.id { Self.activeRoomKey = nil }
        if pipController?.isPictureInPictureActive == true {
            pipController?.stopPictureInPicture()
        }
        isPlaying = false
        endLiveActivity()
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
        MPNowPlayingInfoCenter.default().playbackState = .stopped
        try? AVAudioSession.sharedInstance()
            .setActive(false, options: .notifyOthersOnDeactivation)
        avPlayer?.pause()
        avPlayer?.replaceCurrentItem(with: nil)
        #if canImport(VLCKit)
        vlcPlayer?.stop()
        #endif
    }
}

/// 截帧回调跨并发域带 UIImage 用的盒子：UIImage 不 Sendable，
/// 但这里是新渲染出来的图、只读一次，标 unchecked 放行。
struct FrameImageBox: @unchecked Sendable {
    let image: UIImage?
    init(_ image: UIImage?) { self.image = image }
}

struct AVPlayerControllerView: UIViewControllerRepresentable {
    let player: AVPlayer
    @AppStorage("autoPiP") private var autoPiP = true
    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        controller.player = player
        controller.allowsPictureInPicturePlayback = true
        controller.showsPlaybackControls = false
        controller.canStartPictureInPictureAutomaticallyFromInline = autoPiP
        return controller
    }
    func updateUIViewController(_ controller: AVPlayerViewController, context: Context) {
        if controller.player !== player { controller.player = player }
        controller.canStartPictureInPictureAutomaticallyFromInline = autoPiP
    }
}

#if canImport(VLCKit)
struct VLCPlayerView: UIViewRepresentable {
    let player: VLCMediaPlayer
    let engine: PlayerEngine

    final class Coordinator {
        weak var boundPlayer: VLCMediaPlayer?
    }
    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIView {
        let view = UIView()
        view.backgroundColor = .black
        context.coordinator.boundPlayer = player
        DispatchQueue.main.async { engine.attachVLC(view) }
        return view
    }
    func updateUIView(_ view: UIView, context: Context) {
        context.coordinator.boundPlayer = player
        // attach 里会建 PiP 控制器、切 drawable、stop/play，不能在
        // SwiftUI 视图更新周期里同步做（重入布局/抛异常闪退），下一帧做。
        DispatchQueue.main.async { engine.attachVLC(view) }
    }
    static func dismantleUIView(_ view: UIView, coordinator: Coordinator) {
        if (coordinator.boundPlayer?.drawable as? UIView) === view { coordinator.boundPlayer?.drawable = nil }
    }
}
#endif
