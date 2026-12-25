# DTV iOS

SwiftUI / iOS 27。将来到仓库时放 `ios/`，workflow 草稿在 `.github/workflows/ios.yml`（xcode-27 runner，未签名 IPA），本地未推送、未编译。

## iOS 27 规范（审计结论）
- 标准组件优先：TabView（搜索 tab 用 `role: .search`）/ NavigationStack / List / Form / sheet / Menu / toolbar / searchable / refreshable / swipeActions / Picker / Toggle / Slider / ShareLink / fileImporter / ContentUnavailableView / ProgressView，均为系统组件。
- 液态玻璃只在功能层：底栏、导航栏、工具栏、菜单、弹层全靠系统组件自带玻璃；其余覆盖层/角标一律用系统 `.glassEffect`（build 85 已把 `.ultraThinMaterial` / `.regularMaterial` 全部替换掉），按钮统一 `.glassProminent` / `.glass`。无手搓毛玻璃、无自定义底栏、无自定义弹层、无自定义卡片玻璃。
- 全平台入口在平台页（首页/分类/搜索）导航栏左上角：toolbar `topBarLeading` 按钮，Menu 里 Picker 选平台（带选中勾）。分类页切平台会重新拉分类并把平台回传首页；搜索页搜索栏用 `.searchToolbarBehavior(.minimize)`。
- 内容层保留的非玻璃自绘：直播封面圆角缩略图、视频区 ZStack + 弹幕文字层、登录二维码图——都是内容本身，不是界面框架。
- 审计修正：斗鱼三级分类筛选由手搓 chips 横滚条改标准 Picker 菜单；分类页手搓搜索框改 `.searchable`；设置页 Slider 去固定宽度改整行带数值；搜索页补初始/加载/空结果状态；关注/置顶补 swipeActions；自动小窗开关接线到 AVPlayerViewController；圆角统一连续曲率 `.continuous`。

## build 88 六项反馈修复 + 规范复查
- 搜索：`.searchable(text:isPresented:)` 绑定搜索栏展开态，点关闭/取消收起时
  把进行中的搜索 `cancel` + 清结果，收起后不再后台继续搜、过几秒把结果顶出来。
- 圆角：新增 `DTVRadius`（card 16 / thumbnail 12 / icon 8，全部 `.continuous`），
  封面、卡片、主题预览、平台图标、确认单、浮层 HUD 统一用同一套，散数清零。
- 分类：左侧一级栏加宽到 128 并按行高自适应，分类名两行完整显示；
  「全部」改成标准 List 选中行（nil 选择，系统勾）；右侧网格改自适应列
  （手机两列），格子文字两行居中不截断。
- 灵动岛头像：除 App Group 共享区文件外，再压一张 56px JPEG（≤1.4KB）随
  `ContentState.avatarData` 带过去；侧载签名拿不到 App Group 时 Widget 也能画出人像；
  拉图失败清 key 允许下次重试。
- 播放控件点击无效：根因是控件条 `glassEffect(.interactive())` 吃掉子按钮点按 +
  整块视频区父级手势抢点击。现在手势只挂在画面层，控件条改回 `.glassEffect(.regular)`；
  HLS（AVPlayer）不再显示点了没反应的小窗按钮（离开应用自动小窗）。
- 只出声没画面：VLC 视图未上屏/零尺寸时先不绑 drawable 起 vout（重试到上屏为止）；
  看门狗发现「在出声但无视频尺寸」3 秒后重绑 drawable 起 vout 重试。
  AVPlayer 看门狗：出声无画面时先开回视频轨，再不行重建 item 重试一次；
  纯音频开关在 item 就绪后重新套一次轨道。

## build 87 闪退定位 + 规范第三轮

