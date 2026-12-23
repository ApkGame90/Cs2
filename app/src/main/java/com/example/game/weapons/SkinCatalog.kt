package com.example.game.weapons

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.RarityClassified
import com.example.ui.theme.RarityConsumer
import com.example.ui.theme.RarityCovert
import com.example.ui.theme.RarityGold
import com.example.ui.theme.RarityIndustrial
import com.example.ui.theme.RarityMilSpec
import com.example.ui.theme.RarityRestricted
import kotlin.random.Random

enum class SkinRarity(val label: String, val color: Color, val colorHex: Int, val dropWeight: Int) {
    CONSUMER("Consumer Grade", RarityConsumer, 0xFFB0C3D9.toInt(), 360),
    INDUSTRIAL("Industrial Grade", RarityIndustrial, 0xFF5E98D9.toInt(), 260),
    MIL_SPEC("Mil-Spec", RarityMilSpec, 0xFF4B69FF.toInt(), 200),
    RESTRICTED("Restricted", RarityRestricted, 0xFF8847FF.toInt(), 110),
    CLASSIFIED("Classified", RarityClassified, 0xFFD32CE6.toInt(), 45),
    COVERT("Covert", RarityCovert, 0xFFEB4B4B.toInt(), 18),
    SPECIAL("Special Gold", RarityGold, 0xFFFFD700.toInt(), 7)
}

enum class WearLevel(val label: String, val short: String, val minFloat: Float, val maxFloat: Float) {
    FACTORY_NEW("Factory New", "FN", 0.00f, 0.07f),
    MINIMAL_WEAR("Minimal Wear", "MW", 0.07f, 0.15f),
    FIELD_TESTED("Field-Tested", "FT", 0.15f, 0.38f),
    WELL_WORN("Well-Worn", "WW", 0.38f, 0.45f),
    BATTLE_SCARRED("Battle-Scarred", "BS", 0.45f, 1.00f);

    companion object {
        fun fromFloat(value: Float): WearLevel = when {
            value < 0.07f -> FACTORY_NEW
            value < 0.15f -> MINIMAL_WEAR
            value < 0.38f -> FIELD_TESTED
            value < 0.45f -> WELL_WORN
            else -> BATTLE_SCARRED
        }
    }
}

enum class KnifeModel(
    val id: String,
    val displayName: String,
    val bladeLength: Float,
    val bladeWidth: Float,
    val curved: Boolean = false,
    val doubleEdge: Boolean = false,
    val twinDagger: Boolean = false,
    val ringPommel: Boolean = false
) {
    KARAMBIT("karambit", "Karambit", 0.20f, 0.045f, curved = true, ringPommel = true),
    BUTTERFLY("butterfly", "Butterfly Knife", 0.24f, 0.032f),
    BAYONET("bayonet", "Bayonet", 0.29f, 0.038f),
    M9_BAYONET("m9_bayonet", "M9 Bayonet", 0.30f, 0.046f),
    FLIP("flip", "Flip Knife", 0.25f, 0.036f, curved = true),
    GUT("gut", "Gut Knife", 0.25f, 0.052f),
    HUNTSMAN("huntsman", "Huntsman Knife", 0.28f, 0.050f),
    BOWIE("bowie", "Bowie Knife", 0.33f, 0.054f),
    SHADOW_DAGGERS("shadow_daggers", "Shadow Daggers", 0.19f, 0.042f, doubleEdge = true, twinDagger = true),
    FALCION("falchion", "Falchion Knife", 0.26f, 0.045f, curved = true),
    CLASSIC("classic", "Classic Knife", 0.27f, 0.040f),
    NAVAJA("navaja", "Navaja Knife", 0.22f, 0.030f),
    STILETTO("stiletto", "Stiletto Knife", 0.26f, 0.022f, doubleEdge = true),
    TALON("talon", "Talon Knife", 0.22f, 0.046f, curved = true, ringPommel = true),
    URSUS("ursus", "Ursus Knife", 0.26f, 0.048f),
    NOMAD("nomad", "Nomad Knife", 0.25f, 0.042f),
    SKELETON("skeleton", "Skeleton Knife", 0.23f, 0.038f, ringPommel = true),
    PARACORD("paracord", "Paracord Knife", 0.25f, 0.040f),
    SURVIVAL("survival", "Survival Knife", 0.26f, 0.044f)
}

