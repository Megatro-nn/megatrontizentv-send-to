import SwiftUI
import AVFoundation

/// Camera view that reports the first QR code it sees. Pinch to zoom, plus a slider and +/- buttons.
struct QRScanner: UIViewControllerRepresentable {
    var onFound: (String) -> Void
    func makeUIViewController(context: Context) -> ScannerVC {
        let vc = ScannerVC(); vc.onFound = onFound; return vc
    }
    func updateUIViewController(_ vc: ScannerVC, context: Context) {}

    final class ScannerVC: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
        var onFound: ((String) -> Void)?
        private let session = AVCaptureSession()
        private var preview: AVCaptureVideoPreviewLayer?
        private var device: AVCaptureDevice?
        private var done = false
        private let slider = UISlider()
        private var pinchStart: CGFloat = 1
        private var maxZoom: CGFloat = 1
        private let defaultZoom: CGFloat = 1.5

        override func viewDidLoad() {
            super.viewDidLoad()
            view.backgroundColor = .black
            guard let dev = AVCaptureDevice.default(for: .video),
                  let input = try? AVCaptureDeviceInput(device: dev),
                  session.canAddInput(input) else { AppLog.add("scan: no camera"); return }
            device = dev
            session.addInput(input)
            let out = AVCaptureMetadataOutput()
            if session.canAddOutput(out) {
                session.addOutput(out)
                out.setMetadataObjectsDelegate(self, queue: .main)
                out.metadataObjectTypes = [.qr]
            }
            let p = AVCaptureVideoPreviewLayer(session: session)
            p.videoGravity = .resizeAspectFill
            view.layer.addSublayer(p)
            preview = p
            setupZoomControls()
        }

        private func setupZoomControls() {
            guard let dev = device else { return }
            maxZoom = max(1, min(dev.activeFormat.videoMaxZoomFactor, 10))
            slider.minimumValue = 1
            slider.maximumValue = Float(maxZoom)
            slider.addTarget(self, action: #selector(sliderChanged), for: .valueChanged)
            slider.translatesAutoresizingMaskIntoConstraints = false

            let minus = makeButton("\u{2212}", #selector(zoomOut))
            let plus = makeButton("+", #selector(zoomIn))
            let bar = UIStackView(arrangedSubviews: [minus, slider, plus])
            bar.axis = .horizontal
            bar.spacing = 12
            bar.alignment = .center
            bar.translatesAutoresizingMaskIntoConstraints = false
            bar.layer.backgroundColor = UIColor.black.withAlphaComponent(0.45).cgColor
            bar.isLayoutMarginsRelativeArrangement = true
            bar.layoutMargins = UIEdgeInsets(top: 10, left: 14, bottom: 10, right: 14)
            bar.layer.cornerRadius = 16
            view.addSubview(bar)
            NSLayoutConstraint.activate([
                bar.leadingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.leadingAnchor, constant: 16),
                bar.trailingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.trailingAnchor, constant: -16),
                bar.bottomAnchor.constraint(equalTo: view.safeAreaLayoutGuide.bottomAnchor, constant: -24)
            ])
            view.addGestureRecognizer(UIPinchGestureRecognizer(target: self, action: #selector(pinched(_:))))
            setZoom(min(defaultZoom, maxZoom))
        }

        private func makeButton(_ title: String, _ action: Selector) -> UIButton {
            let b = UIButton(type: .system)
            b.setTitle(title, for: .normal)
            b.titleLabel?.font = .systemFont(ofSize: 28, weight: .semibold)
            b.tintColor = .white
            b.widthAnchor.constraint(equalToConstant: 44).isActive = true
            b.heightAnchor.constraint(equalToConstant: 44).isActive = true
            b.addTarget(self, action: action, for: .touchUpInside)
            return b
        }

        private func setZoom(_ factor: CGFloat) {
            guard let dev = device else { return }
            let z = max(1, min(factor, maxZoom))
            do {
                try dev.lockForConfiguration()
                dev.videoZoomFactor = z
                dev.unlockForConfiguration()
                slider.value = Float(z)
            } catch { AppLog.add("scan: zoom error") }
        }

        @objc private func sliderChanged() { setZoom(CGFloat(slider.value)) }
        @objc private func zoomIn() { setZoom((device?.videoZoomFactor ?? 1) + max(0.5, maxZoom / 10)) }
        @objc private func zoomOut() { setZoom((device?.videoZoomFactor ?? 1) - max(0.5, maxZoom / 10)) }
        @objc private func pinched(_ g: UIPinchGestureRecognizer) {
            if g.state == .began { pinchStart = device?.videoZoomFactor ?? 1 }
            setZoom(pinchStart * g.scale)
        }

        override func viewDidLayoutSubviews() {
            super.viewDidLayoutSubviews()
            preview?.frame = view.bounds
        }
        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            DispatchQueue.global(qos: .userInitiated).async { [weak self] in self?.session.startRunning() }
        }
        override func viewWillDisappear(_ animated: Bool) {
            super.viewWillDisappear(animated)
            if session.isRunning { session.stopRunning() }
        }
        func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objects: [AVMetadataObject], from connection: AVCaptureConnection) {
            guard !done, let o = objects.first as? AVMetadataMachineReadableCodeObject,
                  let s = o.stringValue else { return }
            done = true
            onFound?(s)
        }
    }
}
