import SwiftUI

struct StreamerRow: View {
    let streamer: Streamer
    @Environment(LibraryStore.self) private var library
    @ScaledMetric(relativeTo: .body) private var coverWidth: CGFloat = 112
    var body: some View {
        HStack(spacing: 12) {
            CoverImage(streamer: streamer)
                .frame(width: coverWidth, height: coverWidth * 9 / 16)
                .clipShape(RoundedRectangle(cornerRadius: 10))
            VStack(alignment: .leading, spacing: 4) {
                Text(streamer.title.isEmpty ? streamer.name : streamer.title)
                    .font(.body.weight(.semibold)).lineLimit(2)
                HStack(spacing: 4) {
                    if library.isSpecial(streamer) {
                        Image(systemName: "star.fill").foregroundStyle(.yellow)
                            .font(.caption2).accessibilityLabel("特别关注")
                    }
                    Text(library.note(for: streamer).isEmpty
                         ? streamer.name
                         : "\(library.note(for: streamer))（\(streamer.name)）")
                        .lineLimit(1)
                }
                .font(.subheadline).foregroundStyle(.secondary)
                HStack(spacing: 5) {
                    Circle().fill(streamer.isLive ? .red : .gray).frame(width: 7, height: 7)
                    Text("\(streamer.platform.rawValue) · \(streamer.isLive ? "直播中 · \(streamer.viewerText) 人气" : "未开播")")
                }
                .font(.caption).foregroundStyle(.secondary)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(streamer.accessibilityText)
    }
}

struct CoverImage: View {
    let streamer: Streamer
    var body: some View {
        // 尺寸由外层 frame/aspectRatio 决定，图片只填充裁剪，
        // 不能让原图尺寸反过来撑大卡片（抖音竖版封面会撑爆网格）。
        Color.clear
            .overlay {
                AsyncImage(url: streamer.coverURL ?? streamer.avatarURL) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Rectangle().fill(.quaternary)
                        .overlay { Image(systemName: "play.tv").foregroundStyle(.secondary) }
                }
            }
            .clipped()
            .accessibilityHidden(true)
    }
}

struct StreamerCard: View {
    let streamer: Streamer
    @Environment(LibraryStore.self) private var library
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            CoverImage(streamer: streamer)
                .aspectRatio(16 / 9, contentMode: .fit)
                .frame(maxWidth: .infinity)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(alignment: .topLeading) {
                    HStack(spacing: 4) {
                        Circle().fill(streamer.isLive ? .red : .gray).frame(width: 6, height: 6)
                        Text(streamer.isLive ? "\(streamer.viewerText) 人气" : "未开播")
                    }
                    .font(.caption2.weight(.semibold))
                    .padding(.horizontal, 8).padding(.vertical, 4)
                    .background(.ultraThinMaterial, in: Capsule())
                    .padding(8)
                }
            Text(streamer.title.isEmpty ? streamer.name : streamer.title)
                .font(.subheadline.weight(.semibold))
                .lineLimit(2, reservesSpace: true)
                .frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: 6) {
                if library.isSpecial(streamer) {
                    Image(systemName: "star.fill").foregroundStyle(.yellow)
                        .accessibilityLabel("特别关注")
                }
                Text(library.note(for: streamer).isEmpty ? streamer.name : library.note(for: streamer))
                    .lineLimit(1).layoutPriority(1)
                Spacer(minLength: 4)
                Text(streamer.platform.rawValue).lineLimit(1).fixedSize()
            }
            .font(.caption).foregroundStyle(.secondary)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(streamer.accessibilityText)
    }
}