data class GloveDef(
    val id: String,
    val name: String,
    val rarity: SkinRarity,
    val baseColorHex: Int,
    val accentColorHex: Int,
    val collection: String
)

data class SkinDef(
    val id: String,
    val name: String,
    val collection: String,
    val rarity: SkinRarity,
    val primaryHex: Int,
    val secondaryHex: Int,
    val accentHex: Int,
    val metallic: Float = 0.45f,
    val patternStyle: Int = 0 // 0=solid, 1=stripe/camo, 2=fade, 3=hex, 4=marble
)

data class OwnedCosmetic(
    val uid: String,
    val itemType: String, // "WEAPON_SKIN", "KNIFE", "GLOVE"
    val targetWeaponId: String, // e.g. "ak47", "knife", "gloves"
    val skinId: String,
    val knifeModelId: String = "",
    val wearFloat: Float = 0.06f,
    val patternSeed: Int = 412,
    val equipped: Boolean = false
) {
    val wearLevel: WearLevel get() = WearLevel.fromFloat(wearFloat)
}

data class CosmeticCase(
    val id: String,
    val name: String,
    val subtitle: String,
    val costCredits: Int,
    val primaryHex: Int,
    val accentHex: Int,
    val featuredSkinIds: List<String>
)

object SkinCatalog {
    // Original tactical skin designs (non-copyrighted procedural colorways)
    val skins: List<SkinDef> = listOf(
        SkinDef("factory_original", "Factory Original", "Default", SkinRarity.CONSUMER, 0xFF6B7280.toInt(), 0xFF4B5563.toInt(), 0xFF9CA3AF.toInt(), 0.35f, 0),
        SkinDef("dune_drift", "Dune Drift", "Sandstone", SkinRarity.CONSUMER, 0xFFC2A374.toInt(), 0xFF8C704A.toInt(), 0xFFE6CFA8.toInt(), 0.15f, 1),
        SkinDef("slate_ops", "Slate Ops", "Vanguard", SkinRarity.CONSUMER, 0xFF3E4652.toInt(), 0xFF282E37.toInt(), 0xFF7B8594.toInt(), 0.25f, 0),
        SkinDef("cobalt_mesh", "Cobalt Mesh", "Vanguard", SkinRarity.INDUSTRIAL, 0xFF294A70.toInt(), 0xFF1A2F4A.toInt(), 0xFF6BA6E8.toInt(), 0.45f, 3),
        SkinDef("mirage_dust", "Mirage Dust", "Sandstone", SkinRarity.INDUSTRIAL, 0xFFB0844F.toInt(), 0xFF5A4227.toInt(), 0xFFF2CC85.toInt(), 0.25f, 1),
        SkinDef("arctic_grid", "Arctic Grid", "Zero", SkinRarity.MIL_SPEC, 0xFFD2DAE3.toInt(), 0xFF6D7B8D.toInt(), 0xFF38BDF8.toInt(), 0.40f, 3),
        SkinDef("night_carbon", "Night Carbon", "Vanguard", SkinRarity.MIL_SPEC, 0xFF1F232A.toInt(), 0xFF373F4D.toInt(), 0xFFF5A623.toInt(), 0.65f, 3),
        SkinDef("canyon_viper", "Canyon Viper", "Sandstone", SkinRarity.MIL_SPEC, 0xFF7A5634.toInt(), 0xFF3A4D39.toInt(), 0xFFE69F3E.toInt(), 0.30f, 1),
        SkinDef("ember_stripe", "Ember Stripe", "Crimson Apex", SkinRarity.RESTRICTED, 0xFF2A2424.toInt(), 0xFFC2410C.toInt(), 0xFFFBBF24.toInt(), 0.55f, 1),
        SkinDef("pulse_vector", "Pulse Vector", "Zero", SkinRarity.RESTRICTED, 0xFF1E293B.toInt(), 0xFF7C3AED.toInt(), 0xFF22D3EE.toInt(), 0.60f, 3),
        SkinDef("gold_sand", "Gilded Nomad", "Sandstone", SkinRarity.CLASSIFIED, 0xFF1C1917.toInt(), 0xFFD97706.toInt(), 0xFFFDE68A.toInt(), 0.85f, 4),
        SkinDef("nebula_prism", "Nebula Prism", "Zero", SkinRarity.CLASSIFIED, 0xFF311B92.toInt(), 0xFFD946EF.toInt(), 0xFF38BDF8.toInt(), 0.82f, 2),
        SkinDef("crimson_edge", "Crimson Edge", "Crimson Apex", SkinRarity.COVERT, 0xFF1A1D24.toInt(), 0xFFB91C1C.toInt(), 0xFFFF5252.toInt(), 0.78f, 4),
        SkinDef("solar_fade", "Solar Fade", "Crimson Apex", SkinRarity.COVERT, 0xFFEA580C.toInt(), 0xFFF59E0B.toInt(), 0xFFEC4899.toInt(), 0.90f, 2),
        SkinDef("sovereign_jade", "Sovereign Jade", "Sandstone", SkinRarity.COVERT, 0xFF064E3B.toInt(), 0xFF10B981.toInt(), 0xFFFDE047.toInt(), 0.84f, 4),
        SkinDef("obsidian_doppler", "Obsidian Phase", "Special", SkinRarity.SPECIAL, 0xFF0F172A.toInt(), 0xFF06B6D4.toInt(), 0xFFA855F7.toInt(), 0.95f, 4),
        SkinDef("aurora_gold", "Aurora Gold", "Special", SkinRarity.SPECIAL, 0xFFF59E0B.toInt(), 0xFFFEF08A.toInt(), 0xFFB45309.toInt(), 0.98f, 2)
    )

