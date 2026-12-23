package com.example.game.map

import com.example.game.core.AABB
import com.example.game.core.Vec3
import com.example.game.engine.GlbMapCollider
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class Waypoint(
    val id: Int,
    val name: String,
    val pos: Vec3,
    val neighbors: List<Int>,
    val isSiteA: Boolean = false,
    val isSiteB: Boolean = false,
    val isCover: Boolean = false
)

data class BombZone(
    val name: String,
    val center: Vec3,
    val radius: Float
)

data class DecorativeProp(
    val pos: Vec3,
    val scale: Vec3,
    val kind: Int // 0=barrel, 1=palm_tree, 2=arch_pillar, 3=dome, 4=car, 5=lantern
)

/**
 * Complete, connected, explorable 3D Dust II map (approx 92m x 96m).
 * Orientation:
 *   North (-Z): CT Spawn / A Site / B Site
 *   South (+Z): T Spawn / Upper Tunnels entry / Long Doors entry
 *   West  (-X): B Site / B Doors / Upper & Lower Tunnels
 *   East  (+X): A Site / A Long / A Ramp / A Platform
 */
class Dust2Map {
    val solids: List<AABB>
    val decorativeProps: List<DecorativeProp>
    val tSpawns: List<Vec3>
    val ctSpawns: List<Vec3>
    val bombZoneA: BombZone
    val bombZoneB: BombZone
    val waypoints: List<Waypoint>
    @Volatile var glbCollider: GlbMapCollider? = null
    var minBoundX = -41f
    var maxBoundX = 41f
    var minBoundZ = -48f
    var maxBoundZ = 48f

    fun attachGlbCollider(collider: GlbMapCollider) {
        glbCollider = collider
        minBoundX = collider.bounds.minX
        maxBoundX = collider.bounds.maxX
        minBoundZ = collider.bounds.minZ
        maxBoundZ = collider.bounds.maxZ
        // Snap every spawn, bomb zone, and waypoint to the exact closest upward-facing GLB floor
        tSpawns.forEach { sp -> sp.y = collider.findGroundY(sp.x, sp.z, sp.y) }
        ctSpawns.forEach { sp -> sp.y = collider.findGroundY(sp.x, sp.z, sp.y) }
        bombZoneA.center.y = collider.findGroundY(bombZoneA.center.x, bombZoneA.center.z, bombZoneA.center.y)
        bombZoneB.center.y = collider.findGroundY(bombZoneB.center.x, bombZoneB.center.z, bombZoneB.center.y)
        waypoints.forEach { wp -> wp.pos.y = collider.findGroundY(wp.pos.x, wp.pos.z, wp.pos.y) }
    }

    fun groundYAt(x: Float, z: Float, preferredY: Float): Float =
        glbCollider?.findGroundY(x, z, preferredY) ?: preferredY

