import CryptoKit
import Foundation
import JavaScriptCore

// MARK: - 画质 / 线路模型（照安卓 dtv/mobile/repo/DtvRepository.kt 的 Playback*）

struct PlaybackQuality: Identifiable, Hashable {
    var id: String
    var label: String
}

struct PlaybackLine: Identifiable, Hashable {
    var id: String
    var label: String
    var qualities: [PlaybackQuality] = []
}

struct PlaybackOptions {
    var lines: [PlaybackLine] = []
    var defaultLineId: String?
    var defaultQualityId: String?

    func line(_ id: String?) -> PlaybackLine? {
        guard let id else { return defaultLine }
        return lines.first { $0.id == id } ?? lines.first { $0.id.lowercased() == id.lowercased() }
    }
    var defaultLine: PlaybackLine? {
        if let defaultLineId, let found = lines.first(where: { $0.id == defaultLineId }) { return found }
        return lines.first
    }
}

struct ResolvedPlayback {
    var url: URL
    var qualityId: String?
    var lineId: String?
    /// 播放内核要带的请求头（Referer / User-Agent / Cookie），各平台照安卓取流请求。
    var headers: [String: String] = [:]
    /// 显式协议（不靠 URL 猜）：flv 走 VLCKit，hls 走 AVPlayer。
    var format: String = ""
    var isFLV: Bool {
        format.isEmpty ? url.absoluteString.lowercased().contains(".flv") : format == "flv"
    }
}

/// 抖音 enter 接口拿到的真实 roomId，供弹幕 WS 用（安卓是 prime() 内存传，这里落 UserDefaults）。
enum DouyinRoomPrime {
    static func store(webRid: String, roomId: String) {
        UserDefaults.standard.set(roomId, forKey: "douyinRealRoomId.\(webRid)")
    }
    static func roomId(webRid: String) -> String? {
        UserDefaults.standard.string(forKey: "douyinRealRoomId.\(webRid)")
    }
}

// MARK: - 公共小工具

enum PlaybackCrypto {
    static func md5Hex(_ string: String) -> String {
        Insecure.MD5.hash(data: Data(string.utf8)).map { String(format: "%02x", $0) }.joined()
    }
}

enum PlaybackHTTP {
    /// applyLoginCookie=false 时不拼 B站登录 Cookie（免登录态重试用）。
    static func data(_ urlString: String, method: String = "GET", body: String? = nil,
                     headers: [String: String] = [:],
                     applyLoginCookie: Bool = true) async throws -> (Data, HTTPURLResponse?) {
        guard let url = URL(string: urlString) else { throw APIError.badURL }
        var request = URLRequest(url: url)
        request.httpMethod = method
        if let body { request.httpBody = Data(body.utf8) }
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        if applyLoginCookie { request.applyBilibiliLoginCookie() }
        let (data, response) = try await URLSession.shared.data(for: request)
        return (data, response as? HTTPURLResponse)
    }

    static func json(_ urlString: String, method: String = "GET", body: String? = nil,
                     headers: [String: String] = [:],
                     applyLoginCookie: Bool = true) async throws -> [String: Any] {
        let (data, response) = try await data(urlString, method: method, body: body, headers: headers,
                                              applyLoginCookie: applyLoginCookie)
        if let response, !(200..<300).contains(response.statusCode) { throw APIError.http(response.statusCode) }
        return (try JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
    }

    static func text(_ urlString: String, headers: [String: String] = [:]) async throws -> String {
        let (data, response) = try await data(urlString, headers: headers)
        if let response, !(200..<300).contains(response.statusCode) { throw APIError.http(response.statusCode) }
        return String(data: data, encoding: .utf8) ?? ""
    }
}

extension Dictionary where Key == String, Value == Any {
    /// 数字数组（如 B站 accept_qn）。
    func intArray(_ key: String) -> [Int] {
        (self[key] as? [Any] ?? []).compactMap { ($0 as? NSNumber)?.intValue }
    }
    /// 字符串字典（如抖音 hls_pull_url_map），滤空值。
    func stringMap(_ key: String) -> [String: String] {
        var out: [String: String] = [:]
        for (k, v) in self[key] as? [String: Any] ?? [:] {
            if let s = v as? String, !s.isEmpty { out[k] = s }
        }
        return out
    }
}

// MARK: - PlaybackService

/// 五平台画质/线路真实取流：哔哩哔哩/斗鱼/虎牙/抖音照安卓
/// AndroidDtvRepository.fetchPlaybackOptions/resolvePlayback 及各平台
/// StreamUrlResolver 移植，快手走房间页 playUrls（KuaishouService）。
/// B站请求经 PlaybackHTTP 自动带登录 Cookie（只发 bilibili.com，播放 CDN
/// 头仍只带 Referer/UA），失败/无流时免登录态重试再试 play-gateway 试看；
/// 斗鱼带登录 Cookie，失败时降游客重试；抖音用安卓同款默认 ttwid。
struct PlaybackService {
    static let shared = PlaybackService()

    func fetchOptions(_ streamer: Streamer) async throws -> PlaybackOptions {
        switch streamer.platform {
        case .bilibili: return try await bilibiliPlayData(roomId: streamer.roomId, qn: nil).options
        case .douyu:
            let info = try await douyuPlayInfoWithGuestFallback(roomId: streamer.roomId)
            let qualities = info.variants.map { PlaybackQuality(id: String($0.rate), label: $0.name) }
            var seen = Set<String>()
            let lines = info.cdns.filter { seen.insert($0).inserted }
                .map { PlaybackLine(id: $0, label: Self.douyuLineLabel($0), qualities: qualities) }
            return PlaybackOptions(lines: lines, defaultLineId: lines.first?.id,
                                   defaultQualityId: Self.douyuDefaultQualityId(info))
        case .huya:
            let candidates = try await huyaCandidates(roomId: streamer.roomId)
            var seen = Set<String>()
            let lines = candidates.filter { seen.insert($0.id).inserted }
                .map { PlaybackLine(id: $0.id, label: $0.label) }
            return PlaybackOptions(lines: lines, defaultLineId: Self.huyaBest(candidates)?.id)
        case .douyin:
            let room = try await douyinEnter(webRid: streamer.roomId)
            var lines: [PlaybackLine] = []
            if !room.hls.isEmpty {
                lines.append(PlaybackLine(id: "hls", label: "HLS", qualities: Self.douyinQualities(room.hls)))
            }
            if !room.flv.isEmpty {
                lines.append(PlaybackLine(id: "flv", label: "FLV", qualities: Self.douyinQualities(room.flv)))
            }
            return PlaybackOptions(lines: lines, defaultLineId: lines.first?.id,
                                   defaultQualityId: lines.first?.qualities.first?.id)
        case .kuaishou:
            let info = try await KuaishouService.shared.roomInfo(authorId: streamer.roomId)
            guard !info.candidates.isEmpty else {
                throw APIError.unsupported("快手未找到可用播放地址（可能未开播）")
            }
            let lines = Self.kuaishouLines(info.candidates)
            let best = KuaishouService.bestCandidate(info.candidates)
            return PlaybackOptions(
                lines: lines,
                defaultLineId: best.map { Self.kuaishouLineId($0) } ?? lines.first?.id,
                defaultQualityId: best?.qualityId)
        }
    }

