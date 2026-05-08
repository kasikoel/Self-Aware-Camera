# Android client

## Open in Android Studio

1. **File → Open** and select the `android/` folder.
2. Wait for Gradle sync. Android Studio will download the Gradle wrapper, AGP, and dependencies.
3. Plug in an Android phone with USB debugging enabled, or use an emulator (camera support varies in emulators).
4. Edit the server URL in the in-app text field (default `http://192.168.1.100:8000/frame`) — replace with your dev machine's LAN IP. Phone and PC must be on the same WiFi.
5. Run.

## What gets sent

| Sensor | Status |
|---|---|
| Camera (rear, 1 fps) | yes |
| Gyroscope | yes |
| GPS | yes |
| ISO / Exposure | not sent (would need Camera2 capture-result callbacks) |
| LiDAR / Depth | not sent (most Android devices lack a depth sensor; Pixel ToF is exposed only via experimental APIs) |

The backend treats every sensor field as optional — missing sensors just mean a more conservative trust score, not a broken request.

## Files

- `MainActivity.kt` — wiring: permissions, CameraX, sensor + GPS listeners, send loop
- `PayloadSender.kt` — JSON build + OkHttp POST
- `ImageUtils.kt` — YUV → JPEG conversion + rotation
