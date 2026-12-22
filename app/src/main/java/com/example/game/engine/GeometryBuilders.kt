package com.example.game.engine

import com.example.game.core.AABB
import com.example.game.core.Team
import com.example.game.map.Dust2Map
import com.example.game.weapons.GloveDef
import com.example.game.weapons.KnifeModel
import com.example.game.weapons.SkinDef
import com.example.game.weapons.WeaponCategory
import com.example.game.weapons.WeaponDef
import kotlin.math.cos
import kotlin.math.sin

object GeometryBuilders {

    /**
     * Batches Dust II solids by material for minimal draw calls and silky 60 FPS performance.
     */
    fun buildDust2Batches(map: Dust2Map): Map<Int, Mesh> {
        val builders = mutableMapOf<Int, MeshBuilder>()
        for (b in map.solids) {
            val mb = builders.getOrPut(b.material) { MeshBuilder() }
            if (b.isRamp) {
                mb.addRamp(b, 0.25f)
            } else {
                val fit = b.material == AABB.MAT_SITE_A || b.material == AABB.MAT_SITE_B || b.material == AABB.MAT_WOOD_DOOR
                val tile = when (b.material) {
                    AABB.MAT_SAND_GROUND -> 0.14f
                    AABB.MAT_WOOD_CRATE -> 0.38f
                    AABB.MAT_BLUE_BARREL -> 0.38f
                    else -> 0.24f
                }
                mb.addBox(
                    b.minX, b.minY, b.minZ,
                    b.maxX, b.maxY, b.maxZ,
                    tileScale = tile,
                    fitUV = fit,
                    aoBottom = if (b.tag == "floor") 1f else 0.78f
                )
            }
        }
        return builders.mapValues { it.value.build() }
    }

    /**
     * Builds skyline domes, desert palm trees, and industrial barrels.
     */
    fun buildPropsMesh(map: Dust2Map): Mesh {
        val mb = MeshBuilder()
        for (p in map.decorativeProps) {
            when (p.kind) {
                0 -> { // Oil barrel
                    mb.addCylinderY(p.pos.x, p.pos.y, p.pos.z, 0.38f, 1.05f, 10, 0.64f, 0.24f, 0.20f)
                    mb.addCylinderY(p.pos.x, p.pos.y + 0.34f, p.pos.z, 0.395f, 0.08f, 10, 0.25f, 0.25f, 0.27f)
                    mb.addCylinderY(p.pos.x, p.pos.y + 0.68f, p.pos.z, 0.395f, 0.08f, 10, 0.25f, 0.25f, 0.27f)
                }
                1 -> { // Desert palm tree
                    val h = 6.2f * p.scale.y
                    mb.addCylinderY(p.pos.x, p.pos.y, p.pos.z, 0.26f, h, 8, 0.48f, 0.34f, 0.20f)
                    for (f in 0 until 6) {
                        val ang = f * (Math.PI * 2.0 / 6.0).toFloat()
                        val ex = p.pos.x + cos(ang) * 2.4f
                        val ez = p.pos.z + sin(ang) * 2.4f
                        mb.vertex(p.pos.x, p.pos.y + h + 0.3f, p.pos.z, 0f, 1f, 0f, 0.5f, 0.5f, 0.22f, 0.46f, 0.20f)
                        mb.vertex(ex + sin(ang) * 0.45f, p.pos.y + h - 0.5f, ez - cos(ang) * 0.45f, 0f, 0.8f, 0f, 1f, 0f, 0.16f, 0.36f, 0.14f)
                        mb.vertex(ex - sin(ang) * 0.45f, p.pos.y + h - 0.5f, ez + cos(ang) * 0.45f, 0f, 0.8f, 0f, 0f, 0f, 0.16f, 0.36f, 0.14f)
                    }
                }
                3 -> { // Golden desert dome
                    mb.addDome(p.pos.x, p.pos.y, p.pos.z, p.scale.x, p.scale.y, p.scale.z, 0.86f, 0.72f, 0.45f)
                }
            }
        }
        return mb.build()
    }

