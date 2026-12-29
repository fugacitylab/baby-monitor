package com.babymonitor.app.util

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val temperatureCelsius: Float,
    val batteryTempCelsius: Float,
    val isAmbientSensor: Boolean
)

class TelemetryProvider(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val ambientTempSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)
    @Volatile
    private var lastAmbientTemp: Float? = null

    fun start() {
        ambientTempSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun read(): DeviceTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val batteryTempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 260) ?: 260
        val batteryTempC = batteryTempTenths / 10f

        val ambient = lastAmbientTemp
        // When no dedicated ambient sensor exists, offset device internal battery warmth (~4.5°C) for a realistic room estimate
        val estimatedRoomC = ambient ?: (batteryTempC - 4.5f).coerceIn(10f, 40f)

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            temperatureCelsius = estimatedRoomC,
            batteryTempCelsius = batteryTempC,
            isAmbientSensor = ambient != null
        )
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_AMBIENT_TEMPERATURE && event.values.isNotEmpty()) {
            lastAmbientTemp = event.values[0]
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
