import CryptoKit
import Foundation

/// 虎牙服务：照安卓 dtv-glass `platform/huya/` 移植
/// （HuyaLiveListApiAndroid.kt、HuyaSearchApiAndroid.kt、HuyaResponseParsers.kt、
/// HuyaStreamUrlResolverAndroid.kt）。分类数据内嵌自安卓 assets/categories/huya_categories.json
/// （二级分类 id 即 gid）。
/// 与安卓的差异：安卓取流只拼 FLV（ExoPlayer 能播），iOS AVPlayer 只能播 HLS，
/// 故同一份 gameStreamInfoList 里优先取 sHlsUrl 一组字段拼 HLS，没有才回退 FLV
/// （FLV 地址仍返回，播放需第三方内核）；FLV 的 tx 线路调整与强制 http 照安卓保留，
/// HLS 保留原协议。
struct HuyaService {
    static let shared = HuyaService()

    private static let iosMobileUA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1"
    private static let desktopUA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
    private static let webH5Cookie = "huya_ua=webh5&0.1.0&websocket"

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

    /// (一级分类名, [(二级分类名, gid)])
    private static let rawCategories: [(String, [(String, String)])] = [
        ("网游竞技", [("英雄联盟", "1"), ("CS2", "862"), ("无畏契约", "5937"), ("lol云顶之弈", "5485"), ("穿越火线", "4"), ("炉石传说", "393"), ("逆战", "135"), ("DOTA2", "7"), ("DOTA1", "6"), ("地下城与勇士", "2"), ("魔兽争霸3", "4615"), ("坦克世界", "802"), ("网游竞技", "100023"), ("暴雪专区", "100043"), ("射击综合游戏", "100141"), ("棋牌休闲", "100301"), ("军事游戏", "100133"), ("剑灵", "897"), ("桌游", "100305"), ("冒险岛", "2243"), ("传奇", "983"), ("魔兽世界", "8"), ("英魂之刃", "1830"), ("QQ飞车", "9"), ("和平精英模拟器", "71827"), ("诛仙3", "1646"), ("彩虹岛Online", "683"), ("梦三国", "489"), ("燕云十六声", "8019"), ("武林外传一世琴缘", "1661"), ("热血江湖", "387"), ("起凡：群雄逐鹿", "1612"), ("问道", "107"), ("暗黑破坏神", "1123"), ("寻仙", "734"), ("全球使命", "939"), ("炉石战棋", "5751"), ("战舰世界", "1947"), ("守望先锋", "2174"), ("永恒之塔", "446"), ("天翼决", "779"), ("体育游戏", "100135"), ("夺宝传世", "772"), ("虎牙全明星", "65907"), ("格斗游戏", "100299"), ("CFHD", "6079"), ("剑网3", "900"), ("暗区突围：无限", "10963"), ("全面战争：竞技场", "5901"), ("逆水寒", "2952"), ("劲舞团", "2420"), ("黑色沙漠", "1877"), ("征途", "2715"), ("反恐精英Online", "1918"), ("QQ华夏", "1878"), ("荒野行动PC版", "3185"), ("刀塔自走棋", "5017"), ("星际争霸", "5"), ("神武4电脑版", "3227"), ("生死狙击", "2471"), ("反恐行动online", "861"), ("命运方舟", "3058"), ("丝路传说2", "1026"), ("枪神纪", "496"), ("NBA2KOL系列", "3959"), ("FF14", "1111"), ("坦克大战", "4359"), ("铁甲雄兵", "2765"), ("战争雷霆", "624"), ("刀剑英雄", "915"), ("极光世界 弑神传", "514"), ("九阴真经", "1009"), ("天堂", "1966"), ("诛仙世界", "7749"), ("千年3", "878"), ("使命召唤：战区", "5911"), ("御龙在天", "675"), ("全球使命3", "2953"), ("跑跑卡丁车", "162"), ("FIFA Online系列", "100079"), ("FC Online", "3683"), ("新剑侠情缘", "586"), ("QQ三国", "1090"), ("新飞飞(FlyFF)", "1582"), ("命运扳机", "73095"), ("战地之王", "618"), ("流放之路", "427"), ("星际战甲", "627"), ("新天龙八部", "5671"), ("天涯明月刀", "1219"), ("QQ音速", "1085"), ("龙之谷", "15"), ("凡人修仙传Online", "920"), ("激战2", "406"), ("KARDS", "8261"), ("仙剑世界", "8275"), ("征途2", "677"), ("真·三国无双OL", "324"), ("全境封锁2", "5023"), ("魅力飞飞", "2915"), ("无限法则", "3189"), ("斗战神", "591"), ("领地人生", "2282"), ("大话西游：归来", "8239"), ("忍者村大战2", "2369"), ("天谕", "1899"), ("超击突破", "7467"), ("反恐精英Online 2", "1126")]),
        ("单机热游", [("天天吃鸡", "2793"), ("主机游戏", "100032"), ("黑神话：悟空", "6111"), ("我的世界", "1732"), ("方舟", "1997"), ("逃离塔科夫", "3493"), ("单机热游", "100002"), ("互动点播", "5907"), ("鹅鸭杀", "6101"), ("永劫无间", "6219"), ("恐怖游戏", "9453"), ("无主星渊", "74273"), ("怀旧游戏", "100125"), ("流放之路：降临", "73759"), ("部落：上升", "1318"), ("互动剧游", "6919"), ("俄罗斯钓鱼4", "5495"), ("罗布乐思", "5771"), ("怪物猎人：崛起", "6479"), ("怪物猎人物语", "7101"), ("失控进化-rust", "70953"), ("Dread Hunger", "7601"), ("无烬战争", "71831"), ("恐惧之间", "6679"), ("饥荒", "74"), ("Among Us", "6163"), ("艾尔登法环", "5801"), ("育碧游戏", "100139"), ("无人深空", "2566"), ("怪物猎人：荒野", "69017"), ("完蛋！我被美女包围了！", "10199"), ("卧龙：苍天陨落", "7859"), ("星球大战系列", "554"), ("海贼王 寻秘世界", "5097"), ("植物大战僵尸", "485"), ("天国：拯救2", "69105"), ("鬼谷八荒", "6571"), ("刺客信条", "1962"), ("漫威蜘蛛侠", "4249"), ("骑马与砍杀系列", "4783"), ("森林之子", "7943"), ("DayZ独立版", "1125"), ("只狼：影逝二度", "4505"), ("霍格沃茨之遗", "7881"), ("战神：诸神黄昏", "7771"), ("塞尔达传说：王国之泪", "7883"), ("仁王2", "5795"), ("欧洲卡车模拟", "475"), ("音乐游戏", "2761"), ("冰汽时代2", "62603"), ("全面战争", "3521"), ("甜蜜之家", "6739"), ("反转21克", "10013"), ("橙光阅读器", "73363"), ("极限竞速：地平线", "2634"), ("荒野大镖客2", "4319"), ("渡神记", "6231"), ("双人成行", "6737"), ("刺客信条：英灵殿", "6149"), ("不祥之夜：回魂", "10821"), ("双影奇境", "70355"), ("过山车之星", "2853"), ("海底大作战", "3101"), ("战地风云6", "4371"), ("拳皇15", "7609"), ("三国志", "2270"), ("原子之心", "7925"), ("都市：天际线", "2201"), ("港诡实录", "5853"), ("漫漫长夜", "2303"), ("足球小将", "6103"), ("博德之门3", "6147"), ("糖豆人：终极淘汰赛", "6083"), ("猎杀：对决", "3677"), ("消逝的光芒2", "7581"), ("Apex英雄", "5011"), ("中国式网游", "10919"), ("星空", "7857"), ("马里奥赛车8", "5947"), ("最终幻想7：重制版", "5809"), ("界外狂潮", "68167"), ("战锤40K：暗潮", "3016"), ("盗贼之海", "3641"), ("彩虹六号", "2327"), ("幻兽帕鲁", "9961"), ("真三国无双", "1599"), ("死亡之夜", "6129"), ("Dark and Darker", "7905"), ("雾影猎人", "74169"), ("英灵神殿", "6609"), ("无主之地4", "74059"), ("生化危机4重制版", "8013"), ("Stray", "7745"), ("恐鬼症", "6205"), ("文明6", "2650"), ("美丽水世界", "2365"), ("幽灵行动：荒野", "2794"), ("禁闭求生", "6065"), ("纸人", "5257"), ("麋鹿猎人", "44"), ("泡姆泡姆", "72501"), ("恶魔之魂", "6151"), ("沉浮", "6845"), ("冰汽时代", "5725"), ("武装突袭", "465"), ("王国保卫战", "1409"), ("灵魂筹码", "4059"), ("最终幻想16", "7869"), ("对马岛之魂", "6039"), ("环世界", "4865"), ("PPSSPP模拟器", "1804"), ("最终幻想：起源", "7653"), ("仙剑奇侠传七", "6509"), ("瑞奇与叮当", "2455"), ("石油骚动", "2585"), ("看门狗：军团", "6155"), ("碧蓝幻想：Versus", "5869"), ("怪物猎人世界", "3519"), ("边境", "4779"), ("洛克王国", "2864"), ("星露谷物语", "2443"), ("四海兄弟", "5995"), ("幽灵线：东京", "7669"), ("哈迪斯", "6153"), ("矩阵：零日危机", "70261"), ("霓虹深渊", "5743"), ("猛兽派对", "6165"), ("鬼影缠身", "65"), ("实况足球系列", "2596")]),
        ("娱乐天地", [("户外", "2165"), ("星秀", "1663"), ("原创", "6861"), ("体育", "2356"), ("一起看", "2135"), ("交友", "4079"), ("二次元", "2633"), ("颜值", "2168"), ("娱乐", "100022"), ("一起玩", "6613"), ("吃喝玩乐", "100044"), ("互动组队", "5367"), ("虎牙文化", "4089"), ("音乐", "3793"), ("虚拟偶像", "6055"), ("科技", "2408"), ("旅游", "6791"), ("趣分享", "5883"), ("一起买", "7759")]),
        ("手游休闲", [("王者荣耀", "2336"), ("无畏契约：源能行动", "62639"), ("三角洲行动", "9449"), ("和平精英", "3203"), ("金铲铲之战", "7185"), ("王者模拟战", "5699"), ("综合手游", "100029"), ("三国杀", "1669"), ("新游广场", "100052"), ("英雄联盟手游", "6203"), ("火影忍者手游", "2429"), ("DNF手游", "4921"), ("逆水寒手游", "7725"), ("CF手游", "2413"), ("QQ飞车手游", "2928"), ("手游休闲", "100004"), ("摸了个鱼", "9283"), ("MMORPG", "100273"), ("动作游戏", "100197"), ("原神", "5489"), ("二次元手游", "100091"), ("魔兽弧光大作战", "9455"), ("幻塔", "6437"), ("失落之魂", "6053"), ("欢乐斗地主", "1749"), ("欢乐麻将", "1751"), ("英雄联盟电竞经理", "7177"), ("狼人杀手游", "100049"), ("永劫无间手游", "7579"), ("中国象棋", "1671"), ("天天象棋", "4997"), ("崩坏：星穹铁道", "7349"), ("新天龙八部手游", "6945"), ("天天狼人", "2774"), ("第五人格", "3115"), ("虎牙领主争霸", "7529"), ("暗区突围", "7209"), ("SKY光遇", "3719"), ("JJ斗地主", "3841"), ("迷你世界", "2683"), ("决胜巅峰", "7537"), ("荣耀远征", "9385"), ("元梦之星", "9521"), ("暗黑破坏神：不朽", "6385"), ("武侠乂手游", "4929"), ("完美世界手游", "4237"), ("狼人杀", "2785"), ("阴阳师", "2598"), ("奇迹MU：觉醒", "3116"), ("御龙在天手游", "2568"), ("三国志战略版", "5619"), ("妄想山海", "6007"), ("鸣潮", "8037"), ("逃跑吧！少年", "4137"), ("战争冲突", "7449"), ("武林外传手游", "3331"), ("部落冲突", "1797"), ("英雄杀", "2688"), ("绝区零", "7711"), ("斗罗大陆：魂师对决", "6745"), ("三国战纪", "6047"), ("诛仙手游", "2647"), ("掼蛋", "6225"), ("热血江湖手游", "2817"), ("COD手游", "4769"), ("塔瑞斯·世界", "7915"), ("跑跑卡丁车手游", "2620"), ("三国志异闻录", "64259"), ("明末：渊虚之羽", "7363"), ("神域纪元", "10943"), ("率土之滨", "2691"), ("雀魂麻将", "7107"), ("指尖四川麻将", "7215"), ("诛仙2手游", "10533"), ("忍者必须死3", "4041"), ("蛋仔派对", "6909"), ("新剑侠情缘手游", "6259"), ("实况足球", "3741"), ("新笑傲江湖", "5669"), ("斗罗大陆：猎魂世界", "11061"), ("天涯明月刀-赛季版", "5115"), ("军棋", "2561"), ("偃武", "67271"), ("魔力宝贝", "2891"), ("极品飞车：集结", "9421"), ("蛇蛇争霸", "2680"), ("狼人杀官方", "3679"), ("冒险岛：枫之传说", "8005"), ("球球大作战", "2411"), ("一拳超人：最强之男", "4629"), ("游戏王：决斗链接", "4451"), ("单机手游", "2777"), ("皇室战争", "2439"), ("风云", "3061"), ("倩女幽魂手游", "2503"), ("凡人修仙传：人界篇", "8297"), ("斗破苍穹手游", "4337"), ("远光84", "9457"), ("异人之下", "68127"), ("星球：重启", "7681"), ("摩尔庄园", "5981"), ("原始征途", "7713"), ("诸神竞技场", "69373"), ("七日世界", "9995"), ("云上城之歌", "5977"), ("寻仙手游", "2979"), ("问道手游", "2477"), ("崩坏3", "2639"), ("天天酷跑", "1715"), ("伊瑟", "74057"), ("街霸系列", "4295"), ("荒野乱斗", "4613"), ("多多自走棋", "5133"), ("红警OL", "4413"), ("明日之后", "3483"), ("口袋觉醒", "5953"), ("道友请留步", "6629"), ("永恒纪元：戒", "2646"), ("魔力宝贝手机版", "3062"), ("神将三国", "6621"), ("一梦江湖", "3082"), ("饥困荒野", "6491"), ("航海王：燃烧意志", "3943"), ("灌篮高手正版授权手游", "5399"), ("逆战：未来", "7575"), ("英勇之地手游", "72299"), ("自由之战2", "2830"), ("天天吃鸡手机版", "4341"), ("三国战纪2", "6049"), ("哈利波特：魔法觉醒", "5835"), ("香肠派对", "3639"), ("Binary God", "7039"), ("巅峰战舰", "2502"), ("高能英雄", "8359"), ("未来之役", "6831"), ("明日方舟：终末地", "8363"), ("群星纪元", "66203"), ("解限机", "10961"), ("剑侠世界：起源", "9655"), ("火柴人联盟3", "10889"), ("明日方舟", "4925"), ("绝世仙王", "6619"), ("斗罗大陆：武魂觉醒", "6381"), ("洛克王国：世界", "11043"), ("王牌竞速", "6463"), ("米加小镇", "7269"), ("遮天世界", "68657"), ("混沌起源", "5985"), ("黎明觉醒：生机", "6131"), ("创造与魔法", "2931"), ("龙之谷世界", "7797"), ("天天富翁", "1709"), ("斗罗大陆", "6119"), ("天谕手游", "5925"), ("新游推荐", "3160"), ("精灵盛典：黎明", "6123"), ("围棋", "2694"), ("一剑斩仙", "6843"), ("决战平安京", "3064"), ("斗斗堂", "7133"), ("斗罗大陆2：绝世唐门", "6581"), ("巅峰极速", "6979"), ("欢乐升级", "3925"), ("泰拉瑞亚手游", "7059"), ("坦克世界闪击战", "4977"), ("贪吃蛇大作战", "2584"), ("曙光英雄", "6169"), ("腾讯桌球", "2444")]),
    ]

