"""Sensor fusion: each sensor reading applies a multiplier to YOLO confidence.

All penalty/bonus functions return a multiplier between 0 and ~1.15. They are
designed to gracefully degrade — if a sensor is missing (None), the multiplier
is neutral (1.0) or only mildly penalised so detections from clients without
that sensor (e.g. a browser without LiDAR) still produce useful results.
"""
import math
from typing import Optional

from explainer import explain


def iso_penalty(iso: Optional[float]) -> float:
    """High ISO = noisy image = lower trust."""
    if iso is None:
        return 1.0  # unknown — be neutral, not punitive
    if iso <= 400:
        return 1.0
    if iso <= 800:
        return 0.85
    if iso <= 1600:
        return 0.70
    if iso <= 3200:
        return 0.55
    return 0.35


def motion_penalty(gx: Optional[float], gy: Optional[float], gz: Optional[float]) -> float:
    """Camera shake reduces trust."""
    if gx is None and gy is None and gz is None:
        return 1.0
    magnitude = math.sqrt((gx or 0) ** 2 + (gy or 0) ** 2 + (gz or 0) ** 2)
    if magnitude < 0.05:
        return 1.0
    if magnitude < 0.20:
        return 0.90
    if magnitude < 0.50:
        return 0.75
    if magnitude < 1.00:
        return 0.55
    return 0.30


def lidar_bonus(depth: Optional[float], lidar_conf: Optional[float]) -> float:
    """LiDAR confirms a real 3D object. Neutral when unavailable."""
    if depth is None or lidar_conf is None:
        return 1.0
    if lidar_conf < 0.3:
        return 0.85
    if depth < 0.5:
        return 0.80
    if depth > 30:
        return 0.80
    return min(1.15, 1.0 + (lidar_conf * 0.15))


def exposure_penalty(exposure_ms: Optional[float]) -> float:
    if exposure_ms is None:
        return 1.0
    if 4 <= exposure_ms <= 33:
        return 1.0
    if exposure_ms > 100:
        return 0.65
    return 0.85


def fuse(detections: list[dict], payload, explain_enabled: bool = True) -> list[dict]:
    """Merge raw YOLO detections with sensor data, return enriched events."""
    events = []
    for det in detections:
        raw_conf = det["confidence"]

        p_iso = iso_penalty(payload.iso)
        p_motion = motion_penalty(payload.gyro_x, payload.gyro_y, payload.gyro_z)
        p_exposure = exposure_penalty(payload.exposure_ms)
        b_lidar = lidar_bonus(payload.lidar_depth_at_center, payload.lidar_confidence)

        multiplier = p_iso * p_motion * p_exposure * b_lidar
        adjusted = min(1.0, raw_conf * multiplier)

        gyro_mag = math.sqrt(
            (payload.gyro_x or 0) ** 2
            + (payload.gyro_y or 0) ** 2
            + (payload.gyro_z or 0) ** 2
        )

        event = {
            "class": det["class"],
            "raw_confidence": round(raw_conf, 4),
            "adjusted_confidence": round(adjusted, 4),
            "box": det["box"],
            "timestamp": payload.timestamp,
            "gps_lat": payload.gps_lat,
            "gps_lon": payload.gps_lon,
            "iso": payload.iso,
            "exposure_ms": payload.exposure_ms,
            "gyro_magnitude": round(gyro_mag, 4),
            "lidar_depth_m": payload.lidar_depth_at_center,
            "lidar_confidence": payload.lidar_confidence,
            "penalty_iso": round(p_iso, 3),
            "penalty_motion": round(p_motion, 3),
            "penalty_exposure": round(p_exposure, 3),
            "bonus_lidar": round(b_lidar, 3),
            "source": payload.source or "unknown",
        }

        event["explanation"] = explain(event) if explain_enabled else None
        events.append(event)

    return events
