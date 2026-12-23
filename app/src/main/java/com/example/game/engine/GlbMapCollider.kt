package com.example.game.engine

import com.example.game.core.Vec3
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Spatial-hash triangle collision & Möller–Trumbore raycasting engine
 * generated directly from the real loaded Dust II GLB mesh geometry.
 */
class GlbMapCollider(scene: LoadedGlbScene, private val cellSize: Float = 4.0f) {
    val bounds: GlbWorldBounds = scene.bounds

    private class Tri(
        val x0: Float, val y0: Float, val z0: Float,
        val x1: Float, val y1: Float, val z1: Float,
        val x2: Float, val y2: Float, val z2: Float,
        val nx: Float, val ny: Float, val nz: Float,
        val minX: Float, val maxX: Float,
        val minY: Float, val maxY: Float,
        val minZ: Float, val maxZ: Float,
        val isWalkable: Boolean,
        val isCeiling: Boolean
    )

    private val grid = HashMap<Long, MutableList<Tri>>()
    val triangleCount: Int
    val walkableTriangleCount: Int
    val wallTriangleCount: Int

    init {
        var count = 0
        var walkCount = 0
        var wallCount = 0
        for (prim in scene.primitives) {
            if (prim.material.alphaMode == "BLEND") continue // skip glass/smoke decals for solid collision
            val v = prim.vertices
            val stride = Mesh.FLOATS_PER_VERTEX
            var i = 0
            while (i + stride * 3 <= v.size) {
                val x0 = v[i]; val y0 = v[i + 1]; val z0 = v[i + 2]
                val x1 = v[i + stride]; val y1 = v[i + stride + 1]; val z1 = v[i + stride + 2]
                val x2 = v[i + stride * 2]; val y2 = v[i + stride * 2 + 1]; val z2 = v[i + stride * 2 + 2]

                val e1x = x1 - x0; val e1y = y1 - y0; val e1z = z1 - z0
                val e2x = x2 - x0; val e2y = y2 - y0; val e2z = z2 - z0
                var nx = e1y * e2z - e1z * e2y
                var ny = e1z * e2x - e1x * e2z
                var nz = e1x * e2y - e1y * e2x
                val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
                if (len < 1e-4f) {
                    i += stride * 3
                    continue
                }
                nx /= len; ny /= len; nz /= len
                // Only upward-facing surfaces are walkable floors; downward-facing surfaces are ceilings!
                val walkable = ny >= 0.55f
                val ceiling = ny <= -0.55f

                val tMinX = min(x0, min(x1, x2))
                val tMaxX = max(x0, max(x1, x2))
                val tMinY = min(y0, min(y1, y2))
                val tMaxY = max(y0, max(y1, y2))
                val tMinZ = min(z0, min(z1, z2))
                val tMaxZ = max(z0, max(z1, z2))

                val tri = Tri(
                    x0, y0, z0, x1, y1, z1, x2, y2, z2,
                    nx, ny, nz, tMinX, tMaxX, tMinY, tMaxY, tMinZ, tMaxZ,
                    walkable, ceiling
                )
                val cx0 = cell(tMinX); val cx1 = cell(tMaxX)
                val cz0 = cell(tMinZ); val cz1 = cell(tMaxZ)
                for (cx in cx0..cx1) {
                    for (cz in cz0..cz1) {
                        val key = pack(cx, cz)
                        grid.getOrPut(key) { mutableListOf() }.add(tri)
                    }
                }
                count++
                if (walkable) walkCount++ else if (!ceiling) wallCount++
                i += stride * 3
            }
        }
        triangleCount = count
        walkableTriangleCount = walkCount
        wallTriangleCount = wallCount
    }