### 播放闪退（SIGTRAP，起播即崩）
日志里每次都是 `=== 信号崩溃 signal=05`，且最后一行总落在「封面图拉到 / 灵动岛头像共享区不可用」之后。
signal 05 = SIGTRAP，是 Swift 运行时断言，不是原生解码崩。真因：
- `MPMediaItemArtwork(boundsSize:requestHandler:)` 的 requestHandler 由系统（MediaPlayer）在**后台队列**回调；
  Swift 6 下在 `@MainActor` 里写的闭包会继承主线程隔离，系统一回调就 `dispatch_assert_queue`
  断言失败 → SIGTRAP。播放一开始设 Now Playing 封面就必崩，五平台全中。
- 修法：所有交给系统的闭包改在 `nonisolated` 函数里建（`makeArtwork` / `remoteHandler` /
  `generateFrameImage`），闭包不再绑主执行器。同类坑一并处理：
  - `MPRemoteCommandCenter` 播放/暂停/切换回调（锁屏、耳机、CarPlay）
  - `AVAssetImageGenerator.generateCGImageAsynchronously` 截帧回调（截图功能）
  - `AVCaptureDevice.requestAccess` 权限回调（扫码导入）改 async 版
- 顺带修好 VLC 出错上报：`mediaPlayerStateChanged` 参数以前写成 `Notification`，只算「近似匹配」，
  delegate 从来没被调过（FLV 播失败不上报）。改成头文件里的 `VLCMediaPlayerState`，且回调在
  libVLC 线程，只取状态再切主执行器上报。
- 日志补两条面包屑：`锁屏封面已设`、`弹幕首条到达`，下次真出问题能一眼定位到哪一步。

### iOS 27 规范第三轮
- 搜索页去掉页内第二套平台分段控件：平台入口只留导航栏左上角菜单（全平台入口一处）。
- 分类页左栏从手搓 ScrollView + 自绘选中条改标准 `List(.sidebar)` + 系统选择态；
  分类格子改系统 `.glass` / `.glassProminent` 按钮，去掉自绘底色与描边。
- 双击播放提示从 `.black.opacity(0.45)` 圆形底改 `.glassEffect(.regular, in: Circle())`。
- 底部确认单的确认/取消按钮改系统 `.glassProminent`(红) / `.glass`，不再自绘圆角块。
- 关注/置顶编辑态的小图标按钮（取消关注、上移、下移）补齐 44pt 触控区。
- 发弹幕的表情按钮补 44pt 触控区。
- 鸣谢页去掉手搓外链箭头，链接行回到系统 `Link` 着色。
- 日志清空改为规范底部确认（与其他破坏性操作一致）。
- 灵动岛锁屏页去掉手搓 `activityBackgroundTint` / `activitySystemActionForegroundColor`，
  背景交给系统液态玻璃。
- 播放设置里小窗说明按现状改写（FLV 走视频通话小窗，两条线路都支持）。

## build 86 规范第二轮
- 搜索栏统一用工具栏集成形态（去掉旧的 `.navigationBarDrawer` 手搓抽屉位置），`.searchToolbarBehavior(.minimize)` 在搜索页/分类页/关注页/最近页全部生效。
- 底栏加 `.tabBarMinimizeBehavior(.onScrollDown)`（iOS 27 滚动自动收起液态玻璃底栏）；子页隐藏底栏统一 `.toolbarVisibility(.hidden, for: .tabBar)`。
- 触控区补齐 44pt：播放页控件条图标按钮由 34x38 放大到 44x44，控件条用 `.glassEffect(.regular.interactive())`；分类格子最小高度 40→44。
- 其余圆角全部补 `.continuous`（封面、平台图标、主题预览、分类格子、最近行）；醒目留言由手搓橙底改 `.glassEffect(.regular.tint(.orange))`。
- 去掉列表行里手搓的 `chevron.right`（数据同步行、账号行），平台图标黄色底改黑图标保证对比度；数据同步页补 inline 标题、局域网设备行改标准 swipeActions。
- 弹层打开的播放页（深链 / 粘贴链接）导航栏左上角补标准「关闭」按钮，不再只能手势下滑；搜索失败/加载更多失败按钮改系统玻璃样式；搜索结果补下拉重新搜索。
- 亮度调节改用前台窗口场景的屏幕（`UIScreen.main` 在 iOS 26 起废弃）。

