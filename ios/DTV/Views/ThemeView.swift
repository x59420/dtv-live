import SwiftUI
import UIKit

/// 主题包不打包进软件：从 GitHub 下载到本地 Application Support/Themes/<id>/，
/// 应用时 tab 图标和页面背景读本地文件，文件缺失自动回退系统样子。
enum ThemeStore {
    /// 主题包在 GitHub 仓库的目录，逐个文件下载（免解压库）。
    static let doraemonBase = "https://raw.githubusercontent.com/x59420/dtv-live/main/themes/doraemon"
    static let files = ["home.png", "follow.png", "category.png", "search.png", "more.png", "background.webp"]

    static var directory: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return base.appendingPathComponent("Themes/doraemon", isDirectory: true)
    }

    static var isDownloaded: Bool {
        files.allSatisfy { FileManager.default.fileExists(atPath: directory.appendingPathComponent($0).path) }
    }

    static func image(_ name: String) -> UIImage? {
        UIImage(contentsOfFile: directory.appendingPathComponent(name).path)
    }

    static func download() async throws {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        for name in files {
            // 仓库里存 base64 文本（.b64），下载后解码回原图落盘。
            guard let url = URL(string: "\(doraemonBase)/\(name).b64") else { continue }
            let (data, response) = try await URLSession.shared.data(from: url)
            guard (response as? HTTPURLResponse)?.statusCode == 200,
                  let text = String(data: data, encoding: .utf8),
                  let decoded = Data(base64Encoded: text, options: .ignoreUnknownCharacters),
                  UIImage(data: decoded) != nil else {
                throw URLError(.badServerResponse)
            }
            try decoded.write(to: directory.appendingPathComponent(name), options: .atomic)
        }
    }
}

/// 主题页：每张卡上面预览图、下面主题名、右边下载/应用按钮。
struct ThemeView: View {
    @AppStorage("appTheme") private var appTheme = "system"
    @State private var downloaded = ThemeStore.isDownloaded
    @State private var downloading = false
    @State private var errorText: String?

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                systemCard
                doraemonCard
                if let errorText {
                    Text(errorText).font(.footnote).foregroundStyle(.red)
                }
            }
            .padding()
        }
        .navigationTitle("主题")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
    }

    private var systemCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 16).fill(Color(.secondarySystemGroupedBackground))
                HStack(spacing: 28) {
                    Image(systemName: "house.fill")
                    Image(systemName: "heart.fill")
                    Image(systemName: "clock.fill")
                    Image(systemName: "magnifyingglass")
                    Image(systemName: "ellipsis")
                }
                .font(.title2)
            }
            .frame(height: 160)
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("系统").font(.headline)
                    Text("系统 tab 图标和背景").font(.footnote).foregroundStyle(.secondary)
                }
                Spacer()
                Button(appTheme == "system" ? "使用中" : "应用") { appTheme = "system" }
                    .buttonStyle(.borderedProminent)
                    .disabled(appTheme == "system")
            }
        }
    }

    private var doraemonCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Group {
                if downloaded, let ui = ThemeStore.image("background.webp") {
                    Image(uiImage: ui).resizable().scaledToFill()
                } else {
                    ZStack {
                        RoundedRectangle(cornerRadius: 16).fill(Color(.secondarySystemGroupedBackground))
                        Image(systemName: "photo").font(.largeTitle).foregroundStyle(.secondary)
                    }
                }
            }
            .frame(height: 160)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("哆啦A梦").font(.headline)
                    Text("换 tab 图标、文字（天天开心。）和页面背景").font(.footnote).foregroundStyle(.secondary)
                }
                Spacer()
                if downloading {
                    ProgressView()
                } else if !downloaded {
                    Button("下载") { Task { await download() } }
                        .buttonStyle(.borderedProminent)
                } else {
                    Button(appTheme == "doraemon" ? "使用中" : "应用") { appTheme = "doraemon" }
                        .buttonStyle(.borderedProminent)
                        .disabled(appTheme == "doraemon")
                }
            }
        }
    }

    private func download() async {
        downloading = true
        errorText = nil
        defer { downloading = false }
        do {
            try await ThemeStore.download()
            downloaded = true
        } catch {
            errorText = "下载失败，检查网络后重试。"
        }
    }
}
