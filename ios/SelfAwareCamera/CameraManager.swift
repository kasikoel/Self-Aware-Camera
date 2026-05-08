import AVFoundation
import UIKit

final class CameraManager: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {

    private let session = AVCaptureSession()
    private let videoOutput = AVCaptureVideoDataOutput()
    private var device: AVCaptureDevice?
    private let queue = DispatchQueue(label: "camera.queue")

    /// Throttle: only forward roughly one frame per second.
    private var lastEmit: TimeInterval = 0
    private let minInterval: TimeInterval = 1.0

    var onFrame: ((UIImage, Float, Float) -> Void)?

    func start() {
        session.beginConfiguration()
        session.sessionPreset = .hd1280x720

        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera,
                                                   for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: device) else {
            session.commitConfiguration()
            return
        }
        self.device = device
        if session.canAddInput(input) { session.addInput(input) }

        videoOutput.setSampleBufferDelegate(self, queue: queue)
        videoOutput.alwaysDiscardsLateVideoFrames = true
        if session.canAddOutput(videoOutput) { session.addOutput(videoOutput) }

        session.commitConfiguration()
        queue.async { [weak self] in self?.session.startRunning() }
    }

    func stop() {
        queue.async { [weak self] in self?.session.stopRunning() }
    }

    func captureOutput(_ output: AVCaptureOutput,
                       didOutput sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
        let now = CACurrentMediaTime()
        guard now - lastEmit >= minInterval else { return }
        lastEmit = now

        guard let imageBuffer = CMSampleBufferGetImageBuffer(sampleBuffer),
              let device = device else { return }

        let iso = device.iso
        let exposureMs = Float(CMTimeGetSeconds(device.exposureDuration) * 1000)

        let ciImage = CIImage(cvPixelBuffer: imageBuffer)
        let ctx = CIContext()
        guard let cgImage = ctx.createCGImage(ciImage, from: ciImage.extent) else { return }
        let image = UIImage(cgImage: cgImage, scale: 1, orientation: .right)

        DispatchQueue.main.async { [weak self] in
            self?.onFrame?(image, iso, exposureMs)
        }
    }
}
