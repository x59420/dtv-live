import Foundation

/// 抖音服务：照安卓 dtv-glass `platform/douyin/` 移植
/// （ABogus.kt、DouyinWebApiAndroid.kt、DouyinResponseParser.kt、DouyinCookieManager.kt）。
/// 分类数据内嵌自安卓 assets/categories/douyin_categories.json（二级分类 id 编码为
/// "partitionType_partition"，与安卓 href 末两段一致）。
/// 与安卓的差异：安卓强制刷新 cookie 走 WebView 加载 live.douyin.com，iOS 服务层改为
/// 普通 GET 同一地址收集 Set-Cookie；拿不到 ttwid 时回退已存 cookie / 内置兜底 cookie。
struct DouyinService {
    static let shared = DouyinService()

    /// 与安卓 DEFAULT_USER_AGENT 一致，a_bogus 签名也按这个 UA 计算。
    static let userAgent =
        "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.5845.97 Safari/537.36 Core/1.116.567.400 QQBrowser/19.7.6764.400"

    /// 与安卓 DEFAULT_COOKIE 一致的兜底 ttwid，未存到新 cookie 前先用它发首个请求。
    private static let fallbackCookie =
        "ttwid=1%7C2iDIYVmjzMcpZ20fcaFde0VghXAA3NaNXE_SLR68IyE%7C1761045455%7Cab35197d5cfb21df6cbb2fa7ef1c9262206b062c315b9d04da746d0b37dfbc7d"

    private let session: URLSession = {
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        return URLSession(configuration: config)
    }()

    // MARK: - 分类

    var categories: [LiveCategory] {
        Self.rawCategories.map { group in
            LiveCategory(id: group.0, name: group.0,
                         children: group.1.map { LiveCategory(id: $0.1, name: $0.0) })
        }
    }

