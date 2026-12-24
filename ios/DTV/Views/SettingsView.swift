import SwiftUI

/// 屏蔽词逐条添加删除（存储仍是逗号分隔字符串，与同步协议兼容）。
struct BlockWordsEditor: View {
    @AppStorage("blockWords") private var blockWords = ""
    @State private var newWord = ""
    private var words: [String] {
        blockWords.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    }
    var body: some View {
        Section {
            ForEach(words, id: \.self) { word in
                Text(word)
                    .swipeActions {
                        Button("删除", role: .destructive) { remove(word) }
                    }
            }
            .onDelete { offsets in
                var list = words
                list.remove(atOffsets: offsets)
                blockWords = list.joined(separator: ",")
            }
            HStack {
                TextField("添加屏蔽词", text: $newWord)
                    .onSubmit { add() }
                Button("添加") { add() }
                    .disabled(newWord.trimmingCharacters(in: .whitespaces).isEmpty)
            }
        } header: {
            Text("弹幕屏蔽词")
        } footer: {
            Text("含这些词的弹幕不会显示。")
        }
    }
    private func add() {
        let word = newWord.trimmingCharacters(in: .whitespaces)
        guard !word.isEmpty, !words.contains(word) else { newWord = ""; return }
        blockWords = (words + [word]).joined(separator: ",")
        newWord = ""
    }
    private func remove(_ word: String) {
        blockWords = words.filter { $0 != word }.joined(separator: ",")
    }
}

/// 屏蔽用户逐条添加删除（逗号分隔存储，与屏蔽词同格式）。
struct BlockUsersEditor: View {
    @AppStorage("blockedUsers") private var blockedUsers = ""
    @State private var newUser = ""
    private var users: [String] {
        blockedUsers.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    }
    var body: some View {
        Section {
            ForEach(users, id: \.self) { user in
                Text(user)
                    .swipeActions {
                        Button("删除", role: .destructive) {
                            blockedUsers = users.filter { $0 != user }.joined(separator: ",")
                        }
                    }
            }
            .onDelete { offsets in
                var list = users
                list.remove(atOffsets: offsets)
                blockedUsers = list.joined(separator: ",")
            }
            HStack {
                TextField("添加屏蔽用户昵称", text: $newUser)
                    .onSubmit { add() }
                Button("添加") { add() }
                    .disabled(newUser.trimmingCharacters(in: .whitespaces).isEmpty)
            }
        } header: {
            Text("弹幕屏蔽用户")
        } footer: {
            Text("这些昵称发的弹幕不会显示（各平台同名一起屏蔽）。")
        }
    }
    private func add() {
        let user = newUser.trimmingCharacters(in: .whitespaces)
        guard !user.isEmpty, !users.contains(user) else { newUser = ""; return }
        blockedUsers = (users + [user]).joined(separator: ",")
        newUser = ""
    }
}

struct SettingsView: View {
    @AppStorage("danmakuEnabled") private var danmakuEnabled = true
    @AppStorage("danmakuOpacity") private var danmakuOpacity = 0.9
    @AppStorage("danmakuFontSize") private var danmakuFontSize = 15.0
    @AppStorage("autoPiP") private var autoPiP = true
    @AppStorage("backgroundPlay") private var backgroundPlay = true
    @AppStorage("autoRecover") private var autoRecover = true
    @AppStorage("autoSwitchStreamer") private var autoSwitchStreamer = true
    @AppStorage("danmakuSpeed") private var danmakuSpeed = 8.0
    @AppStorage("danmakuPosition") private var danmakuPosition = "top"
    @AppStorage("danmakuStyle") private var danmakuStyle = "shadow"
    @AppStorage("danmakuColor") private var danmakuColor = "white"
    @AppStorage("danmakuMerge") private var danmakuMerge = true
    @AppStorage("danmakuPowerSave") private var danmakuPowerSave = false
    @AppStorage("liveNotify") private var liveNotify = false
    @AppStorage("liveNotifySpecialOnly") private var liveNotifySpecialOnly = false
    @AppStorage("appTheme") private var appTheme = "system"

