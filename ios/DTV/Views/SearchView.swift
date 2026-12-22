import SwiftUI

struct SearchView: View {
    @State private var platform: Platform = .bilibili
    @State private var keyword = ""
    @State private var items: [Streamer] = []
    @State private var error: String?
    @State private var loading = false
    @State private var searched = false
    /// 搜索历史照安卓：持久化、点按重搜、单删、清空。
    @AppStorage("searchHistory") private var historyRaw = ""
    @State private var confirmClearHistory = false

    private var history: [String] {
        historyRaw.split(separator: "\n").map(String.init).filter { !$0.isEmpty }
    }

    var body: some View {
        NavigationStack {
            List {
                if items.isEmpty && !searched && !history.isEmpty {
                    Section {
                        ForEach(history, id: \.self) { entry in
                            Button {
                                keyword = entry
                                Task { await search() }
                            } label: {
                                Label(entry, systemImage: "clock.arrow.circlepath")
                            }
                            .foregroundStyle(.primary)
                            .swipeActions {
                                Button("删除", role: .destructive) { removeHistory(entry) }
                            }
                        }
                    } header: {
                        HStack {
                            Text("搜索历史")
                            Spacer()
                            Button("清空") { confirmClearHistory = true }
                                .font(.footnote)
                        }
                    }
                }
                ForEach(items) { streamer in
                    NavigationLink(value: streamer) { StreamerRow(streamer: streamer) }
                }
            }
            .navigationTitle("搜索")
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .searchable(text: $keyword, prompt: platform == .douyin ? "输入房间号" : "搜索主播")
            .onSubmit(of: .search) { Task { await search() } }
            .toolbar {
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
                } else if items.isEmpty && history.isEmpty {
                    ContentUnavailableView("搜索主播", systemImage: "magnifyingglass",
                                           description: Text("输入关键词后点按搜索"))
                }
            }
            .alert("清空搜索历史？", isPresented: $confirmClearHistory) {
                Button("取消", role: .cancel) { }
                Button("清空", role: .destructive) { historyRaw = "" }
            }
            .onChange(of: platform) {
                if searched && !keyword.isEmpty { Task { await search() } }
            }
            .onChange(of: keyword) { _, value in
                if value.isEmpty { items = []; searched = false; error = nil }
            }
            // 离开搜索页清掉关键词与结果（用户定：返回后搜索记录不在），历史保留。
            .onDisappear {
                keyword = ""
                items = []
                searched = false
                error = nil
            }
        }
    }

    private func search() async {
        let query = keyword.trimmingCharacters(in: .whitespaces)
        guard !query.isEmpty else { return }
        loading = true
        defer { loading = false }
        do {
            items = try await PlatformService.shared.search(platform, keyword: query)
            error = nil
            addHistory(query)
        } catch {
            items = []
            self.error = error.localizedDescription
        }
        searched = true
    }

    private func addHistory(_ entry: String) {
        var list = history.filter { $0 != entry }
        list.insert(entry, at: 0)
        historyRaw = list.prefix(20).joined(separator: "\n")
    }

    private func removeHistory(_ entry: String) {
        historyRaw = history.filter { $0 != entry }.joined(separator: "\n")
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
