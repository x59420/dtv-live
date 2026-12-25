import SwiftUI

struct StreamerRow: View {
    let streamer: Streamer
    @Environment(LibraryStore.self) private var library
    @ScaledMetric(relativeTo: .body) private var coverWidth: CGFloat = 112
    var body: some View {
        HStack(spacing: 12) {
            CoverImage(streamer: streamer)
                .frame(width: coverWidth, height: coverWidth * 9 / 16)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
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

/// 卡片主播名左边的小头像（首页/关注/最近共用）。
struct StreamerAvatar: View {
    let streamer: Streamer
    var size: CGFloat = 18
    var body: some View {
        Color.clear
            .overlay {
                AsyncImage(url: streamer.avatarURL ?? streamer.coverURL) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Circle().fill(.quaternary)
                        .overlay { Image(systemName: "person.fill").font(.system(size: size * 0.55)).foregroundStyle(.secondary) }
                }
            }
            .frame(width: size, height: size)
            .clipShape(Circle())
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
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(alignment: .topLeading) {
                    HStack(spacing: 4) {
                        Circle().fill(streamer.isLive ? .red : .gray).frame(width: 6, height: 6)
                        Text(streamer.isLive ? "\(streamer.viewerText) 人气" : "未开播")
                    }
                    .font(.caption2.weight(.semibold))
                    .padding(.horizontal, 8).padding(.vertical, 4)
                    .glassEffect(.regular, in: Capsule())
                    .padding(8)
                }
            Text(streamer.title.isEmpty ? streamer.name : streamer.title)
                .font(.subheadline.weight(.semibold))
                .lineLimit(2, reservesSpace: true)
                .frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: 6) {
                StreamerAvatar(streamer: streamer)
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
        .contentShape(Rectangle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(streamer.accessibilityText)
    }
}

/// 卡片/行长按菜单：关注、置顶、分享。
/// 首页/最近（noteAndPinOnlyWhenFollowing）里未关注的主播不给备注/置顶，
/// 已关注的保留；关注页等其它页面照旧全显示。
struct StreamerContextMenu: ViewModifier {
    let streamer: Streamer
    var noteAndPinOnlyWhenFollowing = false
    @Environment(LibraryStore.self) private var library
    @State private var showNoteEditor = false
    @State private var noteDraft = ""
    func body(content: Content) -> some View {
        content.contextMenu {
            // 长按菜单分开三件事：关注、特别关注开关、取消关注。
            // 特别关注后点的是「取消特别关注」，只退回普通关注，不取消关注。
            switch library.followState(streamer) {
            case .none:
                Button("关注", systemImage: "heart") { library.toggleFollow(streamer) }
            case .following:
                Button("特别关注", systemImage: "star") { library.setSpecial(streamer, true) }
            case .special:
                Button("取消特别关注", systemImage: "star.slash") { library.setSpecial(streamer, false) }
            }
            if library.isFollowing(streamer) {
                Button("取消关注", systemImage: "heart.slash", role: .destructive) {
                    library.toggleFollow(streamer)
                }
            }
            if showNoteAndPin {
                Button("备注", systemImage: "pencil") {
                    noteDraft = library.note(for: streamer)
                    showNoteEditor = true
                }
                Button(library.isPinned(streamer) ? "取消置顶" : "置顶",
                       systemImage: library.isPinned(streamer) ? "pin.slash" : "pin") {
                    library.togglePin(streamer)
                }
            }
            if showNoteAndPin, let index = library.pinnedIndex(of: streamer) {
                Button("置顶左移", systemImage: "arrow.left") {
                    library.movePinned(streamer, offset: -1)
                }
                .disabled(index == 0)
                Button("置顶右移", systemImage: "arrow.right") {
                    library.movePinned(streamer, offset: 1)
                }
                .disabled(index == library.pinned.count - 1)
            }
            ShareLink(item: streamer.roomURL) {
                Label("分享", systemImage: "square.and.arrow.up")
            }
        }
        .sheet(isPresented: $showNoteEditor) {
            NavigationStack {
                Form {
                    TextField("备注名（留空清除）", text: $noteDraft)
                }
                .navigationTitle("备注")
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
    /// 首页/最近里只有已关注（含特别关注）才显示备注/置顶。
    private var showNoteAndPin: Bool {
        !noteAndPinOnlyWhenFollowing || library.followState(streamer) != .none
    }
}
extension View {
    func streamerContextMenu(_ streamer: Streamer,
                             noteAndPinOnlyWhenFollowing: Bool = false) -> some View {
        modifier(StreamerContextMenu(streamer: streamer,
                                     noteAndPinOnlyWhenFollowing: noteAndPinOnlyWhenFollowing))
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
    /// 当前平台持久化：搜索页读同一 key，把该平台结果分组排第一。
    @AppStorage("homePlatform") private var platform: Platform = .bilibili
    @State private var items: [Streamer] = []
    @State private var error: String?
    @State private var loading = false
    @State private var loadingMore = false
    @State private var loadMoreError: String?
    @State private var page = 1
    @State private var hasMore = true
    @State private var generation = 0
    @State private var showCategories = false
    @State private var showLinkOpen = false
    @State private var linkText = ""
    @State private var linkError: String?
    @State private var openedStreamer: Streamer?
    @State private var selectedCategory: CategorySelection?

    var body: some View {
        NavigationStack {
            ScrollView {
                let columns: [GridItem] = streamerColumns(sizeClass: sizeClass, dynamicType: dynamicType)
                LazyVGrid(columns: columns, spacing: 20) {
                    ForEach(items) { streamer in
                        NavigationLink(value: streamer) { StreamerCard(streamer: streamer) }
                            .buttonStyle(.plain)
                            .streamerContextMenu(streamer, noteAndPinOnlyWhenFollowing: true)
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
                        .buttonStyle(.glass).controlSize(.small).padding()
                }
            }
            .themedPageBackground()
            .navigationTitle(selectedCategory?.name ?? platform.rawValue)
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Picker("平台", selection: $platform) {
                            ForEach(Platform.allCases) { item in Text(item.rawValue).tag(item) }
                        }
                    } label: {
                        Label("切换平台", systemImage: "rectangle.stack")
                    }
                    .labelStyle(.iconOnly)
                    .accessibilityLabel("切换平台，当前\(platform.rawValue)")
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Button("打开链接", systemImage: "link") { showLinkOpen = true }
                        .labelStyle(.iconOnly)
                    Button("分类", systemImage: "square.grid.2x2") { showCategories = true }
                        .labelStyle(.iconOnly)
                }
            }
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
                NavigationStack { PlayerView(streamer: streamer, modal: true) }
            }
            .sheet(isPresented: $showCategories) {
                CategorySheet(platform: platform, current: selectedCategory) { selection, chosen in
                    platform = chosen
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

// MARK: - 关注页（置顶横向头像排 + 全部关注列表）

/// 置顶主播横向头像排：横向滚动，头像 + 名字，直播中红圈、特别关注星标。
/// 点按进播放页，长按菜单可取消置顶/左移/右移（顺序持久化，见 LibraryStore）。
struct PinnedAvatarRow: View {
    let streamers: [Streamer]
    var editing = false
    @ScaledMetric(relativeTo: .body) private var avatarSize: CGFloat = 56

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            LazyHStack(alignment: .top, spacing: 14) {
                // 每项独立 view + 绑死 id：长按菜单在 LazyHStack 里直接挂
                // NavigationLink 会串项，菜单总对应到第一个置顶。
                ForEach(streamers, id: \.id) { streamer in
                    PinnedAvatarItem(streamer: streamer, avatarSize: avatarSize, editing: editing)
                        .id(streamer.id)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 4)
        }
    }
}

/// 单个置顶头像：长按菜单挂在自己身上，菜单里的备注/置顶/左右移
/// 只作用于这个主播，不会串到排里第一个。
private struct PinnedAvatarItem: View {
    let streamer: Streamer
    let avatarSize: CGFloat
    var editing = false
    @Environment(LibraryStore.self) private var library

    var body: some View {
        Group {
            if editing {
                VStack(spacing: 6) {
                    avatar
                    Text(displayName)
                        .font(.caption)
                        .lineLimit(1)
                        .frame(width: avatarSize + 12)
                }
                .overlay(alignment: .topLeading) {
                    Button {
                        library.toggleFollow(streamer)
                    } label: {
                        Image(systemName: "minus.circle.fill")
                            .font(.title3)
                            .foregroundStyle(.white, .red)
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("取消关注\(displayName)")
                }
            } else {
                NavigationLink(value: streamer) {
                    VStack(spacing: 6) {
                        avatar
                        Text(displayName)
                            .font(.caption)
                            .lineLimit(1)
                            .frame(width: avatarSize + 12)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .streamerContextMenu(streamer)
            }
        }
        .accessibilityLabel("置顶，\(streamer.accessibilityText)")
    }

    private var displayName: String {
        let note = library.note(for: streamer)
        return note.isEmpty ? streamer.name : note
    }

    private var avatar: some View {
        Color.clear
            .overlay {
                AsyncImage(url: streamer.avatarURL ?? streamer.coverURL) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Circle().fill(.quaternary)
                        .overlay {
                            Text(String(displayName.prefix(1)))
                                .font(.headline).foregroundStyle(.secondary)
                        }
                }
            }
            .frame(width: avatarSize, height: avatarSize)
            .clipShape(Circle())
            .overlay {
                Circle().stroke(streamer.isLive ? Color.red : Color.secondary.opacity(0.35),
                                lineWidth: streamer.isLive ? 2.5 : 1)
            }
            .overlay(alignment: .topTrailing) {
                if library.isSpecial(streamer) {
                    Image(systemName: "star.fill")
                        .font(.caption2).foregroundStyle(.yellow)
                        .padding(3)
                        .glassEffect(.regular, in: Circle())
                        .offset(x: 4, y: -4)
                }
            }
            .accessibilityHidden(true)
    }
}

/// 关注 tab：置顶头像排在上，全部关注两列卡片在下（长按菜单照旧）。
struct FollowsView: View {
    @Environment(LibraryStore.self) private var library
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var dynamicType
    @State private var filterText = ""
    @State private var filterPlatform: Platform?
    @State private var liveOnly = false
    @State private var specialOnly = false
    /// 编辑模式：卡片左上角删除钮取消关注，置顶头像同样可删；
    /// 置顶顺序长按左右移（见 PinnedAvatarItem 菜单），关注顺序
    /// 编辑模式下点卡片上的上移/下移调整并持久化。
    @State private var editing = false

    /// 置顶是排序不是复制：关注列表去掉已置顶的，同一人只出现一次。
    private var sortedFollows: [Streamer] {
        let pinnedIds = Set(library.pinned.map(\.id))
        let rest = library.follows.filter { !pinnedIds.contains($0.id) }
        return rest.filter(\.isLive) + rest.filter { !$0.isLive }
    }
    private var visibleItems: [Streamer] { applyFilter(sortedFollows) }
    private var visiblePinned: [Streamer] { applyFilter(library.pinned) }
    private func applyFilter(_ items: [Streamer]) -> [Streamer] {
        items.filter { streamer in
            if let filterPlatform, streamer.platform != filterPlatform { return false }
            if liveOnly, !streamer.isLive { return false }
            if specialOnly, !library.isSpecial(streamer) { return false }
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

    /// 编辑模式上下移一位：按当前可见顺序换位后写回关注顺序并持久化。
    private func moveFollow(_ streamer: Streamer, offset: Int) {
        let ordered = visibleItems
        guard let index = ordered.firstIndex(where: { $0.id == streamer.id }) else { return }
        let target = index + offset
        guard ordered.indices.contains(target) else { return }
        library.moveFollows(from: IndexSet(integer: index),
                            to: offset > 0 ? target + 1 : target,
                            ordered: ordered)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 20) {
                    if !visiblePinned.isEmpty {
                        // 标题在卡外（分组标题规范）；卡片背景色不变。
                        // 小标题缩进与最近页系统 List 分组标题一致：
                        // 卡片边距 16 之外再缩进 20，不贴卡片左边缘。
                        VStack(alignment: .leading, spacing: 8) {
                            Text("置顶").font(.headline).padding(.leading, 36)
                            PinnedAvatarRow(streamers: visiblePinned, editing: editing)
                                .padding(.vertical, 8)
                                // 分组卡圆角 16，连续曲率（iOS 规范 squircle）。
                                .background(Color(.secondarySystemGroupedBackground),
                                            in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                .padding(.horizontal, 16)
                        }
                    }
                    if !visibleItems.isEmpty {
                        VStack(alignment: .leading, spacing: 12) {
                            // 同置顶标题：容器已有 16 边距，再缩进 20，
                            // 与最近页系统 List 分组标题对齐。
                            Text("全部关注").font(.headline).padding(.leading, 20)
                            LazyVGrid(columns: streamerColumns(sizeClass: sizeClass, dynamicType: dynamicType),
                                      spacing: 20) {
                                ForEach(visibleItems) { streamer in
                                    if editing {
                                        StreamerCard(streamer: streamer)
                                            .overlay(alignment: .topLeading) {
                                                Button {
                                                    library.toggleFollow(streamer)
                                                } label: {
                                                    Image(systemName: "minus.circle.fill")
                                                        .font(.title3)
                                                        .foregroundStyle(.white, .red)
                                                        .frame(width: 44, height: 44)
                                                        .contentShape(Rectangle())
                                                }
                                                .accessibilityLabel("取消关注\(streamer.name)")
                                            }
                                            .overlay(alignment: .topTrailing) {
                                                HStack(spacing: 0) {
                                                    Button {
                                                        moveFollow(streamer, offset: -1)
                                                    } label: {
                                                        Image(systemName: "arrow.up.circle.fill")
                                                            .font(.title3)
                                                            .frame(width: 44, height: 44)
                                                            .contentShape(Rectangle())
                                                    }
                                                    .accessibilityLabel("上移\(streamer.name)")
                                                    Button {
                                                        moveFollow(streamer, offset: 1)
                                                    } label: {
                                                        Image(systemName: "arrow.down.circle.fill")
                                                            .font(.title3)
                                                            .frame(width: 44, height: 44)
                                                            .contentShape(Rectangle())
                                                    }
                                                    .accessibilityLabel("下移\(streamer.name)")
                                                }
                                            }
                                    } else {
                                        NavigationLink(value: streamer) { StreamerCard(streamer: streamer) }
                                            .buttonStyle(.plain)
                                            .streamerContextMenu(streamer)
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                }
                .padding(.top, 8).padding(.bottom, 24)
            }
            .themedPageBackground()
            .searchable(text: $filterText, prompt: "过滤主播/标题/备注")
            .searchToolbarBehavior(.minimize)
            .navigationTitle("关注")
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
            .toolbar {
                // 编辑是单独按钮（规范 Edit），不与过滤合并成一个胶囊：
                // 过滤在左、编辑在最右，中间固定间隔，系统各自成形。
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Picker("平台", selection: $filterPlatform) {
                            Text("全部平台").tag(Platform?.none)
                            ForEach(Platform.allCases) { platform in
                                Text(platform.rawValue).tag(Platform?.some(platform))
                            }
                        }
                        Toggle("只看直播中", isOn: $liveOnly)
                        Toggle("只看特别关注", isOn: $specialOnly)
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
                }
                if !library.follows.isEmpty || !library.pinned.isEmpty {
                    ToolbarSpacer(.fixed, placement: .topBarTrailing)
                    ToolbarItem(placement: .topBarTrailing) {
                        Button(editing ? "完成" : "编辑") {
                            withAnimation { editing.toggle() }
                        }
                    }
                }
            }
            .overlay {
                if library.follows.isEmpty && library.pinned.isEmpty {
                    ContentUnavailableView("暂无关注", systemImage: "heart")
                } else if filtering, visibleItems.isEmpty, visiblePinned.isEmpty {
                    ContentUnavailableView.search(text: filterText)
                }
            }
            .refreshable { await library.refreshFollows(force: true) }
            .task { await library.refreshFollows(force: false) }
        }
    }
}