    /// (一级分类名, [(二级分类名, "partitionType_partition")])
    private static let rawCategories: [(String, [(String, String)])] = [
        ("射击游戏", [("和平精英", "1_1010032"), ("CSGO", "1_1010003"), ("守望先锋", "1_1010339"), ("穿越火线", "1_1010037"), ("暗区突围：无限", "1_1011124"), ("三角洲行动", "1_1011032"), ("无畏契约", "1_1010017"), ("绝地求生", "1_1010026"), ("暗区突围", "1_1010018"), ("穿越火线：枪战王者", "1_1010015"), ("Apex英雄", "1_1010002"), ("逆战", "1_1010132"), ("使命召唤手游", "1_1010080"), ("萤火突击", "1_1010214"), ("荒野行动", "1_1010064"), ("反恐精英OL", "1_1010336"), ("使命召唤", "1_1010329"), ("逃离塔科夫", "1_1010104"), ("漫威争锋", "1_1011240"), ("界外狂潮", "1_1011310"), ("生死狙击2", "1_1010068"), ("彩虹六号：围攻", "1_1010402"), ("生死狙击", "1_1010409"), ("高能英雄", "1_1010198"), ("战术小队", "1_1010445"), ("The Finals", "1_1010593"), ("堡垒之夜", "1_1010383"), ("战地5", "1_1010177"), ("战地1", "1_1010367"), ("远光84", "1_1010187"), ("超凡先锋", "1_1010144"), ("香肠派对", "1_1010050"), ("卡拉彼丘", "1_1010168"), ("迷你枪战精英", "1_1010460"), ("不羁联盟", "1_1010592"), ("全民枪神：边境王者", "1_1010645")]),
        ("竞技游戏", [("英雄联盟手游", "1_1010023"), ("永劫无间", "1_1010016"), ("魔兽争霸3", "1_1010350"), ("第五人格", "1_1010041"), ("金铲铲之战", "1_1010055"), ("云顶之弈", "1_1010005"), ("英雄联盟", "1_1010014"), ("王者荣耀", "1_1010045"), ("QQ飞车端游", "1_1010146"), ("巅峰极速", "1_1010007"), ("DOTA1", "1_1010341"), ("QQ飞车手游", "1_1010033"), ("DOTA2", "1_1010093"), ("炉石传说", "1_1010397"), ("永劫无间手游", "1_1010278"), ("坦克世界", "1_1010340"), ("红色警戒2", "1_1010102"), ("决胜巅峰", "1_1010292"), ("三国杀", "1_1010061"), ("跑跑卡丁车", "1_1010331"), ("跑跑卡丁车官方竞速版", "1_1010131"), ("战争雷霆", "1_1010170"), ("极品飞车：集结", "1_1010686"), ("星际争霸", "1_1010483"), ("至暗时刻", "1_1010435"), ("实况足球", "1_1010030"), ("极限竞速：地平线5", "1_1010429"), ("战舰世界", "1_1010418"), ("恐惧饥荒", "1_1010430"), ("全明星街球派对", "1_1010180"), ("鹅鸭杀", "1_1010167"), ("宝可梦大集结", "1_1010027"), ("狼人杀", "1_1010313"), ("决战！平安京", "1_1010057"), ("哈利波特：魔法觉醒", "1_1010054"), ("极限竞速：地平线4", "1_1010353"), ("皇室战争", "1_1010230"), ("极品飞车", "1_1010264"), ("猫和老鼠", "1_1010327"), ("逃跑吧！少年", "1_1010058"), ("荒野乱斗", "1_1010138"), ("星际争霸2", "1_1010509"), ("最强NBA", "1_1010107"), ("王牌竞速", "1_1010524"), ("曙光英雄", "1_1010381"), ("狂野飙车9：竞速传奇", "1_1010532"), ("梦三国", "1_1010597"), ("坦克世界：闪电战", "1_1010395"), ("红色警戒3", "1_1010510"), ("太空杀", "1_1010208"), ("游戏王：决斗链接", "1_1010378")]),
        ("单机游戏", [("植物大战僵尸", "1_1010324"), ("黑神话：悟空", "1_1010358"), ("俄罗斯钓鱼4", "1_1011048"), ("星露谷物语", "1_1010791"), ("方舟", "1_1010100"), ("饥荒", "1_1010335"), ("艾尔登法环", "1_1010087"), ("人渣", "1_1010326"), ("拳皇97", "1_1010334"), ("荒野大镖客2", "1_1010363"), ("泰拉瑞亚", "1_1010396"), ("实况足球", "1_1010030"), ("极限竞速：地平线5", "1_1010429"), ("只狼：影逝二度", "1_1010149"), ("猛兽派对", "1_1010038"), ("幻兽帕鲁", "1_1010981"), ("双影奇境", "1_1010436"), ("绝地潜兵2", "1_1011000"), ("骑马与砍杀2：霸主", "1_1010401"), ("都市：天际线", "1_1010142"), ("木筏求生", "1_1010408"), ("塞尔达传说：旷野之息", "1_1010081"), ("拳皇98", "1_1010407"), ("The Finals", "1_1010593"), ("战地5", "1_1010177"), ("战神", "1_1010788"), ("英雄无敌3", "1_1011119"), ("宝可梦朱紫", "1_1010847"), ("街头霸王2", "1_1010352"), ("街头霸王6", "1_1010361"), ("极限竞速：地平线4", "1_1010353"), ("命运2", "1_1010422"), ("战地1", "1_1010367"), ("星际战甲", "1_1010250"), ("森林之子", "1_1010783"), ("链在一起", "1_1011170"), ("缉私警察", "1_1010769"), ("不祥之夜：回魂", "1_1011089"), ("赛博朋克2077", "1_1010128"), ("怪物猎人：崛起", "1_1010420"), ("全面战争：三国", "1_1010779"), ("潜水员戴夫", "1_1010626"), ("塞尔达传说：王国之泪", "1_1010082"), ("仁王", "1_1010774"), ("三国志14", "1_1010514"), ("死亡搁浅", "1_1010777"), ("不羁联盟", "1_1010592"), ("禁闭求生", "1_1010247"), ("天国拯救2", "1_1011399"), ("人类：一败涂地", "1_1010130"), ("第一后裔", "1_1011175"), ("NBA 2K22", "1_1010417"), ("鬼谷八荒", "1_1010224"), ("无主之地3", "1_1010512"), ("暖雪", "1_1010472"), ("冰与火之舞", "1_1011146"), ("消逝的光芒2：人与仁之战", "1_1010433"), ("鬼泣5", "1_1010246"), ("猎人：荒野的召唤", "1_1010441"), ("匹诺曹的谎言", "1_1010320"), ("从军", "1_1011394"), ("泰坦陨落", "1_1010784"), ("超级马里奥制造", "1_1010442"), ("博德之门3", "1_1010640"), ("女神异闻录5", "1_1010171"), ("刺客信条：奥德赛", "1_1010485"), ("最终幻想 16", "1_1010316"), ("i wanna", "1_1010776"), ("看门狗2", "1_1010790"), ("掘地求升", "1_1011136"), ("Shooterspool", "1_1011108"), ("极限国度", "1_1010434"), ("流放之路", "1_1010411"), ("致命公司", "1_1010846"), ("三国志11", "1_1010515")]),
        ("棋牌游戏", [("JJ象棋", "1_1010063"), ("JJ斗地主", "1_1010004"), ("途游斗地主", "1_1010012"), ("JJ麻将", "1_1010094"), ("指尖四川麻将", "1_1010040"), ("天天象棋", "1_1010060"), ("欢乐斗地主", "1_1010062"), ("微乐斗地主", "1_1010714"), ("开运麻将", "1_1010711"), ("微乐四川麻将", "1_1010710"), ("芒果斗地主", "1_1010028"), ("多乐升级", "1_1010721"), ("腾讯欢乐麻将", "1_1010059"), ("多乐够级", "1_1010720"), ("禅游斗地主", "1_1010098"), ("富豪麻将", "1_1010101"), ("途游象棋", "1_1010553")]),
        ("休闲益智", [("蛋仔派对", "1_1010011"), ("我的世界", "1_1010022"), ("元梦之星", "1_1010263"), ("球球大作战", "1_1010010"), ("沙盒与副本：英勇之地", "1_1010699"), ("开心消消乐", "1_1010520"), ("迷你世界", "1_1010046"), ("忍者必须死3", "1_1010129"), ("贪吃蛇大作战", "1_1010056"), ("天天台球", "1_1010806"), ("罗布乐思", "1_1010523"), ("地铁跑酷", "1_1010099"), ("台球帝国", "1_1010921"), ("天天酷跑", "1_1010410"), ("创世战车", "1_1010639"), ("腾讯桌球", "1_1010121"), ("创造与魔法", "1_1010399"), ("群雄逐鹿", "1_1010895"), ("阿瑞斯病毒2", "1_1010272")]),
        ("角色扮演", [("燕云十六声", "1_1010271"), ("火影忍者手游", "1_1010042"), ("魔兽世界", "1_1010150"), ("原神", "1_1010039"), ("地下城与勇士", "1_1010092"), ("大话西游2", "1_1010205"), ("梦幻西游手游", "1_1010051"), ("逆水寒手游", "1_1010083"), ("地下城与勇士：起源", "1_1010234"), ("鸣潮", "1_1010159"), ("梦幻西游", "1_1010053"), ("光遇", "1_1010035"), ("剑网3", "1_1010249"), ("七日世界", "1_1010558"), ("命运方舟", "1_1010233"), ("诛仙世界", "1_1010151"), ("明日之后", "1_1010006"), ("火炬之光：无限", "1_1010241"), ("绝区零", "1_1010155"), ("无限暖暖", "1_1010253"), ("问道", "1_1010116"), ("逆水寒", "1_1010364"), ("龙之谷世界", "1_1010181"), ("洛克王国", "1_1010203"), ("航海王：壮志雄心", "1_1011139"), ("大话西游", "1_1010143"), ("神武4", "1_1010125"), ("只狼：影逝二度", "1_1010149"), ("暗黑破坏神：不朽", "1_1010096"), ("梦幻新诛仙", "1_1010315"), ("星球：重启", "1_1010193"), ("冒险岛：枫之传说", "1_1010311"), ("晶核", "1_1010044"), ("一梦江湖", "1_1010412"), ("射雕", "1_1010245"), ("石器时代：觉醒", "1_1010487"), ("新完美世界", "1_1010257"), ("妄想山海", "1_1010533"), ("航海王热血航线", "1_1010231"), ("命运2", "1_1010422"), ("仙剑世界", "1_1010212"), ("黎明觉醒：生机", "1_1010029"), ("新大话西游3", "1_1010568"), ("星际战甲", "1_1010250"), ("崩坏3", "1_1010020"), ("长安幻想", "1_1010097"), ("塔瑞斯世界", "1_1010270"), ("新天龙八部", "1_1010266"), ("月圆之夜", "1_1010024"), ("元气骑士", "1_1010343"), ("归龙潮", "1_1010153"), ("尘白禁区", "1_1010086"), ("战双帕弥什", "1_1010089"), ("失落城堡", "1_1010223"), ("元气骑士前传", "1_1010182"), ("激战2", "1_1010405"), ("暖雪", "1_1010472"), ("苍翼：混沌效应", "1_1010604"), ("战斗法则", "1_1010646"), ("仙境传说：爱如初见", "1_1010679"), ("无主之地3", "1_1010512"), ("行侠仗义五千年", "1_1010248"), ("博德之门3", "1_1010640"), ("天涯明月刀", "1_1010119"), ("匹诺曹的谎言", "1_1010320"), ("女神异闻录5", "1_1010171"), ("一念逍遥", "1_1010112"), ("天龙八部2：飞龙战天", "1_1010120"), ("斗罗大陆：史莱克学院", "1_1010259"), ("全境封锁2", "1_1010199"), ("流放之路", "1_1010411")]),
        ("策略卡牌", [("崩坏：星穹铁道", "1_1010043"), ("植物大战僵尸", "1_1010324"), ("三国志·战略版", "1_1010009"), ("阴阳师", "1_1010025"), ("明日方舟", "1_1010013"), ("漫威终极逆转", "1_1011150"), ("率土之滨", "1_1010021"), ("万国觉醒", "1_1010105"), ("恋与深空", "1_1010084"), ("海岛奇兵", "1_1010385"), ("部落冲突", "1_1010145"), ("斗罗大陆：魂师对决", "1_1010365"), ("植物大战僵尸2", "1_1010067"), ("赛尔号", "1_1010521"), ("奥奇传说", "1_1010419"), ("如鸢", "1_1010192"), ("蔚蓝档案", "1_1010289"), ("无尽的拉格朗日", "1_1010008"), ("重返未来1999", "1_1010196"), ("战火勋章", "1_1010108"), ("文明", "1_1010265"), ("梦幻模拟战", "1_1010394"), ("航海王：燃烧意志", "1_1010574"), ("三国志·战棋版", "1_1010127"), ("闪耀！优俊少女", "1_1010291"), ("三国志11", "1_1010515"), ("小冰冰传奇", "1_1010673")]),
        ("娱乐天地", [("时尚", "2_2823"), ("美食", "2_2786"), ("旅行", "2_2751"), ("舞蹈", "2_2726"), ("户外", "2_2742"), ("运动", "2_2791"), ("音乐", "2_2707"), ("语音互动", "2_2842")]),
        ("科技文化", [("人文艺术", "2_2756"), ("教育", "2_2800")]),
    ]

