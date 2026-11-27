import Foundation

/// Pairing code storage and sending. Same code and ntfy.sh mailbox ("megatron-<code>") as the TV app and the send page.
enum Store {
    static let groupId = "group.app.megatron.send"

    /// The shared (app group) store when the app was signed with the group, otherwise the app's own store.
    static var defaults: UserDefaults {
        if FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: groupId) != nil,
           let d = UserDefaults(suiteName: groupId) { return d }
        return UserDefaults.standard
    }

    static var code: String {
        get { defaults.string(forKey: "code") ?? "" }
        set { defaults.set(newValue, forKey: "code") }
    }

    static func list(_ key: String) -> [String] { defaults.stringArray(forKey: key) ?? [] }
    static func save(_ key: String, _ items: [String]) { defaults.set(items, forKey: key) }

    static func remember(_ url: String) {
        var r = list("recent")
        r.removeAll { $0 == url }
        r.insert(url, at: 0)
        save("recent", Array(r.prefix(20)))
    }
}

enum Parse {
    /// Takes a QR link (".../#code"), a bare code, or messy text and returns the code, or nil.
    static func code(_ raw: String) -> String? {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if let i = s.lastIndex(of: "#") { s = String(s[s.index(after: i)...]) }
        s = s.trimmingCharacters(in: .whitespacesAndNewlines)
        let ok = s.count >= 6 && s.count <= 40 && s.allSatisfy { $0.isASCII && ($0.isLetter || $0.isNumber) }
        return ok ? s : nil
    }

    /// Pulls the first link out of shared text.
    static func url(_ text: String) -> String {
        if let r = text.range(of: "(https?|rtsp|rtmp)://\\S+", options: .regularExpression) {
            return String(text[r])
        }
        return text.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

enum Sender {
    /// Sends one link to the TV mailbox. Completion runs on the main thread. nil error means sent.
    static func send(_ url: String, completion: @escaping (String?) -> Void) {
        let code = Store.code
        guard !code.isEmpty else { completion("Pair with your TV first."); return }
        let u = url.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !u.isEmpty else { completion("Paste a link first."); return }
        guard let endpoint = URL(string: "https://ntfy.sh/megatron-" + code) else { completion("Bad code."); return }
        var req = URLRequest(url: endpoint, timeoutInterval: 10)
        req.httpMethod = "POST"
        req.setValue("Megatron URL", forHTTPHeaderField: "Title")
        req.httpBody = u.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, resp, err in
            DispatchQueue.main.async {
                if let err = err { completion(err.localizedDescription); return }
                if let h = resp as? HTTPURLResponse, !(200...299).contains(h.statusCode) {
                    completion("HTTP \(h.statusCode)"); return
                }
                Store.remember(u)
                completion(nil)
            }
        }.resume()
    }
}