    /**
     * Resolves player capsule movement against real GLB walkable floors/ramps & vertical walls.
     */
    fun resolveMovement(pos: Vec3, radius: Float = 0.45f, playerHeight: Float = 1.72f): Float {
        pos.x = pos.x.coerceIn(bounds.minX + radius, bounds.maxX - radius)
        pos.z = pos.z.coerceIn(bounds.minZ + radius, bounds.maxZ - radius)

        var bestFloorY = Float.NEGATIVE_INFINITY
        val stepHeight = 0.72f
        val rSq = radius * radius
        val cx0 = cell(pos.x - radius); val cx1 = cell(pos.x + radius)
        val cz0 = cell(pos.z - radius); val cz1 = cell(pos.z + radius)

        // Pass 1: find walkable ground height directly under the player capsule
        for (cx in cx0..cx1) {
            for (cz in cz0..cz1) {
                val list = grid[pack(cx, cz)] ?: continue
                for (t in list) {
                    if (!t.isWalkable) continue
                    if (t.maxX < pos.x - 0.15f || t.minX > pos.x + 0.15f ||
                        t.maxZ < pos.z - 0.15f || t.minZ > pos.z + 0.15f
                    ) continue
                    val hitY = rayVerticalHit(t, pos.x, pos.z)
                    if (!hitY.isNaN() && hitY <= pos.y + stepHeight && hitY >= pos.y - 2.4f) {
                        if (hitY > bestFloorY) bestFloorY = hitY
                    }
                }
            }
        }

        // Pass 2: resolve horizontal collisions against vertical wall triangles using true 2D closest point
        val footY = if (bestFloorY.isFinite()) max(pos.y, bestFloorY) else pos.y
        for (cx in cx0..cx1) {
            for (cz in cz0..cz1) {
                val list = grid[pack(cx, cz)] ?: continue
                for (t in list) {
                    if (t.isWalkable || t.isCeiling) continue
                    if (t.maxX < pos.x - radius || t.minX > pos.x + radius ||
                        t.maxZ < pos.z - radius || t.minZ > pos.z + radius
                    ) continue
                    if (footY + playerHeight <= t.minY + 0.08f || footY + stepHeight >= t.maxY) continue

                    // Closest point on triangle projection in XZ plane
                    val (qpx, qpz) = closestPointOnTriangleXZ(pos.x, pos.z, t)
                    val dx = pos.x - qpx
                    val dz = pos.z - qpz
                    val dSq = dx * dx + dz * dz
                    if (dSq < rSq) {
                        val d = kotlin.math.sqrt(dSq)
                        val push = radius - d
                        if (d > 1e-4f) {
                            pos.x += (dx / d) * push
                            pos.z += (dz / d) * push
                        } else {
                            val nLen = kotlin.math.sqrt(t.nx * t.nx + t.nz * t.nz).coerceAtLeast(1e-4f)
                            pos.x += (t.nx / nLen) * radius
                            pos.z += (t.nz / nLen) * radius
                        }
                    }
                }
            }
        }

        pos.x = pos.x.coerceIn(bounds.minX + radius, bounds.maxX - radius)
        pos.z = pos.z.coerceIn(bounds.minZ + radius, bounds.maxZ - radius)
        return if (bestFloorY.isFinite()) bestFloorY else pos.y
    }

    /**
     * Samples the walkable floor closest to preferredY directly under (x, z),
     * avoiding snapping interior tunnel or CT Spawn points up onto overhead bridges.
     */
    fun findGroundY(x: Float, z: Float, preferredY: Float = Float.NaN): Float {
        val cx = cell(x); val cz = cell(z)
        val list = grid[pack(cx, cz)] ?: return if (preferredY.isFinite()) preferredY else bounds.minY
        var best = Float.NaN
        var bestScore = Float.POSITIVE_INFINITY
        for (t in list) {
            if (!t.isWalkable) continue
            val y = rayVerticalHit(t, x, z)
            if (y.isNaN()) continue
            val score = if (preferredY.isFinite()) abs(y - preferredY) else -y
            if (score < bestScore) {
                bestScore = score
                best = y
            }
        }
        return if (best.isFinite()) best else if (preferredY.isFinite()) preferredY else bounds.minY
    }

    /**
     * Returns true if there is an upward walkable floor at (x, z) near expectedY.
     */
    fun hasFloorAt(x: Float, z: Float, expectedY: Float, tolerance: Float = 1.6f): Boolean {
        val cx = cell(x); val cz = cell(z)
        val list = grid[pack(cx, cz)] ?: return false
        for (t in list) {
            if (!t.isWalkable) continue
            val y = rayVerticalHit(t, x, z)
            if (!y.isNaN() && abs(y - expectedY) <= tolerance) return true
        }
        return false
    }

