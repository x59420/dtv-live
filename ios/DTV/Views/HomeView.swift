import SwiftUI

struct StreamerRow: View {
    let streamer: Streamer
    var body: some View {
        HStack(spacing: 12) {
            AsyncImage(url: streamer.coverURL) { image in
                image.resizable().scaledToFill()
            } placeholder: {
                Rectangle().fill(.quaternary)
            }
            .frame(width: 112, height: 63)
            .clipShape(RoundedRectangle(cornerRadius: 10))
            VStack(alignment: .leading, spacing: 4) {
                Text(streamer.title.isEmpty ? streamer.name : streamer.title).lineLimit(2)
                Text(streamer.name).font(.subheadline).foregroundStyle(.secondary)
                Text("\(streamer.platform.rawValue) · \(streamer.isLive ? "直播中" : "未开播") · \(streamer.viewers) 人气")
                    .font(.caption).foregroundStyle(.secondary)
            }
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
    /// 切平台/下拉刷新时递增，迟到的旧分页结果直接丢弃。
    @State private var generation = 0

    var body: some View {
        NavigationStack {
            List {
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
            .navigationTitle("DTV Live")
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
                if loading && items.isEmpty {
                    ProgressView()
                } else if let error, items.isEmpty {
                    ContentUnavailableView("加载失败", systemImage: "wifi.exclamationmark", description: Text(error))
                }
            }
            .refreshable {
                await load()
                await library.refreshFollows(force: true)
            }
            .task(id: platform) {
                await load()
                await library.refreshFollows(force: false)
            }
        }
    }

    private func load() async {
        generation += 1
        let current = generation
        let target = platform
        loading = true
        defer { if current == generation { loading = false } }
        do {
            let batch = try await PlatformService.shared.home(target, page: 1)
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
        let target = platform
        let nextPage = page + 1
        loadingMore = true
        defer { loadingMore = false }
        do {
            let batch = try await PlatformService.shared.home(target, page: nextPage)
            guard current == generation, target == platform else { return }
            let known = Set(items.map(\.id))
            let fresh = deduplicated(batch).filter { !known.contains($0.id) }
            items += fresh
            page = nextPage
            // 接口不给总数：空页或整页都是重复的就到底了。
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