    func resolve(_ streamer: Streamer, qualityId: String?, lineId: String?) async throws -> ResolvedPlayback {
        switch streamer.platform {
        case .bilibili: return try await bilibiliResolve(roomId: streamer.roomId, qualityId: qualityId, lineId: lineId)
        case .douyu: return try await douyuResolveWithGuestFallback(roomId: streamer.roomId, qualityId: qualityId, lineId: lineId)
        case .huya: return try await huyaResolve(roomId: streamer.roomId, lineId: lineId)
        case .douyin: return try await douyinResolve(webRid: streamer.roomId, qualityId: qualityId, lineId: lineId)
        case .kuaishou: return try await kuaishouResolve(authorId: streamer.roomId, qualityId: qualityId, lineId: lineId)
        }
    }
}

// MARK: - 哔哩哔哩（BilibiliStreamUrlResolverAndroid）

extension PlaybackService {
    fileprivate struct BiliCandidate {
        var baseUrl: String, host: String, extra: String
        var lineId: String, lineLabel: String
        var currentQualityId: String?
        var qualities: [PlaybackQuality]
        var urlString: String {
            let extraPart = extra.drop(while: { $0 == "?" || $0 == "&" })
            let joiner = extraPart.isEmpty ? "" : (baseUrl.hasSuffix("?") || baseUrl.hasSuffix("&") ? "" : (baseUrl.contains("?") ? "&" : "?"))
            var host = host
            while host.hasSuffix("/") { host.removeLast() }
            return host + baseUrl + joiner + extraPart
        }
        var score: Int {
            let b = baseUrl.lowercased()
            if b.contains("index.m3u8") { return 0 }
            if b.contains(".m3u8") { return 1 }
            if b.contains(".flv") { return 2 }
            return 9
        }
    }

    /// 取流兜底链：带登录态 getRoomPlayInfo → 免登录态（免签名）重试 →
    /// play-gateway master try_look 试看。任一步拿到流就停。
    fileprivate func bilibiliPlayData(roomId: String, qn: Int?)
        async throws -> (options: PlaybackOptions, candidates: [BiliCandidate], actualQualityId: String?) {
        do {
            return try await bilibiliPlayDataAttempt(roomId: roomId, qn: qn, useLogin: true)
        } catch {
            do {
                return try await bilibiliPlayDataAttempt(roomId: roomId, qn: qn, useLogin: false)
            } catch {
                return try await bilibiliPlayGateway(roomId: roomId, qn: qn)
            }
        }
    }

    fileprivate func bilibiliPlayDataAttempt(roomId: String, qn: Int?, useLogin: Bool)
        async throws -> (options: PlaybackOptions, candidates: [BiliCandidate], actualQualityId: String?) {
        let quality = qn ?? 10000
        let root = try await PlaybackHTTP.json(
            "https://api.live.bilibili.com/xlive/web-room/v2/index/getRoomPlayInfo?room_id=\(roomId)&protocol=0,1&format=0,1,2&codec=0&qn=\(quality)&platform=web",
            headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://live.bilibili.com/"],
            applyLoginCookie: useLogin)
        guard root.int("code") == 0 else { throw APIError.unsupported("B站播放地址获取失败: code=\(root.int("code"))") }
        let candidates = Self.biliCandidates(root)
        guard !candidates.isEmpty else { throw APIError.unsupported("B站未解析到播放地址") }
        var seen = Set<String>()
        let lines = candidates.filter { seen.insert($0.lineId).inserted }
            .map { PlaybackLine(id: $0.lineId, label: $0.lineLabel, qualities: $0.qualities) }
        let best = candidates.min { $0.score < $1.score }
        let options = PlaybackOptions(lines: lines, defaultLineId: best?.lineId,
                                      defaultQualityId: best?.currentQualityId)
        return (options, candidates, best?.currentQualityId ?? qn.map(String.init))
    }

    /// play-gateway 试看兜底：master/url + try_look=1，免登录态请求；
    /// 响应形状未联调，先按 getRoomPlayInfo 同形解析，再兜底扫 durl/任意流地址。
    fileprivate func bilibiliPlayGateway(roomId: String, qn: Int?)
        async throws -> (options: PlaybackOptions, candidates: [BiliCandidate], actualQualityId: String?) {
        let quality = qn ?? 10000
        let root = try await PlaybackHTTP.json(
            "https://api.live.bilibili.com/xlive/play-gateway/master/url?cid=\(roomId)&room_id=\(roomId)&qn=\(quality)&platform=web&protocol=0,1&format=0,1,2&codec=0&try_look=1",
            headers: ["User-Agent": "Mozilla/5.0", "Referer": "https://live.bilibili.com/"],
            applyLoginCookie: false)
        var candidates = Self.biliCandidates(root)
        if candidates.isEmpty { candidates = Self.biliGatewayCandidates(root, quality: quality) }
        guard !candidates.isEmpty else {
            throw APIError.unsupported("B站播放地址获取失败（试看兜底也无流）")
        }
        var seen = Set<String>()
        let lines = candidates.filter { seen.insert($0.lineId).inserted }
            .map { PlaybackLine(id: $0.lineId, label: $0.lineLabel, qualities: $0.qualities) }
        let best = candidates.min { $0.score < $1.score }
        let options = PlaybackOptions(lines: lines, defaultLineId: best?.lineId,
                                      defaultQualityId: best?.currentQualityId)
        return (options, candidates, best?.currentQualityId ?? String(quality))
    }

    fileprivate static func biliCandidates(_ root: [String: Any]) -> [BiliCandidate] {
        let data = root.dict("data")
        let playurl = data.dict("playurl_info").dict("playurl")
        let streams = playurl.array("stream")
        var qualityLabels: [String: String] = [:]
        for item in playurl.array("g_qn_desc") {
            let label = item.string("desc").trimmingCharacters(in: .whitespaces)
            if !label.isEmpty { qualityLabels[String(item.int("qn"))] = label }
        }
        var candidates: [BiliCandidate] = []
        for stream in streams {
            for format in stream.array("format") {
                let formatName = format.string("format_name")
                for codec in format.array("codec") {
                    let baseUrl = codec.string("base_url").trimmingCharacters(in: .whitespaces)
                    guard !baseUrl.isEmpty else { continue }
                    let codecName = codec.string("codec_name")
                    var seenQn = Set<Int>()
                    let qualities = codec.intArray("accept_qn").filter { seenQn.insert($0).inserted }
                        .compactMap { qn in qualityLabels[String(qn)].map { PlaybackQuality(id: String(qn), label: $0) } }
                    let currentQn = codec["current_qn"] as? NSNumber
                    let proto = (baseUrl.lowercased().contains(".m3u8") || formatName.lowercased().contains("ts")) ? "HLS" : "FLV"
                    // 安卓只取 url_info[0]；这里每个 url_info 都是一条真实线路，全部展开供切换。
                    for info in codec.array("url_info") {
                        let host = info.string("host").trimmingCharacters(in: .whitespaces)
                        guard !host.isEmpty else { continue }
                        candidates.append(BiliCandidate(
                            baseUrl: baseUrl, host: host, extra: info.string("extra").trimmingCharacters(in: .whitespaces),
                            lineId: "\(proto)|\(formatName)|\(codecName)|\(host)",
                            lineLabel: "\(proto) · \(Self.biliFriendlyHost(host))",
                            currentQualityId: currentQn.map { String($0.intValue) }, qualities: qualities))
                    }
                }
            }
        }
        return candidates
    }

