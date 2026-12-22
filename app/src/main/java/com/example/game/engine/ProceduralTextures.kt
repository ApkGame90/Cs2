package com.example.game.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30
import android.opengl.GLUtils
import com.example.game.core.AABB
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates crisp procedural PBR-inspired textures for all Dust II materials.
 * Uses fast 128x128 synthesis + progressive GPU upload so the very first OpenGL frame
 * swaps immediately without triggering SurfaceSyncGroup 1000ms timeouts.
 */
class ProceduralTextures {
    private val textureIds = IntArray(12)
    private val pendingBitmaps = arrayOfNulls<Bitmap>(12)
    @Volatile private var bitmapsReady = false
    private var uploadedMask = 0

    fun isReady(material: Int): Boolean =
        material in textureIds.indices && textureIds[material] != 0

    /**
     * Safe to run on a background thread so the GL thread never stalls on startup.
     */
    fun prebuildAll() {
        if (bitmapsReady) return
        pendingBitmaps[AABB.MAT_SAND_GROUND] = makeSandGround()
        pendingBitmaps[AABB.MAT_SANDSTONE] = makeSandstoneBrick()
        pendingBitmaps[AABB.MAT_PLASTER] = makePlasterWall()
        pendingBitmaps[AABB.MAT_WOOD_CRATE] = makeWoodCrate()
        pendingBitmaps[AABB.MAT_WOOD_DOOR] = makeWoodDoor()
        pendingBitmaps[AABB.MAT_METAL] = makeMetal()
        pendingBitmaps[AABB.MAT_TUNNEL_STONE] = makeTunnelStone()
        pendingBitmaps[AABB.MAT_SITE_A] = makeBombSiteDecal("A", Color.rgb(198, 62, 46))
        pendingBitmaps[AABB.MAT_SITE_B] = makeBombSiteDecal("B", Color.rgb(198, 62, 46))
        pendingBitmaps[AABB.MAT_CONCRETE] = makeConcrete()
        pendingBitmaps[AABB.MAT_CANOPY] = makeCanopy()
        pendingBitmaps[AABB.MAT_BLUE_BARREL] = makeBlueBarrelCrate()
        bitmapsReady = true
    }

    /**
     * Uploads up to [maxPerFrame] ready bitmaps on the GL thread to keep frame times tiny.
     */
    fun uploadPending(maxPerFrame: Int = 3) {
        if (!bitmapsReady || uploadedMask == 0xFFF) return
        var uploaded = 0
        for (i in 0 until 12) {
            if ((uploadedMask and (1 shl i)) != 0) continue
            val bmp = pendingBitmaps[i] ?: continue
            textureIds[i] = upload(bmp)
            pendingBitmaps[i] = null
            uploadedMask = uploadedMask or (1 shl i)
            uploaded++
            if (uploaded >= maxPerFrame) break
        }
    }

    fun get(material: Int): Int = textureIds.getOrElse(material) { 0 }

    fun release() {
        GLES30.glDeleteTextures(textureIds.size, textureIds, 0)
        for (i in textureIds.indices) {
            textureIds[i] = 0
            pendingBitmaps[i]?.recycle()
            pendingBitmaps[i] = null
        }
        uploadedMask = 0
        bitmapsReady = false
    }

    private fun upload(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bitmap.recycle()
        return ids[0]
    }

    private fun makeSandGround(): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val rng = Random(42)
        val px = IntArray(s * s)
        for (y in 0 until s) {
            val wy = cos(y * 0.12) * 5.0
            for (x in 0 until s) {
                val wave = (sin(x * 0.16) * 6.0 + wy).toInt()
                val grain = rng.nextInt(-10, 11)
                val r = (204 + wave + grain).coerceIn(0, 255)
                val g = (176 + wave + grain).coerceIn(0, 255)
                val b = (132 + wave + grain).coerceIn(0, 255)
                px[y * s + x] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(px, 0, s, 0, 0, s, s)
        val c = Canvas(bmp)
        val p = Paint()
        p.color = Color.argb(42, 120, 96, 66)
        p.strokeWidth = 1.5f
        for (i in 0..4) {
            val v = i * 32f
            c.drawLine(0f, v, s.toFloat(), v, p)
            c.drawLine(v, 0f, v, s.toFloat(), p)
        }
        for (i in 0..35) {
            p.color = Color.argb(rng.nextInt(35, 80), 115, 92, 62)
            c.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 1.8f + 0.6f, p)
        }
        return bmp
    }

