import ARKit

final class LiDARManager: NSObject, ARSessionDelegate {

    private let session = ARSession()
    var depthAtCenter: Float = 0
    var depthConfidence: Float = 0

    func start() {
        guard ARWorldTrackingConfiguration.supportsFrameSemantics(.sceneDepth) else {
            print("LiDAR not available on this device")
            return
        }
        let config = ARWorldTrackingConfiguration()
        config.frameSemantics = .sceneDepth
        session.delegate = self
        session.run(config)
    }

    func stop() {
        session.pause()
    }

    func session(_ session: ARSession, didUpdate frame: ARFrame) {
        guard let depth = frame.sceneDepth else { return }
        let depthMap = depth.depthMap
        let confMap = depth.confidenceMap

        let width = CVPixelBufferGetWidth(depthMap)
        let height = CVPixelBufferGetHeight(depthMap)
        let centerIndex = (height / 2) * width + (width / 2)

        CVPixelBufferLockBaseAddress(depthMap, .readOnly)
        if let base = CVPixelBufferGetBaseAddress(depthMap) {
            let ptr = base.assumingMemoryBound(to: Float32.self)
            depthAtCenter = ptr[centerIndex]
        }
        CVPixelBufferUnlockBaseAddress(depthMap, .readOnly)

        if let confMap = confMap {
            CVPixelBufferLockBaseAddress(confMap, .readOnly)
            if let base = CVPixelBufferGetBaseAddress(confMap) {
                let ptr = base.assumingMemoryBound(to: UInt8.self)
                depthConfidence = Float(ptr[centerIndex]) / 2.0
            }
            CVPixelBufferUnlockBaseAddress(confMap, .readOnly)
        }
    }
}
