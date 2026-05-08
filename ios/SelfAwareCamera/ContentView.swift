import SwiftUI

struct ContentView: View {
    @StateObject private var pipeline = Pipeline()

    var body: some View {
        VStack(spacing: 16) {
            Text("Self-Aware Camera")
                .font(.title2).bold()

            TextField("http://<your-mac-ip>:8000/frame", text: $pipeline.serverURL)
                .textFieldStyle(.roundedBorder)
                .autocapitalization(.none)
                .disableAutocorrection(true)

            HStack {
                Button(pipeline.running ? "Stop" : "Start") {
                    pipeline.toggle()
                }
                .buttonStyle(.borderedProminent)
                Spacer()
                Text(pipeline.statusText).font(.caption).foregroundColor(.secondary)
            }

            Text("LiDAR: \(String(format: "%.2f m (conf %.2f)", pipeline.lidarDepth, pipeline.lidarConf))")
                .font(.caption)
            Text("Gyro: x=\(pipeline.gyroX, specifier: "%.2f") y=\(pipeline.gyroY, specifier: "%.2f") z=\(pipeline.gyroZ, specifier: "%.2f")")
                .font(.caption)
            Text("ISO: \(pipeline.iso, specifier: "%.0f") · Exp: \(pipeline.exposureMs, specifier: "%.1f") ms")
                .font(.caption)

            Spacer()
        }
        .padding()
    }
}
