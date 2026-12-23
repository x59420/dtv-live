import SwiftUI
import UIKit

final class AppDelegate: NSObject, UIApplicationDelegate {
    nonisolated(unsafe) static var orientationMask: UIInterfaceOrientationMask = .portrait
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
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
    @State private var selection = 0
    @State private var deepLinkStreamer: Streamer?
    @Environment(\.scenePhase) private var scenePhase
    var body: some View {
        TabView(selection: $selection) {
            Tab("首页", systemImage: "house.fill", value: 0) { HomeView() }
            Tab("关注", systemImage: "heart.fill", value: 1) { LibraryView(kind: .follows) }
            Tab("最近", systemImage: "clock.fill", value: 2) { LibraryView(kind: .recent) }
            Tab("搜索", systemImage: "magnifyingglass", value: 3, role: .search) { SearchView() }
            Tab("More", systemImage: "ellipsis", value: 4) { MoreView() }
        }
        .tabViewStyle(.sidebarAdaptable)
        .task { await LoginService.shared.refreshDouyuCookie() }
        .onAppear { applyPendingTab() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { applyPendingTab(); Task { await LoginService.shared.refreshDouyuCookie() } }
            if phase == .background { LiveNotifier.scheduleBackgroundRefresh() }
        }
        .onOpenURL { url in
            // dtv://player?platform=KUAISHOU&room=123 深链直达播放页。
            if let streamer = LinkParser.parse(url: url) {
                deepLinkStreamer = streamer
            }
        }
        .sheet(item: $deepLinkStreamer) { streamer in
            NavigationStack { PlayerView(streamer: streamer) }
        }
    }

    /// 快捷方式（AppShortcuts）指定的目标 tab。
    private func applyPendingTab() {
        if let tab = PendingNavigation.consumeTab(), (0...4).contains(tab) {
            selection = tab
        }
    }
}
