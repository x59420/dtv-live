import Foundation

/// 快手服务：接口形状参考 focuslive 公开说明（AGPL，只参考接口、不抄代码），
/// 实现为本项目自写。匿名访问：先 GET live.kuaishou.com 首页收集 Set-Cookie
/// 并缓存（30 分钟），后续列表/分类/搜索/房间页/弹幕 feed 都带上；
/// 401/403 时清缓存重新取一次再重试。字段解析尽量多键名兜底，未真机联调。
struct KuaishouService {
    static let shared = KuaishouService()

    static let desktopUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
    private static let referer = "https://live.kuaishou.com/"

    private let session: URLSession = {
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        return URLSession(configuration: config)
    }()

    // MARK: - 模型

    /// 一条可播地址（playUrls adaptationSet.representation 的一项）。
    struct PlayCandidate {
        var url: String
        var name: String
        var level: Int
        var codec: String
        /// 按 URL 后缀判：m3u8=hls、flv=flv，其余为空（不靠名字猜）。
        var format: String {
            let path = url.lowercased().split(separator: "?").first.map(String.init) ?? url.lowercased()
            if path.hasSuffix(".m3u8") || path.contains(".m3u8/") { return "hls" }
            if path.hasSuffix(".flv") { return "flv" }
            return ""
        }
        var isH264: Bool {
            let c = codec.lowercased()
            return c.contains("264") || c.contains("avc")
        }
        var qualityId: String { "\(format.isEmpty ? "default" : format)|\(name)|\(level)" }
        var qualityLabel: String {
            if !name.isEmpty { return name }
            return level > 0 ? "画质 \(level)" : "默认画质"
        }
    }

    struct RoomInfo {
        var streamer: Streamer
        var liveStreamId: String
        var candidates: [PlayCandidate]
        /// 房间页是否真带了 author。被风控时 author 为空、isLiving=false、
        /// liveStream 为空（errorType「请求过快」），那是状态未知，
        /// 不是未开播（照安卓 KuaishouRoomDetail.hasAuthor）。
        var hasAuthor: Bool = false
    }

    enum FeedEvent {
        case chat(user: String, content: String)
        case gift(user: String, content: String, iconURL: URL?)
        case entry(user: String)
    }

    struct FeedPage {
        var cursor: String
        var pullCycleSeconds: Double
        var watchingCount: Int
        var events: [FeedEvent]
    }

    // MARK: - 首页（live_api/home/list）

    func home(page: Int) async throws -> [Streamer] {
        let root = try await json("https://live.kuaishou.com/live_api/home/list")
        // 形状：data.list[].gameLiveInfo[].liveInfo[]（author/watchingCount/playUrls）。
        var out: [Streamer] = []
        var seen = Set<String>()
        for streamer in Self.extractStreamers(root) where seen.insert(streamer.roomId).inserted {
            out.append(streamer)
        }
        return out
    }

    // MARK: - 分类（type 1-8 + live_api/category/data 子分类）

    /// 一级分类固定八类，顺序与 type 对应：热门/网游/单机/手游/棋牌/娱乐/综合/文化。
    static let categoryTypes: [(type: Int, name: String)] = [
        (1, "热门"), (2, "网游"), (3, "单机"), (4, "手游"),
        (5, "棋牌"), (6, "娱乐"), (7, "综合"), (8, "文化"),
    ]

    /// 游戏类走 gameboard、其余走 non-gameboard 房间列表。
    static func board(forType type: Int) -> String {
        [2, 3, 4, 5].contains(type) ? "gameboard" : "non-gameboard"
    }

    func categories() async throws -> [LiveCategory] {
        // 八个 type 并行取子分类，单个失败不拖垮整页（该类退回“全部”一项）。
        let groups = await withTaskGroup(of: (Int, [LiveCategory]).self) { group in
            for entry in Self.categoryTypes {
                group.addTask {
                    (entry.type, (try? await self.subCategories(type: entry.type)) ?? [])
                }
            }
            var collected: [Int: [LiveCategory]] = [:]
            for await (type, children) in group { collected[type] = children }
            return collected
        }
        return Self.categoryTypes.map { entry in
            let children = groups[entry.type] ?? []
            return LiveCategory(
                id: String(entry.type), name: entry.name,
                children: children.isEmpty
                    ? [LiveCategory(id: Self.childId(type: entry.type, subId: "0"), name: "全部")]
                    : children)
        }
    }

