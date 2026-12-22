import CryptoKit
import Foundation

/// 加密备份 + WebDAV：关注数据可加密后导出文件或上传到自己的 WebDAV。
/// 加密为 AES-GCM，密钥由密码经 HKDF-SHA256（随机盐）派生；
/// 信封 JSON 只含盐与密文，密码不对解不开、也没有找回办法。
enum BackupCrypto {
    static let kind = "dtv-encrypted-backup"

    static func encrypt(_ data: Data, password: String) throws -> Data {
        guard !password.isEmpty else { throw APIError.unsupported("先填加密密码") }
        let salt = SymmetricKey(size: .bits128).withUnsafeBytes { Data(Array($0)) }
        let key = deriveKey(password: password, salt: salt)
        let sealed = try AES.GCM.seal(data, using: key)
        guard let combined = sealed.combined else {
            throw APIError.unsupported("加密失败")
        }
        let envelope: [String: Any] = [
            "kind": kind, "version": 1,
            "salt": salt.base64EncodedString(),
            "ciphertext": combined.base64EncodedString(),
        ]
        return try JSONSerialization.data(withJSONObject: envelope)
    }

    static func isEncrypted(_ data: Data) -> Bool {
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        else { return false }
        return root.string("kind") == kind
    }

    static func decrypt(_ data: Data, password: String) throws -> Data {
        guard !password.isEmpty else { throw APIError.unsupported("这是加密备份，先填密码再导入") }
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              root.string("kind") == kind,
              let salt = Data(base64Encoded: root.string("salt")),
              let combined = Data(base64Encoded: root.string("ciphertext")) else {
            throw APIError.unsupported("加密备份文件看不懂")
        }
        do {
            let box = try AES.GCM.SealedBox(combined: combined)
            return try AES.GCM.open(box, using: deriveKey(password: password, salt: salt))
        } catch {
            throw APIError.unsupported("解密失败，密码可能不对")
        }
    }

    private static func deriveKey(password: String, salt: Data) -> SymmetricKey {
        HKDF<SHA256>.deriveKey(
            inputKeyMaterial: SymmetricKey(data: Data(password.utf8)),
            salt: salt,
            info: Data("dtv-backup".utf8),
            outputByteCount: 32)
    }
}

/// WebDAV 客户端：配置（地址/账号/密码）存 Keychain，只做测试连接、
/// 上传备份、下载备份三件事，文件名固定 dtv-sync.json / dtv-sync-encrypted.json。
struct WebDAVClient {
    var baseURL: String
    var username: String
    var password: String

    private static let keychainService = "com.dtvg.dtv.webdav"

    static func loadConfig() -> WebDAVClient {
        WebDAVClient(
            baseURL: KeychainStore.get(service: keychainService, account: "url") ?? "",
            username: KeychainStore.get(service: keychainService, account: "user") ?? "",
            password: KeychainStore.get(service: keychainService, account: "pass") ?? "")
    }

    func saveConfig() {
        KeychainStore.set(baseURL, service: Self.keychainService, account: "url")
        KeychainStore.set(username, service: Self.keychainService, account: "user")
        KeychainStore.set(password, service: Self.keychainService, account: "pass")
    }

    private func request(method: String, filename: String? = nil, body: Data? = nil) throws -> URLRequest {
        var base = baseURL.trimmingCharacters(in: .whitespaces)
        while base.hasSuffix("/") { base.removeLast() }
        guard base.hasPrefix("http"), let url = URL(string: filename.map { "\(base)/\($0)" } ?? base)
        else { throw APIError.unsupported("WebDAV 地址看不懂，填完整 https:// 地址") }
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.httpBody = body
        if !username.isEmpty {
            let auth = Data("\(username):\(password)".utf8).base64EncodedString()
            request.setValue("Basic \(auth)", forHTTPHeaderField: "Authorization")
        }
        if body != nil {
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        return request
    }

    func test() async throws {
        var request = try request(method: "PROPFIND")
        request.setValue("0", forHTTPHeaderField: "Depth")
        let (_, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, [200, 207].contains(http.statusCode) else {
            throw APIError.unsupported("WebDAV 连接失败（\((response as? HTTPURLResponse)?.statusCode ?? 0)），检查地址和账号密码")
        }
    }

    func upload(_ data: Data, filename: String) async throws {
        let request = try request(method: "PUT", filename: filename, body: data)
        let (_, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            throw APIError.unsupported("WebDAV 上传失败（\((response as? HTTPURLResponse)?.statusCode ?? 0)）")
        }
    }

    func download(filename: String) async throws -> Data {
        let request = try request(method: "GET", filename: filename)
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, http.statusCode == 200 else {
            throw APIError.unsupported("WebDAV 下载失败（\((response as? HTTPURLResponse)?.statusCode ?? 0)），可能还没上传过备份")
        }
        return data
    }
}
