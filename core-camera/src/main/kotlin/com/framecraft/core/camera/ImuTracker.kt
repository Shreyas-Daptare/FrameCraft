package com.framecraft.core.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Samples TYPE_GAME_ROTATION_VECTOR (magnetometer-free — zero indoor compass jumps)
 * on a dedicated HandlerThread into a timestamped ring buffer covering ~15 seconds.
 */
class ImuTracker(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    private val capacity = 1500 // ~15s at 100 Hz
    private val timestamps = LongArray(capacity)
    private val wBuf = FloatArray(capacity)
    private val xBuf = FloatArray(capacity)
    private val yBuf = FloatArray(capacity)
    private val zBuf = FloatArray(capacity)
    @Volatile private var writeIdx = 0
    @Volatile private var count = 0
    @Volatile private var _displayRotationDegrees: Int = 0
    val displayRotationDegrees: Int get() = _displayRotationDegrees
    @Volatile var latestOrientation: Quaternion = Quaternion.IDENTITY
        private set
    @Volatile var latestRollDegrees: Float = 0f
        private set
    private val _rollDegrees = MutableStateFlow(0f)
    val rollDegrees: StateFlow<Float> = _rollDegrees.asStateFlow()
    @Volatile var latestTimestampNanos: Long = 0L
        private set

    /** Updates active display rotation (0/90/180/270 deg) and immediately recomputes horizon roll. */
    fun setDisplayRotationDegrees(degrees: Int) {
        val norm = ((degrees % 360) + 360) % 360
        if (_displayRotationDegrees == norm) return
        _displayRotationDegrees = norm
        val roll = Quaternion.rollDegrees(latestOrientation, norm)
        latestRollDegrees = roll
        _rollDegrees.value = roll
    }

    val isSupported: Boolean get() = rotationSensor != null

    fun start() {
        if (rotationSensor == null || thread != null) return
        val t = HandlerThread("FrameCraftImu").apply { start() }
        val h = Handler(t.looper)
        thread = t
        handler = h
        sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME, h)
    }

    fun stop() {
        if (thread == null) return
        sensorManager.unregisterListener(this)
        thread?.quitSafely()
        thread = null
        handler = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val raw = FloatArray(4)
        SensorManager.getQuaternionFromVector(raw, event.values)
        val q = Quaternion(raw[0], raw[1], raw[2], raw[3]).normalized()
        val idx = writeIdx % capacity
        synchronized(this) {
            timestamps[idx] = event.timestamp
            wBuf[idx] = q.w
            xBuf[idx] = q.x
            yBuf[idx] = q.y
            zBuf[idx] = q.z
            writeIdx++
            if (count < capacity) count++
        }
        latestOrientation = q
        latestTimestampNanos = event.timestamp
        val roll = Quaternion.rollDegrees(q, _displayRotationDegrees)
        latestRollDegrees = roll
        if (abs(roll - _rollDegrees.value) >= 0.05f) {
            _rollDegrees.value = roll
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Returns interpolated orientation closest to [targetTimestampNanos] (elapsedRealtimeNanos). */
    fun orientationAt(targetTimestampNanos: Long): Quaternion = synchronized(this) {
        if (count == 0) return Quaternion.IDENTITY
        var bestBeforeIdx = -1
        var bestBeforeTs = Long.MIN_VALUE
        var bestAfterIdx = -1
        var bestAfterTs = Long.MAX_VALUE
        val start = if (count < capacity) 0 else writeIdx % capacity
        for (i in 0 until count) {
            val idx = (start + i) % capacity
            val ts = timestamps[idx]
            if (ts <= targetTimestampNanos && ts > bestBeforeTs) {
                bestBeforeTs = ts; bestBeforeIdx = idx
            }
            if (ts >= targetTimestampNanos && ts < bestAfterTs) {
                bestAfterTs = ts; bestAfterIdx = idx
            }
        }
        when {
            bestBeforeIdx >= 0 && bestAfterIdx >= 0 && bestBeforeTs != bestAfterTs -> {
                val frac = ((targetTimestampNanos - bestBeforeTs).toDouble() /
                    (bestAfterTs - bestBeforeTs).toDouble()).toFloat()
                Quaternion.slerp(
                    Quaternion(wBuf[bestBeforeIdx], xBuf[bestBeforeIdx], yBuf[bestBeforeIdx], zBuf[bestBeforeIdx]),
                    Quaternion(wBuf[bestAfterIdx], xBuf[bestAfterIdx], yBuf[bestAfterIdx], zBuf[bestAfterIdx]),
                    frac,
                )
            }
            bestBeforeIdx >= 0 -> Quaternion(wBuf[bestBeforeIdx], xBuf[bestBeforeIdx], yBuf[bestBeforeIdx], zBuf[bestBeforeIdx])
            bestAfterIdx >= 0 -> Quaternion(wBuf[bestAfterIdx], xBuf[bestAfterIdx], yBuf[bestAfterIdx], zBuf[bestAfterIdx])
            else -> latestOrientation
        }
    }

    fun isLevel(thresholdDeg: Float = 1.2f): Boolean = abs(latestRollDegrees) <= thresholdDeg
}
