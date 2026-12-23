import SwiftUI
import WebKit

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
        if platform == .bilibili || platform == .douyu {
            qrBody
        } else {
            WebLoginView(platform: platform)
        }
    }

    private var qrBody: some View {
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

/// 虎牙/抖音/快手网页登录：官网登录页，检测到登录 Cookie 后自动保存关闭。
struct WebLoginView: View {
    let platform: Platform
    @Environment(\.dismiss) private var dismiss
    @State private var status = "在页面里完成登录，成功后自动保存"
    @State private var pollTask: Task<Void, Never>?

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                if let url = LoginService.webLoginURL(platform) {
                    WebView(url: url)
                }
                Text(status)
                    .font(.footnote).foregroundStyle(.secondary)
                    .padding(.vertical, 10)
            }
            .navigationTitle("\(platform.rawValue)登录")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { Task { await collect(manual: true) } }
                }
            }
            .task { await poll() }
            .onDisappear { pollTask?.cancel() }
        }
        .presentationDetents([.large])
    }

    private func poll() async {
        while !Task.isCancelled {
            try? await Task.sleep(for: .seconds(2))
            if await collect(manual: false) { return }
        }
    }

    /// 收该平台域名 Cookie；含登录标记才保存。手动完成时无标记也保存并提示。
    @discardableResult
    private func collect(manual: Bool) async -> Bool {
        let cookies = await WKWebsiteDataStore.default().httpCookieStore.allCookies()
        let domain = LoginService.cookieDomain(platform)
        // 域名精确匹配（容忍前导点）：hasSuffix(domain) 会把
        // evilkuaishou.com 这类域名也收进来。
        let mine = cookies.filter {
            let host = $0.domain.hasPrefix(".") ? String($0.domain.dropFirst()) : $0.domain
            return host == domain || host.hasSuffix("." + domain)
        }
        // 同名 Cookie 多个域名都有时留域名最长（最具体）的那个，
        // 拼头时也只拼一份，避免重复字段让服务端取到旧值。
        var best: [String: HTTPCookie] = [:]
        for cookie in mine where (best[cookie.name]?.domain.count ?? -1) <= cookie.domain.count {
            best[cookie.name] = cookie
        }
        let fields = best.mapValues(\.value)
        let loggedIn = LoginService.loginCookieMarkers(platform)
            .contains { fields[$0]?.isEmpty == false }
        guard loggedIn || manual else { return false }
        guard !mine.isEmpty else {
            if manual { status = "还没拿到登录状态，先在页面里登录" }
            return false
        }
        let header = best.values.sorted(by: { $0.name < $1.name })
            .map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
        LoginService.shared.saveWebCookies(platform, cookie: header)
        if loggedIn {
            status = "登录成功"
            dismiss()
            return true
        }
        status = "未检测到登录标记，已保存当前 Cookie；若未生效请重新登录"
        return false
    }
}

private struct WebView: UIViewRepresentable {
    let url: URL
    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.customUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 27_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/27.0 Mobile/15E148 Safari/604.1"
        webView.load(URLRequest(url: url))
        return webView
    }
    func updateUIView(_ webView: WKWebView, context: Context) {}
}
