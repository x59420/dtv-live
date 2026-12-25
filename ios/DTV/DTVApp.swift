import SwiftUI
import UIKit

final class AppDelegate: NSObject, UIApplicationDelegate {
    nonisolated(unsafe) static var orientationMask: UIInterfaceOrientationMask = .portrait
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        CrashLog.install()
        LiveNotifier.registerBackgroundRefresh()
        return true
    }
    func application(_ application: UIApplication,
                     supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        Self.orientationMask
    }
}

@main
struct DTVApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @State private var library = LibraryStore()
    var body: some Scene {
        WindowGroup {
            RootView().environment(library).tint(.blue)
        }
    }
}

struct RootView: View {
    @AppStorage("appTheme") private var appTheme = "system"
    private var doraemon: Bool { appTheme == "doraemon" && ThemeStore.isDownloaded }
    private func tabIcon(_ name: String, _ system: String) -> Image {
        if doraemon, let ui = ThemeStore.image(name) {
            let size = CGSize(width: 25, height: 25)
            let resized = UIGraphicsImageRenderer(size: size).image { _ in ui.draw(in: CGRect(origin: .zero, size: size)) }
            // tab 栏默认把图标当模板图染色（彩色图变白剪影、选中变蓝），
            // 必须在 UIImage 层标 alwaysOriginal，Image.renderingMode 拦不住。
            return Image(uiImage: resized.withRenderingMode(.alwaysOriginal))
        }
        return Image(systemName: system)
    }
    /// 哆啦A梦主题时五个 tab 文字连起来读「天天开心。」：首页天、关注天、最近开、
    /// More心、搜索。（搜索是 role:.search，系统把它单独放在 tab 栏最右边，
    /// 所以按画面从左到右的顺序排，More 在搜索左边）。
    private func tabTitle(_ themed: String, _ normal: String) -> String {
        doraemon ? themed : normal
    }
    /// 哆啦A梦主题强调色：由身上的蓝色 #0090D0 提浅为约 #38B2E6，
    /// 主题时作选中 tab 文字、按钮和链接的强调色；彩色 tab 图标不受影响。
    private var doraemonBlue: Color { Color(red: 0.22, green: 0.70, blue: 0.90) }
    @State private var selection = 0
    @State private var deepLinkStreamer: Streamer?
    @Environment(\.scenePhase) private var scenePhase
    @Environment(LibraryStore.self) private var library
    private func tabLabel(_ themed: String, _ normal: String, _ icon: String, _ system: String) -> some View {
        Label { Text(tabTitle(themed, normal)) } icon: { tabIcon(icon, system) }
    }
    private var tabView: some View {
        TabView(selection: $selection) {
            Tab(value: 0) { HomeView() } label: { tabLabel("天", "首页", "home.png", "house.fill") }
            Tab(value: 1) { FollowsView() } label: { tabLabel("天", "关注", "follow.png", "heart.fill") }
            Tab(value: 2) { LibraryView(kind: .recent) } label: { tabLabel("开", "最近", "category.png", "clock.fill") }
            Tab(value: 3, role: .search) { SearchView() } label: { tabLabel("。", "搜索", "search.png", "magnifyingglass") }
            Tab(value: 4) { MoreView() } label: { tabLabel("心", "More", "more.png", "ellipsis") }
        }
    }
    @ViewBuilder private var themedBackground: some View {
        if doraemon, let bg = ThemeStore.image("background.webp") {
            Image(uiImage: bg)
                .resizable()
                .scaledToFill()
                .overlay(Color(.systemBackground).opacity(0.78))
                .ignoresSafeArea()
        }
    }
    var body: some View {
        tabView
        .background { themedBackground }
        .scrollContentBackground(doraemon ? .hidden : .automatic)
        .tabViewStyle(.sidebarAdaptable)
        // iOS 27：滚动时系统自动收起底栏（液态玻璃标准行为）。
        .tabBarMinimizeBehavior(.onScrollDown)
        .task { await LoginService.shared.refreshDouyuCookie() }
        .tint(doraemon ? doraemonBlue : .blue)
        .onAppear { applyPendingTab() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { applyPendingTab(); Task { await LoginService.shared.refreshDouyuCookie() } }
            if phase == .background { LiveNotifier.scheduleBackgroundRefresh() }
        }
        .onOpenURL { url in
            // dtv://player?platform=KUAISHOU&room=123 深链直达播放页。
            if let streamer = LinkParser.parse(url: url) {
                // 灵动岛/锁屏点回来：就是正在播的房间时应用回到前台
                // 已经在原播放页，不再用占位主播叠一个新播放页。
                guard PlayerEngine.activeRoomKey != streamer.id else { return }
                // 本地有关注/置顶/最近条目就用真实名字头像，别用占位。
                deepLinkStreamer = library.knownStreamer(id: streamer.id) ?? streamer
            }
        }
        .sheet(item: $deepLinkStreamer) { streamer in
            NavigationStack { PlayerView(streamer: streamer, modal: true) }
        }
    }

    /// 快捷方式（AppShortcuts）指定的目标 tab。
    private func applyPendingTab() {
        if let tab = PendingNavigation.consumeTab(), (0...4).contains(tab) {
            selection = tab
        }
    }
}

/// 主题页面背景：哆啦A梦主题时把背景图铺在页面内容后面。
/// 只挂在 TabView 外层没用——每个 tab 的 NavigationStack/List 自带
/// 不透明系统背景，会把外层背景盖住，所以各 tab 根页面都要挂这一层，
/// 并隐藏 List/Form 的滚动内容背景让图透出来。系统主题时不做任何事。
struct ThemedPageBackground: ViewModifier {
    @AppStorage("appTheme") private var appTheme = "system"
    private var active: Bool { appTheme == "doraemon" && ThemeStore.isDownloaded }
    func body(content: Content) -> some View {
        content
            .scrollContentBackground(active ? .hidden : .automatic)
            .background {
                if active, let bg = ThemeStore.image("background.webp") {
                    Image(uiImage: bg)
                        .resizable()
                        .scaledToFill()
                        .overlay(Color(.systemBackground).opacity(0.78))
                        .ignoresSafeArea()
                }
            }
    }
}

extension View {
    func themedPageBackground() -> some View { modifier(ThemedPageBackground()) }
}
