"""YOLO object detection wrapper.

Loads the model once at import time so frames don't pay the load cost.
"""
from ultralytics import YOLO
import numpy as np

_model = YOLO("yolov8n.pt")  # swap for yolov8m.pt for higher accuracy

TARGET_CLASSES = {
    0: "person",
    2: "car",
    3: "motorcycle",
    5: "bus",
    7: "truck",
    15: "cat",
    16: "dog",
}


def detect_objects(frame: np.ndarray) -> list[dict]:
    results = _model.predict(source=frame, conf=0.4, iou=0.45, verbose=False)[0]

    detections = []
    for box in results.boxes:
        cls = int(box.cls)
        if cls not in TARGET_CLASSES:
            continue

        xywhn = box.xywhn[0].tolist()
        detections.append({
            "class": TARGET_CLASSES[cls],
            "confidence": float(box.conf),
            "box": xywhn,
            "center_x": xywhn[0],
            "center_y": xywhn[1],
        })

    return detections
