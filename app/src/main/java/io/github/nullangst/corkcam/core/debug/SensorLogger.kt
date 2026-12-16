package io.github.nullangst.corkcam.core.debug

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.PowerManager
import kotlin.math.sqrt

/**
 * While debug is on, keeps the last two seconds of gyroscope and accelerometer
 * readings so each capture can log how much the phone moved, plus thermal
 * status and battery state.
 */
class SensorLogger(private val context: Context) : SensorEventListener {

    private class Sample(val time: Long, val type: Int, val magnitude: Float)

    private val sensors = context.getSystemService(SensorManager::class.java)
    private val samples = ArrayDeque<Sample>()

    fun start() {
        if (!DebugLog.enabled) return
        for (type in listOf(Sensor.TYPE_GYROSCOPE, Sensor.TYPE_LINEAR_ACCELERATION)) {
            sensors.getDefaultSensor(type)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        val m = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
        synchronized(samples) {
            samples.addLast(Sample(e.timestamp, e.sensor.type, m))
            val cutoff = e.timestamp - 2_000_000_000L
            while (samples.isNotEmpty() && samples.first().time < cutoff) samples.removeFirst()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Logs motion around [sensorTimestamp] (the capture's SENSOR_TIMESTAMP clock), thermal and battery. */
    fun logCapture(label: String, sensorTimestamp: Long) {
        if (!DebugLog.enabled) return
        val window = synchronized(samples) {
            samples.filter { kotlin.math.abs(it.time - sensorTimestamp) < 300_000_000L }
        }
        val gyro = window.filter { it.type == Sensor.TYPE_GYROSCOPE }.maxOfOrNull { it.magnitude } ?: 0f
        val accel = window.filter { it.type == Sensor.TYPE_LINEAR_ACCELERATION }.maxOfOrNull { it.magnitude } ?: 0f
        val power = context.getSystemService(PowerManager::class.java)
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        val temp = (battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        DebugLog.log(
            "sensors",
            "$label: max gyro ${"%.3f".format(gyro)} rad/s, max accel ${"%.3f".format(accel)} m/s2 within 0.3 s; " +
                "thermal=${power.currentThermalStatus} battery=$level% ${temp}C",
        )
    }
}
