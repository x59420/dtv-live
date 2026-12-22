import SwiftUI

/// 分类点进列表的路由：一级（parent）+ 二级（child），哔哩哔哩列表接口两个 id 都要。
struct CategoryRoute: Hashable {
    var platform: Platform
    var parentId: String
    var childId: String
    var childName: String
}

struct CategoriesView: View {
    @State private var platform: Platform = .douyu
    @State private var categories: [LiveCategory] = []
    @State private var error: String?
    @State private var loading = false

    var body: some View {
        NavigationStack {
            List {
                ForEach(categories) { category in
                    Section(category.name) {
                        ForEach(category.children) { child in
                            NavigationLink(value: CategoryRoute(
                                platform: platform, parentId: category.id,
                                childId: child.id, childName: child.name
                            )) {
                                Text(child.name)
                            }
                        }
                    }
                }
            }
            .navigationTitle("分类")
            .navigationDestination(for: CategoryRoute.self) { CategoryRoomsView(route: $0) }
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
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
                if loading && categories.isEmpty {
                    ProgressView()
                } else if let error, categories.isEmpty {
                    ContentUnavailableView("加载失败", systemImage: "square.grid.2x2", description: Text(error))
                } else if categories.isEmpty {
                    ContentUnavailableView("暂无分类", systemImage: "square.grid.2x2")
                }
            }
            .refreshable { await load() }
            .task(id: platform) { await load() }
        }
    }

    private func load() async {
        let target = platform
        loading = true
        defer { loading = false }
        do {
            let result = try await PlatformService.shared.categories(target)
            guard target == platform else { return }
            categories = result
            error = nil
        } catch {
            guard target == platform else { return }
            categories = []
            self.error = error.localizedDescription
        }
    }
}

/// 某个二级分类下的直播列表，分页加载；斗鱼带三级分类筛选（照安卓 cate3 chips）。
struct CategoryRoomsView: View {
    let route: CategoryRoute
    @State private var items: [Streamer] = []
    @State private var error: String?
    @State private var loading = false
    @State private var loadingMore = false
    @State private var loadMoreError: String?
    @State private var page = 1
    @State private var hasMore = true
    @State private var generation = 0
    @State private var subCategories: [LiveCategory] = []
    /// 斗鱼选中的三级分类 id，nil 为全部（二级本身）。
    @State private var selectedSubId: String?

    var body: some View {
        List {
            if !subCategories.isEmpty {
                // 三级分类筛选走标准 Picker 菜单，不手搓 chips 横滚条。
                Picker("三级分类", selection: $selectedSubId) {
                    Text("全部").tag(String?.none)
                    ForEach(subCategories) { sub in
                        Text(sub.name).tag(String?.some(sub.id))
                    }
                }
                .pickerStyle(.menu)
                .onChange(of: selectedSubId) { Task { await load() } }
            }
            ForEach(items) { streamer in
                NavigationLink(value: streamer) { StreamerRow(streamer: streamer) }
                    .onAppear {
                        if streamer.id == items.last?.id { Task { await loadMore() } }
                    }
            }
            if loadingMore {
                HStack { Spacer(); ProgressView(); Spacer() }
            } else if let loadMoreError, !items.isEmpty {
                Button("加载更多失败，点按重试：\(loadMoreError)") { Task { await loadMore() } }
                    .font(.footnote)
            }
        }
        .navigationTitle(route.childName)
        .overlay {
            if loading && items.isEmpty { ProgressView() }
            if let error, items.isEmpty {
                ContentUnavailableView("加载失败", systemImage: "wifi.exclamationmark", description: Text(error))
            } else if !loading && items.isEmpty {
                ContentUnavailableView("暂无直播", systemImage: "play.slash")
            }
        }
        .refreshable { await load() }
        .task {
            if route.platform == .douyu {
                subCategories = (try? await PlatformService.shared.douyuThreeCate(cate2Id: route.childId)) ?? []
            }
            await load()
        }
    }

