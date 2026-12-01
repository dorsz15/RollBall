package roll.ball.game

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sign

/**
 * Przechyl telefonu z akcelerometru (aplikacja zablokowana w portrait).
 * tiltX: -1..1  (+ = prawa krawedz nizej  -> kula w prawo)
 * tiltZ: -1..1  (+ = gorna krawedz wyzej   -> kula do dolu ekranu / ku kamerze)
 * Wartosci sa wzgledem kalibracji (pozycja, w ktorej trzymasz telefon na starcie).
 */
class TiltSensor(context: Context) : SensorEventListener {

    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accel: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var fx = 0f
    private var fy = 0f
    private var haveSample = false
    private var offX = 0f
    private var offY = 0f
    private var calibrateNext = true

    val available: Boolean get() = accel != null

    fun start() {
        haveSample = false
        calibrateNext = true
        accel?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sm.unregisterListener(this)

    /** Ustaw aktualne trzymanie telefonu jako "plasko". */
    fun calibrate() { calibrateNext = true }

    val tiltX: Float get() = shape(-(fx - offX) / G)
    val tiltZ: Float get() = shape((fy - offY) / G)

    override fun onSensorChanged(e: SensorEvent) {
        val ax = e.values[0]
        val ay = e.values[1]
        if (!haveSample) { fx = ax; fy = ay; haveSample = true }
        else { fx += ALPHA * (ax - fx); fy += ALPHA * (ay - fy) }   // filtr dolnoprzepustowy
        if (calibrateNext) { offX = fx; offY = fy; calibrateNext = false }
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit

    /** martwa strefa + wzmocnienie: ~25 stopni przechylu = pelna sila */
    private fun shape(v: Float): Float {
        val a = abs(v)
        if (a < DEAD) return 0f
        return sign(v) * ((a - DEAD) * GAIN).coerceAtMost(1f)
    }

    private companion object {
        const val G = 9.81f
        const val ALPHA = 0.2f
        const val DEAD = 0.03f
        const val GAIN = 2.3f
    }
}
