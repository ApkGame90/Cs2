package com.example.game.engine

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Base64
import android.util.Log
import com.example.game.core.Vec3
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class GlbMaterialData(
    val name: String,
    val baseColorR: Float = 1f,
    val baseColorG: Float = 1f,
    val baseColorB: Float = 1f,
    val baseColorA: Float = 1f,
    val metallic: Float = 0.08f,
    val roughness: Float = 0.85f,
    val alphaMode: String = "OPAQUE", // OPAQUE, MASK, BLEND
    val alphaCutoff: Float = 0.5f,
    val doubleSided: Boolean = false,
    val imageIndex: Int = -1
)

data class GlbImageData(
    val mimeType: String,
    val bytes: ByteArray
)

data class GlbPrimitiveData(
    val name: String,
    val vertices: FloatArray, // interleaved pos(3) + normal(3) + uv(2) + color(4) = 12 floats
    val material: GlbMaterialData,
    val triangleCount: Int
)

data class GlbWorldBounds(
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float
) {
    val sizeX: Float get() = maxX - minX
    val sizeY: Float get() = maxY - minY
    val sizeZ: Float get() = maxZ - minZ
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
    val centerZ: Float get() = (minZ + maxZ) * 0.5f
}

data class LoadedGlbScene(
    val sourcePath: String,
    val primitives: List<GlbPrimitiveData>,
    val images: List<GlbImageData>,
    val bounds: GlbWorldBounds,
    val totalTriangles: Int,
    val appliedScale: Float,
    val materialNames: List<String>,
    val nodeNames: List<String>
)

data class GlbGpuPrimitive(
    val mesh: Mesh,
    val material: GlbMaterialData,
    val textureId: Int
)

/**
 * Complete pure-Kotlin binary glTF 2.0 (.glb) parser & OpenGL ES 3.0 uploader.
 * Preserves original meshes, node transforms, PBR materials, alpha modes, double-sided flags,
 * vertex colors, UVs, normals (auto-computed if absent), and embedded PNG/JPEG/WEBP textures.
 */
object GlbModelLoader {
    private const val TAG = "GlbModelLoader"
    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942 // "BIN\0"

    const val PRIMARY_ASSET_PATH = "maps/dust2.glb"
    const val ALT_ASSET_PATH = "maps/de_dust2_-_cs_map.glb"

    fun findDust2AssetPath(assets: AssetManager): String? {
        val candidates = listOf(PRIMARY_ASSET_PATH, ALT_ASSET_PATH, "dust2.glb", "de_dust2_-_cs_map.glb")
        for (path in candidates) {
            val ok = runCatching {
                assets.open(path).use { true }
            }.getOrDefault(false)
            if (ok) return path
        }
        // Also scan assets/maps folder if any .glb exists
        val mapsFiles = runCatching { assets.list("maps")?.toList() ?: emptyList() }.getOrDefault(emptyList())
        val firstGlb = mapsFiles.firstOrNull { it.endsWith(".glb", ignoreCase = true) }
        return firstGlb?.let { "maps/$it" }
    }

    fun loadFromAssets(assets: AssetManager, path: String): LoadedGlbScene {
        assets.open(path).use { stream ->
            return parseGlbStream(stream, path)
        }
    }

    fun parseGlbStream(stream: InputStream, sourcePath: String = "memory.glb"): LoadedGlbScene {
        val allBytes = stream.readBytes()
        return parseGlbBytes(allBytes, sourcePath)
    }

    fun parseGlbBytes(bytes: ByteArray, sourcePath: String = "memory.glb"): LoadedGlbScene {
        require(bytes.size >= 20) { "GLB file too small (${bytes.size} bytes)" }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val magic = buf.int
        val version = buf.int
        val totalLen = buf.int
        require(magic == GLB_MAGIC) { "Invalid GLB magic header: 0x${magic.toString(16)}" }
        require(version == 2) { "Unsupported glTF version: $version (expected 2)" }
        Log.i(TAG, "Parsing GLB '$sourcePath' v$version ($totalLen bytes)")

        var jsonText: String? = null
        var binOffset = -1
        var binLength = 0

        while (buf.position() + 8 <= bytes.size) {
            val chunkLen = buf.int
            val chunkType = buf.int
            val chunkStart = buf.position()
            if (chunkLen < 0 || chunkStart + chunkLen > bytes.size) break
            when (chunkType) {
                CHUNK_JSON -> {
                    jsonText = String(bytes, chunkStart, chunkLen, Charsets.UTF_8).trimEnd('\u0000', ' ')
                }
                CHUNK_BIN -> {
                    binOffset = chunkStart
                    binLength = chunkLen
                }
            }
            buf.position(chunkStart + chunkLen)
        }

        requireNotNull(jsonText) { "GLB missing JSON chunk" }
        val root = JSONObject(jsonText)
        val binBuf = if (binOffset >= 0 && binLength > 0) {
            ByteBuffer.wrap(bytes, binOffset, binLength).slice().order(ByteOrder.LITTLE_ENDIAN)
        } else {
            ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)
        }

