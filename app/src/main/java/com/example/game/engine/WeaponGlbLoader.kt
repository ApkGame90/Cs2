package com.example.game.engine

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import com.example.game.core.Vec3
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class WeaponAnimClip(val gltfName: String, val loops: Boolean) {
    IDLE("firstperson_idle", true),
    DRAW("firstperson_draw", false),
    SHOOT("firstperson_shoot1", false),
    RELOAD("firstperson_reload", false),
    INSPECT("firstperson_lookat01", false)
}

data class WeaponNodeData(
    val index: Int,
    val name: String,
    val parentNodeIndex: Int,
    val restTranslation: FloatArray, // 3
    val restRotation: FloatArray,    // 4 (x, y, z, w)
    val restScale: FloatArray        // 3
)

data class WeaponAnimTrack(
    val jointIndex: Int,
    val path: String, // "translation", "rotation", or "scale"
    val times: FloatArray,
    val values: FloatArray
)

data class WeaponAnimData(
    val name: String,
    val durationSec: Float,
    val tracks: List<WeaponAnimTrack>
)

data class LoadedWeaponGlb(
    val weaponId: String,
    val assetPath: String,
    /**
     * Interleaved 20 floats/vertex:
     * pos(3) + normal(3) + uv(2) + tangent(4) + joints(4) + weights(4)
     */
    val vertices: FloatArray,
    val indices: IntArray,
    val vertexCount: Int,
    val triangleCount: Int,
    val minX: Float, val minY: Float, val minZ: Float,
    val maxX: Float, val maxY: Float, val maxZ: Float,
    val gripPivot: Vec3,
    val muzzleLocalPos: Vec3,
    val jointCount: Int,
    val jointParentIndices: IntArray, // parent joint index or -1 for rootJoint
    val jointNames: List<String>,
    val jointRestT: FloatArray,       // jointCount * 3
    val jointRestR: FloatArray,       // jointCount * 4
    val jointRestS: FloatArray,       // jointCount * 3
    val skinRootMatrix: FloatArray,   // 16 floats: combined transform above rootJoint (e.g. 0.0254 inch->m)
    val inverseBindMatrices: FloatArray, // jointCount * 16
    val rootHandJointIdx: Int,        // weapon_hand_r_* joint index
    val clips: Map<String, WeaponAnimData>,
    val baseColorBytes: ByteArray?,
    val metalRoughAoBytes: ByteArray?,
    val normalBytes: ByteArray?,
    val materialName: String,
    val hasVertexTangents: Boolean
) {
    val lengthZ: Float get() = maxZ - minZ
    val heightY: Float get() = maxY - minY
    val widthX: Float get() = maxX - minX
}

/**
 * GPU-uploaded rigged PBR weapon mesh with 32-bit element indices and 3 PBR textures:
 * albedo (baseColor), packed metallic/roughness/AO, and tangent-space normal map.
 */
class WeaponGlbGpuAsset(val data: LoadedWeaponGlb) {
    private var vaoId = 0
    private var vboId = 0
    private var eboId = 0
    var baseColorTexId = 0
    var metalRoughAoTexId = 0
    var normalTexId = 0
    var uploadStage = 0 // 0=pending, 1=mesh+albedo, 2=+mrAO, 3=+normal (complete)
    val isReady: Boolean get() = uploadStage >= 3 && vaoId != 0

    fun uploadNextStep(maxTexDim: Int): Boolean {
        when (uploadStage) {
            0 -> {
                uploadMesh()
                baseColorTexId = WeaponGlbLoader.uploadTextureBytes(data.baseColorBytes, maxTexDim)
                uploadStage = 1
            }
            1 -> {
                metalRoughAoTexId = WeaponGlbLoader.uploadTextureBytes(data.metalRoughAoBytes, maxTexDim)
                uploadStage = 2
            }
            2 -> {
                normalTexId = WeaponGlbLoader.uploadTextureBytes(data.normalBytes, maxTexDim)
                uploadStage = 3
            }
        }
        return isReady
    }

