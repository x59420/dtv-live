import SwiftUI

@main
struct DTVApp: App {
    @State private var library = LibraryStore()
    @AppStorage("appearance") private var appearance = "system"
    @AppStorage("accent") private var accent = "blue"
    var body: some Scene {
        WindowGroup {
            RootView().environment(library)
                .preferredColorScheme(appearance == "light" ? .light : appearance == "dark" ? .dark : nil)
                .tint(accent == "green" ? .green : accent == "orange" ? .orange : accent == "pink" ? .pink : .blue)
        }
    }
}

struct RootView: View {
    var body: some View {
        TabView {
            Tab("首页", systemImage: "house.fill") { HomeView() }
            Tab("分类", systemImage: "square.grid.2x2.fill") { CategoriesView() }
            Tab("搜索", systemImage: "magnifyingglass", role: .search) { SearchView() }
            Tab("最近", systemImage: "clock.fill") { LibraryView(kind: .recent) }
            Tab("关注", systemImage: "heart.fill") { LibraryView(kind: .follows) }
            Tab("设置", systemImage: "gearshape.fill") { SettingsView() }
        }
        // 启动续期斗鱼登录态（safeAuth，约 7 天），照安卓版启动调一次；未登录直接返回。
        .task { await LoginService.shared.refreshDouyuCookie() }
    }
}