    val gloves: List<GloveDef> = listOf(
        GloveDef("glove_default", "Operator Wraps", SkinRarity.CONSUMER, 0xFF2B3138.toInt(), 0xFF4F5763.toInt(), "Standard"),
        GloveDef("glove_dune", "Sandstorm Leather", SkinRarity.RESTRICTED, 0xFF8C6B43.toInt(), 0xFFC29E6E.toInt(), "Sandstone"),
        GloveDef("glove_carbon", "Carbon Tactical", SkinRarity.CLASSIFIED, 0xFF1F242C.toInt(), 0xFFF5A623.toInt(), "Vanguard"),
        GloveDef("glove_crimson", "Crimson Specialist", SkinRarity.COVERT, 0xFF261E22.toInt(), 0xFFDC2626.toInt(), "Crimson Apex"),
        GloveDef("glove_frost", "Arctic Cobalt", SkinRarity.SPECIAL, 0xFF1E3A5F.toInt(), 0xFF38BDF8.toInt(), "Zero")
    )

    val cases: List<CosmeticCase> = listOf(
        CosmeticCase(
            "case_sandstone", "Sandstone Supply Case", "Desert camo, gilded trims & rare knives",
            250, 0xFF8C6B43.toInt(), 0xFFF5A623.toInt(),
            listOf("dune_drift", "mirage_dust", "canyon_viper", "gold_sand", "sovereign_jade", "aurora_gold")
        ),
        CosmeticCase(
            "case_vanguard", "Vanguard Carbon Case", "Tactical matte alloys & cobalt finishes",
            300, 0xFF263547.toInt(), 0xFF4CA8FF.toInt(),
            listOf("slate_ops", "cobalt_mesh", "night_carbon", "arctic_grid", "pulse_vector", "obsidian_doppler")
        ),
        CosmeticCase(
            "case_crimson", "Crimson Apex Case", "High-tier anodized fades & covert blades",
            400, 0xFF3B1A1F.toInt(), 0xFFEF4444.toInt(),
            listOf("ember_stripe", "nebula_prism", "crimson_edge", "solar_fade", "obsidian_doppler", "aurora_gold")
        )
    )

    private val skinMap = skins.associateBy { it.id }
    private val knifeMap = KnifeModel.entries.associateBy { it.id }
    private val gloveMap = gloves.associateBy { it.id }

    fun getSkin(id: String): SkinDef = skinMap[id] ?: skins.first()
    fun getKnife(id: String): KnifeModel = knifeMap[id] ?: KnifeModel.KARAMBIT
    fun getGlove(id: String): GloveDef = gloveMap[id] ?: gloves.first()