    /// 试看响应兜底解析：递归收集 .m3u8/.flv 地址（含 data.durl[].url 形状）。
    fileprivate static func biliGatewayCandidates(_ root: [String: Any], quality: Int) -> [BiliCandidate] {
        var urls: [String] = []
        var seen = Set<String>()
        func walk(_ value: Any) {
            if let dict = value as? [String: Any] {
                for child in dict.values { walk(child) }
            } else if let array = value as? [Any] {
                for child in array { walk(child) }
            } else if let string = value as? String {
                var url = string.trimmingCharacters(in: .whitespaces)
                if url.hasPrefix("//") { url = "https:" + url }
                let lower = url.lowercased()
                if url.hasPrefix("http"), lower.contains(".m3u8") || lower.contains(".flv"),
                   seen.insert(url).inserted {
                    urls.append(url)
                }
            }
        }
        walk(root)
        return urls.map { url in
            let proto = url.lowercased().contains(".m3u8") ? "HLS" : "FLV"
            let host = URL(string: url)?.host ?? ""
            return BiliCandidate(
                baseUrl: url, host: "", extra: "",
                lineId: "\(proto)|gateway|\(host)",
                lineLabel: "\(proto) · \(Self.biliFriendlyHost(host)) · 试看",
                currentQualityId: String(quality),
                qualities: [PlaybackQuality(id: String(quality), label: "试看")])
        }
    }

    fileprivate func bilibiliResolve(roomId: String, qualityId: String?, lineId: String?) async throws -> ResolvedPlayback {
        let data = try await bilibiliPlayData(roomId: roomId, qn: qualityId.flatMap(Int.init))
        let selected: BiliCandidate
        if let lineId {
            guard let found = data.candidates.first(where: { $0.lineId.lowercased() == lineId.lowercased() }) else {
                throw APIError.unsupported("当前直播不提供所选线路")
            }
            selected = found
        } else {
            let pool = data.candidates.filter { c in
                qualityId == nil || c.qualities.contains { $0.id.lowercased() == qualityId!.lowercased() }
            }
            guard let found = pool.min(by: { $0.score < $1.score }) else {
                throw APIError.unsupported(qualityId == nil ? "B站未找到可用播放地址" : "当前直播不提供所选画质")
            }
            selected = found
        }
        if let qualityId {
            guard selected.qualities.contains(where: { $0.id.lowercased() == qualityId.lowercased() }) else {
                throw APIError.unsupported("当前线路不提供所选画质")
            }
            if let actual = selected.currentQualityId, actual.lowercased() != qualityId.lowercased() {
                throw APIError.unsupported("平台实际返回画质 \(actual)，与所选画质 \(qualityId) 不一致")
            }
        }
        guard let url = URL(string: selected.urlString) else { throw APIError.badURL }
        return ResolvedPlayback(url: url, qualityId: selected.currentQualityId ?? qualityId ?? data.actualQualityId,
                                lineId: selected.lineId,
                                headers: ["Referer": "https://live.bilibili.com/", "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36"], format: selected.lineId.hasPrefix("HLS") ? "hls" : "flv")
    }

    fileprivate static func biliFriendlyHost(_ host: String) -> String {
        var n = host.lowercased()
        if n.hasPrefix("https://") { n.removeFirst(8) }
        if n.hasPrefix("http://") { n.removeFirst(7) }
        n = n.split(separator: "/").first.map(String.init) ?? n
        if n.contains("hdslb.com") || n.contains("biliapi") { return "B站" }
        if n.contains("szbdyd") { return "百度" }
        if n.contains("mcdn") { return "移动" }
        return n
    }
}

// MARK: - 虎牙（HuyaStreamUrlResolverAndroid；只有线路、无画质档，与安卓一致）

extension PlaybackService {
    fileprivate struct HuyaCandidate { var id: String, label: String, url: String, format: String }

    fileprivate static let huyaMobileUA = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1"
    fileprivate static let huyaDesktopUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
    fileprivate static let huyaCookie = "huya_ua=webh5&0.1.0&websocket"

    fileprivate func huyaCandidates(roomId: String) async throws -> [HuyaCandidate] {
        func fetchHtml(mobile: Bool) async throws -> String {
            try await PlaybackHTTP.text("https://www.huya.com/\(roomId)", headers: [
                "User-Agent": mobile ? Self.huyaMobileUA : Self.huyaDesktopUA,
                "Accept": mobile ? "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
                                 : "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
                "Referer": mobile ? "https://m.huya.com/" : "https://www.huya.com/",
                "Accept-Language": "zh-CN,zh;q=0.9,en-US;q=0.6,en;q=0.4",
                "Cookie": LoginService.mergeCookieHeader(base: Self.huyaCookie, overlay: LoginService.shared.webCookieHeader(.huya)) ?? Self.huyaCookie,
            ])
        }
        func parse(_ html: String) -> [HuyaCandidate] {
            guard let regex = try? NSRegularExpression(
                pattern: "stream:\\s*(\\{\"data\".*?),\"iWebDefaultBitRate\"",
                options: [.dotMatchesLineSeparators]),
                  let match = regex.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
                  let range = Range(match.range(at: 1), in: html),
                  let root = (try? JSONSerialization.jsonObject(with: Data((String(html[range]) + "}").utf8))) as? [String: Any],
                  let first = root.array("data").first else { return [] }
            // 每条 CDN 出 HLS + FLV 两条线路：HLS 走 AVPlayer（系统小窗），
            // FLV 走 VLCKit；此前只拼 FLV，虎牙永远进不了系统 PiP。
            // 两组 antiCode 签名算法相同（HuyaService 同结论）。
            return first.array("gameStreamInfoList").flatMap { item -> [HuyaCandidate] in
                let cdn = item.string("sCdnType")
                let streamName = item.string("sStreamName")
                guard !streamName.isEmpty else { return [] }
                let groups: [(url: String, suffix: String, anti: String, format: String)] = [
                    (item.string("sHlsUrl"), item.string("sHlsUrlSuffix"),
                     item.string("sHlsAntiCode"), "hls"),
                    (item.string("sFlvUrl"), item.string("sFlvUrlSuffix"),
                     item.string("sFlvAntiCode"), "flv"),
                ]
                return groups.compactMap { group in
                    guard !group.url.isEmpty, !group.suffix.isEmpty, !group.anti.isEmpty,
                          let antiParams = try? Self.huyaAntiCode(
                              streamName: streamName, antiCode: group.anti) else { return nil }
                    var base = group.url
                    while base.hasSuffix("/") { base.removeLast() }
                    if base.hasPrefix("//") { base = "https:" + base }
                    var url = "\(base)/\(streamName).\(group.suffix)?\(antiParams)"
                    // FLV 照安卓强制 http 躲 TLS/SNI；HLS 保留 https（AVPlayer 要求）。
                    if group.format == "flv" { url = Self.enforceHttp(url) }
                    return HuyaCandidate(
                        id: "\(cdn)|\(group.format)",
                        label: "\(Self.huyaLineLabel(cdn)) · \(group.format.uppercased())",
                        url: url, format: group.format)
                }
            }
        }
        let desktop = parse(try await fetchHtml(mobile: false))
        if !desktop.isEmpty { return desktop }
        return parse(try await fetchHtml(mobile: true))
    }

