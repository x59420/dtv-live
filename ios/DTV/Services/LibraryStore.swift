import Foundation
import Observation
import WidgetKit

@Observable
final class LibraryStore {
    var recent: [Streamer] = []
    var follows: [Streamer] = []
    var pinned: [Streamer] = []
    /// 特别关注（关注三态的第三态）：开播提醒可只提醒这些人。
    var specialFollows: Set<String> = []
    /// 主播备注（streamer.id -> 备注名），列表/卡片优先显示。
    var notes: [String: String] = [:]
    /// 弹幕屏蔽词，与设置页/播放页共用 UserDefaults 的 "blockWords"（逗号分隔）。
    var blockKeywords: [String] = []
    private(set) var refreshingFollows = false
    private let defaults = UserDefaults.standard
    private var snapshotRefreshedAt: [String: Date] = [:]
    private var lastRefreshCompletedAt: Date?

    init() {
        recent = load("recent")
        follows = load("follows")
        pinned = load("pinned")
        // 置顶顺序独立持久化（pinnedOrder 存 id 顺序）：快照刷新重写 pinned
        // 数组时顺序也不会丢；不在顺序表里的新置顶排在后面。
        let pinnedOrder = defaults.stringArray(forKey: "pinnedOrder") ?? []
        if !pinnedOrder.isEmpty {
            let rank = Dictionary(pinnedOrder.enumerated().map { ($1, $0) }, uniquingKeysWith: { first, _ in first })
            pinned.sort { (rank[$0.id] ?? Int.max) < (rank[$1.id] ?? Int.max) }
        }
        specialFollows = Set(defaults.stringArray(forKey: "specialFollows") ?? [])
        notes = defaults.dictionary(forKey: "streamerNotes") as? [String: String] ?? [:]
        blockKeywords = Self.parseBlockWords(defaults.string(forKey: "blockWords") ?? "")
        publishWidgetSnapshot()
    }

    func record(_ streamer: Streamer) {
        var incoming = streamer
        // 深链/链接直达造的是占位主播（「抖音主播」/「直播中」/无头像），
        // 不能把最近里已有的真实名字、标题、头像、封面冲掉。
        if let existing = recent.first(where: { $0.id == streamer.id }) {
            if incoming.name.isEmpty || incoming.name == "\(incoming.platform.rawValue)主播" {
                incoming.name = existing.name
            }
            if incoming.title.isEmpty || incoming.title == "直播中" {
                if !existing.title.isEmpty { incoming.title = existing.title }
            }
            if incoming.avatarURL == nil { incoming.avatarURL = existing.avatarURL }
            if incoming.coverURL == nil { incoming.coverURL = existing.coverURL }
        }
        recent.removeAll { $0.id == streamer.id }
        recent.insert(incoming, at: 0)
        recent = Array(recent.prefix(50))
        save(recent, "recent")
    }

    func toggleFollow(_ streamer: Streamer) {
        if follows.contains(where: { $0.id == streamer.id }) {
            follows.removeAll { $0.id == streamer.id }
            specialFollows.remove(streamer.id)
            saveSpecial()
            if isPinned(streamer) {
                pinned.removeAll { $0.id == streamer.id }
                savePinned()
            }
        } else {
            follows.insert(streamer, at: 0)
        }
        save(follows, "follows")
    }

    /// 关注三态：未关注 -> 关注 -> 特别关注 -> 未关注，点按循环。
    enum FollowState { case none, following, special }
    func followState(_ streamer: Streamer) -> FollowState {
        if specialFollows.contains(streamer.id) { return .special }
        return isFollowing(streamer) ? .following : .none
    }
    func cycleFollowState(_ streamer: Streamer) {
        switch followState(streamer) {
        case .none:
            if !isFollowing(streamer) { follows.insert(streamer, at: 0) }
        case .following:
            specialFollows.insert(streamer.id)
        case .special:
            specialFollows.remove(streamer.id)
            follows.removeAll { $0.id == streamer.id }
            if isPinned(streamer) {
                pinned.removeAll { $0.id == streamer.id }
                savePinned()
            }
        }
        save(follows, "follows")
        saveSpecial()
    }
    func isSpecial(_ streamer: Streamer) -> Bool { specialFollows.contains(streamer.id) }
    /// 只开关特别关注，不动关注本身（长按菜单用；取消特别关注后仍是已关注）。
    func setSpecial(_ streamer: Streamer, _ special: Bool) {
        if special { specialFollows.insert(streamer.id) }
        else { specialFollows.remove(streamer.id) }
        saveSpecial()
    }
    private func saveSpecial() {
        defaults.set(Array(specialFollows), forKey: "specialFollows")
        publishWidgetSnapshot()
    }