    // MARK: - 列表（partition/detail/room/v2）

    func list(partition: String, partitionType: String, offset: Int, limit: Int = 30) async throws -> [Streamer] {
        let params: [(String, String)] = [
            ("aid", "6383"),
            ("app_name", "douyin_web"),
            ("live_id", "1"),
            ("device_platform", "web"),
            ("language", "zh-CN"),
            ("enter_from", "web_homepage_hot"),
            ("cookie_enabled", "true"),
            ("screen_width", "1920"),
            ("screen_height", "1080"),
            ("browser_language", "zh-CN"),
            ("browser_platform", "Win32"),
            ("browser_name", "Chrome"),
            ("browser_version", "116.0.0.0"),
            ("count", String(limit)),
            ("offset", String(offset)),
            ("partition", partition),
            ("partition_type", partitionType),
            ("req_from", "2"),
            ("msToken", ""),
        ]
        let query = Self.buildQuery(params)
        let sign = DouyinABogus.generate(query: query, userAgent: Self.userAgent)
        let url = "https://live.douyin.com/webcast/web/partition/detail/room/v2/?\(query)&a_bogus=\(Self.encode(sign))"

        let first = try await get(url, headers: ["User-Agent": Self.userAgent,
                                                  "Cookie": await cookieHeader(forceRefresh: false)])
        updateCookie(from: first.setCookies)
        if !Self.isRetryableFailure(status: first.status, text: first.text) {
            return try Self.parsePartition(first.text)
        }
        let second = try await get(url, headers: ["User-Agent": Self.userAgent,
                                                   "Cookie": await cookieHeader(forceRefresh: true)])
        updateCookie(from: second.setCookies)
        return try Self.parsePartition(second.text)
    }