    private func load() async {
        generation += 1
        let current = generation
        loading = true
        defer { if current == generation { loading = false } }
        do {
            let batch = try await fetchPage(1)
            guard current == generation else { return }
            items = deduplicated(batch)
            page = 1
            hasMore = !batch.isEmpty
            error = nil
            loadMoreError = nil
        } catch {
            guard current == generation else { return }
            if items.isEmpty { self.error = error.localizedDescription }
        }
    }

    private func loadMore() async {
        guard hasMore, !loading, !loadingMore, !items.isEmpty else { return }
        let current = generation
        let nextPage = page + 1
        loadingMore = true
        defer { loadingMore = false }
        do {
            let batch = try await fetchPage(nextPage)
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

    /// 列表接口照安卓 Api.fetchRooms：斗鱼 cate2/cate3、哔哩哔哩 area 列表；
    /// 虎牙（childId=gid）/抖音（childId="partitionType_partition"）走
    /// PlatformService.list，分类点进列表四平台齐。
    private func fetchPage(_ page: Int) async throws -> [Streamer] {
        switch route.platform {
        case .douyu:
            if let selectedSubId {
                return try await douyuList(level: 3, id: selectedSubId, page: page)
            }
            return try await PlatformService.shared.douyuList(cate2Id: route.childId, page: page)
        case .bilibili:
            return try await bilibiliList(page: page)
        case .huya, .douyin:
            return try await PlatformService.shared.list(
                route.platform,
                category: LiveCategory(id: route.childId, name: route.childName),
                page: page)
        }
    }

    private func douyuList(level: Int, id: String, page: Int) async throws -> [Streamer] {
        let root = try await APIClient.shared.json(
            "https://www.douyu.com/gapi/rkc/directory/mixListV1/\(level)_\(id)/\(page)?limit=30"
        ) as? [String: Any] ?? [:]
        return root.dict("data").array("rl").map {
            Streamer(platform: .douyu, roomId: $0.string("rid"), name: $0.string("nn"),
                     title: $0.string("rn"), coverURL: $0.url("rs16"), avatarURL: $0.url("av"),
                     viewers: $0.int("ol"),
                     isLive: $0["type"] != nil ? $0.int("type") == 1 : true)
        }
    }

    private func bilibiliList(page: Int) async throws -> [Streamer] {
        let root = try await APIClient.shared.json(
            "https://api.live.bilibili.com/room/v1/Area/getRoomList?platform=web"
                + "&parent_area_id=\(route.parentId)&area_id=\(route.childId)"
                + "&sort_type=online&page=\(page)&page_size=30",
            headers: ["Referer": "https://live.bilibili.com/"]
        ) as? [String: Any] ?? [:]
        if root.int("code") != 0 {
            throw APIError.unsupported(root.string("message").isEmpty
                ? "哔哩哔哩列表接口错误：\(root.int("code"))" : root.string("message"))
        }
        return root.array("data").compactMap { room in
            let roomId = [room.string("roomid"), room.string("room_id"), room.string("roomId")]
                .first { !$0.isEmpty } ?? ""
            guard !roomId.isEmpty else { return nil }
            let live = room["live_status"] != nil ? room.int("live_status") == 1 : true
            guard live else { return nil }
            return Streamer(
                platform: .bilibili, roomId: roomId,
                name: room.string("uname").isEmpty ? "哔哩哔哩主播" : room.string("uname"),
                title: room.string("title").isEmpty ? "直播中" : room.string("title"),
                coverURL: room.url("user_cover") ?? room.url("cover") ?? room.url("keyframe"),
                avatarURL: room.url("face"),
                viewers: room.int("online"), isLive: true
            )
        }
    }

    private func deduplicated(_ batch: [Streamer]) -> [Streamer] {
        var seen = Set<String>()
        return batch.filter { !$0.roomId.isEmpty && seen.insert($0.id).inserted }
    }
}