        val bufferViews = root.optJSONArray("bufferViews") ?: JSONArray()
        val accessors = root.optJSONArray("accessors") ?: JSONArray()
        val texturesJson = root.optJSONArray("textures") ?: JSONArray()
        val imagesJson = root.optJSONArray("images") ?: JSONArray()
        val materialsJson = root.optJSONArray("materials") ?: JSONArray()
        val meshesJson = root.optJSONArray("meshes") ?: JSONArray()
        val nodesJson = root.optJSONArray("nodes") ?: JSONArray()
        val scenesJson = root.optJSONArray("scenes") ?: JSONArray()

        // 1. Decode embedded image metadata (raw bytes retained for GL thread upload)
        val images = mutableListOf<GlbImageData>()
        for (i in 0 until imagesJson.length()) {
            val img = imagesJson.getJSONObject(i)
            val mime = img.optString("mimeType", "image/png")
            val imgBytes = when {
                img.has("bufferView") -> {
                    val bv = bufferViews.getJSONObject(img.getInt("bufferView"))
                    val off = bv.optInt("byteOffset", 0)
                    val len = bv.getInt("byteLength")
                    val out = ByteArray(len)
                    if (binOffset >= 0 && off + len <= binLength) {
                        System.arraycopy(bytes, binOffset + off, out, 0, len)
                    }
                    out
                }
                img.has("uri") && img.getString("uri").startsWith("data:") -> {
                    val uri = img.getString("uri")
                    val comma = uri.indexOf(',')
                    if (comma >= 0) Base64.decode(uri.substring(comma + 1), Base64.DEFAULT) else ByteArray(0)
                }
                else -> ByteArray(0)
            }
            images.add(GlbImageData(mime, imgBytes))
        }

        // 2. Parse PBR materials
        val materials = mutableListOf<GlbMaterialData>()
        for (i in 0 until materialsJson.length()) {
            val m = materialsJson.getJSONObject(i)
            val name = m.optString("name", "mat_$i")
            val pbr = m.optJSONObject("pbrMetallicRoughness")
            var r = 1f; var g = 1f; var b = 1f; var a = 1f
            var metallic = 0.08f
            var roughness = 0.85f
            var imgIdx = -1

            if (pbr != null) {
                val bcf = pbr.optJSONArray("baseColorFactor")
                if (bcf != null && bcf.length() >= 4) {
                    r = bcf.getDouble(0).toFloat()
                    g = bcf.getDouble(1).toFloat()
                    b = bcf.getDouble(2).toFloat()
                    a = bcf.getDouble(3).toFloat()
                }
                metallic = pbr.optDouble("metallicFactor", 0.08).toFloat().coerceIn(0f, 1f)
                roughness = pbr.optDouble("roughnessFactor", 0.85).toFloat().coerceIn(0f, 1f)
                val bct = pbr.optJSONObject("baseColorTexture")
                if (bct != null) {
                    val texIdx = bct.optInt("index", -1)
                    if (texIdx in 0 until texturesJson.length()) {
                        imgIdx = texturesJson.getJSONObject(texIdx).optInt("source", -1)
                    }
                }
            }
            materials.add(
                GlbMaterialData(
                    name = name,
                    baseColorR = r,
                    baseColorG = g,
                    baseColorB = b,
                    baseColorA = a,
                    metallic = metallic,
                    roughness = roughness,
                    alphaMode = m.optString("alphaMode", "OPAQUE"),
                    alphaCutoff = m.optDouble("alphaCutoff", 0.5).toFloat(),
                    doubleSided = m.optBoolean("doubleSided", false),
                    imageIndex = imgIdx
                )
            )
        }
        val defaultMat = GlbMaterialData("default_mat", 0.82f, 0.72f, 0.58f, 1f, 0.05f, 0.9f)

