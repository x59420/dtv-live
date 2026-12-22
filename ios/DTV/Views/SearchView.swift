import SwiftUI

struct SearchView: View {
    @State private var platform: Platform = .bilibili
    @State private var keyword = ""
    @State private var items: [Streamer] = []
    @State private var error: String?
    @State private var loading = false
    @State private var searched = false

    var body: some View {
        NavigationStack {
            List(items) { streamer in
                NavigationLink(value: streamer) { StreamerRow(streamer: streamer) }
            }
            .navigationTitle("搜索")
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .searchable(text: $keyword, prompt: "搜索主播")
            .onSubmit(of: .search) { Task { await search() } }
            .toolbar {
                // 全平台入口：导航栏左上角按钮，菜单选平台（用户定，iOS 规范 toolbar Menu）。
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Picker("平台", selection: $platform) {
                            ForEach(Platform.allCases) { item in
                                Label(item.rawValue, systemImage: item.symbol).tag(item)
                            }
                        }
                    } label: {
                        Label(platform.rawValue, systemImage: platform.symbol)
                    }
                }
            }
            .overlay {
                if loading {
                    ProgressView()
                } else if let error, items.isEmpty {
                    ContentUnavailableView("搜索失败", systemImage: "magnifyingglass", description: Text(error))
                } else if items.isEmpty && searched {
                    ContentUnavailableView.search(text: keyword)
                } else if items.isEmpty {
                    ContentUnavailableView("搜索主播", systemImage: "magnifyingglass",
                                           description: Text("输入关键词后点按搜索"))
                }
            }
            .onChange(of: platform) {
                if searched && !keyword.isEmpty { Task { await search() } }
            }
        }
    }

    private func search() async {
        guard !keyword.isEmpty else { return }
        loading = true
        defer { loading = false }
        do {
            items = try await PlatformService.shared.search(platform, keyword: keyword)
            error = nil
        } catch {
            self.error = error.localizedDescription
        }
        searched = true
    }
}

struct LibraryView: View {
    enum Kind { case recent, follows }
    let kind: Kind
    @Environment(LibraryStore.self) private var library

    /// 关注列表直播优先：直播中的排前面，组内保持原顺序；置顶保持手动排序不动。
    private var sortedFollows: [Streamer] {
        library.follows.filter(\.isLive) + library.follows.filter { !$0.isLive }
    }
    private var visibleItems: [Streamer] { kind == .recent ? library.recent : sortedFollows }

    var body: some View {
        NavigationStack {
            List {
                if kind == .follows && !library.pinned.isEmpty {
                    Section("置顶") {
                        ForEach(library.pinned) { streamer in
                            NavigationLink(value: streamer) { StreamerRow(streamer: streamer) }
                                .swipeActions {
                                    Button("取消置顶") { library.togglePin(streamer) }
                                }
                        }
                        .onMove { library.movePinned(from: $0, to: $1) }
                    }
                }
                Section(kind == .recent ? "最近" : "关注") {
                    ForEach(visibleItems) { streamer in
                        NavigationLink(value: streamer) { StreamerRow(streamer: streamer) }
                            .swipeActions {
                                if kind == .recent {
                                    Button("删除", role: .destructive) { library.deleteRecent(streamer) }
                                } else {
                                    Button("取消关注", role: .destructive) { library.toggleFollow(streamer) }
                                }
                                Button(library.isPinned(streamer) ? "取消置顶" : "置顶") { library.togglePin(streamer) }
                            }
                    }
                }
            }
            .navigationTitle(kind == .recent ? "最近" : "关注")
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .toolbar {
                if kind == .recent && !library.recent.isEmpty {
                    ToolbarItem(placement: .topBarTrailing) { Button("清空") { library.clearRecent() } }
                }
                if kind == .follows { ToolbarItem(placement: .topBarTrailing) { EditButton() } }
            }
            .overlay {
                let isEmpty = kind == .recent
                    ? library.recent.isEmpty
                    : library.follows.isEmpty && library.pinned.isEmpty
                if isEmpty {
                    ContentUnavailableView(kind == .recent ? "暂无最近观看" : "暂无关注",
                                           systemImage: kind == .recent ? "clock" : "heart")
                }
            }
            // 关注页下拉刷新直播状态（force，绕过 2 分钟节流），刷完直播优先排序；
            // 进页也刷一次（非 force，节流内不重复请求）。
            .refreshable {
                if kind == .follows { await library.refreshFollows(force: true) }
            }
            .task {
                if kind == .follows { await library.refreshFollows(force: false) }
            }
        }
    }
}
