import Foundation

/// 四平台接口照安卓版 dtv-glass 移植。抖音 a_bogus 签名与列表/分类/搜索/取流在
/// DouyinService.swift，虎牙列表/分类/搜索/取流在 HuyaService.swift，
/// 斗鱼搜索与 getH5Play 签名取流在 DouyuService.swift。
struct PlatformService {
    static let shared = PlatformService()
    private let api = APIClient.shared

    func home(_ platform: Platform, page: Int = 1) async throws -> [Streamer] {
        switch platform {
        case .bilibili:
            let root = try await api.json("https://api.live.bilibili.com/xlive/web-interface/v1/index/getList?platform=web&parent_area_id=0&area_id=0&page=\(page)&page_size=30") as? [String: Any] ?? [:]
            return root.dict("data").array("list").map {
                Streamer(platform: .bilibili, roomId: $0.string("roomid"), name: $0.string("uname"),
                         title: $0.string("title"), coverURL: $0.url("cover"), avatarURL: $0.url("face"),
                         viewers: $0.int("online"))
            }
        case .douyu:
            return try await douyuList(cate2Id: "0", page: page)
        case .huya:
            return try await HuyaService.shared.list(gid: "0", page: page)
        case .douyin:
            // 安卓没有抖音“首页”接口，首页即默认选中的第一个二级分类；照此取第一个。
            guard let first = DouyinService.shared.categories.first?.children.first else {
                throw APIError.unsupported("抖音分类为空")
            }
            return try await list(.douyin, category: first, page: page)
        }
    }

    func categories(_ platform: Platform) async throws -> [LiveCategory] {
        switch platform {
        case .douyu:
            let root = try await api.json("https://m.douyu.com/api/cate/list") as? [String: Any] ?? [:]
            let cate2 = root.dict("data").array("cate2Info")
            return root.dict("data").array("cate1Info").map { cate1 in
                LiveCategory(id: cate1.string("cate1Id"), name: cate1.string("cate1Name"),
                             children: cate2.filter { $0.string("cate1Id") == cate1.string("cate1Id") }
                                .map { LiveCategory(id: $0.string("cate2Id"), name: $0.string("cate2Name")) })
            }
        case .bilibili:
            let root = try await api.json("https://api.live.bilibili.com/room/v1/Area/getRoomList?show_pinyin=1") as? [String: Any] ?? [:]
            return root.array("data").map { parent in
                LiveCategory(id: parent.string("id"), name: parent.string("name"),
                             children: parent.array("list").map { LiveCategory(id: $0.string("id"), name: $0.string("name")) })
            }
        case .huya:
            // 安卓分类是内置 JSON（assets/categories/huya_categories.json），已内嵌进 HuyaService。
            return HuyaService.shared.categories
        case .douyin:
            // 安卓分类是内置 JSON（assets/categories/douyin_categories.json），已内嵌进 DouyinService；
            // 二级分类 id 编码为 "partitionType_partition"。
            return DouyinService.shared.categories
        }
    }

    func douyuThreeCate(cate2Id: String) async throws -> [LiveCategory] {
        let root = try await api.json("https://capi.douyucdn.cn/api/v1/getThreeCate?tag_id=\(cate2Id)&client_sys=android") as? [String: Any] ?? [:]
        return root.array("data").map { LiveCategory(id: $0.string("id"), name: $0.string("name")) }
    }

    func douyuList(cate2Id: String, page: Int) async throws -> [Streamer] {
        let root = try await api.json("https://www.douyu.com/gapi/rkc/directory/mixListV1/2_\(cate2Id)/\(page)") as? [String: Any] ?? [:]
        return root.dict("data").array("rl").map {
            Streamer(platform: .douyu, roomId: $0.string("rid"), name: $0.string("nn"),
                     title: $0.string("rn"), coverURL: $0.url("rs16"), avatarURL: $0.url("av"),
                     viewers: $0.int("ol"))
        }
    }

    func search(_ platform: Platform, keyword: String) async throws -> [Streamer] {
        let query = keyword.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? keyword
        switch platform {
        case .bilibili:
            let root = try await api.json("https://api.bilibili.com/x/web-interface/search/type?search_type=live_user&keyword=\(query)") as? [String: Any] ?? [:]
            return root.dict("data").array("result").map {
                Streamer(platform: .bilibili, roomId: $0.string("roomid"), name: $0.string("uname"),
                         title: $0.string("title"), coverURL: $0.url("cover"), avatarURL: $0.url("uface"),
                         viewers: $0.int("online"), isLive: $0.int("is_live") == 1)
            }
        case .douyu:
            return try await douyuSearch(keyword: keyword)
        case .huya:
            return try await HuyaService.shared.search(keyword: keyword)
        case .douyin:
            // 安卓抖音搜索即按 web_rid（房间号）进房查，没有关键词搜索。
            return try await DouyinService.shared.search(keyword: keyword)
        }
    }

