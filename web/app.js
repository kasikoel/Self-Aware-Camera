/* Self-Aware Camera — browser client.
 *
 * Captures camera frames + available sensors (motion, GPS) and posts them to
 * the backend. The backend's SensorPayload accepts every field as Optional,
 * so missing browser sensors (no LiDAR, no ISO) are fine.
 */

const els = {
  video: document.getElementById("video"),
  overlay: document.getElementById("overlay"),
  startBtn: document.getElementById("startBtn"),
  stopBtn: document.getElementById("stopBtn"),
  rate: document.getElementById("rate"),
  server: document.getElementById("server"),
  explain: document.getElementById("explainToggle"),
  sCamera: document.getElementById("s-camera"),
  sMotion: document.getElementById("s-motion"),
  sGps: document.getElementById("s-gps"),
  lastDetection: document.getElementById("lastDetection"),
  refreshEvents: document.getElementById("refreshEvents"),
  eventsBody: document.getElementById("eventsBody"),
};

const state = {
  stream: null,
  sendTimer: null,
  motion: { x: null, y: null, z: null },
  brightness: null,
  gps: { lat: null, lon: null, accuracy: null },
  gpsWatchId: null,
  lastBoxes: [],
};

function backendBase() {
  const override = els.server.value.trim();
  return override || window.location.origin;
}

/* ---------------- Camera ---------------- */

async function startCamera() {
  try {
    state.stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: { ideal: "environment" }, width: 1280, height: 720 },
      audio: false,
    });
    els.video.srcObject = state.stream;
    els.sCamera.textContent = "active";
  } catch (e) {
    els.sCamera.textContent = "denied — " + e.message;
    throw e;
  }
}

function stopCamera() {
  if (state.stream) {
    state.stream.getTracks().forEach(t => t.stop());
    state.stream = null;
  }
  els.sCamera.textContent = "idle";
}

function captureFrameJpegB64(quality = 0.6) {
  const v = els.video;
  if (!v.videoWidth) return null;
  const canvas = document.createElement("canvas");
  canvas.width = v.videoWidth;
  canvas.height = v.videoHeight;
  const ctx = canvas.getContext("2d");
  ctx.drawImage(v, 0, 0);

  // Estimate brightness from a downsampled snapshot
  try {
    const small = document.createElement("canvas");
    small.width = 64; small.height = 36;
    const sctx = small.getContext("2d");
    sctx.drawImage(v, 0, 0, 64, 36);
    const data = sctx.getImageData(0, 0, 64, 36).data;
    let sum = 0;
    for (let i = 0; i < data.length; i += 4) {
      sum += 0.2126 * data[i] + 0.7152 * data[i + 1] + 0.0722 * data[i + 2];
    }
    state.brightness = (sum / (data.length / 4)) / 255;
  } catch { /* CORS-tainted canvas — ignore */ }

  return canvas.toDataURL("image/jpeg", quality).split(",")[1];
}

/* ---------------- Motion ---------------- */

async function startMotion() {
  if (typeof DeviceMotionEvent === "undefined") {
    els.sMotion.textContent = "unsupported";
    return;
  }
  // iOS Safari requires explicit permission
  if (typeof DeviceMotionEvent.requestPermission === "function") {
    try {
      const r = await DeviceMotionEvent.requestPermission();
      if (r !== "granted") {
        els.sMotion.textContent = "denied";
        return;
      }
    } catch {
      els.sMotion.textContent = "denied";
      return;
    }
  }
  window.addEventListener("devicemotion", (e) => {
    const r = e.rotationRate;
    if (r) {
      // values are deg/s — convert to rad/s to match iOS CMMotion
      const toRad = Math.PI / 180;
      state.motion.x = (r.alpha || 0) * toRad;
      state.motion.y = (r.beta || 0) * toRad;
      state.motion.z = (r.gamma || 0) * toRad;
      els.sMotion.textContent =
        `x=${state.motion.x.toFixed(2)} y=${state.motion.y.toFixed(2)} z=${state.motion.z.toFixed(2)}`;
    }
  });
}

/* ---------------- GPS ---------------- */

function startGps() {
  if (!navigator.geolocation) {
    els.sGps.textContent = "unsupported";
    return;
  }
  state.gpsWatchId = navigator.geolocation.watchPosition(
    (pos) => {
      state.gps.lat = pos.coords.latitude;
      state.gps.lon = pos.coords.longitude;
      state.gps.accuracy = pos.coords.accuracy;
      els.sGps.textContent =
        `${state.gps.lat.toFixed(4)}, ${state.gps.lon.toFixed(4)} (±${state.gps.accuracy.toFixed(0)}m)`;
    },
    (err) => { els.sGps.textContent = "denied — " + err.message; },
    { enableHighAccuracy: true, maximumAge: 5000, timeout: 10000 }
  );
}

