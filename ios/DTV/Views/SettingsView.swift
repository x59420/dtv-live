import SwiftUI

struct SettingsView: View {
    @AppStorage("danmakuEnabled") private var danmakuEnabled = true
    @AppStorage("danmakuOpacity") private var danmakuOpacity = 0.9
    @AppStorage("danmakuFontSize") private var danmakuFontSize = 15.0
    @AppStorage("blockWords") private var blockWords = ""
    @AppStorage("appearance") private var appearance = "system"
    @AppStorage("accent") private var accent = "blue"
    @AppStorage("autoPiP") private var autoPiP = true
    @State private var loginPlatform: Platform?
    /// 登录 sheet 关掉后递增，账号行状态重读 Keychain。
    @State private var loginStateVersion = 0
    @State private var showSync = false
    @State private var confirmClearCache = false

    var body: some View {
        NavigationStack {
            Form {
                Section("账号") {
                    Button { loginPlatform = .bilibili } label: {
                        LabeledContent("哔哩哔哩账号",
                                       value: LoginService.shared.hasBilibiliLogin() ? "已登录" : "未登录")
                    }
                    .id("bilibili-\(loginStateVersion)")
                    Button { loginPlatform = .douyu } label: {
                        LabeledContent("斗鱼账号", value: douyuAccountStatus)
                    }
                    .id("douyu-\(loginStateVersion)")
                }
                Section("外观") {
                    Picker("主题模式", selection: $appearance) {
                        Text("跟随系统").tag("system")
                        Text("浅色").tag("light")
                        Text("深色").tag("dark")
                    }
                    Picker("强调色", selection: $accent) {
                        Text("蓝").tag("blue"); Text("绿").tag("green")
                        Text("橙").tag("orange"); Text("粉").tag("pink")
                    }
                }
                Section("播放") {
                    Toggle("显示弹幕", isOn: $danmakuEnabled)
                    // 标准 Slider 整行宽度（不固定 150pt，免小屏/Dynamic Type 挤压），带数值。
                    VStack(alignment: .leading) {
                        LabeledContent("弹幕不透明度", value: "\(Int(danmakuOpacity * 100))%")
                        Slider(value: $danmakuOpacity, in: 0.2...1)
                    }
                    VStack(alignment: .leading) {
                        LabeledContent("弹幕字号", value: "\(Int(danmakuFontSize))")
                        Slider(value: $danmakuFontSize, in: 11...24, step: 1)
                    }
                    TextField("屏蔽词（逗号分隔）", text: $blockWords)
                    Toggle("自动小窗", isOn: $autoPiP)
                }
                Section("数据") {
                    Button("导入 / 共享") { showSync = true }
                    Button("清理缓存", role: .destructive) { confirmClearCache = true }
                }
                Section("关于") { LabeledContent("版本", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.1.0") }
            }
            .navigationTitle("设置")
            .sheet(item: $loginPlatform, onDismiss: { loginStateVersion += 1 }) { LoginView(platform: $0) }
            .sheet(isPresented: $showSync) { SyncView() }
            .alert("清理缓存？", isPresented: $confirmClearCache) {
                Button("取消", role: .cancel) { }
                Button("清理", role: .destructive) { URLCache.shared.removeAllCachedResponses() }
            }
        }
    }

    private var douyuAccountStatus: String {
        guard LoginService.shared.hasDouyuLogin() else { return "未登录" }
        let name = LoginService.shared.douyuUserName()
        return name.isEmpty ? "已登录" : name
    }
}
