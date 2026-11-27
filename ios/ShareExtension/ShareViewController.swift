import UIKit

/// Share sheet entry: shows the link, sends it to the TV. If the app could not share its code
/// (no app group), asks for the code once here.
final class ShareViewController: UIViewController {
    private let card = UIView()
    private let linkLabel = UILabel()
    private let codeField = UITextField()
    private let sendButton = UIButton(type: .system)
    private let cancelButton = UIButton(type: .system)
    private let statusLabel = UILabel()
    private var link = ""

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.black.withAlphaComponent(0.4)
        card.backgroundColor = .systemBackground
        card.layer.cornerRadius = 16
        card.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(card)

        let title = UILabel(); title.text = "Send to Megatron"; title.font = .boldSystemFont(ofSize: 18)
        linkLabel.numberOfLines = 3; linkLabel.font = .systemFont(ofSize: 13); linkLabel.textColor = .secondaryLabel
        linkLabel.text = "Reading the link..."
        codeField.placeholder = "Pairing code (shown in the TV app)"
        codeField.borderStyle = .roundedRect; codeField.autocapitalizationType = .none; codeField.autocorrectionType = .no
        codeField.isHidden = !Store.code.isEmpty
        sendButton.setTitle("Send to TV", for: .normal); sendButton.titleLabel?.font = .boldSystemFont(ofSize: 17)
        sendButton.addTarget(self, action: #selector(sendTapped), for: .touchUpInside)
        cancelButton.setTitle("Cancel", for: .normal)
        cancelButton.addTarget(self, action: #selector(cancelTapped), for: .touchUpInside)
        statusLabel.font = .systemFont(ofSize: 13); statusLabel.numberOfLines = 2; statusLabel.textColor = .secondaryLabel

        let stack = UIStackView(arrangedSubviews: [title, linkLabel, codeField, statusLabel, sendButton, cancelButton])
        stack.axis = .vertical; stack.spacing = 10
        stack.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(stack)
        NSLayoutConstraint.activate([
            card.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            card.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 24),
            card.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -24),
            stack.topAnchor.constraint(equalTo: card.topAnchor, constant: 16),
            stack.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -12),
            stack.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 16),
            stack.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -16),
        ])
        loadLink()
    }

    private func loadLink() {
        let items = (extensionContext?.inputItems as? [NSExtensionItem]) ?? []
        let providers = items.flatMap { $0.attachments ?? [] }
        let urlType = "public.url", textType = "public.plain-text"
        if let p = providers.first(where: { $0.hasItemConformingToTypeIdentifier(urlType) }) {
            p.loadItem(forTypeIdentifier: urlType, options: nil) { [weak self] item, _ in
                var s = ""
                if let u = item as? URL { s = u.absoluteString } else if let t = item as? String { s = t }
                DispatchQueue.main.async { self?.setLink(s) }
            }
        } else if let p = providers.first(where: { $0.hasItemConformingToTypeIdentifier(textType) }) {
            p.loadItem(forTypeIdentifier: textType, options: nil) { [weak self] item, _ in
                DispatchQueue.main.async { self?.setLink((item as? String) ?? "") }
            }
        } else { setLink("") }
    }

    private func setLink(_ s: String) {
        link = Parse.url(s)
        linkLabel.text = link.isEmpty ? "No link found in what you shared." : link
        sendButton.isEnabled = !link.isEmpty
    }

    @objc private func sendTapped() {
        if Store.code.isEmpty {
            if let c = Parse.code(codeField.text ?? "") { Store.code = c }
            else { statusLabel.textColor = .systemRed; statusLabel.text = "Enter the pairing code first."; return }
        }
        sendButton.isEnabled = false; statusLabel.textColor = .secondaryLabel; statusLabel.text = "Sending..."
        Sender.send(link) { [weak self] err in
            guard let self = self else { return }
            if let err = err {
                self.statusLabel.textColor = .systemRed; self.statusLabel.text = err; self.sendButton.isEnabled = true
            } else {
                self.statusLabel.text = "Sent. Press Get URL from device on the TV."
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) {
                    self.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
                }
            }
        }
    }

    @objc private func cancelTapped() {
        extensionContext?.cancelRequest(withError: NSError(domain: "app.megatron.send", code: 0))
    }
}