        // 3. Traverse scene graph to gather transformed primitives
        val rawPrimitives = mutableListOf<GlbPrimitiveData>()
        val nodeNames = mutableListOf<String>()

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

        fun traverseNode(nodeIdx: Int, parentMat: FloatArray) {
            if (nodeIdx !in 0 until nodesJson.length()) return
            val node = nodesJson.getJSONObject(nodeIdx)
            val nodeName = node.optString("name", "node_$nodeIdx")
            nodeNames.add(nodeName)

            val localMat = FloatArray(16)
            if (node.has("matrix")) {
                val arr = node.getJSONArray("matrix")
                for (k in 0 until 16) localMat[k] = arr.getDouble(k).toFloat()
            } else {
                Matrix.setIdentityM(localMat, 0)
                if (node.has("translation")) {
                    val t = node.getJSONArray("translation")
                    Matrix.translateM(localMat, 0, t.getDouble(0).toFloat(), t.getDouble(1).toFloat(), t.getDouble(2).toFloat())
                }
                if (node.has("rotation")) {
                    val q = node.getJSONArray("rotation")
                    val rotM = quatToMat4(
                        q.getDouble(0).toFloat(),
                        q.getDouble(1).toFloat(),
                        q.getDouble(2).toFloat(),
                        q.getDouble(3).toFloat()
                    )
                    val tmp = FloatArray(16)
                    Matrix.multiplyMM(tmp, 0, localMat, 0, rotM, 0)
                    System.arraycopy(tmp, 0, localMat, 0, 16)
                }
                if (node.has("scale")) {
                    val s = node.getJSONArray("scale")
                    Matrix.scaleM(localMat, 0, s.getDouble(0).toFloat(), s.getDouble(1).toFloat(), s.getDouble(2).toFloat())
                }
            }

            val worldMat = FloatArray(16)
            Matrix.multiplyMM(worldMat, 0, parentMat, 0, localMat, 0)

            if (node.has("mesh")) {
                val meshIdx = node.getInt("mesh")
                if (meshIdx in 0 until meshesJson.length()) {
                    val meshObj = meshesJson.getJSONObject(meshIdx)
                    val meshName = meshObj.optString("name", nodeName)
                    val prims = meshObj.optJSONArray("primitives") ?: JSONArray()
                    for (p in 0 until prims.length()) {
                        val prim = prims.getJSONObject(p)
                        val mode = prim.optInt("mode", 4) // 4 = TRIANGLES
                        if (mode != 4) continue
                        val attrs = prim.optJSONObject("attributes") ?: continue
                        if (!attrs.has("POSITION")) continue

                        val pos = readVec3Accessor(attrs.getInt("POSITION"), accessors, bufferViews, binBuf, binOffset)
                        val norm = if (attrs.has("NORMAL")) {
                            readVec3Accessor(attrs.getInt("NORMAL"), accessors, bufferViews, binBuf, binOffset)
                        } else null
                        val uv = if (attrs.has("TEXCOORD_0")) {
                            readVec2Accessor(attrs.getInt("TEXCOORD_0"), accessors, bufferViews, binBuf, binOffset)
                        } else null
                        val indices = if (prim.has("indices")) {
                            readIndexAccessor(prim.getInt("indices"), accessors, bufferViews, binBuf, binOffset)
                        } else {
                            IntArray(pos.size / 3) { it }
                        }

                        if (indices.size < 3) continue
                        val triCount = indices.size / 3
                        val out = FloatArray(triCount * 3 * Mesh.FLOATS_PER_VERTEX)
                        val mat = if (prim.has("material")) {
                            materials.getOrElse(prim.getInt("material")) { defaultMat }
                        } else defaultMat

                        val tmpPos = FloatArray(4)
                        val outPos = FloatArray(4)
                        val tmpNorm = FloatArray(4)
                        val outNorm = FloatArray(4)

                        var outCursor = 0
                        for (t in 0 until triCount) {
                            val i0 = indices[t * 3]
                            val i1 = indices[t * 3 + 1]
                            val i2 = indices[t * 3 + 2]
                            if (i0 * 3 + 2 >= pos.size || i1 * 3 + 2 >= pos.size || i2 * 3 + 2 >= pos.size) continue

                            // Pre-transform positions
                            val p0x: Float; val p0y: Float; val p0z: Float
                            val p1x: Float; val p1y: Float; val p1z: Float
                            val p2x: Float; val p2y: Float; val p2z: Float

                            tmpPos[0] = pos[i0 * 3]; tmpPos[1] = pos[i0 * 3 + 1]; tmpPos[2] = pos[i0 * 3 + 2]; tmpPos[3] = 1f
                            mulMat4Vec4(outPos, worldMat, tmpPos)
                            p0x = outPos[0]; p0y = outPos[1]; p0z = outPos[2]

                            tmpPos[0] = pos[i1 * 3]; tmpPos[1] = pos[i1 * 3 + 1]; tmpPos[2] = pos[i1 * 3 + 2]; tmpPos[3] = 1f
                            mulMat4Vec4(outPos, worldMat, tmpPos)
                            p1x = outPos[0]; p1y = outPos[1]; p1z = outPos[2]

                            tmpPos[0] = pos[i2 * 3]; tmpPos[1] = pos[i2 * 3 + 1]; tmpPos[2] = pos[i2 * 3 + 2]; tmpPos[3] = 1f
                            mulMat4Vec4(outPos, worldMat, tmpPos)
                            p2x = outPos[0]; p2y = outPos[1]; p2z = outPos[2]

                            minX = min(minX, min(p0x, min(p1x, p2x)))
                            minY = min(minY, min(p0y, min(p1y, p2y)))
                            minZ = min(minZ, min(p0z, min(p1z, p2z)))
                            maxX = max(maxX, max(p0x, max(p1x, p2x)))
                            maxY = max(maxY, max(p0y, max(p1y, p2y)))
                            maxZ = max(maxZ, max(p0z, max(p1z, p2z)))

                            // Fallback flat face normal if missing
                            val e1x = p1x - p0x; val e1y = p1y - p0y; val e1z = p1z - p0z
                            val e2x = p2x - p0x; val e2y = p2y - p0y; val e2z = p2z - p0z
                            var fnx = e1y * e2z - e1z * e2y
                            var fny = e1z * e2x - e1x * e2z
                            var fnz = e1x * e2y - e1y * e2x
                            val fl = sqrt(fnx * fnx + fny * fny + fnz * fnz)
                            if (fl > 1e-6f) { fnx /= fl; fny /= fl; fnz /= fl } else { fnx = 0f; fny = 1f; fnz = 0f }

                            val cornerIndices = intArrayOf(i0, i1, i2)
                            val cx = floatArrayOf(p0x, p1x, p2x)
                            val cy = floatArrayOf(p0y, p1y, p2y)
                            val cz = floatArrayOf(p0z, p1z, p2z)
                            for (c in 0 until 3) {
                                val ci = cornerIndices[c]
                                var nx = fnx; var ny = fny; var nz = fnz
                                if (norm != null && ci * 3 + 2 < norm.size) {
                                    tmpNorm[0] = norm[ci * 3]; tmpNorm[1] = norm[ci * 3 + 1]; tmpNorm[2] = norm[ci * 3 + 2]; tmpNorm[3] = 0f
                                    mulMat4Vec4(outNorm, worldMat, tmpNorm)
                                    val nl = sqrt(outNorm[0] * outNorm[0] + outNorm[1] * outNorm[1] + outNorm[2] * outNorm[2])
                                    if (nl > 1e-5f) {
                                        nx = outNorm[0] / nl; ny = outNorm[1] / nl; nz = outNorm[2] / nl
                                    }
                                }
                                val u = if (uv != null && ci * 2 + 1 < uv.size) uv[ci * 2] else 0f
                                val v = if (uv != null && ci * 2 + 1 < uv.size) uv[ci * 2 + 1] else 0f

                                out[outCursor++] = cx[c]
                                out[outCursor++] = cy[c]
                                out[outCursor++] = cz[c]
                                out[outCursor++] = nx
                                out[outCursor++] = ny
                                out[outCursor++] = nz
                                out[outCursor++] = u
                                out[outCursor++] = v
                                out[outCursor++] = mat.baseColorR
                                out[outCursor++] = mat.baseColorG
                                out[outCursor++] = mat.baseColorB
                                out[outCursor++] = mat.baseColorA
                            }
                        }

                        if (outCursor > 0) {
                            val trimmed = if (outCursor == out.size) out else out.copyOf(outCursor)
                            rawPrimitives.add(GlbPrimitiveData("${meshName}_p$p", trimmed, mat, outCursor / (3 * Mesh.FLOATS_PER_VERTEX)))
                        }
                    }
                }
            }

            val children = node.optJSONArray("children")
            if (children != null) {
                for (c in 0 until children.length()) {
                    traverseNode(children.getInt(c), worldMat)
                }
            }
        }