    /// 子分类 id 编码 "type|subId|board"，分类房间列表靠它选接口。
    static func childId(type: Int, subId: String) -> String {
        "\(type)|\(subId)|\(board(forType: type))"
    }

    private func subCategories(type: Int) async throws -> [LiveCategory] {
        let root = try await json("https://live.kuaishou.com/live_api/category/data?type=\(type)&page=1&size=50")
        // 照安卓：只读 data.list[].id/name，整棵乱找会把别的 id 当子分类。
        let precise = Self.dictArray(root.dict("data")["list"]).compactMap { item -> LiveCategory? in
            let subId = Self.firstString(item, ["id"])
            let name = Self.firstString(item, ["name"])
            guard !subId.isEmpty, !name.isEmpty else { return nil }
            return LiveCategory(id: Self.childId(type: type, subId: subId), name: name)
        }
        if !precise.isEmpty {
            var seenIds = Set<String>()
            return precise.filter { seenIds.insert($0.id).inserted }
        }
        var out: [LiveCategory] = []
        var seen = Set<String>()
        Self.walk(root) { dict in
            let subId = Self.firstString(dict, ["categoryId", "gameId", "subCategoryId", "id", "typeId"])
            let name = Self.firstString(dict, ["categoryName", "gameName", "subCategoryName", "name", "title"])
            // 跳过一级分类自身与无名项；子分类至少要有 id+name 且不是直播间对象。
            guard !subId.isEmpty, !name.isEmpty, subId != String(type),
                  dict["author"] == nil, dict["liveInfo"] == nil,
                  seen.insert(subId).inserted else { return }
            out.append(LiveCategory(id: Self.childId(type: type, subId: subId), name: name))
        }
        return out
    }

    /// 分类房间：gameboard/non-gameboard list。childId 为 childId(type:subId:) 编码，
    /// 也容忍裸 subId（按综合 non-gameboard 处理）。
    func categoryRooms(childId: String, page: Int) async throws -> [Streamer] {
        let parts = childId.split(separator: "|").map(String.init)
        let type = parts.count >= 3 ? (Int(parts[0]) ?? 7) : 7
        let subId = parts.count >= 3 ? parts[1] : childId
        // 上游 focuslive：live_api/gameboard|non-gameboard/list（无 category 段），
        // 按子分类 id 长度选 board（<7 游戏类），参数 filterType/pageSize/gameId/page。
        let board = subId.count < 7 ? "gameboard" : "non-gameboard"
        let urls = [
            "https://live.kuaishou.com/live_api/\(board)/list?filterType=0&pageSize=20&gameId=\(subId)&page=\(max(page, 1))",
        ]
        var lastError: Error?
        for url in urls {
            do {
                let root = try await json(url)
                var seen = Set<String>()
                let rooms = Self.extractStreamers(root).filter { seen.insert($0.roomId).inserted }
                if !rooms.isEmpty { return rooms }
            } catch {
                lastError = error
            }
        }
        if let lastError { throw lastError }
        return []
    }

    // MARK: - 搜索（live_api/search/author）

