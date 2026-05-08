package com.selfaware.camera

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SensorPayload(
    val jpegBytes: ByteArray,
    val timestamp: Double,
    val gpsLat: Double?,
    val gpsLon: Double?,
    val gpsAccuracy: Double?,
    val gyroX: Double,
    val gyroY: Double,
    val gyroZ: Double,
    val iso: Double?,
    val exposureMs: Double?,
)

class PayloadSender {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json".toMediaType()

    fun send(serverUrl: String, payload: SensorPayload): String {
        val json = JSONObject().apply {
            put("frame_b64", Base64.encodeToString(payload.jpegBytes, Base64.NO_WRAP))
            put("timestamp", payload.timestamp)
            putOpt("gps_lat", payload.gpsLat)
            putOpt("gps_lon", payload.gpsLon)
            putOpt("gps_accuracy", payload.gpsAccuracy)
            put("gyro_x", payload.gyroX)
            put("gyro_y", payload.gyroY)
            put("gyro_z", payload.gyroZ)
            putOpt("iso", payload.iso)
            putOpt("exposure_ms", payload.exposureMs)
            put("source", "android")
            put("explain", true)
        }

        val req = Request.Builder()
            .url(serverUrl)
            .post(json.toString().toRequestBody(jsonType))
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "HTTP ${resp.code}"
                else (resp.body?.string()?.take(180) ?: "OK")
            }
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
}
