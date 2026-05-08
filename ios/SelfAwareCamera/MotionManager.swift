import CoreMotion

final class MotionManager {
    private let manager = CMMotionManager()
    var gyroX: Double = 0
    var gyroY: Double = 0
    var gyroZ: Double = 0

    func start() {
        guard manager.isGyroAvailable else { return }
        manager.gyroUpdateInterval = 1.0 / 30.0
        manager.startGyroUpdates(to: .main) { [weak self] data, _ in
            guard let self = self, let data = data else { return }
            self.gyroX = data.rotationRate.x
            self.gyroY = data.rotationRate.y
            self.gyroZ = data.rotationRate.z
        }
    }

    func stop() {
        manager.stopGyroUpdates()
    }
}
