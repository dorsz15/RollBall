package pl.tiltball.game

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Surowa siatka: interleaved [x,y,z (float), r,g,b,a (ubyte)] = 16 B / wierzcholek, indeksy ushort. */
class RawMesh(
    val vertices: ByteBuffer, val vertexCount: Int,
    val indices: ByteBuffer, val indexCount: Int
)

object MeshFactory {
    const val STRIDE = 16

    private class Builder(vertexCount: Int, indexCount: Int) {
        val vb: ByteBuffer = ByteBuffer.allocateDirect(vertexCount * STRIDE).order(ByteOrder.nativeOrder())
        val ib: ByteBuffer = ByteBuffer.allocateDirect(indexCount * 2).order(ByteOrder.nativeOrder())
        val vc = vertexCount
        val ic = indexCount

        fun vertex(x: Float, y: Float, z: Float, c: FloatArray, shade: Float) {
            vb.putFloat(x); vb.putFloat(y); vb.putFloat(z)
            vb.put(toByte(c[0] * shade)); vb.put(toByte(c[1] * shade)); vb.put(toByte(c[2] * shade)); vb.put(255.toByte())
        }

        fun quad(base: Int) {
            ib.putShort(base.toShort()); ib.putShort((base + 1).toShort()); ib.putShort((base + 2).toShort())
            ib.putShort(base.toShort()); ib.putShort((base + 2).toShort()); ib.putShort((base + 3).toShort())
        }

        fun build(): RawMesh { vb.rewind(); ib.rewind(); return RawMesh(vb, vc, ib, ic) }

        private fun toByte(v: Float): Byte = (v.coerceIn(0f, 1f) * 255f).toInt().toByte()
    }

    /** Prostopadloscian o pelnych wymiarach sx*sy*sz, wysrodkowany w (0,0,0), z "wypieczonym" cieniowaniem scian. */
    fun box(sx: Float, sy: Float, sz: Float, color: FloatArray): RawMesh {
        val hx = sx / 2; val hy = sy / 2; val hz = sz / 2
        val b = Builder(24, 36)
        fun face(shade: Float, vararg p: Float) {
            val base = (b.vb.position() / STRIDE)
            for (i in 0 until 4) b.vertex(p[i * 3], p[i * 3 + 1], p[i * 3 + 2], color, shade)
            b.quad(base)
        }
        face(1.00f, -hx, hy, -hz,  hx, hy, -hz,  hx, hy, hz,  -hx, hy, hz)      // gora
        face(0.45f, -hx, -hy, hz,  hx, -hy, hz,  hx, -hy, -hz,  -hx, -hy, -hz)  // dol
        face(0.80f, -hx, -hy, hz,  hx, -hy, hz,  hx, hy, hz,  -hx, hy, hz)      // +Z
        face(0.65f, hx, -hy, -hz,  -hx, -hy, -hz,  -hx, hy, -hz,  hx, hy, -hz)  // -Z
        face(0.70f, hx, -hy, hz,  hx, -hy, -hz,  hx, hy, -hz,  hx, hy, hz)      // +X
        face(0.60f, -hx, -hy, -hz,  -hx, -hy, hz,  -hx, hy, hz,  -hx, hy, -hz)  // -X
        return b.build()
    }

    /** Kula z szachownica (zeby bylo widac toczenie). Kazde pole ma wlasne wierzcholki = ostre krawedzie. */
    fun sphere(radius: Float, stacks: Int, slices: Int, a: FloatArray, bColor: FloatArray): RawMesh {
        val b = Builder(stacks * slices * 4, stacks * slices * 6)
        for (i in 0 until stacks) {
            val th0 = (PI * i / stacks).toFloat()
            val th1 = (PI * (i + 1) / stacks).toFloat()
            for (j in 0 until slices) {
                val ph0 = (2 * PI * j / slices).toFloat()
                val ph1 = (2 * PI * (j + 1) / slices).toFloat()
                val c = if ((i / 2 + j / 3) % 2 == 0) a else bColor
                val base = b.vb.position() / STRIDE
                fun v(th: Float, ph: Float) =
                    b.vertex(radius * sin(th) * cos(ph), radius * cos(th), radius * sin(th) * sin(ph), c, 1f)
                v(th0, ph0); v(th0, ph1); v(th1, ph1); v(th1, ph0)
                b.quad(base)
            }
        }
        return b.build()
    }
}
