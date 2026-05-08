"""Send a fake payload to the backend to exercise the pipeline without a phone."""
import base64
import json
import sys
import time
import urllib.request

SERVER = "http://localhost:8000/frame"


def main(image_path: str):
    with open(image_path, "rb") as f:
        b64 = base64.b64encode(f.read()).decode()

    payload = {
        "frame_b64": b64,
        "timestamp": time.time(),
        "gps_lat": 28.5383,
        "gps_lon": -81.3792,
        "gps_accuracy": 4.5,
        "gyro_x": 0.04,
        "gyro_y": 0.02,
        "gyro_z": 0.01,
        "iso": 200.0,
        "exposure_ms": 8.0,
        "brightness": 0.72,
        "lidar_depth_at_center": 3.2,
        "lidar_confidence": 0.91,
        "source": "mock",
        "explain": True,
    }

    req = urllib.request.Request(
        SERVER,
        data=json.dumps(payload).encode(),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req) as resp:
        print(json.dumps(json.loads(resp.read()), indent=2))


if __name__ == "__main__":
    image = sys.argv[1] if len(sys.argv) > 1 else "test_frame.jpg"
    main(image)