    private static func parsePartition(_ text: String) throws -> [Streamer] {
        guard let root = jsonObject(text) else {
            throw APIError.unsupported("抖音分区列表接口返回无法解析")
        }
        let status = (root["status_code"] as? NSNumber)?.intValue ?? -1
        guard status == 0 else {
            let message = root.dict("data").string("message")
            throw APIError.unsupported(message.isEmpty ? "抖音分区列表接口错误: status_code=\(status)" : message)
        }
        return root.dict("data").array("data").compactMap { entry in
            let webRid = entry.string("web_rid").trimmingCharacters(in: .whitespaces)
            guard !webRid.isEmpty else { return nil }
            let room = entry.dict("room")
            guard !room.isEmpty else { return nil }
            let owner = room.dict("owner")
            let stats = room.dict("stats")
            let userCount = stats.string("user_count_str").isEmpty
                ? stats.string("total_user_str") : stats.string("user_count_str")
            let title = room.string("title").trimmingCharacters(in: .whitespaces)
            let nickname = owner.string("nickname").trimmingCharacters(in: .whitespaces)
            return Streamer(platform: .douyin, roomId: webRid,
                            name: nickname.isEmpty ? "抖音主播" : nickname,
                            title: title.isEmpty ? "直播中" : title,
                            coverURL: firstURL(room.dict("cover")),
                            avatarURL: firstURL(owner.dict("avatar_thumb")),
                            viewers: parseViewerCount(userCount))
        }
    }

    // MARK: - 搜索 / 进房（room/web/enter）

    /// 与安卓 searchAnchors 一致：抖音没有关键词搜索，输入按 web_rid（房间号）直接进房查。
    /// 差异：安卓查不到也回一张兜底卡片，这里无任何房间信息时回空数组。
    func search(keyword: String) async throws -> [Streamer] {
        let webRid = keyword.trimmingCharacters(in: .whitespaces)
        guard !webRid.isEmpty else { return [] }
        let info = try await fetchEnter(webRid: webRid, retryWhenNoStream: false)
        guard info.hasRoomInfo else { return [] }
        return [Streamer(platform: .douyin, roomId: webRid,
                         name: info.anchorName ?? "抖音主播",
                         title: info.title ?? "直播中",
                         coverURL: nil,
                         avatarURL: info.avatarURL.flatMap { URL(string: $0) },
                         viewers: Self.parseViewerCount(info.viewerCountStr ?? ""),
                         isLive: info.isLive)]
    }

    /// 取流：与安卓 resolveDouyinStreamUrl 一致，HLS 优先（ORIGIN 原画优先），FLV 兜底。
    /// AVPlayer 只能播 HLS；只有 FLV 时仍返回该地址，播放需第三方内核。
    func resolveStream(webRid: String) async throws -> URL {
        let info = try await fetchEnter(webRid: webRid, retryWhenNoStream: true)
        let picked = Self.pickStream(info.hlsPullURLMap) ?? Self.pickStream(info.flvPullURLMap)
        guard let picked, let url = URL(string: picked) else {
            throw APIError.unsupported("未找到抖音播放地址（可能未开播）")
        }
        return url
    }

    private static func pickStream(_ map: [String: String]) -> String? {
        if let origin = map["ORIGIN"] { return origin }
        let rank = ["ORIGIN": 0, "FULL_HD1": 1, "HD1": 2, "SD1": 3, "LD1": 4]
        return map.keys
            .sorted { (rank[$0.uppercased()] ?? 9, $0) < (rank[$1.uppercased()] ?? 9, $1) }
            .first.flatMap { map[$0] }
    }

