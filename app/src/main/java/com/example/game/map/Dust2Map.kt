package com.example.game.map

import com.example.game.core.AABB
import com.example.game.core.Vec3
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
    val minBoundX = -46f
    val maxBoundX = 46f
    val minBoundZ = -46f
    val maxBoundZ = 48f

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
        // West wall separating Mid from Upper Tunnels / B
        box(-18f, 0f, -10f, -8f, 6.2f, 24f, AABB.MAT_SANDSTONE, "mid_west_block")
        // Leave opening for Lower Tunnels connecting Mid (-8, 0, -4..2) to Upper Tunnels (-24, 0, 2)
        // Mid side wall west of Mid Doors
        box(-18f, 0f, -14f, -4.2f, 6.2f, -9.5f, AABB.MAT_SANDSTONE, "mid_doors_west_wall")
        // Mid side wall east of Mid Doors
        box(4.2f, 0f, -14f, 18f, 6.2f, -9.5f, AABB.MAT_SANDSTONE, "mid_doors_east_wall")

        // ICONIC MID DOORS (wooden double doors with playable peek crack!)
        box(-4.2f, 0f, -10.8f, -0.55f, 4.4f, -9.9f, AABB.MAT_WOOD_DOOR, "mid_door_left")
        box(0.55f, 0f, -10.8f, 4.2f, 4.4f, -9.9f, AABB.MAT_WOOD_DOOR, "mid_door_right")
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
        // Elevated walkway connecting Mid -> A Site
        ramp(5.2f, 0f, 0f, 12.6f, 1.8f, 8f, axis = -2, mat = AABB.MAT_CONCRETE, tag = "short_stairs")
        box(5.2f, 0f, -20f, 12.8f, 1.8f, 0f, AABB.MAT_CONCRETE, "a_short_walkway")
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
        // Elevated A Site plateau: X = 13..40, Z = -39..-19, height = 1.8m
        box(13f, 0f, -40f, 42f, 1.8f, -19f, AABB.MAT_SANDSTONE, "a_site_base")
        // Painted bomb site A floor decal pad
        box(22.5f, 1.81f, -31.5f, 31.5f, 1.86f, -22.5f, AABB.MAT_SITE_A, "a_site_decal", blocksBullets = false)

        // A Ramp climbing from A Long up to A Site
        ramp(26.5f, 0f, -19f, 36.5f, 1.8f, -9f, axis = -2, mat = AABB.MAT_CONCRETE, tag = "a_ramp")
        // CT Ramp descending from A Site west toward CT Spawn
        ramp(12.8f, 0f, -33f, 18.8f, 1.8f, -25f, axis = 1, mat = AABB.MAT_CONCRETE, tag = "a_ct_ramp")

        // A Platform (elevated goose/back ledge)
        box(13f, 1.8f, -40f, 42f, 2.55f, -34.5f, AABB.MAT_CONCRETE, "a_platform")
        ramp(36.5f, 1.8f, -34.5f, 41.5f, 2.55f, -30.5f, axis = -2, mat = AABB.MAT_CONCRETE, tag = "a_plat_ramp")

        // A Site iconic cover boxes (Default, Triple, Ninja)
        box(23.5f, 1.8f, -26.5f, 26.2f, 3.3f, -23.8f, AABB.MAT_WOOD_CRATE, "a_default_box")
        box(29.0f, 1.8f, -28.5f, 31.6f, 3.5f, -25.8f, AABB.MAT_WOOD_CRATE, "a_triple_box_1")
        box(29.0f, 3.5f, -28.5f, 31.6f, 4.9f, -25.8f, AABB.MAT_WOOD_CRATE, "a_triple_box_2")
        box(16.2f, 1.8f, -32.2f, 18.5f, 3.2f, -29.8f, AABB.MAT_WOOD_CRATE, "a_ninja_box")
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

        tSpawns = listOf(
            Vec3(0f, 0.9f, 42f),
            Vec3(-5f, 0.9f, 42.5f),
            Vec3(5f, 0.9f, 42.5f),
            Vec3(-10f, 0.9f, 41.5f),
            Vec3(10f, 0.9f, 41.5f)
        )

        ctSpawns = listOf(
            Vec3(1f, 0f, -38f),
            Vec3(5f, 0f, -38.5f),
            Vec3(-3.5f, 0f, -38.5f),
            Vec3(9f, 0f, -37.5f),
            Vec3(-8f, 0f, -37.5f)
        )

        bombZoneA = BombZone("A", Vec3(27f, 1.8f, -27f), 6.2f)
        bombZoneB = BombZone("B", Vec3(-31f, 0f, -24f), 6.2f)

        // Connected waypoint graph covering every Dust II lane & site
        waypoints = listOf(
            Waypoint(0, "T Spawn", Vec3(0f, 0.9f, 41f), listOf(1, 2, 3)),
            Waypoint(1, "T Mid Ramp", Vec3(0f, 0.3f, 26f), listOf(0, 4, 2, 3)),
            Waypoint(2, "T to Upper Tunnels", Vec3(-22f, 0.2f, 28f), listOf(0, 1, 5)),
            Waypoint(3, "T to A Long", Vec3(28f, 0.2f, 28f), listOf(0, 1, 6)),
            Waypoint(4, "Mid", Vec3(-1f, 0f, 10f), listOf(1, 7, 8, 9)),
            Waypoint(5, "Upper Tunnels", Vec3(-31f, 0f, 16f), listOf(2, 10, 11)),
            Waypoint(6, "Long Doors", Vec3(31.5f, 0f, 16f), listOf(3, 12)),
            Waypoint(7, "Mid Doors", Vec3(0f, 0f, -6f), listOf(4, 13, 14)),
            Waypoint(8, "A Short Stairs", Vec3(8.5f, 1.2f, 2f), listOf(4, 15)),
            Waypoint(9, "Lower Tunnels", Vec3(-14f, 0f, -2f), listOf(4, 10)),
            Waypoint(10, "Tunnels Junction", Vec3(-28f, 0f, 0f), listOf(5, 9, 11)),
            Waypoint(11, "B Entrance", Vec3(-32f, 0f, -8f), listOf(5, 10, 16)),
            Waypoint(12, "A Long", Vec3(33f, 0f, -2f), listOf(6, 17)),
            Waypoint(13, "CT Mid", Vec3(0f, 0f, -18f), listOf(7, 14, 18, 19)),
            Waypoint(14, "CT Spawn", Vec3(2f, 0f, -35f), listOf(7, 13, 18, 20)),
            Waypoint(15, "A Short", Vec3(9f, 1.8f, -16f), listOf(8, 21)),
            Waypoint(16, "B Site", Vec3(-31f, 0f, -24f), listOf(11, 19, 22, 23), isSiteB = true),
            Waypoint(17, "A Ramp", Vec3(31.5f, 1.0f, -15f), listOf(12, 21)),
            Waypoint(18, "A CT Ramp", Vec3(14f, 0.9f, -29f), listOf(13, 14, 21)),
            Waypoint(19, "B Doors", Vec3(-15f, 0f, -18.5f), listOf(13, 16)),
            Waypoint(20, "CT Back", Vec3(-10f, 0f, -33f), listOf(14, 19)),
            Waypoint(21, "A Site", Vec3(26.5f, 1.8f, -27f), listOf(15, 17, 18, 24), isSiteA = true),
            Waypoint(22, "B Platform", Vec3(-41f, 1.3f, -24f), listOf(16, 23), isCover = true),
            Waypoint(23, "B Back Site", Vec3(-32f, 1.15f, -36f), listOf(16, 22), isCover = true),
            Waypoint(24, "A Platform", Vec3(26f, 2.55f, -36.5f), listOf(21), isCover = true)
        )
    }

    fun calloutAt(pos: Vec3): String = when {
        pos.z > 32f -> "T Spawn"
        pos.x in 13f..42f && pos.z in -40f..-34f -> "A Platform"
        pos.x in 13f..42f && pos.z in -34f..-19f -> "A Site"
        pos.x in 25f..39f && pos.z in -19f..-8f -> "A Ramp"
        pos.x in 22f..45f && pos.z in -8f..32f -> "A Long"
        pos.x in 4.5f..13f && pos.z in -21f..7f -> "A Short"
        pos.x in -45f..-25f && pos.z in -45f..-38f -> "B Back Site"
        pos.x in -45f..-38f && pos.z in -38f..-10f -> "B Platform"
        pos.x in -38f..-19f && pos.z in -38f..-7f -> "B Site"
        pos.x in -21f..-15f && pos.z in -24f..-13f -> "B Doors"
        pos.x in -42f..-19f && pos.z in 2f..28f -> "Upper Tunnels"
        pos.x in -24f..-7f && pos.z in -9f..3f -> "Lower Tunnels"
        pos.x in -6f..6f && pos.z in -13f..-8f -> "Mid Doors"
        pos.x in -15f..14f && pos.z in -28f..-11f -> "CT Mid"
        pos.z < -28f && pos.x in -16f..14f -> "CT Spawn"
        else -> "Mid"
    }

    fun isInBombZone(pos: Vec3): String? = when {
        pos.distXZTo(bombZoneA.center) <= bombZoneA.radius && abs(pos.y - bombZoneA.center.y) < 2.2f -> "A"
        pos.distXZTo(bombZoneB.center) <= bombZoneB.radius && abs(pos.y - bombZoneB.center.y) < 2.2f -> "B"
        else -> null
    }

    /**
     * Resolves cylinder movement against AABBs & ramps, returning updated ground Y.
     */
    fun resolveMovement(pos: Vec3, radius: Float = 0.48f, playerHeight: Float = 1.75f): Float {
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
     * Casts a ray against all solid world boxes. Returns nearest hit distance or maxDist if clear.
     */
    fun raycastWorld(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float): Float {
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
