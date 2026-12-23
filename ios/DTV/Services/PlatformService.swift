import Foundation

/// 五平台接口：哔哩哔哩/斗鱼/虎牙/抖音照安卓版 dtv-glass 移植（抖音 a_bogus
/// 签名与列表/分类/搜索/取流在 DouyinService.swift，虎牙在 HuyaService.swift，
/// 斗鱼搜索与 getH5Play 签名取流在 DouyuService.swift）；快手为 iOS 新增，
/// 匿名 Cookie + live_api 接口在 KuaishouService.swift。
struct PlatformService {
    static let shared = PlatformService()
    private let api = APIClient.shared

    func home(_ platform: Platform, page: Int = 1) async throws -> [Streamer] {
        switch platform {
        case .bilibili:
            // 照安卓 BilibiliLiveListApiAndroid.fetchHotIndexList：房间在
            // data.room_list[].list 里（不是 data.list），且必须带 Referer。
            let root = try await api.json(
                "https://api.live.bilibili.com/xlive/web-interface/v1/index/getList?platform=web&parent_area_id=0&area_id=0&page=\(page)&page_size=30",
                headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://live.bilibili.com/"]
            ) as? [String: Any] ?? [:]
            if root.int("code") != 0 {
                throw APIError.unsupported(root.string("message").isEmpty
                    ? "哔哩哔哩列表接口错误：\(root.int("code"))" : root.string("message"))
            }
            return root.dict("data").array("room_list").flatMap { $0.array("list") }.compactMap { room in
                let roomId = room.string("roomid")
                guard !roomId.isEmpty else { return nil }
                return Streamer(platform: .bilibili, roomId: roomId,
                                name: room.string("uname"), title: room.string("title"),
                                coverURL: room.url("cover") ?? room.url("keyframe"),
                                avatarURL: room.url("face"), viewers: room.int("online"))
            }
        case .douyu:
            // cate2=0 接口返回空列表（实测）；安卓首页即默认选中的第一个二级分类，照此取第一个。
            let first = try await categories(.douyu).first?.children.first
            return try await douyuList(cate2Id: first?.id ?? "1", page: page)
        case .huya:
            return try await HuyaService.shared.list(gid: "0", page: page)
        case .douyin:
            // 安卓没有抖音“首页”接口，首页即默认选中的第一个二级分类；照此取第一个。
            guard let first = DouyinService.shared.categories.first?.children.first else {
                throw APIError.unsupported("抖音分类为空")
            }
            return try await list(.douyin, category: first, page: page)
        case .kuaishou:
            return try await KuaishouService.shared.home(page: page)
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
            let root = try await api.json("https://api.live.bilibili.com/room/v1/Area/getList?show_pinyin=1",
                                          headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://live.bilibili.com/"]) as? [String: Any] ?? [:]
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
        case .kuaishou:
            // 一级固定八类（type 1-8），子分类走 live_api/category/data；
            // 二级分类 id 编码为 "type|subId|board"。
            return try await KuaishouService.shared.categories()
        }
    }

    func douyuThreeCate(cate2Id: String) async throws -> [LiveCategory] {
        let root = try await api.json("https://capi.douyucdn.cn/api/v1/getThreeCate?tag_id=\(cate2Id)&client_sys=android") as? [String: Any] ?? [:]
        return root.array("data").map { LiveCategory(id: $0.string("id"), name: $0.string("name")) }
    }

    func douyuList(cate2Id: String, page: Int) async throws -> [Streamer] {
        let root = try await api.json(
            "https://www.douyu.com/gapi/rkc/directory/mixListV1/2_\(cate2Id)/\(page)?limit=30",
            headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://www.douyu.com/"]
        ) as? [String: Any] ?? [:]
        if root.int("code") != 0 {
            throw APIError.unsupported("斗鱼列表接口错误：\(root.int("code"))")
        }
        return root.dict("data").array("rl").map {
            Streamer(platform: .douyu, roomId: $0.string("rid"), name: $0.string("nn"),
                     title: $0.string("rn"), coverURL: $0.url("rs16"), avatarURL: $0.url("av"),
                     viewers: $0.int("ol"),
                     isLive: $0["type"] != nil ? $0.int("type") == 1 : true)
        }
    }

    func search(_ platform: Platform, keyword: String) async throws -> [Streamer] {
        let query = keyword.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? keyword
        switch platform {
        case .bilibili:
            return try await bilibiliSearch(keyword: keyword)
        case .douyu:
            return try await douyuSearch(keyword: keyword)
        case .huya:
            return try await HuyaService.shared.search(keyword: keyword)
        case .douyin:
            // 抖音关键词搜索：登录后按主播名/标题搜，未登录分区检索兜底；
            // 降级提示（notice）只在 searchAll 的分组里带给界面，这里只要结果。
            return try await DouyinService.shared.search(keyword: keyword)
        case .kuaishou:
            return try await KuaishouService.shared.search(keyword: keyword)
        }
    }

    /// 五平台并发搜索：每平台独立成组，单平台抛错只记在自己组里，
    /// 不影响其他平台；结果按 Platform.allCases 顺序返回
    /// （哔哩哔哩/抖音/斗鱼/虎牙/快手）。抖音未登录/登录失效时降级
    /// 分区检索，提示文案记在分组 notice 里（不是失败，有结果照常展示）。
    func searchAll(keyword: String) async -> [PlatformSearchSection] {
        await withTaskGroup(of: PlatformSearchSection.self) { group in
            for platform in Platform.allCases {
                group.addTask {
                    do {
                        if platform == .douyin {
                            let outcome = try await DouyinService.shared.searchOutcome(keyword: keyword)
                            return PlatformSearchSection(platform: platform, items: outcome.items,
                                                         error: nil, notice: outcome.notice)
                        }
                        let items = try await PlatformService.shared.search(platform, keyword: keyword)
                        return PlatformSearchSection(platform: platform, items: items, error: nil)
                    } catch {
                        return PlatformSearchSection(platform: platform, items: [],
                                                     error: error.localizedDescription)
                    }
                }
            }
            var collected: [PlatformSearchSection] = []
            for await section in group { collected.append(section) }
            let order = Dictionary(uniqueKeysWithValues:
                Platform.allCases.enumerated().map { ($1, $0) })
            return collected.sorted { (order[$0.platform] ?? 0) < (order[$1.platform] ?? 0) }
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
        case .kuaishou:
            return try await KuaishouService.shared.resolveStream(authorId: streamer.roomId)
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
    /// 虎牙为 gid，斗鱼为 cate2Id，快手为 "type|subId|board"；
    /// 哔哩哔哩二级分类还需一级 area id，未接。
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
        case .kuaishou:
            return try await KuaishouService.shared.categoryRooms(childId: category.id, page: page)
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

    /// 照安卓 BilibiliSearchApiAndroid：search_type=live、highlight=0、全参数、
    /// buvid3/4 指纹 cookie、桌面 UA；解析 data.result.live_user，
    /// 去 <em> 高亮、live_status 判开播、cover 补 @400w。
    func bilibiliSearch(keyword: String) async throws -> [Streamer] {
        let desktopUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36"
        var cookie = LoginService.shared.bilibiliCookieHeader() ?? ""
        if !cookie.contains("buvid3=") || !cookie.contains("buvid4=") {
            if let spi = try? await api.json("https://api.bilibili.com/x/frontend/finger/spi",
                                             headers: ["User-Agent": desktopUA, "Referer": "https://live.bilibili.com/"]) as? [String: Any] {
                let data = spi.dict("data")
                var pairs = cookie.split(separator: ";").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
                if !data.string("b_3").isEmpty { pairs.append("buvid3=\(data.string("b_3"))") }
                if !data.string("b_4").isEmpty { pairs.append("buvid4=\(data.string("b_4"))") }
                cookie = pairs.joined(separator: "; ")
            }
        }
        var components = URLComponents(string: "https://api.bilibili.com/x/web-interface/search/type")!
        components.queryItems = [
            URLQueryItem(name: "context", value: ""), URLQueryItem(name: "search_type", value: "live"),
            URLQueryItem(name: "cover_type", value: "user_cover"), URLQueryItem(name: "order", value: ""),
            URLQueryItem(name: "keyword", value: keyword), URLQueryItem(name: "category_id", value: ""),
            URLQueryItem(name: "__refresh__", value: ""), URLQueryItem(name: "_extra", value: ""),
            URLQueryItem(name: "highlight", value: "0"), URLQueryItem(name: "single_column", value: "0"),
            URLQueryItem(name: "page", value: "1"),
        ]
        var headers = ["User-Agent": desktopUA, "Referer": "https://live.bilibili.com/"]
        if !cookie.isEmpty { headers["Cookie"] = cookie }
        var root = try await api.json(components.url!.absoluteString, headers: headers) as? [String: Any] ?? [:]
        if root.int("code") == -352 { // 风控重试一次，照安卓
            root = try await api.json(components.url!.absoluteString, headers: headers) as? [String: Any] ?? [:]
        }
        if root.int("code") != 0 {
            throw APIError.unsupported(root.string("message").isEmpty
                ? "哔哩哔哩搜索接口错误：\(root.int("code"))" : root.string("message"))
        }
        func image(_ raw: String) -> URL? {
            var value = raw.trimmingCharacters(in: .whitespaces)
            guard !value.isEmpty else { return nil }
            if value.hasPrefix("//") { value = "https:" + value }
            if !value.contains("@") { value += "@400w.jpg" }
            return URL(string: value)
        }
        return root.dict("data").dict("result").array("live_user").compactMap { obj in
            let roomId = obj.string("roomid")
            guard !roomId.isEmpty else { return nil }
            let name = stripHighlightTags(obj.string("uname"))
            let title = stripHighlightTags(obj.string("title"))
            return Streamer(platform: .bilibili, roomId: roomId,
                            name: name.isEmpty ? "哔哩哔哩主播" : name,
                            title: title.isEmpty ? "暂无标题" : title,
                            coverURL: image(obj.string("cover")) ?? image(obj.string("uface")),
                            avatarURL: image(obj.string("uface")),
                            viewers: obj.int("online"), isLive: obj.int("live_status") == 1)
        }
    }

    /// 分类房间列表（首页分类弹层选中后用）：斗鱼 cate2/cate3、哔哩哔哩 area、虎牙/抖音 list。
    func categoryRooms(platform: Platform, parentId: String, childId: String,
                       subId: String? = nil, page: Int) async throws -> [Streamer] {
        switch platform {
        case .douyu:
            if let subId {
                let root = try await api.json(
                    "https://www.douyu.com/gapi/rkc/directory/mixListV1/3_\(subId)/\(page)?limit=30",
                    headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://www.douyu.com/"]
                ) as? [String: Any] ?? [:]
                return root.dict("data").array("rl").map {
                    Streamer(platform: .douyu, roomId: $0.string("rid"), name: $0.string("nn"),
                             title: $0.string("rn"), coverURL: $0.url("rs16"), avatarURL: $0.url("av"),
                             viewers: $0.int("ol"), isLive: $0["type"] != nil ? $0.int("type") == 1 : true)
                }
            }
            return try await douyuList(cate2Id: childId, page: page)
        case .bilibili:
            let root = try await api.json(
                "https://api.live.bilibili.com/room/v1/Area/getRoomList?platform=web&parent_area_id=\(parentId)&area_id=\(childId)&sort_type=online&page=\(page)&page_size=30",
                headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://live.bilibili.com/"]
            ) as? [String: Any] ?? [:]
            if root.int("code") != 0 {
                throw APIError.unsupported(root.string("message").isEmpty
                    ? "哔哩哔哩列表接口错误：\(root.int("code"))" : root.string("message"))
            }
            return root.array("data").compactMap { room in
                let roomId = [room.string("roomid"), room.string("room_id")].first { !$0.isEmpty } ?? ""
                guard !roomId.isEmpty else { return nil }
                if room["live_status"] != nil && room.int("live_status") != 1 { return nil }
                return Streamer(platform: .bilibili, roomId: roomId,
                                name: room.string("uname").isEmpty ? "哔哩哔哩主播" : room.string("uname"),
                                title: room.string("title").isEmpty ? "直播中" : room.string("title"),
                                coverURL: room.url("user_cover") ?? room.url("cover") ?? room.url("keyframe"),
                                avatarURL: room.url("face"), viewers: room.int("online"), isLive: true)
            }
        case .huya, .douyin, .kuaishou:
            return try await list(platform, category: LiveCategory(id: childId, name: ""), page: page)
        }
    }
}

/// 单平台搜索结果组：items 为空且 error 非空表示该平台搜索失败，
/// items 为空且 error 为空表示搜到了但无结果。notice 是降级提示
/// （如抖音未登录只能分区检索），与 error 不同：有结果时也展示。
struct PlatformSearchSection: Identifiable, Sendable {
    let platform: Platform
    let items: [Streamer]
    let error: String?
    var notice: String? = nil
    var id: Platform { platform }
}