    func note(for streamer: Streamer) -> String { notes[streamer.id] ?? "" }
    func setNote(_ note: String, for streamer: Streamer) {
        let trimmed = note.trimmingCharacters(in: .whitespaces)
        if trimmed.isEmpty { notes.removeValue(forKey: streamer.id) }
        else { notes[streamer.id] = trimmed }
        defaults.set(notes, forKey: "streamerNotes")
        publishWidgetSnapshot()
    }

    func togglePin(_ streamer: Streamer) {
        if pinned.contains(where: { $0.id == streamer.id }) { pinned.removeAll { $0.id == streamer.id } }
        else { pinned.insert(streamer, at: 0) }
        savePinned()
    }
    func movePinned(from: IndexSet, to: Int) { pinned.move(fromOffsets: from, toOffset: to); savePinned() }
    /// 头像排长按菜单左移/右移一位，顺序立即持久化。
    func movePinned(_ streamer: Streamer, offset: Int) {
        guard let index = pinned.firstIndex(where: { $0.id == streamer.id }) else { return }
        let target = index + offset
        guard pinned.indices.contains(target) else { return }
        pinned.swapAt(index, target)
        savePinned()
    }
    func pinnedIndex(of streamer: Streamer) -> Int? {
        pinned.firstIndex { $0.id == streamer.id }
    }
    private func savePinned() {
        defaults.set(pinned.map(\.id), forKey: "pinnedOrder")
        save(pinned, "pinned")
    }
    func moveFollows(from: IndexSet, to: Int, ordered: [Streamer]) {
        var list = ordered
        list.move(fromOffsets: from, toOffset: to)
        // 只把可见条目按新顺序填回原位置，置顶/被过滤掉的关注原样保留。
        let visibleIds = Set(ordered.map(\.id))
        var iterator = list.makeIterator()
        follows = follows.map { visibleIds.contains($0.id) ? (iterator.next() ?? $0) : $0 }
        save(follows, "follows")
    }
    func deleteFollows(at offsets: IndexSet, ordered: [Streamer]) {
        let ids = Set(offsets.map { ordered[$0].id })
        follows.removeAll { ids.contains($0.id) }
        pinned.removeAll { ids.contains($0.id) }
        specialFollows.subtract(ids)
        saveSpecial()
        save(follows, "follows"); savePinned()
    }
    func restoreRecent(_ items: [Streamer]) { recent = items; save(recent, "recent") }
    func isPinned(_ streamer: Streamer) -> Bool { pinned.contains { $0.id == streamer.id } }
    func deleteRecent(_ streamer: Streamer) { recent.removeAll { $0.id == streamer.id }; save(recent, "recent") }
    func clearRecent() { recent = []; save(recent, "recent") }
    func isFollowing(_ streamer: Streamer) -> Bool { follows.contains { $0.id == streamer.id } }

    // MARK: - 局域网同步合并（照安卓 LanSync/Store.mergeImportedSync）

    /// 导出前现读一遍，设置页刚改的屏蔽词也能带上。
    func currentBlockKeywords() -> [String] {
        blockKeywords = Self.parseBlockWords(defaults.string(forKey: "blockWords") ?? "")
        return blockKeywords
    }

    /// 增量合并：只加本地没有的关注和屏蔽词，永不删除；已有的只更新快照字段。
    /// 返回（新增关注数，新增屏蔽词数）。
    @MainActor
    func mergeImported(streamers: [Streamer], keywords: [String]) -> (addedFollows: Int, addedKeywords: Int) {
        var addedFollows = 0
        for streamer in streamers where !streamer.roomId.isEmpty {
            applySnapshot(streamer)
            if !follows.contains(where: { $0.id == streamer.id }) {
                follows.append(streamer)
                addedFollows += 1
            }
        }
        var merged = currentBlockKeywords()
        var addedKeywords = 0
        for keyword in keywords {
            let value = keyword.trimmingCharacters(in: .whitespaces)
            if !value.isEmpty && !merged.contains(value) {
                merged.append(value)
                addedKeywords += 1
            }
        }
        if addedKeywords > 0 {
            blockKeywords = merged
            defaults.set(merged.joined(separator: ","), forKey: "blockWords")
        }
        if addedFollows > 0 { save(follows, "follows") }
        if addedFollows > 0 || addedKeywords > 0 {
            Task { await refreshFollows(force: false) }
        }
        return (addedFollows, addedKeywords)
    }