    fileprivate func huyaResolve(roomId: String, lineId: String?) async throws -> ResolvedPlayback {
        let candidates = try await huyaCandidates(roomId: roomId)
        // 旧版线路 id 是裸 CDN 名，容忍它（取该 CDN 的最优协议）。
        let selected = lineId == nil ? Self.huyaBest(candidates)
            : candidates.first { $0.id.lowercased() == lineId!.lowercased() }
                ?? Self.huyaBest(candidates.filter {
                    $0.id.lowercased().hasPrefix(lineId!.lowercased() + "|")
                })
        guard let selected else { throw APIError.unsupported("虎牙未找到可用播放地址") }
        var url = selected.url
        if selected.format == "flv", selected.id.lowercased().hasPrefix("tx") {
            url = url.replacingOccurrences(of: "&ctype=tars_mp", with: "&ctype=huya_webh5")
                     .replacingOccurrences(of: "&fs=bhct", with: "&fs=bgct")
            url = Self.enforceHttp(url)
        }
        guard let final = URL(string: url) else { throw APIError.badURL }
        return ResolvedPlayback(url: final, qualityId: nil, lineId: selected.id,
                                headers: ["User-Agent": Self.huyaDesktopUA, "Referer": "https://www.huya.com/"],
                                format: selected.format)
    }

    fileprivate static func huyaBest(_ candidates: [HuyaCandidate]) -> HuyaCandidate? {
        candidates.min { a, b in
            func rank(_ candidate: HuyaCandidate) -> (Int, Int) {
                let cdn = candidate.id.split(separator: "|").first.map(String.init) ?? candidate.id
                let cdnRank: Int
                switch cdn.lowercased() {
                case "al": cdnRank = 0
                case "hs": cdnRank = 1
                case "tx": cdnRank = 2
                default: cdnRank = 3
                }
                // HLS 优先（AVPlayer + 系统小窗），同协议再比 CDN。
                return (candidate.format == "hls" ? 0 : 1, cdnRank)
            }
            return rank(a) < rank(b)
        }
    }

    fileprivate static func huyaLineLabel(_ cdn: String) -> String {
        let upper = cdn.uppercased()
        if upper.hasPrefix("AL") { return "阿里 · \(upper)" }
        if upper.hasPrefix("TX") { return "腾讯 · \(upper)" }
        if upper.hasPrefix("HS") { return "虎牙 · \(upper)" }
        return "线路 · \(upper)"
    }

    fileprivate static func enforceHttp(_ url: String) -> String {
        url.hasPrefix("https://") ? "http://" + url.dropFirst(8) : url
    }

    /// generateWebAntiCode 原样移植。
    fileprivate static func huyaAntiCode(streamName: String, antiCode: String) throws -> String {
        let sanitized = antiCode.replacingOccurrences(of: "&amp;", with: "&")
        var params: [String: String] = [:]
        for kv in sanitized.split(separator: "&") {
            let parts = kv.split(separator: "=", maxSplits: 1)
            if parts.count == 2 { params[String(parts[0])] = String(parts[1]) }
        }
        guard let fm = params["fm"], let ctype = params["ctype"], let fs = params["fs"] else {
            throw APIError.unsupported("虎牙 antiCode 缺 fm/ctype/fs")
        }
        let fmDecoded = fm.removingPercentEncoding ?? fm
        guard let fmData = Data(base64Encoded: fmDecoded),
              let fmPlain = String(data: fmData, encoding: .utf8),
              let wsPrefix = fmPlain.split(separator: "_").first, !wsPrefix.isEmpty else {
            throw APIError.unsupported("虎牙 wsSecret 前缀解析失败")
        }
        let t13 = Int64(Date().timeIntervalSince1970 * 1000)
        let uid = 1_400_000_000_000 + Int64.random(in: 0..<10_000_000_000)
        let seqId = uid + t13
        let wsTime = String((t13 + 110_624) / 1000, radix: 16)
        let uuidSeed = (t13 % 10_000_000_000) * 1000 + Int64.random(in: 0..<1000)
        let initUuid = uuidSeed % 4_294_967_295
        let wsSecretHash = PlaybackCrypto.md5Hex("\(seqId)|\(ctype)|100")
        let wsSecret = PlaybackCrypto.md5Hex("\(wsPrefix)_\(uid)_\(streamName)_\(wsSecretHash)_\(wsTime)")
        let parts: [(String, String)] = [
            ("wsSecret", wsSecret), ("wsTime", wsTime), ("seqid", String(seqId)), ("ctype", ctype),
            ("ver", "1"), ("fs", fs), ("uuid", String(initUuid)), ("u", String(uid)), ("t", "100"),
            ("sv", "2403051612"), ("sdk_sid", String(t13)), ("codec", "264"),
        ]
        return parts.map { "\($0.0)=\($0.1)" }.joined(separator: "&")
    }
}

// MARK: - 斗鱼（DouyuStreamUrlResolverAndroid + DouyuJsSignerAndroid）

extension PlaybackService {
    fileprivate struct DouyuVariant { var name: String, rate: Int, bit: Int? }
    fileprivate struct DouyuInfo { var cdns: [String], variants: [DouyuVariant] }

    fileprivate static let douyuUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36 Edg/114.0.1823.43"
    fileprivate static let douyuWebVer = "Douyu_223061205"

    /// did 与登录 Cookie 用 DouyuService.swift 的 DouyuCookieStore（与扫码登录同一 did，
    /// 否则斗鱼按游客降画质，安卓规则）。
    fileprivate static var douyuDid: String { DouyuCookieStore.shared.did() }

    fileprivate func douyuHeaders(roomId: String, useLogin: Bool = true) -> [String: String] {
        ["Referer": "https://www.douyu.com/\(roomId)", "User-Agent": Self.douyuUA,
         "Cookie": useLogin ? DouyuCookieStore.shared.requestCookie()
                            : DouyuCookieStore.shared.guestCookie()]
    }

