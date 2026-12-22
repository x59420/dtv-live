import SwiftUI

struct LoginView: View {
    let platform: Platform
    @Environment(\.dismiss) private var dismiss
    @ScaledMetric(relativeTo: .body) private var qrSize: CGFloat = 220
    @State private var qrText = ""
    @State private var key = ""
    @State private var status: LoginStatus = .waiting
    @State private var error: String?
    @State private var generation = 0

    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                Spacer()
                if let image = LoginService.shared.qrImage(qrText), !qrText.isEmpty {
                    image.resizable().interpolation(.none)
                        .frame(width: qrSize, height: qrSize)
                        .accessibilityLabel("登录二维码")
                } else {
                    ProgressView().frame(width: qrSize, height: qrSize)
                }
                Text(error ?? status.rawValue)
                    .font(.headline)
                    .multilineTextAlignment(.center)
                Text("用\(platform.rawValue) App 扫一扫登录。二维码约 3 分钟过期，过期后点按刷新。")
                    .font(.footnote).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                if status == .expired || status == .failed || error != nil {
                    Button("刷新二维码") { Task { await start() } }
                        .buttonStyle(.glassProminent)
                }
                Spacer()
            }
            .padding()
            .navigationTitle("\(platform.rawValue)扫码登录")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
            }
            .task { await start() }
        }
        .presentationDetents([.medium, .large])
    }

    private func start() async {
        generation += 1
        let current = generation
        status = .waiting
        error = nil
        do {
            if platform == .bilibili {
                let qr = try await LoginService.shared.bilibiliQR()
                qrText = qr.url; key = qr.key
            } else {
                let qr = try await LoginService.shared.douyuQR()
                qrText = qr.url; key = qr.code
            }
            while !Task.isCancelled, current == generation,
                  status == .waiting || status == .scanned {
                try await Task.sleep(for: .seconds(2))
                status = platform == .bilibili
                    ? try await LoginService.shared.pollBilibili(key: key)
                    : try await LoginService.shared.pollDouyu(code: key)
            }
            if status == .confirmed {
                try? await Task.sleep(for: .seconds(1))
                dismiss()
            }
        } catch {
            if current == generation { self.error = "二维码获取失败，检查网络后刷新。" }
        }
    }
}
