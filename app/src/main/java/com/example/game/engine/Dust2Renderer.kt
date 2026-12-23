package com.example.game.engine

import android.content.res.AssetManager
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.example.game.core.BombState
import com.example.game.core.GameMode
import com.example.game.core.GraphicsQuality
import com.example.game.core.Team
import com.example.game.sim.GameSimulation
import com.example.game.sim.HudSnapshot
import com.example.game.weapons.GloveDef
import com.example.game.weapons.KnifeModel
import com.example.game.weapons.OwnedCosmetic
import com.example.game.weapons.SkinCatalog
import com.example.game.weapons.WeaponCatalog
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class Dust2Renderer(
    private val assets: AssetManager,
    private val sim: GameSimulation,
    private val onHudSnapshot: (HudSnapshot) -> Unit,
    private val onMapStatus: (String) -> Unit = {}
) : GLSurfaceView.Renderer {

    private lateinit var worldShader: ShaderProgram
    private lateinit var skinnedShader: ShaderProgram
    private lateinit var weaponPbrShader: ShaderProgram
    private lateinit var skyShader: ShaderProgram
    private lateinit var particleShader: ShaderProgram
    private lateinit var lineShader: ShaderProgram
    private val textures = ProceduralTextures()

    private var mapBatches: Map<Int, Mesh> = emptyMap()
    private var propsMesh: Mesh? = null
    private var skyMesh: Mesh? = null
    private var shadowDisc: Mesh? = null
    private var ctMesh: Mesh? = null
    private var tMesh: Mesh? = null
    private var c4Mesh: Mesh? = null

    // Rigged 3D CT & T character variations (assets/models/players/ct|t/*.glb)
    @Volatile private var cachedCtCharData: List<SkinnedCharacterData>? = null
    @Volatile private var cachedTCharData: List<SkinnedCharacterData>? = null
    @Volatile private var pendingCharsUpload = false
    @Volatile private var charsLoadAttempted = false
    private var ctCharAssets: List<SkinnedCharacterGpuAsset> = emptyList()
    private var tCharAssets: List<SkinnedCharacterGpuAsset> = emptyList()
    private val poseEvaluator = CharacterPoseEvaluator(24)
    private val actorWeaponMeshes = HashMap<String, Mesh>()
    private val handWorldMatrix = FloatArray(16)
    private val weaponMvpMatrix = FloatArray(16)
    private var frameCounter = 0

    // Real CS2 rigged PBR weapon GLBs (ak47.glb, m4a4.glb, awp.glb)
    @Volatile private var cachedWeaponGlbData: Map<String, LoadedWeaponGlb> = emptyMap()
    @Volatile private var pendingWeaponGlbUpload = false
    @Volatile private var weaponsLoadAttempted = false
    private val weaponGlbGpu = LinkedHashMap<String, WeaponGlbGpuAsset>()
    private val weaponPoseEvaluator = WeaponPoseEvaluator(8)
    private var weaponUploadOrder: List<String> = emptyList()
    private var weaponUploadIdx = 0
    private var smoothAdsBlend = 0f
    private var lastFrameDt = 0.016f

    // Real uploaded GLB map scene (assets/maps/dust2.glb)
    @Volatile private var cachedGlbScene: LoadedGlbScene? = null
    @Volatile private var pendingGlbScene: LoadedGlbScene? = null
    @Volatile private var glbLoadAttempted = false
    private var glbGpuPrimitives: List<GlbGpuPrimitive> = emptyList()
    private var glbUploadScene: LoadedGlbScene? = null
    private var glbUploadTexIds: IntArray? = null
    private var glbUploadTexCursor = 0
    @Volatile var loadedMapStatus: String = "Checking assets/maps/dust2.glb..."

    // Progressive character upload cursor (1 rigged soldier per frame to prevent frame stalls)
    private var charUploadCursor = 0

    // Frame-sliced GL startup step so Frame 1 clears immediately for SurfaceSyncGroup
    private var initStep = 0
    @Volatile private var loaderThreadStarted = false

    // Viewmodel cache keyed by weapon + skin + knife + glove + wear
    private var cachedVmKey: String = ""
    private var viewModelMesh: Mesh? = null

    // Optional preview mode for Inventory & Skins 3D inspector
    @Volatile var previewMode: Boolean = false
    @Volatile var previewWeaponId: String = "ak47"
    @Volatile var previewSkinId: String = "ember_stripe"
    @Volatile var previewKnifeModelId: String = KnifeModel.KARAMBIT.id
    @Volatile var previewWearFloat: Float = 0.05f
    @Volatile var previewYawDeg: Float = 25f
    @Volatile var previewPitchDeg: Float = 8f
    @Volatile var equippedCosmetics: List<OwnedCosmetic> = SkinCatalog.starterInventory()

    // Matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val skyVpMatrix = FloatArray(16)
    private val skyViewMatrix = FloatArray(16)
    private val vmProjMatrix = FloatArray(16)

    private var surfaceWidth = 1280
    private var surfaceHeight = 720
    private var lastFrameNs = System.nanoTime()
    private var hudAccum = 0f
    private var fpsAccum = 0f
    private var fpsFrames = 0
    private var currentFps = 60
    private var menuTime = 0f

    @Volatile private var glReady = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Keep onSurfaceCreated ultra-fast (<5ms) so SurfaceView never triggers SurfaceSyncGroup timeout.
        glReady = false
        initStep = 0
        glbGpuPrimitives = emptyList()
        glbUploadScene = null
        glbUploadTexIds = null
        glbUploadTexCursor = 0
        ctCharAssets = emptyList()
        tCharAssets = emptyList()
        charUploadCursor = 0
        actorWeaponMeshes.clear()
        weaponGlbGpu.clear()
        weaponUploadOrder = emptyList()
        weaponUploadIdx = 0
        viewModelMesh = null
        cachedVmKey = ""

        GLES30.glClearColor(0.18f, 0.24f, 0.34f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        // Reuse already-parsed GLB, characters & weapons after EGL context loss (e.g. Android 13 app switch)
        cachedGlbScene?.let { pendingGlbScene = it }
        if (cachedCtCharData != null && cachedTCharData != null) {
            pendingCharsUpload = true
        }
        if (cachedWeaponGlbData.isNotEmpty()) {
            pendingWeaponGlbUpload = true
        }
        lastFrameNs = System.nanoTime()
    }

    private fun startBackgroundAssetLoaderIfNeeded() {
        if (loaderThreadStarted) return
        loaderThreadStarted = true
        Thread {
            textures.prebuildAll()
            if (!glbLoadAttempted) {
                glbLoadAttempted = true
                val foundPath = GlbModelLoader.findDust2AssetPath(assets)
                if (foundPath != null) {
                    runCatching {
                        val scene = GlbModelLoader.loadFromAssets(assets, foundPath)
                        val collider = GlbMapCollider(scene)
                        sim.map.attachGlbCollider(collider)
                        cachedGlbScene = scene
                        pendingGlbScene = scene
                        val msg = "GLB: $foundPath (${scene.primitives.size} meshes, ${scene.totalTriangles} tris, ${scene.images.size} tex)"
                        loadedMapStatus = msg
                        onMapStatus(msg)
                        if (sim.gameMode != GameMode.MENU) {
                            sim.getActorsCopy().forEach { actor ->
                                val gy = collider.findGroundY(actor.pos.x, actor.pos.z, actor.pos.y)
                                actor.pos.y = gy
                                actor.lastPos.y = gy
                            }
                        }
                        Log.i("Dust2Renderer", msg)
                    }.onFailure { err ->
                        val msg = "GLB load failed: ${err.message}"
                        loadedMapStatus = msg
                        onMapStatus(msg)
                        Log.e("Dust2Renderer", msg, err)
                    }
                } else {
                    val msg = "GLB missing (expected assets/maps/dust2.glb) — using fallback geometry"
                    loadedMapStatus = msg
                    onMapStatus(msg)
                    Log.w("Dust2Renderer", msg)
                }
            }
            if (!charsLoadAttempted) {
                charsLoadAttempted = true
                runCatching {
                    val (ctList, tList) = SkinnedCharacterLoader.loadAllFromAssets(assets)
                    cachedCtCharData = ctList
                    cachedTCharData = tList
                    pendingCharsUpload = true
                    Log.i("Dust2Renderer", "Loaded rigged player GLBs: ${ctList.size} CT, ${tList.size} T")
                }.onFailure { err ->
                    Log.e("Dust2Renderer", "Player GLB load failed: ${err.message}", err)
                }
            }
            if (!weaponsLoadAttempted) {
                weaponsLoadAttempted = true
                val loaded = LinkedHashMap<String, LoadedWeaponGlb>()
                for (wid in WeaponGlbLoader.RIFLE_GLB_PATHS.keys) {
                    runCatching {
                        loaded[wid] = WeaponGlbLoader.loadFromAssets(assets, wid)
                    }.onFailure { err ->
                        Log.e("Dust2Renderer", "Weapon GLB load failed for '$wid': ${err.message}", err)
                    }
                }
                if (loaded.isNotEmpty()) {
                    cachedWeaponGlbData = loaded
                    pendingWeaponGlbUpload = true
                    Log.i("Dust2Renderer", "Loaded real CS2 rifle GLBs: ${loaded.keys.joinToString()}")
                }
            }
        }.apply {
            name = "cs2-asset-loader"
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        // Frame-sliced startup ensures Frame 1 finishes eglSwapBuffers() immediately (<10ms).
        when (initStep) {
            0 -> {
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                initStep = 1
                lastFrameNs = System.nanoTime()
                return
            }
            1 -> {
                worldShader = ShaderProgram(ShaderProgram.WORLD_VERTEX_SHADER, ShaderProgram.WORLD_FRAGMENT_SHADER)
                skyShader = ShaderProgram(ShaderProgram.SKY_VERTEX_SHADER, ShaderProgram.SKY_FRAGMENT_SHADER)
                skyMesh = GeometryBuilders.buildSkyCube().also { it.upload() }
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                initStep = 2
                lastFrameNs = System.nanoTime()
                return
            }
            2 -> {
                particleShader = ShaderProgram(ShaderProgram.PARTICLE_VERTEX_SHADER, ShaderProgram.PARTICLE_FRAGMENT_SHADER)
                lineShader = ShaderProgram(ShaderProgram.LINE_VERTEX_SHADER, ShaderProgram.LINE_FRAGMENT_SHADER)
                mapBatches = GeometryBuilders.buildDust2Batches(sim.map)
                mapBatches.values.forEach { it.upload() }
                propsMesh = GeometryBuilders.buildPropsMesh(sim.map).also { it.upload() }
                shadowDisc = GeometryBuilders.buildShadowDisc().also { it.upload() }
                ctMesh = GeometryBuilders.buildCharacterMesh(Team.CT).also { it.upload() }
                tMesh = GeometryBuilders.buildCharacterMesh(Team.T).also { it.upload() }
                c4Mesh = GeometryBuilders.buildPlantedC4Mesh().also { it.upload() }
                initStep = 3
                lastFrameNs = System.nanoTime()
                return
            }
            3 -> {
                skinnedShader = ShaderProgram(ShaderProgram.SKINNED_VERTEX_SHADER, ShaderProgram.WORLD_FRAGMENT_SHADER)
                initStep = 4
                lastFrameNs = System.nanoTime()
                return
            }
            4 -> {
                weaponPbrShader = ShaderProgram(ShaderProgram.WEAPON_PBR_VERTEX_SHADER, ShaderProgram.WEAPON_PBR_FRAGMENT_SHADER)
                initStep = 5
                glReady = true
                startBackgroundAssetLoaderIfNeeded()
                lastFrameNs = System.nanoTime()
                return
            }
        }
        if (!glReady) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }

        // Progressive upload for dust2.glb (max 4 textures/frame so frame time stays smooth!)
        pendingGlbScene?.let { scene ->
            pendingGlbScene = null
            glbUploadScene = scene
            glbUploadTexIds = IntArray(scene.images.size)
            glbUploadTexCursor = 0
        }
        val uScene = glbUploadScene
        val uTexIds = glbUploadTexIds
        if (uScene != null && uTexIds != null) {
            if (glbUploadTexCursor < uScene.images.size) {
                val end = (glbUploadTexCursor + 4).coerceAtMost(uScene.images.size)
                for (i in glbUploadTexCursor until end) {
                    uTexIds[i] = GlbModelLoader.uploadSingleTexture(uScene, i)
                }
                glbUploadTexCursor = end
            } else {
                glbGpuPrimitives.forEach { it.mesh.release() }
                glbGpuPrimitives = GlbModelLoader.uploadPrimitivesWithTextures(uScene, uTexIds)
                glbUploadScene = null
                glbUploadTexIds = null
                Log.i("Dust2Renderer", "Uploaded ${glbGpuPrimitives.size} GLB GPU primitives progressively")
            }
        }

        // Progressive upload for rigged CT & T soldier GLBs (1 character per frame!)
        if (pendingCharsUpload) {
            val ctData = cachedCtCharData
            val tData = cachedTCharData
            if (ctData != null && tData != null) {
                val totalChars = ctData.size + tData.size
                if (charUploadCursor == 0) {
                    ctCharAssets.forEach { it.release() }
                    tCharAssets.forEach { it.release() }
                    ctCharAssets = emptyList()
                    tCharAssets = emptyList()
                }
                if (charUploadCursor < ctData.size) {
                    ctCharAssets = ctCharAssets + SkinnedCharacterLoader.uploadToGpu(ctData[charUploadCursor])
                    charUploadCursor++
                } else if (charUploadCursor < totalChars) {
                    val tIdx = charUploadCursor - ctData.size
                    tCharAssets = tCharAssets + SkinnedCharacterLoader.uploadToGpu(tData[tIdx])
                    charUploadCursor++
                } else {
                    pendingCharsUpload = false
                    charUploadCursor = 0
                    Log.i("Dust2Renderer", "Uploaded ${ctCharAssets.size} CT and ${tCharAssets.size} T rigged GPU soldiers progressively")
                }
            }
        }
        if (glbGpuPrimitives.isEmpty()) {
            textures.uploadPending(maxPerFrame = 2)
        }

        // Progressive upload for real CS2 rifle GLBs (1 PBR texture map per frame -> zero frame stalls!)
        if (pendingWeaponGlbUpload) {
            val wMap = cachedWeaponGlbData
            if (wMap.isNotEmpty()) {
                if (weaponUploadOrder.isEmpty()) {
                    weaponGlbGpu.values.forEach { it.release() }
                    weaponGlbGpu.clear()
                    weaponUploadOrder = wMap.keys.toList()
                    weaponUploadIdx = 0
                    for ((wid, data) in wMap) {
                        weaponGlbGpu[wid] = WeaponGlbGpuAsset(data)
                    }
                }
                if (weaponUploadIdx < weaponUploadOrder.size) {
                    val wid = weaponUploadOrder[weaponUploadIdx]
                    val maxTex = if (sim.settings.graphicsQuality == GraphicsQuality.ULTRA || sim.settings.graphicsQuality == GraphicsQuality.HIGH) 1024 else 512
                    val done = weaponGlbGpu[wid]?.uploadNextStep(maxTex) ?: true
                    if (done) {
                        weaponUploadIdx++
                        Log.i("Dust2Renderer", "Uploaded real CS2 weapon PBR GLB: $wid")
                    }
                } else {
                    pendingWeaponGlbUpload = false
                }
            }
        }
        frameCounter++

        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) * 1e-9f).coerceIn(0.001f, 0.05f)
        lastFrameDt = dt
        lastFrameNs = now
        menuTime += dt

        fpsFrames++
        fpsAccum += dt
        if (fpsAccum >= 0.5f) {
            currentFps = (fpsFrames / fpsAccum).toInt().coerceAtLeast(1)
            fpsFrames = 0
            fpsAccum = 0f
        }

        // Advance simulation
        if (sim.gameMode != GameMode.MENU && !previewMode) {
            sim.step(dt)
            hudAccum += dt
            if (hudAccum >= 0.045f) {
                hudAccum = 0f
                onHudSnapshot(sim.getSnapshot(currentFps))
            }
        }

        val quality = sim.settings.graphicsQuality
        val aspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()

        if (previewMode) {
            drawWeaponPreview(aspect, quality)
            return
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Camera setup
        val camActor = if (sim.gameMode != GameMode.MENU) sim.activeCameraActor() else null
        val camX: Float
        val camY: Float
        val camZ: Float
        val lookX: Float
        val lookY: Float
        val lookZ: Float
        var fov = 72f

        if (camActor != null) {
            val activeW = camActor.activeWeapon()
            if (sim.adsActive && camActor.isLocalPlayer) {
                fov = activeW.adsFov
            }
            val shake = sim.getScreenShake() * 0.45f
            val bobY = if (camActor.vel.lengthXZ() > 1.0f && camActor.onGround) {
                sin(camActor.walkBobPhase) * 0.042f
            } else 0f
            camX = camActor.pos.x
            camY = camActor.pos.y + camActor.eyeHeight(sim.isCompetitiveLan()) + bobY
            camZ = camActor.pos.z

            val yaw = (camActor.yaw + camActor.recoilYawOffset * 0.5f) * (PI.toFloat() / 180f)
            val pitch = (camActor.pitch + camActor.recoilOffset * 0.65f + sin(menuTime * 42f) * shake) * (PI.toFloat() / 180f)
            val cp = cos(pitch)
            lookX = camX + sin(yaw) * cp
            lookY = camY + sin(pitch)
            lookZ = camZ - cos(yaw) * cp
        } else {
            // Cinematic Dust II orbit camera centered over the real dust2.glb map
            val ang = menuTime * 0.14f
            camX = 2f + cos(ang) * 34f
            camY = 20f + sin(ang * 0.7f) * 3.0f
            camZ = -6f + sin(ang) * 30f
            lookX = 2f
            lookY = 4.2f
            lookZ = -8f
        }

        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.15f, quality.drawDistance)
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 1. Skybox dome
        drawSkybox()

        // 2. Dust II World Geometry
        worldShader.use()
        GLES30.glUniform3f(worldShader.uniform("uCamPos"), camX, camY, camZ)
        GLES30.glUniform3f(worldShader.uniform("uSunDir"), 0.52f, 0.76f, 0.38f)
        GLES30.glUniform3f(worldShader.uniform("uSunColor"), 1.0f, 0.91f, 0.74f)
        GLES30.glUniform3f(worldShader.uniform("uFogColor"), 0.85f, 0.77f, 0.64f)
        GLES30.glUniform1f(worldShader.uniform("uFogDensity"), quality.fogDensity)
        GLES30.glUniform1f(worldShader.uniform("uEnableSpec"), if (quality.enableSpecular) 1f else 0f)
        GLES30.glUniform1f(worldShader.uniform("uEnableDynLight"), if (quality.enableDynamicLights) 1f else 0f)
        GLES30.glUniform3f(worldShader.uniform("uDynLightPos"), sim.dynLightPos.x, sim.dynLightPos.y, sim.dynLightPos.z)
        GLES30.glUniform3f(worldShader.uniform("uDynLightColor"), sim.dynLightColor.x, sim.dynLightColor.y, sim.dynLightColor.z)
        GLES30.glUniform1f(worldShader.uniform("uDynLightRadius"), sim.dynLightRadius)
        GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)
        GLES30.glUniform3f(worldShader.uniform("uTint"), 1f, 1f, 1f)
        GLES30.glUniform1f(worldShader.uniform("uMetallic"), 0.10f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(worldShader.uniform("uModel"), 1, false, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(worldShader.uniform("uMVP"), 1, false, mvpMatrix, 0)
        GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 1f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(worldShader.uniform("uTexture"), 0)

        GLES30.glUniform1f(worldShader.uniform("uAlphaCutoff"), 0f)
        if (glbGpuPrimitives.isNotEmpty()) {
            // Render the REAL uploaded Dust II GLB map preserving all meshes, PBR materials & textures
            for (gp in glbGpuPrimitives) {
                val m = gp.material
                if (m.doubleSided) GLES30.glDisable(GLES30.GL_CULL_FACE) else GLES30.glEnable(GLES30.GL_CULL_FACE)
                val isBlend = m.alphaMode == "BLEND"
                if (isBlend) {
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                }
                GLES30.glUniform1f(worldShader.uniform("uAlphaCutoff"), if (m.alphaMode == "MASK") m.alphaCutoff else 0f)
                GLES30.glUniform1f(worldShader.uniform("uMetallic"), m.metallic)
                GLES30.glUniform3f(worldShader.uniform("uTint"), 1f, 1f, 1f)
                if (gp.textureId != 0) {
                    GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 1f)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gp.textureId)
                } else {
                    GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
                }
                gp.mesh.draw()
                if (isBlend) GLES30.glDisable(GLES30.GL_BLEND)
            }
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glUniform1f(worldShader.uniform("uAlphaCutoff"), 0f)
        } else {
            for ((matId, mesh) in mapBatches) {
                val texId = textures.get(matId)
                if (texId != 0) {
                    GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 1f)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
                } else {
                    GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
                    val (fr, fg, fb) = fallbackMaterialTint(matId)
                    GLES30.glUniform3f(worldShader.uniform("uTint"), fr, fg, fb)
                }
                val spec = if (matId == 5) 0.68f else 0.08f
                GLES30.glUniform1f(worldShader.uniform("uMetallic"), spec)
                mesh.draw()
                if (texId == 0) GLES30.glUniform3f(worldShader.uniform("uTint"), 1f, 1f, 1f)
            }
            // Decorative props (only needed for fallback map)
            GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
            GLES30.glUniform1f(worldShader.uniform("uMetallic"), 0.25f)
            propsMesh?.draw()
        }
        GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)

        // 3. Actors (Rigged Animated 3D CT/T Soldiers with LOD, Frustum Culling & handR Weapon Attachment)
        val actors = sim.getActorsCopy()
        val fwdX = lookX - camX
        val fwdZ = lookZ - camZ
        val fwdLen = kotlin.math.sqrt(fwdX * fwdX + fwdZ * fwdZ).coerceAtLeast(0.001f)
        val camFwdX = fwdX / fwdLen
        val camFwdZ = fwdZ / fwdLen

        val hasRigged = ctCharAssets.isNotEmpty() && tCharAssets.isNotEmpty()
        for (a in actors) {
            if (camActor != null && a.id == camActor.id) continue
            // Keep dead soldiers visible lying on ground for up to 28s
            if (!a.alive && a.deathTimer > 28f) continue

            val dx = a.pos.x - camX
            val dy = a.pos.y - camY
            val dz = a.pos.z - camZ
            val dist = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            val maxDrawDist = if (a.alive) quality.drawDistance else 44f
            if (dist > maxDrawDist) continue

            // Frustum behind-camera culling (generous margin for close melee/death poses)
            if (dist > 3.5f) {
                val dot = (dx * camFwdX + dz * camFwdZ) / kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                if (dot < -0.25f) continue
            }

            val visScale = a.clampedModelScale()

            // Contact shadow disc
            if (quality.enableShadows && dist < 52f) {
                worldShader.use()
                GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
                GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glDepthMask(false)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, a.pos.x, a.pos.y + 0.02f, a.pos.z)
                val shScale = visScale * (if (a.alive) 1.0f else 1.45f)
                Matrix.scaleM(modelMatrix, 0, shScale, 1f, shScale)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
                GLES30.glUniformMatrix4fv(worldShader.uniform("uModel"), 1, false, modelMatrix, 0)
                GLES30.glUniformMatrix4fv(worldShader.uniform("uMVP"), 1, false, mvpMatrix, 0)
                shadowDisc?.draw()
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)
            }

            // World transform: uniform scale (no limb distortion!), Actor yaw 0 = -Z, GLB faces +Z
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, a.pos.x, a.pos.y, a.pos.z)
            Matrix.rotateM(modelMatrix, 0, -a.yaw + 180f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, visScale, visScale, visScale)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

            if (hasRigged) {
                val pool = if (a.team == Team.CT) ctCharAssets else tCharAssets
                val charAsset = pool[a.modelVariantIdx.mod(pool.size)]

                // Evaluate skeletal pose with smooth crossfade blending
                val evalTime = if (a.alive) a.animTime else a.deathTimer
                poseEvaluator.evaluate(
                    character = charAsset.data,
                    currState = if (a.alive) a.animState else CharacterAnimState.DEATH,
                    currTimeSec = evalTime,
                    prevState = if (a.alive) a.prevAnimState else null,
                    prevTimeSec = a.prevAnimTime,
                    blendAlpha = if (a.alive) a.animBlend else 1.0f
                )

                // Draw GPU-skinned soldier mesh with LOD0 (< 24m) / LOD1 (>= 24m)
                skinnedShader.use()
                GLES30.glUniform3f(skinnedShader.uniform("uCamPos"), camX, camY, camZ)
                GLES30.glUniform3f(skinnedShader.uniform("uSunDir"), 0.52f, 0.76f, 0.38f)
                GLES30.glUniform3f(skinnedShader.uniform("uSunColor"), 1.0f, 0.91f, 0.74f)
                GLES30.glUniform3f(skinnedShader.uniform("uFogColor"), 0.85f, 0.77f, 0.64f)
                GLES30.glUniform1f(skinnedShader.uniform("uFogDensity"), quality.fogDensity)
                GLES30.glUniform1f(skinnedShader.uniform("uEnableSpec"), if (quality.enableSpecular) 1f else 0f)
                GLES30.glUniform1f(skinnedShader.uniform("uEnableDynLight"), if (quality.enableDynamicLights) 1f else 0f)
                GLES30.glUniform3f(skinnedShader.uniform("uDynLightPos"), sim.dynLightPos.x, sim.dynLightPos.y, sim.dynLightPos.z)
                GLES30.glUniform3f(skinnedShader.uniform("uDynLightColor"), sim.dynLightColor.x, sim.dynLightColor.y, sim.dynLightColor.z)
                GLES30.glUniform1f(skinnedShader.uniform("uDynLightRadius"), sim.dynLightRadius)
                GLES30.glUniform1f(skinnedShader.uniform("uAlphaCutoff"), 0f)
                GLES30.glUniform1f(skinnedShader.uniform("uMetallic"), 0.22f)
                GLES30.glUniform3f(skinnedShader.uniform("uTint"), 1f, 1f, 1f)
                GLES30.glUniform1f(skinnedShader.uniform("uEmissive"), if (a.muzzleFlashTimer > 0f) 0.38f else 0.04f)
                GLES30.glUniformMatrix4fv(skinnedShader.uniform("uModel"), 1, false, modelMatrix, 0)
                GLES30.glUniformMatrix4fv(skinnedShader.uniform("uMVP"), 1, false, mvpMatrix, 0)
                GLES30.glUniformMatrix4fv(skinnedShader.uniform("uBones[0]"), 24, false, poseEvaluator.skinMatrices, 0)

                if (charAsset.textureId != 0) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, charAsset.textureId)
                    GLES30.glUniform1i(skinnedShader.uniform("uTexture"), 0)
                    GLES30.glUniform1f(skinnedShader.uniform("uUseTexture"), 1f)
                } else {
                    GLES30.glUniform1f(skinnedShader.uniform("uUseTexture"), 0f)
                }

                val useLod1 = dist >= (if (quality == GraphicsQuality.ULTRA || quality == GraphicsQuality.HIGH) 26f else 18f)
                if (useLod1) charAsset.lod1.draw() else charAsset.lod0.draw()

                // Attach actual equipped 3D weapon cleanly to the handR bone socket!
                if (a.alive && dist < 48f) {
                    Matrix.multiplyMM(handWorldMatrix, 0, modelMatrix, 0, poseEvaluator.handRModelMatrix, 0)
                    Matrix.translateM(handWorldMatrix, 0, 0f, -0.02f, 0.08f)
                    Matrix.rotateM(handWorldMatrix, 0, 180f, 0f, 1f, 0f)
                    val realGun = if (dist < 24f) weaponGlbGpu[a.activeWeaponId]?.takeIf { it.isReady } else null
                    if (realGun != null) {
                        val p = realGun.data.gripPivot
                        Matrix.scaleM(handWorldMatrix, 0, 0.88f, 0.88f, 0.88f)
                        Matrix.translateM(handWorldMatrix, 0, -p.x, -p.y, -p.z)
                        Matrix.multiplyMM(weaponMvpMatrix, 0, vpMatrix, 0, handWorldMatrix, 0)
                        weaponPoseEvaluator.evaluateRest(realGun.data)
                        drawWeaponPbrMesh(
                            gpu = realGun,
                            modelMat = handWorldMatrix,
                            mvpMat = weaponMvpMatrix,
                            camX = camX, camY = camY, camZ = camZ,
                            quality = quality,
                            emissive = if (a.muzzleFlashTimer > 0f) 0.55f else 0.03f,
                            skin = null,
                            wear = 0f,
                            patternSeed = 0
                        )
                    } else {
                        val wMesh = getOrBuildThirdPersonWeapon(a.activeWeaponId)
                        Matrix.scaleM(handWorldMatrix, 0, 0.92f, 0.92f, 0.92f)
                        Matrix.multiplyMM(weaponMvpMatrix, 0, vpMatrix, 0, handWorldMatrix, 0)
                        worldShader.use()
                        GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
                        GLES30.glUniform1f(worldShader.uniform("uMetallic"), 0.55f)
                        GLES30.glUniform1f(worldShader.uniform("uEmissive"), if (a.muzzleFlashTimer > 0f) 0.55f else 0.02f)
                        GLES30.glUniformMatrix4fv(worldShader.uniform("uModel"), 1, false, handWorldMatrix, 0)
                        GLES30.glUniformMatrix4fv(worldShader.uniform("uMVP"), 1, false, weaponMvpMatrix, 0)
                        wMesh.draw()
                        GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)
                    }
                }
            } else if (a.alive) {
                // Brief startup fallback before background rigged GLB finishes uploading
                worldShader.use()
                GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
                GLES30.glUniformMatrix4fv(worldShader.uniform("uModel"), 1, false, modelMatrix, 0)
                GLES30.glUniformMatrix4fv(worldShader.uniform("uMVP"), 1, false, mvpMatrix, 0)
                GLES30.glUniform1f(worldShader.uniform("uMetallic"), 0.28f)
                GLES30.glUniform1f(worldShader.uniform("uEmissive"), if (a.muzzleFlashTimer > 0f) 0.45f else 0f)
                if (a.team == Team.CT) ctMesh?.draw() else tMesh?.draw()
                GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)
            }
        }
        worldShader.use()
        GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
        GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)

        // 4. Planted or Dropped C4 Explosive
        if (sim.bombState == BombState.PLANTED || sim.bombState == BombState.DROPPED) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sim.bombPos.x, sim.bombPos.y + 0.02f, sim.bombPos.z)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES30.glUniformMatrix4fv(worldShader.uniform("uModel"), 1, false, modelMatrix, 0)
            GLES30.glUniformMatrix4fv(worldShader.uniform("uMVP"), 1, false, mvpMatrix, 0)
            GLES30.glUniform1f(worldShader.uniform("uEmissive"), if (sim.bombState == BombState.PLANTED && (menuTime * 6f).toInt() % 2 == 0) 0.35f else 0.0f)
            c4Mesh?.draw()
            GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)
        }

        // 5. Particles & Bullet Tracers
        sim.particles.draw(particleShader, lineShader, vpMatrix, surfaceHeight.toFloat(), quality.maxParticles)

        // 6. First-Person Viewmodel (depth-cleared pass so gun NEVER clips into walls!)
        if (camActor != null && camActor.alive) {
            val isSniperScoped = sim.adsActive && camActor.activeWeapon().scopeStyle.name == "SNIPER_MIL_DOT"
            if (!isSniperScoped) {
                drawFirstPersonViewModel(
                    aspect = aspect,
                    weaponId = camActor.activeWeaponId,
                    walkBob = camActor.walkBobPhase,
                    recoil = camActor.recoilOffset,
                    recoilYaw = camActor.recoilYawOffset,
                    reloadTimer = camActor.reloadTimer,
                    switchTimer = camActor.switchAnimTimer,
                    drawAnimTimer = camActor.drawAnimTimer,
                    shootAnimTimer = camActor.shootAnimTimer,
                    inspectTimer = camActor.inspectTimer,
                    attackSwing = camActor.attackSwingTimer,
                    muzzleFlash = camActor.muzzleFlashTimer,
                    moveSpeed = camActor.vel.lengthXZ(),
                    quality = quality
                )
            }
        }
    }

    private fun drawSkybox() {
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(false)
        GLES30.glCullFace(GLES30.GL_FRONT)
        System.arraycopy(viewMatrix, 0, skyViewMatrix, 0, 16)
        skyViewMatrix[12] = 0f; skyViewMatrix[13] = 0f; skyViewMatrix[14] = 0f
        Matrix.multiplyMM(skyVpMatrix, 0, projMatrix, 0, skyViewMatrix, 0)
        skyShader.use()
        GLES30.glUniformMatrix4fv(skyShader.uniform("uVP"), 1, false, skyVpMatrix, 0)
        GLES30.glUniform3f(skyShader.uniform("uSunDir"), 0.52f, 0.76f, 0.38f)
        skyMesh?.draw()
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glDepthMask(true)
        GLES30.glDepthFunc(GLES30.GL_LESS)
    }

    private fun drawFirstPersonViewModel(
        aspect: Float,
        weaponId: String,
        walkBob: Float,
        recoil: Float,
        recoilYaw: Float,
        reloadTimer: Float,
        switchTimer: Float,
        drawAnimTimer: Float,
        shootAnimTimer: Float,
        inspectTimer: Float,
        attackSwing: Float,
        muzzleFlash: Float,
        moveSpeed: Float,
        quality: GraphicsQuality
    ) {
        val weapon = WeaponCatalog.get(weaponId)
        val equippedSkinCosm = equippedCosmetics.firstOrNull { it.equipped && it.itemType == "WEAPON_SKIN" && it.targetWeaponId == weaponId }
        val equippedKnifeCosm = equippedCosmetics.firstOrNull { it.equipped && it.itemType == "KNIFE" }
        val equippedGloveCosm = equippedCosmetics.firstOrNull { it.equipped && it.itemType == "GLOVE" }

        val skin = when {
            weapon.isKnife -> equippedKnifeCosm?.let { SkinCatalog.getSkin(it.skinId) }
            else -> equippedSkinCosm?.let { SkinCatalog.getSkin(it.skinId) }
        }
        val knife = if (weapon.isKnife) equippedKnifeCosm?.let { SkinCatalog.getKnife(it.knifeModelId) } ?: KnifeModel.KARAMBIT else null
        val glove: GloveDef = equippedGloveCosm?.let { SkinCatalog.getGlove(it.skinId) } ?: SkinCatalog.gloves.first()
        val wear = if (weapon.isKnife) equippedKnifeCosm?.wearFloat ?: 0.05f else equippedSkinCosm?.wearFloat ?: 0.05f
        val seed = if (weapon.isKnife) equippedKnifeCosm?.patternSeed ?: 412 else equippedSkinCosm?.patternSeed ?: 412

        val adsTarget = if (sim.adsActive) 1f else 0f
        smoothAdsBlend += (adsTarget - smoothAdsBlend) * (lastFrameDt * 12f).coerceIn(0f, 1f)
        val bobAmt = (moveSpeed / 6.4f).coerceIn(0f, 1f)
        val bobX = cos(walkBob) * 0.011f * bobAmt
        val bobY = kotlin.math.abs(sin(walkBob)) * -0.013f * bobAmt
        val idleBreathX = sin(menuTime * 1.4f) * 0.0022f
        val idleBreathY = cos(menuTime * 2.1f) * 0.0028f

        // Prefer REAL uploaded CS2 rigged PBR GLB models for AK-47, M4A4, and AWP
        val realGun = weaponGlbGpu[weaponId]?.takeIf { it.isReady }
        if (realGun != null) {
            val data = realGun.data
            // Select authentic Source 2 rigged bone animation clip synced to live gameplay timers
            val clip: WeaponAnimClip
            val clipTime: Float
            when {
                reloadTimer > 0f -> {
                    clip = WeaponAnimClip.RELOAD
                    val total = weapon.reloadTimeSec.coerceAtLeast(0.1f)
                    val progress = ((total - reloadTimer) / total).coerceIn(0f, 1f)
                    val dur = data.clips[clip.gltfName]?.durationSec ?: 2.5f
                    clipTime = progress * dur
                }
                drawAnimTimer > 0f -> {
                    clip = WeaponAnimClip.DRAW
                    val total = when (weaponId) {
                        "ak47" -> 0.92f; "m4a4" -> 0.96f; "awp" -> 1.15f; else -> 0.45f
                    }
                    val progress = ((total - drawAnimTimer) / total).coerceIn(0f, 1f)
                    val dur = data.clips[clip.gltfName]?.durationSec ?: 1.0f
                    clipTime = progress * dur
                }
                shootAnimTimer > 0f -> {
                    clip = WeaponAnimClip.SHOOT
                    val total = when (weaponId) {
                        "ak47" -> 0.55f; "m4a4" -> 0.32f; "awp" -> 1.48f; else -> 0.25f
                    }
                    val progress = ((total - shootAnimTimer) / total).coerceIn(0f, 1f)
                    val dur = data.clips[clip.gltfName]?.durationSec ?: 0.5f
                    clipTime = progress * dur
                }
                inspectTimer > 0f -> {
                    clip = WeaponAnimClip.INSPECT
                    val total = when (weaponId) {
                        "ak47" -> 4.2f; "m4a4" -> 4.4f; "awp" -> 4.6f; else -> 2.6f
                    }
                    val progress = ((total - inspectTimer) / total).coerceIn(0f, 1f)
                    val dur = data.clips[clip.gltfName]?.durationSec ?: 4.0f
                    clipTime = progress * dur
                }
                else -> {
                    clip = WeaponAnimClip.IDLE
                    clipTime = menuTime
                }
            }
            weaponPoseEvaluator.evaluateClip(data, clip, clipTime, anchorRootHand = true)

            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            Matrix.perspectiveM(vmProjMatrix, 0, if (weaponId == "awp") 60f else 62f, aspect, 0.04f, 10f)

            // Tuned per-rifle CS2 first-person anchors (grip-centered, barrel pointing downrange -Z)
            val hipX = when (weaponId) { "ak47" -> 0.21f; "m4a4" -> 0.20f; "awp" -> 0.22f; else -> 0.20f }
            val hipY = when (weaponId) { "ak47" -> -0.17f; "m4a4" -> -0.16f; "awp" -> -0.19f; else -> -0.16f }
            val hipZ = when (weaponId) { "ak47" -> -0.34f; "m4a4" -> -0.33f; "awp" -> -0.36f; else -> -0.34f }
            val vmScale = when (weaponId) { "ak47" -> 0.96f; "m4a4" -> 0.98f; "awp" -> 0.86f; else -> 0.95f }

            val adsX = 0f
            val adsY = when (weaponId) { "ak47" -> -0.105f; "m4a4" -> -0.115f; else -> -0.12f }
            val adsZ = hipZ + 0.05f

            val drawNorm = if (drawAnimTimer > 0f) {
                val tot = when (weaponId) { "ak47" -> 0.92f; "m4a4" -> 0.96f; "awp" -> 1.15f; else -> 0.45f }
                (drawAnimTimer / tot).coerceIn(0f, 1f)
            } else 0f
            val drawDrop = sin(drawNorm * PI.toFloat() * 0.5f) * 0.22f
            val drawRoll = drawNorm * -28f

            val reloadAmt = if (reloadTimer > 0f) {
                val p = ((weapon.reloadTimeSec - reloadTimer) / weapon.reloadTimeSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                sin(p * PI.toFloat())
            } else 0f

            Matrix.setIdentityM(modelMatrix, 0)
            val baseX = hipX + (adsX - hipX) * smoothAdsBlend + bobX + idleBreathX - recoilYaw * 0.008f
            val baseY = hipY + (adsY - hipY) * smoothAdsBlend + bobY + idleBreathY - drawDrop - reloadAmt * 0.11f - switchTimer * 0.22f
            val baseZ = hipZ + (adsZ - hipZ) * smoothAdsBlend + recoil * 0.017f
            Matrix.translateM(modelMatrix, 0, baseX, baseY, baseZ)

            // Recoil kick + subtle micro-roll torque
            Matrix.rotateM(modelMatrix, 0, recoil * 2.1f, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, recoilYaw * 1.4f + drawRoll, 0f, 0f, 1f)

            // Draw tilt-up animation
            if (drawNorm > 0.001f) {
                Matrix.rotateM(modelMatrix, 0, -drawNorm * 24f, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, drawNorm * 18f, 0f, 1f, 0f)
            }

            // Reload tactical cant & mag-well presentation
            if (reloadAmt > 0.001f) {
                Matrix.rotateM(modelMatrix, 0, reloadAmt * 28f, 0f, 0f, 1f)
                Matrix.rotateM(modelMatrix, 0, -reloadAmt * 14f, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, reloadAmt * 16f, 0f, 1f, 0f)
            }

            // CS2-style two-sided weapon inspect showcase
            if (inspectTimer > 0f) {
                val total = when (weaponId) { "ak47" -> 4.2f; "m4a4" -> 4.4f; "awp" -> 4.6f; else -> 2.6f }
                val t = ((total - inspectTimer) / total).coerceIn(0f, 1f)
                val env = sin(t * PI.toFloat())
                Matrix.translateM(modelMatrix, 0, -0.05f * env, 0.045f * env, -0.03f * env)
                Matrix.rotateM(modelMatrix, 0, sin(t * PI.toFloat() * 2f) * 48f, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, env * 24f, 0f, 0f, 1f)
                Matrix.rotateM(modelMatrix, 0, sin(t * PI.toFloat() * 3f) * 10f, 1f, 0f, 0f)
            }

            // Flip GLB +Z muzzle forward into camera -Z downrange (keeps bolt handles on authentic right side +X)
            Matrix.rotateM(modelMatrix, 0, 180f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, vmScale, vmScale, vmScale)
            Matrix.translateM(modelMatrix, 0, -data.gripPivot.x, -data.gripPivot.y, -data.gripPivot.z)
            Matrix.multiplyMM(mvpMatrix, 0, vmProjMatrix, 0, modelMatrix, 0)

            drawWeaponPbrMesh(
                gpu = realGun,
                modelMat = modelMatrix,
                mvpMat = mvpMatrix,
                camX = 0f, camY = 0f, camZ = 0f,
                quality = quality,
                emissive = if (muzzleFlash > 0f) 0.42f else 0.06f,
                skin = skin?.takeIf { it.id != "factory_original" },
                wear = wear,
                patternSeed = seed
            )
            return
        }

        // Fallback procedural viewmodel for non-GLB weapons (pistols, SMGs, knives, grenades, C4)
        val key = "$weaponId|${skin?.id ?: "def"}|${knife?.id ?: "none"}|${glove.id}|${(wear * 100).toInt()}"
        if (key != cachedVmKey || viewModelMesh == null) {
            viewModelMesh?.release()
            viewModelMesh = GeometryBuilders.buildWeaponViewModel(weapon, skin, knife, glove, wear, includeHands = true).also { it.upload() }
            cachedVmKey = key
        }

        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        Matrix.perspectiveM(vmProjMatrix, 0, 62f, aspect, 0.05f, 10f)
        worldShader.use()
        GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
        GLES30.glUniform1f(worldShader.uniform("uFogDensity"), 0f)
        GLES30.glUniform3f(worldShader.uniform("uCamPos"), 0f, 0f, 0f)
        GLES30.glUniform1f(worldShader.uniform("uMetallic"), skin?.metallic ?: 0.45f)
        GLES30.glUniform1f(worldShader.uniform("uEmissive"), if (muzzleFlash > 0f) 0.35f else 0.08f)

        Matrix.setIdentityM(modelMatrix, 0)
        val baseX = (0.19f * (1f - smoothAdsBlend)) + bobX
        val baseY = -0.14f + 0.04f * smoothAdsBlend + bobY - switchTimer * 0.45f - (if (reloadTimer > 0f) 0.14f else 0f)
        val baseZ = -0.34f + recoil * 0.018f
        Matrix.translateM(modelMatrix, 0, baseX, baseY, baseZ)

        Matrix.rotateM(modelMatrix, 0, recoil * 2.2f, 1f, 0f, 0f)
        if (reloadTimer > 0f) {
            Matrix.rotateM(modelMatrix, 0, sin(reloadTimer * 6f) * 32f, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, -24f, 1f, 0f, 0f)
        }
        if (inspectTimer > 0f) {
            val t = (2.6f - inspectTimer.coerceAtMost(2.6f)) / 2.6f
            Matrix.rotateM(modelMatrix, 0, sin(t * PI.toFloat() * 2f) * 42f, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, sin(t * PI.toFloat()) * 22f, 0f, 0f, 1f)
        }
        if (attackSwing > 0f) {
            val s = sin((attackSwing / 0.28f) * PI.toFloat())
            Matrix.rotateM(modelMatrix, 0, -s * 58f, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, -s * 35f, 1f, 0f, 0f)
        }

        GLES30.glUniformMatrix4fv(worldShader.uniform("uModel"), 1, false, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vmProjMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(worldShader.uniform("uMVP"), 1, false, mvpMatrix, 0)
        viewModelMesh?.draw()
        GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)
    }

    private fun drawWeaponPbrMesh(
        gpu: WeaponGlbGpuAsset,
        modelMat: FloatArray,
        mvpMat: FloatArray,
        camX: Float,
        camY: Float,
        camZ: Float,
        quality: GraphicsQuality,
        emissive: Float,
        skin: com.example.game.weapons.SkinDef?,
        wear: Float,
        patternSeed: Int
    ) {
        weaponPbrShader.use()
        GLES30.glUniformMatrix4fv(weaponPbrShader.uniform("uModel"), 1, false, modelMat, 0)
        GLES30.glUniformMatrix4fv(weaponPbrShader.uniform("uMVP"), 1, false, mvpMat, 0)
        GLES30.glUniformMatrix4fv(weaponPbrShader.uniform("uBones[0]"), 8, false, weaponPoseEvaluator.skinMatrices, 0)

        GLES30.glUniform3f(weaponPbrShader.uniform("uCamPos"), camX, camY, camZ)
        GLES30.glUniform3f(weaponPbrShader.uniform("uSunDir"), 0.52f, 0.76f, 0.38f)
        GLES30.glUniform3f(weaponPbrShader.uniform("uSunColor"), 1.0f, 0.93f, 0.80f)
        GLES30.glUniform1f(weaponPbrShader.uniform("uEnableSpec"), if (quality.enableSpecular) 1f else 0f)
        GLES30.glUniform1f(weaponPbrShader.uniform("uEnableDynLight"), if (quality.enableDynamicLights) 1f else 0f)
        GLES30.glUniform3f(weaponPbrShader.uniform("uDynLightPos"), sim.dynLightPos.x, sim.dynLightPos.y, sim.dynLightPos.z)
        GLES30.glUniform3f(weaponPbrShader.uniform("uDynLightColor"), sim.dynLightColor.x, sim.dynLightColor.y, sim.dynLightColor.z)
        GLES30.glUniform1f(weaponPbrShader.uniform("uDynLightRadius"), sim.dynLightRadius)
        GLES30.glUniform1f(weaponPbrShader.uniform("uEmissive"), emissive)

        // Bind BaseColor (0), MetallicRoughnessAO (1), NormalMap (2)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gpu.baseColorTexId)
        GLES30.glUniform1i(weaponPbrShader.uniform("uBaseColorMap"), 0)
        GLES30.glUniform1f(weaponPbrShader.uniform("uHasBaseColor"), if (gpu.baseColorTexId != 0) 1f else 0f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gpu.metalRoughAoTexId)
        GLES30.glUniform1i(weaponPbrShader.uniform("uMetalRoughAoMap"), 1)
        GLES30.glUniform1f(weaponPbrShader.uniform("uHasMetalRoughAo"), if (gpu.metalRoughAoTexId != 0) 1f else 0f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gpu.normalTexId)
        GLES30.glUniform1i(weaponPbrShader.uniform("uNormalMap"), 2)
        GLES30.glUniform1f(weaponPbrShader.uniform("uHasNormalMap"), if (gpu.normalTexId != 0) 1f else 0f)

        if (skin != null) {
            GLES30.glUniform1f(weaponPbrShader.uniform("uUseSkin"), 1f)
            GLES30.glUniform3f(
                weaponPbrShader.uniform("uSkinPrimary"),
                ((skin.primaryHex ushr 16) and 0xFF) / 255f,
                ((skin.primaryHex ushr 8) and 0xFF) / 255f,
                (skin.primaryHex and 0xFF) / 255f
            )
            GLES30.glUniform3f(
                weaponPbrShader.uniform("uSkinSecondary"),
                ((skin.secondaryHex ushr 16) and 0xFF) / 255f,
                ((skin.secondaryHex ushr 8) and 0xFF) / 255f,
                (skin.secondaryHex and 0xFF) / 255f
            )
            GLES30.glUniform3f(
                weaponPbrShader.uniform("uSkinAccent"),
                ((skin.accentHex ushr 16) and 0xFF) / 255f,
                ((skin.accentHex ushr 8) and 0xFF) / 255f,
                (skin.accentHex and 0xFF) / 255f
            )
            GLES30.glUniform1f(weaponPbrShader.uniform("uSkinMetallic"), skin.metallic)
            GLES30.glUniform1f(weaponPbrShader.uniform("uSkinStyle"), skin.patternStyle.toFloat())
            GLES30.glUniform1f(weaponPbrShader.uniform("uSkinWear"), wear.coerceIn(0f, 1f))
            GLES30.glUniform1f(weaponPbrShader.uniform("uSkinSeed"), patternSeed.toFloat())
        } else {
            GLES30.glUniform1f(weaponPbrShader.uniform("uUseSkin"), 0f)
        }

        gpu.draw()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    private fun drawWeaponPreview(aspect: Float, quality: GraphicsQuality) {
        GLES30.glClearColor(0.06f, 0.08f, 0.11f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val weapon = WeaponCatalog.get(previewWeaponId)
        val skin = SkinCatalog.getSkin(previewSkinId)
        val realGun = weaponGlbGpu[previewWeaponId]?.takeIf { it.isReady }

        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.05f, 20f)
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0.06f, 1.15f, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        if (realGun != null) {
            val d = realGun.data
            val cx = (d.minX + d.maxX) * 0.5f
            val cy = (d.minY + d.maxY) * 0.5f
            val cz = (d.minZ + d.maxZ) * 0.5f
            val fitScale = (0.95f / d.lengthZ.coerceAtLeast(0.5f)).coerceIn(0.65f, 1.25f)

            weaponPoseEvaluator.evaluateRest(d)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, previewYawDeg + menuTime * 20f + 90f, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, previewPitchDeg, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, fitScale, fitScale, fitScale)
            Matrix.translateM(modelMatrix, 0, -cx, -cy, -cz)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

            drawWeaponPbrMesh(
                gpu = realGun,
                modelMat = modelMatrix,
                mvpMat = mvpMatrix,
                camX = 0f, camY = 0.08f, camZ = 1.2f,
                quality = quality,
                emissive = 0.14f,
                skin = skin.takeIf { it.id != "factory_original" },
                wear = previewWearFloat,
                patternSeed = 321
            )
            return
        }

        val knife = if (weapon.isKnife) SkinCatalog.getKnife(previewKnifeModelId) else null
        val key = "PREV|$previewWeaponId|$previewSkinId|$previewKnifeModelId|${(previewWearFloat * 100).toInt()}"
        if (key != cachedVmKey || viewModelMesh == null) {
            viewModelMesh?.release()
            viewModelMesh = GeometryBuilders.buildWeaponViewModel(weapon, skin, knife, null, previewWearFloat, includeHands = false).also { it.upload() }
            cachedVmKey = key
        }

        worldShader.use()
        GLES30.glUniform3f(worldShader.uniform("uCamPos"), 0f, 0.1f, 1.1f)
        GLES30.glUniform3f(worldShader.uniform("uSunDir"), 0.6f, 0.7f, 0.5f)
        GLES30.glUniform3f(worldShader.uniform("uSunColor"), 1.0f, 0.96f, 0.88f)
        GLES30.glUniform1f(worldShader.uniform("uFogDensity"), 0f)
        GLES30.glUniform1f(worldShader.uniform("uUseTexture"), 0f)
        GLES30.glUniform1f(worldShader.uniform("uMetallic"), skin.metallic)
        GLES30.glUniform1f(worldShader.uniform("uEnableSpec"), if (quality.enableSpecular) 1f else 0f)
        GLES30.glUniform1f(worldShader.uniform("uEnableDynLight"), 0f)
        GLES30.glUniform1f(worldShader.uniform("uDynLightRadius"), 0f)
        GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0.16f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0.0f, 0.12f)
        Matrix.rotateM(modelMatrix, 0, previewYawDeg + menuTime * 18f, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, previewPitchDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(worldShader.uniform("uModel"), 1, false, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(worldShader.uniform("uMVP"), 1, false, mvpMatrix, 0)
        viewModelMesh?.draw()
        GLES30.glUniform1f(worldShader.uniform("uEmissive"), 0f)
    }

    private fun fallbackMaterialTint(matId: Int): Triple<Float, Float, Float> = when (matId) {
        0 -> Triple(0.80f, 0.69f, 0.52f) // sand ground
        1 -> Triple(0.77f, 0.65f, 0.48f) // sandstone
        2 -> Triple(0.84f, 0.75f, 0.62f) // plaster
        3 -> Triple(0.61f, 0.45f, 0.27f) // wood crate
        4 -> Triple(0.42f, 0.29f, 0.18f) // wood door
        5 -> Triple(0.38f, 0.42f, 0.46f) // metal
        6 -> Triple(0.50f, 0.45f, 0.39f) // tunnel stone
        7, 8 -> Triple(0.78f, 0.26f, 0.18f) // site decals
        9 -> Triple(0.68f, 0.62f, 0.52f) // concrete
        10 -> Triple(0.54f, 0.46f, 0.34f) // canopy
        else -> Triple(0.18f, 0.36f, 0.56f) // blue barrel
    }

    private fun getOrBuildThirdPersonWeapon(weaponId: String): Mesh {
        actorWeaponMeshes[weaponId]?.let { return it }
        val weapon = WeaponCatalog.get(weaponId)
        val knife = if (weapon.isKnife) KnifeModel.BAYONET else null
        val mesh = GeometryBuilders.buildWeaponViewModel(weapon, null, knife, null, 0.08f, includeHands = false).also { it.upload() }
        actorWeaponMeshes[weaponId] = mesh
        return mesh
    }

    fun release() {
        glbGpuPrimitives.forEach {
            it.mesh.release()
            if (it.textureId != 0) GLES30.glDeleteTextures(1, intArrayOf(it.textureId), 0)
        }
        glbGpuPrimitives = emptyList()
        ctCharAssets.forEach { it.release() }
        tCharAssets.forEach { it.release() }
        ctCharAssets = emptyList()
        tCharAssets = emptyList()
        actorWeaponMeshes.values.forEach { it.release() }
        actorWeaponMeshes.clear()
        weaponGlbGpu.values.forEach { it.release() }
        weaponGlbGpu.clear()
        mapBatches.values.forEach { it.release() }
        propsMesh?.release()
        skyMesh?.release()
        shadowDisc?.release()
        ctMesh?.release()
        tMesh?.release()
        c4Mesh?.release()
        viewModelMesh?.release()
        sim.particles.release()
        textures.release()
    }
}
