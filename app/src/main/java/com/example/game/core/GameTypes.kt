package com.example.game.core

import kotlin.math.sqrt

data class Vec3(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f
) {
    fun copyVec(): Vec3 = Vec3(x, y, z)
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz; return this
    }
    fun add(o: Vec3): Vec3 = Vec3(x + o.x, y + o.y, z + o.z)
    fun sub(o: Vec3): Vec3 = Vec3(x - o.x, y - o.y, z - o.z)
    fun scale(s: Float): Vec3 = Vec3(x * s, y * s, z * s)
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthXZ(): Float = sqrt(x * x + z * z)
    fun normalized(): Vec3 {
        val l = length()
        return if (l > 1e-5f) Vec3(x / l, y / l, z / l) else Vec3(0f, 0f, 0f)
    }
    fun distTo(o: Vec3): Float {
        val dx = x - o.x; val dy = y - o.y; val dz = z - o.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
    fun distXZTo(o: Vec3): Float {
        val dx = x - o.x; val dz = z - o.z
        return sqrt(dx * dx + dz * dz)
    }
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
}

data class AABB(
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
    val material: Int = MAT_SANDSTONE,
    val isRamp: Boolean = false,
    val rampAxis: Int = 0, // 0=none, 1=+X up, -1=-X up, 2=+Z up, -2=-Z up
    val isClimbable: Boolean = false,
    val blocksBullets: Boolean = true,
    val tag: String = ""
) {
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
    val centerZ: Float get() = (minZ + maxZ) * 0.5f
    val sizeX: Float get() = maxX - minX
    val sizeY: Float get() = maxY - minY
    val sizeZ: Float get() = maxZ - minZ

    fun containsXZ(x: Float, z: Float, margin: Float = 0f): Boolean =
        x >= minX - margin && x <= maxX + margin && z >= minZ - margin && z <= maxZ + margin

    fun rampHeightAt(x: Float, z: Float): Float {
        if (!isRamp) return maxY
        val t = when (rampAxis) {
            1 -> ((x - minX) / (maxX - minX).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            -1 -> ((maxX - x) / (maxX - minX).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            2 -> ((z - minZ) / (maxZ - minZ).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            -2 -> ((maxZ - z) / (maxZ - minZ).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            else -> 1f
        }
        return minY + t * (maxY - minY)
    }

    /**
     * Slab intersection test returning hit distance t >= 0, or -1f if missed.
     */
    fun intersectRay(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float): Float {
        var tmin = 0f
        var tmax = maxDist

        if (kotlin.math.abs(dx) < 1e-6f) {
            if (ox < minX || ox > maxX) return -1f
        } else {
            val inv = 1f / dx
            var t1 = (minX - ox) * inv
            var t2 = (maxX - ox) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tmin) tmin = t1
            if (t2 < tmax) tmax = t2
            if (tmin > tmax) return -1f
        }

        if (kotlin.math.abs(dy) < 1e-6f) {
            if (oy < minY || oy > maxY) return -1f
        } else {
            val inv = 1f / dy
            var t1 = (minY - oy) * inv
            var t2 = (maxY - oy) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tmin) tmin = t1
            if (t2 < tmax) tmax = t2
            if (tmin > tmax) return -1f
        }

        if (kotlin.math.abs(dz) < 1e-6f) {
            if (oz < minZ || oz > maxZ) return -1f
        } else {
            val inv = 1f / dz
            var t1 = (minZ - oz) * inv
            var t2 = (maxZ - oz) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tmin) tmin = t1
            if (t2 < tmax) tmax = t2
            if (tmin > tmax) return -1f
        }

        return if (tmin >= 0f && tmin <= maxDist) tmin else -1f
    }

    companion object {
        const val MAT_SAND_GROUND = 0
        const val MAT_SANDSTONE = 1
        const val MAT_PLASTER = 2
        const val MAT_WOOD_CRATE = 3
        const val MAT_WOOD_DOOR = 4
        const val MAT_METAL = 5
        const val MAT_TUNNEL_STONE = 6
        const val MAT_SITE_A = 7
        const val MAT_SITE_B = 8
        const val MAT_CONCRETE = 9
        const val MAT_CANOPY = 10
        const val MAT_BLUE_BARREL = 11
    }
}

enum class Team(val label: String, val shortLabel: String) {
    CT("Counter-Terrorists", "CT"),
    T("Terrorists", "T");

    fun enemy(): Team = if (this == CT) T else CT
}

enum class BotDifficulty(
    val label: String,
    val reactionTimeSec: Float,
    val aimErrorDeg: Float,
    val fireRateScale: Float,
    val headshotChance: Float,
    val moveSpeedScale: Float
) {
    EASY("Easy", 0.65f, 9.5f, 0.45f, 0.08f, 0.78f),
    NORMAL("Normal", 0.42f, 5.2f, 0.65f, 0.16f, 0.90f),
    HARD("Hard", 0.26f, 2.8f, 0.85f, 0.28f, 0.98f),
    EXPERT("Expert", 0.14f, 1.3f, 1.0f, 0.42f, 1.04f)
}

enum class GraphicsQuality(
    val label: String,
    val drawDistance: Float,
    val maxParticles: Int,
    val enableDynamicLights: Boolean,
    val enableSpecular: Boolean,
    val enableShadows: Boolean,
    val fogDensity: Float
) {
    ULTRA("Ultra", 165f, 420, true, true, true, 0.0042f),
    HIGH("High", 135f, 280, true, true, true, 0.0055f),
    MEDIUM("Medium", 105f, 160, false, true, true, 0.0072f),
    LOW("Low", 80f, 80, false, false, false, 0.0095f)
}

enum class RoundPhase {
    BUY,
    LIVE,
    BOMB_PLANTED,
    ROUND_END,
    MATCH_END
}

enum class BombState {
    CARRIED,
    DROPPED,
    PLANTED,
    DEFUSED,
    DETONATED
}

enum class GameMode {
    MENU,
    OFFLINE,
    LAN_HOST,
    LAN_CLIENT
}

enum class ScreenRoute {
    MAIN_MENU,
    OFFLINE_SETUP,
    LAN_LOBBY,
    IN_GAME,
    INVENTORY,
    CASES,
    SETTINGS
}

data class GameSettings(
    val playerName: String = "Operator",
    val graphicsQuality: GraphicsQuality = GraphicsQuality.ULTRA,
    val touchSensitivity: Float = 1.0f,
    val gyroEnabled: Boolean = false,
    val gyroSensitivity: Float = 1.1f,
    val hudScale: Float = 1.0f,
    val hudOpacity: Float = 0.88f,
    val masterVolume: Float = 0.85f,
    val sfxVolume: Float = 0.9f,
    val crosshairColorIdx: Int = 0, // 0=green, 1=cyan, 2=amber, 3=white, 4=red
    val crosshairGap: Float = 5f,
    val crosshairLength: Float = 8f,
    val autoFire: Boolean = false,
    val showFps: Boolean = true,
    val leftHandedHud: Boolean = false,
    val roundsToWin: Int = 8,
    val playerModelScale: Float = 1.0f // 0.85=Small, 1.0=Normal, 1.15=Large
) {
    companion object {
        const val PLAYER_SCALE_SMALL = 0.85f
        const val PLAYER_SCALE_NORMAL = 1.0f
        const val PLAYER_SCALE_LARGE = 1.15f
    }
}

fun normalizeAngleDeg(angle: Float): Float {
    var a = angle % 360f
    if (a > 180f) a -= 360f
    if (a < -180f) a += 360f
    return a
}

fun clamp(v: Float, min: Float, max: Float): Float =
    if (v < min) min else if (v > max) max else v

fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