    init {
        val list = mutableListOf<AABB>()
        val props = mutableListOf<DecorativeProp>()

        fun box(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            mat: Int = AABB.MAT_SANDSTONE,
            tag: String = "",
            blocksBullets: Boolean = true
        ) {
            list.add(
                AABB(
                    min(x1, x2), min(y1, y2), min(z1, z2),
                    max(x1, x2), max(y1, y2), max(z1, z2),
                    material = mat,
                    blocksBullets = blocksBullets,
                    tag = tag
                )
            )
        }

        fun ramp(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            axis: Int,
            mat: Int = AABB.MAT_CONCRETE,
            tag: String = ""
        ) {
            list.add(
                AABB(
                    min(x1, x2), min(y1, y2), min(z1, z2),
                    max(x1, x2), max(y1, y2), max(z1, z2),
                    material = mat,
                    isRamp = true,
                    rampAxis = axis,
                    tag = tag
                )
            )
        }

        // ==================== BASE FLOOR & PERIMETER ====================
        box(-48f, -1.2f, -48f, 48f, 0f, 50f, AABB.MAT_SAND_GROUND, "floor")

        // Tall perimeter desert city walls
        box(-48f, 0f, -48f, 48f, 10f, -45f, AABB.MAT_SANDSTONE, "north_wall")
        box(-48f, 0f, 47f, 48f, 10f, 50f, AABB.MAT_SANDSTONE, "south_wall")
        box(-48f, 0f, -48f, -45f, 10f, 50f, AABB.MAT_SANDSTONE, "west_wall")
        box(45f, 0f, -48f, 48f, 10f, 50f, AABB.MAT_SANDSTONE, "east_wall")

        // Distant skyline desert buildings behind perimeter for AAA depth
        box(-44f, 0f, -56f, -26f, 17f, -47f, AABB.MAT_PLASTER, blocksBullets = false)
        box(-14f, 0f, -58f, 8f, 20f, -47f, AABB.MAT_SANDSTONE, blocksBullets = false)
        box(22f, 0f, -56f, 42f, 18f, -47f, AABB.MAT_PLASTER, blocksBullets = false)
        box(47f, 0f, -38f, 58f, 16f, -12f, AABB.MAT_SANDSTONE, blocksBullets = false)
        box(47f, 0f, 6f, 58f, 19f, 34f, AABB.MAT_PLASTER, blocksBullets = false)
        box(-58f, 0f, -36f, -47f, 17f, 10f, AABB.MAT_SANDSTONE, blocksBullets = false)
        box(-26f, 0f, 49f, 26f, 16f, 60f, AABB.MAT_PLASTER, blocksBullets = false)

        // ==================== T SPAWN (SOUTH) ====================
        // Elevated starting terrace at Z = 32..46
        box(-24f, 0f, 34f, 26f, 0.9f, 47f, AABB.MAT_SANDSTONE, "t_spawn_terrace")
        ramp(-10f, 0f, 28f, 10f, 0.9f, 34f, axis = 2, mat = AABB.MAT_CONCRETE, tag = "t_ramp_mid")
        ramp(-24f, 0f, 28f, -14f, 0.9f, 34f, axis = 2, mat = AABB.MAT_CONCRETE, tag = "t_ramp_b")
        ramp(14f, 0f, 28f, 24f, 0.9f, 34f, axis = 2, mat = AABB.MAT_CONCRETE, tag = "t_ramp_a")

        // T Spawn arches & cover crates
        box(-2f, 0.9f, 37.5f, 2.5f, 2.1f, 39.2f, AABB.MAT_WOOD_CRATE, "t_crate_1")
        box(-14f, 0.9f, 36.5f, -11.5f, 2.4f, 38.5f, AABB.MAT_WOOD_CRATE, "t_crate_2")
        box(12f, 0.9f, 36.5f, 14.5f, 2.3f, 38.5f, AABB.MAT_WOOD_CRATE, "t_crate_3")
        // Shade canopy over T spawn
        box(-22f, 5.2f, 40f, 22f, 5.45f, 46.5f, AABB.MAT_CANOPY, "t_canopy", blocksBullets = false)

        // ==================== MID (CENTER SNIPER LANE) ====================
        // West wall separating Mid from Upper Tunnels / B (split to leave open Lower Tunnels passage!)
        box(-18f, 0f, 2.5f, -8f, 6.2f, 24f, AABB.MAT_SANDSTONE, "mid_west_block_south")
        box(-18f, 4.4f, -10f, -8f, 6.2f, 2.5f, AABB.MAT_SANDSTONE, "mid_west_lower_tunnels_lintel")
        // Mid side wall west of Mid Doors
        box(-18f, 0f, -14f, -4.2f, 6.2f, -9.5f, AABB.MAT_SANDSTONE, "mid_doors_west_wall")
        // Mid side wall east of Mid Doors
        box(4.2f, 0f, -14f, 18f, 6.2f, -9.5f, AABB.MAT_SANDSTONE, "mid_doors_east_wall")

        // ICONIC MID DOORS (wooden double doors with playable 1.5m sniper peek crack!)
        box(-4.2f, 0f, -10.8f, -0.75f, 4.4f, -9.9f, AABB.MAT_WOOD_DOOR, "mid_door_left")
        box(0.75f, 0f, -10.8f, 4.2f, 4.4f, -9.9f, AABB.MAT_WOOD_DOOR, "mid_door_right")
        // Stone lintel beam above Mid Doors
        box(-5f, 4.4f, -11.5f, 5f, 6.6f, -9.2f, AABB.MAT_SANDSTONE, "mid_door_lintel")

        // East building separating Mid from A Long
        box(13f, 0f, -6f, 23f, 7.2f, 24f, AABB.MAT_PLASTER, "mid_east_block")
        // Narrow archway pillar facing Mid
        box(8f, 0f, 14f, 13f, 5.5f, 22f, AABB.MAT_SANDSTONE, "mid_palm_corner")

        // XBOX crate in Mid (classic jump-up to A Short!)
        box(2.2f, 0f, 1.8f, 4.8f, 1.15f, 4.4f, AABB.MAT_WOOD_CRATE, "mid_xbox")
        // Lower mid crates for cover
        box(-7.5f, 0f, 16f, -5.2f, 1.4f, 18.2f, AABB.MAT_WOOD_CRATE, "mid_cover_1")
        box(3.5f, 0f, 18.5f, 6.2f, 1.3f, 21f, AABB.MAT_WOOD_CRATE, "mid_cover_2")
        // Overhead cloth arch over top Mid
        box(-8f, 5.8f, 19.5f, 8f, 6.05f, 23.5f, AABB.MAT_CANOPY, "mid_canopy", blocksBullets = false)

        // ==================== A SHORT / CATWALK ====================
        // Elevated walkway connecting Mid -> Catwalk -> Short A -> A Site
        ramp(5.2f, 0f, 0f, 12.6f, 1.8f, 8f, axis = -2, mat = AABB.MAT_CONCRETE, tag = "short_stairs")
        box(5.2f, 0f, -24f, 12.8f, 1.8f, 0f, AABB.MAT_CONCRETE, "a_short_walkway")
        // Connector bridge from Short A onto A Site plateau
        box(12.8f, 0f, -24f, 18.8f, 1.8f, -19f, AABB.MAT_CONCRETE, "a_short_bridge")
        // Low parapet wall facing Mid / CT Mid
        box(4.8f, 1.8f, -19.5f, 5.5f, 2.95f, -3.5f, AABB.MAT_SANDSTONE, "a_short_parapet")
        // Catwalk box
        box(9.8f, 1.8f, -11.5f, 12.3f, 3.05f, -9.2f, AABB.MAT_WOOD_CRATE, "short_box")

        // ==================== A LONG & LONG DOORS ====================
        // Long Doors gatehouse at Z = 13..18
        box(23f, 0f, 13f, 28.5f, 5.6f, 15.5f, AABB.MAT_SANDSTONE, "long_house_west")
        box(34.5f, 0f, 13f, 45f, 5.6f, 15.5f, AABB.MAT_SANDSTONE, "long_house_east")
        box(23f, 4.4f, 12.5f, 45f, 6.8f, 16f, AABB.MAT_SANDSTONE, "long_house_roof")
        // Long Doors wooden frames (wide open doorway for clean combat)
        box(28.5f, 0f, 13.6f, 29.3f, 4.4f, 15.2f, AABB.MAT_WOOD_DOOR, "long_door_l")
        box(33.7f, 0f, 13.6f, 34.5f, 4.4f, 15.2f, AABB.MAT_WOOD_DOOR, "long_door_r")

        // Long corner & Pit cover
        box(23f, 0f, -8f, 26.5f, 5.2f, 13f, AABB.MAT_PLASTER, "long_corner_wall")
        box(38.5f, 0f, 1.5f, 41.2f, 1.35f, 4.5f, AABB.MAT_WOOD_CRATE, "long_pit_box")
        box(41.5f, 0f, -10.5f, 44.5f, 1.6f, -7.2f, AABB.MAT_BLUE_BARREL, "long_blue_box")
        // Car cover at A Long edge
        box(27f, 0f, -1.5f, 29.8f, 1.2f, 2.2f, AABB.MAT_METAL, "long_car_body")

        // ==================== A RAMP, A SITE & A PLATFORM ====================
        // Elevated A Site plateau: X = 18.8..42, Z = -40..-19, height = 1.8m
        box(18.8f, 0f, -40f, 42f, 1.8f, -19f, AABB.MAT_SANDSTONE, "a_site_base")
        // Painted bomb site A floor decal pad
        box(22.5f, 1.81f, -31.5f, 31.5f, 1.86f, -22.5f, AABB.MAT_SITE_A, "a_site_decal", blocksBullets = false)

        // A Ramp climbing from A Long up to A Site
        ramp(26.5f, 0f, -19f, 36.5f, 1.8f, -9f, axis = -2, mat = AABB.MAT_CONCRETE, tag = "a_ramp")
        // CT Ramp descending cleanly outside A Site west wall (no vertical wall overlap!)
        ramp(12.8f, 0f, -33f, 18.8f, 1.8f, -25f, axis = 1, mat = AABB.MAT_CONCRETE, tag = "a_ct_ramp")

        // A Platform (elevated goose/back ledge)
        box(18.8f, 1.8f, -40f, 42f, 2.55f, -34.5f, AABB.MAT_CONCRETE, "a_platform")
        ramp(36.5f, 1.8f, -34.5f, 41.5f, 2.55f, -30.5f, axis = -2, mat = AABB.MAT_CONCRETE, tag = "a_plat_ramp")

        // A Site iconic cover boxes (Default, Triple, Ninja)
        box(23.5f, 1.8f, -26.5f, 26.2f, 3.3f, -23.8f, AABB.MAT_WOOD_CRATE, "a_default_box")
        box(29.0f, 1.8f, -28.5f, 31.6f, 3.5f, -25.8f, AABB.MAT_WOOD_CRATE, "a_triple_box_1")
        box(29.0f, 3.5f, -28.5f, 31.6f, 4.9f, -25.8f, AABB.MAT_WOOD_CRATE, "a_triple_box_2")
        box(19.6f, 1.8f, -32.2f, 21.8f, 3.2f, -29.8f, AABB.MAT_WOOD_CRATE, "a_ninja_box")
        // Back site canopy shade
        box(19f, 6.0f, -40f, 35f, 6.25f, -34.5f, AABB.MAT_CANOPY, "a_canopy", blocksBullets = false)

        // ==================== CT MID & CT SPAWN ====================
        // Wall framing CT Spawn south side
        box(-8f, 0f, -44f, 12f, 4.8f, -42f, AABB.MAT_PLASTER, "ct_back_wall")
        // Central pillar separating A CT ramp from Mid Doors lane
        box(4.5f, 0f, -27f, 11.5f, 5.2f, -21f, AABB.MAT_SANDSTONE, "ct_mid_pillar")
        // CT Spawn cover crates
        box(-2f, 0f, -35f, 0.8f, 1.45f, -32.4f, AABB.MAT_WOOD_CRATE, "ct_box_1")
        box(7.5f, 0f, -32f, 10.2f, 1.4f, -29.6f, AABB.MAT_WOOD_CRATE, "ct_box_2")

        // ==================== UPPER TUNNELS & LOWER TUNNELS ====================
        // Outer tunnel walls creating enclosed stone corridors
        box(-42f, 0f, 2f, -37.5f, 5.5f, 28f, AABB.MAT_TUNNEL_STONE, "ut_west_wall")
        box(-24f, 0f, 6f, -19.5f, 5.5f, 22f, AABB.MAT_TUNNEL_STONE, "ut_east_wall")
        // Tunnel roof for dramatic moody interior lighting!
        box(-42f, 4.6f, 2f, -19.5f, 5.5f, 25f, AABB.MAT_TUNNEL_STONE, "ut_roof")
        // Interior tunnel pillar & crate
        box(-31.5f, 0f, 12f, -28.8f, 4.6f, 15f, AABB.MAT_TUNNEL_STONE, "ut_pillar")
        box(-36.5f, 0f, 17f, -34.2f, 1.35f, 19.4f, AABB.MAT_WOOD_CRATE, "ut_crate")

        // Lower Tunnels corridor linking Upper Tunnels (-24, 0, -2) to Mid (-8, 0, -2)
        box(-24f, 0f, -9.5f, -18f, 5.2f, -5.5f, AABB.MAT_TUNNEL_STONE, "lt_north_wall")
        box(-24f, 0f, 2f, -18f, 5.2f, 6f, AABB.MAT_TUNNEL_STONE, "lt_south_wall")
        box(-24f, 4.5f, -9.5f, -7.5f, 5.2f, 2.5f, AABB.MAT_TUNNEL_STONE, "lt_roof")
        // Lower tunnel crate
        box(-14.5f, 0f, -7.5f, -12.4f, 1.3f, -5.5f, AABB.MAT_WOOD_CRATE, "lt_crate")

        // ==================== B DOORS & B SITE ====================
        // East fortress wall of B Site with B Doors opening at Z = -22..-15
        box(-20.5f, 0f, -45f, -18f, 6.2f, -22f, AABB.MAT_SANDSTONE, "b_east_north")
        box(-20.5f, 0f, -15f, -18f, 6.2f, -7f, AABB.MAT_SANDSTONE, "b_east_south")
        // B Doors wooden leaves
        box(-19.8f, 0f, -22f, -18.7f, 4.2f, -20.6f, AABB.MAT_WOOD_DOOR, "b_door_n")
        box(-19.8f, 0f, -16.4f, -18.7f, 4.2f, -15f, AABB.MAT_WOOD_DOOR, "b_door_s")
        box(-20.8f, 4.2f, -22.5f, -17.8f, 6.2f, -14.5f, AABB.MAT_SANDSTONE, "b_door_lintel")

        // South wall of B Site separating from Upper Tunnels (open doorway at X = -36..-28)
        box(-45f, 0f, -6f, -36.5f, 6.0f, -3f, AABB.MAT_SANDSTONE, "b_south_west")
        box(-28f, 0f, -6f, -18f, 6.0f, -3f, AABB.MAT_SANDSTONE, "b_south_east")

        // Painted bomb site B pad
        box(-35.5f, 0.01f, -28.5f, -26.5f, 0.06f, -19.5f, AABB.MAT_SITE_B, "b_site_decal", blocksBullets = false)

        // B Platform (elevated along west side) & B Back Site
        box(-45f, 0f, -39f, -39f, 1.3f, -10f, AABB.MAT_CONCRETE, "b_platform")
        ramp(-39f, 0f, -22f, -34f, 1.3f, -15f, axis = -1, mat = AABB.MAT_CONCRETE, tag = "b_plat_ramp")
        // B Back Site raised alcove wall & boxes
        box(-45f, 0f, -45f, -25f, 1.15f, -39.5f, AABB.MAT_CONCRETE, "b_back_site")
        box(-32.5f, 0f, -25.8f, -29.8f, 1.5f, -23.0f, AABB.MAT_WOOD_CRATE, "b_site_box_1")
        box(-32.5f, 1.5f, -25.8f, -29.8f, 2.85f, -23.0f, AABB.MAT_WOOD_CRATE, "b_site_box_2")
        box(-25.5f, 0f, -32.8f, -22.8f, 1.45f, -30.2f, AABB.MAT_WOOD_CRATE, "b_site_box_3")
        box(-37.8f, 1.3f, -34.2f, -35.2f, 2.75f, -31.8f, AABB.MAT_WOOD_CRATE, "b_back_box")
        // B Window / Car area
        box(-24f, 0f, -12f, -21.2f, 1.1f, -9.2f, AABB.MAT_BLUE_BARREL, "b_car_cover")
        // Overhead wooden beams / canopy inside B Site
        box(-42f, 5.6f, -36f, -24f, 5.85f, -29f, AABB.MAT_CANOPY, "b_canopy", blocksBullets = false)

        // ==================== DECORATIVE PROPS ====================
        props.add(DecorativeProp(Vec3(36f, 0f, 24f), Vec3(1f, 1f, 1f), 1)) // palm near long doors
        props.add(DecorativeProp(Vec3(-12f, 0f, 34f), Vec3(1f, 1.15f, 1f), 1)) // palm near T spawn
        props.add(DecorativeProp(Vec3(2f, 0f, -42f), Vec3(1f, 1.1f, 1f), 1)) // palm near CT spawn
        props.add(DecorativeProp(Vec3(41f, 1.8f, -37f), Vec3(1f, 1f, 1f), 1)) // palm on A site
        props.add(DecorativeProp(Vec3(-32f, 17f, -51f), Vec3(7f, 6f, 7f), 3)) // mosque dome skyline
        props.add(DecorativeProp(Vec3(-3f, 20f, -53f), Vec3(9f, 7f, 9f), 3)) // central skyline dome
        props.add(DecorativeProp(Vec3(32f, 18f, -51f), Vec3(6f, 5f, 6f), 3)) // east skyline dome
        props.add(DecorativeProp(Vec3(38.5f, 0f, -14f), Vec3(0.6f, 1.0f, 0.6f), 0)) // oil barrel
        props.add(DecorativeProp(Vec3(39.4f, 0f, -13.2f), Vec3(0.6f, 1.0f, 0.6f), 0))
        props.add(DecorativeProp(Vec3(-26f, 0f, -12.5f), Vec3(0.6f, 1.0f, 0.6f), 0))
        props.add(DecorativeProp(Vec3(-33f, 0f, 6.5f), Vec3(0.6f, 1.0f, 0.6f), 0))
        props.add(DecorativeProp(Vec3(11.5f, 0f, 11.5f), Vec3(0.6f, 1.0f, 0.6f), 0))

        solids = list
        decorativeProps = props

        // All 10 spawns calibrated directly to walkable surfaces in app/src/main/assets/maps/dust2.glb
        tSpawns = listOf(
            Vec3(-21.0f, 5.78f, 34.0f),
            Vec3(-25.0f, 5.78f, 34.0f),
            Vec3(-17.0f, 5.78f, 34.0f),
            Vec3(-23.0f, 5.78f, 36.0f),
            Vec3(-19.0f, 5.78f, 36.0f)
        )

        ctSpawns = listOf(
            Vec3(-5.0f, 1.16f, -21.0f),
            Vec3(-2.0f, 1.16f, -21.0f),
            Vec3(1.0f, 1.16f, -21.0f),
            Vec3(-7.0f, 1.16f, -20.0f),
            Vec3(-3.5f, 1.48f, -24.0f)
        )

        // Centered directly on the real GLB bomb-site floor decals (mesh 6 = Site A, mesh 15 = Site B)
        bombZoneA = BombZone("A", Vec3(26.4f, 5.20f, -23.6f), 6.2f)
        bombZoneB = BombZone("B", Vec3(-23.5f, 3.47f, -27.6f), 6.2f)

        // Connected waypoint graph generated & LOS-verified against real dust2.glb walkable triangles
        waypoints = listOf(
            Waypoint(0, "T Spawn", Vec3(-21.0f, 5.78f, 33.0f), listOf(1, 2, 3)),
            Waypoint(1, "T Ramp East", Vec3(4.5f, 3.79f, 33.0f), listOf(0, 4, 5)),
            Waypoint(2, "T to Upper Tunnels", Vec3(-24.0f, 3.79f, 22.5f), listOf(0, 6)),
            Waypoint(3, "T East Approach", Vec3(10.5f, 3.47f, 31.5f), listOf(0, 1, 7)),
            Waypoint(4, "Top Mid", Vec3(4.5f, 3.47f, 30.0f), listOf(1, 5)),
            Waypoint(5, "Mid Entry", Vec3(-1.5f, 3.47f, 30.0f), listOf(1, 4, 8)),
            Waypoint(6, "Upper Tunnels", Vec3(-24.0f, 3.47f, 15.0f), listOf(2, 9, 10)),
            Waypoint(7, "Long Doors Entry", Vec3(10.5f, 3.47f, 25.5f), listOf(3, 11)),
            Waypoint(8, "Xbox", Vec3(-1.5f, 3.00f, 4.5f), listOf(5, 12, 13, 14)),
            Waypoint(9, "Upper Tun North", Vec3(-24.0f, 4.05f, 1.5f), listOf(6, 15, 16)),
            Waypoint(10, "B Tunnel Bend", Vec3(-25.5f, 4.05f, -1.5f), listOf(6, 17)),
            Waypoint(11, "Long Doors", Vec3(18.0f, 3.47f, 13.5f), listOf(7, 18)),
            Waypoint(12, "Mid", Vec3(-1.5f, 1.16f, -7.5f), listOf(8, 19, 20)),
            Waypoint(13, "Lower Tun Exit", Vec3(-1.5f, 1.16f, -6.0f), listOf(8, 19, 21)),
            Waypoint(14, "Catwalk", Vec3(4.5f, 3.47f, -6.0f), listOf(8, 22)),
            Waypoint(15, "Lower Tun Stairs", Vec3(-15.0f, 2.89f, 0.0f), listOf(9, 21)),
            Waypoint(16, "B Tunnel Upper", Vec3(-30.0f, 4.05f, -6.0f), listOf(9, 17, 23)),
            Waypoint(17, "B Tunnel Exit", Vec3(-30.0f, 3.47f, -13.5f), listOf(10, 16, 24)),
            Waypoint(18, "Long Doors East", Vec3(16.5f, 3.47f, 7.5f), listOf(11, 25)),
            Waypoint(19, "Mid Doors South", Vec3(0.0f, 1.16f, -9.0f), listOf(12, 13, 20)),
            Waypoint(20, "Mid Doors", Vec3(-3.0f, 1.16f, -10.5f), listOf(12, 19, 26)),
            Waypoint(21, "Lower Tunnels", Vec3(-13.5f, 1.45f, -4.5f), listOf(13, 15)),
            Waypoint(22, "Catwalk Bend", Vec3(12.0f, 3.47f, -7.5f), listOf(14, 27)),
            Waypoint(23, "B Entrance", Vec3(-22.5f, 3.47f, -25.5f), listOf(16, 24, 28)),
            Waypoint(24, "B Doors Inside", Vec3(-21.0f, 3.47f, -18.0f), listOf(17, 23, 29, 28)),
            Waypoint(25, "Long A South", Vec3(31.5f, 3.47f, -1.5f), listOf(18, 30)),
            Waypoint(26, "Mid Doors North", Vec3(-3.0f, 1.16f, -16.5f), listOf(20, 31)),
            Waypoint(27, "Short A Stairs", Vec3(13.5f, 5.20f, -16.5f), listOf(22, 32)),
            Waypoint(28, "B Site", Vec3(-24.0f, 3.47f, -27.0f), listOf(23, 24, 33, 34), isSiteB = true),
            Waypoint(29, "B Doors", Vec3(-18.0f, 3.47f, -19.5f), listOf(24, 31)),
            Waypoint(30, "Long A", Vec3(31.5f, 3.47f, -6.0f), listOf(25, 35)),
            Waypoint(31, "CT Mid", Vec3(-6.0f, 1.16f, -19.5f), listOf(26, 29, 36)),
            Waypoint(32, "Short A", Vec3(15.0f, 5.20f, -18.0f), listOf(27, 37)),
            Waypoint(33, "B Platform", Vec3(-31.5f, 4.05f, -25.5f), listOf(28, 34), isCover = true),
            Waypoint(34, "B Back Site", Vec3(-28.5f, 4.05f, -34.5f), listOf(28, 33), isCover = true),
            Waypoint(35, "A Ramp", Vec3(30.0f, 4.93f, -22.5f), listOf(30, 38)),
            Waypoint(36, "CT Spawn", Vec3(1.5f, 1.16f, -21.0f), listOf(31, 39)),
            Waypoint(37, "Short A Bridge", Vec3(25.5f, 5.20f, -25.5f), listOf(32, 38)),
            Waypoint(38, "A Site", Vec3(27.0f, 5.20f, -24.0f), listOf(35, 37, 40, 41), isSiteA = true),
            Waypoint(39, "CT to A Ramp", Vec3(31.5f, 3.47f, -21.0f), listOf(36, 40)),
            Waypoint(40, "A Site Ramp Edge", Vec3(28.5f, 5.20f, -22.5f), listOf(38, 39)),
            Waypoint(41, "A Platform", Vec3(25.5f, 5.78f, -31.5f), listOf(38), isCover = true)
        )
    }

