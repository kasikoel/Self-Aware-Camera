"""SQLite event logger.

Schema includes the explanation column from the start so we never need a
migration. init_db runs on import.
"""
import sqlite3
import json
import pathlib

DB_PATH = pathlib.Path(__file__).parent / "events.db"


def _conn():
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    with _conn() as conn:
        conn.execute("""
            CREATE TABLE IF NOT EXISTS events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp REAL,
                class TEXT,
                raw_confidence REAL,
                adjusted_confidence REAL,
                box TEXT,
                gps_lat REAL,
                gps_lon REAL,
                iso REAL,
                exposure_ms REAL,
                gyro_magnitude REAL,
                lidar_depth_m REAL,
                lidar_confidence REAL,
                penalty_iso REAL,
                penalty_motion REAL,
                penalty_exposure REAL,
                bonus_lidar REAL,
                source TEXT,
                explanation TEXT
            )
        """)
        conn.commit()


def log_event(event: dict):
    row = dict(event)
    row["box"] = json.dumps(row.get("box", []))
    with _conn() as conn:
        conn.execute("""
            INSERT INTO events
            (timestamp, class, raw_confidence, adjusted_confidence, box,
             gps_lat, gps_lon, iso, exposure_ms, gyro_magnitude,
             lidar_depth_m, lidar_confidence,
             penalty_iso, penalty_motion, penalty_exposure, bonus_lidar,
             source, explanation)
            VALUES
            (:timestamp, :class, :raw_confidence, :adjusted_confidence, :box,
             :gps_lat, :gps_lon, :iso, :exposure_ms, :gyro_magnitude,
             :lidar_depth_m, :lidar_confidence,
             :penalty_iso, :penalty_motion, :penalty_exposure, :bonus_lidar,
             :source, :explanation)
        """, row)
        conn.commit()


def recent_events(limit: int = 50, min_confidence: float = 0.0) -> list[dict]:
    with _conn() as conn:
        rows = conn.execute("""
            SELECT * FROM events
            WHERE adjusted_confidence >= ?
            ORDER BY timestamp DESC
            LIMIT ?
        """, (min_confidence, limit)).fetchall()
    return [dict(r) for r in rows]


init_db()