    fun buildSkyCube(): Mesh {
        val mb = MeshBuilder()
        val s = 1f
        mb.addBox(-s, -s, -s, s, s, s, 1f, 1f, 1f, 1f, 1f, true, 1f)
        return mb.build()
    }

    fun buildShadowDisc(): Mesh {
        val mb = MeshBuilder()
        val segs = 12
        val r = 0.52f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (Math.PI * 2.0).toFloat()
            val a1 = ((i + 1).toFloat() / segs) * (Math.PI * 2.0).toFloat()
            mb.vertex(0f, 0.03f, 0f, 0f, 1f, 0f, 0.5f, 0.5f, 0f, 0f, 0f, 0.42f)
            mb.vertex(cos(a1) * r, 0.03f, sin(a1) * r, 0f, 1f, 0f, 0.5f, 0.5f, 0f, 0f, 0f, 0.0f)
            mb.vertex(cos(a0) * r, 0.03f, sin(a0) * r, 0f, 1f, 0f, 0.5f, 0.5f, 0f, 0f, 0f, 0.0f)
        }
        return mb.build()
    }

    /**
     * Articulated 3D soldier character mesh facing +Z in local space (height ~1.78m).
     */
    fun buildCharacterMesh(team: Team): Mesh {
        val mb = MeshBuilder()
        val isCT = team == Team.CT
        val uniformHex = if (isCT) 0xFF284664.toInt() else 0xFF6B5338.toInt()
        val vestHex = if (isCT) 0xFF1A222D.toInt() else 0xFF3E3024.toInt()
        val pantsHex = if (isCT) 0xFF243447.toInt() else 0xFF564A3B.toInt()
        val skinHex = 0xFFCFA580.toInt()
        val helmHex = if (isCT) 0xFF1E2B3A.toInt() else 0xFF7D3E2E.toInt()
        val visorHex = if (isCT) 0xFF4BA3FF.toInt() else 0xFF222222.toInt()
        val bootHex = 0xFF1D2024.toInt()

        // Boots & lower legs
        mb.addCenteredBox(-0.14f, 0.08f, 0.04f, 0.16f, 0.16f, 0.28f, bootHex)
        mb.addCenteredBox(0.14f, 0.08f, 0.04f, 0.16f, 0.16f, 0.28f, bootHex)
        mb.addCenteredBox(-0.14f, 0.44f, 0f, 0.17f, 0.62f, 0.19f, pantsHex)
        mb.addCenteredBox(0.14f, 0.44f, 0f, 0.17f, 0.62f, 0.19f, pantsHex)

        // Pelvis & belt
        mb.addCenteredBox(0f, 0.80f, 0f, 0.44f, 0.18f, 0.26f, vestHex)

        // Torso & tactical armored vest
        mb.addCenteredBox(0f, 1.15f, 0f, 0.46f, 0.56f, 0.27f, uniformHex)
        mb.addCenteredBox(0f, 1.17f, 0.01f, 0.49f, 0.42f, 0.31f, vestHex)
        // Team shoulder chevron stripe for instant silhouette readability
        mb.addCenteredBox(-0.27f, 1.32f, 0f, 0.10f, 0.14f, 0.22f, if (isCT) 0xFF4CA8FF.toInt() else 0xFFF5A623.toInt())
        mb.addCenteredBox(0.27f, 1.32f, 0f, 0.10f, 0.14f, 0.22f, if (isCT) 0xFF4CA8FF.toInt() else 0xFFF5A623.toInt())

        // Arms holding weapon forward (+Z)
        mb.addCenteredBox(-0.31f, 1.16f, 0.18f, 0.13f, 0.14f, 0.46f, uniformHex)
        mb.addCenteredBox(0.31f, 1.16f, 0.22f, 0.13f, 0.14f, 0.50f, uniformHex)

        // Compact weapon silhouette in hands
        mb.addCenteredBox(0.14f, 1.14f, 0.46f, 0.06f, 0.09f, 0.58f, 0xFF20252C.toInt())

        // Head + helmet / headscarf
        mb.addCenteredBox(0f, 1.56f, 0f, 0.25f, 0.27f, 0.25f, skinHex)
        mb.addCenteredBox(0f, 1.66f, -0.01f, 0.30f, 0.19f, 0.30f, helmHex)
        mb.addCenteredBox(0f, 1.58f, 0.135f, 0.22f, 0.07f, 0.04f, visorHex)

        // Backpack
        mb.addCenteredBox(0f, 1.18f, -0.19f, 0.32f, 0.36f, 0.14f, if (isCT) 0xFF2B3642.toInt() else 0xFF4A3D2E.toInt())

        return mb.build()
    }

    fun buildPlantedC4Mesh(): Mesh {
        val mb = MeshBuilder()
        mb.addCenteredBox(0f, 0.06f, 0f, 0.26f, 0.12f, 0.18f, 0xFF70654C.toInt())
        mb.addCenteredBox(0f, 0.13f, -0.02f, 0.18f, 0.03f, 0.09f, 0xFF1F242A.toInt())
        mb.addCenteredBox(0.06f, 0.135f, 0.03f, 0.05f, 0.03f, 0.04f, 0xFFFF2A2A.toInt())
        return mb.build()
    }

    /**
     * Builds a detailed 3D first-person weapon or knife viewmodel with applied skin,
     * wear-level dulling, pattern variation, and equipped tactical gloves.
     */
    fun buildWeaponViewModel(
        weapon: WeaponDef,
        skin: SkinDef?,
        knifeModel: KnifeModel?,
        glove: GloveDef?,
        wearFloat: Float = 0.05f,
        includeHands: Boolean = true
    ): Mesh {
        val mb = MeshBuilder()
        val bodyHex = blendWear(skin?.primaryHex ?: weapon.primaryColorHex, wearFloat)
        val trimHex = blendWear(skin?.secondaryHex ?: weapon.accentColorHex, wearFloat)
        val accentHex = blendWear(skin?.accentHex ?: weapon.accentColorHex, wearFloat)
        val metalDark = 0xFF1D2229.toInt()
        val metalSteel = 0xFF6B737E.toInt()

        val gloveBase = glove?.baseColorHex ?: 0xFF2B3138.toInt()
        val gloveTrim = glove?.accentColorHex ?: 0xFF4F5763.toInt()
        val handSkin = 0xFFC99D78.toInt()

        if (weapon.isKnife) {
            val km = knifeModel ?: KnifeModel.KARAMBIT
            val bl = km.bladeLength
            val bw = km.bladeWidth
            val blades = if (km.twinDagger) listOf(-0.10f, 0.10f) else listOf(0f)
            for (ox in blades) {
                // Handle
                mb.addCenteredBox(ox, -0.06f, 0.08f, 0.032f, 0.036f, 0.13f, metalDark)
                mb.addCenteredBox(ox, -0.06f, 0.06f, 0.036f, 0.040f, 0.025f, accentHex)
                // Guard
                mb.addCenteredBox(ox, -0.05f, 0.01f, 0.058f, 0.022f, 0.018f, metalSteel)
                // Ring pommel for Karambit/Talon/Skeleton
                if (km.ringPommel) {
                    mb.addCenteredBox(ox, -0.085f, 0.155f, 0.026f, 0.046f, 0.046f, accentHex)
                    mb.addCenteredBox(ox, -0.085f, 0.155f, 0.030f, 0.024f, 0.024f, metalDark)
                }
                // Blade segments (curved for Karambit/Flip/Talon/Falchion)
                val segs = 4
                for (s in 0 until segs) {
                    val t = s.toFloat() / segs
                    val bz = -0.02f - t * bl
                    val curveY = if (km.curved) -t * t * 0.085f else t * 0.012f
                    val segW = bw * (1f - t * 0.65f)
                    val col = if (s % 2 == 0) bodyHex else trimHex
                    mb.addCenteredBox(ox, -0.035f + curveY, bz, 0.010f, segW, bl / segs + 0.01f, col)
                    // Sharp gleaming edge highlight
                    val edgeHex = if (km.doubleEdge) accentHex else metalSteel
                    mb.addCenteredBox(ox, -0.035f + curveY - segW * 0.45f, bz, 0.012f, 0.008f, bl / segs + 0.01f, edgeHex)
                }
            }
            if (includeHands) {
                mb.addCenteredBox(0.02f, -0.10f, 0.14f, 0.075f, 0.068f, 0.12f, gloveBase)
                mb.addCenteredBox(0.02f, -0.075f, 0.10f, 0.078f, 0.018f, 0.05f, gloveTrim)
                mb.addCenteredBox(0.04f, -0.13f, 0.25f, 0.065f, 0.062f, 0.16f, handSkin)
            }
            return mb.build()
        }

        if (weapon.isBomb) {
            mb.addCenteredBox(0f, -0.04f, -0.18f, 0.20f, 0.11f, 0.16f, 0xFF6B624B.toInt())
            mb.addCenteredBox(0f, 0.02f, -0.18f, 0.12f, 0.018f, 0.07f, 0xFF1F2933.toInt())
            mb.addCenteredBox(0.04f, 0.028f, -0.16f, 0.035f, 0.018f, 0.025f, 0xFFFF2B2B.toInt())
            if (includeHands) {
                mb.addCenteredBox(-0.11f, -0.07f, -0.10f, 0.065f, 0.06f, 0.14f, gloveBase)
                mb.addCenteredBox(0.11f, -0.07f, -0.10f, 0.065f, 0.06f, 0.14f, gloveBase)
            }
            return mb.build()
        }

        if (weapon.isGrenade) {
            mb.addCylinderY(0f, -0.12f, -0.22f, 0.042f, 0.11f, 10,
                ((bodyHex ushr 16) and 0xFF) / 255f,
                ((bodyHex ushr 8) and 0xFF) / 255f,
                (bodyHex and 0xFF) / 255f)
            mb.addCenteredBox(0f, -0.02f, -0.22f, 0.026f, 0.035f, 0.055f, accentHex)
            mb.addCenteredBox(0.02f, -0.05f, -0.22f, 0.012f, 0.075f, 0.018f, metalSteel)
            if (includeHands) {
                mb.addCenteredBox(0.02f, -0.11f, -0.16f, 0.075f, 0.068f, 0.12f, gloveBase)
            }
            return mb.build()
        }

        // Firearms (pistols, SMGs, rifles, snipers, shotguns, MGs, Zeus)
        val sc = weapon.lengthScale
        val isPistol = weapon.category == WeaponCategory.PISTOL || weapon.id == "zeus"
        val isDual = weapon.id == "dual_berettas"
        val offsets = if (isDual) listOf(-0.13f, 0.0f) else listOf(0f)

        for (ox in offsets) {
            // Receiver body
            val recLen = if (isPistol) 0.22f * sc else 0.34f * sc
            val recH = if (isPistol) 0.068f else 0.088f
            val recW = if (isPistol) 0.042f else 0.058f
            mb.addCenteredBox(ox, -0.03f, -0.12f, recW, recH, recLen, bodyHex)
            // Upper slide / dust cover accent stripe
            mb.addCenteredBox(ox, 0.012f, -0.12f, recW * 0.94f, 0.026f, recLen * 0.96f, trimHex)
            // Pattern accent band
            mb.addCenteredBox(ox, -0.01f, -0.12f, recW * 1.04f, 0.018f, recLen * 0.42f, accentHex)

            // Barrel
            val bLen = weapon.barrelLength
            mb.addCenteredBox(ox, 0.002f, -0.12f - recLen * 0.5f - bLen * 0.5f, 0.024f, 0.024f, bLen, metalDark)

            // Silencer if equipped
            if (weapon.isSilenced) {
                mb.addCenteredBox(
                    ox, 0.002f, -0.12f - recLen * 0.5f - bLen * 0.85f,
                    0.038f, 0.038f, 0.20f, metalDark
                )
            }

            // Magazine
            when (weapon.category) {
                WeaponCategory.MG -> mb.addCenteredBox(ox, -0.11f, -0.15f, 0.095f, 0.11f, 0.11f, trimHex)
                WeaponCategory.SMG -> if (weapon.id != "p90") {
                    mb.addCenteredBox(ox, -0.12f, -0.16f, 0.028f, 0.14f, 0.042f, metalDark)
                } else {
                    mb.addCenteredBox(ox, 0.032f, -0.14f, 0.046f, 0.026f, 0.22f, accentHex)
                }
                WeaponCategory.RIFLE, WeaponCategory.SNIPER -> {
                    mb.addCenteredBox(ox, -0.12f, -0.17f, 0.032f, 0.145f, 0.055f, if (weapon.id == "ak47") trimHex else metalDark)
                }
                WeaponCategory.SHOTGUN -> {
                    mb.addCenteredBox(ox, -0.04f, -0.26f, 0.034f, 0.032f, 0.22f, trimHex)
                }
                else -> {}
            }

            // Stock (for rifles / snipers / SMGs / shotguns / MGs)
            if (!isPistol) {
                mb.addCenteredBox(ox, -0.04f, 0.10f * sc, 0.044f, 0.068f, 0.22f, trimHex)
                // Foregrip / handguard
                mb.addCenteredBox(ox, -0.028f, -0.28f * sc, 0.050f, 0.056f, 0.18f * sc, accentHex)
            }

            // Scope optic for Snipers / AUG / SG553
            if (weapon.scopeStyle.name.contains("SNIPER") || weapon.scopeStyle.name.contains("OPTIC")) {
                mb.addCenteredBox(ox, 0.055f, -0.12f, 0.042f, 0.042f, if (weapon.category == WeaponCategory.SNIPER) 0.26f else 0.12f, metalDark)
                mb.addCenteredBox(ox, 0.055f, -0.12f, 0.048f, 0.048f, 0.032f, accentHex)
            } else {
                // Iron sight posts
                mb.addCenteredBox(ox, 0.032f, -0.04f, 0.020f, 0.014f, 0.014f, metalSteel)
                mb.addCenteredBox(ox, 0.030f, -0.12f - recLen * 0.45f, 0.008f, 0.020f, 0.008f, accentHex)
            }
        }

        // First-person gloved hands & forearm
        if (includeHands) {
            mb.addCenteredBox(0.01f, -0.11f, -0.01f, 0.070f, 0.066f, 0.12f, gloveBase)
            mb.addCenteredBox(0.01f, -0.082f, -0.03f, 0.073f, 0.016f, 0.045f, gloveTrim)
            if (!isPistol) {
                // Support hand under foregrip
                mb.addCenteredBox(-0.02f, -0.075f, -0.28f * sc, 0.074f, 0.058f, 0.11f, gloveBase)
                mb.addCenteredBox(-0.02f, -0.055f, -0.28f * sc, 0.076f, 0.015f, 0.045f, gloveTrim)
            }
        }

        return mb.build()
    }

    private fun blendWear(hex: Int, wearFloat: Float): Int {
        val factor = (wearFloat * 0.35f).coerceIn(0f, 0.35f)
        val r = ((hex ushr 16) and 0xFF)
        val g = ((hex ushr 8) and 0xFF)
        val b = (hex and 0xFF)
        val scuff = 95
        val nr = (r * (1f - factor) + scuff * factor).toInt().coerceIn(0, 255)
        val ng = (g * (1f - factor) + scuff * factor).toInt().coerceIn(0, 255)
        val nb = (b * (1f - factor) + scuff * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }
}
