"""FastAPI server for the self-aware camera system.

Endpoints:
  POST /frame    — receive sensor payload, run detection + fusion, log event
  GET  /events   — recent event log
  GET  /health   — server status
  GET  /         — serves the web app at web/index.html
"""
import base64
import io
import logging
import pathlib
from typing import Optional

import numpy as np
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles
from fastapi.responses import FileResponse
from PIL import Image
from pydantic import BaseModel

from detector import detect_objects
from fusion import fuse
from logger import log_event, recent_events

logging.basicConfig(level=logging.INFO)
log = logging.getLogger("self-aware-camera")

ROOT = pathlib.Path(__file__).resolve().parent.parent
WEB_DIR = ROOT / "web"

app = FastAPI(title="Self-Aware Camera Backend")

# CORS — allow the web app and any local dev tool to call the API.
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)


class SensorPayload(BaseModel):
    frame_b64: str
    timestamp: float

    gps_lat: Optional[float] = None
    gps_lon: Optional[float] = None
    gps_accuracy: Optional[float] = None

    gyro_x: Optional[float] = None
    gyro_y: Optional[float] = None
    gyro_z: Optional[float] = None

    iso: Optional[float] = None
    exposure_ms: Optional[float] = None
    brightness: Optional[float] = None

    lidar_depth_at_center: Optional[float] = None
    lidar_confidence: Optional[float] = None

    source: Optional[str] = None  # "web", "android", "ios", "mock"
    explain: Optional[bool] = True


@app.get("/health")
def health():
    return {"status": "ok"}


@app.post("/frame")
async def receive_frame(payload: SensorPayload):
    try:
        # data: URLs sometimes show up — strip the prefix if present
        b64 = payload.frame_b64
        if "," in b64 and b64.startswith("data:"):
            b64 = b64.split(",", 1)[1]
        img_bytes = base64.b64decode(b64)
        img = Image.open(io.BytesIO(img_bytes)).convert("RGB")
        frame = np.array(img)
    except Exception as e:
        raise HTTPException(status_code=400, detail=f"Bad image: {e}")

    detections = detect_objects(frame)
    events = fuse(detections, payload, explain_enabled=bool(payload.explain))

    for event in events:
        log_event(event)

    return {
        "events": len(events),
        "detections": [
            {
                "class": e["class"],
                "raw_confidence": e["raw_confidence"],
                "adjusted_confidence": e["adjusted_confidence"],
                "box": e["box"],
                "explanation": e.get("explanation"),
            }
            for e in events
        ],
    }


@app.get("/events")
def get_events(limit: int = 50, min_confidence: float = 0.0):
    return recent_events(limit=limit, min_confidence=min_confidence)


# Serve the web app — defined LAST so API routes take precedence.
if WEB_DIR.exists():
    @app.get("/")
    def index():
        return FileResponse(WEB_DIR / "index.html")

    app.mount("/web", StaticFiles(directory=str(WEB_DIR)), name="web")


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8000)