    fun calloutAt(pos: Vec3): String = when {
        // T Spawn (south elevated terrace)
        pos.z >= 29f && pos.x in -34f..14f -> "T Spawn"
        // A Platform & A Site (north-east elevated plateau around real decal 26.4, 5.20, -23.6)
        pos.x in 19f..38f && pos.z in -38f..-28.5f -> "A Platform"
        pos.x in 19f..38f && pos.z in -28.5f..-19f && pos.y >= 4.2f -> "A Site"
        pos.x in 27f..38f && pos.z in -23f..-14f -> "A Ramp"
        // Long A & Long Doors (east sniper lane)
        pos.x in 11f..24f && pos.z in 9f..27f -> "Long Doors"
        pos.x in 20f..41f && pos.z in -14f..22f -> "Long A"
        // Short A & Catwalk (elevated route above CT Spawn)
        pos.x in 10f..22f && pos.z in -26f..-13f && pos.y >= 3.6f -> "Short A"
        pos.x in 2f..15f && pos.z in -12f..-1f && pos.y >= 2.6f -> "Catwalk"
        // B Back Site, B Platform, B Site & B Doors (north-west around real decal -23.5, 3.47, -27.6)
        pos.x in -38f..-20f && pos.z in -45f..-32f -> "B Back Site"
        pos.x in -38f..-29.5f && pos.z in -32f..-18f -> "B Platform"
        pos.x in -30f..-19f && pos.z in -32f..-15f -> "B Site"
        pos.x in -19.5f..-14f && pos.z in -25f..-15f -> "B Doors"
        // Tunnels (west / lower west)
        pos.x in -21f..-7.5f && pos.z in -8.5f..2.5f -> "Lower Tunnels"
        pos.x in -36f..-19f && pos.z in -14f..29f -> "Upper Tunnels"
        // CT Spawn & CT Mid (low north-center corridor under Catwalk)
        pos.x in -14f..-4f && pos.z in -26f..-15f -> "CT Mid"
        pos.x in -4f..19f && pos.z in -27f..-16f && pos.y < 3.6f -> "CT Spawn"
        // Mid, Mid Doors & Xbox (center lane)
        pos.x in -6f..4f && pos.z in -15f..-7f -> "Mid Doors"
        pos.x in -5f..3f && pos.z in 0f..8f -> "Xbox"
        else -> "Mid"
    }