    /// 返回可播地址。HLS 直接给 AVPlayer；FLV 需第三方内核（VLCKit/KSPlayer），接口在此标注。
    func resolveStream(_ streamer: Streamer) async throws -> URL {
        switch streamer.platform {
        case .bilibili:
            let root = try await api.json("https://api.live.bilibili.com/xlive/web-room/v2/index/getRoomPlayInfo?room_id=\(streamer.roomId)&protocol=0,1&format=0,1,2&codec=0,1&qn=10000&platform=web") as? [String: Any] ?? [:]
            let streams = root.dict("data").dict("playurl_info").dict("playurl").array("stream")
            for stream in streams {
                for format in stream.array("format") where format.string("format_name") == "ts" {
                    for codec in format.array("codec") {
                        if let base = codec["base_url"] as? String,
                           let info = codec.array("url_info").first,
                           let host = info["host"] as? String,
                           let extra = info["extra"] as? String,
                           let url = URL(string: host + base + extra) { return url }
                    }
                }
            }
            throw APIError.unsupported("未拿到哔哩哔哩 HLS 地址")
        case .douyu:
            return try await douyuResolveStream(roomId: streamer.roomId)
        case .huya:
            return try await HuyaService.shared.resolveStream(roomId: streamer.roomId)
        case .douyin:
            return try await DouyinService.shared.resolveStream(webRid: streamer.roomId)
        }
    }

    // MARK: 斗鱼（DouyuService.swift，带登录态请求）

    func douyuSearch(keyword: String) async throws -> [Streamer] {
        try await DouyuService.shared.searchAnchors(keyword: keyword)
    }

    /// 斗鱼取流：betard 查真实房间号/开播状态，homeH5Enc 脚本经 JSContext
    /// 签名后调 getH5Play。返回 FLV 地址，AVPlayer 播不了，需第三方内核。
    func douyuResolveStream(roomId: String, quality: String? = nil, cdn: String? = nil) async throws -> URL {
        try await DouyuService.shared.resolveStream(roomId: roomId, quality: quality, cdn: cdn)
    }

    func douyuPlayInfo(roomId: String) async throws -> DouyuPlayInfo {
        try await DouyuService.shared.fetchPlayInfo(roomId: roomId)
    }

    func douyuIsLive(roomId: String) async throws -> Bool {
        try await DouyuService.shared.isLive(roomId: roomId)
    }

    // MARK: 分类列表 / 抖音 / 虎牙（DouyinService.swift、HuyaService.swift）

    /// 按二级分类取列表。抖音 category.id 为 "partitionType_partition"，
    /// 虎牙为 gid，斗鱼为 cate2Id；哔哩哔哩二级分类还需一级 area id，未接。
    func list(_ platform: Platform, category: LiveCategory, page: Int = 1) async throws -> [Streamer] {
        switch platform {
        case .douyin:
            let parts = category.id.split(separator: "_")
            guard parts.count >= 2 else {
                throw APIError.unsupported("抖音分类 id 无法解析：\(category.id)")
            }
            return try await DouyinService.shared.list(
                partition: String(parts[parts.count - 1]),
                partitionType: String(parts[parts.count - 2]),
                offset: max(0, page - 1) * 30)
        case .huya:
            return try await HuyaService.shared.list(gid: category.id, page: page)
        case .douyu:
            return try await douyuList(cate2Id: category.id, page: page)
        case .bilibili:
            throw APIError.unsupported("哔哩哔哩分类列表待移植")
        }
    }

    /// 抖音取流：enter 接口 HLS 优先（ORIGIN 原画），只有 FLV 时返回 FLV 地址需第三方内核。
    func douyinResolveStream(webRid: String) async throws -> URL {
        try await DouyinService.shared.resolveStream(webRid: webRid)
    }

    /// 虎牙取流：房间页 stream JSON 拼 antiCode 签名，HLS 优先，没有才回退 FLV（需第三方内核）。
    func huyaResolveStream(roomId: String) async throws -> URL {
        try await HuyaService.shared.resolveStream(roomId: roomId)
    }
}