    /**
     * Exact Möller–Trumbore ray-triangle intersection across spatial grid cells.
     */
    fun raycast(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float): Float {
        var nearest = maxDist
        val ex = ox + dx * maxDist
        val ez = oz + dz * maxDist
        val minCx = cell(min(ox, ex)); val maxCx = cell(max(ox, ex))
        val minCz = cell(min(oz, ez)); val maxCz = cell(max(oz, ez))

        for (cx in minCx..maxCx) {
            for (cz in minCz..maxCz) {
                val list = grid[pack(cx, cz)] ?: continue
                for (t in list) {
                    val dist = intersectRayTri(ox, oy, oz, dx, dy, dz, t, nearest)
                    if (dist >= 0f && dist < nearest) {
                        nearest = dist
                    }
                }
            }
        }
        return nearest
    }

    private fun closestPointOnTriangleXZ(px: Float, pz: Float, t: Tri): Pair<Float, Float> {
        // Test three edges in XZ and return closest point (handles thin vertical walls accurately)
        val p0 = closestPointOnSegmentXZ(px, pz, t.x0, t.z0, t.x1, t.z1)
        val p1 = closestPointOnSegmentXZ(px, pz, t.x1, t.z1, t.x2, t.z2)
        val p2 = closestPointOnSegmentXZ(px, pz, t.x2, t.z2, t.x0, t.z0)
        val d0 = (px - p0.first) * (px - p0.first) + (pz - p0.second) * (pz - p0.second)
        val d1 = (px - p1.first) * (px - p1.first) + (pz - p1.second) * (pz - p1.second)
        val d2 = (px - p2.first) * (px - p2.first) + (pz - p2.second) * (pz - p2.second)
        return when {
            d0 <= d1 && d0 <= d2 -> p0
            d1 <= d2 -> p1
            else -> p2
        }
    }

    private fun closestPointOnSegmentXZ(
        px: Float, pz: Float,
        ax: Float, az: Float,
        bx: Float, bz: Float
    ): Pair<Float, Float> {
        val abx = bx - ax
        val abz = bz - az
        val lenSq = abx * abx + abz * abz
        if (lenSq < 1e-6f) return Pair(ax, az)
        val u = (((px - ax) * abx + (pz - az) * abz) / lenSq).coerceIn(0f, 1f)
        return Pair(ax + abx * u, az + abz * u)
    }

    private fun rayVerticalHit(t: Tri, px: Float, pz: Float): Float {
        val denom = (t.z1 - t.z2) * (t.x0 - t.x2) + (t.x2 - t.x1) * (t.z0 - t.z2)
        if (abs(denom) < 1e-6f) return Float.NaN
        val w0 = ((t.z1 - t.z2) * (px - t.x2) + (t.x2 - t.x1) * (pz - t.z2)) / denom
        val w1 = ((t.z2 - t.z0) * (px - t.x2) + (t.x0 - t.x2) * (pz - t.z2)) / denom
        val w2 = 1f - w0 - w1
        return if (w0 >= -0.02f && w1 >= -0.02f && w2 >= -0.02f) {
            w0 * t.y0 + w1 * t.y1 + w2 * t.y2
        } else Float.NaN
    }

    private fun intersectRayTri(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        tr: Tri, maxDist: Float
    ): Float {
        val e1x = tr.x1 - tr.x0; val e1y = tr.y1 - tr.y0; val e1z = tr.z1 - tr.z0
        val e2x = tr.x2 - tr.x0; val e2y = tr.y2 - tr.y0; val e2z = tr.z2 - tr.z0
        val hx = dy * e2z - dz * e2y
        val hy = dz * e2x - dx * e2z
        val hz = dx * e2y - dy * e2x
        val a = e1x * hx + e1y * hy + e1z * hz
        if (abs(a) < 1e-6f) return -1f
        val f = 1f / a
        val sx = ox - tr.x0; val sy = oy - tr.y0; val sz = oz - tr.z0
        val u = f * (sx * hx + sy * hy + sz * hz)
        if (u < 0f || u > 1f) return -1f
        val qx = sy * e1z - sz * e1y
        val qy = sz * e1x - sx * e1z
        val qz = sx * e1y - sy * e1x
        val v = f * (dx * qx + dy * qy + dz * qz)
        if (v < 0f || u + v > 1f) return -1f
        val t = f * (e2x * qx + e2y * qy + e2z * qz)
        return if (t > 0.01f && t <= maxDist) t else -1f
    }

    private fun cell(v: Float): Int = floor(v / cellSize).toInt()
    private fun pack(cx: Int, cz: Int): Long = (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)
}