function stopGps() {
  if (state.gpsWatchId !== null) navigator.geolocation.clearWatch(state.gpsWatchId);
  state.gpsWatchId = null;
}

/* ---------------- Send loop ---------------- */

async function sendOnce() {
  const b64 = captureFrameJpegB64();
  if (!b64) return;

  const payload = {
    frame_b64: b64,
    timestamp: Date.now() / 1000,
    gps_lat: state.gps.lat,
    gps_lon: state.gps.lon,
    gps_accuracy: state.gps.accuracy,
    gyro_x: state.motion.x,
    gyro_y: state.motion.y,
    gyro_z: state.motion.z,
    iso: null,
    exposure_ms: null,
    brightness: state.brightness,
    lidar_depth_at_center: null,
    lidar_confidence: null,
    source: "web",
    explain: els.explain.checked,
  };

  try {
    const resp = await fetch(`${backendBase()}/frame`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    const data = await resp.json();
    els.lastDetection.textContent = JSON.stringify(data, null, 2);
    state.lastBoxes = data.detections || [];
    drawOverlay();
  } catch (e) {
    els.lastDetection.textContent = "Error: " + e.message;
  }
}

function startSending() {
  const ms = parseInt(els.rate.value, 10);
  if (state.sendTimer) clearInterval(state.sendTimer);
  state.sendTimer = setInterval(sendOnce, ms);
}

function stopSending() {
  if (state.sendTimer) clearInterval(state.sendTimer);
  state.sendTimer = null;
}

/* ---------------- Overlay ---------------- */

function drawOverlay() {
  const v = els.video;
  const c = els.overlay;
  if (!v.videoWidth) return;
  c.width = v.clientWidth;
  c.height = v.clientHeight;
  const ctx = c.getContext("2d");
  ctx.clearRect(0, 0, c.width, c.height);
  ctx.lineWidth = 2;
  ctx.font = "14px system-ui";
  for (const det of state.lastBoxes) {
    const [cx, cy, w, h] = det.box;
    const x = (cx - w / 2) * c.width;
    const y = (cy - h / 2) * c.height;
    const bw = w * c.width;
    const bh = h * c.height;
    const trusted = det.adjusted_confidence >= 0.7;
    ctx.strokeStyle = trusted ? "#4caf80" : "#ffb454";
    ctx.fillStyle = ctx.strokeStyle;
    ctx.strokeRect(x, y, bw, bh);
    const label = `${det.class} ${(det.adjusted_confidence * 100).toFixed(0)}%`;
    ctx.fillText(label, x + 4, y - 6);
  }
}

/* ---------------- Events table ---------------- */

async function refreshEvents() {
  try {
    const resp = await fetch(`${backendBase()}/events?limit=25`);
    const rows = await resp.json();
    els.eventsBody.innerHTML = rows.map(r => `
      <tr>
        <td>${new Date(r.timestamp * 1000).toLocaleTimeString()}</td>
        <td>${r.class}</td>
        <td>${(r.raw_confidence * 100).toFixed(0)}%</td>
        <td>${(r.adjusted_confidence * 100).toFixed(0)}%</td>
        <td>${r.source || "—"}</td>
        <td class="expl">${r.explanation ? escapeHtml(r.explanation) : "—"}</td>
      </tr>
    `).join("");
  } catch (e) {
    els.eventsBody.innerHTML = `<tr><td colspan="6">Error: ${e.message}</td></tr>`;
  }
}

function escapeHtml(s) {
  return s.replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;","\"":"&quot;","'":"&#39;"}[c]));
}

/* ---------------- Wiring ---------------- */

els.startBtn.addEventListener("click", async () => {
  await startCamera();
  await startMotion();
  startGps();
  startSending();
  els.startBtn.disabled = true;
  els.stopBtn.disabled = false;
});

els.stopBtn.addEventListener("click", () => {
  stopSending();
  stopCamera();
  stopGps();
  els.startBtn.disabled = false;
  els.stopBtn.disabled = true;
});

els.rate.addEventListener("change", () => {
  if (state.sendTimer) startSending();
});

els.refreshEvents.addEventListener("click", refreshEvents);

window.addEventListener("resize", drawOverlay);