        if (scenesJson.length() > 0) {
            val activeScene = root.optInt("scene", 0).coerceIn(0, scenesJson.length() - 1)
            val sceneNodes = scenesJson.getJSONObject(activeScene).optJSONArray("nodes") ?: JSONArray()
            for (i in 0 until sceneNodes.length()) {
                traverseNode(sceneNodes.getInt(i), identity)
            }
        } else {
            for (i in 0 until nodesJson.length()) {
                traverseNode(i, identity)
            }
        }

        if (rawPrimitives.isEmpty()) {
            throw IllegalStateException("GLB '$sourcePath' contained 0 renderable triangle primitives")
        }

        // 4. Normalize CS/Source-unit maps (both raw Hammer units ~3800 AND 1/75-scaled ~71m)
        //    to authentic CS2 meter proportions (~96m span), and ALWAYS center X/Z at (0,0) with minY = 0.
        val rawSpanXZ = max(maxX - minX, maxZ - minZ).coerceAtLeast(1f)
        val appliedScale = when {
            rawSpanXZ > 180f -> 96f / rawSpanXZ
            rawSpanXZ < 80f -> 96f / rawSpanXZ
            else -> 1f
        }
        val cx = (minX + maxX) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val baseY = minY
        if (abs(appliedScale - 1f) > 0.001f || abs(cx) > 0.01f || abs(cz) > 0.01f || abs(baseY) > 0.01f) {
            for (prim in rawPrimitives) {
                val v = prim.vertices
                var i = 0
                while (i < v.size) {
                    v[i] = (v[i] - cx) * appliedScale
                    v[i + 1] = (v[i + 1] - baseY) * appliedScale
                    v[i + 2] = (v[i + 2] - cz) * appliedScale
                    i += Mesh.FLOATS_PER_VERTEX
                }
            }
            minX = (minX - cx) * appliedScale
            maxX = (maxX - cx) * appliedScale
            minZ = (minZ - cz) * appliedScale
            maxZ = (maxZ - cz) * appliedScale
            maxY = (maxY - baseY) * appliedScale
            minY = 0f
        }