    struct EnterResult {
        var title: String?
        var anchorName: String?
        var avatarURL: String?
        var coverURL: String?
        var viewerCountStr: String?
        var roomId: String?
        var hlsPullURLMap: [String: String] = [:]
        var flvPullURLMap: [String: String] = [:]
        var isLive: Bool { !hlsPullURLMap.isEmpty || !flvPullURLMap.isEmpty }
        var hasRoomInfo: Bool {
            [title, anchorName, avatarURL, coverURL, roomId]
                .contains { !($0 ?? "").trimmingCharacters(in: .whitespaces).isEmpty }
        }
    }

    func fetchEnter(webRid: String, retryWhenNoStream: Bool) async throws -> EnterResult {
        let params: [(String, String)] = [
            ("aid", "6383"),
            ("app_name", "douyin_web"),
            ("live_id", "1"),
            ("device_platform", "web"),
            ("language", "zh-CN"),
            ("browser_language", "zh-CN"),
            ("browser_platform", "Win32"),
            ("browser_name", "Chrome"),
            ("browser_version", "116.0.0.0"),
            ("web_rid", webRid),
            ("msToken", ""),
        ]
        let query = Self.buildQuery(params)
        let sign = DouyinABogus.generate(query: query, userAgent: Self.userAgent)
        let url = "https://live.douyin.com/webcast/room/web/enter/?\(query)&a_bogus=\(Self.encode(sign))"

        func request(cookie: String) async throws -> HTTPText {
            try await get(url, headers: [
                "User-Agent": Self.userAgent,
                "Referer": "https://live.douyin.com/\(webRid)",
                "Accept-Encoding": "identity",
                "Cookie": cookie,
            ])
        }

        var response = try await request(cookie: await cookieHeader(forceRefresh: false))
        updateCookie(from: response.setCookies)
        var parsed = Self.parseEnter(response.text)
        if Self.isRetryableFailure(status: response.status, text: response.text,
                                   enter: parsed, retryWhenNoStream: retryWhenNoStream) {
            response = try await request(cookie: await cookieHeader(forceRefresh: true))
            updateCookie(from: response.setCookies)
            parsed = Self.parseEnter(response.text)
        }
        return parsed
    }

    private static func parseEnter(_ text: String) -> EnterResult {
        guard let root = jsonObject(text) else { return EnterResult() }
        let data = root.dict("data")
        let room = data.array("data").first ?? [:]
        let user = data.dict("user")
        let streamURL = room.dict("stream_url")
        func stringMap(_ dict: [String: Any]) -> [String: String] {
            dict.compactMapValues { value in
                guard let string = value as? String,
                      !string.trimmingCharacters(in: .whitespaces).isEmpty else { return nil }
                return string
            }
        }
        let stats = room.dict("stats")
        let viewerCount = stats.string("user_count_str").isEmpty
            ? stats.string("total_user_str") : stats.string("user_count_str")
        return EnterResult(
            title: nonEmpty(room.string("title")),
            anchorName: nonEmpty(user.string("nickname")),
            avatarURL: firstURLString(user.dict("avatar_thumb")),
            coverURL: firstURLString(room.dict("cover")),
            viewerCountStr: nonEmpty(viewerCount),
            roomId: nonEmpty(room.string("id_str")) ?? nonEmpty(room.string("id")),
            hlsPullURLMap: stringMap(streamURL.dict("hls_pull_url_map")),
            flvPullURLMap: stringMap(streamURL.dict("flv_pull_url"))
        )
    }