    private static func parseBlockWords(_ raw: String) -> [String] {
        raw.split(separator: ",")
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
    }

    // MARK: - 关注状态刷新（照安卓 Store.refreshSnapshots）

    /// 刷新关注/置顶/最近的直播状态与快照。force=false 时 2 分钟内刷过的不重复刷，
    /// 名字/头像/封面缺失的除外；force=true 为下拉刷新。五平台都刷，抖音走 enter 接口，快手走房间页。
    @MainActor
    func refreshFollows(force: Bool) async {
        guard !refreshingFollows else { return }
        let requestedAt = Date()
        let effectiveForce = force && (lastRefreshCompletedAt.map { requestedAt > $0 } ?? true)
        let ttl: TimeInterval = 2 * 60
        var seen = Set<String>()
        var targets: [Streamer] = []
        for streamer in pinned + follows + recent where seen.insert(streamer.id).inserted {
            let stale = snapshotRefreshedAt[streamer.id].map { requestedAt.timeIntervalSince($0) >= ttl } ?? true
            if effectiveForce || stale || streamer.name.isEmpty || streamer.name == streamer.roomId
                || streamer.avatarURL == nil || streamer.coverURL == nil {
                targets.append(streamer)
            }
        }
        guard !targets.isEmpty else {
            lastRefreshCompletedAt = requestedAt
            return
        }
        // 置顶优先，其次直播中的，其次关注的，屏幕上的先更新（安卓 snapshotPriorityOrder）。
        let pinnedIndex = Dictionary(uniqueKeysWithValues: pinned.enumerated().map { ($1.id, $0) })
        let followedIds = Set(follows.map(\.id))
        targets.sort {
            let leftPin = pinnedIndex[$0.id] ?? Int.max
            let rightPin = pinnedIndex[$1.id] ?? Int.max
            if leftPin != rightPin { return leftPin < rightPin }
            if $0.isLive != $1.isLive { return $0.isLive }
            return followedIds.contains($0.id) && !followedIds.contains($1.id)
        }

        let liveBefore = Dictionary(uniqueKeysWithValues: follows.map { ($0.id, $0.isLive) })
        refreshingFollows = true
        defer {
            refreshingFollows = false
            lastRefreshCompletedAt = Date()
        }
        var changed = false
        // 每家详情接口都是单主播的，8 路并发、单个 8 秒封顶，结果到一个应用一个。
        await withTaskGroup(of: (String, Streamer?).self) { group in
            var iterator = targets.makeIterator()
            func enqueueNext() {
                guard let target = iterator.next() else { return }
                group.addTask { (target.id, await Self.fetchSnapshot(target)) }
            }
            for _ in 0..<min(8, targets.count) { enqueueNext() }
            for await (id, snapshot) in group {
                snapshotRefreshedAt[id] = Date()
                if let snapshot {
                    applySnapshot(snapshot)
                    changed = true
                }
                enqueueNext()
            }
        }
        if changed {
            save(follows, "follows")
            savePinned()
            save(recent, "recent")
            // 开播提醒：关注的人由未开播变开播时发本地通知（设置可关/只提醒特别关注）。
            publishWidgetSnapshot()
            for streamer in follows where streamer.isLive && liveBefore[streamer.id] == false {
                LiveNotifier.notifyLive(streamer, special: isSpecial(streamer),
                                        note: note(for: streamer))
            }
        }
    }

    /// 把新快照并进关注/置顶/最近三处已有条目，空字段不覆盖旧值。
    @MainActor
    private func applySnapshot(_ snapshot: Streamer) {
        func merge(_ list: inout [Streamer]) {
            guard let index = list.firstIndex(where: { $0.id == snapshot.id }) else { return }
            var current = list[index]
            // 占位名/占位标题不覆盖已有真值（深链进房先记最近时就是占位）。
            if !snapshot.name.isEmpty,
               snapshot.name != "\(snapshot.platform.rawValue)主播" || current.name.isEmpty {
                current.name = snapshot.name
            }
            if !snapshot.title.isEmpty,
               snapshot.title != "直播中" || current.title.isEmpty {
                current.title = snapshot.title
            }
            if let cover = snapshot.coverURL { current.coverURL = cover }
            if let avatar = snapshot.avatarURL { current.avatarURL = avatar }
            if snapshot.viewers > 0 { current.viewers = snapshot.viewers }
            current.isLive = snapshot.isLive
            list[index] = current
        }
        merge(&follows)
        merge(&pinned)
        merge(&recent)
    }

