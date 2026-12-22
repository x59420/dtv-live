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
    var body: some View {
        TabView {
            Tab("首页", systemImage: "house.fill") { HomeView() }
            Tab("关注", systemImage: "heart.fill") { LibraryView(kind: .follows) }
            Tab("最近", systemImage: "clock.fill") { LibraryView(kind: .recent) }
            Tab("设置", systemImage: "gearshape.fill") { SettingsView() }
            Tab("搜索", systemImage: "magnifyingglass", role: .search) { SearchView() }
        }
        .tabViewStyle(.sidebarAdaptable)
        .task { await LoginService.shared.refreshDouyuCookie() }
    }
}
