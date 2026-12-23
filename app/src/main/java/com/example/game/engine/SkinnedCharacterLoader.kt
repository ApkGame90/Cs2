package com.example.game.engine

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.game.core.Team
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * All 11 required tactical skeletal animation clips for CT & T soldiers.
 */
enum class CharacterAnimState(val clipName: String, val loops: Boolean, val blendSec: Float) {
    IDLE("idle", true, 0.16f),
    WALK("walk", true, 0.14f),
    RUN("run", true, 0.12f),
    CROUCH("crouch", true, 0.14f),
    JUMP("jump", true, 0.10f),
    SHOOT("shoot", false, 0.05f),
    RELOAD("reload", false, 0.12f),
    KNIFE("knife", false, 0.08f),
    DEATH("death", false, 0.10f),
    DEFUSE("defuse", true, 0.16f),
    PLANT("plant", true, 0.16f);

    companion object {
        fun fromClipOrDefault(name: String): CharacterAnimState =
            entries.firstOrNull { it.clipName.equals(name, ignoreCase = true) || it.name.equals(name, ignoreCase = true) }
                ?: IDLE
    }
}

data class SkinnedNodeData(
    val index: Int,
    val name: String,
    val parentIndex: Int,
    val restTranslation: FloatArray, // 3
    val restRotation: FloatArray     // 4 (x, y, z, w)
)

data class AnimTrackData(
    val nodeIndex: Int,
    val path: String, // "translation" or "rotation"
    val times: FloatArray,
    val values: FloatArray // 3*N for translation, 4*N for rotation
)

data class AnimClipData(
    val name: String,
    val durationSec: Float,
    val tracks: List<AnimTrackData>
)

data class SkinnedPrimitiveData(
    val name: String,
    /**
     * Interleaved 20 floats/vertex:
     * pos(3) + normal(3) + uv(2) + color(4) + joints(4) + weights(4)
     */
    val vertices: FloatArray,
    val indices: ShortArray,
    val vertexCount: Int,
    val triangleCount: Int,
    val minY: Float,
    val maxY: Float
)

data class SkinnedCharacterData(
    val assetPath: String,
    val id: String,
    val team: Team,
    val nodes: List<SkinnedNodeData>,
    val jointNodeIndices: IntArray,
    val jointIndexByName: Map<String, Int>,
    val inverseBindMatrices: FloatArray, // jointCount * 16
    val lod0: SkinnedPrimitiveData,
    val lod1: SkinnedPrimitiveData,
    val imageBytes: ByteArray?,
    val clips: Map<String, AnimClipData>,
    val handRJointIdx: Int
)

/**
 * GPU-uploaded skeletal character mesh with LOD0 + LOD1 VAOs and diffuse atlas texture.
 */
class SkinnedGpuMesh(private val prim: SkinnedPrimitiveData) {
    private var vaoId = 0
    private var vboId = 0
    private var eboId = 0
    private val indexCount = prim.indices.size

    fun upload() {
        if (vaoId != 0) return
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vaoId = vaos[0]
        vboId = bufs[0]
        eboId = bufs[1]

        val vBuf = ByteBuffer.allocateDirect(prim.vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { put(prim.vertices); position(0) }
        val iBuf = ByteBuffer.allocateDirect(prim.indices.size * 2)
            .order(ByteOrder.nativeOrder()).asShortBuffer()
            .apply { put(prim.indices); position(0) }

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vBuf.capacity() * 4, vBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, eboId)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, iBuf.capacity() * 2, iBuf, GLES30.GL_STATIC_DRAW)

        val stride = FLOATS_PER_VERTEX * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 8 * 4)
        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, stride, 12 * 4)
        GLES30.glEnableVertexAttribArray(5)
        GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, stride, 16 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        if (vaoId == 0) upload()
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vboId != 0) GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
        if (eboId != 0) GLES30.glDeleteBuffers(1, intArrayOf(eboId), 0)
        if (vaoId != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        vaoId = 0; vboId = 0; eboId = 0
    }

    companion object {
        const val FLOATS_PER_VERTEX = 20
    }
}

class SkinnedCharacterGpuAsset(
    val data: SkinnedCharacterData,
    val lod0: SkinnedGpuMesh,
    val lod1: SkinnedGpuMesh,
    val textureId: Int
) {
    fun release() {
        lod0.release()
        lod1.release()
        if (textureId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(textureId), 0)
        }
    }
}

