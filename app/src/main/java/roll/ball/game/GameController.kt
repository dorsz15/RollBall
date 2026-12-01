package roll.ball.game

import android.content.Context
import android.view.Choreographer
import android.view.SurfaceView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Spina: sensor -> sila -> Jolt -> pozycja -> Filament. Petla na Choreographerze (vsync).
 * Stan dla UI (czas, meta, pauza) wystawiony jako Compose State.
 */
class GameController(context: Context, surfaceView: SurfaceView) {

    private val physics = PhysicsWorld()
    private val gfx = GameRenderer(surfaceView)
    private val tilt = TiltSensor(context)
    private val choreographer = Choreographer.getInstance()

    var elapsedMs by mutableLongStateOf(0L); private set
    var finished by mutableStateOf(false); private set
    var paused by mutableStateOf(false)
    val hasSensor: Boolean get() = tilt.available

    private var running = false
    private var lastNanos = 0L
    private var acc = 0f
    private var elapsedAcc = 0.0
    private val pose = FloatArray(7)
    private var camX = Level1.START_X
    private var camZ = Level1.START_Z

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val dt = if (lastNanos == 0L) 0f else ((frameTimeNanos - lastNanos) / 1e9f).coerceAtMost(0.1f)
            lastNanos = frameTimeNanos

            if (!paused && !finished) simulate(dt)

            physics.readBall(pose)
            gfx.setBall(pose)
            // kamera podaza za kula (wygladzona)
            val k = (6f * dt).coerceAtMost(1f)
            camX += (pose[0] - camX) * k
            camZ += (pose[2] - camZ) * k
            gfx.setCamera(camX, 9f, camZ + 7f, camX, 0f, camZ)
            gfx.render(frameTimeNanos)

            choreographer.postFrameCallback(this)
        }
    }

    private fun simulate(dt: Float) {
        acc += dt
        while (acc >= STEP) {
            physics.applyForce(tilt.tiltX * MAX_FORCE, tilt.tiltZ * MAX_FORCE)
            physics.step(STEP)
            acc -= STEP
        }
        elapsedAcc += dt * 1000.0
        elapsedMs = elapsedAcc.toLong()

        physics.readBall(pose)
        if (pose[1] < Level1.FALL_Y) {          // spadl z platformy -> restart poziomu
            restart()
        } else if (pose[2] < Level1.FINISH_Z && pose[1] < 1f) {   // meta
            finished = true
        }
    }

    fun restart() {
        physics.resetBall()
        acc = 0f
        elapsedAcc = 0.0
        elapsedMs = 0L
        finished = false
        paused = false
        camX = Level1.START_X
        camZ = Level1.START_Z
        tilt.calibrate()
    }

    fun calibrate() = tilt.calibrate()

    fun onResume() {
        if (running) return
        running = true
        lastNanos = 0L
        tilt.start()
        choreographer.postFrameCallback(frame)
    }

    fun onPause() {
        running = false
        paused = true          // wyjscie z aplikacji = pauza
        tilt.stop()
        choreographer.removeFrameCallback(frame)
    }

    fun destroy() {
        running = false
        tilt.stop()
        choreographer.removeFrameCallback(frame)
        gfx.destroy()
        physics.destroy()
    }

    private companion object {
        const val STEP = 1f / 60f
        const val MAX_FORCE = 6f
    }
}