    func search(keyword: String) async throws -> [Streamer] {
        let trimmed = keyword.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return [] }
        let encoded = Self.encode(trimmed)
        // 上游 focuslive：keyword/page/lssid（空）。
        let urls = [
            "https://live.kuaishou.com/live_api/search/author?keyword=\(encoded)&page=1&lssid=",
        ]
        var lastError: Error?
        for url in urls {
            do {
                let root = try await json(url)
                var seen = Set<String>()
                let rooms = Self.extractStreamers(root, authorOnly: true)
                    .filter { seen.insert($0.roomId).inserted }
                if !rooms.isEmpty { return rooms }
            } catch {
                lastError = error
            }
        }
        if let lastError { throw lastError }
        return []
    }

    // MARK: - 房间页（/u/{id} 的 window.__INITIAL_STATE__）

    func roomInfo(authorId: String) async throws -> RoomInfo {
        let id = authorId.trimmingCharacters(in: .whitespaces)
        guard !id.isEmpty else { throw APIError.unsupported("快手主播 id 为空") }
        let html = (try? await text("https://live.kuaishou.com/u/\(Self.encode(id))")) ?? ""
        guard let state = Self.initialState(html) else {
            // 房间页被风控/为空：用列表 primed 的地址兜底（照安卓）。
            if let primed = KuaishouRoomPrime.primed(authorId: id),
               !primed.candidates.isEmpty {
                return RoomInfo(
                    streamer: Streamer(platform: .kuaishou, roomId: id,
                                       name: "快手主播", title: "直播中"),
                    liveStreamId: primed.liveStreamId, candidates: primed.candidates)
            }
            throw APIError.unsupported("快手房间页解析失败（可能未开播或被风控）")
        }
        // 形状：liveroom.playList[0]，内含 author / liveStream / playUrls。
        let playList = state.dict("liveroom").array("playList")
        let room = playList.first ?? state.dict("liveroom")
        var streamer = Self.streamer(fromLiveInfo: room, fallbackId: id)
            ?? Streamer(platform: .kuaishou, roomId: id, name: "快手主播", title: "直播中")
        let hasAuthor = !Self.firstString(room.dict("author"),
                                          ["id", "userId", "authorId", "uid"]).isEmpty
        let liveStream = room.dict("liveStream")
        let liveStreamId = Self.firstString(liveStream, ["id", "liveStreamId", "streamId"])
            .ifEmpty(Self.firstString(room, ["liveStreamId", "streamId"]))
        var candidates = Self.playCandidates(room)
        if candidates.isEmpty, let primed = KuaishouRoomPrime.primed(authorId: id) {
            candidates = primed.candidates
        }
        if !liveStreamId.isEmpty {
            KuaishouRoomPrime.store(authorId: id, liveStreamId: liveStreamId)
        }
        // 有可播地址就是在播，盖掉风控页的 isLiving=false。
        if !candidates.isEmpty { streamer.isLive = true }
        return RoomInfo(streamer: streamer, liveStreamId: liveStreamId,
                        candidates: candidates, hasAuthor: hasAuthor)
    }

    /// 关注快照：房间页拿最新标题/封面/开播状态，拿不到返回 nil 保留原卡片。
    func snapshot(authorId: String) async -> Streamer? {
        guard let info = try? await roomInfo(authorId: authorId) else { return nil }
        // 房间页被风控（无 author、无播放地址）时状态未知，返回 nil
        // 保留卡片原状态；照安卓 fetchFollowedStreamerSnapshot 同处理。
        // 原来这里直接把 isLive 写成 false，关注/最近的快手卡片
        // 刷新一次就全部变未开播。
        guard info.hasAuthor || !info.candidates.isEmpty else { return nil }
        var streamer = info.streamer
        streamer.isLive = !info.candidates.isEmpty || !info.liveStreamId.isEmpty
        return streamer
    }

    func resolveStream(authorId: String) async throws -> URL {
        let info = try await roomInfo(authorId: authorId)
        guard let best = Self.bestCandidate(info.candidates), let url = URL(string: best.url) else {
            throw APIError.unsupported("快手未找到可用播放地址（可能未开播）")
        }
        return url
    }

    /// 默认选流：h264 优先，其次 HLS（AVPlayer 直播），再按 level 高到低。
    static func bestCandidate(_ candidates: [PlayCandidate]) -> PlayCandidate? {
        candidates.sorted { a, b in
            (a.isH264 ? 0 : 1, a.format == "hls" ? 0 : 1, -a.level)
                < (b.isH264 ? 0 : 1, b.format == "hls" ? 0 : 1, -b.level)
        }.first
    }

    /// playUrls.adaptationSet[].representation[]（url/name/level），
    /// 也容忍 playUrls 直接是数组、representation 是单对象等形状。
    static func playCandidates(_ room: [String: Any]) -> [PlayCandidate] {
        var out: [PlayCandidate] = []
        var seen = Set<String>()
        func add(url: String, name: String, level: Int, codec: String) {
            var value = url.trimmingCharacters(in: .whitespaces)
            if value.hasPrefix("//") { value = "https:" + value }
            guard value.hasPrefix("http"), seen.insert(value).inserted else { return }
            out.append(PlayCandidate(url: value, name: name, level: level, codec: codec))
        }
        func scanRepresentations(_ value: Any?, codec: String) {
            for rep in dictArray(value) {
                add(url: firstString(rep, ["url", "playUrl", "src"]),
                    name: firstString(rep, ["name", "qualityName", "label"]),
                    level: firstInt(rep, ["level", "quality", "bitrate"]),
                    codec: firstString(rep, ["codec", "codecType", "mimeType"]).ifEmpty(codec))
            }
            if let rep = value as? [String: Any] {
                add(url: firstString(rep, ["url", "playUrl", "src"]),
                    name: firstString(rep, ["name", "qualityName", "label"]),
                    level: firstInt(rep, ["level", "quality", "bitrate"]),
                    codec: firstString(rep, ["codec", "codecType", "mimeType"]).ifEmpty(codec))
            }
        }
        func scanPlayUrls(_ value: Any?) {
            if let dict = value as? [String: Any] {
                let codec = firstString(dict, ["codec", "codecType", "mimeType"])
                if dict["adaptationSet"] != nil {
                    for set in dictArray(dict["adaptationSet"]) {
                        scanRepresentations(set["representation"],
                                            codec: firstString(set, ["codec", "codecType", "mimeType"]).ifEmpty(codec))
                    }
                    if let set = dict["adaptationSet"] as? [String: Any] {
                        scanRepresentations(set["representation"],
                                            codec: firstString(set, ["codec", "codecType", "mimeType"]).ifEmpty(codec))
                    }
                } else if dict["representation"] != nil {
                    scanRepresentations(dict["representation"], codec: codec)
                } else {
                    // 直接就是一条 representation。
                    scanRepresentations(dict, codec: codec)
                }
            }
            for item in dictArray(value) { scanPlayUrls(item) }
        }
        // playUrls 可能挂在 room、liveStream 或更深一层，整棵找。
        walk(room) { dict in
            if let playUrls = dict["playUrls"] { scanPlayUrls(playUrls) }
        }
        return out
    }

    /// 从 HTML 里抠 window.__INITIAL_STATE__ 的 JSON（括号配平，跳过字符串内括号）。
    static func initialState(_ html: String) -> [String: Any]? {
        guard let marker = html.range(of: "__INITIAL_STATE__") else { return nil }
        let tail = html[marker.upperBound...]
        guard let brace = tail.firstIndex(of: "{") else { return nil }
        var depth = 0
        var inString = false
        var escaped = false
        var index = brace
        while index < tail.endIndex {
            let ch = tail[index]
            if inString {
                if escaped { escaped = false }
                else if ch == "\\" { escaped = true }
                else if ch == "\"" { inString = false }
            } else if ch == "\"" {
                inString = true
            } else if ch == "{" {
                depth += 1
            } else if ch == "}" {
                depth -= 1
                if depth == 0 {
                    let json = String(tail[brace...index])
                    return (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any]
                }
            }
            index = tail.index(after: index)
        }
        return nil
    }

    // MARK: - 弹幕 feed 轮询（livev.m.chenzhongtech.com/wap/live/feed）

    func feed(liveStreamId: String, cursor: String) async throws -> FeedPage {
        let body = "liveStreamId=\(Self.encode(liveStreamId))&cursor=\(Self.encode(cursor))"
        // 主域名失败换 m.gifshow.com（照安卓 KuaishouDanmakuClientAndroid 双域名）。
        var lastError: Error?
        for host in ["livev.m.chenzhongtech.com", "m.gifshow.com"] {
            do {
                let data = try await request("https://\(host)/wap/live/feed",
                                             method: "POST", body: body,
                                             contentType: "application/x-www-form-urlencoded")
                return try Self.parseFeed(data, previousCursor: cursor)
            } catch {
                lastError = error
            }
        }
        throw lastError ?? APIError.unsupported("快手弹幕请求失败")
    }

    /// feed 响应是双层编码：外层是 JSON 字符串、内层才是对象
    /// （安卓 parseFeed 同处理）；不剥这层 liveStreamFeeds 永远为空。
    static func parseFeed(_ data: Data, previousCursor: String) throws -> FeedPage {
        var root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        if root == nil, let text = String(data: data, encoding: .utf8) {
            let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
            if trimmed.hasPrefix("\""),
               let inner = (try? JSONSerialization.jsonObject(
                   with: Data(trimmed.utf8), options: [.fragmentsAllowed])) as? String {
                root = (try? JSONSerialization.jsonObject(with: Data(inner.utf8))) as? [String: Any]
            }
        }
        guard let root else { throw APIError.unsupported("快手弹幕响应无法解析") }
        if let result = root["result"] as? NSNumber, result.intValue != 1 {
            throw APIError.unsupported("快手弹幕接口返回 result=\(result.intValue)")
        }
        // 字段可能在 data 里也可能在顶层：cursor/pullCycleSeconds/
        // currentWatchingCount/liveStreamFeeds。
        let payload = root["liveStreamFeeds"] != nil || root["cursor"] != nil
            ? root : root.dict("data")
        let events = dictArray(payload["liveStreamFeeds"]).compactMap { feedEvent($0) }
        let pull = (payload["pullCycleSeconds"] as? NSNumber)?.doubleValue ?? 0
        let cursor = payload.string("cursor")
        return FeedPage(cursor: cursor.isEmpty ? previousCursor : cursor,
                        pullCycleSeconds: pull,
                        watchingCount: firstInt(payload, ["currentWatchingCount", "watchingCount",
                                                          "onlineCount", "audienceCount"]),
                        events: events)
    }

    private static func feedEvent(_ item: [String: Any]) -> FeedEvent? {
        let author = item.dict("author").isEmpty ? item.dict("user") : item.dict("author")
        let sender = author.isEmpty ? item.dict("sender") : author
        let user = firstString(sender, ["name", "nickname", "userName"])
            .ifEmpty(firstString(item, ["userName", "nickname", "name"]))
        let type = firstString(item, ["feedType", "type", "kind"]).lowercased()
        // 礼物：有 gift 子对象或 giftName。
        let gift = item.dict("gift")
        let giftName = firstString(gift, ["name", "giftName"])
            .ifEmpty(firstString(item, ["giftName"]))
        if !giftName.isEmpty || type.contains("gift") {
            let count = max(firstInt(item, ["count", "number", "giftCount", "comboCount"]), 1)
            let icon = firstURL(gift, ["icon", "iconUrl", "pic", "image"])
                ?? firstURL(item, ["giftIcon", "icon"])
            return .gift(user: user.isEmpty ? "匿名" : user,
                         content: "送出 \(giftName.isEmpty ? "礼物" : giftName) ×\(count)",
                         iconURL: icon)
        }
        if type.contains("enter") || type.contains("join")
            || type.contains("entry") || type.contains("welcome") {
            return .entry(user: user.isEmpty ? "匿名" : user)
        }
        let content = firstString(item, ["content", "comment", "text", "message"])
        guard !content.isEmpty else { return nil }
        return .chat(user: user.isEmpty ? "匿名" : user, content: content)
    }

    // MARK: - Streamer 解析（多形状兜底）

    /// 递归收集直播间：liveInfo 数组、含 author 的对象；authorOnly 时
    /// 也收纯 author 对象（搜索结果）。roomId 用 author id（/u/{id} 进房）。
    static func extractStreamers(_ root: Any, authorOnly: Bool = false) -> [Streamer] {
        var out: [Streamer] = []
        walk(root) { dict in
            // 照安卓 primeRoom：列表就存 liveStreamId+播放地址，
            // 房间页被风控时兜底，不直接失败。
            if dict["author"] != nil, let streamer = streamer(fromLiveInfo: dict) {
                let liveStreamId = firstString(dict, ["id", "liveStreamId"])
                let candidates = playCandidates(dict)
                if !liveStreamId.isEmpty || !candidates.isEmpty {
                    KuaishouRoomPrime.store(authorId: streamer.roomId,
                                            liveStreamId: liveStreamId,
                                            candidates: candidates)
                }
            }
            for liveInfo in dictArray(dict["liveInfo"]) {
                if let streamer = streamer(fromLiveInfo: liveInfo) { out.append(streamer) }
            }
            if dict["author"] != nil, let streamer = streamer(fromLiveInfo: dict) {
                out.append(streamer)
            } else if authorOnly, let streamer = streamer(fromAuthor: dict) {
                out.append(streamer)
            }
        }
        return out
    }

    static func streamer(fromLiveInfo liveInfo: [String: Any], fallbackId: String = "") -> Streamer? {
        let author = liveInfo.dict("author")
        let liveStream = liveInfo.dict("liveStream")
        let authorId = firstString(author, ["id", "userId", "authorId", "uid"])
            .ifEmpty(firstString(liveInfo, ["authorId", "userId", "uid"]))
            .ifEmpty(fallbackId)
        guard !authorId.isEmpty else { return nil }
        let name = firstString(author, ["name", "nickname", "userName"])
            .ifEmpty(firstString(liveInfo, ["authorName", "nickname", "name"]))
        let title = firstString(liveInfo, ["caption", "title", "liveTitle"])
            .ifEmpty(firstString(liveStream, ["caption", "title"]))
        let cover = firstURL(liveInfo, ["coverUrl", "poster", "cover", "coverURL"])
            ?? firstURL(liveStream, ["coverUrl", "poster", "cover"])
            ?? firstURL(author, ["headUrl", "avatar", "avatarUrl"])
        let avatar = firstURL(author, ["headUrl", "avatar", "avatarUrl", "headURL"])
        let viewers = parseCount(liveInfo, ["watchingCount", "viewerCount", "onlineCount", "watchCount"])
        // 不能读 liveInfo["living"]：实测首页/分类列表里正在直播的房间
        // living 和 author.living 都是 false（type="live"、有 caption/
        // poster/watchingCount），读它卡片就全部显示未开播。安卓
        // parseRoomItem 同样不读该字段、列表房间直接 isLive=true。
        // 只有房间页 playList 的 isLiving 可信；列表无此字段，
        // 而首页/分类列表本身只含直播间，故缺省为直播中。
        // 搜索结果是裸 author 对象，走 streamer(fromAuthor:)，
        // 那里的 living 才是开播状态，不受此影响。
        let living = liveInfo["isLiving"] as? Bool
        return Streamer(platform: .kuaishou, roomId: authorId,
                        name: name.isEmpty ? "快手主播" : name,
                        title: title.isEmpty ? "直播中" : title,
                        coverURL: cover, avatarURL: avatar,
                        viewers: viewers, isLive: living ?? true)
    }

    static func streamer(fromAuthor author: [String: Any]) -> Streamer? {
        let authorId = firstString(author, ["id", "userId", "authorId", "uid"])
        let name = firstString(author, ["name", "nickname", "userName"])
        // 纯 author 判定：有 id+name 且带头像或开播字段，避免把分类对象收进来。
        let hasAvatar = firstURL(author, ["headUrl", "avatar", "avatarUrl"]) != nil
        let hasLiveField = author["living"] != nil || author["isLiving"] != nil
            || author["liveStreamId"] != nil || author["caption"] != nil
        guard !authorId.isEmpty, !name.isEmpty, hasAvatar || hasLiveField else { return nil }
        let living = author["isLiving"] as? Bool ?? author["living"] as? Bool
            ?? (!firstString(author, ["liveStreamId"]).isEmpty)
        let title = firstString(author, ["caption", "title", "liveTitle"])
        return Streamer(platform: .kuaishou, roomId: authorId, name: name,
                        title: title.isEmpty ? (living ? "直播中" : "暂无标题") : title,
                        coverURL: firstURL(author, ["coverUrl", "poster", "cover"])
                            ?? firstURL(author, ["headUrl", "avatar", "avatarUrl"]),
                        avatarURL: firstURL(author, ["headUrl", "avatar", "avatarUrl"]),
                        viewers: parseCount(author, ["watchingCount", "viewerCount"]),
                        isLive: living)
    }

    // MARK: - HTTP / 匿名 Cookie

    private func json(_ urlString: String, method: String = "GET", body: String? = nil,
                      contentType: String? = nil) async throws -> [String: Any] {
        let data = try await request(urlString, method: method, body: body, contentType: contentType)
        if let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] { return root }
        if let list = (try? JSONSerialization.jsonObject(with: data)) as? [Any] { return ["list": list] }
        throw APIError.unsupported("快手接口响应无法解析")
    }

    private func text(_ urlString: String) async throws -> String {
        let data = try await request(urlString)
        return String(data: data, encoding: .utf8) ?? ""
    }

    /// 播放内核要带的头（Referer/UA/匿名 Cookie）。
    func playbackHeaders(authorId: String) async -> [String: String] {
        var headers = ["Referer": "https://live.kuaishou.com/u/\(authorId)",
                       "User-Agent": Self.desktopUA]
        let cookie = LoginService.mergeCookieHeader(
            base: await anonymousCookie(),
            overlay: LoginService.shared.webCookieHeader(.kuaishou)) ?? ""
        if !cookie.isEmpty { headers["Cookie"] = cookie }
        return headers
    }

    private func request(_ urlString: String, method: String = "GET", body: String? = nil,
                         contentType: String? = nil, retried: Bool = false) async throws -> Data {
        guard let url = URL(string: urlString) else { throw APIError.badURL }
        var request = URLRequest(url: url)
        request.httpMethod = method
        if let body { request.httpBody = Data(body.utf8) }
        request.setValue(Self.desktopUA, forHTTPHeaderField: "User-Agent")
        request.setValue(Self.referer, forHTTPHeaderField: "Referer")
        request.setValue("application/json, text/plain, */*", forHTTPHeaderField: "Accept")
        if let contentType { request.setValue(contentType, forHTTPHeaderField: "Content-Type") }
        // 匿名 Cookie 打底、网页登录 Cookie 覆盖同名（登录后取流/弹幕带登录态）。
        let cookie = LoginService.mergeCookieHeader(
            base: await anonymousCookie(),
            overlay: LoginService.shared.webCookieHeader(.kuaishou)) ?? ""
        if !cookie.isEmpty { request.setValue(cookie, forHTTPHeaderField: "Cookie") }
        let (data, response) = try await session.data(for: request)
        if let http = response as? HTTPURLResponse, let url = request.url {
            // 照安卓 mergeSetCookies：每次响应都合并 Set-Cookie，
            // 只靠首页那一份会被风控（快手不正常的主因之一）。
            var fields: [String: String] = [:]
            for (key, value) in http.allHeaderFields {
                if let key = key as? String, let value = value as? String { fields[key] = value }
            }
            let incoming = HTTPCookie.cookies(withResponseHeaderFields: fields, for: url)
                .map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
            if !incoming.isEmpty { KuaishouCookieCache.shared.merge(incoming) }
        }
        if let http = response as? HTTPURLResponse {
            if (http.statusCode == 401 || http.statusCode == 403), !retried {
                // 匿名 Cookie 失效：清缓存重新取再重试一次。
                KuaishouCookieCache.shared.clear()
                _ = await anonymousCookie(forceRefresh: true)
                return try await self.request(urlString, method: method, body: body,
                                              contentType: contentType, retried: true)
            }
            if !(200..<300).contains(http.statusCode) { throw APIError.http(http.statusCode) }
        }
        return data
    }

    /// 匿名 Cookie：先 GET 首页拿 Set-Cookie 并缓存 30 分钟；
    /// 拿不到也照常发请求（部分接口无 Cookie 也能回）。
    func anonymousCookie(forceRefresh: Bool = false) async -> String {
        if !forceRefresh, let cached = KuaishouCookieCache.shared.cached() { return cached }
        var cookie = ""
        if let url = URL(string: "https://live.kuaishou.com/") {
            var request = URLRequest(url: url)
            request.setValue(Self.desktopUA, forHTTPHeaderField: "User-Agent")
            if let (_, response) = try? await session.data(for: request),
               let http = response as? HTTPURLResponse {
                var fields: [String: String] = [:]
                for (key, value) in http.allHeaderFields {
                    if let key = key as? String, let value = value as? String { fields[key] = value }
                }
                cookie = HTTPCookie.cookies(withResponseHeaderFields: fields, for: url)
                    .map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
            }
        }
        KuaishouCookieCache.shared.store(cookie)
        return cookie
    }

    // MARK: - 通用解析工具

    static func walk(_ value: Any, _ visit: ([String: Any]) -> Void) {
        if let dict = value as? [String: Any] {
            visit(dict)
            for child in dict.values { walk(child, visit) }
        } else if let array = value as? [Any] {
            for child in array { walk(child, visit) }
        }
    }

    static func dictArray(_ value: Any?) -> [[String: Any]] {
        (value as? [Any] ?? []).compactMap { $0 as? [String: Any] }
    }

    static func firstString(_ dict: [String: Any], _ keys: [String]) -> String {
        for key in keys {
            let value = dict.string(key).trimmingCharacters(in: .whitespaces)
            if !value.isEmpty { return value }
        }
        return ""
    }

    static func firstInt(_ dict: [String: Any], _ keys: [String]) -> Int {
        for key in keys {
            let value = dict.int(key)
            if value != 0 { return value }
        }
        return 0
    }

    /// 人气可能是 "1.2万" 字符串（安卓 formatWatching 同），不能只按整数读。
    static func parseCount(_ dict: [String: Any], _ keys: [String]) -> Int {
        for key in keys {
            let text = dict.string(key).trimmingCharacters(in: .whitespaces)
            if text.isEmpty { continue }
            var value = text; var mult = 1.0
            if value.hasSuffix("万") { mult = 10_000; value = String(value.dropLast()) }
            if value.hasSuffix("亿") { mult = 100_000_000; value = String(value.dropLast()) }
            if let n = Double(value.prefix { $0.isNumber || $0 == "." }), n > 0 {
                return Int(n * mult)
            }
        }
        return 0
    }

    static func firstURL(_ dict: [String: Any], _ keys: [String]) -> URL? {
        for key in keys {
            var value = dict.string(key).trimmingCharacters(in: .whitespaces)
            if value.hasPrefix("//") { value = "https:" + value }
            if value.hasPrefix("http"), let url = URL(string: value) { return url }
        }
        return nil
    }

    static func encode(_ string: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return string.addingPercentEncoding(withAllowedCharacters: allowed) ?? string
    }
}

