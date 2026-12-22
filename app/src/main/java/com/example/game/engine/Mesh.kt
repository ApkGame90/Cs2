package com.example.game.engine

import android.opengl.GLES30
import com.example.game.core.AABB
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interleaved vertex layout: pos(3) + normal(3) + uv(2) + color(4) = 12 floats (48 bytes).
 */
class Mesh(vertices: FloatArray, private val drawMode: Int = GLES30.GL_TRIANGLES) {
    val vertexCount: Int = vertices.size / FLOATS_PER_VERTEX
    private var vaoId = 0
    private var vboId = 0
    private val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(vertices)
            position(0)
        }

    fun upload() {
        if (vaoId != 0) return
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, buffer.capacity() * 4, buffer, GLES30.GL_STATIC_DRAW)

        val stride = FLOATS_PER_VERTEX * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 8 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        if (vaoId == 0) upload()
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(drawMode, 0, vertexCount)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vboId != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
            vboId = 0
        }
        if (vaoId != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
            vaoId = 0
        }
    }

    companion object {
        const val FLOATS_PER_VERTEX = 12
    }
}

class MeshBuilder {
    private val data = ArrayList<Float>(1024)

    fun vertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        data.add(x); data.add(y); data.add(z)
        data.add(nx); data.add(ny); data.add(nz)
        data.add(u); data.add(v)
        data.add(r); data.add(g); data.add(b); data.add(a)
    }

    fun quad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f,
        bottomShade: Float = 1f
    ) {
        val br = r * bottomShade; val bg = g * bottomShade; val bb = b * bottomShade
        vertex(x0, y0, z0, nx, ny, nz, u0, v1, br, bg, bb, a)
        vertex(x1, y1, z1, nx, ny, nz, u1, v1, br, bg, bb, a)
        vertex(x2, y2, z2, nx, ny, nz, u1, v0, r, g, b, a)

        vertex(x0, y0, z0, nx, ny, nz, u0, v1, br, bg, bb, a)
        vertex(x2, y2, z2, nx, ny, nz, u1, v0, r, g, b, a)
        vertex(x3, y3, z3, nx, ny, nz, u0, v0, r, g, b, a)
    }

    fun addBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        tileScale: Float = 0.25f,
        r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f,
        fitUV: Boolean = false,
        aoBottom: Float = 0.84f
    ) {
        val sx = maxX - minX
        val sy = maxY - minY
        val sz = maxZ - minZ
        val ux = if (fitUV) 1f else sx * tileScale
        val uy = if (fitUV) 1f else sy * tileScale
        val uz = if (fitUV) 1f else sz * tileScale

        // Front (+Z)
        quad(minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ, 0f, 0f, 1f, 0f, 0f, ux, uy, r, g, b, a, aoBottom)
        // Back (-Z)
        quad(maxX, minY, minZ, minX, minY, minZ, minX, maxY, minZ, maxX, maxY, minZ, 0f, 0f, -1f, 0f, 0f, ux, uy, r, g, b, a, aoBottom)
        // Right (+X)
        quad(maxX, minY, maxZ, maxX, minY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, 1f, 0f, 0f, 0f, 0f, uz, uy, r, g, b, a, aoBottom)
        // Left (-X)
        quad(minX, minY, minZ, minX, minY, maxZ, minX, maxY, maxZ, minX, maxY, minZ, -1f, 0f, 0f, 0f, 0f, uz, uy, r, g, b, a, aoBottom)
        // Top (+Y)
        quad(minX, maxY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ, minX, maxY, minZ, 0f, 1f, 0f, 0f, 0f, ux, uz, r * 1.04f, g * 1.04f, b * 1.04f, a, 1f)
        // Bottom (-Y)
        quad(minX, minY, minZ, maxX, minY, minZ, maxX, minY, maxZ, minX, minY, maxZ, 0f, -1f, 0f, 0f, 0f, ux, uz, r * 0.72f, g * 0.72f, b * 0.72f, a, 1f)
    }

    fun addCenteredBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        colorHex: Int,
        aoBottom: Float = 0.88f
    ) {
        val r = ((colorHex ushr 16) and 0xFF) / 255f
        val g = ((colorHex ushr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f
        addBox(cx - sx * 0.5f, cy - sy * 0.5f, cz - sz * 0.5f, cx + sx * 0.5f, cy + sy * 0.5f, cz + sz * 0.5f, 1f, r, g, b, 1f, true, aoBottom)
    }

    fun addRamp(b: AABB, tileScale: Float = 0.25f) {
        val x0 = b.minX; val x1 = b.maxX
        val y0 = b.minY; val y1 = b.maxY
        val z0 = b.minZ; val z1 = b.maxZ
        val sx = x1 - x0; val sz = z1 - z0
        val u = sx * tileScale; val v = sz * tileScale
        when (b.rampAxis) {
            2 -> { // slopes up toward +Z
                quad(x0, y0, z0, x1, y0, z0, x1, y1, z1, x0, y1, z1, 0f, 0.9f, -0.4f, 0f, 0f, u, v, 1f, 1f, 1f, 1f, 0.88f)
                // side fills
                vertex(x1, y0, z0, 1f, 0f, 0f, 0f, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x1, y0, z1, 1f, 0f, 0f, v, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x1, y1, z1, 1f, 0f, 0f, v, 0.4f, 1f, 1f, 1f)
                vertex(x0, y0, z1, -1f, 0f, 0f, 0f, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x0, y0, z0, -1f, 0f, 0f, v, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x0, y1, z1, -1f, 0f, 0f, 0f, 0.4f, 1f, 1f, 1f)
            }
            -2 -> { // slopes up toward -Z
                quad(x0, y1, z0, x1, y1, z0, x1, y0, z1, x0, y0, z1, 0f, 0.9f, 0.4f, 0f, 0f, u, v, 1f, 1f, 1f, 1f, 0.88f)
                vertex(x1, y0, z0, 1f, 0f, 0f, 0f, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x1, y0, z1, 1f, 0f, 0f, v, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x1, y1, z0, 1f, 0f, 0f, 0f, 0.4f, 1f, 1f, 1f)
                vertex(x0, y0, z1, -1f, 0f, 0f, v, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x0, y0, z0, -1f, 0f, 0f, 0f, 0f, 0.85f, 0.85f, 0.85f)
                vertex(x0, y1, z0, -1f, 0f, 0f, 0f, 0.4f, 1f, 1f, 1f)
            }
            1 -> { // slopes up toward +X
                quad(x0, y0, z1, x1, y1, z1, x1, y1, z0, x0, y0, z0, -0.4f, 0.9f, 0f, 0f, 0f, u, v, 1f, 1f, 1f, 1f, 0.88f)
            }
            -1 -> { // slopes up toward -X
                quad(x0, y1, z1, x1, y0, z1, x1, y0, z0, x0, y1, z0, 0.4f, 0.9f, 0f, 0f, 0f, u, v, 1f, 1f, 1f, 1f, 0.88f)
            }
        }
    }

    fun addCylinderY(
        cx: Float, baseY: Float, cz: Float,
        radius: Float, height: Float,
        segments: Int = 12,
        r: Float = 1f, g: Float = 1f, b: Float = 1f
    ) {
        val topY = baseY + height
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (Math.PI * 2.0).toFloat()
            val a1 = ((i + 1).toFloat() / segments) * (Math.PI * 2.0).toFloat()
            val x0 = cx + cos(a0) * radius; val z0 = cz + sin(a0) * radius
            val x1 = cx + cos(a1) * radius; val z1 = cz + sin(a1) * radius
            val nx0 = cos(a0); val nz0 = sin(a0)
            val nx1 = cos(a1); val nz1 = sin(a1)
            vertex(x0, baseY, z0, nx0, 0f, nz0, 0f, 0f, r * 0.82f, g * 0.82f, b * 0.82f)
            vertex(x1, baseY, z1, nx1, 0f, nz1, 1f, 0f, r * 0.82f, g * 0.82f, b * 0.82f)
            vertex(x1, topY, z1, nx1, 0f, nz1, 1f, 1f, r, g, b)

            vertex(x0, baseY, z0, nx0, 0f, nz0, 0f, 0f, r * 0.82f, g * 0.82f, b * 0.82f)
            vertex(x1, topY, z1, nx1, 0f, nz1, 1f, 1f, r, g, b)
            vertex(x0, topY, z0, nx0, 0f, nz0, 0f, 1f, r, g, b)

            // Cap top
            vertex(cx, topY, cz, 0f, 1f, 0f, 0.5f, 0.5f, r * 1.05f, g * 1.05f, b * 1.05f)
            vertex(x1, topY, z1, 0f, 1f, 0f, 1f, 0f, r, g, b)
            vertex(x0, topY, z0, 0f, 1f, 0f, 0f, 0f, r, g, b)
        }
    }

    fun addDome(cx: Float, baseY: Float, cz: Float, rx: Float, ry: Float, rz: Float, r: Float, g: Float, b: Float) {
        val stacks = 6
        val slices = 12
        for (st in 0 until stacks) {
            val phi0 = (st.toFloat() / stacks) * (Math.PI * 0.5).toFloat()
            val phi1 = ((st + 1).toFloat() / stacks) * (Math.PI * 0.5).toFloat()
            for (sl in 0 until slices) {
                val th0 = (sl.toFloat() / slices) * (Math.PI * 2.0).toFloat()
                val th1 = ((sl + 1).toFloat() / slices) * (Math.PI * 2.0).toFloat()
                fun v(phi: Float, th: Float) {
                    val nx = cos(phi) * cos(th)
                    val ny = sin(phi)
                    val nz = cos(phi) * sin(th)
                    vertex(cx + nx * rx, baseY + ny * ry, cz + nz * rz, nx, ny, nz, 0.5f, 0.5f, r, g, b)
                }
                v(phi0, th0); v(phi0, th1); v(phi1, th1)
                v(phi0, th0); v(phi1, th1); v(phi1, th0)
            }
        }
    }

    fun build(): Mesh = Mesh(data.toFloatArray())
}
