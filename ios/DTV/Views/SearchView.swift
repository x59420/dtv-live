import SwiftUI

/// 底部确认弹层：标题、红色破坏性按钮、取消按钮。
/// 不用 confirmationDialog——它在 iOS 26 上变成锚点不对的气泡。
struct DestructiveConfirmSheet: View {
    let title: String
    let confirmTitle: String
    let onConfirm: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 12) {
            Text(title)
                .font(.headline)
                .padding(.top, 20)
            Button(role: .destructive) {
                onConfirm()
                dismiss()
            } label: {
                Text(confirmTitle)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
            }
            .background(Color(.secondarySystemGroupedBackground),
                        in: RoundedRectangle(cornerRadius: 14))
            Button("取消") { dismiss() }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 14)
                .background(Color(.secondarySystemGroupedBackground),
                            in: RoundedRectangle(cornerRadius: 14))
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 16)
        .presentationDetents([.height(230)])
        .presentationDragIndicator(.visible)
    }
}

/// 搜索：五平台（哔哩哔哩/抖音/斗鱼/虎牙/快手）一次并发搜完，
/// 结果按平台分组展示，不再切换平台；单平台失败只在底部提示，
/// 不影响其他平台结果。抖音登录后按主播名/标题搜，未登录只能
/// 分区检索兜底，降级提示（notice）跟在抖音分组下/空状态里，
/// 不当失败处理，有分区结果照常展示。
struct SearchView: View {
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var dynamicType
    @State private var keyword = ""
    @State private var sections: [PlatformSearchSection] = []
    @State private var loading = false
    @State private var searched = false
    @State private var path: [Streamer] = []
    @State private var searchTask: Task<Void, Never>?
    @State private var generation = 0
    @AppStorage("searchHistory") private var historyRaw = ""
    /// 首页当前平台（HomeView 同 key 写入）：其结果分组排第一，其余顺序不变。
    @AppStorage("homePlatform") private var currentPlatform: Platform = .bilibili
    @State private var confirmClearHistory = false

    private var history: [String] {
        historyRaw.split(separator: "\n").map(String.init).filter { !$0.isEmpty }
    }
    private var resultSections: [PlatformSearchSection] {
        let visible = sections.filter { !$0.items.isEmpty }
        return visible.filter { $0.platform == currentPlatform }
            + visible.filter { $0.platform != currentPlatform }
    }
    private var failedPlatforms: [Platform] {
        sections.filter { $0.error != nil }.map(\.platform)
    }
    /// 降级提示（如抖音未登录只能分区检索）：有结果的分组内已展示，
    /// 这里只收无结果分组的，免得抖音空结果时提示被吞掉。
    private var emptyNotices: [PlatformSearchSection] {
        sections.filter { $0.items.isEmpty && $0.notice != nil }
    }
    /// 抖音是否已登录（决定空状态文案；进页时刷新，登录页回来能更新）。
    @State private var douyinLoggedIn = false
    private var allFailed: Bool {
        searched && !sections.isEmpty && sections.allSatisfy { $0.error != nil }
    }