    /// 照安卓 DouyinResponseParser.isRetryableFailure。
    private static func isRetryableFailure(status: Int, text: String,
                                           enter: EnterResult? = nil,
                                           retryWhenNoStream: Bool = true) -> Bool {
        if !(200..<300).contains(status) { return true }
        if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return true }
        guard let root = jsonObject(text) else { return true }
        if let code = (root["status_code"] as? NSNumber)?.intValue, code != 0 { return true }
        guard let enter else { return false }
        if enter.isLive { return false }
        // 有房间信息但没流 = 主播未开播，不重试（安卓同理，避免离线卡片多等一轮）。
        return retryWhenNoStream || !enter.hasRoomInfo
    }

    // MARK: - Cookie（照安卓 DouyinCookieManager）

    private var storedCookie: String? {
        UserDefaults.standard.string(forKey: "dtv_douyin_cookie")
    }

    private func cookieHeader(forceRefresh: Bool) async -> String {
        if !forceRefresh {
            if let stored = storedCookie, Self.hasTtwid(stored) { return stored }
            return Self.fallbackCookie
        }
        // 安卓此处用 WebView 加载首页拿 cookie；iOS 改普通 GET 收集 Set-Cookie。
        if let url = URL(string: "https://live.douyin.com/"),
           let response = try? await get(url.absoluteString, headers: ["User-Agent": Self.userAgent]) {
            let incoming = response.setCookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
            let merged = Self.mergeCookies(existing: storedCookie ?? "", incoming: incoming)
            if Self.hasTtwid(merged) {
                saveCookie(merged)
                return merged
            }
        }
        if let stored = storedCookie, Self.hasTtwid(stored) { return stored }
        return Self.fallbackCookie
    }

    private func updateCookie(from cookies: [HTTPCookie]) {
        guard !cookies.isEmpty else { return }
        let incoming = cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
        let merged = Self.mergeCookies(existing: storedCookie ?? "", incoming: incoming)
        guard Self.hasTtwid(merged) else { return }
        saveCookie(merged)
    }

    private func saveCookie(_ cookie: String) {
        let defaults = UserDefaults.standard
        defaults.set(cookie, forKey: "dtv_douyin_cookie")
        defaults.set(Date().timeIntervalSince1970 * 1000, forKey: "dtv_douyin_cookie_fetched_at")
    }

    private static func mergeCookies(existing: String, incoming: String) -> String {
        var order: [String] = []
        var values: [String: String] = [:]
        for header in [existing, incoming] {
            for rawSegment in header.split(separator: ";") {
                let segment = String(rawSegment)
                guard let index = segment.firstIndex(of: "="), index != segment.startIndex else { continue }
                let key = String(segment[..<index]).trimmingCharacters(in: .whitespaces)
                guard !key.isEmpty else { continue }
                if values[key] == nil { order.append(key) }
                values[key] = String(segment[segment.index(after: index)...])
                    .trimmingCharacters(in: .whitespaces)
            }
        }
        return order.map { "\($0)=\(values[$0] ?? "")" }.joined(separator: "; ")
    }

    private static func hasTtwid(_ cookie: String) -> Bool {
        cookie.split(separator: ";").contains {
            let segment = String($0).trimmingCharacters(in: .whitespaces)
            return segment.hasPrefix("ttwid=") && !segment.dropFirst("ttwid=".count).isEmpty
        }
    }

    // MARK: - HTTP / 工具

    private struct HTTPText {
        var status: Int
        var text: String
        var setCookies: [HTTPCookie]
    }

    private func get(_ urlString: String, headers: [String: String]) async throws -> HTTPText {
        guard let url = URL(string: urlString) else { throw APIError.badURL }
        var request = URLRequest(url: url)
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        let (data, response) = try await session.data(for: request)
        let http = response as? HTTPURLResponse
        var headerFields: [String: String] = [:]
        http?.allHeaderFields.forEach { key, value in
            if let key = key as? String, let value = value as? String { headerFields[key] = value }
        }
        return HTTPText(status: http?.statusCode ?? 0,
                        text: String(data: data, encoding: .utf8) ?? "",
                        setCookies: HTTPCookie.cookies(withResponseHeaderFields: headerFields, for: url))
    }

    private static func buildQuery(_ params: [(String, String)]) -> String {
        params.map { "\(encode($0.0))=\(encode($0.1))" }.joined(separator: "&")
    }

    /// RFC 3986 unreserved 之外全部百分号编码；签名对象就是实际发出的 query 串。
    private static func encode(_ string: String) -> String {
        var out = ""
        for byte in string.utf8 {
            switch byte {
            case 0x41...0x5A, 0x61...0x7A, 0x30...0x39, 0x2D, 0x2E, 0x5F, 0x7E:
                out.append(Character(UnicodeScalar(byte)))
            default:
                out += String(format: "%%%02X", byte)
            }
        }
        return out
    }

    private static func jsonObject(_ text: String) -> [String: Any]? {
        guard let data = text.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: data) else { return nil }
        return object as? [String: Any]
    }

    private static func nonEmpty(_ string: String) -> String? {
        let trimmed = string.trimmingCharacters(in: .whitespaces)
        return trimmed.isEmpty ? nil : trimmed
    }

    private static func firstURLString(_ dict: [String: Any]) -> String? {
        guard let list = dict["url_list"] as? [Any] else { return nil }
        return list.compactMap { $0 as? String }.first { !$0.isEmpty }
    }

    private static func firstURL(_ dict: [String: Any]) -> URL? {
        guard var value = firstURLString(dict) else { return nil }
        if value.hasPrefix("//") { value = "https:" + value }
        return URL(string: value)
    }

    /// "1.2万" / "3.4亿" / 纯数字 → Int（iOS Streamer.viewers 是数字，安卓是文本）。
    static func parseViewerCount(_ text: String) -> Int {
        var value = text.trimmingCharacters(in: .whitespaces)
        var multiplier = 1.0
        if value.hasSuffix("万") { multiplier = 10_000; value = String(value.dropLast()) }
        if value.hasSuffix("亿") { multiplier = 100_000_000; value = String(value.dropLast()) }
        let numeric = value.prefix { $0.isNumber || $0 == "." }
        guard let number = Double(String(numeric)) else { return 0 }
        return Int(number * multiplier)
    }
}

// MARK: - a_bogus 签名（照安卓 ABogus.kt 逐行移植，全部按字节运算）

enum DouyinABogus {
    static func generate(query: String, userAgent: String) -> String {
        let windowEnv = "1920|1080|1920|1040|0|30|0|0|1872|92|1920|1040|1857|92|1|24|Win32"
        let bb = rc4Bb(query: query, userAgent: userAgent, windowEnv: windowEnv,
                       suffix: "cus", arguments: [0, 1, 14])
        let encoded = resultEncrypt(randomString() + bb, table: tables["s4"]!)
        return String(bytes: encoded, encoding: .ascii)! + "="
    }