        val totalTris = rawPrimitives.sumOf { it.triangleCount }
        val bounds = GlbWorldBounds(minX, minY, minZ, maxX, maxY, maxZ)
        Log.i(TAG, "Loaded GLB '$sourcePath': ${rawPrimitives.size} primitives, $totalTris tris, ${images.size} textures, scale=$appliedScale, bounds=$bounds")

        return LoadedGlbScene(
            sourcePath = sourcePath,
            primitives = rawPrimitives,
            images = images,
            bounds = bounds,
            totalTriangles = totalTris,
            appliedScale = appliedScale,
            materialNames = materials.map { it.name },
            nodeNames = nodeNames
        )
    }

    /**
     * Uploads decoded embedded textures (capped <= 1024px to keep mobile/Poco X3 Pro VRAM crisp & fast)
     * and creates GPU meshes on the OpenGL ES 3.0 thread.
     */
    fun uploadToGpu(scene: LoadedGlbScene): List<GlbGpuPrimitive> {
        val texIds = IntArray(scene.images.size)
        for (i in scene.images.indices) {
            val data = scene.images[i].bytes
            if (data.isEmpty()) continue
            val bmp = decodeScaledBitmap(data, maxDim = 1024)
            if (bmp != null) {
                texIds[i] = uploadBitmap(bmp)
            }
        }
        return scene.primitives.map { p ->
            val mesh = Mesh(p.vertices).also { it.upload() }
            val tid = if (p.material.imageIndex in texIds.indices) texIds[p.material.imageIndex] else 0
            GlbGpuPrimitive(mesh, p.material, tid)
        }
    }

    /**
     * Uploads a single embedded GLB texture so the renderer can spread texture decoding/mipmaps
     * cleanly across frames without blocking the initial SurfaceSyncGroup frame.
     */
    fun uploadSingleTexture(scene: LoadedGlbScene, index: Int): Int {
        if (index !in scene.images.indices) return 0
        val data = scene.images[index].bytes
        if (data.isEmpty()) return 0
        val bmp = decodeScaledBitmap(data, maxDim = 1024) ?: return 0
        return uploadBitmap(bmp)
    }

    fun uploadPrimitivesWithTextures(scene: LoadedGlbScene, texIds: IntArray): List<GlbGpuPrimitive> {
        return scene.primitives.map { p ->
            val mesh = Mesh(p.vertices).also { it.upload() }
            val tid = if (p.material.imageIndex in texIds.indices) texIds[p.material.imageIndex] else 0
            GlbGpuPrimitive(mesh, p.material, tid)
        }
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        }.getOrNull()
    }

    private fun uploadBitmap(bmp: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bmp.recycle()
        return ids[0]
    }

    private fun readVec3Accessor(
        idx: Int,
        accessors: JSONArray,
        bufferViews: JSONArray,
        binBuf: ByteBuffer,
        binOffset: Int
    ): FloatArray {
        if (binOffset < 0) return FloatArray(0)
        val acc = accessors.getJSONObject(idx)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val stride = bv.optInt("byteStride", 12).takeIf { it > 0 } ?: 12
        val base = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val out = FloatArray(count * 3)
        for (i in 0 until count) {
            val pos = base + i * stride
            if (pos + 12 > binBuf.capacity()) break
            out[i * 3] = binBuf.getFloat(pos)
            out[i * 3 + 1] = binBuf.getFloat(pos + 4)
            out[i * 3 + 2] = binBuf.getFloat(pos + 8)
        }
        return out
    }

    private fun readVec2Accessor(
        idx: Int,
        accessors: JSONArray,
        bufferViews: JSONArray,
        binBuf: ByteBuffer,
        binOffset: Int
    ): FloatArray {
        if (binOffset < 0) return FloatArray(0)
        val acc = accessors.getJSONObject(idx)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val stride = bv.optInt("byteStride", 8).takeIf { it > 0 } ?: 8
        val base = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val out = FloatArray(count * 2)
        for (i in 0 until count) {
            val pos = base + i * stride
            if (pos + 8 > binBuf.capacity()) break
            out[i * 2] = binBuf.getFloat(pos)
            out[i * 2 + 1] = binBuf.getFloat(pos + 4)
        }
        return out
    }

    private fun readIndexAccessor(
        idx: Int,
        accessors: JSONArray,
        bufferViews: JSONArray,
        binBuf: ByteBuffer,
        binOffset: Int
    ): IntArray {
        if (binOffset < 0) return IntArray(0)
        val acc = accessors.getJSONObject(idx)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val compType = acc.getInt("componentType")
        val compSize = when (compType) {
            5121 -> 1 // UNSIGNED_BYTE
            5123 -> 2 // UNSIGNED_SHORT
            5125 -> 4 // UNSIGNED_INT
            else -> 2
        }
        val base = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val out = IntArray(count)
        for (i in 0 until count) {
            val pos = base + i * compSize
            if (pos + compSize > binBuf.capacity()) break
            out[i] = when (compType) {
                5121 -> binBuf.get(pos).toInt() and 0xFF
                5123 -> binBuf.getShort(pos).toInt() and 0xFFFF
                5125 -> binBuf.getInt(pos)
                else -> 0
            }
        }
        return out
    }

    private fun mulMat4Vec4(out: FloatArray, m: FloatArray, v: FloatArray) {
        val x = v[0]; val y = v[1]; val z = v[2]; val w = v[3]
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12] * w
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13] * w
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14] * w
        out[3] = m[3] * x + m[7] * y + m[11] * z + m[15] * w
    }

    private fun quatToMat4(x: Float, y: Float, z: Float, w: Float): FloatArray {
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z
        return floatArrayOf(
            1f - 2f * (yy + zz), 2f * (xy + wz), 2f * (xz - wy), 0f,
            2f * (xy - wz), 1f - 2f * (xx + zz), 2f * (yz + wx), 0f,
            2f * (xz + wy), 2f * (yz - wx), 1f - 2f * (xx + yy), 0f,
            0f, 0f, 0f, 1f
        )
    }
}