/// 匿名 Cookie 缓存（进程内，30 分钟过期）。
final class KuaishouCookieCache: @unchecked Sendable {
    static let shared = KuaishouCookieCache()
    private let lock = NSLock()
    private var cookie: String?
    private var fetchedAt = Date.distantPast

    func cached() -> String? {
        lock.lock()
        defer { lock.unlock() }
        guard let cookie, Date().timeIntervalSince(fetchedAt) < 30 * 60 else { return nil }
        return cookie
    }
    func store(_ value: String) {
        lock.lock()
        cookie = value
        fetchedAt = Date()
        lock.unlock()
    }
    func merge(_ incoming: String) {
        lock.lock(); defer { lock.unlock() }
        var map: [String: String] = [:]
        var order: [String] = []
        for part in ((cookie ?? "") + "; " + incoming).split(separator: ";") {
            let kv = part.split(separator: "=", maxSplits: 1).map {
                $0.trimmingCharacters(in: .whitespaces)
            }
            guard kv.count == 2, !kv[0].isEmpty else { continue }
            if map[kv[0]] == nil { order.append(kv[0]) }
            map[kv[0]] = kv[1]
        }
        cookie = order.map { "\($0)=\(map[$0] ?? "")" }.joined(separator: "; ")
        fetchedAt = Date()
    }
    func clear() {
        lock.lock()
        cookie = nil
        fetchedAt = .distantPast
        lock.unlock()
    }
}

