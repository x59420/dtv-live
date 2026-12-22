import SwiftUI

struct SearchView: View {
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var dynamicType
    @State private var platform: Platform = .bilibili
    @State private var keyword = ""
    @State private var items: [Streamer] = []
    @State private var error: String?
    @State private var loading = false
    @State private var searched = false
    @AppStorage("searchHistory") private var historyRaw = ""
    @State private var confirmClearHistory = false

    private var history: [String] {
        historyRaw.split(separator: "\n").map(String.init).filter { !$0.isEmpty }
    }

    var body: some View {
        NavigationStack {
            Group {
                if !items.isEmpty {
                    ScrollView {
                        LazyVGrid(columns: streamerColumns(sizeClass: sizeClass, dynamicType: dynamicType), spacing: 20) {
                            ForEach(items) { streamer in
                                NavigationLink(value: streamer) { StreamerCard(streamer: streamer) }
                                    .buttonStyle(.plain)
                                    .streamerContextMenu(streamer)
                            }
                        }
                        .padding(.horizontal).padding(.top, 8).padding(.bottom, 24)
                    }
                } else if !searched && !history.isEmpty {
                    List {
                        Section("搜索历史") {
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
                        }
                    }
                } else {
                    Color.clear
                }
            }
            .navigationTitle("搜索")
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .searchable(text: $keyword, prompt: platform == .douyin ? "输入房间号" : "搜索主播")
            .searchSuggestions {
                ForEach(history.filter { keyword.isEmpty || $0.localizedStandardContains(keyword) }, id: \.self) { entry in
                    Label(entry, systemImage: "clock.arrow.circlepath").searchCompletion(entry)
                }
            }
            .onSubmit(of: .search) { Task { await search() } }
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Picker("平台", selection: $platform) {
                            ForEach(Platform.allCases) { item in Text(item.rawValue).tag(item) }
                        }
                    } label: {
                        Label("切换平台", systemImage: "rectangle.stack")
                    }
                    .accessibilityLabel("切换平台，当前\(platform.rawValue)")
                }
                if !history.isEmpty && items.isEmpty && !searched {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("清空历史", systemImage: "trash") { confirmClearHistory = true }
                            .labelStyle(.iconOnly)
                    }
                }
            }
            .overlay {
                if loading {
                    ProgressView()
                } else if error != nil, items.isEmpty {
                    ContentUnavailableView {
                        Label("搜索失败", systemImage: "magnifyingglass")
                    } description: {
                        Text("暂时搜不到，检查网络后重试。")
                    } actions: {
                        Button("重试") { Task { await search() } }.buttonStyle(.glassProminent)
                    }
                } else if items.isEmpty && searched {
                    ContentUnavailableView.search(text: keyword)
                } else if items.isEmpty && history.isEmpty {
                    ContentUnavailableView("搜索主播", systemImage: "magnifyingglass",
                                           description: Text("输入关键词后点按搜索"))
                }
            }
            .confirmationDialog("清空搜索历史？", isPresented: $confirmClearHistory, titleVisibility: .visible) {
                Button("清空", role: .destructive) { historyRaw = "" }
                Button("取消", role: .cancel) { }
            }
            .onChange(of: platform) {
                if searched && !keyword.isEmpty { Task { await search() } }
            }
            .onChange(of: keyword) { _, value in
                if value.isEmpty { items = []; searched = false; error = nil }
            }
            // 离开搜索页清掉关键词与结果（用户定），历史保留。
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
    @State private var confirmClearRecent = false
    @State private var clearedRecent: [Streamer] = []
    @State private var showUndo = false

    /// 置顶是排序不是复制：关注列表去掉已置顶的，同一人只出现一次。
    private var sortedFollows: [Streamer] {
        let pinnedIds = Set(library.pinned.map(\.id))
        let rest = library.follows.filter { !pinnedIds.contains($0.id) }
        return rest.filter(\.isLive) + rest.filter { !$0.isLive }
    }
    private var visibleItems: [Streamer] { kind == .recent ? library.recent : sortedFollows }

    var body: some View {
        NavigationStack {
            List {
                if kind == .follows && !library.pinned.isEmpty {
                    Section("置顶") {
                        ForEach(library.pinned) { streamer in
                            NavigationLink(value: streamer) { StreamerRow(streamer: streamer) }
                                .streamerContextMenu(streamer)
                                .swipeActions {
                                    Button("取消置顶") { library.togglePin(streamer) }
                                }
                        }
                        .onMove { library.movePinned(from: $0, to: $1) }
                    }
                }
                if !visibleItems.isEmpty {
                    Section(kind == .recent ? "最近观看" : "全部关注") {
                        ForEach(visibleItems) { streamer in
                            NavigationLink(value: streamer) { StreamerRow(streamer: streamer) }
                                .streamerContextMenu(streamer)
                                .swipeActions {
                                    if kind == .recent {
                                        Button("删除", role: .destructive) { library.deleteRecent(streamer) }
                                    } else {
                                        Button("取消关注", role: .destructive) { library.toggleFollow(streamer) }
                                    }
                                    Button(library.isPinned(streamer) ? "取消置顶" : "置顶") { library.togglePin(streamer) }
                                }
                        }
                        .onMove { offsets, destination in
                            if kind == .follows {
                                library.moveFollows(from: offsets, to: destination, ordered: visibleItems)
                            }
                        }
                        .onDelete { offsets in
                            if kind == .recent {
                                offsets.map { visibleItems[$0] }.forEach { library.deleteRecent($0) }
                            } else {
                                library.deleteFollows(at: offsets, ordered: visibleItems)
                            }
                        }
                    }
                }
            }
            .navigationTitle(kind == .recent ? "最近" : "关注")
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .toolbar {
                ToolbarItemGroup(placement: .topBarTrailing) {
                    if kind == .recent && !library.recent.isEmpty {
                        Button("清空", systemImage: "trash") { confirmClearRecent = true }
                            .labelStyle(.iconOnly)
                    }
                    EditButton()
                }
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
            .confirmationDialog("清空最近观看？", isPresented: $confirmClearRecent, titleVisibility: .visible) {
                Button("清空", role: .destructive) {
                    clearedRecent = library.recent
                    library.clearRecent()
                    showUndo = true
                }
                Button("取消", role: .cancel) { }
            }
            .alert("已清空最近观看", isPresented: $showUndo) {
                Button("撤销") { library.restoreRecent(clearedRecent) }
                Button("好", role: .cancel) { }
            }
            .refreshable {
                if kind == .follows { await library.refreshFollows(force: true) }
            }
            .task {
                if kind == .follows { await library.refreshFollows(force: false) }
            }
        }
    }
}