    /**
     * Generates a starter inventory unlocked out-of-the-box so the player immediately
     * has skins, a Karambit, a Butterfly Knife, and gloves to equip and inspect.
     */
    fun starterInventory(): List<OwnedCosmetic> = listOf(
        OwnedCosmetic("start_ak", "WEAPON_SKIN", "ak47", "ember_stripe", wearFloat = 0.08f, patternSeed = 321, equipped = true),
        OwnedCosmetic("start_ak_stock", "WEAPON_SKIN", "ak47", "factory_original", wearFloat = 0.00f, patternSeed = 1, equipped = false),
        OwnedCosmetic("start_m4", "WEAPON_SKIN", "m4a1s", "cobalt_mesh", wearFloat = 0.12f, patternSeed = 514, equipped = true),
        OwnedCosmetic("start_m4a4", "WEAPON_SKIN", "m4a4", "night_carbon", wearFloat = 0.05f, patternSeed = 777, equipped = true),
        OwnedCosmetic("start_m4a4_stock", "WEAPON_SKIN", "m4a4", "factory_original", wearFloat = 0.00f, patternSeed = 1, equipped = false),
        OwnedCosmetic("start_awp", "WEAPON_SKIN", "awp", "solar_fade", wearFloat = 0.03f, patternSeed = 88, equipped = true),
        OwnedCosmetic("start_awp_stock", "WEAPON_SKIN", "awp", "factory_original", wearFloat = 0.00f, patternSeed = 1, equipped = false),
        OwnedCosmetic("start_deagle", "WEAPON_SKIN", "deagle", "gold_sand", wearFloat = 0.06f, patternSeed = 204, equipped = true),
        OwnedCosmetic("start_glock", "WEAPON_SKIN", "glock18", "dune_drift", wearFloat = 0.19f, patternSeed = 112, equipped = true),
        OwnedCosmetic("start_usp", "WEAPON_SKIN", "usps", "arctic_grid", wearFloat = 0.09f, patternSeed = 650, equipped = true),
        OwnedCosmetic("start_karambit", "KNIFE", "knife", "crimson_edge", KnifeModel.KARAMBIT.id, wearFloat = 0.02f, patternSeed = 412, equipped = true),
        OwnedCosmetic("start_butterfly", "KNIFE", "knife", "obsidian_doppler", KnifeModel.BUTTERFLY.id, wearFloat = 0.04f, patternSeed = 999, equipped = false),
        OwnedCosmetic("start_m9", "KNIFE", "knife", "aurora_gold", KnifeModel.M9_BAYONET.id, wearFloat = 0.06f, patternSeed = 144, equipped = false),
        OwnedCosmetic("start_glove_def", "GLOVE", "gloves", "glove_default", wearFloat = 0.10f, patternSeed = 10, equipped = false),
        OwnedCosmetic("start_glove_carbon", "GLOVE", "gloves", "glove_carbon", wearFloat = 0.05f, patternSeed = 77, equipped = true)
    )

    fun rollCaseDrop(caseDef: CosmeticCase, rng: Random = Random.Default): OwnedCosmetic {
        val totalWeight = SkinRarity.entries.sumOf { it.dropWeight }
        var r = rng.nextInt(totalWeight)
        var pickedRarity = SkinRarity.MIL_SPEC
        for (rarity in SkinRarity.entries) {
            r -= rarity.dropWeight
            if (r < 0) {
                pickedRarity = rarity
                break
            }
        }
        val uid = "drop_${System.currentTimeMillis()}_${rng.nextInt(99999)}"
        val wear = rng.nextFloat() * 0.65f
        val seed = rng.nextInt(1, 1000)

        return if (pickedRarity == SkinRarity.SPECIAL) {
            val isGlove = rng.nextFloat() < 0.25f
            if (isGlove) {
                val glove = gloves.drop(1).random(rng)
                OwnedCosmetic(uid, "GLOVE", "gloves", glove.id, wearFloat = wear, patternSeed = seed)
            } else {
                val knife = KnifeModel.entries.random(rng)
                val skin = skins.filter { it.rarity == SkinRarity.SPECIAL || it.rarity == SkinRarity.COVERT }.random(rng)
                OwnedCosmetic(uid, "KNIFE", "knife", skin.id, knife.id, wearFloat = wear * 0.35f, patternSeed = seed)
            }
        } else {
            val pool = skins.filter { it.id in caseDef.featuredSkinIds && it.rarity == pickedRarity }
                .ifEmpty { skins.filter { it.id in caseDef.featuredSkinIds } }
            val skin = pool.random(rng)
            val weapon = WeaponCatalog.allFirearms().random(rng)
            OwnedCosmetic(uid, "WEAPON_SKIN", weapon.id, skin.id, wearFloat = wear, patternSeed = seed)
        }
    }
}