    fileprivate func douyuRoomDetail(roomId: String, useLogin: Bool = true) async throws -> (realRoomId: String, isLive: Bool) {
        let root = try await PlaybackHTTP.json("https://www.douyu.com/betard/\(roomId)",
                                               headers: douyuHeaders(roomId: roomId, useLogin: useLogin))
        let room = root.dict("room")
        let realRoomId = room.string("room_id").trimmingCharacters(in: .whitespaces)
        guard !realRoomId.isEmpty else { throw APIError.unsupported("斗鱼 room_id 无效") }
        // resolveDouyuLiveStatus：show_status=1 且非录播/循环才算直播。
        let showStatus = room["show_status"] as? NSNumber
        let videoLoop = (room["videoLoop"] as? NSNumber) ?? (room["video_loop"] as? NSNumber)
        let isLoop = (room["isLoop"] as? NSNumber) ?? (room["is_loop"] as? NSNumber)
        let isLive = showStatus?.intValue == 1 && (videoLoop?.intValue ?? 0) == 0 && (isLoop?.intValue ?? 0) == 0
        return (realRoomId, isLive)
    }

    /// homeH5Enc 脚本 + JavaScriptCore 跑 ub98484234。安卓靠 Rhino + cryptojs.min.js；
    /// iOS 不带 CryptoJS 资源，用原生 MD5 垫片顶替 CryptoJS.MD5（脚本若用其它 CryptoJS 接口会在此报错）。
    fileprivate func douyuSignParams(realRoomId: String, useLogin: Bool = true) async throws -> String {
        let root = try await PlaybackHTTP.json("https://www.douyu.com/swf_api/homeH5Enc?rids=\(realRoomId)",
                                               headers: douyuHeaders(roomId: realRoomId, useLogin: useLogin))
        guard root.int("error") == 0, let script = root.dict("data")["room\(realRoomId)"] as? String else {
            throw APIError.unsupported("斗鱼 homeH5Enc 失败: \(root.int("error"))")
        }
        let ts = Int64((Date().timeIntervalSince1970).rounded())
        guard let context = JSContext() else { throw APIError.unsupported("斗鱼签名 JSContext 创建失败") }
        var jsError: String?
        context.exceptionHandler = { _, exception in jsError = exception?.toString() }
        let md5Block: @convention(block) (String) -> String = { PlaybackCrypto.md5Hex($0) }
        context.setObject(md5Block, forKeyedSubscript: "__nativeMD5" as NSString)
        context.evaluateScript("var CryptoJS={MD5:function(s){return{toString:function(){return __nativeMD5(String(s));}};}};")
        context.evaluateScript(script)
        let result = context.objectForKeyedSubscript("ub98484234")?
            .call(withArguments: [realRoomId, Self.douyuDid, ts])?.toString()
        guard let result, !result.isEmpty, result != "undefined" else {
            throw APIError.unsupported("斗鱼签名失败\(jsError.map { ": \($0)" } ?? "")")
        }
        return result
    }

    fileprivate func douyuH5Play(realRoomId: String, payload: String, useLogin: Bool = true) async throws -> [String: Any] {
        var headers = douyuHeaders(roomId: realRoomId, useLogin: useLogin)
        headers["Content-Type"] = "application/x-www-form-urlencoded"
        let root = try await PlaybackHTTP.json("https://www.douyu.com/lapi/live/getH5Play/\(realRoomId)",
                                               method: "POST", body: payload, headers: headers)
        guard root.int("error") == 0 else {
            throw APIError.unsupported("斗鱼 getH5Play error \(root.int("error")): \(root.string("msg"))")
        }
        return root.dict("data")
    }

    /// 带登录态失败降游客重试（没登录时本就是游客，不重复试）。
    fileprivate func douyuPlayInfoWithGuestFallback(roomId: String) async throws -> DouyuInfo {
        do {
            return try await douyuPlayInfo(roomId: roomId, useLogin: true)
        } catch {
            guard DouyuCookieStore.shared.hasLogin() else { throw error }
            return try await douyuPlayInfo(roomId: roomId, useLogin: false)
        }
    }

    fileprivate func douyuPlayInfo(roomId: String, useLogin: Bool = true) async throws -> DouyuInfo {
        let (realRoomId, isLive) = try await douyuRoomDetail(roomId: roomId, useLogin: useLogin)
        guard isLive else { throw APIError.unsupported("主播未开播") }
        let sign = try await douyuSignParams(realRoomId: realRoomId, useLogin: useLogin)
        let data = try await douyuH5Play(realRoomId: realRoomId,
            payload: "\(sign)&cdn=&rate=-1&ver=\(Self.douyuWebVer)&iar=1&ive=1&hevc=0&fa=0",
            useLogin: useLogin)
        var cdns = data.array("cdnsWithName").map { $0.string("cdn").trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
            .sorted { a, b in (a.hasPrefix("scdn") ? 1 : 0, a) < (b.hasPrefix("scdn") ? 1 : 0, b) }
        if cdns.isEmpty { cdns = ["ws-h5"] }
        let variants = data.array("multirates").compactMap { raw -> DouyuVariant? in
            let name = raw.string("name").trimmingCharacters(in: .whitespaces)
            guard !name.isEmpty, let rate = raw["rate"] as? NSNumber else { return nil }
            return DouyuVariant(name: name, rate: rate.intValue, bit: (raw["bit"] as? NSNumber)?.intValue)
        }
        return DouyuInfo(cdns: cdns, variants: variants)
    }

    fileprivate func douyuResolveWithGuestFallback(roomId: String, qualityId: String?, lineId: String?) async throws -> ResolvedPlayback {
        do {
            return try await douyuResolve(roomId: roomId, qualityId: qualityId, lineId: lineId, useLogin: true)
        } catch {
            guard DouyuCookieStore.shared.hasLogin() else { throw error }
            return try await douyuResolve(roomId: roomId, qualityId: qualityId, lineId: lineId, useLogin: false)
        }
    }

    fileprivate func douyuResolve(roomId: String, qualityId: String?, lineId: String?, useLogin: Bool = true) async throws -> ResolvedPlayback {
        let info = try await douyuPlayInfo(roomId: roomId, useLogin: useLogin)
        guard let defaultLine = info.cdns.first else { throw APIError.unsupported("斗鱼未找到可用线路") }
        let actualLine = lineId ?? defaultLine
        guard let canonicalLine = info.cdns.first(where: { $0.lowercased() == actualLine.lowercased() }) else {
            throw APIError.unsupported("当前直播不提供所选线路")
        }
        guard let actualQuality = qualityId ?? Self.douyuDefaultQualityId(info) else {
            throw APIError.unsupported("斗鱼未找到可用画质")
        }
        let canonical = info.variants.first {
            String($0.rate).lowercased() == actualQuality.lowercased() || $0.name.lowercased() == actualQuality.lowercased()
        }
        if canonical == nil, qualityId != nil { throw APIError.unsupported("当前直播不提供所选画质") }
        guard let rate = canonical?.rate ?? Int(actualQuality),
              info.variants.contains(where: { $0.rate == rate }) else {
            throw APIError.unsupported("当前直播不提供所选画质")
        }
        // 取流要再签一次（安卓 resolve 内部同样重新走 betard+签名）。
        let (realRoomId, isLive) = try await douyuRoomDetail(roomId: roomId, useLogin: useLogin)
        guard isLive else { throw APIError.unsupported("主播未开播") }
        let sign = try await douyuSignParams(realRoomId: realRoomId, useLogin: useLogin)
        let data = try await douyuH5Play(realRoomId: realRoomId,
                                         payload: "\(sign)&cdn=\(canonicalLine)&rate=\(rate)&ver=\(Self.douyuWebVer)&iar=1&ive=1&hevc=0&fa=0",
                                         useLogin: useLogin)
        let rtmpUrl = data.string("rtmp_url")
        let rtmpLive = data.string("rtmp_live")
            .replacingOccurrences(of: "&amp;", with: "&").replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">").replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&#39;", with: "'")
        guard !rtmpUrl.isEmpty, !rtmpLive.isEmpty, let url = URL(string: "\(rtmpUrl)/\(rtmpLive)") else {
            throw APIError.unsupported("斗鱼未拿到播放地址")
        }
        return ResolvedPlayback(url: url, qualityId: String(rate), lineId: canonicalLine,
                                headers: ["Referer": "https://www.douyu.com/\(realRoomId)", "User-Agent": Self.douyuUA],
                                format: "flv")
    }