## build 85 闪退加固
- 弹幕 WebSocket 握手状态加锁：continuation 只恢复一次（之前 delegate 后台队列与主执行器竞态，可能重复恢复/漏恢复直接崩）；连接失败早于 `waitOpen` 到达时立刻抛出，不再挂起。
- TARS/JCE 解析（`TarsInput`）与抖音 protobuf（`DouyinProto.Reader`）对不可信长度/计数加边界与负数保护（`0..<负数` 会当场 trap），不再越界闪退。
- 播放取流被取消（切房间/退出页面）不再报错、不再触发自愈循环（避免退出后还在后台反复取流起播）。
- 封面缩图尺寸下限 1px；`stop()` 取消状态监听任务；弹幕连接/起播内核补日志面包屑，下次闪退看 More → 日志最后一行即可定位。

## 已做
- 首页五平台切换 + 分页加载 + 下拉刷新；哔哩哔哩、斗鱼、虎牙、抖音列表接口照安卓版移植（抖音 a_bogus 签名已移植）。
- 分类：斗鱼一二三级、哔哩哔哩一二级、虎牙/抖音内置分类、快手八类（热门/网游/单机/手游/棋牌/娱乐/综合/文化，子分类 live_api/category/data）；五平台分类点进列表（虎牙 gid、抖音 partition、斗鱼 cate2/cate3、哔哩哔哩 area、快手 gameboard/non-gameboard）+ 分页。
- 搜索：五平台接口（快手 live_api/search/author）（抖音按房间号进房查，照安卓）；最近/关注/置顶本地持久化、置顶拖动排序、最近删除/清空、关注取消关注。
- 关注页下拉刷新直播状态（force 绕过节流）、进页非 force 刷新、列表直播优先排序（置顶保持手动序）；五平台快照刷新含抖音 enter 接口、快手房间页。
- 播放页 AVPlayer（HLS，系统 PiP）+ VLCKit（FLV，SPM 官方包）；关注/置顶、画质/线路真实切换、弹幕开关/屏蔽词；哔哩哔哩/斗鱼/虎牙/抖音弹幕 WebSocket、快手 feed 轮询（cursor/pullCycleSeconds/在线人数/礼物）+ 弹幕层与屏蔽过滤；左下礼物/进场提示带礼物图标，B站醒目留言（SUPER_CHAT_MESSAGE）橙底突出停留 15 秒。
- 设置：主题模式、强调色、弹幕开关/不透明度/字号/屏蔽词、自动小窗、清缓存、账号登录状态显示。
- 登录：哔哩哔哩、斗鱼扫码二维码生成与轮询，Cookie 存 Keychain 持久化；启动时 safeAuth 续期斗鱼登录态；B站请求（列表/分类/搜索/取流/快照/弹幕参数与 WS 握手）自动带登录 Cookie，只发 bilibili.com 域名、不进播放 CDN 头。
- 快手：匿名 Cookie（先 GET 首页收 Set-Cookie 缓存、401/403 刷新重试）；首页 live_api/home/list、分类、搜索、房间页 /u/{id} 的 __INITIAL_STATE__ 取流（playUrls adaptationSet/representation，h264 优先、HLS/FLV 按后缀分线路/画质）、关注快照、导入共享 KUAISHOU 映射。接口形状参考 focuslive 公开说明（AGPL，只参考接口不抄代码）。
- 礼物目录：斗鱼进房拉 gift.douyucdn.cn/api/gift/v3/web/list，按 gfid 给 dgb 礼物提示补名称/图标。
- 取流兜底：B站 getRoomPlayInfo 失败/无流时免登录态重试，再试 play-gateway master try_look 试看；斗鱼带登录态取流失败降游客（只带 did）重试。
- 播放自愈：断流/失败自动重连→换线路→重新取流→重载，仍失败自动换台到推荐直播（设置可关）；定时关闭（15-90 分钟）、纯音频（HLS 关视频轨、FLV 只遮画面）、音量、截当前帧分享（仅 HLS）、iPad 键盘快捷键（空格/D/F/A）、系统快捷方式（Siri/快捷指令打开首页/关注/搜索）。
- 弹幕增强：发弹幕（仅哔哩哔哩登录后 msg/send+csrf，其余平台需各自登录签名未接并在界面标注）、表情点选插入、相同弹幕合并 ×n、屏蔽词+屏蔽用户、样式（飘屏时长/区域/阴影描边/颜色/字号/不透明度）、省电（限条降帧，低电量模式自动）。
- 关注增强：三态（未关注/关注/特别关注，点按循环，特别关注星标）、备注名（长按编辑，列表/卡片显示）、关注/最近过滤（搜索+平台+只看直播中+只看特别关注）、链接直达（首页粘贴各平台直播间链接/短链进播放页，dtv:// 深链）、开播提醒（本地通知+BGAppRefresh 后台刷新，系统调度不保证准时）。
- 小组件：关注直播 Widget（小/中尺寸，直播中与特别关注优先，点按 dtv:// 深链直达）；数据经 App Group group.com.dtvg.dtv 共享，侧载签名没给 App Group 时显示占位。
- 备份：加密备份文件（AES-GCM+HKDF 密码派生）、WebDAV 上传/下载（明文或加密，配置存钥匙串）、局域网互推（把我的关注推给对方共享端，对方新版接收合并；安卓旧版不支持会报错说明）。
- 设置-关于-鸣谢：上游与实际依赖作者列表（GitHub 头像+项目+一句描述，点行打开仓库），名单按代码引用核对。
- 导入共享：JSON 导出共享、文件导入、局域网 Bonjour 发现 + HTTP 共享服务端/导入端（38999，协议照安卓 LanSync）。

