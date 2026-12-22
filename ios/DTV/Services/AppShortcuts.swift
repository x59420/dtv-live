import AppIntents
import Foundation

/// 系统快捷方式（Siri/快捷指令/聚焦搜索）：打开应用并落到指定 tab。
/// 目标 tab 写 UserDefaults，RootView 出现/回前台时读走（见 DTVApp.swift）。
enum PendingNavigation {
    static let tabKey = "pendingTab"
    static func request(tab: Int) {
        UserDefaults.standard.set(tab, forKey: tabKey)
    }
    static func consumeTab() -> Int? {
        guard UserDefaults.standard.object(forKey: tabKey) != nil else { return nil }
        let tab = UserDefaults.standard.integer(forKey: tabKey)
        UserDefaults.standard.removeObject(forKey: tabKey)
        return tab
    }
}

struct OpenHomeIntent: AppIntent {
    static var title: LocalizedStringResource = "打开首页"
    static var openAppWhenRun = true
    func perform() async throws -> some IntentResult {
        PendingNavigation.request(tab: 0)
        return .result()
    }
}

struct OpenFollowsIntent: AppIntent {
    static var title: LocalizedStringResource = "打开关注"
    static var openAppWhenRun = true
    func perform() async throws -> some IntentResult {
        PendingNavigation.request(tab: 1)
        return .result()
    }
}

struct OpenSearchIntent: AppIntent {
    static var title: LocalizedStringResource = "搜索直播"
    static var openAppWhenRun = true
    func perform() async throws -> some IntentResult {
        PendingNavigation.request(tab: 4)
        return .result()
    }
}

struct DTVShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: OpenHomeIntent(),
                    phrases: ["打开 \(.applicationName) 首页"],
                    shortTitle: "首页", systemImageName: "house.fill")
        AppShortcut(intent: OpenFollowsIntent(),
                    phrases: ["打开 \(.applicationName) 关注"],
                    shortTitle: "关注", systemImageName: "heart.fill")
        AppShortcut(intent: OpenSearchIntent(),
                    phrases: ["用 \(.applicationName) 搜索直播"],
                    shortTitle: "搜索直播", systemImageName: "magnifyingglass")
    }
}
