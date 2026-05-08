import Foundation
import UIKit

final class PayloadSender {

    func send(
        serverURL: String,
        image: UIImage,
        iso: Float,
        exposureMs: Float,
        gyroX: Double, gyroY: Double, gyroZ: Double,
        lat: Double, lon: Double, gpsAccuracy: Double,
        lidarDepth: Float, lidarConf: Float,
        completion: ((String) -> Void)? = nil
    ) {
        guard let url = URL(string: serverURL),
              let jpeg = image.jpegData(compressionQuality: 0.6) else {
            completion?("Bad URL or image")
            return
        }

        let payload: [String: Any] = [
            "frame_b64": jpeg.base64EncodedString(),
            "timestamp": Date().timeIntervalSince1970,
            "gps_lat": lat,
            "gps_lon": lon,
            "gps_accuracy": gpsAccuracy,
            "gyro_x": gyroX,
            "gyro_y": gyroY,
            "gyro_z": gyroZ,
            "iso": iso,
            "exposure_ms": exposureMs,
            "lidar_depth_at_center": lidarDepth,
            "lidar_confidence": lidarConf,
            "source": "ios",
            "explain": true,
        ]

        guard let body = try? JSONSerialization.data(withJSONObject: payload) else {
            completion?("Encode failed")
            return
        }

        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.httpBody = body
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.timeoutInterval = 10

        URLSession.shared.dataTask(with: req) { data, resp, err in
            if let err = err { completion?("Error: \(err.localizedDescription)"); return }
            if let http = resp as? HTTPURLResponse, http.statusCode != 200 {
                completion?("HTTP \(http.statusCode)"); return
            }
            if let data = data, let s = String(data: data, encoding: .utf8) {
                completion?(String(s.prefix(180)))
            } else {
                completion?("OK")
            }
        }.resume()
    }
}
