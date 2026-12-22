import SwiftUI
import UIKit

final class AppDelegate: NSObject, UIApplicationDelegate {
    static var orientationMask: UIInterfaceOrientationMask = .portrait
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
    @Environment(\.scenePhase) private var scenePhase
    var body: some View {
        TabView(selection: $selection) {
            Tab("首页", systemImage: "house.fill", value: 0) { HomeView() }
            Tab("关注", systemImage: "heart.fill", value: 1) { LibraryView(kind: .follows) }
            Tab("最近", systemImage: "clock.fill", value: 2) { LibraryView(kind: .recent) }
            Tab("设置", systemImage: "gearshape.fill", value: 3) { SettingsView() }
            Tab("搜索", systemImage: "magnifyingglass", value: 4, role: .search) { SearchView() }
        }
        .tabViewStyle(.sidebarAdaptable)
        .task { await LoginService.shared.refreshDouyuCookie() }
        .onAppear { applyPendingTab() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { applyPendingTab() }
        }
    }

    /// 快捷方式（AppShortcuts）指定的目标 tab。
    private func applyPendingTab() {
        if let tab = PendingNavigation.consumeTab(), (0...4).contains(tab) {
            selection = tab
        }
    }
}