/**
 * Pure-Kotlin skeletal pose evaluator with quaternion slerp, smooth crossfade blending,
 * bone skin matrix output (up to 24 joints), and exact handR weapon socket transform.
 * Zero allocations per frame when reused!
 */
class CharacterPoseEvaluator(maxBones: Int = 24) {
    private val localT = FloatArray(maxBones * 3)
    private val localR = FloatArray(maxBones * 4)
    private val altT = FloatArray(maxBones * 3)
    private val altR = FloatArray(maxBones * 4)
    private val localMat = FloatArray(16)
    private val globalMats = FloatArray(maxBones * 16)
    private val tmpMat = FloatArray(16)
    private val tmpMat2 = FloatArray(16)

    val skinMatrices = FloatArray(maxBones * 16)
    val handRModelMatrix = FloatArray(16)

    fun evaluate(
        character: SkinnedCharacterData,
        currState: CharacterAnimState,
        currTimeSec: Float,
        prevState: CharacterAnimState?,
        prevTimeSec: Float,
        blendAlpha: Float
    ) {
        val joints = character.jointNodeIndices
        val jCount = joints.size.coerceAtMost(24)

        // 1. Sample current clip
        sampleClipInto(character, currState, currTimeSec, localT, localR)

        // 2. Smoothly crossfade from previous clip when blending
        if (prevState != null && prevState != currState && blendAlpha < 0.999f) {
            sampleClipInto(character, prevState, prevTimeSec, altT, altR)
            val w = blendAlpha.coerceIn(0f, 1f)
            for (j in 0 until jCount) {
                val ti = j * 3
                localT[ti]     = altT[ti]     + (localT[ti]     - altT[ti])     * w
                localT[ti + 1] = altT[ti + 1] + (localT[ti + 1] - altT[ti + 1]) * w
                localT[ti + 2] = altT[ti + 2] + (localT[ti + 2] - altT[ti + 2]) * w

                val ri = j * 4
                slerpInto(
                    altR[ri], altR[ri + 1], altR[ri + 2], altR[ri + 3],
                    localR[ri], localR[ri + 1], localR[ri + 2], localR[ri + 3],
                    w, localR, ri
                )
            }
        }

        // 3. Build hierarchical global matrices in joint order (parents precede children)
        for (j in 0 until jCount) {
            val node = character.nodes[joints[j]]
            composeTRS(
                localT[j * 3], localT[j * 3 + 1], localT[j * 3 + 2],
                localR[j * 4], localR[j * 4 + 1], localR[j * 4 + 2], localR[j * 4 + 3],
                localMat
            )
            val gOff = j * 16
            if (node.parentIndex >= 0 && node.parentIndex < jCount) {
                val pOff = node.parentIndex * 16
                mulMat4(globalMats, pOff, localMat, 0, tmpMat)
                System.arraycopy(tmpMat, 0, globalMats, gOff, 16)
            } else {
                System.arraycopy(localMat, 0, globalMats, gOff, 16)
            }
            // Skin matrix = global * inverseBindMatrix
            mulMat4(globalMats, gOff, character.inverseBindMatrices, gOff, tmpMat2)
            System.arraycopy(tmpMat2, 0, skinMatrices, gOff, 16)
        }

        // 4. Copy handR socket matrix for exact weapon-in-hand attachment
        val hr = character.handRJointIdx.coerceIn(0, (jCount - 1).coerceAtLeast(0))
        System.arraycopy(globalMats, hr * 16, handRModelMatrix, 0, 16)
    }