/// 卡片/行长按菜单：关注、置顶、分享。
struct StreamerContextMenu: ViewModifier {
    let streamer: Streamer
    @Environment(LibraryStore.self) private var library
    @State private var showNoteEditor = false
    @State private var noteDraft = ""
    func body(content: Content) -> some View {
        content.contextMenu {
            // 关注三态循环：未关注 -> 关注 -> 特别关注 -> 未关注。
            Button(followLabel, systemImage: followIcon) {
                library.cycleFollowState(streamer)
            }
            Button("编辑备注", systemImage: "pencil") {
                noteDraft = library.note(for: streamer)
                showNoteEditor = true
            }
            Button(library.isPinned(streamer) ? "取消置顶" : "置顶",
                   systemImage: library.isPinned(streamer) ? "pin.slash" : "pin") {
                library.togglePin(streamer)
            }
            ShareLink(item: "\(streamer.platform.rawValue) · \(streamer.name) · \(streamer.title)") {
                Label("分享", systemImage: "square.and.arrow.up")
            }
        }
        .sheet(isPresented: $showNoteEditor) {
            NavigationStack {
                Form {
                    TextField("备注名（留空清除）", text: $noteDraft)
                }
                .navigationTitle("编辑备注")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") { showNoteEditor = false }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("保存") {
                            library.setNote(noteDraft, for: streamer)
                            showNoteEditor = false
                        }
                    }
                }
            }
            .presentationDetents([.medium])
        }
    }
    private var followLabel: String {
        switch library.followState(streamer) {
        case .none: "关注"
        case .following: "特别关注"
        case .special: "取消关注"
        }
    }
    private var followIcon: String {
        switch library.followState(streamer) {
        case .none: "heart"
        case .following: "star"
        case .special: "heart.slash"
        }
    }
}
extension View {
    func streamerContextMenu(_ streamer: Streamer) -> some View {
        modifier(StreamerContextMenu(streamer: streamer))
    }
}

/// 自适应列数：iPad 多列、大字体少列。
func streamerColumns(sizeClass: UserInterfaceSizeClass?, dynamicType: DynamicTypeSize) -> [GridItem] {
    let count: Int
    if dynamicType.isAccessibilitySize { count = 1 }
    else if sizeClass == .regular { count = dynamicType >= .xxLarge ? 3 : 4 }
    else { count = dynamicType >= .xxLarge ? 1 : 2 }
    return Array(repeating: GridItem(.flexible(), spacing: 12), count: count)
}

