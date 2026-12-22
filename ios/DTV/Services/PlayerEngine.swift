import AVFoundation
import AVKit
import Observation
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

    func play(_ resolved: ResolvedPlayback) {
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
    }

    private func playWithAVPlayer(_ resolved: ResolvedPlayback) {
        #if canImport(VLCKit)
        vlcPlayer?.stop()
        #endif
        kind = .avPlayer
        let asset = AVURLAsset(url: resolved.url, options: [
            "AVURLAssetHTTPHeaderFieldsKey": resolved.headers,
        ])
        let item = AVPlayerItem(asset: asset)
        if let avPlayer {
            avPlayer.replaceCurrentItem(with: item)
        } else {
            avPlayer = AVPlayer(playerItem: item)
        }
        avPlayer?.play()
    }

    private func playWithVLC(_ resolved: ResolvedPlayback) {
        #if canImport(VLCKit)
        avPlayer?.pause()
        kind = .vlc
        note = nil
        let player = vlcPlayer ?? VLCMediaPlayer()
        vlcPlayer = player
        guard let media = VLCMedia(url: resolved.url) else { note = "FLV 地址无效"; return }
        if let ua = resolved.headers["User-Agent"] { media.addOption(":http-user-agent=\(ua)") }
        if let referer = resolved.headers["Referer"] { media.addOption(":http-referrer=\(referer)") }
        if let cookie = resolved.headers["Cookie"] { media.addOption(":http-cookie=\(cookie)") }
        media.addOption(":network-caching=1500")
        player.media = media
        player.play()
        #endif
    }

    func pause() {
        avPlayer?.pause()
        #if canImport(VLCKit)
        vlcPlayer?.pause()
        #endif
    }

    func stop() {
        avPlayer?.pause()
        avPlayer?.replaceCurrentItem(with: nil)
        #if canImport(VLCKit)
        vlcPlayer?.stop()
        #endif
    }
}

struct AVPlayerControllerView: UIViewControllerRepresentable {
    let player: AVPlayer
    @AppStorage("autoPiP") private var autoPiP = true
    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        controller.player = player
        controller.allowsPictureInPicturePlayback = true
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

    final class Coordinator {
        weak var boundPlayer: VLCMediaPlayer?
    }
    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIView {
        let view = UIView()
        view.backgroundColor = .black
        player.drawable = view
        context.coordinator.boundPlayer = player
        return view
    }
    func updateUIView(_ view: UIView, context: Context) {
        if context.coordinator.boundPlayer !== player {
            player.drawable = view
            context.coordinator.boundPlayer = player
        }
    }
    static func dismantleUIView(_ view: UIView, coordinator: Coordinator) {
        coordinator.boundPlayer?.drawable = nil
    }
}
#endif