    fun isInBombZone(pos: Vec3): String? = when {
        pos.distXZTo(bombZoneA.center) <= bombZoneA.radius && abs(pos.y - bombZoneA.center.y) < 2.5f -> "A"
        pos.distXZTo(bombZoneB.center) <= bombZoneB.radius && abs(pos.y - bombZoneB.center.y) < 2.5f -> "B"
        else -> null
    }

    /**
     * Resolves cylinder movement against real loaded GLB triangles (when present)
     * or fallback AABBs & ramps, returning updated ground Y.
     */
    fun resolveMovement(pos: Vec3, radius: Float = 0.48f, playerHeight: Float = 1.75f): Float {
        glbCollider?.let { col ->
            return col.resolveMovement(pos, radius, playerHeight)
        }
        // World bounds
        pos.x = pos.x.coerceIn(minBoundX + radius, maxBoundX - radius)
        pos.z = pos.z.coerceIn(minBoundZ + radius, maxBoundZ - radius)

        var groundY = 0f
        val stepHeight = 0.58f

        for (i in 0 until solids.size) {
            val b = solids[i]
            if (!b.blocksBullets && b.material != AABB.MAT_SITE_A && b.material != AABB.MAT_SITE_B) continue
            if (b.material == AABB.MAT_CANOPY || b.tag == "floor") continue

            // Check horizontal overlap with cylinder radius
            if (!b.containsXZ(pos.x, pos.z, radius)) continue

            if (b.isRamp) {
                val ry = b.rampHeightAt(pos.x, pos.z)
                if (pos.y + stepHeight >= ry - 0.1f && pos.y <= b.maxY + 1.5f) {
                    if (ry > groundY) groundY = ry
                }
                continue
            }

            // Can stand on top of box/platform?
            if (b.containsXZ(pos.x, pos.z, radius * 0.4f) &&
                pos.y >= b.maxY - stepHeight && pos.y <= b.maxY + 2.5f &&
                b.maxY < 4.0f
            ) {
                if (b.maxY > groundY) groundY = b.maxY
                continue
            }

            // Vertical overlap -> push out horizontally along minimum penetration axis
            if (pos.y < b.maxY - 0.05f && pos.y + playerHeight > b.minY + 0.05f) {
                val left = (pos.x + radius) - b.minX
                val right = b.maxX - (pos.x - radius)
                val back = (pos.z + radius) - b.minZ
                val front = b.maxZ - (pos.z - radius)
                val m = min(min(left, right), min(back, front))
                when (m) {
                    left -> pos.x = b.minX - radius
                    right -> pos.x = b.maxX + radius
                    back -> pos.z = b.minZ - radius
                    else -> pos.z = b.maxZ + radius
                }
            }
        }
        return groundY
    }

