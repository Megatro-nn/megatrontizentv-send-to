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

    static var subdl: String {
        get { defaults.string(forKey: "subdl") ?? "" }
        set { defaults.set(newValue, forKey: "subdl") }
    }

    static var subsource: String {
        get { defaults.string(forKey: "subsource") ?? "" }
        set { defaults.set(newValue, forKey: "subsource") }
    }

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

    /// First and last characters only, so a saved key can be recognised but not read.
    static func maskKey(_ key: String) -> String {
        let s = key.trimmingCharacters(in: .whitespacesAndNewlines)
        guard s.count > 4 else { return s }
        return String(s.prefix(2)) + String(repeating: "\u{2022}", count: s.count - 4) + String(s.suffix(2))
    }

    /// What to say when the scanned code was not a pairing code. A key-page or
    /// project QR is a web address: it belongs in a browser, and the pairing he
    /// already has must not change.
    static func scanAdvice(_ raw: String) -> String {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        let lower = s.lowercased()
        let isLink = lower.hasPrefix("http://") || lower.hasPrefix("https://") || lower.hasPrefix("rtsp://") || lower.hasPrefix("rtmp://")
        guard isLink, let host = URL(string: s)?.host?.lowercased() else {
            return "That QR code is not a Megatron pairing code. Your TV pairing has not changed."
        }
        let page: String
        if host.hasSuffix("subdl.com") { page = "the SubDL key page" }
        else if host.hasSuffix("subsource.net") { page = "the SubSource key page" }
        else if host.hasSuffix("ko-fi.com") { page = "the Megatron Ko-fi page" }
        else if host.hasSuffix("github.com") { page = "the Megatron project page" }
        else { page = "" }
        if page.isEmpty {
            return "That QR code opens a web page, not a TV pairing code. Open it in your phone's browser. Your TV pairing has not changed."
        }
        return "That is \(page), a web page, not a TV pairing code. Open it in your phone's browser. Your TV pairing has not changed."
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

    /// The two subtitle keys, sent to the same mailbox the links use, as
    /// "megatron-keys {json}". The TV reads them from Settings, Subtitle
    /// downloads, Get keys from your phone.
    static func sendKeys(subdl: String, subsource: String, completion: @escaping (String?) -> Void) {
        let code = Store.code
        guard !code.isEmpty else { completion("Pair with your TV first."); return }
        let a = subdl.trimmingCharacters(in: .whitespacesAndNewlines)
        let b = subsource.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !a.isEmpty || !b.isEmpty else { completion("Type at least one key first."); return }
        guard let endpoint = URL(string: "https://ntfy.sh/megatron-" + code) else { completion("Bad code."); return }
        let body = "megatron-keys " + "{\"subdl\":\"" + escape(a) + "\",\"subsource\":\"" + escape(b) + "\"}"
        var req = URLRequest(url: endpoint, timeoutInterval: 10)
        req.httpMethod = "POST"
        req.setValue("Megatron keys", forHTTPHeaderField: "Title")
        req.httpBody = body.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, resp, err in
            DispatchQueue.main.async {
                if let err = err { completion(err.localizedDescription); return }
                if let h = resp as? HTTPURLResponse, !(200...299).contains(h.statusCode) {
                    completion("HTTP \(h.statusCode)"); return
                }
                if !a.isEmpty { Store.subdl = a }
                if !b.isEmpty { Store.subsource = b }
                completion(nil)
            }
        }.resume()
    }

    /// A key is a plain token, but it goes into JSON, so quote and backslash are escaped.
    private static func escape(_ s: String) -> String {
        s.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "\"", with: "\\\"")
    }
}