    fileprivate static func douyuLineLabel(_ cdn: String) -> String {
        let lower = cdn.lowercased()
        if lower.hasPrefix("scdn") { return "备用 · \(cdn.uppercased())" }
        if lower.hasPrefix("ws") { return "网页 · \(cdn.uppercased())" }
        if lower.hasPrefix("tct") || lower.hasPrefix("tx") { return "腾讯 · \(cdn.uppercased())" }
        if lower.hasPrefix("ali") || lower.hasPrefix("al") { return "阿里 · \(cdn.uppercased())" }
        return "线路 · \(cdn.uppercased())"
    }

    fileprivate static func douyuDefaultQualityId(_ info: DouyuInfo) -> String? {
        (info.variants.first { $0.rate == 0 } ?? info.variants.max { $0.rate < $1.rate })
            .map { String($0.rate) }
    }
}

// MARK: - 快手（房间页 playUrls，KuaishouService）

extension PlaybackService {
    /// 线路按协议分（HLS/FLV），画质为该协议下各 representation，
    /// h264 优先、level 高到低；同画质 id 只留第一条（即 h264 那条）。
    fileprivate static func kuaishouLineId(_ candidate: KuaishouService.PlayCandidate) -> String {
        candidate.format.isEmpty ? "default" : candidate.format
    }

    fileprivate static func kuaishouLines(_ candidates: [KuaishouService.PlayCandidate]) -> [PlaybackLine] {
        let order = ["hls", "flv", "default"]
        var grouped: [String: [KuaishouService.PlayCandidate]] = [:]
        for candidate in candidates { grouped[kuaishouLineId(candidate), default: []].append(candidate) }
        return order.compactMap { lineId in
            guard let group = grouped[lineId], !group.isEmpty else { return nil }
            let sorted = group.sorted { a, b in
                (a.isH264 ? 0 : 1, -a.level) < (b.isH264 ? 0 : 1, -b.level)
            }
            var seen = Set<String>()
            let qualities = sorted.filter { seen.insert($0.qualityId).inserted }
                .map { PlaybackQuality(id: $0.qualityId, label: $0.qualityLabel) }
            let label = lineId == "hls" ? "HLS" : lineId == "flv" ? "FLV" : "默认线路"
            return PlaybackLine(id: lineId, label: label, qualities: qualities)
        }
    }

    fileprivate func kuaishouResolve(authorId: String, qualityId: String?, lineId: String?) async throws -> ResolvedPlayback {
        let info = try await KuaishouService.shared.roomInfo(authorId: authorId)
        guard !info.candidates.isEmpty else {
            throw APIError.unsupported("快手未找到可用播放地址（可能未开播）")
        }
        let pool = lineId == nil ? info.candidates
            : info.candidates.filter { Self.kuaishouLineId($0).lowercased() == lineId!.lowercased() }
        guard !pool.isEmpty else { throw APIError.unsupported("当前直播不提供所选线路") }
        let selected: KuaishouService.PlayCandidate
        if let qualityId {
            let sorted = pool.sorted { a, b in (a.isH264 ? 0 : 1, -a.level) < (b.isH264 ? 0 : 1, -b.level) }
            guard let found = sorted.first(where: { $0.qualityId.lowercased() == qualityId.lowercased() })
            else { throw APIError.unsupported("当前线路不提供所选画质") }
            selected = found
        } else {
            guard let best = KuaishouService.bestCandidate(pool) else {
                throw APIError.unsupported("快手未找到可用播放地址")
            }
            selected = best
        }
        guard let url = URL(string: selected.url) else { throw APIError.badURL }
        return ResolvedPlayback(url: url, qualityId: selected.qualityId,
                                lineId: Self.kuaishouLineId(selected),
                                headers: await KuaishouService.shared.playbackHeaders(authorId: authorId),
                                format: selected.format)
    }
}

// MARK: - 抖音（DouyinWebApiAndroid.fetchRoomEnter + ABogus）

extension PlaybackService {
    fileprivate static let douyinUA = "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.5845.97 Safari/537.36 Core/1.116.567.400 QQBrowser/19.7.6764.400"
    // 安卓同款默认 ttwid（桌面端样本 Cookie）打底，网页登录 Cookie 覆盖同名。
    fileprivate static let douyinCookie = "ttwid=1%7C2iDIYVmjzMcpZ20fcaFde0VghXAA3NaNXE_SLR68IyE%7C1761045455%7Cab35197d5cfb21df6cbb2fa7ef1c9262206b062c315b9d04da746d0b37dfbc7d"

    fileprivate static var douyinRequestCookie: String {
        LoginService.mergeCookieHeader(base: douyinCookie,
                                       overlay: LoginService.shared.webCookieHeader(.douyin))
            ?? douyinCookie
    }

    fileprivate struct DouyinRoom { var roomId: String?, hls: [String: String], flv: [String: String] }

    fileprivate func douyinEnter(webRid: String) async throws -> DouyinRoom {
        let params: [(String, String)] = [
            ("aid", "6383"), ("app_name", "douyin_web"), ("live_id", "1"), ("device_platform", "web"),
            ("language", "zh-CN"), ("browser_language", "zh-CN"), ("browser_platform", "Win32"),
            ("browser_name", "Chrome"), ("browser_version", "116.0.0.0"), ("web_rid", webRid), ("msToken", ""),
        ]
        let query = params.map { "\(Self.queryEncode($0.0))=\(Self.queryEncode($0.1))" }.joined(separator: "&")
        let sign = ABogus.generate(query: query, userAgent: Self.douyinUA)
        let url = "https://live.douyin.com/webcast/room/web/enter/?\(query)&a_bogus=\(Self.queryEncode(sign))"
        let root = try await PlaybackHTTP.json(url, headers: [
            "User-Agent": Self.douyinUA, "Referer": "https://live.douyin.com/\(webRid)",
            "Accept-Encoding": "identity", "Cookie": Self.douyinRequestCookie,
        ])
        let room = root.dict("data").array("data").first ?? [:]
        let streamUrl = room.dict("stream_url")
        let parsed = DouyinRoom(roomId: room.string("id_str").isEmpty ? nil : room.string("id_str"),
                                hls: streamUrl.stringMap("hls_pull_url_map"),
                                flv: streamUrl.stringMap("flv_pull_url"))
        if let realId = parsed.roomId { DouyinRoomPrime.store(webRid: webRid, roomId: realId) }
        return parsed
    }

