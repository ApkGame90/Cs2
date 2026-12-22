package com.example.game.engine

import android.opengl.GLES30
import com.example.game.core.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.random.Random

class ParticleSystem(private val maxParticles: Int = 420) {

    data class Particle(
        var x: Float = 0f, var y: Float = 0f, var z: Float = 0f,
        var vx: Float = 0f, var vy: Float = 0f, var vz: Float = 0f,
        var r: Float = 1f, var g: Float = 1f, var b: Float = 1f, var a: Float = 1f,
        var size: Float = 0.4f,
        var life: Float = 0f,
        var maxLife: Float = 1f,
        var gravity: Float = 0f,
        var growRate: Float = 0f
    )

    data class Tracer(
        val sx: Float, val sy: Float, val sz: Float,
        val ex: Float, val ey: Float, val ez: Float,
        val r: Float, val g: Float, val b: Float,
        var life: Float,
        val maxLife: Float
    )

    private val particles = Array(maxParticles) { Particle() }
    private var cursor = 0
    private val tracers = mutableListOf<Tracer>()

    // Dynamic upload buffers
    private val particleArray = FloatArray(maxParticles * 8) // xyz, rgba, size
    private val particleBuf: FloatBuffer = ByteBuffer.allocateDirect(particleArray.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    private val maxTracers = 48
    private val tracerArray = FloatArray(maxTracers * 2 * 7) // 2 verts * (xyz, rgba)
    private val tracerBuf: FloatBuffer = ByteBuffer.allocateDirect(tracerArray.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    private var pVbo = 0
    private var tVbo = 0

    fun spawn(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        r: Float, g: Float, b: Float, a: Float,
        size: Float, maxLife: Float, gravity: Float = 0f, growRate: Float = 0f
    ) {
        val p = particles[cursor]
        cursor = (cursor + 1) % maxParticles
        p.x = x; p.y = y; p.z = z
        p.vx = vx; p.vy = vy; p.vz = vz
        p.r = r; p.g = g; p.b = b; p.a = a
        p.size = size; p.life = maxLife; p.maxLife = maxLife
        p.gravity = gravity; p.growRate = growRate
    }

    fun addTracer(from: Vec3, to: Vec3, r: Float = 1f, g: Float = 0.88f, b: Float = 0.52f) {
        synchronized(tracers) {
            if (tracers.size >= maxTracers) tracers.removeAt(0)
            tracers.add(Tracer(from.x, from.y, from.z, to.x, to.y, to.z, r, g, b, 0.14f, 0.14f))
        }
    }

    fun burstImpact(pos: Vec3, isBlood: Boolean) {
        val rng = Random.Default
        val count = if (isBlood) 10 else 8
        for (i in 0 until count) {
            val vx = (rng.nextFloat() - 0.5f) * 3.8f
            val vy = rng.nextFloat() * 3.2f + 0.6f
            val vz = (rng.nextFloat() - 0.5f) * 3.8f
            if (isBlood) {
                spawn(pos.x, pos.y, pos.z, vx, vy, vz, 0.82f, 0.08f, 0.08f, 0.92f, 0.35f, 0.42f, -8f, -0.3f)
            } else {
                spawn(pos.x, pos.y, pos.z, vx, vy, vz, 0.92f, 0.78f, 0.52f, 0.9f, 0.28f, 0.35f, -7f, 0.4f)
            }
        }
    }

    fun burstExplosion(pos: Vec3) {
        val rng = Random.Default
        for (i in 0 until 34) {
            val vx = (rng.nextFloat() - 0.5f) * 9.5f
            val vy = rng.nextFloat() * 7.5f + 1.5f
            val vz = (rng.nextFloat() - 0.5f) * 9.5f
            val isFire = i < 20
            if (isFire) {
                spawn(pos.x, pos.y + 0.3f, pos.z, vx, vy, vz, 1f, 0.45f + rng.nextFloat() * 0.35f, 0.08f, 0.95f, 1.3f, 0.65f, -3f, 2.2f)
            } else {
                spawn(pos.x, pos.y + 0.5f, pos.z, vx * 0.5f, vy * 0.6f, vz * 0.5f, 0.28f, 0.26f, 0.24f, 0.78f, 1.8f, 1.4f, 0.4f, 1.8f)
            }
        }
    }

    fun emitSmokeCloud(pos: Vec3) {
        val rng = Random.Default
        for (i in 0 until 14) {
            val ox = (rng.nextFloat() - 0.5f) * 3.8f
            val oy = rng.nextFloat() * 2.1f + 0.4f
            val oz = (rng.nextFloat() - 0.5f) * 3.8f
            spawn(pos.x + ox, pos.y + oy, pos.z + oz, (rng.nextFloat() - 0.5f) * 0.35f, 0.35f, (rng.nextFloat() - 0.5f) * 0.35f, 0.76f, 0.77f, 0.79f, 0.72f, 2.8f, 1.8f, 0f, 0.8f)
        }
    }

    fun emitFirePatch(pos: Vec3) {
        val rng = Random.Default
        for (i in 0 until 6) {
            val ox = (rng.nextFloat() - 0.5f) * 3.2f
            val oz = (rng.nextFloat() - 0.5f) * 3.2f
            spawn(pos.x + ox, pos.y + 0.15f, pos.z + oz, (rng.nextFloat() - 0.5f) * 0.5f, 1.9f + rng.nextFloat() * 1.4f, (rng.nextFloat() - 0.5f) * 0.5f, 1f, 0.38f + rng.nextFloat() * 0.3f, 0.05f, 0.88f, 1.1f, 0.55f, 0.2f, 0.7f)
        }
    }

    fun update(dt: Float) {
        for (p in particles) {
            if (p.life <= 0f) continue
            p.life -= dt
            p.vy += p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            p.size = (p.size + p.growRate * dt).coerceAtLeast(0.08f)
        }
        synchronized(tracers) {
            val it = tracers.iterator()
            while (it.hasNext()) {
                val t = it.next()
                t.life -= dt
                if (t.life <= 0f) it.remove()
            }
        }
    }

    fun draw(
        particleShader: ShaderProgram,
        lineShader: ShaderProgram,
        vpMatrix: FloatArray,
        screenHeight: Float,
        qualityLimit: Int
    ) {
        if (pVbo == 0) {
            val ids = IntArray(2)
            GLES30.glGenBuffers(2, ids, 0)
            pVbo = ids[0]
            tVbo = ids[1]
        }

        // Draw tracers first
        var tCount = 0
        synchronized(tracers) {
            for (t in tracers) {
                if (tCount >= maxTracers) break
                val alpha = (t.life / t.maxLife).coerceIn(0f, 1f)
                val base = tCount * 14
                tracerArray[base] = t.sx; tracerArray[base + 1] = t.sy; tracerArray[base + 2] = t.sz
                tracerArray[base + 3] = t.r; tracerArray[base + 4] = t.g; tracerArray[base + 5] = t.b; tracerArray[base + 6] = alpha * 0.35f
                tracerArray[base + 7] = t.ex; tracerArray[base + 8] = t.ey; tracerArray[base + 9] = t.ez
                tracerArray[base + 10] = t.r; tracerArray[base + 11] = t.g; tracerArray[base + 12] = t.b; tracerArray[base + 13] = alpha
                tCount++
            }
        }

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        if (tCount > 0) {
            tracerBuf.position(0)
            tracerBuf.put(tracerArray, 0, tCount * 14)
            tracerBuf.position(0)
            lineShader.use()
            GLES30.glUniformMatrix4fv(lineShader.uniform("uVP"), 1, false, vpMatrix, 0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, tVbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, tCount * 14 * 4, tracerBuf, GLES30.GL_DYNAMIC_DRAW)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 7 * 4, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 7 * 4, 3 * 4)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, tCount * 2)
        }

        // Draw point sprite particles
        var pCount = 0
        val cap = qualityLimit.coerceAtMost(maxParticles)
        for (p in particles) {
            if (p.life <= 0f || pCount >= cap) continue
            val ratio = (p.life / p.maxLife).coerceIn(0f, 1f)
            val base = pCount * 8
            particleArray[base] = p.x; particleArray[base + 1] = p.y; particleArray[base + 2] = p.z
            particleArray[base + 3] = p.r; particleArray[base + 4] = p.g; particleArray[base + 5] = p.b
            particleArray[base + 6] = p.a * ratio
            particleArray[base + 7] = p.size
            pCount++
        }

        if (pCount > 0) {
            particleBuf.position(0)
            particleBuf.put(particleArray, 0, pCount * 8)
            particleBuf.position(0)
            particleShader.use()
            GLES30.glUniformMatrix4fv(particleShader.uniform("uVP"), 1, false, vpMatrix, 0)
            GLES30.glUniform1f(particleShader.uniform("uScreenScale"), screenHeight * 0.65f)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pVbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, pCount * 8 * 4, particleBuf, GLES30.GL_DYNAMIC_DRAW)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 8 * 4, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 8 * 4, 3 * 4)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 8 * 4, 7 * 4)
            GLES30.glDrawArrays(GLES30.GL_POINTS, 0, pCount)
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun release() {
        if (pVbo != 0 || tVbo != 0) {
            GLES30.glDeleteBuffers(2, intArrayOf(pVbo, tVbo), 0)
            pVbo = 0; tVbo = 0
        }
    }
}
