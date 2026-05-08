# Self-Aware Camera

A multi-platform implementation of the [Self-Aware Cameras](self_aware_cameras.pdf) design: a security camera system that fuses image data with motion, location, exposure, and (where available) LiDAR depth to score each detection's trustworthiness — and optionally explains itself in plain English.

```
┌──────────┐   POST /frame   ┌────────────────────────┐
│  Client  │ ──────────────► │   Python backend       │
│  (web /  │                 │   FastAPI + YOLOv8     │
│  android │                 │   + sensor fusion      │
│  / ios)  │ ◄────────────── │   + SQLite + Claude    │
└──────────┘   detections    └────────────────────────┘
```

## What's in this repo

| Folder | What it is |
|---|---|
| `backend/` | FastAPI + YOLO + SQLite. Receives sensor payloads, scores them, logs events. |
| `web/` | Browser app — uses `getUserMedia`, motion + GPS APIs. Served by the backend at `/`. |
| `android/` | Android Studio project (Kotlin, CameraX). |
| `ios/` | Swift sources to drop into Xcode when you get a Mac. |

## Quick start

### 1. Run the backend

```powershell
cd backend
.\run.ps1
```

First run installs deps and downloads the YOLOv8n weights (~6 MB). Server starts at `http://0.0.0.0:8000`.

To enable Claude-powered explanations, set the API key first:

```powershell
$env:ANTHROPIC_API_KEY = "sk-ant-..."
.\run.ps1
```

Without the key, the system runs fine — it just stores `null` in the `explanation` field.

### 2. Open the web app

Visit `http://localhost:8000/` (or `http://<your-LAN-ip>:8000/` from a phone on the same WiFi).

Click **Start camera**. The browser will ask for camera, motion, and location permission. Detections + explanations appear in the events table.

What the browser sends:
- camera frames
- gyroscope (rad/s)
- GPS lat/lon/accuracy
- estimated frame brightness
- *not* sent: ISO, exposure, LiDAR (browsers don't expose these)

The backend treats every sensor as optional, so missing data is fine — the trust score just stays neutral instead of getting a bonus.

### 3. Test without any camera

```powershell
cd backend
. .\venv\Scripts\Activate.ps1
python mock_client.py path\to\some.jpg
```

This sends a fake payload with all sensors populated.

### 4. Android

Open `android/` in Android Studio → Sync → Run on a device (camera in emulators is unreliable). Edit the server URL field in-app to point at your dev machine's LAN IP. See `android/README.md` for details.

### 5. iOS (later)

When you get a Mac, follow `ios/README.md`. The Swift sources are pre-fixed (PDF used invalid single-quoted strings, and the capture callback re-fetched the camera device every frame — both corrected).

## Endpoints

| Endpoint | Purpose |
|---|---|
| `GET /` | web app |
| `GET /health` | liveness check |
| `POST /frame` | accept a sensor payload, return detections |
| `GET /events?limit=50&min_confidence=0.0` | recent log entries |

## Tuning

All the multipliers live in `backend/fusion.py`:

| Knob | What to do |
|---|---|
| Too many false alarms at night | lower the ISO thresholds in `iso_penalty` |
| Missing detections in wind | raise `motion_penalty` thresholds |
| LiDAR giving wrong scores | lower the `lidar_bonus` cap below 1.15 |
| Alerts on distant objects | tighten the `depth > 30` cutoff in `lidar_bonus` |

## Fixes applied vs the PDF

- Anthropic model corrected: `claude-opus-4-6` → `claude-opus-4-7`
- Explainer fails open: missing API key or network error returns `None`, never crashes the request
- DB schema includes `explanation` and `source` columns from the start (no migrations)
- CORS enabled so the web app and any LAN client can hit the API
- Swift sources use double-quoted strings (single quotes are invalid Swift)
- Swift `CameraManager` holds the capture device as a property instead of re-fetching it per frame
- Frame send rate throttled to ~1 fps on iOS and Android (not the full capture rate)
- Fusion penalties for missing sensors are neutral (1.0) instead of mildly punitive — so browser clients (no ISO, no LiDAR) aren't unfairly downscored

## Privacy / network notes

- Everything runs on your LAN by default. No cloud component except the optional Claude call for explanations.
- HTTP (not HTTPS) on the local network — fine for development. For anything beyond that, put the backend behind a TLS reverse proxy (Caddy, nginx) and remove `cleartextTrafficPermitted="true"` from the Android manifest's network security config.
- `events.db` lives in `backend/`. It's not in `.gitignore` yet — add it if you start collecting real footage.