    fileprivate func douyinResolve(webRid: String, qualityId: String?, lineId: String?) async throws -> ResolvedPlayback {
        let room = try await douyinEnter(webRid: webRid)
        let defaultProtocol = room.hls.isEmpty ? "flv" : "hls"
        let actualProtocol = (lineId ?? defaultProtocol).lowercased()
        let map: [String: String]
        switch actualProtocol {
        case "hls": map = room.hls
        case "flv": map = room.flv
        default: throw APIError.unsupported("当前直播不提供所选线路")
        }
        guard !map.isEmpty else { throw APIError.unsupported("当前直播不提供所选线路") }
        func canonical(_ key: String) -> String? { map.keys.first { $0.lowercased() == key.lowercased() } }
        let actualQuality = qualityId ?? canonical("FULL_HD1") ?? canonical("ORIGIN")
            ?? map.keys.sorted { (Self.douyinQualityRank($0), $0) < (Self.douyinQualityRank($1), $1) }.first
        guard let actualQuality else { throw APIError.unsupported("未找到抖音播放地址") }
        guard let canonicalQuality = canonical(actualQuality) else {
            throw APIError.unsupported("当前线路不提供所选画质")
        }
        guard let url = URL(string: map[canonicalQuality] ?? "") else { throw APIError.badURL }
        return ResolvedPlayback(url: url, qualityId: canonicalQuality, lineId: actualProtocol, headers: [
            "User-Agent": Self.douyinUA, "Referer": "https://live.douyin.com/\(webRid)", "Cookie": Self.douyinRequestCookie,
        ], format: actualProtocol)
    }

    fileprivate static func douyinQualities(_ map: [String: String]) -> [PlaybackQuality] {
        map.keys.map { PlaybackQuality(id: $0, label: douyinQualityLabel($0)) }
            .sorted { (douyinQualityRank($0.id), $0.id) < (douyinQualityRank($1.id), $1.id) }
    }
    fileprivate static func douyinQualityRank(_ id: String) -> Int {
        switch id.uppercased() {
        case "ORIGIN": return 0
        case "FULL_HD1": return 1
        case "HD1": return 2
        case "SD1": return 3
        case "LD1": return 4
        default: return 9
        }
    }
    fileprivate static func douyinQualityLabel(_ id: String) -> String {
        switch id.uppercased() {
        case "ORIGIN": return "原画"
        case "FULL_HD1": return "超清"
        case "HD1": return "高清"
        case "SD1": return "标清"
        case "LD1": return "流畅"
        default: return "画质 · \(id.uppercased())"
        }
    }

    fileprivate static func queryEncode(_ string: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return string.addingPercentEncoding(withAllowedCharacters: allowed) ?? string
    }
}

// MARK: - a_bogus（ABogus.kt 原样移植：RC4 + SM3 + 自定义 base64 表）

enum ABogus {
    static func generate(query: String, userAgent: String) -> String {
        let windowEnv = "1920|1080|1920|1040|0|30|0|0|1872|92|1920|1040|1857|92|1|24|Win32"
        let bb = rc4BbStr(query: query, userAgent: userAgent, windowEnv: windowEnv, suffix: "cus", arguments: [0, 1, 14])
        return resultEncrypt(randomStr() + bb, table: "s4") + "="
    }

    private static func rc4(_ plaintext: [UInt8], key: [UInt8]) -> [UInt8] {
        if key.isEmpty { return plaintext }
        var s = (0..<256).map { UInt8($0) }
        var j = 0
        for i in 0..<256 {
            j = (j + Int(s[i]) + Int(key[i % key.count])) & 0xFF
            s.swapAt(i, j)
        }
        var i = 0
        j = 0
        return plaintext.map { byte in
            i = (i + 1) & 0xFF
            j = (j + Int(s[i])) & 0xFF
            s.swapAt(i, j)
            return byte ^ s[(Int(s[i]) + Int(s[j])) & 0xFF]
        }
    }

    private static func resultEncrypt(_ bytes: [UInt8], table name: String) -> String {
        let tables = [
            "s0": "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=",
            "s1": "Dkdpgh4ZKsQB80/Mfvw36XI1R25+WUAlEi7NLboqYTOPuzmFjJnryx9HVGcaStCe=",
            "s2": "Dkdpgh4ZKsQB80/Mfvw36XI1R25-WUAlEi7NLboqYTOPuzmFjJnryx9HVGcaStCe=",
            "s3": "ckdp1h4ZKsUB80/Mfvw36XIgR25+WQAlEi7NLboqYTOPuzmFjJnryx9HVGDaStCe",
            "s4": "Dkdpgh2ZmsQB80/MfvV36XI1R45-WUAlEixNLwoqYTOPuzKFjJnry79HbGcaStCe",
        ]
        let table = Array((tables[name] ?? tables["s0"]!).utf8)
        let masks = [0xFC0000, 0x3F000, 0xFC0, 0x3F]
        let shifts = [18, 12, 6, 0]
        func longInt(_ round: Int) -> Int {
            let i = round * 3
            let b1 = i < bytes.count ? Int(bytes[i]) : 0
            let b2 = i + 1 < bytes.count ? Int(bytes[i + 1]) : 0
            let b3 = i + 2 < bytes.count ? Int(bytes[i + 2]) : 0
            return (b1 << 16) | (b2 << 8) | b3
        }
        let totalChars = Int(ceil(Double(bytes.count) / 3.0 * 4.0))
        var out: [UInt8] = []
        var round = 0
        var value = longInt(0)
        for i in 0..<totalChars {
            if i / 4 != round { round += 1; value = longInt(round) }
            let idx = i % 4
            out.append(table[((value & masks[idx]) >> shifts[idx]) & 0x3F])
        }
        return String(bytes: out, encoding: .utf8) ?? ""
    }

    private static func generRandom(_ randomNum: Int, _ option: [Int]) -> [UInt8] {
        let byte1 = randomNum & 255, byte2 = (randomNum >> 8) & 255
        return [UInt8((byte1 & 170) | (option[0] & 85)), UInt8((byte1 & 85) | (option[0] & 170)),
                UInt8((byte2 & 170) | (option[1] & 85)), UInt8((byte2 & 85) | (option[1] & 170))]
    }

    private static func randomStr() -> [UInt8] {
        generRandom(Int(0.123456789 * 10000), [3, 45])
            + generRandom(Int(0.987654321 * 10000), [1, 0])
            + generRandom(Int(0.555555555 * 10000), [1, 5])
    }