    /// 播放页拿到真实主播信息后回写关注/置顶/最近三处并落盘，
    /// 占位名/标题/头像在卡片上也一起纠正。
    @MainActor
    func updateSnapshot(_ snapshot: Streamer) {
        applySnapshot(snapshot)
        save(follows, "follows")
        savePinned()
        save(recent, "recent")
    }

    /// 深链回来时先找本地已有的真实条目，别用占位主播新开播放页。
    func knownStreamer(id: String) -> Streamer? {
        (pinned + follows + recent).first { $0.id == id }
    }

    /// 单主播详情快照，接口照安卓 AndroidDtvRepository.fetchFollowedStreamerSnapshot。
    /// 拿不到或状态不明时返回 nil，保留卡片原状态。
    private static func fetchSnapshot(_ streamer: Streamer) async -> Streamer? {
        await withTaskGroup(of: Streamer?.self) { group in
            group.addTask { await fetchSnapshotUncapped(streamer) }
            group.addTask {
                try? await Task.sleep(for: .seconds(8))
                return nil
            }
            let result = await group.next() ?? nil
            group.cancelAll()
            return result
        }
    }

    private static func fetchSnapshotUncapped(_ streamer: Streamer) async -> Streamer? {
        let api = APIClient.shared
        var updated = streamer
        do {
            switch streamer.platform {
            case .bilibili:
                let root = try await api.json(
                    "https://api.live.bilibili.com/xlive/web-room/v1/index/getH5InfoByRoom?room_id=\(streamer.roomId)",
                    headers: ["Referer": "https://live.bilibili.com/"]
                ) as? [String: Any] ?? [:]
                let data = root.dict("data")
                let room = data.dict("room_info")
                let anchor = data.dict("anchor_info").dict("base_info")
                if !anchor.string("uname").isEmpty { updated.name = anchor.string("uname") }
                if !room.string("title").isEmpty { updated.title = room.string("title") }
                if let avatar = anchor.url("face") { updated.avatarURL = avatar }
                let live: Bool? = room["live_status"] != nil ? room.int("live_status") == 1 : nil
                if let live { updated.isLive = live }
                // 未开播用稳定的 user_cover，直播中用 keyframe（照安卓）。
                let coverKeys = live == true ? ["keyframe", "cover", "user_cover"] : ["user_cover", "cover", "keyframe"]
                for key in coverKeys {
                    if let cover = room.url(key) { updated.coverURL = cover; break }
                }
                if room.int("online") > 0 { updated.viewers = room.int("online") }
            case .douyu:
                let root = try await api.json(
                    "https://www.douyu.com/betard/\(streamer.roomId)",
                    headers: ["Referer": "https://www.douyu.com/\(streamer.roomId)"]
                ) as? [String: Any] ?? [:]
                let data = root.dict("data")
                let room = !data.dict("room").isEmpty ? data.dict("room")
                    : !root.dict("room").isEmpty ? root.dict("room")
                    : !data.isEmpty ? data : root
                if !room.string("room_name").isEmpty { updated.title = room.string("room_name") }
                if !room.string("nickname").isEmpty { updated.name = room.string("nickname") }
                for key in ["avatar_mid", "avatarMid", "avatar"] {
                    if let avatar = room.url(key) { updated.avatarURL = avatar; break }
                }
                for key in ["coverSrc", "room_pic", "roomPic", "room_src", "roomSrc", "room_thumb", "roomThumb"] {
                    if let cover = douyuCover(room.string(key)) { updated.coverURL = cover; break }
                }
                if room.int("videoLoop") == 1 || room.int("isLoop") == 1 || room.int("is_loop") == 1 {
                    updated.isLive = false
                } else if room["show_status"] != nil {
                    switch room.int("show_status") {
                    case 1: updated.isLive = true
                    case 0, 2: updated.isLive = false
                    default: break
                    }
                }
                let online = ["iol", "ol", "online", "hn"].map { room.string($0) }.first { !$0.isEmpty } ?? ""
                if let viewers = parseViewers(online), viewers > 0 { updated.viewers = viewers }
            case .huya:
                let root = try await api.json(
                    "https://mp.huya.com/cache.php?m=Live&do=profileRoom&roomid=\(streamer.roomId)"
                ) as? [String: Any] ?? [:]
                let data = root.dict("data")
                guard !data.isEmpty else { return nil }
                let profile = data.dict("profileInfo")
                let liveData = data.dict("liveData")
                if !profile.string("nick").isEmpty { updated.name = profile.string("nick") }
                if let avatar = profile.url("avatar180") ?? liveData.url("avatar180") { updated.avatarURL = avatar }
                if !liveData.string("introduction").isEmpty { updated.title = liveData.string("introduction") }
                if let cover = liveData.url("screenshot") ?? liveData.url("sScreenshot") { updated.coverURL = cover }
                switch data.string("liveStatus").uppercased() {
                case "ON": updated.isLive = true
                case "OFF": updated.isLive = false
                default: break
                }
                if liveData.int("totalCount") > 0 { updated.viewers = liveData.int("totalCount") }
            case .douyin:
                let info = try await DouyinService.shared.fetchEnter(
                    webRid: streamer.roomId, retryWhenNoStream: false)
                guard info.hasRoomInfo else { return nil }
                if let name = info.anchorName, !name.isEmpty { updated.name = name }
                if let title = info.title, !title.isEmpty { updated.title = title }
                if let avatar = info.avatarURL.flatMap(URL.init(string:)) { updated.avatarURL = avatar }
                if let cover = info.coverURL.flatMap(URL.init(string:)) { updated.coverURL = cover }
                if let viewers = info.viewerCountStr {
                    let count = DouyinService.parseViewerCount(viewers)
                    if count > 0 { updated.viewers = count }
                }
                updated.isLive = info.isLive
            case .kuaishou:
                guard let snapshot = await KuaishouService.shared.snapshot(authorId: streamer.roomId)
                else { return nil }
                if !snapshot.name.isEmpty { updated.name = snapshot.name }
                if !snapshot.title.isEmpty { updated.title = snapshot.title }
                if let cover = snapshot.coverURL { updated.coverURL = cover }
                if let avatar = snapshot.avatarURL { updated.avatarURL = avatar }
                if snapshot.viewers > 0 { updated.viewers = snapshot.viewers }
                updated.isLive = snapshot.isLive
            }
        } catch {
            return nil
        }
        return updated
    }