    private static let tables: [String: [UInt8]] = [
        "s3": Array("ckdp1h4ZKsUB80/Mfvw36XIgR25+WQAlEi7NLboqYTOPuzmFjJnryx9HVGDaStCe".utf8),
        "s4": Array("Dkdpgh2ZmsQB80/MfvV36XI1R45-WUAlEixNLwoqYTOPuzKFjJnry79HbGcaStCe".utf8),
    ]

    private static func rc4(_ plaintext: [UInt8], key: [UInt8]) -> [UInt8] {
        guard !key.isEmpty else { return plaintext }
        var s = (0..<256).map { UInt8($0) }
        var j = 0
        for i in 0..<256 {
            j = (j + Int(s[i]) + Int(key[i % key.count])) & 0xFF
            s.swapAt(i, j)
        }
        var i = 0
        j = 0
        return plaintext.map { ch in
            i = (i + 1) & 0xFF
            j = (j + Int(s[i])) & 0xFF
            s.swapAt(i, j)
            return ch ^ s[(Int(s[i]) + Int(s[j])) & 0xFF]
        }
    }

    private static func leftRotate(_ x: UInt32, _ n: Int) -> UInt32 {
        let r = n & 31
        if r == 0 { return x }
        return (x << UInt32(r)) | (x >> UInt32(32 - r))
    }

    /// SM3（国密哈希），安卓 ABogus.kt 内 Sm3 类的等价实现。
    private static func sm3(_ data: [UInt8]) -> [UInt8] {
        var reg: [UInt32] = [0x7380166F, 0x4914B2B9, 0x172442D7, 0xDA8A0600,
                             0xA96F30BC, 0x163138AA, 0xE38DEE4D, 0xB0FB0E4E]
        var message = data
        let bitLength = UInt64(data.count) * 8
        message.append(0x80)
        while message.count % 64 != 56 { message.append(0) }
        for i in (0..<8).reversed() {
            message.append(UInt8((bitLength >> UInt64(i * 8)) & 0xFF))
        }

        for blockStart in stride(from: 0, to: message.count, by: 64) {
            let block = Array(message[blockStart..<(blockStart + 64)])
            var w = [UInt32](repeating: 0, count: 132)
            for t in 0..<16 {
                let i = 4 * t
                w[t] = (UInt32(block[i]) << 24) | (UInt32(block[i + 1]) << 16)
                    | (UInt32(block[i + 2]) << 8) | UInt32(block[i + 3])
            }
            for j in 16..<68 {
                var a = w[j - 16] ^ w[j - 9] ^ leftRotate(w[j - 3], 15)
                a ^= leftRotate(a, 15) ^ leftRotate(a, 23)
                w[j] = a ^ leftRotate(w[j - 13], 7) ^ w[j - 6]
            }
            for j in 0..<64 { w[j + 68] = w[j] ^ w[j + 4] }

            var (a, b, c, d, e, f, g, h) = (reg[0], reg[1], reg[2], reg[3],
                                             reg[4], reg[5], reg[6], reg[7])
            for j in 0..<64 {
                let tj: UInt32 = j < 16 ? 0x79CC4519 : 0x7A879D8A
                let ff: UInt32 = j < 16 ? a ^ b ^ c : (a & b) | (a & c) | (b & c)
                let gg: UInt32 = j < 16 ? e ^ f ^ g : (e & f) | (~e & g)
                let ss1 = leftRotate(leftRotate(a, 12) &+ e &+ leftRotate(tj, j), 7)
                let ss2 = ss1 ^ leftRotate(a, 12)
                let tt1 = ff &+ d &+ ss2 &+ w[j + 68]
                let tt2 = gg &+ h &+ ss1 &+ w[j]
                d = c
                c = leftRotate(b, 9)
                b = a
                a = tt1
                h = g
                g = leftRotate(f, 19)
                f = e
                e = tt2 ^ leftRotate(tt2, 9) ^ leftRotate(tt2, 17)
            }
            reg = zip(reg, [a, b, c, d, e, f, g, h]).map { $0 ^ $1 }
        }
        return reg.flatMap { [UInt8($0 >> 24), UInt8(($0 >> 16) & 0xFF),
                              UInt8(($0 >> 8) & 0xFF), UInt8($0 & 0xFF)] }
    }

    private static func resultEncrypt(_ bytes: [UInt8], table: [UInt8]) -> [UInt8] {
        let masks: [Int] = [0xFC0000, 0x3F000, 0xFC0, 0x3F]
        let shifts = [18, 12, 6, 0]
        func longInt(_ round: Int) -> Int {
            let i = round * 3
            let b1 = i < bytes.count ? Int(bytes[i]) : 0
            let b2 = i + 1 < bytes.count ? Int(bytes[i + 1]) : 0
            let b3 = i + 2 < bytes.count ? Int(bytes[i + 2]) : 0
            return (b1 << 16) | (b2 << 8) | b3
        }
        let totalChars = (bytes.count * 4 + 2) / 3
        var out: [UInt8] = []
        out.reserveCapacity(totalChars)
        var round = 0
        var value = longInt(0)
        for i in 0..<totalChars {
            if i / 4 != round {
                round += 1
                value = longInt(round)
            }
            let idx = i % 4
            out.append(table[((value & masks[idx]) >> shifts[idx]) & 0x3F])
        }
        return out
    }