    private static func rc4BbStr(query: String, userAgent: String, windowEnv: String,
                                 suffix: String, arguments: [Int64]) -> [UInt8] {
        let startTime = Int64(Date().timeIntervalSince1970 * 1000)
        let urlList = SM3.sum(SM3.sum(Array((query + suffix).utf8)))
        let cus = SM3.sum(SM3.sum(Array(suffix.utf8)))
        let ua = SM3.sum(Array(resultEncrypt(rc4(Array(userAgent.utf8), key: [0, 1, 14]), table: "s3").utf8))
        var b = [Int64](repeating: 0, count: 80)
        b[8] = 3
        b[10] = startTime + 100
        b[16] = startTime
        b[18] = 44
        func split(_ num: Int64) -> [Int64] {
            [(num >> 24) & 255, (num >> 16) & 255, (num >> 8) & 255, num & 255]
        }
        let st = split(b[16]); b[20] = st[0]; b[21] = st[1]; b[22] = st[2]; b[23] = st[3]
        b[24] = (b[16] / 256 / 256 / 256 / 256) & 255
        b[25] = (b[16] / 256 / 256 / 256 / 256 / 256) & 255
        let a0 = split(arguments[0]); b[26] = a0[0]; b[27] = a0[1]; b[28] = a0[2]; b[29] = a0[3]
        b[30] = (arguments[1] / 256) & 255
        b[31] = (arguments[1] % 256) & 255
        let a1 = split(arguments[1]); b[32] = a1[0]; b[33] = a1[1]
        let a2 = split(arguments[2]); b[34] = a2[0]; b[35] = a2[1]; b[36] = a2[2]; b[37] = a2[3]
        b[38] = Int64(urlList[21]); b[39] = Int64(urlList[22])
        b[40] = Int64(cus[21]); b[41] = Int64(cus[22])
        b[42] = Int64(ua[23]); b[43] = Int64(ua[24])
        let et = split(b[10]); b[44] = et[0]; b[45] = et[1]; b[46] = et[2]; b[47] = et[3]
        b[48] = b[8]
        b[49] = (b[10] / 256 / 256 / 256 / 256) & 255
        b[50] = (b[10] / 256 / 256 / 256 / 256 / 256) & 255
        b[51] = 110624
        let pb = split(110624); b[52] = pb[0]; b[53] = pb[1]; b[54] = pb[2]; b[55] = pb[3]
        b[56] = 6383; b[57] = 6383 & 255; b[58] = (6383 >> 8) & 255
        b[59] = (6383 >> 16) & 255; b[60] = (6383 >> 24) & 255
        let env = windowEnv.utf8.map { Int64($0) }
        b[64] = Int64(env.count); b[65] = b[64] & 255; b[66] = (b[64] >> 8) & 255
        let checksumIndices = [18, 20, 26, 30, 38, 40, 42, 21, 27, 31, 35, 39, 41, 43, 22, 28, 32, 36,
                               23, 29, 33, 37, 44, 45, 59, 46, 47, 48, 49, 50, 24, 25, 52, 53, 54, 55,
                               57, 58, 59, 60, 65, 66, 70, 71]
        var checksum: Int64 = 0
        for i in checksumIndices { checksum ^= b[i] }
        b[72] = checksum
        let order = [18, 20, 52, 26, 30, 34, 58, 38, 40, 53, 42, 21, 27, 54, 55, 31, 35, 57, 39, 41,
                     43, 22, 28, 32, 60, 36, 23, 29, 33, 37, 44, 45, 59, 46, 47, 48, 49, 50, 24, 25,
                     65, 66, 70, 71]
        var bb = order.map { UInt8(b[$0] & 0xFF) }
        bb += env.map { UInt8($0 & 0xFF) }
        bb.append(UInt8(checksum & 0xFF))
        return rc4(bb, key: [121])
    }
}

enum SM3 {
    static func sum(_ data: [UInt8]) -> [UInt8] {
        var reg: [Int32] = [1937774191, 1226093241, 388252375, -628488704,
                            -1452330820, 372324522, -477237683, -1325724082]
        var chunk = data
        let bitLength = Int64(data.count) * 8
        chunk.append(0x80)
        while chunk.count % 64 != 56 { chunk.append(0) }
        for i in 0..<8 { chunk.append(UInt8((bitLength >> Int64((7 - i) * 8)) & 0xFF)) }
        var offset = 0
        while offset + 64 <= chunk.count {
            compress(&reg, Array(chunk[offset..<offset + 64]))
            offset += 64
        }
        var out: [UInt8] = []
        for c in reg {
            let u = UInt32(bitPattern: c)
            out += [UInt8((u >> 24) & 0xFF), UInt8((u >> 16) & 0xFF), UInt8((u >> 8) & 0xFF), UInt8(u & 0xFF)]
        }
        return out
    }

    private static func rotate(_ x: Int32, _ n: Int) -> Int32 {
        let r = UInt32(n & 31)
        let u = UInt32(bitPattern: x)
        return Int32(bitPattern: (u << r) | (u >> (32 - r)))
    }

    private static func compress(_ reg: inout [Int32], _ block: [UInt8]) {
        var w = [Int32](repeating: 0, count: 132)
        for t in 0..<16 {
            let i = t * 4
            w[t] = Int32(bitPattern: (UInt32(block[i]) << 24) | (UInt32(block[i + 1]) << 16)
                           | (UInt32(block[i + 2]) << 8) | UInt32(block[i + 3]))
        }
        for j in 16..<68 {
            var a = w[j - 16] ^ w[j - 9] ^ rotate(w[j - 3], 15)
            a = a ^ rotate(a, 15) ^ rotate(a, 23)
            w[j] = a ^ rotate(w[j - 13], 7) ^ w[j - 6]
        }
        for j in 0..<64 { w[j + 68] = w[j] ^ w[j + 4] }
        var (a, b, c, d, e, f, g, h) = (reg[0], reg[1], reg[2], reg[3], reg[4], reg[5], reg[6], reg[7])
        for j in 0..<64 {
            let tj: Int32 = j < 16 ? 0x79CC4519 : 0x7A879D8A
            let ss1 = rotate(rotate(a, 12) &+ e &+ rotate(tj, j), 7)
            let ss2 = ss1 ^ rotate(a, 12)
            let ff = j < 16 ? (a ^ b ^ c) : ((a & b) | (a & c) | (b & c))
            let gg = j < 16 ? (e ^ f ^ g) : ((e & f) | (~e & g))
            let tt1 = ff &+ d &+ ss2 &+ w[j + 68]
            let tt2 = gg &+ h &+ ss1 &+ w[j]
            d = c; c = rotate(b, 9); b = a; a = tt1
            h = g; g = rotate(f, 19); f = e; e = tt2 ^ rotate(tt2, 9) ^ rotate(tt2, 17)
        }
        reg = [reg[0] ^ a, reg[1] ^ b, reg[2] ^ c, reg[3] ^ d,
               reg[4] ^ e, reg[5] ^ f, reg[6] ^ g, reg[7] ^ h]
    }
}