## 缺 / 待联调
- 未编译验证：Tab role .search、glassProminent、VLCKit SPM tag 等 iOS 27 API 与依赖需 CI 首编确认；本地无 Swift 工具链，只做了代码审计。
- 与安卓端局域网协议、扫码登录、safeAuth 续期、B站登录态画质、五平台取流/弹幕均待真机联调；快手各接口参数名/字段、斗鱼礼物目录字段、B站 play-gateway 试看响应形状均为多键名兜底解析，未联调。
- 抖音登录态/WebView 刷新 Cookie 未接（用安卓同款默认 ttwid + Set-Cookie 收集）；虎牙/抖音无账号登录（照安卓）。
- 小组件 App Group、后台开播提醒、WebDAV/互推/加密均未真机联调；未签名构建下小组件与后台任务可能不工作。
- 虎牙礼物提示（WUP 协议）与醒目留言未做：太复杂，只解聊天弹幕。
- Tab 共 6 个（含搜索 role .search），iPhone 上底栏呈现待真机确认是否符合预期。

<!-- ci retrigger 2026-12-23 -->

<!-- ci retrigger 2026-12-24 runner not acquired, rerun -->

<!-- ci retrigger 2026-12-24 evening: previous run produced no package, rerun -->

<!-- ci retrigger 2026-12-24 21:22 CST: user said continue, rerun iOS build -->

<!-- 重触发编译：2026-12-25 22:06 CST，构建88 提交 ff2774f 未抢到编译机，重新提交触发 -->

<!-- 重触发编译：2026-12-25 22:51 CST，第90/91轮均未抢到编译机，用户说继续，再触发一轮 -->

<!-- 重触发编译：2026-12-25 23:15 CST，第90/91/92轮均未抢到编译机，用户说继续，再触发一轮 -->

<!-- 重触发编译：2026-12-25 23:38 CST，第90/91/92/93轮均未抢到编译机，用户说继续，再触发一轮 -->

<!-- 重触发编译：2026-12-26 00:09 CST，第90/91/92/93/94轮均未抢到编译机，用户说继续，再触发一轮 -->
