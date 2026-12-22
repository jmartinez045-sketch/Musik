package com.kronometro.musik.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

data class SensorUiState(
    val isSensorAvailable: Boolean = false,
    val isShakeEnabled: Boolean = false,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val gForce: Float = 1f,
    val shakeCount: Int = 0
)

/**
 * Gestiona el acelerómetro del dispositivo para detectar sacudidas (Shake-to-Skip)
 * y exponer lecturas en tiempo real a la interfaz.
 */
class ShakeDetector(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _state = MutableStateFlow(
        SensorUiState(isSensorAvailable = accelerometer != null)
    )
    val state: StateFlow<SensorUiState> = _state.asStateFlow()

    private var onShakeCallback: (() -> Unit)? = null
    private var lastShakeTimestampMs: Long = 0L
    private var isListening = false

    fun setOnShakeListener(listener: () -> Unit) {
        onShakeCallback = listener
    }

    fun setShakeEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(isShakeEnabled = enabled)
        if (enabled) startListening() else stopListening()
    }

    fun startListening() {
        if (isListening || accelerometer == null) return
        sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
        isListening = true
    }

    fun stopListening() {
        if (!isListening) return
        sensorManager?.unregisterListener(this)
        isListening = false
    }

    fun triggerManualShake() {
        _state.value = _state.value.copy(shakeCount = _state.value.shakeCount + 1)
        onShakeCallback?.invoke()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH

        val now = System.currentTimeMillis()
        var newShakeCount = _state.value.shakeCount
        if (_state.value.isShakeEnabled && gForce > SHAKE_THRESHOLD_G && now - lastShakeTimestampMs > SHAKE_COOLDOWN_MS) {
            lastShakeTimestampMs = now
            newShakeCount += 1
            onShakeCallback?.invoke()
        }

        _state.value = _state.value.copy(
            x = x,
            y = y,
            z = z,
            gForce = gForce,
            shakeCount = newShakeCount
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val SHAKE_THRESHOLD_G = 2.2f
        private const val SHAKE_COOLDOWN_MS = 1200L
    }
}
