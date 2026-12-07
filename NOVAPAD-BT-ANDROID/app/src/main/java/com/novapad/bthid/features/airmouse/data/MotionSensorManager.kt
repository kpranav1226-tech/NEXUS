package com.novapad.bthid.features.airmouse.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread

/**
 * Wraps Android SensorManager on a dedicated background HandlerThread so sensor events
 * and math never block the Jetpack Compose UI thread.
 */
class MotionSensorManager(context: Context) {

    interface Listener {
        fun onRotationQuaternion(q: Quaternion, timestampNs: Long, accuracy: Int)
        fun onGyroscope(wx: Float, wy: Float, wz: Float, timestampNs: Long, accuracy: Int)
        fun onGravityOrAccel(gx: Float, gy: Float, gz: Float, timestampNs: Long, accuracy: Int)
        fun onAccuracyUpdated(accuracy: Int)
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gameRotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var activeListener: Listener? = null
    private var isRegistered = false

    val availability: SensorAvailability = SensorAvailability(
        hasRotationVector = rotationSensor != null,
        hasGameRotationVector = gameRotationSensor != null,
        hasGyroscope = gyroSensor != null,
        hasGravity = gravitySensor != null,
        hasAccelerometer = accelSensor != null
    )

    private val sensorEventListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) return
            val listener = activeListener ?: return
            when (event.sensor.type) {
                Sensor.TYPE_GAME_ROTATION_VECTOR,
                Sensor.TYPE_ROTATION_VECTOR -> {
                    val quat = FloatArray(4)
                    SensorManager.getQuaternionFromVector(quat, event.values)
                    listener.onRotationQuaternion(
                        Quaternion(quat[0], quat[1], quat[2], quat[3]),
                        event.timestamp,
                        event.accuracy
                    )
                }
                Sensor.TYPE_GYROSCOPE -> {
                    if (event.values.size >= 3) {
                        listener.onGyroscope(
                            event.values[0],
                            event.values[1],
                            event.values[2],
                            event.timestamp,
                            event.accuracy
                        )
                    }
                }
                Sensor.TYPE_GRAVITY,
                Sensor.TYPE_ACCELEROMETER -> {
                    if (event.values.size >= 3) {
                        listener.onGravityOrAccel(
                            event.values[0],
                            event.values[1],
                            event.values[2],
                            event.timestamp,
                            event.accuracy
                        )
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            activeListener?.onAccuracyUpdated(accuracy)
        }
    }

    @Synchronized
    fun start(samplingDelayUs: Int, listener: Listener) {
        stop()
        val mgr = sensorManager ?: return
        activeListener = listener

        val thread = HandlerThread("NexusAirMouseSensors").apply { start() }
        val handler = Handler(thread.looper)
        sensorThread = thread
        sensorHandler = handler

        val rot = gameRotationSensor ?: rotationSensor
        if (rot != null) {
            mgr.registerListener(sensorEventListener, rot, samplingDelayUs, handler)
        } else {
            val grav = gravitySensor ?: accelSensor
            if (grav != null) {
                mgr.registerListener(sensorEventListener, grav, samplingDelayUs, handler)
            }
        }
        gyroSensor?.let {
            mgr.registerListener(sensorEventListener, it, samplingDelayUs, handler)
        }
        isRegistered = true
    }

    @Synchronized
    fun stop() {
        if (isRegistered) {
            sensorManager?.unregisterListener(sensorEventListener)
            isRegistered = false
        }
        activeListener = null
        sensorThread?.quitSafely()
        sensorThread = null
        sensorHandler = null
    }
}
