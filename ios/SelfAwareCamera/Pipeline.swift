import Foundation
import Combine

/// Owns the four sensor managers and the send loop. SwiftUI binds to its
/// @Published properties for live status display.
final class Pipeline: ObservableObject {

    @Published var serverURL: String = "http://192.168.1.100:8000/frame"
    @Published var running: Bool = false
    @Published var statusText: String = "Idle"

    @Published var lidarDepth: Float = 0
    @Published var lidarConf: Float = 0
    @Published var gyroX: Double = 0
    @Published var gyroY: Double = 0
    @Published var gyroZ: Double = 0
    @Published var iso: Float = 0
    @Published var exposureMs: Float = 0

    private let camera = CameraManager()
    private let lidar = LiDARManager()
    private let motion = MotionManager()
    private let location = LocationManager()
    private let sender = PayloadSender()

    func toggle() {
        running ? stop() : start()
    }

    private func start() {
        running = true
        statusText = "Starting…"
        location.start()
        motion.start()
        lidar.start()
        camera.onFrame = { [weak self] image, iso, exposureMs in
            guard let self = self else { return }
            self.iso = iso
            self.exposureMs = exposureMs
            self.gyroX = self.motion.gyroX
            self.gyroY = self.motion.gyroY
            self.gyroZ = self.motion.gyroZ
            self.lidarDepth = self.lidar.depthAtCenter
            self.lidarConf = self.lidar.depthConfidence

            self.sender.send(
                serverURL: self.serverURL,
                image: image,
                iso: iso,
                exposureMs: exposureMs,
                gyroX: self.motion.gyroX,
                gyroY: self.motion.gyroY,
                gyroZ: self.motion.gyroZ,
                lat: self.location.lat,
                lon: self.location.lon,
                gpsAccuracy: self.location.accuracy,
                lidarDepth: self.lidar.depthAtCenter,
                lidarConf: self.lidar.depthConfidence
            ) { result in
                DispatchQueue.main.async { self.statusText = result }
            }
        }
        camera.start()
    }

    private func stop() {
        running = false
        statusText = "Stopped"
        camera.stop()
        motion.stop()
        lidar.stop()
        location.stop()
    }
}
