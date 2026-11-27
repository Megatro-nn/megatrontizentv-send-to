import SwiftUI
import UIKit

/// Small on-device log so a problem can be sent to the developer. Never stores the pairing code or links.
enum AppLog {
    private static let key = "megatron_send_log"
    private static let maxLines = 300

    static func add(_ line: String) {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd HH:mm:ss"
        f.locale = Locale(identifier: "en_US_POSIX")
        var lines = UserDefaults.standard.stringArray(forKey: key) ?? []
        lines.append(f.string(from: Date()) + "  " + line.replacingOccurrences(of: "\n", with: " "))
        if lines.count > maxLines { lines.removeFirst(lines.count - maxLines) }
        UserDefaults.standard.set(lines, forKey: key)
    }

    static func text() -> String {
        let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "?"
        let dev = UIDevice.current
        let head = "Megatron Send log\nApp \(v), iOS \(dev.systemVersion), \(dev.model)\n\n"
        return head + (UserDefaults.standard.stringArray(forKey: key) ?? []).joined(separator: "\n")
    }
}

/// Plain iOS share sheet (works on iOS 14).
struct ShareSheet: UIViewControllerRepresentable {
    let text: String
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [text], applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}
