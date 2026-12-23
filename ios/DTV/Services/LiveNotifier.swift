import BackgroundTasks
import Foundation
import UserNotifications

/// 开播提醒：关注刷新发现未开播->开播时发本地通知。
/// 后台靠 BGAppRefreshTask 周期刷新关注状态，但系统调度不保证准时/必达，
/// 未签名侧载时更可能不跑；前台打开应用/下拉刷新时提醒是准的。
enum LiveNotifier {
    static let backgroundTaskId = "com.dtvg.dtv.refresh"

    static var enabled: Bool { UserDefaults.standard.bool(forKey: "liveNotify") }
    static var specialOnly: Bool { UserDefaults.standard.bool(forKey: "liveNotifySpecialOnly") }

    static func requestAuthorization() async -> Bool {
        (try? await UNUserNotificationCenter.current()
            .requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    static func notifyLive(_ streamer: Streamer, special: Bool, note: String) {
        guard enabled, !specialOnly || special else { return }
        let content = UNMutableNotificationContent()
        content.title = "\(note.isEmpty ? streamer.name : note) 开播了"
        content.body = "\(streamer.platform.rawValue) · \(streamer.title.isEmpty ? "直播中" : streamer.title)"
        content.sound = .default
        content.userInfo = ["platform": streamer.platform.rawValue, "roomId": streamer.roomId]
        let request = UNNotificationRequest(
            identifier: "live-\(streamer.id)-\(Int(Date().timeIntervalSince1970))",
            content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request)
    }

    /// AppDelegate 启动时注册后台刷新；到点新建 LibraryStore 刷关注状态，
    /// 发现开播由 refreshFollows 内部发通知。
    static func registerBackgroundRefresh() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: backgroundTaskId, using: nil) { task in
            scheduleBackgroundRefresh()
            // BGTask 非 Sendable，用盒子带进 MainActor 任务（只在主线程调完成）。
            final class TaskBox: @unchecked Sendable {
                let task: BGTask
                init(_ task: BGTask) { self.task = task }
            }
            let bgTask = TaskBox(task)
            let work = Task { @MainActor in
                await LibraryStore().refreshFollows(force: true)
                bgTask.task.setTaskCompleted(success: true)
            }
            task.expirationHandler = { work.cancel() }
        }
    }

    static func scheduleBackgroundRefresh() {
        guard enabled else { return }
        let request = BGAppRefreshTaskRequest(identifier: backgroundTaskId)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 30 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }
}
