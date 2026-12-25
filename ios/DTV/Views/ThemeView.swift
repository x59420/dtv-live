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

/// 主题页：按壁纸/主题选择规范一行两个预览卡，上面预览图、下面主题名和下载/应用按钮。
struct ThemeView: View {
    @AppStorage("appTheme") private var appTheme = "system"
    @State private var downloaded = ThemeStore.isDownloaded
    @State private var downloading = false
    @State private var errorText: String?

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                // 一行两个：两个主题并排预览，和系统壁纸选择一样的网格形态。
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 16),
                                    GridItem(.flexible(), spacing: 16)],
                          alignment: .leading, spacing: 16) {
                    systemCard
                    doraemonCard
                }
                if let errorText {
                    Text(errorText).font(.footnote).foregroundStyle(.red)
                }
            }
            .padding()
        }
        .navigationTitle("主题")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarVisibility(.hidden, for: .tabBar)
    }

    private var systemCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color(.secondarySystemGroupedBackground))
                HStack(spacing: 14) {
                    Image(systemName: "house.fill")
                    Image(systemName: "heart.fill")
                    Image(systemName: "clock.fill")
                    Image(systemName: "ellipsis")
                    Image(systemName: "magnifyingglass")
                }
                .font(.title3)
            }
            .frame(height: 120)
            VStack(alignment: .leading, spacing: 2) {
                Text("系统").font(.headline)
                Text("系统 tab 图标和背景").font(.footnote).foregroundStyle(.secondary)
                    .lineLimit(2, reservesSpace: true)
            }
            Button(appTheme == "system" ? "使用中" : "应用") { appTheme = "system" }
                .buttonStyle(.glassProminent)
                .disabled(appTheme == "system")
                .frame(maxWidth: .infinity)
        }
    }

    /// 哆啦A梦预览图标排：按实际 Dock 顺序（首页/关注/最近/More/搜索）叠在背景图底部，
    /// 图标读已下载的本地文件原色显示，文字天天开心。；未下载时本地没图标，只显示占位。
    private var doraemonPreviewIcons: some View {
        let items = [("home.png", "天"), ("follow.png", "天"), ("category.png", "开"),
                     ("more.png", "心"), ("search.png", "。")]
        return HStack(spacing: 10) {
            ForEach(items, id: \.0) { item in
                VStack(spacing: 2) {
                    if let ui = ThemeStore.image(item.0) {
                        Image(uiImage: ui).renderingMode(.original)
                            .resizable().scaledToFit()
                            .frame(width: 20, height: 20)
                    }
                    Text(item.1).font(.caption2)
                }
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 6)
        .glassEffect(.regular, in: Capsule())
    }

    private var doraemonCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            ZStack(alignment: .bottom) {
                if downloaded, let ui = ThemeStore.image("background.webp") {
                    Image(uiImage: ui).resizable().scaledToFill()
                } else {
                    ZStack {
                        RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color(.secondarySystemGroupedBackground))
                        Image(systemName: "photo").font(.largeTitle).foregroundStyle(.secondary)
                    }
                }
                if downloaded {
                    doraemonPreviewIcons.padding(.bottom, 8)
                }
            }
            .frame(height: 120)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                Text("哆啦A梦").font(.headline)
                Text("换 tab 图标、文字（天天开心。）和页面背景").font(.footnote).foregroundStyle(.secondary)
                    .lineLimit(2, reservesSpace: true)
            }
            if downloading {
                ProgressView().frame(maxWidth: .infinity)
            } else if !downloaded {
                Button("下载") { Task { await download() } }
                    .buttonStyle(.glassProminent)
                    .frame(maxWidth: .infinity)
            } else {
                Button(appTheme == "doraemon" ? "使用中" : "应用") { appTheme = "doraemon" }
                    .buttonStyle(.glassProminent)
                    .disabled(appTheme == "doraemon")
                    .frame(maxWidth: .infinity)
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