    private var playbackSection: some View {
            Section {
                Toggle(isOn: $danmakuEnabled) {
                    Label("显示弹幕", systemImage: "captions.bubble")
                }
                VStack(alignment: .leading) {
                    LabeledContent("弹幕不透明度", value: "\(Int(danmakuOpacity * 100))%")
                    Slider(value: $danmakuOpacity, in: 0.2...1)
                        .accessibilityLabel("弹幕不透明度")
                }
                VStack(alignment: .leading) {
                    LabeledContent("弹幕字号", value: "\(Int(danmakuFontSize))")
                    Slider(value: $danmakuFontSize, in: 11...24, step: 1)
                        .accessibilityLabel("弹幕字号")
                }
                Toggle(isOn: $autoPiP) {
                    Label("自动小窗", systemImage: "pip")
                }
                Toggle(isOn: $backgroundPlay) {
                    Label("后台播放", systemImage: "play.circle")
                }
                Toggle(isOn: $autoRecover) {
                    Label("断流自动恢复", systemImage: "arrow.clockwise")
                }
                Toggle(isOn: $autoSwitchStreamer) {
                    Label("恢复不了自动换台", systemImage: "arrow.right.circle")
                }
            } header: {
                Text("播放")
            } footer: {
                Text("自动小窗在离开应用时把画面缩小悬浮；FLV 线路（斗鱼、虎牙）受内核限制不支持小窗，HLS 线路支持。外观跟随系统深浅色。")
            }
    }

    private var danmakuStyleSection: some View {
            Section {
                VStack(alignment: .leading) {
                    LabeledContent("飘屏时长", value: "\(Int(danmakuSpeed)) 秒")
                    Slider(value: $danmakuSpeed, in: 4...14, step: 1)
                        .accessibilityLabel("弹幕飘屏时长")
                }
                Picker("显示区域", selection: $danmakuPosition) {
                    Text("顶部").tag("top")
                    Text("全屏").tag("full")
                    Text("底部").tag("bottom")
                }
                Picker("文字样式", selection: $danmakuStyle) {
                    Text("阴影").tag("shadow")
                    Text("描边").tag("stroke")
                    Text("无").tag("none")
                }
                Picker("文字颜色", selection: $danmakuColor) {
                    Text("白色").tag("white")
                    Text("黄色").tag("yellow")
                    Text("青色").tag("cyan")
                    Text("粉色").tag("pink")
                }
                Toggle(isOn: $danmakuMerge) {
                    Label("合并相同弹幕", systemImage: "square.stack.3d.up")
                }
                Toggle(isOn: $danmakuPowerSave) {
                    Label("弹幕省电", systemImage: "leaf")
                }
            } header: {
                Text("弹幕样式")
            } footer: {
                Text("省电时飘屏限条并降帧，系统低电量模式也会自动省电。发弹幕哔哩哔哩、斗鱼登录后可用，其余平台发送协议未接。")
            }
    }

    private var notifySection: some View {
            Section {
                Toggle(isOn: $liveNotify) {
                    Label("开播提醒", systemImage: "bell")
                }
                .onChange(of: liveNotify) { _, enabled in
                    if enabled {
                        Task {
                            _ = await LiveNotifier.requestAuthorization()
                            LiveNotifier.scheduleBackgroundRefresh()
                        }
                    }
                }
                Toggle(isOn: $liveNotifySpecialOnly) {
                    Label("只提醒特别关注", systemImage: "star")
                }
                .disabled(!liveNotify)
            } header: {
                Text("提醒")
            } footer: {
                Text("关注的人开播时发本地通知。后台靠系统周期刷新，调度不保证准时；打开应用或下拉刷新时发现开播会立即提醒。")
            }
    }


    private var themeSection: some View {
        Section {
            NavigationLink {
                ThemeView()
            } label: {
                LabeledContent("主题", value: appTheme == "doraemon" ? "哆啦A梦" : "系统")
            }
        } header: {
            Text("外观")
        } footer: {
            Text("主题包从 GitHub 下载到本地应用，不打包进软件；切回系统恢复原样。")
        }
    }

    var body: some View {
            Form {
                themeSection
                playbackSection
                danmakuStyleSection
                notifySection
                BlockWordsEditor()
                BlockUsersEditor()
            }
            .navigationTitle("设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarVisibility(.hidden, for: .tabBar)
    }

}

/// 鸣谢：上游与实际依赖的作者，头像走 GitHub 头像，点行打开仓库。
/// 名单按代码实际引用核对：project.yml 唯一第三方依赖 VLCKit；
/// webmssdk.js 来自 douyin-parse-danmu（文件头标注 hua0512 修改）；
/// 哔哩哔哩/斗鱼/虎牙/抖音接口与弹幕参考 AllLive，同步协议源自 dtv_mobile；
/// 快手接口与自愈/互推/WebDAV
/// 思路参考 Focus Live / pure_live（只参考思路与接口，不抄代码）。
struct CreditsView: View {
    private struct Credit: Identifiable {
        var author: String
        var project: String
        var description: String
        var repo: String
        var id: String { repo }
        var avatarURL: URL? { URL(string: "https://github.com/\(author).png?size=96") }
        var repoURL: URL? { URL(string: "https://github.com/\(repo)") }
    }