    private fun sampleClipInto(
        character: SkinnedCharacterData,
        state: CharacterAnimState,
        rawTime: Float,
        outT: FloatArray,
        outR: FloatArray
    ) {
        val jCount = character.jointNodeIndices.size.coerceAtMost(24)
        // Start from rest pose
        for (j in 0 until jCount) {
            val node = character.nodes[character.jointNodeIndices[j]]
            outT[j * 3]     = node.restTranslation[0]
            outT[j * 3 + 1] = node.restTranslation[1]
            outT[j * 3 + 2] = node.restTranslation[2]
            outR[j * 4]     = node.restRotation[0]
            outR[j * 4 + 1] = node.restRotation[1]
            outR[j * 4 + 2] = node.restRotation[2]
            outR[j * 4 + 3] = node.restRotation[3]
        }

        val clip = character.clips[state.clipName] ?: character.clips["idle"] ?: return
        val dur = clip.durationSec.coerceAtLeast(0.001f)
        val t = if (state.loops) {
            val m = rawTime % dur
            if (m < 0f) m + dur else m
        } else {
            rawTime.coerceIn(0f, dur)
        }

        for (track in clip.tracks) {
            val j = track.nodeIndex
            if (j < 0 || j >= jCount) continue
            val times = track.times
            if (times.isEmpty()) continue
            val n = times.size

            // Find keyframe interval [k0, k1]
            var k0 = 0
            while (k0 < n - 1 && times[k0 + 1] <= t) k0++
            val k1 = (k0 + 1).coerceAtMost(n - 1)
            val span = times[k1] - times[k0]
            val f = if (span > 1e-6f) ((t - times[k0]) / span).coerceIn(0f, 1f) else 0f

            if (track.path == "translation") {
                val i0 = k0 * 3; val i1 = k1 * 3
                val vals = track.values
                outT[j * 3]     = vals[i0]     + (vals[i1]     - vals[i0])     * f
                outT[j * 3 + 1] = vals[i0 + 1] + (vals[i1 + 1] - vals[i0 + 1]) * f
                outT[j * 3 + 2] = vals[i0 + 2] + (vals[i1 + 2] - vals[i0 + 2]) * f
            } else if (track.path == "rotation") {
                val i0 = k0 * 4; val i1 = k1 * 4
                val vals = track.values
                slerpInto(
                    vals[i0], vals[i0 + 1], vals[i0 + 2], vals[i0 + 3],
                    vals[i1], vals[i1 + 1], vals[i1 + 2], vals[i1 + 3],
                    f, outR, j * 4
                )
            }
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
        m: FloatArray
    ) {
        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz

        m[0]  = 1f - 2f * (yy + zz)
        m[1]  = 2f * (xy + wz)
        m[2]  = 2f * (xz - wy)
        m[3]  = 0f

        m[4]  = 2f * (xy - wz)
        m[5]  = 1f - 2f * (xx + zz)
        m[6]  = 2f * (yz + wx)
        m[7]  = 0f

        m[8]  = 2f * (xz + wy)
        m[9]  = 2f * (yz - wx)
        m[10] = 1f - 2f * (xx + yy)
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
 * Pure-Kotlin binary glTF 2.0 (.glb) rigged character parser & OpenGL ES 3.0 uploader.
 * Loads all CT & T variations from assets/models/players/ct/ and assets/models/players/t/.
 */
object SkinnedCharacterLoader {
    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942

    val CT_PATHS = listOf(
        "models/players/ct/ct_sas.glb",
        "models/players/ct/ct_swat.glb",
        "models/players/ct/ct_gign.glb"
    )
    val T_PATHS = listOf(
        "models/players/t/t_phoenix.glb",
        "models/players/t/t_leet.glb",
        "models/players/t/t_nomad.glb"
    )

    fun loadAllFromAssets(assets: AssetManager): Pair<List<SkinnedCharacterData>, List<SkinnedCharacterData>> {
        val ctList = CT_PATHS.mapNotNull { path ->
            runCatching { loadFromAssets(assets, path, Team.CT) }.getOrNull()
        }
        val tList = T_PATHS.mapNotNull { path ->
            runCatching { loadFromAssets(assets, path, Team.T) }.getOrNull()
        }
        return ctList to tList
    }

    fun loadFromAssets(assets: AssetManager, path: String, team: Team): SkinnedCharacterData {
        assets.open(path).use { stream ->
            return parseGlbBytes(stream.readBytes(), path, team)
        }
    }

    fun parseGlbBytes(bytes: ByteArray, sourcePath: String, team: Team): SkinnedCharacterData {
        require(bytes.size >= 20) { "GLB too small: $sourcePath" }
        val hdr = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = hdr.int
        require(magic == GLB_MAGIC) { "Invalid GLB magic in $sourcePath" }
        hdr.int // version 2
        val totalLength = hdr.int.coerceAtMost(bytes.size)

        var offset = 12
        var jsonStr: String? = null
        var binOff = 0
        var binLen = 0
        while (offset + 8 <= totalLength) {
            hdr.position(offset)
            val chunkLen = hdr.int
            val chunkType = hdr.int
            val dataStart = offset + 8
            if (chunkType == CHUNK_JSON) {
                jsonStr = String(bytes, dataStart, chunkLen.coerceAtMost(bytes.size - dataStart), Charsets.UTF_8)
            } else if (chunkType == CHUNK_BIN) {
                binOff = dataStart
                binLen = chunkLen.coerceAtMost(bytes.size - dataStart)
            }
            offset = dataStart + chunkLen
        }
        requireNotNull(jsonStr) { "Missing JSON chunk in $sourcePath" }
        val root = JSONObject(jsonStr)
        val bin = ByteBuffer.wrap(bytes, binOff, binLen).slice().order(ByteOrder.LITTLE_ENDIAN)
        val bufferViews = root.getJSONArray("bufferViews")
        val accessors = root.getJSONArray("accessors")

        fun readFloats(accIdx: Int): FloatArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val comps = when (acc.getString("type")) {
                "SCALAR" -> 1
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                "MAT4" -> 16
                else -> 1
            }
            val start = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = FloatArray(count * comps)
            bin.position(start)
            for (i in out.indices) out[i] = bin.float
            return out
        }

        fun readJoints(accIdx: Int): FloatArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val compType = acc.getInt("componentType")
            val start = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = FloatArray(count * 4)
            bin.position(start)
            for (i in 0 until count * 4) {
                out[i] = when (compType) {
                    5121 -> (bin.get().toInt() and 0xFF).toFloat()
                    5123 -> (bin.short.toInt() and 0xFFFF).toFloat()
                    else -> bin.float
                }
            }
            return out
        }

        fun readIndices(accIdx: Int): ShortArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val compType = acc.getInt("componentType")
            val start = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = ShortArray(count)
            bin.position(start)
            for (i in 0 until count) {
                out[i] = when (compType) {
                    5123 -> bin.short
                    5125 -> bin.int.toShort()
                    else -> (bin.get().toInt() and 0xFF).toShort()
                }
            }
            return out
        }

        // Parse nodes & parent links
        val nodesArr = root.getJSONArray("nodes")
        val parents = IntArray(nodesArr.length()) { -1 }
        for (i in 0 until nodesArr.length()) {
            val ch = nodesArr.getJSONObject(i).optJSONArray("children") ?: continue
            for (k in 0 until ch.length()) {
                val childIdx = ch.getInt(k)
                if (childIdx in parents.indices) parents[childIdx] = i
            }
        }
        val nodes = ArrayList<SkinnedNodeData>(nodesArr.length())
        val jointNameMap = HashMap<String, Int>()
        for (i in 0 until nodesArr.length()) {
            val nd = nodesArr.getJSONObject(i)
            val name = nd.optString("name", "node_$i")
            val tArr = nd.optJSONArray("translation")
            val rArr = nd.optJSONArray("rotation")
            val t = if (tArr != null) floatArrayOf(tArr.getDouble(0).toFloat(), tArr.getDouble(1).toFloat(), tArr.getDouble(2).toFloat())
                else floatArrayOf(0f, 0f, 0f)
            val r = if (rArr != null) floatArrayOf(rArr.getDouble(0).toFloat(), rArr.getDouble(1).toFloat(), rArr.getDouble(2).toFloat(), rArr.getDouble(3).toFloat())
                else floatArrayOf(0f, 0f, 0f, 1f)
            nodes.add(SkinnedNodeData(i, name, parents[i], t, r))
            jointNameMap[name] = i
        }

        // Skin & inverse bind matrices
        val skinObj = root.getJSONArray("skins").getJSONObject(0)
        val jArr = skinObj.getJSONArray("joints")
        val jointNodeIndices = IntArray(jArr.length()) { jArr.getInt(it) }
        val ibm = readFloats(skinObj.getInt("inverseBindMatrices"))
        val handRIdx = jointNodeIndices.indexOfFirst { nodes[it].name == "handR" }.coerceAtLeast(0)

        // Meshes (LOD0 + LOD1)
        fun parseMesh(meshIdx: Int): SkinnedPrimitiveData {
            val mObj = root.getJSONArray("meshes").getJSONObject(meshIdx)
            val prim = mObj.getJSONArray("primitives").getJSONObject(0)
            val attrs = prim.getJSONObject("attributes")
            val pos = readFloats(attrs.getInt("POSITION"))
            val norm = readFloats(attrs.getInt("NORMAL"))
            val uv = readFloats(attrs.getInt("TEXCOORD_0"))
            val joints = readJoints(attrs.getInt("JOINTS_0"))
            val weights = readFloats(attrs.getInt("WEIGHTS_0"))
            val indices = readIndices(prim.getInt("indices"))
            val vCount = pos.size / 3
            val interleaved = FloatArray(vCount * SkinnedGpuMesh.FLOATS_PER_VERTEX)
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (v in 0 until vCount) {
                val o = v * SkinnedGpuMesh.FLOATS_PER_VERTEX
                val py = pos[v * 3 + 1]
                if (py < minY) minY = py
                if (py > maxY) maxY = py
                interleaved[o]     = pos[v * 3]
                interleaved[o + 1] = py
                interleaved[o + 2] = pos[v * 3 + 2]
                interleaved[o + 3] = norm[v * 3]
                interleaved[o + 4] = norm[v * 3 + 1]
                interleaved[o + 5] = norm[v * 3 + 2]
                interleaved[o + 6] = uv[v * 2]
                interleaved[o + 7] = uv[v * 2 + 1]
                interleaved[o + 8] = 1f
                interleaved[o + 9] = 1f
                interleaved[o + 10] = 1f
                interleaved[o + 11] = 1f
                interleaved[o + 12] = joints[v * 4]
                interleaved[o + 13] = joints[v * 4 + 1]
                interleaved[o + 14] = joints[v * 4 + 2]
                interleaved[o + 15] = joints[v * 4 + 3]
                interleaved[o + 16] = weights[v * 4]
                interleaved[o + 17] = weights[v * 4 + 1]
                interleaved[o + 18] = weights[v * 4 + 2]
                interleaved[o + 19] = weights[v * 4 + 3]
            }
            return SkinnedPrimitiveData(
                name = mObj.optString("name", "mesh_$meshIdx"),
                vertices = interleaved,
                indices = indices,
                vertexCount = vCount,
                triangleCount = indices.size / 3,
                minY = minY,
                maxY = maxY
            )
        }

        val meshesArr = root.getJSONArray("meshes")
        val lod0 = parseMesh(0)
        val lod1 = if (meshesArr.length() > 1) parseMesh(1) else lod0

        // Embedded PNG texture
        var imageBytes: ByteArray? = null
        val imgs = root.optJSONArray("images")
        if (imgs != null && imgs.length() > 0) {
            val imgBv = bufferViews.getJSONObject(imgs.getJSONObject(0).getInt("bufferView"))
            val imgStart = binOff + imgBv.optInt("byteOffset", 0)
            val imgLen = imgBv.getInt("byteLength")
            if (imgStart + imgLen <= bytes.size) {
                imageBytes = bytes.copyOfRange(imgStart, imgStart + imgLen)
            }
        }

        // Skeletal animation clips
        val clips = LinkedHashMap<String, AnimClipData>()
        val animsArr = root.optJSONArray("animations")
        if (animsArr != null) {
            for (ai in 0 until animsArr.length()) {
                val aObj = animsArr.getJSONObject(ai)
                val name = aObj.getString("name")
                val samplers = aObj.getJSONArray("samplers")
                val channels = aObj.getJSONArray("channels")
                val tracks = ArrayList<AnimTrackData>(channels.length())
                var maxDur = 0.01f
                for (ci in 0 until channels.length()) {
                    val ch = channels.getJSONObject(ci)
                    val s = samplers.getJSONObject(ch.getInt("sampler"))
                    val tgt = ch.getJSONObject("target")
                    val nodeIdx = tgt.getInt("node")
                    val path = tgt.getString("path")
                    val times = readFloats(s.getInt("input"))
                    val vals = readFloats(s.getInt("output"))
                    if (times.isNotEmpty() && times.last() > maxDur) maxDur = times.last()
                    tracks.add(AnimTrackData(nodeIdx, path, times, vals))
                }
                clips[name] = AnimClipData(name, maxDur, tracks)
            }
        }

        val id = sourcePath.substringAfterLast("/").substringBeforeLast(".")
        return SkinnedCharacterData(
            assetPath = sourcePath,
            id = id,
            team = team,
            nodes = nodes,
            jointNodeIndices = jointNodeIndices,
            jointIndexByName = jointNameMap,
            inverseBindMatrices = ibm,
            lod0 = lod0,
            lod1 = lod1,
            imageBytes = imageBytes,
            clips = clips,
            handRJointIdx = handRIdx
        )
    }

    fun uploadToGpu(data: SkinnedCharacterData): SkinnedCharacterGpuAsset {
        val lod0 = SkinnedGpuMesh(data.lod0).also { it.upload() }
        val lod1 = SkinnedGpuMesh(data.lod1).also { it.upload() }
        var texId = 0
        val img = data.imageBytes
        if (img != null && img.isNotEmpty()) {
            val bmp = BitmapFactory.decodeByteArray(img, 0, img.size)
            if (bmp != null) {
                texId = uploadBitmap(bmp)
                bmp.recycle()
            }
        }
        return SkinnedCharacterGpuAsset(data, lod0, lod1, texId)
    }

    private fun uploadBitmap(bmp: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return id
    }
}
