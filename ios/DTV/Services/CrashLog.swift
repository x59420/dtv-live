import Foundation
import Darwin

/// 崩溃日志：闪退后在 More → 日志 里看。
/// - 未捕获异常：写名称、原因、调用栈。
/// - 信号崩溃（SIGSEGV 等，多半在 VLCKit 原生层）：信号处理里只用
///   C 函数把信号号追加进日志文件，再恢复默认处理重新抛出。
/// - 平时关键节点（启动、进播放、起播内核、停播）逐条同步落盘，
///   闪退时日志最后一行就是崩之前在干什么，不用再猜。
enum CrashLog {
    private static let queue = DispatchQueue(label: "dtv.crashlog")
    nonisolated(unsafe) fileprivate static var logFD: Int32 = -1
    fileprivate static let signalPrefix: [UInt8] = Array("\n=== 信号崩溃 signal=".utf8)
    static var fileURL: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("dtv-log.txt")
    }

    static func install() {
        // 上次灵动岛请求标记没清掉就退出了 = 请求后崩溃：
        // 停用灵动岛保播放，日志里明说，不再每进播放页必崩。
        if UserDefaults.standard.bool(forKey: "liveActivityRequestPending") {
            UserDefaults.standard.set(false, forKey: "liveActivityRequestPending")
            UserDefaults.standard.set(true, forKey: "liveActivityDisabled")
            log("检测到上次灵动岛请求后崩溃，已停用灵动岛")
        }
        trimIfNeeded()
        NSSetUncaughtExceptionHandler { exception in
            let text = "\n=== 未捕获异常 \(Date()) ===\n\(exception.name.rawValue): \(exception.reason ?? "")\n"
                + exception.callStackSymbols.joined(separator: "\n") + "\n"
            if let data = text.data(using: .utf8),
               let handle = try? FileHandle(forWritingTo: CrashLog.fileURL) {
                handle.seekToEndOfFile(); handle.write(data); try? handle.synchronize(); try? handle.close()
            } else {
                try? text.write(to: CrashLog.fileURL, atomically: true, encoding: .utf8)
            }
        }
        logFD = open(fileURL.path, O_WRONLY | O_APPEND | O_CREAT, 0o644)
        for sig in [SIGABRT, SIGSEGV, SIGBUS, SIGILL, SIGFPE, SIGTRAP] {
            signal(sig) { received in
                // 信号上下文只用 write：fd 安装时已打开，文案预置字节。
                if CrashLog.logFD >= 0 {
                    _ = write(CrashLog.logFD, CrashLog.signalPrefix, CrashLog.signalPrefix.count)
                    var digits: [UInt8] = [UInt8(48 + received / 10), UInt8(48 + received % 10), 10]
                    _ = write(CrashLog.logFD, &digits, digits.count)
                }
                signal(received, SIG_DFL)
                raise(received)
            }
        }
        log("应用启动")
    }

    static func log(_ message: String) {
        queue.sync {
            let formatter = DateFormatter()
            formatter.dateFormat = "MM-dd HH:mm:ss"
            let line = "[\(formatter.string(from: Date()))] \(message)\n"
            guard let data = line.data(using: .utf8) else { return }
            if let handle = try? FileHandle(forWritingTo: fileURL) {
                handle.seekToEndOfFile(); handle.write(data)
                try? handle.synchronize(); try? handle.close()
            } else {
                try? data.write(to: fileURL)
            }
        }
    }

    static func read() -> String {
        (try? String(contentsOf: fileURL, encoding: .utf8)) ?? ""
    }

    static func clear() {
        queue.sync { try? FileManager.default.removeItem(at: fileURL) }
    }

    private static func trimIfNeeded() {
        guard let attrs = try? FileManager.default.attributesOfItem(atPath: fileURL.path),
              let size = attrs[.size] as? Int, size > 512 * 1024,
              let text = try? String(contentsOf: fileURL, encoding: .utf8) else { return }
        try? String(text.suffix(256 * 1024)).write(to: fileURL, atomically: true, encoding: .utf8)
    }
}
