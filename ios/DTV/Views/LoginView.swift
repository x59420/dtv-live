import SwiftUI

struct LoginView: View {
    let platform: Platform
    @Environment(\.dismiss) private var dismiss
    @State private var qrText = ""
    @State private var key = ""
    @State private var status: LoginStatus = .waiting
    @State private var error: String?

    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                if let image = LoginService.shared.qrImage(qrText), !qrText.isEmpty {
                    image.resizable().interpolation(.none).frame(width: 220, height: 220)
                } else {
                    ProgressView().frame(width: 220, height: 220)
                }
                Text(error ?? status.rawValue).foregroundStyle(.secondary)
                if status == .expired || status == .failed {
                    Button("刷新二维码") { Task { await start() } }
                        .buttonStyle(.glassProminent)
                }
            }
            .padding()
            .navigationTitle("\(platform.rawValue)扫码登录")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("完成") { dismiss() } }
            }
            .task { await start() }
        }
        .presentationDetents([.medium, .large])
    }

    private func start() async {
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
            while !Task.isCancelled, status == .waiting || status == .scanned {
                try await Task.sleep(for: .seconds(2))
                status = platform == .bilibili
                    ? try await LoginService.shared.pollBilibili(key: key)
                    : try await LoginService.shared.pollDouyu(code: key)
            }
        } catch {
            self.error = error.localizedDescription
        }
    }
}
