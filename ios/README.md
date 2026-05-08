# iOS client (for when you have a Mac)

These are the source files you'll drop into an Xcode project. Building requires macOS + Xcode 15+ and an iPhone Pro (LiDAR-equipped) for the depth sensor. Without LiDAR the rest still works — depth fields just stay at 0.

## When you have a Mac

1. **Xcode → File → New → Project → iOS App**.
   - Interface: **SwiftUI**
   - Language: **Swift**
   - Bundle ID: `com.yourname.selfawarecamera`

2. Replace the auto-generated `ContentView.swift` and `<ProjectName>App.swift` files with the ones in this folder, and copy the rest in:
   - `SelfAwareCameraApp.swift`
   - `ContentView.swift`
   - `Pipeline.swift`
   - `CameraManager.swift`
   - `LiDARManager.swift`
   - `MotionManager.swift`
   - `LocationManager.swift`
   - `PayloadSender.swift`

3. Open `Info.plist.additions` and add the listed keys to your target's Info plist.

4. **Signing & Capabilities** → **+ Capability** → **ARKit**.

5. Update the server URL in the in-app text field once running, or change the default in `Pipeline.swift`.

## What the iOS build adds over web/Android

- **LiDAR depth + confidence** (Pro models) — biggest single accuracy gain
- **Real ISO and exposure** read directly from `AVCaptureDevice`
- All the same gyro + GPS as Android

## Fixes from the original PDF

- Swift requires double-quoted strings — the PDF used single quotes throughout
- The capture callback re-fetched a new device each frame (`AVCaptureDevice.default(for: .video)`); now the device is held as an instance property
- Added throttling so frames are sent at ~1 fps, not at the full 30 fps capture rate