    private fun makeSandstoneBrick(): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Random(101)
        c.drawColor(Color.rgb(198, 168, 124))
        val p = Paint()
        val rows = 8
        val rowH = s / rows
        for (row in 0 until rows) {
            val offset = if (row % 2 == 0) 0 else 16
            for (col in -1..4) {
                val x = col * 32 + offset
                val y = row * rowH
                val tint = rng.nextInt(-18, 18)
                p.color = Color.rgb(
                    (198 + tint).coerceIn(0, 255),
                    (165 + tint).coerceIn(0, 255),
                    (120 + tint).coerceIn(0, 255)
                )
                c.drawRect((x + 1).toFloat(), (y + 1).toFloat(), (x + 31).toFloat(), (y + rowH - 1).toFloat(), p)
                p.color = Color.argb(40, 255, 240, 210)
                c.drawRect((x + 1).toFloat(), (y + 1).toFloat(), (x + 31).toFloat(), (y + 3).toFloat(), p)
                p.color = Color.argb(72, 92, 70, 44)
                c.drawRect((x + 1).toFloat(), (y + rowH - 3).toFloat(), (x + 31).toFloat(), (y + rowH - 1).toFloat(), p)
            }
        }
        for (i in 0..80) {
            p.color = Color.argb(rng.nextInt(15, 48), 95, 72, 46)
            val rx = rng.nextFloat() * s
            val ry = rng.nextFloat() * s
            c.drawRect(rx, ry, rx + 2.5f, ry + 2.5f, p)
        }
        return bmp
    }

    private fun makePlasterWall(): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Random(77)
        c.drawColor(Color.rgb(214, 192, 158))
        val p = Paint()
        for (i in 0..64) {
            val shade = rng.nextInt(-18, 16)
            p.color = Color.argb(
                42,
                (204 + shade).coerceIn(0, 255),
                (176 + shade).coerceIn(0, 255),
                (136 + shade).coerceIn(0, 255)
            )
            c.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 14f + 4f, p)
        }
        for (y in 90 until s) {
            val alpha = ((y - 90) / 38f * 65f).toInt()
            p.color = Color.argb(alpha, 128, 104, 72)
            c.drawLine(0f, y.toFloat(), s.toFloat(), y.toFloat(), p)
        }
        return bmp
    }

    private fun makeWoodCrate(): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Random(55)
        c.drawColor(Color.rgb(156, 114, 68))
        val p = Paint()
        for (i in 0 until 8) {
            val y = i * 16
            val shade = rng.nextInt(-14, 14)
            p.color = Color.rgb(158 + shade, 115 + shade, 68 + shade)
            c.drawRect(0f, (y + 1).toFloat(), s.toFloat(), (y + 15).toFloat(), p)
            p.color = Color.argb(90, 72, 46, 22)
            c.drawRect(0f, (y + 15).toFloat(), s.toFloat(), (y + 16).toFloat(), p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 11f
        p.color = Color.rgb(122, 86, 48)
        c.drawRect(5.5f, 5.5f, s - 5.5f, s - 5.5f, p)
        p.strokeWidth = 9f
        p.color = Color.rgb(112, 78, 42)
        c.drawLine(9f, 9f, s - 9f, s - 9f, p)
        p.style = Paint.Style.FILL
        p.color = Color.rgb(58, 62, 68)
        c.drawRect(0f, 0f, 11f, 11f, p)
        c.drawRect(s - 11f, 0f, s.toFloat(), 11f, p)
        c.drawRect(0f, s - 11f, 11f, s.toFloat(), p)
        c.drawRect(s - 11f, s - 11f, s.toFloat(), s.toFloat(), p)
        return bmp
    }

    private fun makeWoodDoor(): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Random(202)
        c.drawColor(Color.rgb(104, 72, 44))
        val p = Paint()
        for (i in 0 until 8) {
            val x = i * 16
            val shade = rng.nextInt(-10, 10)
            p.color = Color.rgb(112 + shade, 76 + shade, 45 + shade)
            c.drawRect((x + 1).toFloat(), 0f, (x + 15).toFloat(), s.toFloat(), p)
            p.color = Color.argb(110, 48, 30, 16)
            c.drawRect((x + 15).toFloat(), 0f, (x + 16).toFloat(), s.toFloat(), p)
        }
        p.color = Color.rgb(46, 50, 56)
        c.drawRect(0f, 18f, s.toFloat(), 29f, p)
        c.drawRect(0f, 99f, s.toFloat(), 110f, p)
        p.color = Color.rgb(122, 128, 136)
        for (i in 0 until 8) {
            c.drawCircle(8f + i * 16f, 23.5f, 2f, p)
            c.drawCircle(8f + i * 16f, 104.5f, 2f, p)
        }
        return bmp
    }

    private fun makeMetal(): Bitmap {
        val s = 64
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Random(303)
        c.drawColor(Color.rgb(92, 102, 114))
        val p = Paint()
        for (y in 0 until s) {
            val n = rng.nextInt(-8, 9)
            p.color = Color.rgb(92 + n, 102 + n, 114 + n)
            c.drawLine(0f, y.toFloat(), s.toFloat(), y.toFloat(), p)
        }
        p.color = Color.rgb(66, 74, 84)
        c.drawRect(0f, 0f, s.toFloat(), 3f, p)
        c.drawRect(0f, s - 3f, s.toFloat(), s.toFloat(), p)
        return bmp
    }

    private fun makeTunnelStone(): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Random(404)
        c.drawColor(Color.rgb(126, 114, 98))
        val p = Paint()
        for (row in 0 until 8) {
            val off = if (row % 2 == 0) 0 else 12
            for (col in -1..5) {
                val shade = rng.nextInt(-18, 18)
                p.color = Color.rgb(
                    (128 + shade).coerceIn(0, 255),
                    (116 + shade).coerceIn(0, 255),
                    (98 + shade).coerceIn(0, 255)
                )
                val x = col * 26 + off
                val y = row * 16
                c.drawRect((x + 1).toFloat(), (y + 1).toFloat(), (x + 25).toFloat(), (y + 15).toFloat(), p)
            }
        }
        return bmp
    }

    private fun makeBombSiteDecal(letter: String, sprayColor: Int): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(198, 172, 132))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.color = sprayColor
        c.drawRect(7f, 7f, s - 7f, s - 7f, p)
        p.style = Paint.Style.FILL
        p.textSize = 76f
        p.isFakeBoldText = true
        p.textAlign = Paint.Align.CENTER
        p.color = sprayColor
        c.drawText(letter, s * 0.5f, s * 0.69f, p)
        return bmp
    }

    private fun makeConcrete(): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Random(505)
        c.drawColor(Color.rgb(174, 158, 134))
        val p = Paint()
        for (i in 0..72) {
            val shade = rng.nextInt(-16, 16)
            p.color = Color.argb(65, 168 + shade, 152 + shade, 128 + shade)
            c.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 7f + 2f, p)
        }
        p.strokeWidth = 2f
        p.color = Color.argb(60, 100, 88, 72)
        c.drawLine(0f, 64f, s.toFloat(), 64f, p)
        c.drawLine(64f, 0f, 64f, s.toFloat(), p)
        return bmp
    }

    private fun makeCanopy(): Bitmap {
        val s = 64
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        for (i in 0 until 8) {
            p.color = if (i % 2 == 0) Color.rgb(154, 134, 98) else Color.rgb(120, 102, 74)
            c.drawRect((i * 8).toFloat(), 0f, (i * 8 + 8).toFloat(), s.toFloat(), p)
        }
        return bmp
    }

    private fun makeBlueBarrelCrate(): Bitmap {
        val s = 64
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(42, 86, 136))
        val p = Paint()
        p.color = Color.rgb(30, 62, 102)
        c.drawRect(0f, 12f, s.toFloat(), 19f, p)
        c.drawRect(0f, 45f, s.toFloat(), 52f, p)
        p.color = Color.rgb(198, 212, 228)
        c.drawRect(9f, 26f, s - 9f, 38f, p)
        return bmp
    }
}