    // MARK: - 列表（liveHttpUI/getLiveList，gid=0 为全部）

    func list(gid: String, page: Int, pageSize: Int = 30) async throws -> [Streamer] {
        let url = "https://live.huya.com/liveHttpUI/getLiveList?iGid=\(gid)&iPageNo=\(page)&iPageSize=\(pageSize)"
        let text = try await getText(url, headers: ["User-Agent": "Mozilla/5.0"])
        guard let root = Self.jsonObject(text) else { return [] }
        var rooms = root.array("vList")
        if rooms.isEmpty { rooms = root.dict("data").array("vList") }
        return rooms.compactMap { room in
            let roomId = room.string("lProfileRoom").trimmingCharacters(in: .whitespaces)
            guard !roomId.isEmpty else { return nil }
            let name = room.string("sNick").trimmingCharacters(in: .whitespaces)
            let title = room.string("sIntroduction").trimmingCharacters(in: .whitespaces)
            let viewers = room.int("lUserCount") != 0 ? room.int("lUserCount") : room.int("lTotalCount")
            return Streamer(platform: .huya, roomId: roomId,
                            name: name.isEmpty ? "虎牙主播" : name,
                            title: title.isEmpty ? "直播中" : title,
                            coverURL: Self.makeURL(room.string("sScreenshot")),
                            avatarURL: Self.makeURL(room.string("sAvatar180")),
                            viewers: viewers)
        }
    }

