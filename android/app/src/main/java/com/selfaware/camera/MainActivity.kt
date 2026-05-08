package com.selfaware.camera

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Bundle
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.selfaware.camera.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sensorManager: SensorManager
    private val sender = PayloadSender()

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val lastSendMs = AtomicLong(0L)
    private val sendIntervalMs = 1000L  // 1 fps

    @Volatile private var gyroX = 0.0
    @Volatile private var gyroY = 0.0
    @Volatile private var gyroZ = 0.0
    @Volatile private var location: Location? = null
    @Volatile private var running = false

    private val fusedLocation by lazy { LocationServices.getFusedLocationProviderClient(this) }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            location = result.lastLocation
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.CAMERA] == true) {
            startPipeline()
        } else {
            binding.statusText.text = "Camera permission denied"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        binding.serverEdit.setText(getString(R.string.default_server))

        binding.startBtn.setOnClickListener {
            permissionLauncher.launch(arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ))
        }
        binding.stopBtn.setOnClickListener { stopPipeline() }
    }

    private fun startPipeline() {
        if (running) return
        running = true
        binding.startBtn.isEnabled = false
        binding.stopBtn.isEnabled = true
        binding.statusText.text = "Starting..."

        sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        startLocation()
        startCamera()
    }

    private fun stopPipeline() {
        if (!running) return
        running = false
        binding.startBtn.isEnabled = true
        binding.stopBtn.isEnabled = false

        sensorManager.unregisterListener(this)
        fusedLocation.removeLocationUpdates(locationCallback)
        ProcessCameraProvider.getInstance(this).get().unbindAll()
        binding.statusText.text = "Stopped"
    }

    private fun startLocation() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L).build()
        fusedLocation.requestLocationUpdates(req, locationCallback, mainLooper)
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()

            val preview = Preview.Builder().build().apply {
                setSurfaceProvider(binding.previewView.surfaceProvider)
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(cameraExecutor, ::analyseFrame) }

            try {
                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis
                )
                binding.statusText.text = "Camera bound"
            } catch (e: Exception) {
                Log.e(TAG, "Camera bind failed", e)
                binding.statusText.text = "Camera error: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyseFrame(image: ImageProxy) {
        val now = System.currentTimeMillis()
        val last = lastSendMs.get()
        if (now - last < sendIntervalMs || !lastSendMs.compareAndSet(last, now)) {
            image.close()
            return
        }

        val jpeg = ImageUtils.imageProxyToJpeg(image, quality = 60)
        image.close()
        if (jpeg == null) return

        val server = binding.serverEdit.text.toString().ifBlank {
            getString(R.string.default_server)
        }

        val payload = SensorPayload(
            jpegBytes = jpeg,
            timestamp = now / 1000.0,
            gpsLat = location?.latitude,
            gpsLon = location?.longitude,
            gpsAccuracy = location?.accuracy?.toDouble(),
            gyroX = gyroX,
            gyroY = gyroY,
            gyroZ = gyroZ,
            // ISO / exposure require Camera2 capture-result callbacks; left null.
            iso = null,
            exposureMs = null,
        )

        lifecycleScope.launch(Dispatchers.IO) {
            val result = sender.send(server, payload)
            withContext(Dispatchers.Main) { binding.statusText.text = result }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            gyroX = event.values[0].toDouble()
            gyroY = event.values[1].toDouble()
            gyroZ = event.values[2].toDouble()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    companion object { const val TAG = "SelfAwareCamera" }
}