    private fun uploadMesh() {
        if (vaoId != 0) return
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vaoId = vaos[0]
        vboId = bufs[0]
        eboId = bufs[1]

        val vBuf = ByteBuffer.allocateDirect(data.vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { put(data.vertices); position(0) }
        val iBuf = ByteBuffer.allocateDirect(data.indices.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer()
            .apply { put(data.indices); position(0) }

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vBuf.capacity() * 4, vBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, eboId)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, iBuf.capacity() * 4, iBuf, GLES30.GL_STATIC_DRAW)

        val stride = WeaponGlbLoader.FLOATS_PER_VERTEX * 4
        // 0: position (vec3)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        // 1: normal (vec3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        // 2: uv (vec2)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        // 3: tangent (vec4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 8 * 4)
        // 4: joints (vec4)
        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, stride, 12 * 4)
        // 5: weights (vec4)
        GLES30.glEnableVertexAttribArray(5)
        GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, stride, 16 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        if (vaoId == 0) return
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, data.indices.size, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vboId != 0) GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
        if (eboId != 0) GLES30.glDeleteBuffers(1, intArrayOf(eboId), 0)
        if (vaoId != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        if (baseColorTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(baseColorTexId), 0)
        if (metalRoughAoTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(metalRoughAoTexId), 0)
        if (normalTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(normalTexId), 0)
        vaoId = 0; vboId = 0; eboId = 0
        baseColorTexId = 0; metalRoughAoTexId = 0; normalTexId = 0
        uploadStage = 0
    }
}

/**
 * Zero-allocation skeletal pose evaluator for rigged CS2 weapon GLBs.
 * Handles Source 2 inch->meter skinRootMatrix and keeps weapon_hand_r anchored at rest pose
 * so the real moving child bones (magazine, bolt, bolt_rail, bolt_action, trigger) animate
 * seamlessly without CS2's firstperson camera offset shifting the gun off-screen.
 */
class WeaponPoseEvaluator(maxBones: Int = 8) {
    private val localT = FloatArray(maxBones * 3)
    private val localR = FloatArray(maxBones * 4)
    private val localS = FloatArray(maxBones * 3)
    private val localMat = FloatArray(16)
    private val globalMats = FloatArray(maxBones * 16)
    private val tmpMat = FloatArray(16)
    private val tmpMat2 = FloatArray(16)

    val skinMatrices = FloatArray(maxBones * 16)

    init {
        for (i in 0 until maxBones) {
            Matrix.setIdentityM(skinMatrices, i * 16)
        }
    }

    /**
     * Evaluates the rest pose (guaranteed exact identity skin matrices when skinRootMatrix is applied).
     */
    fun evaluateRest(weapon: LoadedWeaponGlb) {
        evaluateClip(weapon, null, 0f, anchorRootHand = true)
    }