/// 房间页拿到的 liveStreamId，供弹幕 feed 用（照抖音 DouyinRoomPrime 落 UserDefaults）。
enum KuaishouRoomPrime {
    // cache 所有读写都在 lock 内；Swift 6 对 nonisolated 静态可变状态
    // 直接报错（MutableGlobalVariable），故标 nonisolated(unsafe) 放行，
    // 同 CrashLog.logFD 的处理。上一批编译失败就是这里。
    private static let lock = NSLock()
    nonisolated(unsafe) private static var cache: [String: (liveStreamId: String,
                                        candidates: [KuaishouService.PlayCandidate])] = [:]
    static func store(authorId: String, liveStreamId: String) {
        store(authorId: authorId, liveStreamId: liveStreamId, candidates: [])
    }
    static func store(authorId: String, liveStreamId: String,
                      candidates: [KuaishouService.PlayCandidate]) {
        if !liveStreamId.isEmpty {
            UserDefaults.standard.set(liveStreamId, forKey: "kuaishouLiveStreamId.\(authorId)")
        }
        lock.lock(); defer { lock.unlock() }
        let old = cache[authorId]
        cache[authorId] = (liveStreamId.isEmpty ? (old?.liveStreamId ?? "") : liveStreamId,
                           candidates.isEmpty ? (old?.candidates ?? []) : candidates)
    }
    static func primed(authorId: String)
        -> (liveStreamId: String, candidates: [KuaishouService.PlayCandidate])? {
        lock.lock(); defer { lock.unlock() }
        return cache[authorId]
    }
    static func liveStreamId(authorId: String) -> String? {
        UserDefaults.standard.string(forKey: "kuaishouLiveStreamId.\(authorId)")
    }
}

extension String {
    func ifEmpty(_ fallback: String) -> String { isEmpty ? fallback : self }
}
