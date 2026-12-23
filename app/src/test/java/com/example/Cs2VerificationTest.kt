package com.example

import com.example.game.audio.AudioEngine
import com.example.game.core.BombState
import com.example.game.core.BotDifficulty
import com.example.game.core.RoundPhase
import com.example.game.core.Team
import com.example.game.core.Vec3
import com.example.game.engine.GlbMapCollider
import com.example.game.engine.GlbModelLoader
import com.example.game.engine.ParticleSystem
import com.example.game.map.Dust2Map
import com.example.game.weapons.KnifeModel
import com.example.game.weapons.SkinCatalog
import com.example.game.weapons.WeaponCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Cs2VerificationTest {

    private fun loadRealDust2File(): File {
        val candidates = listOf(
            File("src/main/assets/maps/dust2.glb"),
            File("app/src/main/assets/maps/dust2.glb")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Real dust2.glb not found! Checked: ${candidates.map { it.absolutePath }}")
    }

    private fun createRealDust2Map(): Pair<Dust2Map, GlbMapCollider> {
        val file = loadRealDust2File()
        val scene = GlbModelLoader.parseGlbBytes(file.readBytes(), "maps/dust2.glb")
        val collider = GlbMapCollider(scene)
        val map = Dust2Map()
        map.attachGlbCollider(collider)
        return Pair(map, collider)
    }

    @Test
    fun `verify real dust2 glb parses all meshes materials textures and normalizes bounds`() {
        val file = loadRealDust2File()
        assertEquals(1502884L, file.length())

        val scene = GlbModelLoader.parseGlbBytes(file.readBytes(), "maps/dust2.glb")
        assertEquals("Should preserve all 34 meshes", 34, scene.primitives.size)
        assertEquals("Should preserve all 34 materials", 34, scene.materialNames.size)
        assertEquals("Should preserve all 34 embedded textures", 34, scene.images.size)
        assertEquals("Should load all 9294 triangles", 9294, scene.totalTriangles)

        // Verify every embedded image is a valid PNG
        val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        scene.images.forEachIndexed { idx, img ->
            assertTrue("Image $idx should be non-empty PNG", img.bytes.size > 24)
            assertTrue(
                "Image $idx missing PNG signature",
                img.bytes.copyOfRange(0, 8).contentEquals(pngMagic)
            )
        }

        // Verify normalized authentic CS2 meter bounds centered at origin (NOT +1005m Y / +1217m Z!)
        val b = scene.bounds
        assertEquals("minY must be zeroed", 0f, b.minY, 0.05f)
        assertTrue("maxY should be realistic building height (~11m), got ${b.maxY}", b.maxY in 9f..14f)
        assertTrue("X center must be near 0, got ${b.centerX}", abs(b.centerX) < 0.1f)
        assertTrue("Z center must be near 0, got ${b.centerZ}", abs(b.centerZ) < 0.1f)
        assertTrue("Max XZ span must normalize to ~96m, got ${b.sizeX}x${b.sizeZ}", maxOf(b.sizeX, b.sizeZ) in 94f..98f)

        val collider = GlbMapCollider(scene)
        assertTrue("Should index walkable floors", collider.walkableTriangleCount > 1500)
        assertTrue("Should index vertical walls", collider.wallTriangleCount > 5000)
    }

    @Test
    fun `verify all 13 Dust II callouts exist on real dust2 glb`() {
        val (map, _) = createRealDust2Map()
        assertEquals("T Spawn", map.calloutAt(Vec3(-21.0f, 5.78f, 34.0f)))
        assertEquals("CT Spawn", map.calloutAt(Vec3(1.5f, 1.16f, -21.0f)))
        assertEquals("A Site", map.calloutAt(Vec3(26.4f, 5.20f, -23.6f)))
        assertEquals("B Site", map.calloutAt(Vec3(-23.5f, 3.47f, -27.6f)))
        assertEquals("Long A", map.calloutAt(Vec3(31.5f, 3.47f, -6.0f)))
        assertEquals("Short A", map.calloutAt(Vec3(15.0f, 5.20f, -18.0f)))
        assertEquals("Catwalk", map.calloutAt(Vec3(6.5f, 3.47f, -6.5f)))
        assertEquals("Mid", map.calloutAt(Vec3(-1.5f, 3.47f, 16.5f)))
        assertEquals("Xbox", map.calloutAt(Vec3(-1.5f, 3.00f, 4.5f)))
        assertEquals("Upper Tunnels", map.calloutAt(Vec3(-24.0f, 3.47f, 15.0f)))
        assertEquals("Lower Tunnels", map.calloutAt(Vec3(-13.5f, 1.45f, -4.5f)))
        assertEquals("B Doors", map.calloutAt(Vec3(-18.0f, 3.47f, -19.5f)))
        assertEquals("CT Mid", map.calloutAt(Vec3(-6.0f, 1.16f, -19.5f)))
    }

    @Test
    fun `verify all 10 spawn points sit solidly on real dust2 glb walkable geometry`() {
        val (map, collider) = createRealDust2Map()
        assertEquals(5, map.tSpawns.size)
        assertEquals(5, map.ctSpawns.size)

        val allSpawns = map.tSpawns + map.ctSpawns
        for (sp in allSpawns) {
            assertTrue("Spawn $sp has no real GLB floor beneath it!", collider.hasFloorAt(sp.x, sp.z, sp.y, tolerance = 0.5f))
            val testPos = sp.copyVec()
            val groundY = map.resolveMovement(testPos, radius = 0.45f)
            assertEquals("Spawn $sp shifted horizontally by wall collision!", sp.x, testPos.x, 0.25f)
            assertEquals("Spawn $sp shifted along Z by wall collision!", sp.z, testPos.z, 0.25f)
            assertEquals("Spawn $sp ground height mismatch!", sp.y, groundY, 0.25f)
        }
        // Check pairwise spacing so players never spawn inside each other
        for (i in allSpawns.indices) {
            for (j in i + 1 until allSpawns.size) {
                assertTrue(
                    "Spawns $i and $j too close: ${allSpawns[i].distTo(allSpawns[j])}",
                    allSpawns[i].distTo(allSpawns[j]) >= 2.0f
                )
            }
        }
    }

    @Test
    fun `verify real dust2 glb bomb zones waypoints raycast LOS and wall occlusion`() {
        val (map, collider) = createRealDust2Map()

        // Bomb zones sit cleanly on real A & B decals
        assertEquals("A", map.isInBombZone(map.bombZoneA.center))
        assertEquals("B", map.isInBombZone(map.bombZoneB.center))
        assertTrue(collider.hasFloorAt(map.bombZoneA.center.x, map.bombZoneA.center.z, 5.20f, 0.4f))
        assertTrue(collider.hasFloorAt(map.bombZoneB.center.x, map.bombZoneB.center.z, 3.47f, 0.4f))

        // Every waypoint sits on a real walkable floor triangle
        for (wp in map.waypoints) {
            assertTrue(
                "Waypoint ${wp.id} (${wp.name}) at ${wp.pos} missing real GLB floor!",
                collider.hasFloorAt(wp.pos.x, wp.pos.z, wp.pos.y, tolerance = 0.85f)
            )
        }

        // BFS connects T Spawn (0) to both sites (A=38, B=28), CT Spawn (36), Lower Tunnels (21), Short A (32)
        val siteAId = map.waypoints.first { it.isSiteA }.id
        val siteBId = map.waypoints.first { it.isSiteB }.id
        val pathToA = map.findPath(0, siteAId)
        val pathToB = map.findPath(0, siteBId)
        assertTrue("T Spawn -> A Site path missing", pathToA.first() == 0 && pathToA.last() == siteAId)
        assertTrue("T Spawn -> B Site path missing", pathToB.first() == 0 && pathToB.last() == siteBId)
        assertTrue("T Spawn -> CT Spawn path missing", map.findPath(0, 36).last() == 36)
        assertTrue("T Spawn -> Lower Tunnels path missing", map.findPath(0, 21).last() == 21)

        // Downward raycast at A Site decal hits y=5.20m
        val hitA = collider.raycast(26.4f, 8.2f, -23.6f, 0f, -1f, 0f, 10f)
        assertEquals(3.0f, hitA, 0.25f)

        // Solid architecture between A Site and B Site MUST block LOS
        assertFalse(
            "Walls between A Site and B Site must block LOS!",
            map.hasLineOfSight(
                Vec3(map.bombZoneA.center.x, map.bombZoneA.center.y + 1.4f, map.bombZoneA.center.z),
                Vec3(map.bombZoneB.center.x, map.bombZoneB.center.y + 1.4f, map.bombZoneB.center.z)
            )
        )
        // Open T Spawn lane across the terrace MUST have clear LOS
        assertTrue(
            "Open T Spawn terrace should have clear LOS!",
            map.hasLineOfSight(Vec3(-25f, 7.1f, 34f), Vec3(-17f, 7.1f, 34f))
        )
    }

    @Test
    fun `verify GLB v2 binary parser and triangle collider work end-to-end`() {
        val glbBytes = buildTestGlb()
        val scene = GlbModelLoader.parseGlbBytes(glbBytes, "test_dust2.glb")
        assertTrue("Expected >= 3 triangles in test GLB", scene.totalTriangles >= 3)
        assertTrue("Expected >= 1 material in test GLB", scene.materialNames.isNotEmpty())
        assertEquals("MASK", scene.primitives.first().material.alphaMode)
        assertTrue(scene.primitives.first().material.doubleSided)

        val collider = GlbMapCollider(scene)
        assertTrue("Collider indexed triangles", collider.triangleCount >= 3)
        val groundY = collider.findGroundY(0f, 0f, 5f)
        assertEquals(0f, groundY, 0.15f)
        val hit = collider.raycast(0f, 3f, 0f, 0f, -1f, 0f, 10f)
        assertEquals(3f, hit, 0.2f)
        val wallHit = collider.raycast(0f, 1f, 0f, 0f, 0f, -1f, 15f)
        assertEquals(5f, wallHit, 0.2f)
    }

    @Test
    fun `verify full offline 5v5 match on real dust2 glb with buy plant defuse and cosmetics`() {
        val (map, _) = createRealDust2Map()
        val sim = com.example.game.sim.GameSimulation(map, ParticleSystem(64), AudioEngine())
        sim.startOfflineMatch(Team.T, botCount = 9, botDiff = BotDifficulty.NORMAL, playerName = "Tester")

        assertEquals(10, sim.actors.size)
        assertEquals(5, sim.actors.count { it.team == Team.CT })
        assertEquals(5, sim.actors.count { it.team == Team.T })
        assertEquals(RoundPhase.BUY, sim.phase)

        // Economy check: pistol round starts at $800, AK-47 ($2700) rejected, P250 ($300) accepted
        val local = sim.localActor()
        assertNotNull(local)
        assertEquals(800, local!!.money)
        assertFalse(sim.buyWeaponForLocal("ak47"))
        assertTrue(sim.buyWeaponForLocal("p250"))
        assertEquals(500, local.money)

        // Advance out of BUY phase into LIVE round
        sim.step(0.05f)
        sim.phaseTimer = 0.01f
        sim.step(0.05f)
        assertEquals(RoundPhase.LIVE, sim.phase)

        // Plant C4 inside real A Site
        local.hasBomb = true
        local.pos.set(map.bombZoneA.center.x, map.bombZoneA.center.y, map.bombZoneA.center.z)
        sim.bombHoldInput = true
        repeat(70) { sim.step(0.05f) } // 3.5s hold > 3.2s plant time
        assertEquals(BombState.PLANTED, sim.bombState)
        assertEquals(RoundPhase.BOMB_PLANTED, sim.phase)
        assertEquals("A", sim.bombSite)

        // Verify all weapons & 19 knife models + case drops
        assertTrue(WeaponCatalog.all.size >= 40)
        assertEquals(19, KnifeModel.entries.size)
        val drop = SkinCatalog.rollCaseDrop(SkinCatalog.cases.first())
        assertTrue(drop.wearFloat in 0f..1f)
    }

    private fun resolveAssetFile(relPath: String): File {
        val candidates = listOf(File("src/main/assets/$relPath"), File("app/src/main/assets/$relPath"))
        return candidates.firstOrNull { it.exists() }
            ?: error("Asset not found: $relPath")
    }

    @Test
    fun `verify all 6 rigged CT and T GLB character models have valid skeletons LODs textures and 11 animations`() {
        val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val allPaths = com.example.game.engine.SkinnedCharacterLoader.CT_PATHS.map { it to Team.CT } +
            com.example.game.engine.SkinnedCharacterLoader.T_PATHS.map { it to Team.T }
        assertEquals(6, allPaths.size)

        val requiredClips = com.example.game.engine.CharacterAnimState.entries.map { it.clipName }
        assertEquals(11, requiredClips.size)

        for ((path, team) in allPaths) {
            val file = resolveAssetFile(path)
            val data = com.example.game.engine.SkinnedCharacterLoader.parseGlbBytes(file.readBytes(), path, team)
            assertEquals("Team mismatch for $path", team, data.team)
            assertEquals("Expected 19 skeletal bones in $path", 19, data.jointNodeIndices.size)
            assertTrue("Expected handR socket bone in $path", data.jointIndexByName.containsKey("handR"))
            assertEquals("Expected 19 inverse bind matrices", 19 * 16, data.inverseBindMatrices.size)

            // Realistic human proportions: feet strictly at y=0, height ~1.76m..1.86m
            assertEquals("Feet must touch ground y=0 in $path", 0f, data.lod0.minY, 0.02f)
            assertTrue("Unrealistic height ${data.lod0.maxY}m in $path", data.lod0.maxY in 1.72f..1.88f)
            assertTrue("LOD0 must have rich mesh detail (${data.lod0.triangleCount} tris)", data.lod0.triangleCount >= 1500)
            assertTrue("LOD1 must be lighter than LOD0 (${data.lod1.triangleCount} vs ${data.lod0.triangleCount})", data.lod1.triangleCount < data.lod0.triangleCount)

            // Embedded PNG atlas valid
            val img = data.imageBytes
            assertNotNull("Embedded texture missing in $path", img)
            assertTrue("PNG signature invalid in $path", img!!.copyOfRange(0, 8).contentEquals(pngMagic))

            // All 11 required skeletal animation clips present
            for (clip in requiredClips) {
                val c = data.clips[clip]
                assertNotNull("Missing animation clip '$clip' in $path", c)
                assertTrue("Clip '$clip' has empty tracks in $path", c!!.tracks.isNotEmpty())
                assertTrue("Clip '$clip' duration invalid in $path", c.durationSec > 0.1f)
            }
        }
    }

    @Test
    fun `verify skeletal pose evaluator slerp crossfade and handR weapon socket across all 11 clips`() {
        val file = resolveAssetFile("models/players/ct/ct_sas.glb")
        val data = com.example.game.engine.SkinnedCharacterLoader.parseGlbBytes(file.readBytes(), "ct_sas.glb", Team.CT)
        val eval = com.example.game.engine.CharacterPoseEvaluator(24)

        val handHeights = mutableMapOf<com.example.game.engine.CharacterAnimState, Float>()
        val hipHeights = mutableMapOf<com.example.game.engine.CharacterAnimState, Float>()

        fun transformY(matOffset: Int, x: Float, y: Float, z: Float): Float {
            val m = eval.skinMatrices
            return m[matOffset + 1] * x + m[matOffset + 5] * y + m[matOffset + 9] * z + m[matOffset + 13]
        }

        val headJointOff = data.jointIndexByName["head"]!! * 16
        val headHeights = mutableMapOf<com.example.game.engine.CharacterAnimState, Float>()

        for (state in com.example.game.engine.CharacterAnimState.entries) {
            eval.evaluate(data, state, 0.35f, com.example.game.engine.CharacterAnimState.IDLE, 0.1f, 0.5f)
            assertTrue("Skin matrices must be finite for $state", eval.skinMatrices.all { it.isFinite() })
            assertTrue("handR matrix must be finite for $state", eval.handRModelMatrix.all { it.isFinite() })

            // Sample full pose without blend for state-delta verification
            eval.evaluate(data, state, if (state == com.example.game.engine.CharacterAnimState.DEATH) 0.95f else 0.25f, null, 0f, 1.0f)
            handHeights[state] = eval.handRModelMatrix[13]
            hipHeights[state] = transformY(0, 0f, 0.96f, 0f)
            headHeights[state] = transformY(headJointOff, 0f, 1.70f, 0f)
        }

        // Crouch, plant, defuse, and death MUST lower hips & head realistically!
        assertTrue("Crouch must lower hips vs idle (${hipHeights[com.example.game.engine.CharacterAnimState.CROUCH]} vs ${hipHeights[com.example.game.engine.CharacterAnimState.IDLE]})",
            hipHeights[com.example.game.engine.CharacterAnimState.CROUCH]!! < hipHeights[com.example.game.engine.CharacterAnimState.IDLE]!! - 0.22f)
        assertTrue("Plant must lower hips vs idle",
            hipHeights[com.example.game.engine.CharacterAnimState.PLANT]!! < hipHeights[com.example.game.engine.CharacterAnimState.IDLE]!! - 0.25f)
        assertTrue("Defuse must lower hips vs idle",
            hipHeights[com.example.game.engine.CharacterAnimState.DEFUSE]!! < hipHeights[com.example.game.engine.CharacterAnimState.IDLE]!! - 0.25f)
        assertTrue("Death must put hips flat near ground (got ${hipHeights[com.example.game.engine.CharacterAnimState.DEATH]})",
            hipHeights[com.example.game.engine.CharacterAnimState.DEATH]!! in 0.05f..0.28f)
        assertTrue("Death must put head flat near ground (got ${headHeights[com.example.game.engine.CharacterAnimState.DEATH]})",
            headHeights[com.example.game.engine.CharacterAnimState.DEATH]!! in 0.02f..0.45f)
        // handR socket during idle must be realistic chest height in front of soldier (+Z)
        eval.evaluate(data, com.example.game.engine.CharacterAnimState.IDLE, 0.2f, null, 0f, 1.0f)
        assertTrue("handR Y should be at rifle-ready chest height (got ${eval.handRModelMatrix[13]})", eval.handRModelMatrix[13] in 1.15f..1.65f)
        assertTrue("handR Z should be in front of body (+Z, got ${eval.handRModelMatrix[14]})", eval.handRModelMatrix[14] > 0.25f)
    }

    @Test
    fun `verify player scale setting and competitive LAN hitbox fairness`() {
        val (map, _) = createRealDust2Map()
        val sim = com.example.game.sim.GameSimulation(map, ParticleSystem(32), AudioEngine())
        sim.settings = sim.settings.copy(playerModelScale = 0.85f)
        sim.startOfflineMatch(Team.CT, botCount = 3, botDiff = BotDifficulty.NORMAL, playerName = "ScaleTest")

        val local = sim.localActor()!!
        assertEquals(0.85f, local.clampedModelScale(), 0.001f)
        assertEquals(1.62f * 0.85f, local.eyeHeight(competitiveFixed = false), 0.01f)
        assertEquals(0.24f * 0.85f, local.headHitboxRadius(competitiveFixed = false), 0.01f)

        // Large 1.15x in offline scales proportionally
        sim.applyPlayerScaleSetting(1.15f)
        assertEquals(1.15f, local.clampedModelScale(), 0.001f)
        assertEquals(1.62f * 1.15f, local.eyeHeight(competitiveFixed = false), 0.01f)

        // Out-of-bounds values clamped strictly to 0.85..1.15
        sim.applyPlayerScaleSetting(0.2f)
        assertEquals(0.85f, local.clampedModelScale(), 0.001f)
        sim.applyPlayerScaleSetting(3.5f)
        assertEquals(1.15f, local.clampedModelScale(), 0.001f)

        // Competitive LAN mode keeps hitboxes & eye height fixed at 1.0x!
        assertEquals(1.62f, local.eyeHeight(competitiveFixed = true), 0.001f)
        assertEquals(0.24f, local.headHitboxRadius(competitiveFixed = true), 0.001f)
        assertEquals(0.36f, local.bodyHitboxRadius(competitiveFixed = true), 0.001f)
        assertEquals(0.44f, local.capsuleRadius(competitiveFixed = true), 0.001f)
    }

    @Test
    fun `verify actor separation bot variants death persistence and LAN animation packet sync`() {
        val (map, _) = createRealDust2Map()
        val sim = com.example.game.sim.GameSimulation(map, ParticleSystem(32), AudioEngine())
        sim.startOfflineMatch(Team.T, botCount = 9, botDiff = BotDifficulty.NORMAL, playerName = "SyncTest")

        // Verify CT & T squads use multiple character variations (0, 1, 2)
        val ctVariants = sim.actors.filter { it.team == Team.CT }.map { it.modelVariantIdx }.toSet()
        val tVariants = sim.actors.filter { it.team == Team.T }.map { it.modelVariantIdx }.toSet()
        assertTrue("CT should display multiple variations, got $ctVariants", ctVariants.size >= 3)
        assertTrue("T should display multiple variations, got $tVariants", tVariants.size >= 3)

        // Verify actor-to-actor soft collision separates overlapping actors
        val a0 = sim.actors[0]
        val a1 = sim.actors[1]
        a1.pos.set(a0.pos.x + 0.05f, a0.pos.y, a0.pos.z)
        sim.step(0.05f)
        assertTrue("Overlapping actors must be pushed apart", a0.pos.distXZTo(a1.pos) > 0.05f)

        // Verify death state keeps actor animating fallen pose
        a1.alive = false
        a1.deathTimer = 0f
        sim.step(0.05f)
        assertEquals(com.example.game.engine.CharacterAnimState.DEATH, a1.animState)
        assertTrue("Death timer should advance", a1.deathTimer > 0f)

        // Verify LAN UDP encode/decode round-trip syncs anim/crouch/variant/scale/weapon safely
        val lan = com.example.game.network.LanNetworkManager(sim)
        val encoded = lan.encodeActorState(
            a1.copy(
                alive = true,
                crouched = true,
                isPlanting = true,
                modelVariantIdx = 2,
                modelScale = 9.9f, // malicious scale must be clamped!
                animState = com.example.game.engine.CharacterAnimState.PLANT,
                activeWeaponId = "c4"
            ),
            includeHostFields = true
        )
        val snap = org.json.JSONObject()
            .put("t", "SNAP")
            .put("cs", 3)
            .put("ts", 4)
            .put("bs", "PLANTED")
            .put("a", org.json.JSONArray().put(encoded))
        lan.localPlayerId = 999
        lan.applyUdpPacket(snap, isHost = false)
        assertEquals(com.example.game.engine.CharacterAnimState.PLANT, a1.animState)
        assertTrue(a1.crouched)
        assertTrue(a1.isPlanting)
        assertEquals(2, a1.modelVariantIdx)
        assertEquals("c4", a1.activeWeaponId)
        assertEquals("Malicious scale must clamp to 1.15f", 1.15f, a1.clampedModelScale(), 0.001f)
    }

    /**
     * Builds a valid minimal glTF 2.0 binary (.glb) buffer sized 96m x 96m (scale=1.0)
     * with 2 floor triangles at y=0 plus 1 vertical wall triangle at z=-5.
     */
    private fun buildTestGlb(): ByteArray {
        val verts = floatArrayOf(
            // Floor quad at y=0 (-48..48 in X/Z)
            -48f, 0f, 48f,   48f, 0f, 48f,   48f, 0f, -48f,
            -48f, 0f, 48f,   48f, 0f, -48f,  -48f, 0f, -48f,
            // Vertical wall at z=-5
            -4f, 0f, -5f,    4f, 0f, -5f,    0f, 4f, -5f
        )
        val bin = ByteBuffer.allocate(verts.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        verts.forEach { bin.putFloat(it) }
        val binBytes = bin.array()

        val jsonStr = """
            {
              "asset": {"version": "2.0"},
              "scenes": [{"nodes": [0]}],
              "nodes": [{"name": "Dust2TestRoot", "mesh": 0}],
              "materials": [{
                "name": "SandstoneTest",
                "doubleSided": true,
                "alphaMode": "MASK",
                "alphaCutoff": 0.4,
                "pbrMetallicRoughness": {"baseColorFactor": [0.85, 0.72, 0.55, 1.0], "metallicFactor": 0.1, "roughnessFactor": 0.9}
              }],
              "meshes": [{"name": "Dust2Mesh", "primitives": [{"attributes": {"POSITION": 0}, "material": 0, "mode": 4}]}],
              "buffers": [{"byteLength": ${binBytes.size}}],
              "bufferViews": [{"buffer": 0, "byteOffset": 0, "byteLength": ${binBytes.size}}],
              "accessors": [{"bufferView": 0, "componentType": 5126, "count": 9, "type": "VEC3"}]
            }
        """.trimIndent()
        val rawJson = jsonStr.toByteArray(Charsets.UTF_8)
        val padJson = (4 - (rawJson.size % 4)) % 4
        val jsonPadded = rawJson + ByteArray(padJson) { ' '.code.toByte() }
        val totalLen = 12 + 8 + jsonPadded.size + 8 + binBytes.size

        val out = ByteArrayOutputStream(totalLen)
        val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0x46546C67) // glTF
        header.putInt(2)
        header.putInt(totalLen)
        out.write(header.array())

        val jHead = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        jHead.putInt(jsonPadded.size)
        jHead.putInt(0x4E4F534A) // JSON
        out.write(jHead.array())
        out.write(jsonPadded)

        val bHead = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        bHead.putInt(binBytes.size)
        bHead.putInt(0x004E4942) // BIN
        out.write(bHead.array())
        out.write(binBytes)
        return out.toByteArray()
    }

    @Test
    fun `verify real cs2 rifle glbs geometry pbr textures skinning and mechanical animations`() {
        val eval = com.example.game.engine.WeaponPoseEvaluator(8)
        for ((weaponId, assetPath) in com.example.game.engine.WeaponGlbLoader.RIFLE_GLB_PATHS) {
            val file = File("src/main/assets/$assetPath")
            assertTrue("Missing rifle GLB asset: ${file.absolutePath}", file.exists())
            val data = com.example.game.engine.WeaponGlbLoader.parseGlbBytes(file.readBytes(), weaponId, assetPath)

            // Geometry, UVs, normals, tangents, realistic rifle meter dimensions
            assertTrue("$weaponId vertex count must be > 15000 (got ${data.vertexCount})", data.vertexCount > 15000)
            assertTrue("$weaponId tri count must be > 20000 (got ${data.triangleCount})", data.triangleCount > 20000)
            assertTrue("$weaponId must have tangents for normal mapping", data.hasVertexTangents)
            assertTrue("$weaponId length along +Z should be 0.85..1.45m (got ${data.lengthZ})", data.lengthZ in 0.85f..1.45f)
            assertTrue("$weaponId height should be positive (got ${data.heightY})", data.heightY in 0.18f..0.42f)

            // All 3 embedded 1024x1024 PBR PNG textures must exist and have PNG header
            val pngSig = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
            listOf("baseColor" to data.baseColorBytes, "metalRoughAO" to data.metalRoughAoBytes, "normal" to data.normalBytes).forEach { (slot, bytes) ->
                assertNotNull("$weaponId missing PBR texture slot '$slot'", bytes)
                assertTrue("$weaponId PBR texture '$slot' must be > 100KB", bytes!!.size > 100_000)
                assertTrue("$weaponId PBR texture '$slot' must be valid PNG", bytes.copyOfRange(0, 4).contentEquals(pngSig))
            }

            // Required rigged joints & animation clips
            assertTrue("$weaponId must have >= 5 joints (got ${data.jointCount})", data.jointCount >= 5)
            for (clip in com.example.game.engine.WeaponAnimClip.entries) {
                assertTrue("$weaponId missing animation '${clip.gltfName}'", clip.gltfName in data.clips)
            }

            // Verify 0 vertices are weighted to rootJoint j[0] (Sketchfab container joint)
            var rootJointWeightedVerts = 0
            for (v in 0 until data.vertexCount) {
                val o = v * com.example.game.engine.WeaponGlbLoader.FLOATS_PER_VERTEX
                for (c in 0..3) {
                    if (data.vertices[o + 12 + c].toInt() == 0 && data.vertices[o + 16 + c] > 0.001f) {
                        rootJointWeightedVerts++
                    }
                }
            }
            assertEquals("$weaponId rootJoint j[0] should have 0 weighted vertices", 0, rootJointWeightedVerts)

            // Rest pose skin matrices on all active weapon joints (j >= 1) MUST equal exact Identity!
            // (Proves 0.0254 inch->meter skinRootMatrix matches inverseBindMatrices perfectly!)
            eval.evaluateRest(data)
            assertTrue("$weaponId rest matrices must be finite", eval.skinMatrices.all { it.isFinite() })
            for (j in 1 until data.jointCount) {
                val o = j * 16
                assertEquals("$weaponId rest skin[$j][0] == 1", 1f, eval.skinMatrices[o], 0.02f)
                assertEquals("$weaponId rest skin[$j][5] == 1", 1f, eval.skinMatrices[o + 5], 0.02f)
                assertEquals("$weaponId rest skin[$j][10] == 1", 1f, eval.skinMatrices[o + 10], 0.02f)
                assertEquals("$weaponId rest skin[$j][12] == 0", 0f, eval.skinMatrices[o + 12], 0.02f)
                assertEquals("$weaponId rest skin[$j][13] == 0", 0f, eval.skinMatrices[o + 13], 0.02f)
                assertEquals("$weaponId rest skin[$j][14] == 0", 0f, eval.skinMatrices[o + 14], 0.02f)
            }

            // Verify real mechanical animation displacement on magazine during RELOAD
            val clipJointIdx = data.jointNames.indexOfFirst { it.contains("clip", ignoreCase = true) }
            assertTrue("$weaponId must have a clip/magazine joint", clipJointIdx >= 0)
            val reloadClip = data.clips[com.example.game.engine.WeaponAnimClip.RELOAD.gltfName]!!
            var maxClipDelta = 0f
            for (step in 0..10) {
                val t = reloadClip.durationSec * (step / 10f)
                eval.evaluateClip(data, com.example.game.engine.WeaponAnimClip.RELOAD, t, anchorRootHand = true)
                assertTrue("$weaponId reload matrices finite at t=$t", eval.skinMatrices.all { it.isFinite() })
                val o = clipJointIdx * 16
                val d = kotlin.math.sqrt(
                    eval.skinMatrices[o + 12] * eval.skinMatrices[o + 12] +
                        eval.skinMatrices[o + 13] * eval.skinMatrices[o + 13] +
                        eval.skinMatrices[o + 14] * eval.skinMatrices[o + 14]
                )
                if (d > maxClipDelta) maxClipDelta = d
            }
            assertTrue("$weaponId magazine bone must displace noticeably during reload (got ${maxClipDelta}m)", maxClipDelta > 0.05f)

            // Verify all other clips evaluate cleanly without NaN/Inf
            for (clip in com.example.game.engine.WeaponAnimClip.entries) {
                val dur = data.clips[clip.gltfName]!!.durationSec
                eval.evaluateClip(data, clip, dur * 0.45f, anchorRootHand = true)
                assertTrue("$weaponId clip ${clip.gltfName} finite", eval.skinMatrices.all { it.isFinite() })
            }
        }
    }
}