    // MARK: - 搜索（search.cdn.huya.com）

    func search(keyword: String, page: Int = 1) async throws -> [Streamer] {
        let trimmed = keyword.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return [] }
        let start = max(0, page - 1) * 20
        let params: [(String, String)] = [
            ("m", "Search"), ("do", "getSearchContent"), ("q", trimmed),
            ("uid", "0"), ("v", "1"), ("typ", "-5"), ("livestate", "0"),
            ("rows", "20"), ("start", String(start)),
        ]
        let query = params.map { "\($0.0)=\(Self.encode($0.1))" }.joined(separator: "&")
        // 虎牙搜索偶发 412（风控）：间隔重试两次，仍失败才抛错。
        var text = ""
        var lastError: Error?
        for attempt in 0..<3 {
            do {
                text = try await getText("https://search.cdn.huya.com/?\(query)", headers: [
                    "User-Agent": "Mozilla/5.0",
                    "Referer": "https://www.huya.com/search/",
                    "Origin": "https://www.huya.com",
                    "Accept": "*/*",
                ])
                lastError = nil
                break
            } catch {
                lastError = error
                if attempt < 2 { try? await Task.sleep(for: .milliseconds(600 * (attempt + 1))) }
            }
        }
        if let lastError { throw lastError }
        guard let root = Self.jsonObject(text) else { return [] }
        return root.dict("response").dict("1").array("docs").compactMap { room in
            let roomId = room.string("room_id").trimmingCharacters(in: .whitespaces)
            guard !roomId.isEmpty, roomId != "0" else { return nil }
            let name = stripHighlightTags(room.string("game_nick")).trimmingCharacters(in: .whitespaces)
            let title = stripHighlightTags(room.string("live_intro")).trimmingCharacters(in: .whitespaces)
            let cover = [room.string("game_screenshot"), room.string("sScreenshot"), room.string("screenshot")]
                .first { !$0.isEmpty } ?? ""
            return Streamer(platform: .huya, roomId: roomId,
                            name: name.isEmpty ? "虎牙主播" : name,
                            title: title.isEmpty ? "暂无标题" : title,
                            coverURL: Self.makeURL(cover),
                            avatarURL: Self.makeURL(room.string("game_avatarUrl180")),
                            viewers: 0,
                            isLive: Self.boolValue(room["gameLiveOn"]) ?? false)
        }
    }

    // MARK: - 取流（房间页 HTML 里的 stream JSON + antiCode 签名）

    func resolveStream(roomId: String) async throws -> URL {
        let candidates = try await fetchCandidates(roomId: roomId)
        let hls = candidates.filter { $0.isHLS }
        let pool = hls.isEmpty ? candidates : hls
        guard let best = pool.min(by: { Self.cdnRank($0.cdn) < Self.cdnRank($1.cdn) }),
              let url = URL(string: best.url) else {
            throw APIError.unsupported("虎牙未找到可用播放地址（可能未开播）")
        }
        return url
    }

    /// 安卓线路优先级：al > hs > tx（tx 可能 302 到带下划线域名，TLS/SNI 出问题）。
    private static func cdnRank(_ cdn: String) -> Int {
        switch cdn.lowercased() {
        case "al": 0
        case "hs": 1
        case "tx": 2
        default: 3
        }
    }

    private struct Candidate {
        var cdn: String
        var url: String
        var isHLS: Bool
    }

    private func fetchCandidates(roomId: String) async throws -> [Candidate] {
        let desktop = try await fetchRoomHTML(roomId: roomId, mobile: false)
        let desktopCandidates = Self.parseCandidates(desktop)
        if !desktopCandidates.isEmpty { return desktopCandidates }
        let mobile = try await fetchRoomHTML(roomId: roomId, mobile: true)
        return Self.parseCandidates(mobile)
    }

    private func fetchRoomHTML(roomId: String, mobile: Bool) async throws -> String {
        let headers: [String: String] = mobile
            ? ["User-Agent": Self.iosMobileUA,
               "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
               "Referer": "https://m.huya.com/",
               "Accept-Language": "zh-CN,zh;q=0.9,en-US;q=0.6,en;q=0.4",
               "Cookie": Self.webH5Cookie]
            : ["User-Agent": Self.desktopUA,
               "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
               "Referer": "https://www.huya.com/",
               "Accept-Language": "zh-CN,zh;q=0.9,en-US;q=0.6,en;q=0.4",
               "Cookie": Self.webH5Cookie]
        return try await getText("https://www.huya.com/\(roomId)", headers: headers)
    }

    private static func parseCandidates(_ html: String) -> [Candidate] {
        guard let regex = try? NSRegularExpression(
            pattern: #"stream:\s*(\{"data".*?),"iWebDefaultBitRate"#,
            options: [.dotMatchesLineSeparators]),
              let match = regex.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
              match.numberOfRanges > 1,
              let range = Range(match.range(at: 1), in: html),
              let root = jsonObject(String(html[range]) + "}"),
              let first = root.array("data").first
        else { return [] }

        return first.array("gameStreamInfoList").compactMap { item in
            let cdn = item.string("sCdnType")
            let streamName = item.string("sStreamName")
            guard !streamName.isEmpty else { return nil }
            // iOS 优先 HLS 一组，安卓只用 FLV 一组；两组 antiCode 签名算法相同。
            let groups: [(url: String, suffix: String, anti: String, isHLS: Bool)] = [
                (item.string("sHlsUrl"), item.string("sHlsUrlSuffix"), item.string("sHlsAntiCode"), true),
                (item.string("sFlvUrl"), item.string("sFlvUrlSuffix"), item.string("sFlvAntiCode"), false),
            ]
            for group in groups where !group.url.isEmpty && !group.suffix.isEmpty && !group.anti.isEmpty {
                guard let antiParams = try? generateWebAntiCode(streamName: streamName, antiCode: group.anti)
                else { continue }
                var base = group.url
                while base.hasSuffix("/") { base = String(base.dropLast()) }
                var url = "\(base)/\(streamName).\(group.suffix)?\(antiParams)"
                if url.hasPrefix("//") { url = "https:" + url }
                if !group.isHLS { url = adjustTxStreamURL(url, cdn: cdn) }
                return Candidate(cdn: cdn, url: url, isHLS: group.isHLS)
            }
            return nil
        }
    }

    /// 照安卓 generateWebAntiCode：fm base64 解出 wsSecret 前缀，拼 uid/seqid/wsTime 后 MD5。
    private static func generateWebAntiCode(streamName: String, antiCode: String) throws -> String {
        let params = parseQuery(antiCode.replacingOccurrences(of: "&amp;", with: "&"))
        guard let fm = params["fm"], let ctype = params["ctype"], let fs = params["fs"] else {
            throw APIError.unsupported("虎牙 antiCode 缺少 fm/ctype/fs")
        }
        let fmDecoded = fm.removingPercentEncoding ?? fm
        var base64 = fmDecoded
        while base64.count % 4 != 0 { base64 += "=" }
        guard let fmData = Data(base64Encoded: base64),
              let fmPlain = String(data: fmData, encoding: .utf8) else {
            throw APIError.unsupported("虎牙 antiCode 的 fm 解码失败")
        }
        let wsPrefix = fmPlain.split(separator: "_").first.map(String.init) ?? ""
        guard !wsPrefix.isEmpty else {
            throw APIError.unsupported("虎牙 antiCode 无法导出 wsSecret 前缀")
        }

        let paramsT: Int64 = 100
        let sdkVersion: Int64 = 2403051612
        let t13 = Int64(Date().timeIntervalSince1970 * 1000)
        let sdkSid = t13
        let uid: Int64 = 1_400_000_000_000 + Int64.random(in: 0..<10_000_000_000)
        let seqId = uid + sdkSid
        let wsTime = String((t13 + 110_624) / 1000, radix: 16)
        let uuidSeed = (t13 % 10_000_000_000) * 1000 + Int64.random(in: 0..<1000)
        let initUuid = uuidSeed % 4_294_967_295

        let wsSecretHash = md5Hex("\(seqId)|\(ctype)|\(paramsT)")
        let wsSecret = md5Hex("\(wsPrefix)_\(uid)_\(streamName)_\(wsSecretHash)_\(wsTime)")

        let parts: [(String, String)] = [
            ("wsSecret", wsSecret),
            ("wsTime", wsTime),
            ("seqid", String(seqId)),
            ("ctype", ctype),
            ("ver", "1"),
            ("fs", fs),
            ("uuid", String(initUuid)),
            ("u", String(uid)),
            ("t", String(paramsT)),
            ("sv", String(sdkVersion)),
            ("sdk_sid", String(sdkSid)),
            ("codec", "264"),
        ]
        return parts.map { "\($0.0)=\($0.1)" }.joined(separator: "&")
    }

    private static func adjustTxStreamURL(_ url: String, cdn: String) -> String {
        guard cdn.lowercased().hasPrefix("tx") else { return enforceHTTP(url) }
        let replaced = url
            .replacingOccurrences(of: "&ctype=tars_mp", with: "&ctype=huya_webh5")
            .replacingOccurrences(of: "&fs=bhct", with: "&fs=bgct")
        return enforceHTTP(replaced)
    }

    /// 安卓强制 http 躲 TLS/SNI 校验问题，FLV 照保留（Info.plist 已允许任意加载）。
    private static func enforceHTTP(_ url: String) -> String {
        url.hasPrefix("https://") ? "http://" + String(url.dropFirst("https://".count)) : url
    }

    private static func md5Hex(_ input: String) -> String {
        Insecure.MD5.hash(data: Data(input.utf8))
            .map { String(format: "%02x", $0) }.joined()
    }

    private static func parseQuery(_ query: String) -> [String: String] {
        var trimmed = query.trimmingCharacters(in: .whitespaces)
        while trimmed.hasPrefix("?") || trimmed.hasPrefix("&") { trimmed = String(trimmed.dropFirst()) }
        var result: [String: String] = [:]
        for pair in trimmed.split(separator: "&") {
            guard let index = pair.firstIndex(of: "="), index != pair.startIndex else { continue }
            result[String(pair[..<index])] = String(pair[pair.index(after: index)...])
        }
        return result
    }

    // MARK: - HTTP / 工具

    private func getText(_ urlString: String, headers: [String: String]) async throws -> String {
        guard let url = URL(string: urlString) else { throw APIError.badURL }
        var request = URLRequest(url: url)
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        // 网页登录 Cookie 与调用方 Cookie（如 webH5 标记）合并，登录态优先；
        // 只发 huya.com 域名。
        if let host = url.host?.lowercased(), host == "huya.com" || host.hasSuffix(".huya.com"),
           let merged = LoginService.mergeCookieHeader(
               base: request.value(forHTTPHeaderField: "Cookie"),
               overlay: LoginService.shared.webCookieHeader(.huya)) {
            request.setValue(merged, forHTTPHeaderField: "Cookie")
        }
        let (data, response) = try await session.data(for: request)
        if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
            throw APIError.http(http.statusCode)
        }
        return String(data: data, encoding: .utf8) ?? ""
    }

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

    private static func makeURL(_ value: String) -> URL? {
        var value = value.trimmingCharacters(in: .whitespaces)
        guard !value.isEmpty else { return nil }
        if value.hasPrefix("//") { value = "https:" + value }
        return URL(string: value)
    }

    private static func boolValue(_ value: Any?) -> Bool? {
        if let bool = value as? Bool { return bool }
        if let number = value as? NSNumber { return number.boolValue }
        if let string = value as? String { return string == "true" || string == "1" }
        return nil
    }
}