    /**
     * Casts a ray against the real GLB triangle collider (when loaded) or fallback solid world boxes.
     * Returns nearest hit distance or maxDist if clear.
     */
    fun raycastWorld(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float): Float {
        glbCollider?.let { col ->
            return col.raycast(ox, oy, oz, dx, dy, dz, maxDist)
        }
        var nearest = maxDist
        for (i in 0 until solids.size) {
            val b = solids[i]
            if (!b.blocksBullets || b.isRamp) continue
            val t = b.intersectRay(ox, oy, oz, dx, dy, dz, nearest)
            if (t >= 0f && t < nearest) {
                nearest = t
            }
        }
        return nearest
    }

    fun hasLineOfSight(from: Vec3, to: Vec3): Boolean {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val dz = to.z - from.z
        val dist = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
        if (dist < 0.05f) return true
        val hitDist = raycastWorld(from.x, from.y, from.z, dx / dist, dy / dist, dz / dist, dist)
        return hitDist >= dist - 0.25f
    }

    fun nearestWaypoint(pos: Vec3): Waypoint =
        waypoints.minBy { it.pos.distXZTo(pos) + abs(it.pos.y - pos.y) * 1.5f }

    /**
     * BFS shortest path across the Dust II waypoint graph for smart bot navigation.
     */
    fun findPath(startId: Int, goalId: Int): List<Int> {
        if (startId == goalId) return listOf(goalId)
        val queue = ArrayDeque<Int>()
        val prev = IntArray(waypoints.size) { -1 }
        val visited = BooleanArray(waypoints.size)
        queue.add(startId)
        visited[startId] = true
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            if (curr == goalId) break
            for (n in waypoints[curr].neighbors) {
                if (!visited[n]) {
                    visited[n] = true
                    prev[n] = curr
                    queue.add(n)
                }
            }
        }
        if (!visited[goalId]) return listOf(goalId)
        val path = mutableListOf<Int>()
        var node = goalId
        while (node != -1) {
            path.add(node)
            node = prev[node]
        }
        return path.reversed()
    }
}