    /**
     * Evaluates a named animation clip at [timeSec].
     * When [anchorRootHand] is true, joint `rootHandJointIdx` stays at its bind-rest TRS
     * while all mechanical child parts (clip, bolt, bolt rail, bolt action, trigger) animate
     * with their exact authentic glTF keyframes.
     */
    fun evaluateClip(
        weapon: LoadedWeaponGlb,
        clip: WeaponAnimClip?,
        timeSec: Float,
        anchorRootHand: Boolean = true
    ) {
        val jCount = weapon.jointCount.coerceAtMost(8)

        // Reset to exact bind rest TRS
        for (j in 0 until jCount) {
            localT[j * 3]     = weapon.jointRestT[j * 3]
            localT[j * 3 + 1] = weapon.jointRestT[j * 3 + 1]
            localT[j * 3 + 2] = weapon.jointRestT[j * 3 + 2]
            localR[j * 4]     = weapon.jointRestR[j * 4]
            localR[j * 4 + 1] = weapon.jointRestR[j * 4 + 1]
            localR[j * 4 + 2] = weapon.jointRestR[j * 4 + 2]
            localR[j * 4 + 3] = weapon.jointRestR[j * 4 + 3]
            localS[j * 3]     = weapon.jointRestS[j * 3]
            localS[j * 3 + 1] = weapon.jointRestS[j * 3 + 1]
            localS[j * 3 + 2] = weapon.jointRestS[j * 3 + 2]
        }

        val animData = clip?.let { weapon.clips[it.gltfName] }
        if (animData != null) {
            val dur = animData.durationSec.coerceAtLeast(0.001f)
            val t = if (clip.loops) {
                val m = timeSec % dur
                if (m < 0f) m + dur else m
            } else {
                timeSec.coerceIn(0f, dur)
            }

            for (track in animData.tracks) {
                val j = track.jointIndex
                if (j !in 0 until jCount) continue
                // Keep weapon_hand_r anchored cleanly at rest so CS2 viewmodel offset doesn't shift the gun away
                if (anchorRootHand && j == weapon.rootHandJointIdx) continue

                val times = track.times
                val n = times.size
                if (n == 0) continue

                var k0 = 0
                while (k0 < n - 1 && times[k0 + 1] <= t) k0++
                val k1 = (k0 + 1).coerceAtMost(n - 1)
                val span = times[k1] - times[k0]
                val f = if (span > 1e-6f) ((t - times[k0]) / span).coerceIn(0f, 1f) else 0f

                when (track.path) {
                    "translation" -> {
                        val i0 = k0 * 3; val i1 = k1 * 3
                        val v = track.values
                        if (i1 + 2 < v.size) {
                            localT[j * 3]     = v[i0]     + (v[i1]     - v[i0])     * f
                            localT[j * 3 + 1] = v[i0 + 1] + (v[i1 + 1] - v[i0 + 1]) * f
                            localT[j * 3 + 2] = v[i0 + 2] + (v[i1 + 2] - v[i0 + 2]) * f
                        }
                    }
                    "rotation" -> {
                        val i0 = k0 * 4; val i1 = k1 * 4
                        val v = track.values
                        if (i1 + 3 < v.size) {
                            slerpInto(
                                v[i0], v[i0 + 1], v[i0 + 2], v[i0 + 3],
                                v[i1], v[i1 + 1], v[i1 + 2], v[i1 + 3],
                                f, localR, j * 4
                            )
                        }
                    }
                    "scale" -> {
                        val i0 = k0 * 3; val i1 = k1 * 3
                        val v = track.values
                        if (i1 + 2 < v.size) {
                            localS[j * 3]     = v[i0]     + (v[i1]     - v[i0])     * f
                            localS[j * 3 + 1] = v[i0 + 1] + (v[i1 + 1] - v[i0 + 1]) * f
                            localS[j * 3 + 2] = v[i0 + 2] + (v[i1 + 2] - v[i0 + 2]) * f
                        }
                    }
                }
            }
        }

        // Accumulate hierarchical matrices including skinRootMatrix (0.0254 inch->m conversion)
        for (j in 0 until jCount) {
            composeTRS(
                localT[j * 3], localT[j * 3 + 1], localT[j * 3 + 2],
                localR[j * 4], localR[j * 4 + 1], localR[j * 4 + 2], localR[j * 4 + 3],
                localS[j * 3], localS[j * 3 + 1], localS[j * 3 + 2],
                localMat
            )
            val p = weapon.jointParentIndices[j]
            val gOff = j * 16
            if (p in 0 until jCount) {
                mulMat4(globalMats, p * 16, localMat, 0, tmpMat)
            } else {
                mulMat4(weapon.skinRootMatrix, 0, localMat, 0, tmpMat)
            }
            System.arraycopy(tmpMat, 0, globalMats, gOff, 16)

            mulMat4(globalMats, gOff, weapon.inverseBindMatrices, gOff, tmpMat2)
            System.arraycopy(tmpMat2, 0, skinMatrices, gOff, 16)
        }
    }

    private fun slerpInto(
        ax: Float, ay: Float, az: Float, aw: Float,
        bxIn: Float, byIn: Float, bzIn: Float, bwIn: Float,
        t: Float, out: FloatArray, off: Int
    ) {
        var bx = bxIn; var by = byIn; var bz = bzIn; var bw = bwIn
        var dot = ax * bx + ay * by + az * bz + aw * bw
        if (dot < 0f) {
            dot = -dot; bx = -bx; by = -by; bz = -bz; bw = -bw
        }
        val rx: Float; val ry: Float; val rz: Float; val rw: Float
        if (dot > 0.9995f) {
            rx = ax + (bx - ax) * t
            ry = ay + (by - ay) * t
            rz = az + (bz - az) * t
            rw = aw + (bw - aw) * t
        } else {
            val theta0 = acos(dot.coerceIn(-1f, 1f))
            val sin0 = sin(theta0)
            val s0 = sin((1f - t) * theta0) / sin0
            val s1 = sin(t * theta0) / sin0
            rx = ax * s0 + bx * s1
            ry = ay * s0 + by * s1
            rz = az * s0 + bz * s1
            rw = aw * s0 + bw * s1
        }
        val len = sqrt(rx * rx + ry * ry + rz * rz + rw * rw).coerceAtLeast(1e-6f)
        out[off]     = rx / len
        out[off + 1] = ry / len
        out[off + 2] = rz / len
        out[off + 3] = rw / len
    }

