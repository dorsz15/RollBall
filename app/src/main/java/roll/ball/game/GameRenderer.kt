package roll.ball.game

import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Renderer
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.filamat.MaterialBuilder
import pl.tiltball.game.MeshFactory
import pl.tiltball.game.RawMesh

/**
 * Render Filament: SurfaceView + UiHelper, jeden material UNLIT z kolorami wierzcholkow
 * (kompilowany w runtime przez filamat - nie potrzeba pliku .filamat ani narzedzia matc).
 */
class GameRenderer(private val surfaceView: SurfaceView) {

    companion object {
        init { Filament.init() }
        private val C_PLATFORM = floatArrayOf(0.22f, 0.30f, 0.42f)
        private val C_STRIPE = floatArrayOf(0.45f, 0.58f, 0.75f)
        private val C_FINISH = floatArrayOf(0.20f, 0.80f, 0.35f)
        private val C_BALL_A = floatArrayOf(1.00f, 0.55f, 0.10f)
        private val C_BALL_B = floatArrayOf(1.00f, 0.95f, 0.85f)
    }

    private val engine: Engine = Engine.create(Engine.Backend.OPENGL)
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity: Int = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val skybox: Skybox = Skybox.Builder().color(0.05f, 0.06f, 0.10f, 1f).build(engine)

    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(surfaceView.context)
    private var swapChain: SwapChain? = null

    private val material: Material
    private val materialInstance: MaterialInstance
    private val entities = mutableListOf<Int>()
    private val vertexBuffers = mutableListOf<VertexBuffer>()
    private val indexBuffers = mutableListOf<IndexBuffer>()
    private var ballEntity = 0
    private val xform = FloatArray(16)

    init {
        view.camera = camera
        view.scene = scene
        view.isPostProcessingEnabled = false   // prosty pipeline, kolory 1:1
        scene.skybox = skybox

        material = buildMaterial()
        materialInstance = material.createInstance()
        buildLevel()

        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface)
                displayHelper.attach(renderer, surfaceView.display)
            }

            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                    swapChain = null
                }
            }

            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                camera.setProjection(55.0, width.toDouble() / height, 0.1, 100.0, Camera.Fov.VERTICAL)
            }
        }
        uiHelper.attachTo(surfaceView)
    }

    private fun buildMaterial(): Material {
        MaterialBuilder.init()
        try {
            val pkg = MaterialBuilder()
                .platform(MaterialBuilder.Platform.MOBILE)
                .targetApi(MaterialBuilder.TargetApi.OPENGL)
                .name("vertexColorUnlit")
                .shading(MaterialBuilder.Shading.UNLIT)
                .doubleSided(true)   // omija problemy z kolejnoscia wierzcholkow
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .material(
                    "void material(inout MaterialInputs material) {" +
                        " prepareMaterial(material);" +
                        " material.baseColor = getColor(); }"
                )
                .build(engine)
            check(pkg.isValid) { "Filamat: material nie skompilowal sie" }
            return Material.Builder().payload(pkg.buffer, pkg.buffer.remaining()).build(engine)
        } finally {
            MaterialBuilder.shutdown()
        }
    }

    private fun addMesh(mesh: RawMesh): Int {
        val vb = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(mesh.vertexCount)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, MeshFactory.STRIDE)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 0, VertexBuffer.AttributeType.UBYTE4, 12, MeshFactory.STRIDE)
            .normalized(VertexBuffer.VertexAttribute.COLOR)
            .build(engine)
        vb.setBufferAt(engine, 0, mesh.vertices)

        val ib = IndexBuffer.Builder()
            .indexCount(mesh.indexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, mesh.indices)

        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 10f, 10f, 10f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib, 0, mesh.indexCount)
            .material(0, materialInstance)
            .culling(false)
            .build(engine, entity)
        scene.addEntity(entity)

        vertexBuffers += vb; indexBuffers += ib; entities += entity
        return entity
    }

    private fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, color: FloatArray) {
        val e = addMesh(MeshFactory.box(sx, sy, sz, color))
        setTransform(e, cx, cy, cz, 0f, 0f, 0f, 1f)
    }

    private fun buildLevel() {
        // platforma: gorna powierzchnia na y = 0
        addBox(0f, -Level1.HALF_T, 0f, Level1.HALF_W * 2, Level1.HALF_T * 2, Level1.HALF_L * 2, C_PLATFORM)
        // paski poprzeczne = punkty odniesienia, zeby bylo widac ruch
        var z = 3f
        while (z >= -3f) {
            addBox(0f, 0.011f, z, Level1.HALF_W * 2, 0.022f, 0.15f, C_STRIPE)
            z -= 2f
        }
        // pole mety (z < FINISH_Z)
        val finishLen = Level1.HALF_L - (-Level1.FINISH_Z)   // 7 - 5 = 2
        addBox(0f, 0.011f, -(Level1.HALF_L - finishLen / 2f), Level1.HALF_W * 2, 0.022f, finishLen, C_FINISH)
        // kula
        ballEntity = addMesh(MeshFactory.sphere(Level1.BALL_R, 12, 24, C_BALL_A, C_BALL_B))
        setTransform(ballEntity, Level1.START_X, Level1.START_Y, Level1.START_Z, 0f, 0f, 0f, 1f)
    }

    fun setBall(pose: FloatArray) =
        setTransform(ballEntity, pose[0], pose[1], pose[2], pose[3], pose[4], pose[5], pose[6])

    fun setCamera(ex: Float, ey: Float, ez: Float, cx: Float, cy: Float, cz: Float) {
        camera.lookAt(
            ex.toDouble(), ey.toDouble(), ez.toDouble(),
            cx.toDouble(), cy.toDouble(), cz.toDouble(),
            0.0, 1.0, 0.0
        )
    }

    fun render(frameTimeNanos: Long) {
        if (!uiHelper.isReadyToRender) return
        val sc = swapChain ?: return
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    /** Macierz kolumnowa 4x4 z translacji + kwaternionu (x,y,z,w). */
    private fun setTransform(e: Int, tx: Float, ty: Float, tz: Float, qx: Float, qy: Float, qz: Float, qw: Float) {
        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz
        val m = xform
        m[0] = 1 - 2 * (yy + zz); m[1] = 2 * (xy + wz);     m[2] = 2 * (xz - wy);      m[3] = 0f
        m[4] = 2 * (xy - wz);     m[5] = 1 - 2 * (xx + zz); m[6] = 2 * (yz + wx);      m[7] = 0f
        m[8] = 2 * (xz + wy);     m[9] = 2 * (yz - wx);     m[10] = 1 - 2 * (xx + yy); m[11] = 0f
        m[12] = tx; m[13] = ty; m[14] = tz; m[15] = 1f
        val tm = engine.transformManager
        var inst = tm.getInstance(e)
        if (inst == 0) inst = tm.create(e)
        tm.setTransform(inst, m)
    }

    fun destroy() {
        uiHelper.detach()   // niszczy swapchain
        entities.forEach { engine.destroyEntity(it); EntityManager.get().destroy(it) }
        vertexBuffers.forEach { engine.destroyVertexBuffer(it) }
        indexBuffers.forEach { engine.destroyIndexBuffer(it) }
        engine.destroyMaterialInstance(materialInstance)
        engine.destroyMaterial(material)
        engine.destroySkybox(skybox)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyRenderer(renderer)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}
