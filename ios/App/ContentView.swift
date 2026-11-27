import SwiftUI

private let accent = Color(red: 0.04, green: 0.52, blue: 0.82)

struct ContentView: View {
    @Environment(\.colorScheme) private var scheme
    @State private var code = Store.code
    @State private var codeDraft = ""
    @State private var draft = ""
    @State private var status = ""
    @State private var statusIsError = false
    @State private var sending = false
    @State private var scanning = false
    @State private var queue = Store.list("queue")
    @State private var recent = Store.list("recent")

    private var bg: Color { scheme == .dark ? Color(red: 0.12, green: 0.16, blue: 0.24) : Color(red: 0.96, green: 0.97, blue: 0.98) }
    private var card: Color { scheme == .dark ? Color(red: 0.16, green: 0.22, blue: 0.32) : .white }
    private var tint: Color { scheme == .dark ? Color(red: 0.31, green: 0.76, blue: 0.97) : accent }
    private var mute: Color { scheme == .dark ? Color(white: 0.7) : Color(white: 0.4) }

    var body: some View {
        ZStack {
            bg.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack(spacing: 10) {
                        Text("Send to ").font(.title2).bold() + Text("Megatron").font(.title2).bold().foregroundColor(tint)
                    }
                    pairingCard
                    sendCard
                    if !queue.isEmpty { queueCard }
                    if !recent.isEmpty { recentCard }
                    Text("Keep your pairing code private. Anyone who has it can send links to your TV. Do not post it or share screenshots of it. You can make a new code in the TV app's Settings.")
                        .font(.footnote).foregroundColor(mute)
                    Text("Megatron Send is part of Megatron, a fork of Tessel by Patrick (MIT). No account. Links go through the free ntfy.sh service.")
                        .font(.caption).foregroundColor(mute).multilineTextAlignment(.center)
                }
                .padding(16)
            }
        }
        .sheet(isPresented: $scanning) {
            ZStack(alignment: .bottom) {
                QRScanner { text in
                    scanning = false
                    if let c = Parse.code(text) { setCode(c) }
                    else { setStatus("That QR code is not a Megatron pairing code.", true) }
                }.ignoresSafeArea()
                Text("Scan the QR code in the TV: Settings, Cast from another device")
                    .font(.footnote).foregroundColor(.white).padding(10)
                    .background(Color.black.opacity(0.6)).cornerRadius(10).padding(.bottom, 30)
            }
        }
        .onAppear { reload() }
    }

    // MARK: pieces
    private var pairingCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("PAIRING").font(.caption).foregroundColor(mute)
            if !code.isEmpty {
                let shown = code.count > 4 ? String(code.prefix(2)) + String(repeating: "\u{2022}", count: code.count - 4) + String(code.suffix(2)) : code
                Text(shown).font(.system(.title3, design: .monospaced))
                pill("Scan a new QR code", filled: false) { scanning = true }
                pill("Forget this TV", filled: false) { Store.code = ""; code = ""; status = "" }
            } else {
                Text("On the TV open Settings, then Cast from another device, and scan the QR code. Or type the code shown there.")
                    .font(.footnote).foregroundColor(mute)
                pill("Scan the QR code", filled: true) { scanning = true }
                TextField("or type the code", text: $codeDraft)
                    .autocapitalization(.none).disableAutocorrection(true)
                    .padding(10).background(bg).cornerRadius(10)
                pill("Save code", filled: false) {
                    if let c = Parse.code(codeDraft) { setCode(c); codeDraft = "" }
                    else { setStatus("That does not look like a pairing code.", true) }
                }
            }
        }.cardStyle(card)
    }

    private var sendCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("LINK").font(.caption).foregroundColor(mute)
            TextField("https://... or paste a link", text: $draft)
                .autocapitalization(.none).disableAutocorrection(true).keyboardType(.URL)
                .padding(10).background(bg).cornerRadius(10)
            pill(sending ? "Sending..." : "Send to TV", filled: true) { send(draft) }
            pill("Add to queue", filled: false) { addToQueue(draft) }
            if !status.isEmpty {
                Text(status).font(.footnote).foregroundColor(statusIsError ? .red : mute)
            }
            Text("After sending, press Get URL from device on the TV to play it.").font(.caption).foregroundColor(mute)
        }.cardStyle(card)
    }

    private var queueCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("QUEUE").font(.caption).foregroundColor(mute)
            ForEach(Array(queue.enumerated()), id: \.offset) { i, u in
                VStack(alignment: .leading, spacing: 4) {
                    Text(u).font(.footnote).lineLimit(2)
                    HStack(spacing: 16) {
                        Button("Send") { send(u, queueIndex: i) }
                        Button("Remove") { removeQueue(i) }.foregroundColor(.red)
                    }.font(.footnote)
                }
            }
            Text("The TV picks up one link at a time, the newest one.").font(.caption).foregroundColor(mute)
        }.cardStyle(card)
    }

    private var recentCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("RECENTLY SENT").font(.caption).foregroundColor(mute)
                Spacer()
                Button("Clear") { Store.save("recent", []); recent = [] }.font(.caption)
            }
            ForEach(Array(recent.enumerated()), id: \.offset) { _, u in
                VStack(alignment: .leading, spacing: 4) {
                    Text(u).font(.footnote).lineLimit(2)
                    Button("Send again") { send(u) }.font(.footnote)
                }
            }
        }.cardStyle(card)
    }

    private func pill(_ title: String, filled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title).font(.body.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                .foregroundColor(filled ? (scheme == .dark ? Color(red: 0.12, green: 0.16, blue: 0.24) : .white) : tint)
                .background(filled ? tint : Color.clear)
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(tint, lineWidth: filled ? 0 : 1.5))
                .cornerRadius(22)
        }
    }

    // MARK: logic
    private func reload() { code = Store.code; queue = Store.list("queue"); recent = Store.list("recent") }
    private func setStatus(_ s: String, _ err: Bool) { status = s; statusIsError = err }
    private func setCode(_ c: String) { Store.code = c; code = c; setStatus("Paired with your TV.", false) }

    private func send(_ text: String, queueIndex: Int? = nil) {
        if sending { return }
        let u = Parse.url(text)
        sending = true; setStatus("Sending...", false)
        Sender.send(u) { err in
            sending = false
            if let err = err { setStatus(err, true); return }
            setStatus("Sent. Press Get URL from device on the TV.", false)
            if let i = queueIndex { removeQueue(i) } else { draft = "" }
            recent = Store.list("recent")
        }
    }
    private func addToQueue(_ text: String) {
        let u = Parse.url(text)
        guard !u.isEmpty else { setStatus("Paste a link first.", true); return }
        queue.append(u); Store.save("queue", queue); draft = ""
        setStatus("Added to the queue.", false)
    }
    private func removeQueue(_ i: Int) {
        guard i < queue.count else { return }
        queue.remove(at: i); Store.save("queue", queue)
    }
}

private extension View {
    func cardStyle(_ c: Color) -> some View {
        self.padding(14).frame(maxWidth: .infinity, alignment: .leading).background(c).cornerRadius(16)
    }
}
