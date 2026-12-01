package roll.ball.game

import com.github.stephengold.joltjni.*
import com.github.stephengold.joltjni.enumerate.*

/** Swiat fizyczny: statyczna platforma + dynamiczna kula. */
class PhysicsWorld {

    companion object {
        private const val LAYER_MOVING = 0
        private const val LAYER_STATIC = 1
        private var jniReady = false

        /** Wywolaj raz na proces (np. w Activity.onCreate). */
        @Synchronized
        fun initJolt() {
            if (jniReady) return
            System.loadLibrary("joltjni")
            JoltPhysicsObject.startCleaner()   // automatyczne zwalnianie obiektow natywnych
            Jolt.registerDefaultAllocator()
            Jolt.installDefaultAssertCallback()
            Jolt.installDefaultTraceCallback()
            check(Jolt.newFactory()) { "Jolt.newFactory() failed" }
            Jolt.registerTypes()
            jniReady = true
        }
    }

    private val tempAllocator = TempAllocatorMalloc()
    private val jobSystem = JobSystemThreadPool(
        Jolt.cMaxPhysicsJobs,
        Jolt.cMaxPhysicsBarriers,
        Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    )
    private val pairFilter = ObjectLayerPairFilterTable(2)
    private val layerMap = BroadPhaseLayerInterfaceTable(2, 1)
    private val ovbFilter: ObjectVsBroadPhaseLayerFilterTable
    private val system = PhysicsSystem()
    private val bi: BodyInterface
    private val platformId: Int
    private val ballId: Int

    init {
        pairFilter.enableCollision(LAYER_MOVING, LAYER_MOVING)
        pairFilter.enableCollision(LAYER_MOVING, LAYER_STATIC)
        pairFilter.disableCollision(LAYER_STATIC, LAYER_STATIC)
        layerMap.mapObjectToBroadPhaseLayer(LAYER_MOVING, 0)
        layerMap.mapObjectToBroadPhaseLayer(LAYER_STATIC, 0)
        ovbFilter = ObjectVsBroadPhaseLayerFilterTable(layerMap, 1, pairFilter, 2)

        system.init(256, 0, 1024, 1024, layerMap, ovbFilter, pairFilter)
        system.setGravity(Vec3(0f, -9.81f, 0f))
        bi = system.bodyInterface

        // --- platforma (statyczna), gorna powierzchnia na y = 0
        val platformSettings = BodyCreationSettings()
        platformSettings.setShape(BoxShape(Vec3(Level1.HALF_W, Level1.HALF_T, Level1.HALF_L)))
        platformSettings.setMotionType(EMotionType.Static)
        platformSettings.setObjectLayer(LAYER_STATIC)
        platformSettings.setPosition(RVec3(0.0, -Level1.HALF_T.toDouble(), 0.0))
        platformSettings.setFriction(0.8f)
        val platform = bi.createBody(platformSettings)
        bi.addBody(platform, EActivation.DontActivate)
        platformId = platform.id

        // --- kula (dynamiczna)
        val ballSettings = BodyCreationSettings()
        ballSettings.setShape(SphereShape(Level1.BALL_R))
        ballSettings.setMotionType(EMotionType.Dynamic)
        ballSettings.setObjectLayer(LAYER_MOVING)
        ballSettings.setPosition(
            RVec3(Level1.START_X.toDouble(), Level1.START_Y.toDouble(), Level1.START_Z.toDouble())
        )
        ballSettings.getMassPropertiesOverride().setMass(1f)
        ballSettings.setOverrideMassProperties(EOverrideMassProperties.CalculateInertia)
        ballSettings.setFriction(0.8f)
        ballSettings.setRestitution(0.1f)
        ballSettings.setLinearDamping(1.0f)    // decyduje o predkosci maksymalnej
        ballSettings.setAngularDamping(0.2f)
        ballSettings.setAllowSleeping(false)
        val ball = bi.createBody(ballSettings)
        bi.addBody(ball, EActivation.Activate)
        ballId = ball.id
    }

    /** Sila pozioma (N) w ukladzie swiata: +X = w prawo, +Z = w strone kamery. */
    fun applyForce(fx: Float, fz: Float) {
        bi.addForce(ballId, Vec3(fx, 0f, fz))
    }

    fun step(dt: Float) {
        system.update(dt, 1, tempAllocator, jobSystem)
    }

    fun resetBall() {
        bi.setPosition(
            ballId,
            RVec3(Level1.START_X.toDouble(), Level1.START_Y.toDouble(), Level1.START_Z.toDouble()),
            EActivation.Activate
        )
        bi.setLinearVelocity(ballId, Vec3(0f, 0f, 0f))
        bi.setAngularVelocity(ballId, Vec3(0f, 0f, 0f))
    }

    /** out = [x, y, z, qx, qy, qz, qw] */
    fun readBall(out: FloatArray) {
        val p = bi.getPosition(ballId)
        val q = bi.getRotation(ballId)
        out[0] = p.xx().toFloat(); out[1] = p.yy().toFloat(); out[2] = p.zz().toFloat()
        out[3] = q.x; out[4] = q.y; out[5] = q.z; out[6] = q.w
    }

    fun destroy() {
        bi.removeBody(ballId); bi.destroyBody(ballId)
        bi.removeBody(platformId); bi.destroyBody(platformId)
    }
}