    private let credits: [Credit] = [
        Credit(author: "x59420", project: "DTV Live",
               description: "本项目作者，五平台 iOS 版",
               repo: "x59420/dtv-live"),
        Credit(author: "chen-zeong", project: "DTV / dtv_mobile",
               description: "上游项目，四平台接口与局域网同步协议来源",
               repo: "chen-zeong/dtv_mobile"),
        Credit(author: "xiaoyaocz", project: "AllLive",
               description: "哔哩哔哩/斗鱼/虎牙/抖音接口与弹幕来源",
               repo: "xiaoyaocz/AllLive"),
        Credit(author: "superxyline", project: "Focus Live",
               description: "快手接口与断流自愈、互推、WebDAV 思路参考",
               repo: "superxyline/purelive"),
        Credit(author: "liuchuancong", project: "pure_live",
               description: "多平台直播聚合思路参考",
               repo: "liuchuancong/pure_live"),
        Credit(author: "chenggx", project: "douyin-parse-danmu",
               description: "抖音弹幕签名 webmssdk.js 来源",
               repo: "chenggx/douyin-parse-danmu"),
        Credit(author: "hua0512", project: "webmssdk.js",
               description: "抖音弹幕签名脚本修改版作者",
               repo: "hua0512"),
        Credit(author: "videolan", project: "VLCKit",
               description: "FLV 播放内核，唯一第三方依赖（LGPL-2.1）",
               repo: "videolan/vlckit"),
    ]

    var body: some View {
        List(credits) { credit in
            if let repoURL = credit.repoURL {
                Link(destination: repoURL) { row(credit) }
            } else {
                row(credit)
            }
        }
        .navigationTitle("鸣谢")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarVisibility(.hidden, for: .tabBar)
    }

    private func row(_ credit: Credit) -> some View {
        HStack(spacing: 12) {
            Color.clear.overlay {
                AsyncImage(url: credit.avatarURL) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Circle().fill(.quaternary)
                        .overlay { Image(systemName: "person.fill").foregroundStyle(.secondary) }
                }
            }
            .frame(width: 44, height: 44)
            .clipped()
            .clipShape(Circle())
            .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("\(credit.project) · \(credit.author)")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(.primary)
                    .lineLimit(1)
                Text(credit.description)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }
            Spacer()
            Image(systemName: "arrow.up.right")
                .font(.caption.weight(.semibold))
                .foregroundStyle(.tertiary)
                .accessibilityHidden(true)
        }
        .padding(.vertical, 2)
    }
}

struct LicensesView: View {
    var body: some View {
        List {
            Section("VLCKit") {
                Text("FLV 播放内核，VideoLAN 出品，LGPL-2.1 许可。源码：github.com/videolan/vlckit")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            Section("致谢") {
                Text("直播数据来自各平台公开接口；局域网同步协议与桌面/安卓 DTV 兼容。上游与依赖作者见「鸣谢」页。")
                    .font(.footnote).foregroundStyle(.secondary)
            }
        }
        .navigationTitle("开源许可")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarVisibility(.hidden, for: .tabBar)
    }
}

struct PrivacyView: View {
    var body: some View {
        List {
            Section {
                Text("关注、最近、搜索历史和设置只存在本机。登录凭据存在系统钥匙串。应用不收集、不上传个人数据；局域网共享只在你主动开始时、同一局域网内传输关注数据。")
                    .font(.footnote).foregroundStyle(.secondary)
            }
        }
        .navigationTitle("隐私说明")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarVisibility(.hidden, for: .tabBar)
    }
}

/// More tab：账号（五平台登录）、设置、数据同步、关于。
struct MoreView: View {
    @State private var loginPlatform: Platform?
    @State private var loginStateVersion = 0
    @State private var showSync = false
    @State private var logoutPlatform: Platform?
    @State private var confirmClearCache = false