    private static func douyuCover(_ raw: String) -> URL? {
        let value = raw.trimmingCharacters(in: .whitespaces)
        guard !value.isEmpty else { return nil }
        if value.hasPrefix("http://") || value.hasPrefix("https://") { return URL(string: value) }
        if value.hasPrefix("//") { return URL(string: "https:" + value) }
        if value.hasPrefix("/") { return URL(string: "https://rpic.douyucdn.cn" + value) }
        return URL(string: "https://rpic.douyucdn.cn/" + value)
    }

    private static func parseViewers(_ raw: String) -> Int? {
        let value = raw.trimmingCharacters(in: .whitespaces)
        if value.hasSuffix("万"), let number = Double(value.dropLast()) {
            return Int(number * 10_000)
        }
        return Int(value)
    }

    private func load(_ key: String) -> [Streamer] {
        guard let data = defaults.data(forKey: key) else { return [] }
        return (try? JSONDecoder().decode([Streamer].self, from: data)) ?? []
    }

    private func save(_ value: [Streamer], _ key: String) {
        defaults.set(try? JSONEncoder().encode(value), forKey: key)
        if key == "follows" || key == "pinned" { publishWidgetSnapshot() }
    }

    /// 把关注直播状态写进 App Group 共享区给小组件，并让系统刷新小组件。
    /// 侧载签名没给 App Group 时 suite 为 nil，静默跳过（小组件显示占位）。
    func publishWidgetSnapshot() {
        struct Item: Codable {
            var name: String, title: String, platform: String
            var roomId: String, isLive: Bool, special: Bool, pinned: Bool
        }
        let pinnedIds = Set(pinned.map(\.id))
        let rest = follows.filter { !pinnedIds.contains($0.id) }
            .sorted { a, b in
                (a.isLive ? 0 : 1, isSpecial(a) ? 0 : 1) < (b.isLive ? 0 : 1, isSpecial(b) ? 0 : 1)
            }
        let items = (pinned + rest)
            .prefix(10)
            .map { streamer in
                Item(name: note(for: streamer).isEmpty ? streamer.name : note(for: streamer),
                     title: streamer.title,
                     platform: LanSync.platformName(streamer.platform),
                     roomId: streamer.roomId, isLive: streamer.isLive,
                     special: isSpecial(streamer), pinned: pinnedIds.contains(streamer.id))
            }
        guard let data = try? JSONEncoder().encode(Array(items)),
              let shared = UserDefaults(suiteName: "group.com.dtvg.dtv") else { return }
        shared.set(data, forKey: "widgetFollows")
        WidgetCenter.shared.reloadAllTimelines()
    }
}