struct HomeView: View {
    @Environment(LibraryStore.self) private var library
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var dynamicType
    @State private var platform: Platform = .bilibili
    @State private var items: [Streamer] = []
    @State private var error: String?
    @State private var loading = false
    @State private var loadingMore = false
    @State private var loadMoreError: String?
    @State private var page = 1
    @State private var hasMore = true
    @State private var generation = 0
    @State private var showCategories = false
    @State private var showSettings = false
    @State private var showLinkOpen = false
    @State private var linkText = ""
    @State private var linkError: String?
    @State private var openedStreamer: Streamer?
    @State private var selectedCategory: CategorySelection?

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVGrid(columns: streamerColumns(sizeClass: sizeClass, dynamicType: dynamicType), alignment: .top, spacing: 20) {
                    ForEach(items) { streamer in
                        NavigationLink(value: streamer) { StreamerCard(streamer: streamer) }
                            .buttonStyle(.plain)
                            .streamerContextMenu(streamer)
                            .onAppear {
                                if streamer.id == items.last?.id { Task { await loadMore() } }
                            }
                    }
                }
                .padding(.horizontal, 16).padding(.top, 12).padding(.bottom, 24)
                if loadingMore {
                    ProgressView().padding()
                } else if loadMoreError != nil, !items.isEmpty {
                    Button("加载更多失败，点按重试") { Task { await loadMore() } }
                        .font(.footnote).padding()
                }
            }
            .navigationTitle(selectedCategory?.name ?? platform.rawValue)
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .toolbar {
                ToolbarItemGroup(placement: .topBarLeading) {
                    Button("设置", systemImage: "gearshape") { showSettings = true }
                        .labelStyle(.iconOnly)
                    Menu {
                        Picker("平台", selection: $platform) {
                            ForEach(Platform.allCases) { item in Text(item.rawValue).tag(item) }
                        }
                    } label: {
                        Label("切换平台", systemImage: "rectangle.stack")
                    }
                    .accessibilityLabel("切换平台，当前\(platform.rawValue)")
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Button("打开链接", systemImage: "link") { showLinkOpen = true }
                        .labelStyle(.iconOnly)
                    Button("分类", systemImage: "square.grid.2x2") { showCategories = true }
                        .labelStyle(.iconOnly)
                }
            }
            .sheet(isPresented: $showSettings) { SettingsView() }
            .sheet(isPresented: $showLinkOpen) {
                NavigationStack {
                    Form {
                        Section {
                            TextField("粘贴直播间链接", text: $linkText, axis: .vertical)
                                .lineLimit(1...3)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                            Button("打开") {
                                Task {
                                    if let streamer = await LinkParser.resolve(linkText) {
                                        showLinkOpen = false
                                        openedStreamer = streamer
                                    } else {
                                        linkError = "这个链接看不懂，支持哔哩哔哩/斗鱼/虎牙/抖音/快手直播间链接"
                                    }
                                }
                            }
                            .disabled(linkText.trimmingCharacters(in: .whitespaces).isEmpty)
                        } footer: {
                            Text(linkError ?? "支持各平台直播间链接与短链，解析后直接进播放页。")
                        }
                    }
                    .navigationTitle("打开链接")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("取消") { showLinkOpen = false }
                        }
                    }
                }
                .presentationDetents([.medium])
            }
            .sheet(item: $openedStreamer) { streamer in
                NavigationStack { PlayerView(streamer: streamer) }
            }
            .sheet(isPresented: $showCategories) {
                CategorySheet(platform: platform, current: selectedCategory) { selection in
                    selectedCategory = selection
                    showCategories = false
                }
            }
            .overlay {
                if loading && items.isEmpty {
                    ProgressView()
                } else if error != nil, items.isEmpty {
                    ContentUnavailableView {
                        Label("加载失败", systemImage: "wifi.exclamationmark")
                    } description: {
                        Text("暂时拿不到直播列表，检查网络后重试。")
                    } actions: {
                        Button("重试") { Task { await load() } }.buttonStyle(.glassProminent)
                    }
                } else if !loading && items.isEmpty {
                    ContentUnavailableView("暂无直播", systemImage: "play.slash")
                }
            }
            .refreshable {
                await load()
                await library.refreshFollows(force: true)
            }
            .task(id: "\(platform.rawValue)-\(selectedCategory?.id ?? "")") {
                await load()
                await library.refreshFollows(force: false)
            }
            .onChange(of: platform) { selectedCategory = nil }
        }
    }

    private func fetch(page: Int) async throws -> [Streamer] {
        if let selectedCategory {
            return try await PlatformService.shared.categoryRooms(
                platform: platform, parentId: selectedCategory.parentId,
                childId: selectedCategory.childId, subId: selectedCategory.subId, page: page)
        }
        return try await PlatformService.shared.home(platform, page: page)
    }

    private func load() async {
        generation += 1
        let current = generation
        loading = true
        defer { if current == generation { loading = false } }
        do {
            let batch = try await fetch(page: 1)
            guard current == generation else { return }
            items = deduplicated(batch)
            page = 1
            hasMore = !batch.isEmpty
            error = nil
            loadMoreError = nil
        } catch {
            guard current == generation else { return }
            items = []
            self.error = error.localizedDescription
        }
    }

    private func loadMore() async {
        guard hasMore, !loading, !loadingMore, !items.isEmpty else { return }
        let current = generation
        let nextPage = page + 1
        loadingMore = true
        defer { loadingMore = false }
        do {
            let batch = try await fetch(page: nextPage)
            guard current == generation else { return }
            let known = Set(items.map(\.id))
            let fresh = deduplicated(batch).filter { !known.contains($0.id) }
            items += fresh
            page = nextPage
            hasMore = !batch.isEmpty && !fresh.isEmpty
            loadMoreError = nil
        } catch {
            guard current == generation else { return }
            loadMoreError = error.localizedDescription
        }
    }

    private func deduplicated(_ batch: [Streamer]) -> [Streamer] {
        var seen = Set<String>()
        return batch.filter { !$0.roomId.isEmpty && seen.insert($0.id).inserted }
    }
}