    var body: some View {
        NavigationStack {
            List {
                Section("账号登录") {
                    ForEach(Platform.allCases) { platform in
                        accountRow(platform)
                            .id("\(platform.rawValue)-\(loginStateVersion)")
                            .swipeActions {
                                if isLoggedIn(platform) {
                                    Button("退出登录", role: .destructive) { logoutPlatform = platform }
                                }
                            }
                    }
                }
                Section {
                    NavigationLink {
                        SettingsView()
                    } label: {
                        Label("设置", systemImage: "gearshape")
                    }
                    Button { showSync = true } label: {
                        HStack {
                            Label("数据同步（导入 / 共享）", systemImage: "arrow.triangle.2.circlepath")
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption.weight(.semibold)).foregroundStyle(.tertiary)
                        }
                    }
                    .foregroundStyle(.primary)
                    Button(role: .destructive) { confirmClearCache = true } label: {
                        Label("清理缓存", systemImage: "trash")
                    }
                }
                Section("关于") {
                    LabeledContent("版本", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.1.0")
                    LabeledContent("构建", value: Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1")
                    NavigationLink("日志") { LogView() }
                    NavigationLink("鸣谢") { CreditsView() }
                    NavigationLink("开源许可") { LicensesView() }
                    NavigationLink("隐私说明") { PrivacyView() }
                }
            }
            .themedPageBackground()
            .navigationTitle("More")
            // 根页不能显式写 toolbarVisibility(.visible, for: .tabBar)：
            // 它会盖住子页（设置/鸣谢/开源许可/隐私说明）的隐藏，Dock 就不藏了。
            // 不写就是默认显示，返回 More 时 Dock 自动回来。
            .sheet(item: $loginPlatform, onDismiss: { loginStateVersion += 1 }) { LoginView(platform: $0) }
            .sheet(isPresented: $showSync) { SyncView() }
            .destructiveConfirmation("清理缓存？",
                                     message: "只清图片等网络缓存，不影响关注和设置。",
                                     confirmTitle: "清理",
                                     isPresented: $confirmClearCache) {
                URLCache.shared.removeAllCachedResponses()
            }
            .destructiveConfirmation("退出\(logoutPlatform?.rawValue ?? "")登录？",
                                     confirmTitle: "退出登录",
                                     isPresented: Binding(get: { logoutPlatform != nil },
                                                          set: { if !$0 { logoutPlatform = nil } })) {
                if let platform = logoutPlatform { LoginService.shared.clearLogin(platform) }
                logoutPlatform = nil
                loginStateVersion += 1
            }
        }
    }

    private func isLoggedIn(_ platform: Platform) -> Bool {
        LoginService.shared.hasLogin(platform)
    }

    private func accountRow(_ platform: Platform) -> some View {
        Button { loginPlatform = platform } label: {
            HStack(spacing: 12) {
                Image(systemName: icon(platform))
                    .font(.body.weight(.semibold)).foregroundStyle(.white)
                    .frame(width: 30, height: 30)
                    .background(color(platform), in: RoundedRectangle(cornerRadius: 7))
                    .accessibilityHidden(true)
                Text("\(platform.rawValue)账号")
                Spacer()
                Text(status(platform)).foregroundStyle(.secondary)
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold)).foregroundStyle(.tertiary)
            }
        }
        .foregroundStyle(.primary)
    }

    private func status(_ platform: Platform) -> String {
        if platform == .douyu, LoginService.shared.hasDouyuLogin() {
            let name = LoginService.shared.douyuUserName()
            return name.isEmpty ? "已登录" : name
        }
        return isLoggedIn(platform) ? "已登录" : "未登录"
    }

    private func icon(_ platform: Platform) -> String {
        switch platform {
        case .bilibili: "play.tv.fill"
        case .douyin: "music.note"
        case .douyu: "fish.fill"
        case .huya: "pawprint.fill"
        case .kuaishou: "bolt.fill"
        }
    }

    private func color(_ platform: Platform) -> Color {
        switch platform {
        case .bilibili: .pink
        case .douyin: .black
        case .douyu: .orange
        case .huya: .yellow
        case .kuaishou: .red
        }
    }
}


/// 日志页：闪退后打开看最后一行崩在哪；可分享、可清空。
struct LogView: View {
    @State private var text = ""
    var body: some View {
        ScrollView {
            Text(text.isEmpty ? "暂无日志" : text)
                .font(.system(.footnote, design: .monospaced))
                .textSelection(.enabled)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(16)
        }
        .navigationTitle("日志")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarVisibility(.hidden, for: .tabBar)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                ShareLink(item: text.isEmpty ? "暂无日志" : text) {
                    Image(systemName: "square.and.arrow.up")
                }
                Button("清空", role: .destructive) {
                    CrashLog.clear(); text = ""
                }
            }
        }
        .onAppear { text = CrashLog.read() }
    }
}