    private fun composeTRS(
        tx: Float, ty: Float, tz: Float,
        qx: Float, qy: Float, qz: Float, qw: Float,
        sx: Float, sy: Float, sz: Float,
        m: FloatArray
    ) {
        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz

        m[0]  = (1f - 2f * (yy + zz)) * sx
        m[1]  = (2f * (xy + wz)) * sx
        m[2]  = (2f * (xz - wy)) * sx
        m[3]  = 0f

        m[4]  = (2f * (xy - wz)) * sy
        m[5]  = (1f - 2f * (xx + zz)) * sy
        m[6]  = (2f * (yz + wx)) * sy
        m[7]  = 0f

        m[8]  = (2f * (xz + wy)) * sz
        m[9]  = (2f * (yz - wx)) * sz
        m[10] = (1f - 2f * (xx + yy)) * sz
        m[11] = 0f

        m[12] = tx
        m[13] = ty
        m[14] = tz
        m[15] = 1f
    }

    private fun mulMat4(a: FloatArray, aOff: Int, b: FloatArray, bOff: Int, out: FloatArray) {
        for (col in 0..3) {
            val c4 = col * 4
            val b0 = b[bOff + c4]
            val b1 = b[bOff + c4 + 1]
            val b2 = b[bOff + c4 + 2]
            val b3 = b[bOff + c4 + 3]
            out[c4]     = a[aOff]     * b0 + a[aOff + 4] * b1 + a[aOff + 8]  * b2 + a[aOff + 12] * b3
            out[c4 + 1] = a[aOff + 1] * b0 + a[aOff + 5] * b1 + a[aOff + 9]  * b2 + a[aOff + 13] * b3
            out[c4 + 2] = a[aOff + 2] * b0 + a[aOff + 6] * b1 + a[aOff + 10] * b2 + a[aOff + 14] * b3
            out[c4 + 3] = a[aOff + 3] * b0 + a[aOff + 7] * b1 + a[aOff + 11] * b2 + a[aOff + 15] * b3
        }
    }
}

/**
 * Pure-Kotlin loader for real CS2 rigged PBR weapon GLBs (AK-47, M4A4, AWP).
 * Preserves original geometry, UVs, normals, tangents, PBR textures (albedo, metallic/roughness/AO,
 * normal map), bone weights, and authentic Source 2 reload/draw/shoot/inspect animations.
 */
object WeaponGlbLoader {
    private const val TAG = "WeaponGlbLoader"
    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942
    const val FLOATS_PER_VERTEX = 20

    val RIFLE_GLB_PATHS: Map<String, String> = linkedMapOf(
        "ak47" to "models/weapons/rifles/ak47.glb",
        "m4a4" to "models/weapons/rifles/m4a4.glb",
        "awp"  to "models/weapons/rifles/awp.glb"
    )

    fun hasGlb(weaponId: String): Boolean = weaponId in RIFLE_GLB_PATHS

    fun loadFromAssets(assets: AssetManager, weaponId: String): LoadedWeaponGlb {
        val path = RIFLE_GLB_PATHS[weaponId]
            ?: error("No GLB registered for weapon '$weaponId'")
        assets.open(path).use { stream ->
            return parseGlbBytes(stream.readBytes(), weaponId, path)
        }
    }

    fun parseGlbBytes(bytes: ByteArray, weaponId: String, sourcePath: String): LoadedWeaponGlb {
        require(bytes.size >= 20) { "Weapon GLB too small: $sourcePath" }
        val hdr = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(hdr.int == GLB_MAGIC) { "Invalid GLB magic in $sourcePath" }
        val version = hdr.int
        require(version == 2) { "Unsupported glTF version $version in $sourcePath" }
        val totalLen = hdr.int.coerceAtMost(bytes.size)

        var off = 12
        var jsonStr: String? = null
        var binOff = 0
        var binLen = 0
        while (off + 8 <= totalLen) {
            hdr.position(off)
            val chunkLen = hdr.int
            val chunkType = hdr.int
            val dataStart = off + 8
            if (chunkLen < 0 || dataStart + chunkLen > bytes.size) break
            if (chunkType == CHUNK_JSON) {
                jsonStr = String(bytes, dataStart, chunkLen, Charsets.UTF_8).trimEnd('\u0000', ' ')
            } else if (chunkType == CHUNK_BIN) {
                binOff = dataStart
                binLen = chunkLen
            }
            off = dataStart + chunkLen
        }
        requireNotNull(jsonStr) { "Missing JSON chunk in $sourcePath" }
        val root = JSONObject(jsonStr)
        val bin = ByteBuffer.wrap(bytes, binOff, binLen).slice().order(ByteOrder.LITTLE_ENDIAN)
        val bufferViews = root.getJSONArray("bufferViews")
        val accessors = root.getJSONArray("accessors")
        val nodesArr = root.getJSONArray("nodes")

        fun readFloats(accIdx: Int): FloatArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val comps = when (acc.getString("type")) {
                "SCALAR" -> 1; "VEC2" -> 2; "VEC3" -> 3; "VEC4" -> 4; "MAT4" -> 16
                else -> 1
            }
            val defaultStride = comps * 4
            val stride = bv.optInt("byteStride", defaultStride).takeIf { it > 0 } ?: defaultStride
            val base = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = FloatArray(count * comps)
            for (i in 0 until count) {
                val p = base + i * stride
                for (c in 0 until comps) {
                    if (p + c * 4 + 4 <= bin.capacity()) {
                        out[i * comps + c] = bin.getFloat(p + c * 4)
                    }
                }
            }
            return out
        }