    private static func generRandom(_ randomNum: Int, _ option: [Int]) -> [UInt8] {
        let byte1 = randomNum & 255
        let byte2 = (randomNum >> 8) & 255
        return [UInt8((byte1 & 170) | (option[0] & 85)),
                UInt8((byte1 & 85) | (option[0] & 170)),
                UInt8((byte2 & 170) | (option[1] & 85)),
                UInt8((byte2 & 85) | (option[1] & 170))]
    }

    private static func randomString() -> [UInt8] {
        generRandom(Int(0.123456789 * 10000), [3, 45])
            + generRandom(Int(0.987654321 * 10000), [1, 0])
            + generRandom(Int(0.555555555 * 10000), [1, 5])
    }

    private static func rc4Bb(query: String, userAgent: String, windowEnv: String,
                              suffix: String, arguments: [Int64]) -> [UInt8] {
        let startTime = Int64(Date().timeIntervalSince1970 * 1000)
        let urlList = sm3(sm3(Array((query + suffix).utf8)))
        let cus = sm3(sm3(Array(suffix.utf8)))
        let ua = sm3(resultEncrypt(rc4(Array(userAgent.utf8), key: [0, 1, 14]), table: tables["s3"]!))
        let endTime = startTime + 100

        var b = [Int64](repeating: 0, count: 80)
        b[8] = 3
        b[10] = endTime
        b[16] = startTime
        b[18] = 44

        func splitToBytes(_ num: Int64) -> [Int64] {
            [(num >> 24) & 255, (num >> 16) & 255, (num >> 8) & 255, num & 255]
        }

        let stBytes = splitToBytes(b[16])
        b[20] = stBytes[0]; b[21] = stBytes[1]; b[22] = stBytes[2]; b[23] = stBytes[3]
        b[24] = (b[16] / 256 / 256 / 256 / 256) & 255
        b[25] = (b[16] / 256 / 256 / 256 / 256 / 256) & 255

        let arg0Bytes = splitToBytes(arguments[0])
        b[26] = arg0Bytes[0]; b[27] = arg0Bytes[1]; b[28] = arg0Bytes[2]; b[29] = arg0Bytes[3]

        b[30] = (arguments[1] / 256) & 255
        b[31] = (arguments[1] % 256) & 255
        let arg1Bytes = splitToBytes(arguments[1])
        b[32] = arg1Bytes[0]; b[33] = arg1Bytes[1]

        let arg2Bytes = splitToBytes(arguments[2])
        b[34] = arg2Bytes[0]; b[35] = arg2Bytes[1]; b[36] = arg2Bytes[2]; b[37] = arg2Bytes[3]

        b[38] = Int64(urlList[21]); b[39] = Int64(urlList[22])
        b[40] = Int64(cus[21]); b[41] = Int64(cus[22])
        b[42] = Int64(ua[23]); b[43] = Int64(ua[24])

        let etBytes = splitToBytes(b[10])
        b[44] = etBytes[0]; b[45] = etBytes[1]; b[46] = etBytes[2]; b[47] = etBytes[3]
        b[48] = b[8]
        b[49] = (b[10] / 256 / 256 / 256 / 256) & 255
        b[50] = (b[10] / 256 / 256 / 256 / 256 / 256) & 255

        let pageId: Int64 = 110624
        b[51] = pageId
        let pageBytes = splitToBytes(pageId)
        b[52] = pageBytes[0]; b[53] = pageBytes[1]; b[54] = pageBytes[2]; b[55] = pageBytes[3]

        let aid: Int64 = 6383
        b[56] = aid
        b[57] = aid & 255
        b[58] = (aid >> 8) & 255
        b[59] = (aid >> 16) & 255
        b[60] = (aid >> 24) & 255

        let windowEnvList = Array(windowEnv.utf8)
        b[64] = Int64(windowEnvList.count)
        b[65] = b[64] & 255
        b[66] = (b[64] >> 8) & 255
        b[69] = 0; b[70] = 0; b[71] = 0

        let checksumIndices = [18, 20, 26, 30, 38, 40, 42, 21, 27, 31, 35, 39, 41, 43,
                               22, 28, 32, 36, 23, 29, 33, 37, 44, 45, 46, 47, 48, 49,
                               50, 24, 25, 52, 53, 54, 55, 57, 58, 59, 60, 65, 66, 70, 71]
        let checksum = checksumIndices.reduce(Int64(0)) { $0 ^ b[$1] }
        b[72] = checksum

        let order = [18, 20, 52, 26, 30, 34, 58, 38, 40, 53, 42, 21,
                     27, 54, 55, 31, 35, 57, 39, 41, 43, 22, 28, 32,
                     60, 36, 23, 29, 33, 37, 44, 45, 59, 46, 47, 48,
                     49, 50, 24, 25, 65, 66, 70, 71]
        let plaintext = order.map { UInt8(b[$0] & 0xFF) } + windowEnvList + [UInt8(checksum & 0xFF)]
        return rc4(plaintext, key: [121])
    }
}