    var body: some View {
        NavigationStack(path: $path) {
            Group {
                if !resultSections.isEmpty {
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: 24) {
                            ForEach(resultSections) { section in
                                VStack(alignment: .leading, spacing: 12) {
                                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                                        Text(section.platform.rawValue)
                                            .font(.title3.bold())
                                        Text("\(section.items.count) 个结果")
                                            .font(.subheadline)
                                            .foregroundStyle(.secondary)
                                    }
                                    if let notice = section.notice {
                                        Label(notice, systemImage: "info.circle")
                                            .font(.footnote)
                                            .foregroundStyle(.secondary)
                                    }
                                    LazyVGrid(columns: streamerColumns(sizeClass: sizeClass, dynamicType: dynamicType),
                                              spacing: 20) {
                                        ForEach(section.items) { streamer in
                                            NavigationLink(value: streamer) { StreamerCard(streamer: streamer) }
                                                .buttonStyle(.plain)
                                                .streamerContextMenu(streamer)
                                        }
                                    }
                                }
                            }
                            ForEach(emptyNotices) { section in
                                Label("\(section.platform.rawValue)：\(section.notice ?? "")",
                                      systemImage: "info.circle")
                                    .font(.footnote)
                                    .foregroundStyle(.secondary)
                            }
                            if !failedPlatforms.isEmpty {
                                HStack(spacing: 8) {
                                    Image(systemName: "exclamationmark.triangle")
                                    Text("\(failedPlatforms.map(\.rawValue).joined(separator: "、"))搜索失败，其他平台结果不受影响")
                                    Spacer()
                                    Button("重试") { startSearch() }
                                }
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                            }
                        }
                        .padding(.horizontal, 16).padding(.top, 12).padding(.bottom, 24)
                    }
                } else if !searched && !history.isEmpty {
                    List {
                        Section("搜索历史") {
                            ForEach(history, id: \.self) { entry in
                                Button {
                                    keyword = entry
                                    startSearch()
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
            .searchable(text: $keyword, placement: .navigationBarDrawer(displayMode: .always), prompt: "搜索五平台主播/标题")
            .searchSuggestions {
                ForEach(history.filter { keyword.isEmpty || $0.localizedStandardContains(keyword) }, id: \.self) { entry in
                    Label(entry, systemImage: "clock.arrow.circlepath").searchCompletion(entry)
                }
            }
            .onSubmit(of: .search) { startSearch() }
            .toolbar {
                if !history.isEmpty && resultSections.isEmpty && !searched {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("清空历史", systemImage: "trash") { confirmClearHistory = true }
                            .labelStyle(.iconOnly)
                    }
                }
            }
            .overlay {
                if loading && resultSections.isEmpty {
                    ProgressView()
                } else if allFailed {
                    ContentUnavailableView {
                        Label("搜索失败", systemImage: "magnifyingglass")
                    } description: {
                        Text("五个平台都暂时搜不到，检查网络后重试。")
                    } actions: {
                        Button("重试") { startSearch() }.buttonStyle(.glassProminent)
                    }
                } else if searched && resultSections.isEmpty {
                    if !emptyNotices.isEmpty {
                        ContentUnavailableView {
                            Label("没有结果", systemImage: "magnifyingglass")
                        } description: {
                            Text((emptyNotices.map { "\($0.platform.rawValue)：\($0.notice ?? "")" }
                                + (failedPlatforms.isEmpty ? []
                                   : ["\(failedPlatforms.map(\.rawValue).joined(separator: "、"))搜索失败，可重试。"]))
                                .joined(separator: "\n"))
                        } actions: {
                            Button("重试") { startSearch() }.buttonStyle(.glassProminent)
                        }
                    } else if failedPlatforms.isEmpty {
                        ContentUnavailableView.search(text: keyword)
                    } else {
                        ContentUnavailableView {
                            Label("没有结果", systemImage: "magnifyingglass")
                        } description: {
                            Text("没搜到「\(keyword)」；\(failedPlatforms.map(\.rawValue).joined(separator: "、"))搜索失败，可重试。")
                        } actions: {
                            Button("重试") { startSearch() }.buttonStyle(.glassProminent)
                        }
                    }
                } else if !searched && history.isEmpty {
                    ContentUnavailableView("搜索主播", systemImage: "magnifyingglass",
                                           description: Text(douyinLoggedIn
                                               ? "输入主播名或标题关键词，一次搜索五个平台"
                                               : "输入主播名或标题关键词，一次搜索五个平台；抖音未登录时只能按分区检索，登录后可按主播名/标题搜索"))
                }
            }
            .sheet(isPresented: $confirmClearHistory) {
                DestructiveConfirmSheet(title: "清空搜索历史？", confirmTitle: "清空") {
                    historyRaw = ""
                }
            }
            .onAppear { douyinLoggedIn = LoginService.shared.hasLogin(.douyin) }
            .onChange(of: keyword) { _, value in
                if value.isEmpty { clearResults() }
            }
            .onDisappear {
                // 离开搜索页清空关键词与结果；推入播放页时 path 非空，不清，
                // 返回搜索页还能看到刚才的结果。历史保留。
                if path.isEmpty {
                    keyword = ""
                    clearResults()
                }
            }
        }
    }

    private func clearResults() {
        generation += 1
        searchTask?.cancel()
        searchTask = nil
        sections = []
        searched = false
        loading = false
    }

    private func startSearch() {
        searchTask?.cancel()
        searchTask = Task { await search() }
    }

    private func search() async {
        let query = keyword.trimmingCharacters(in: .whitespaces)
        guard !query.isEmpty else { return }
        generation += 1
        let current = generation
        loading = true
        let result = await PlatformService.shared.searchAll(keyword: query)
        // 已清空/已发起新搜索时，旧结果不许覆盖当前状态。
        guard !Task.isCancelled, current == generation else { return }
        sections = result
        searched = true
        loading = false
        // 至少一个平台成功才记历史；五平台全失败不记。
        if result.contains(where: { $0.error == nil }) {
            addHistory(query)
        }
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

/// 最近紧凑行：小头像 + 主播名/标题两行，右边平台与直播状态。
struct CompactRecentRow: View {
    let streamer: Streamer
    @Environment(LibraryStore.self) private var library
    @ScaledMetric(relativeTo: .body) private var coverWidth: CGFloat = 72
    var body: some View {
        HStack(spacing: 10) {
            // 最近小封面：16:9 小封面图（没封面用头像），直播中红框。
            Color.clear
                .overlay {
                    AsyncImage(url: streamer.coverURL ?? streamer.avatarURL) { image in
                        image.resizable().scaledToFill()
                    } placeholder: {
                        RoundedRectangle(cornerRadius: 8).fill(.quaternary)
                            .overlay { Image(systemName: "play.rectangle").foregroundStyle(.secondary) }
                    }
                }
                .frame(width: coverWidth, height: coverWidth * 9 / 16)
                .clipped()
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .overlay {
                    RoundedRectangle(cornerRadius: 8)
                        .stroke(streamer.isLive ? Color.red : Color.secondary.opacity(0.35),
                                lineWidth: streamer.isLive ? 2 : 1)
                }
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 4) {
                    if library.isSpecial(streamer) {
                        Image(systemName: "star.fill").foregroundStyle(.yellow)
                            .font(.caption2).accessibilityLabel("特别关注")
                    }
                    Text(library.note(for: streamer).isEmpty ? streamer.name : library.note(for: streamer))
                        .font(.subheadline.weight(.semibold)).lineLimit(1)
                }
                Text(streamer.title.isEmpty ? streamer.platform.rawValue : streamer.title)
                    .font(.caption).foregroundStyle(.secondary).lineLimit(1)
            }
            Spacer(minLength: 8)
            VStack(alignment: .trailing, spacing: 2) {
                Text(streamer.platform.rawValue)
                    .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                HStack(spacing: 4) {
                    Circle().fill(streamer.isLive ? .red : .gray).frame(width: 6, height: 6)
                    Text(streamer.isLive ? "\(streamer.viewerText) 人气" : "未开播")
                        .font(.caption2).foregroundStyle(.secondary).lineLimit(1)
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(streamer.accessibilityText)
    }
}

struct LibraryView: View {
    enum Kind { case recent, follows }
    let kind: Kind
    @Environment(LibraryStore.self) private var library
    @State private var confirmClearRecent = false
    @State private var filterText = ""
    @State private var filterPlatform: Platform?
    @State private var liveOnly = false
    @State private var specialOnly = false
    @State private var clearedRecent: [Streamer] = []

    /// 置顶是排序不是复制：关注列表去掉已置顶的，同一人只出现一次。
    private var sortedFollows: [Streamer] {
        let pinnedIds = Set(library.pinned.map(\.id))
        let rest = library.follows.filter { !pinnedIds.contains($0.id) }
        return rest.filter(\.isLive) + rest.filter { !$0.isLive }
    }
    private var visibleItems: [Streamer] {
        applyFilter(kind == .recent ? library.recent : sortedFollows)
    }
    private var visiblePinned: [Streamer] { applyFilter(library.pinned) }
    private func applyFilter(_ items: [Streamer]) -> [Streamer] {
        items.filter { streamer in
            if let filterPlatform, streamer.platform != filterPlatform { return false }
            if liveOnly, !streamer.isLive { return false }
            if specialOnly, kind == .follows, !library.isSpecial(streamer) { return false }
            if !filterText.isEmpty {
                let haystack = "\(streamer.name) \(streamer.title) \(library.note(for: streamer))"
                if !haystack.localizedStandardContains(filterText) { return false }
            }
            return true
        }
    }
    private var filtering: Bool {
        !filterText.isEmpty || filterPlatform != nil || liveOnly || specialOnly
    }

    var body: some View {
        NavigationStack {
            List {
                if kind == .follows && !visiblePinned.isEmpty {
                    Section("置顶") {
                        ForEach(visiblePinned) { streamer in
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
                            NavigationLink(value: streamer) {
                                if kind == .recent {
                                    CompactRecentRow(streamer: streamer)
                                } else {
                                    StreamerRow(streamer: streamer)
                                }
                            }
                                .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
                                .streamerContextMenu(streamer, inRecent: kind == .recent)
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
            .searchable(text: $filterText, prompt: "过滤主播/标题/备注")
            .navigationTitle(kind == .recent ? "最近" : "关注")
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .toolbar {
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Menu {
                        Picker("平台", selection: $filterPlatform) {
                            Text("全部平台").tag(Platform?.none)
                            ForEach(Platform.allCases) { platform in
                                Text(platform.rawValue).tag(Platform?.some(platform))
                            }
                        }
                        Toggle("只看直播中", isOn: $liveOnly)
                        if kind == .follows {
                            Toggle("只看特别关注", isOn: $specialOnly)
                        }
                        if filtering {
                            Button("清除过滤", role: .destructive) {
                                filterText = ""; filterPlatform = nil
                                liveOnly = false; specialOnly = false
                            }
                        }
                    } label: {
                        Label("过滤", systemImage: filtering
                              ? "line.3.horizontal.decrease.circle.fill"
                              : "line.3.horizontal.decrease.circle")
                    }
                    .labelStyle(.iconOnly)
                    if kind == .recent && library.recent.isEmpty && !clearedRecent.isEmpty {
                        Button("撤销清空", systemImage: "arrow.uturn.backward") {
                            library.restoreRecent(clearedRecent)
                            clearedRecent = []
                        }
                        .labelStyle(.iconOnly)
                    }
                    if kind == .recent && !library.recent.isEmpty {
                        Button("清空", systemImage: "trash") { confirmClearRecent = true }
                            .labelStyle(.iconOnly)
                    }
                }
            }
            .overlay {
                let isEmpty = kind == .recent
                    ? library.recent.isEmpty
                    : library.follows.isEmpty && library.pinned.isEmpty
                if isEmpty {
                    ContentUnavailableView(kind == .recent ? "暂无最近观看" : "暂无关注",
                                           systemImage: kind == .recent ? "clock" : "heart")
                } else if filtering, visibleItems.isEmpty, visiblePinned.isEmpty {
                    ContentUnavailableView.search(text: filterText)
                }
            }
            .sheet(isPresented: $confirmClearRecent) {
                DestructiveConfirmSheet(title: "清空最近观看？", confirmTitle: "清空") {
                    clearedRecent = library.recent
                    library.clearRecent()
                }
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