        fun readJoints(accIdx: Int): FloatArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val compType = acc.getInt("componentType")
            val compSize = when (compType) { 5121 -> 1; 5123 -> 2; else -> 4 }
            val defaultStride = compSize * 4
            val stride = bv.optInt("byteStride", defaultStride).takeIf { it > 0 } ?: defaultStride
            val base = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = FloatArray(count * 4)
            for (i in 0 until count) {
                val p = base + i * stride
                for (c in 0 until 4) {
                    out[i * 4 + c] = when (compType) {
                        5121 -> (bin.get(p + c).toInt() and 0xFF).toFloat()
                        5123 -> (bin.getShort(p + c * 2).toInt() and 0xFFFF).toFloat()
                        else -> bin.getFloat(p + c * 4)
                    }
                }
            }
            return out
        }

        fun readIndices(accIdx: Int): IntArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val compType = acc.getInt("componentType")
            val compSize = when (compType) { 5121 -> 1; 5123 -> 2; 5125 -> 4; else -> 2 }
            val base = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = IntArray(count)
            for (i in 0 until count) {
                val p = base + i * compSize
                out[i] = when (compType) {
                    5121 -> bin.get(p).toInt() and 0xFF
                    5123 -> bin.getShort(p).toInt() and 0xFFFF
                    5125 -> bin.getInt(p)
                    else -> 0
                }
            }
            return out
        }

        // 1. Parse full node hierarchy so we capture skinRootMatrix (Sketchfab_model -> vmdl_c 0.0254 inch->m scale)
        val parents = IntArray(nodesArr.length()) { -1 }
        for (i in 0 until nodesArr.length()) {
            val ch = nodesArr.getJSONObject(i).optJSONArray("children") ?: continue
            for (k in 0 until ch.length()) {
                val ci = ch.getInt(k)
                if (ci in parents.indices) parents[ci] = i
            }
        }
        val nodes = ArrayList<WeaponNodeData>(nodesArr.length())
        val nodeLocalMats = Array(nodesArr.length()) { FloatArray(16).also { Matrix.setIdentityM(it, 0) } }
        for (i in 0 until nodesArr.length()) {
            val n = nodesArr.getJSONObject(i)
            val name = n.optString("name", "node_$i")
            val tA = n.optJSONArray("translation")
            val rA = n.optJSONArray("rotation")
            val sA = n.optJSONArray("scale")
            val t = if (tA != null) floatArrayOf(tA.getDouble(0).toFloat(), tA.getDouble(1).toFloat(), tA.getDouble(2).toFloat()) else floatArrayOf(0f, 0f, 0f)
            val r = if (rA != null) floatArrayOf(rA.getDouble(0).toFloat(), rA.getDouble(1).toFloat(), rA.getDouble(2).toFloat(), rA.getDouble(3).toFloat()) else floatArrayOf(0f, 0f, 0f, 1f)
            val s = if (sA != null) floatArrayOf(sA.getDouble(0).toFloat(), sA.getDouble(1).toFloat(), sA.getDouble(2).toFloat()) else floatArrayOf(1f, 1f, 1f)
            nodes.add(WeaponNodeData(i, name, parents[i], t, r, s))

            val lm = nodeLocalMats[i]
            if (n.has("matrix")) {
                val mA = n.getJSONArray("matrix")
                for (k in 0 until 16) lm[k] = mA.getDouble(k).toFloat()
            } else {
                buildTrs(t, r, s, lm)
            }
        }

        // 2. Parse skin & joints
        val skinObj = root.getJSONArray("skins").getJSONObject(0)
        val jArr = skinObj.getJSONArray("joints")
        val jointCount = jArr.length()
        val jointNodeIndices = IntArray(jointCount) { jArr.getInt(it) }
        val nodeToJoint = HashMap<Int, Int>(jointCount * 2)
        jointNodeIndices.forEachIndexed { ji, ni -> nodeToJoint[ni] = ji }

        val jointParentIndices = IntArray(jointCount) { ji ->
            val pNode = parents[jointNodeIndices[ji]]
            nodeToJoint[pNode] ?: -1
        }
        val jointNames = jointNodeIndices.map { nodes[it].name }
        val jointRestT = FloatArray(jointCount * 3)
        val jointRestR = FloatArray(jointCount * 4)
        val jointRestS = FloatArray(jointCount * 3)
        for (ji in 0 until jointCount) {
            val nd = nodes[jointNodeIndices[ji]]
            System.arraycopy(nd.restTranslation, 0, jointRestT, ji * 3, 3)
            System.arraycopy(nd.restRotation, 0, jointRestR, ji * 4, 4)
            System.arraycopy(nd.restScale, 0, jointRestS, ji * 3, 3)
        }
        val rootHandJointIdx = jointNames.indexOfFirst { it.contains("weapon_hand_r", ignoreCase = true) }.coerceAtLeast(0)
        val triggerJointIdx = jointNames.indexOfFirst { it.contains("trigger", ignoreCase = true) }

        // Compute combined ancestor transform above rootJoint (contains exact 0.0254 inch->m scale + Source2 axis rotation)
        val rootNodeIdx = jointNodeIndices[0]
        val ancestorChain = mutableListOf<Int>()
        var cur = parents[rootNodeIdx]
        while (cur >= 0) {
            ancestorChain.add(cur)
            cur = parents[cur]
        }
        val skinRootMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
        val tmpM = FloatArray(16)
        for (ni in ancestorChain.asReversed()) {
            Matrix.multiplyMM(tmpM, 0, skinRootMatrix, 0, nodeLocalMats[ni], 0)
            System.arraycopy(tmpM, 0, skinRootMatrix, 0, 16)
        }

        val ibm = readFloats(skinObj.getInt("inverseBindMatrices"))

        // 3. Parse mesh primitive (preserving POSITION, NORMAL, TEXCOORD_0, TANGENT, JOINTS_0, WEIGHTS_0)
        val meshObj = root.getJSONArray("meshes").getJSONObject(0)
        val prim = meshObj.getJSONArray("primitives").getJSONObject(0)
        val attrs = prim.getJSONObject("attributes")
        val pos = readFloats(attrs.getInt("POSITION"))
        val norm = if (attrs.has("NORMAL")) readFloats(attrs.getInt("NORMAL")) else FloatArray(pos.size)
        val uv = if (attrs.has("TEXCOORD_0")) readFloats(attrs.getInt("TEXCOORD_0")) else FloatArray((pos.size / 3) * 2)
        val hasTangents = attrs.has("TANGENT")
        val tangents = if (hasTangents) readFloats(attrs.getInt("TANGENT")) else null
        val joints = if (attrs.has("JOINTS_0")) readJoints(attrs.getInt("JOINTS_0")) else FloatArray((pos.size / 3) * 4)
        val weights = if (attrs.has("WEIGHTS_0")) readFloats(attrs.getInt("WEIGHTS_0")) else FloatArray((pos.size / 3) * 4)
        val indices = if (prim.has("indices")) readIndices(prim.getInt("indices")) else IntArray(pos.size / 3) { it }

        val vCount = pos.size / 3
        val interleaved = FloatArray(vCount * FLOATS_PER_VERTEX)
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY

        var trigSumX = 0f; var trigSumY = 0f; var trigSumZ = 0f; var trigCount = 0

        for (v in 0 until vCount) {
            val px = pos[v * 3]; val py = pos[v * 3 + 1]; val pz = pos[v * 3 + 2]
            if (px < minX) minX = px; if (py < minY) minY = py; if (pz < minZ) minZ = pz
            if (px > maxX) maxX = px; if (py > maxY) maxY = py; if (pz > maxZ) maxZ = pz

            val nx = norm[v * 3]; val ny = norm[v * 3 + 1]; val nz = norm[v * 3 + 2]
            val u = uv[v * 2]; val vt = uv[v * 2 + 1]

            // Fallback orthogonal tangent if GLB didn't supply TANGENT
            val tx: Float; val ty: Float; val tz: Float; val tw: Float
            if (tangents != null && v * 4 + 3 < tangents.size) {
                tx = tangents[v * 4]; ty = tangents[v * 4 + 1]; tz = tangents[v * 4 + 2]; tw = tangents[v * 4 + 3]
            } else {
                val upX = if (abs(ny) < 0.9f) 0f else 1f
                val upY = if (abs(ny) < 0.9f) 1f else 0f
                var cx = upY * nz
                var cy = -upX * nz
                var cz = upX * ny - upY * nx
                val cl = sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-5f)
                tx = cx / cl; ty = cy / cl; tz = cz / cl; tw = 1f
            }

            val j0 = joints[v * 4]; val j1 = joints[v * 4 + 1]; val j2 = joints[v * 4 + 2]; val j3 = joints[v * 4 + 3]
            val w0 = weights[v * 4]; val w1 = weights[v * 4 + 1]; val w2 = weights[v * 4 + 2]; val w3 = weights[v * 4 + 3]

            // Track trigger centroid for automatic ergonomic grip pivot
            if (triggerJointIdx >= 0) {
                val domJ = when {
                    w0 >= w1 && w0 >= w2 && w0 >= w3 -> j0.toInt()
                    w1 >= w2 && w1 >= w3 -> j1.toInt()
                    w2 >= w3 -> j2.toInt()
                    else -> j3.toInt()
                }
                if (domJ == triggerJointIdx) {
                    trigSumX += px; trigSumY += py; trigSumZ += pz; trigCount++
                }
            }

            val o = v * FLOATS_PER_VERTEX
            interleaved[o] = px; interleaved[o + 1] = py; interleaved[o + 2] = pz
            interleaved[o + 3] = nx; interleaved[o + 4] = ny; interleaved[o + 5] = nz
            interleaved[o + 6] = u; interleaved[o + 7] = vt
            interleaved[o + 8] = tx; interleaved[o + 9] = ty; interleaved[o + 10] = tz; interleaved[o + 11] = tw
            interleaved[o + 12] = j0; interleaved[o + 13] = j1; interleaved[o + 14] = j2; interleaved[o + 15] = j3
            interleaved[o + 16] = w0; interleaved[o + 17] = w1; interleaved[o + 18] = w2; interleaved[o + 19] = w3
        }

        // Compute ergonomic grip pivot slightly above the trigger so recoil/inspect/3rd-person rotate naturally
        val gripPivot = if (trigCount > 0) {
            Vec3(
                (trigSumX / trigCount),
                (trigSumY / trigCount) + 0.048f,
                (trigSumZ / trigCount) + 0.03f
            )
        } else {
            Vec3((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.42f)
        }
        val muzzleLocal = Vec3(0f, maxY - 0.04f, maxZ)

        // 4. Parse PBR material texture slots (baseColor, metallicRoughness+AO, normal)
        val matsArr = root.optJSONArray("materials") ?: JSONArray()
        val texArr = root.optJSONArray("textures") ?: JSONArray()
        val imgsArr = root.optJSONArray("images") ?: JSONArray()

        fun extractImageBytes(texIdx: Int): ByteArray? {
            if (texIdx !in 0 until texArr.length()) return null
            val imgIdx = texArr.getJSONObject(texIdx).optInt("source", -1)
            if (imgIdx !in 0 until imgsArr.length()) return null
            val imgObj = imgsArr.getJSONObject(imgIdx)
            val bvIdx = imgObj.optInt("bufferView", -1)
            if (bvIdx !in 0 until bufferViews.length()) return null
            val bv = bufferViews.getJSONObject(bvIdx)
            val start = binOff + bv.optInt("byteOffset", 0)
            val len = bv.getInt("byteLength")
            return if (start >= 0 && start + len <= bytes.size) bytes.copyOfRange(start, start + len) else null
        }

        var matName = weaponId
        var baseColorBytes: ByteArray? = null
        var mrAoBytes: ByteArray? = null
        var normalBytes: ByteArray? = null
        if (matsArr.length() > 0) {
            val mat = matsArr.getJSONObject(0)
            matName = mat.optString("name", weaponId)
            val pbr = mat.optJSONObject("pbrMetallicRoughness")
            pbr?.optJSONObject("baseColorTexture")?.optInt("index", -1)?.let { baseColorBytes = extractImageBytes(it) }
            pbr?.optJSONObject("metallicRoughnessTexture")?.optInt("index", -1)?.let { mrAoBytes = extractImageBytes(it) }
            if (mrAoBytes == null) {
                mat.optJSONObject("occlusionTexture")?.optInt("index", -1)?.let { mrAoBytes = extractImageBytes(it) }
            }
            mat.optJSONObject("normalTexture")?.optInt("index", -1)?.let { normalBytes = extractImageBytes(it) }
        }

        // 5. Parse authentic firstperson_* animations targeting the weapon's own joints
        val wantedAnims = WeaponAnimClip.entries.map { it.gltfName }.toSet()
        val clips = LinkedHashMap<String, WeaponAnimData>()
        val animsArr = root.optJSONArray("animations") ?: JSONArray()
        for (ai in 0 until animsArr.length()) {
            val aObj = animsArr.getJSONObject(ai)
            val name = aObj.getString("name")
            if (name !in wantedAnims) continue
            val samplers = aObj.getJSONArray("samplers")
            val channels = aObj.getJSONArray("channels")
            val tracks = ArrayList<WeaponAnimTrack>()
            var maxDur = 0.001f
            for (ci in 0 until channels.length()) {
                val ch = channels.getJSONObject(ci)
                val tgt = ch.getJSONObject("target")
                if (!tgt.has("node")) continue
                val nodeIdx = tgt.getInt("node")
                val jointIdx = nodeToJoint[nodeIdx] ?: continue
                val path = tgt.getString("path")
                if (path != "translation" && path != "rotation" && path != "scale") continue
                val samp = samplers.getJSONObject(ch.getInt("sampler"))
                val times = readFloats(samp.getInt("input"))
                val vals = readFloats(samp.getInt("output"))
                if (times.isNotEmpty() && times.last() > maxDur) maxDur = times.last()
                tracks.add(WeaponAnimTrack(jointIdx, path, times, vals))
            }
            if (tracks.isNotEmpty()) {
                clips[name] = WeaponAnimData(name, maxDur, tracks)
            }
        }

        Log.i(
            TAG,
            "Parsed weapon GLB '$sourcePath': $vCount verts, ${indices.size / 3} tris, " +
                "$jointCount joints, ${clips.size} clips, mat='$matName', " +
                "tex=(bc:${baseColorBytes?.size ?: 0}, mr:${mrAoBytes?.size ?: 0}, n:${normalBytes?.size ?: 0})"
        )

        return LoadedWeaponGlb(
            weaponId = weaponId,
            assetPath = sourcePath,
            vertices = interleaved,
            indices = indices,
            vertexCount = vCount,
            triangleCount = indices.size / 3,
            minX = minX, minY = minY, minZ = minZ,
            maxX = maxX, maxY = maxY, maxZ = maxZ,
            gripPivot = gripPivot,
            muzzleLocalPos = muzzleLocal,
            jointCount = jointCount,
            jointParentIndices = jointParentIndices,
            jointNames = jointNames,
            jointRestT = jointRestT,
            jointRestR = jointRestR,
            jointRestS = jointRestS,
            skinRootMatrix = skinRootMatrix,
            inverseBindMatrices = ibm,
            rootHandJointIdx = rootHandJointIdx,
            clips = clips,
            baseColorBytes = baseColorBytes,
            metalRoughAoBytes = mrAoBytes,
            normalBytes = normalBytes,
            materialName = matName,
            hasVertexTangents = hasTangents
        )
    }

    internal fun uploadTextureBytes(bytes: ByteArray?, maxDim: Int): Int {
        if (bytes == null || bytes.isEmpty()) return 0
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val bmp = runCatching {
            BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
        }.getOrNull() ?: return 0

        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        bmp.recycle()
        return ids[0]
    }

    private fun buildTrs(t: FloatArray, r: FloatArray, s: FloatArray, m: FloatArray) {
        val x = r[0]; val y = r[1]; val z = r[2]; val w = r[3]
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        m[0] = (1f - 2f * (yy + zz)) * s[0]
        m[1] = (2f * (xy + wz)) * s[0]
        m[2] = (2f * (xz - wy)) * s[0]
        m[3] = 0f

        m[4] = (2f * (xy - wz)) * s[1]
        m[5] = (1f - 2f * (xx + zz)) * s[1]
        m[6] = (2f * (yz + wx)) * s[1]
        m[7] = 0f

        m[8] = (2f * (xz + wy)) * s[2]
        m[9] = (2f * (yz - wx)) * s[2]
        m[10] = (1f - 2f * (xx + yy)) * s[2]
        m[11] = 0f

        m[12] = t[0]
        m[13] = t[1]
        m[14] = t[2]
        m[15] = 1f
    }
}
