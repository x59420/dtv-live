import SwiftUI

struct StreamerRow: View {
    let streamer: Streamer
    var body: some View {
        HStack(spacing: 12) {
            CoverImage(streamer: streamer)
                .frame(width: 112, height: 63)
                .clipShape(RoundedRectangle(cornerRadius: 10))
            VStack(alignment: .leading, spacing: 4) {
                Text(streamer.title.isEmpty ? streamer.name : streamer.title).lineLimit(2)
                Text(streamer.name).font(.subheadline).foregroundStyle(.secondary)
                Text("\(streamer.platform.rawValue) · \(streamer.isLive ? "直播中" : "未开播") · \(streamer.viewerText) 人气")
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
    }
}

/// 封面缺失时回退头像，再缺失才占位（搜索结果常只有头像）。
struct CoverImage: View {
    let streamer: Streamer
    var body: some View {
        AsyncImage(url: streamer.coverURL ?? streamer.avatarURL) { image in
            image.resizable().scaledToFill()
        } placeholder: {
            Rectangle().fill(.quaternary)
                .overlay { Image(systemName: "play.tv").foregroundStyle(.secondary) }
        }
    }
}

/// 首页两列卡片（照安卓两列列表）：封面 16:9、人气胶囊、标题、主播+平台。
struct StreamerCard: View {
    let streamer: Streamer
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            CoverImage(streamer: streamer)
                .aspectRatio(16 / 9, contentMode: .fill)
                .frame(maxWidth: .infinity)
                .clipped()
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(alignment: .topLeading) {
                    Text(streamer.isLive ? "\(streamer.viewerText) 人气" : "未开播")
                        .font(.caption2.weight(.semibold))
                        .padding(.horizontal, 6).padding(.vertical, 2)
                        .background(.black.opacity(0.55), in: Capsule())
                        .foregroundStyle(.white)
                        .padding(6)
                }
            Text(streamer.title.isEmpty ? streamer.name : streamer.title)
                .font(.subheadline).lineLimit(2).frame(maxWidth: .infinity, alignment: .leading)
            HStack {
                Text(streamer.name).lineLimit(1)
                Spacer()
                Text(streamer.platform.rawValue)
            }
            .font(.caption).foregroundStyle(.secondary)
        }
    }
}

struct HomeView: View {
    @Environment(LibraryStore.self) private var library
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
    /// 分类弹层选中（nil 为平台首页）；斗鱼三级 subId 一并带。
    @State private var selectedCategory: CategorySelection?

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 12),
                                    GridItem(.flexible(), spacing: 12)], spacing: 16) {
                    ForEach(items) { streamer in
                        NavigationLink(value: streamer) { StreamerCard(streamer: streamer) }
                            .buttonStyle(.plain)
                            .onAppear {
                                if streamer.id == items.last?.id { Task { await loadMore() } }
                            }
                    }
                }
                .padding(.horizontal)
                if loadingMore {
                    ProgressView().padding()
                } else if let loadMoreError, !items.isEmpty {
                    Button("加载更多失败，点按重试：\(loadMoreError)") { Task { await loadMore() } }
                        .font(.footnote).padding()
                }
            }
            .navigationTitle(selectedCategory?.name ?? platform.rawValue)
            .navigationDestination(for: Streamer.self) { PlayerView(streamer: $0) }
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
                ToolbarItemGroup(placement: .topBarTrailing) {
                    if selectedCategory != nil {
                        Button("清除分类", systemImage: "xmark.circle") { selectedCategory = nil }
                    }
                    Button("分类", systemImage: "square.grid.2x2") { showCategories = true }
                }
            }
            .sheet(isPresented: $showCategories) {
                CategorySheet(platform: platform) { selection in
                    selectedCategory = selection
                    showCategories = false
                }
            }
            .overlay {
                if loading && items.isEmpty {
                    ProgressView()
                } else if let error, items.isEmpty {
                    ContentUnavailableView("加载失败", systemImage: "wifi.exclamationmark", description: Text(error))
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
