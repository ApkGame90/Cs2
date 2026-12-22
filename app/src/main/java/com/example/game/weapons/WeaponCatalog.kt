package com.example.game.weapons

import com.example.game.core.Team

enum class WeaponCategory(val label: String, val slotIndex: Int) {
    PISTOL("Pistols", 1),
    SMG("SMGs", 0),
    RIFLE("Rifles", 0),
    SNIPER("Snipers", 0),
    SHOTGUN("Shotguns", 0),
    MG("Machine Guns", 0),
    SPECIAL("Special", 2),
    GRENADE("Grenades", 3),
    KNIFE("Knife", 2)
}

enum class WeaponSoundProfile {
    PISTOL_LIGHT,
    PISTOL_SILENCED,
    PISTOL_HEAVY,
    SMG_FAST,
    SMG_SILENCED,
    RIFLE_AK,
    RIFLE_M4,
    RIFLE_SILENCED,
    SNIPER_AWP,
    SNIPER_LIGHT,
    SHOTGUN_PUMP,
    SHOTGUN_AUTO,
    MG_HEAVY,
    TASER,
    KNIFE_SLASH,
    GRENADE_THROW,
    C4_BEEP
}

enum class ScopeStyle {
    NONE,
    IRON_ADS,
    OPTIC_DOT,
    SNIPER_MIL_DOT
}

data class WeaponDef(
    val id: String,
    val name: String,
    val category: WeaponCategory,
    val price: Int,
    val damage: Int,
    val headshotMult: Float,
    val armorPen: Float,
    val fireRateRpm: Float,
    val magSize: Int,
    val reserveAmmo: Int,
    val reloadTimeSec: Float,
    val recoilPitch: Float,
    val recoilYaw: Float,
    val spreadBase: Float,
    val spreadMove: Float,
    val rangeMeters: Float,
    val pellets: Int = 1,
    val isAutomatic: Boolean = true,
    val isSilenced: Boolean = false,
    val scopeStyle: ScopeStyle = ScopeStyle.IRON_ADS,
    val adsFov: Float = 56f,
    val moveSpeedMult: Float = 1.0f,
    val killReward: Int = 300,
    val teamRestriction: Team? = null, // null = both
    val sound: WeaponSoundProfile = WeaponSoundProfile.RIFLE_AK,
    val lengthScale: Float = 1.0f,
    val barrelLength: Float = 0.45f,
    val primaryColorHex: Int = 0xFF3A414C.toInt(),
    val accentColorHex: Int = 0xFF6B7280.toInt()
) {
    val fireIntervalSec: Float get() = if (fireRateRpm > 0f) 60f / fireRateRpm else 0.5f
    val isGrenade: Boolean get() = category == WeaponCategory.GRENADE
    val isBomb: Boolean get() = id == "c4"
    val isKnife: Boolean get() = category == WeaponCategory.KNIFE
}

object WeaponCatalog {

    val all: List<WeaponDef> = listOf(
        // ========== PISTOLS (10) ==========
        WeaponDef(
            "glock18", "Glock-18", WeaponCategory.PISTOL, 200, 26, 3.8f, 0.47f, 400f,
            20, 120, 2.2f, 1.3f, 0.45f, 0.9f, 2.4f, 65f, isAutomatic = false,
            moveSpeedMult = 1.02f, killReward = 300, teamRestriction = Team.T,
            sound = WeaponSoundProfile.PISTOL_LIGHT, lengthScale = 0.58f, barrelLength = 0.24f,
            primaryColorHex = 0xFF2B3038.toInt(), accentColorHex = 0xFF555E6D.toInt()
        ),
        WeaponDef(
            "usps", "USP-S", WeaponCategory.PISTOL, 200, 34, 4.0f, 0.50f, 352f,
            12, 24, 2.2f, 1.1f, 0.28f, 0.55f, 2.0f, 75f, isAutomatic = false, isSilenced = true,
            moveSpeedMult = 1.02f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.PISTOL_SILENCED, lengthScale = 0.68f, barrelLength = 0.34f,
            primaryColorHex = 0xFF232830.toInt(), accentColorHex = 0xFF7B8594.toInt()
        ),
        WeaponDef(
            "p2000", "P2000", WeaponCategory.PISTOL, 200, 33, 3.9f, 0.50f, 352f,
            13, 52, 2.2f, 1.15f, 0.3f, 0.6f, 2.1f, 72f, isAutomatic = false,
            moveSpeedMult = 1.02f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.PISTOL_LIGHT, lengthScale = 0.58f, barrelLength = 0.24f,
            primaryColorHex = 0xFF333A44.toInt(), accentColorHex = 0xFF919AA8.toInt()
        ),
        WeaponDef(
            "p250", "P250", WeaponCategory.PISTOL, 300, 36, 3.8f, 0.64f, 400f,
            13, 26, 2.2f, 1.45f, 0.42f, 0.72f, 2.3f, 70f, isAutomatic = false,
            moveSpeedMult = 1.02f, killReward = 300,
            sound = WeaponSoundProfile.PISTOL_LIGHT, lengthScale = 0.57f, barrelLength = 0.23f,
            primaryColorHex = 0xFF3B4049.toInt(), accentColorHex = 0xFF626A76.toInt()
        ),
        WeaponDef(
            "fiveseven", "Five-SeveN", WeaponCategory.PISTOL, 500, 32, 3.9f, 0.91f, 400f,
            20, 100, 2.2f, 1.35f, 0.38f, 0.65f, 2.2f, 74f, isAutomatic = false,
            moveSpeedMult = 1.02f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.PISTOL_LIGHT, lengthScale = 0.60f, barrelLength = 0.25f,
            primaryColorHex = 0xFF2F3845.toInt(), accentColorHex = 0xFF4F627A.toInt()
        ),
        WeaponDef(
            "tec9", "Tec-9", WeaponCategory.PISTOL, 500, 33, 3.9f, 0.90f, 500f,
            18, 90, 2.5f, 1.6f, 0.65f, 0.9f, 1.6f, 68f, isAutomatic = false,
            moveSpeedMult = 1.03f, killReward = 300, teamRestriction = Team.T,
            sound = WeaponSoundProfile.PISTOL_LIGHT, lengthScale = 0.66f, barrelLength = 0.27f,
            primaryColorHex = 0xFF323232.toInt(), accentColorHex = 0xFF7D6B52.toInt()
        ),
        WeaponDef(
            "cz75", "CZ75-Auto", WeaponCategory.PISTOL, 500, 31, 3.5f, 0.77f, 600f,
            12, 12, 2.7f, 1.8f, 0.72f, 1.05f, 2.6f, 62f, isAutomatic = true,
            moveSpeedMult = 1.02f, killReward = 100,
            sound = WeaponSoundProfile.SMG_FAST, lengthScale = 0.62f, barrelLength = 0.25f,
            primaryColorHex = 0xFF2A2E35.toInt(), accentColorHex = 0xFF6E7580.toInt()
        ),
        WeaponDef(
            "dual_berettas", "Dual Berettas", WeaponCategory.PISTOL, 300, 30, 3.5f, 0.57f, 500f,
            30, 120, 3.4f, 1.25f, 0.65f, 1.1f, 2.5f, 62f, isAutomatic = false,
            moveSpeedMult = 1.02f, killReward = 300,
            sound = WeaponSoundProfile.PISTOL_LIGHT, lengthScale = 0.64f, barrelLength = 0.26f,
            primaryColorHex = 0xFF363C44.toInt(), accentColorHex = 0xFF9EA7B3.toInt()
        ),
        WeaponDef(
            "deagle", "Desert Eagle", WeaponCategory.PISTOL, 700, 58, 4.0f, 0.93f, 267f,
            7, 35, 2.2f, 4.4f, 0.95f, 0.42f, 3.6f, 88f, isAutomatic = false,
            moveSpeedMult = 0.98f, killReward = 300,
            sound = WeaponSoundProfile.PISTOL_HEAVY, lengthScale = 0.72f, barrelLength = 0.30f,
            primaryColorHex = 0xFF8C949E.toInt(), accentColorHex = 0xFF252A31.toInt()
        ),
        WeaponDef(
            "r8", "R8 Revolver", WeaponCategory.PISTOL, 600, 82, 4.0f, 0.93f, 120f,
            8, 8, 2.3f, 4.8f, 0.6f, 0.25f, 3.8f, 95f, isAutomatic = false,
            moveSpeedMult = 0.95f, killReward = 300,
            sound = WeaponSoundProfile.PISTOL_HEAVY, lengthScale = 0.76f, barrelLength = 0.34f,
            primaryColorHex = 0xFF6B7280.toInt(), accentColorHex = 0xFF5A3D28.toInt()
        ),

        // ========== SMGs (7) ==========
        WeaponDef(
            "mac10", "MAC-10", WeaponCategory.SMG, 1050, 27, 3.2f, 0.57f, 800f,
            30, 100, 2.6f, 1.35f, 0.7f, 1.35f, 1.8f, 52f,
            moveSpeedMult = 1.03f, killReward = 600, teamRestriction = Team.T,
            sound = WeaponSoundProfile.SMG_FAST, lengthScale = 0.70f, barrelLength = 0.28f,
            primaryColorHex = 0xFF292E33.toInt(), accentColorHex = 0xFF5E6570.toInt()
        ),
        WeaponDef(
            "mp9", "MP9", WeaponCategory.SMG, 1250, 26, 3.4f, 0.60f, 857f,
            30, 120, 2.1f, 1.25f, 0.62f, 1.1f, 1.7f, 58f,
            moveSpeedMult = 1.03f, killReward = 600, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.SMG_FAST, lengthScale = 0.72f, barrelLength = 0.28f,
            primaryColorHex = 0xFF343B44.toInt(), accentColorHex = 0xFF586575.toInt()
        ),
        WeaponDef(
            "mp7", "MP7", WeaponCategory.SMG, 1500, 29, 3.4f, 0.62f, 750f,
            30, 120, 3.1f, 1.2f, 0.5f, 0.85f, 1.9f, 64f,
            moveSpeedMult = 0.99f, killReward = 600,
            sound = WeaponSoundProfile.SMG_FAST, lengthScale = 0.78f, barrelLength = 0.31f,
            primaryColorHex = 0xFF2B313A.toInt(), accentColorHex = 0xFF677280.toInt()
        ),
        WeaponDef(
            "mp5sd", "MP5-SD", WeaponCategory.SMG, 1500, 27, 3.4f, 0.62f, 750f,
            30, 120, 2.9f, 1.05f, 0.42f, 0.82f, 1.8f, 65f, isSilenced = true,
            moveSpeedMult = 1.01f, killReward = 600,
            sound = WeaponSoundProfile.SMG_SILENCED, lengthScale = 0.88f, barrelLength = 0.38f,
            primaryColorHex = 0xFF23282F.toInt(), accentColorHex = 0xFF4F5763.toInt()
        ),
        WeaponDef(
            "ump45", "UMP-45", WeaponCategory.SMG, 1200, 34, 3.4f, 0.65f, 666f,
            25, 100, 3.4f, 1.55f, 0.55f, 0.95f, 2.0f, 60f,
            moveSpeedMult = 0.99f, killReward = 600,
            sound = WeaponSoundProfile.SMG_FAST, lengthScale = 0.82f, barrelLength = 0.33f,
            primaryColorHex = 0xFF31353B.toInt(), accentColorHex = 0xFF707884.toInt()
        ),
        WeaponDef(
            "p90", "P90", WeaponCategory.SMG, 2350, 26, 3.3f, 0.69f, 857f,
            50, 100, 3.3f, 1.15f, 0.68f, 1.1f, 1.5f, 58f,
            moveSpeedMult = 0.99f, killReward = 300,
            sound = WeaponSoundProfile.SMG_FAST, lengthScale = 0.78f, barrelLength = 0.30f,
            primaryColorHex = 0xFF383E47.toInt(), accentColorHex = 0xFF8A7F68.toInt()
        ),
        WeaponDef(
            "bizon", "PP-Bizon", WeaponCategory.SMG, 1400, 24, 3.2f, 0.57f, 750f,
            64, 120, 2.4f, 1.2f, 0.68f, 1.25f, 1.7f, 55f,
            moveSpeedMult = 1.02f, killReward = 600,
            sound = WeaponSoundProfile.SMG_FAST, lengthScale = 0.84f, barrelLength = 0.33f,
            primaryColorHex = 0xFF2E333A.toInt(), accentColorHex = 0xFF6B533F.toInt()
        ),

        // ========== RIFLES (7) ==========
        WeaponDef(
            "ak47", "AK-47", WeaponCategory.RIFLE, 2700, 36, 4.0f, 0.77f, 600f,
            30, 90, 2.5f, 2.35f, 0.72f, 0.48f, 3.4f, 110f,
            moveSpeedMult = 0.92f, killReward = 300, teamRestriction = Team.T,
            sound = WeaponSoundProfile.RIFLE_AK, lengthScale = 1.08f, barrelLength = 0.50f,
            primaryColorHex = 0xFF2A2E34.toInt(), accentColorHex = 0xFF8B5A2B.toInt()
        ),
        WeaponDef(
            "m4a4", "M4A4", WeaponCategory.RIFLE, 3100, 33, 3.6f, 0.70f, 666f,
            30, 90, 3.1f, 1.7f, 0.55f, 0.42f, 3.1f, 110f,
            moveSpeedMult = 0.94f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.RIFLE_M4, lengthScale = 1.05f, barrelLength = 0.48f,
            primaryColorHex = 0xFF2F353F.toInt(), accentColorHex = 0xFF5D6673.toInt()
        ),
        WeaponDef(
            "m4a1s", "M4A1-S", WeaponCategory.RIFLE, 2900, 35, 3.6f, 0.70f, 600f,
            20, 80, 3.1f, 1.35f, 0.36f, 0.34f, 2.9f, 115f, isSilenced = true,
            moveSpeedMult = 0.94f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.RIFLE_SILENCED, lengthScale = 1.18f, barrelLength = 0.58f,
            primaryColorHex = 0xFF22272F.toInt(), accentColorHex = 0xFF4B5461.toInt()
        ),
        WeaponDef(
            "galil", "Galil AR", WeaponCategory.RIFLE, 1800, 30, 3.6f, 0.77f, 666f,
            35, 90, 3.0f, 1.9f, 0.68f, 0.68f, 3.1f, 95f,
            moveSpeedMult = 0.93f, killReward = 300, teamRestriction = Team.T,
            sound = WeaponSoundProfile.RIFLE_AK, lengthScale = 1.02f, barrelLength = 0.45f,
            primaryColorHex = 0xFF3A4136.toInt(), accentColorHex = 0xFF6B7062.toInt()
        ),
        WeaponDef(
            "famas", "FAMAS", WeaponCategory.RIFLE, 2050, 30, 3.6f, 0.70f, 666f,
            25, 90, 3.3f, 1.65f, 0.58f, 0.64f, 3.0f, 95f,
            moveSpeedMult = 0.94f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.RIFLE_M4, lengthScale = 0.96f, barrelLength = 0.42f,
            primaryColorHex = 0xFF343B45.toInt(), accentColorHex = 0xFF5A6474.toInt()
        ),
        WeaponDef(
            "aug", "AUG", WeaponCategory.RIFLE, 3300, 29, 3.9f, 0.90f, 600f,
            30, 90, 3.7f, 1.6f, 0.46f, 0.36f, 3.2f, 118f,
            scopeStyle = ScopeStyle.OPTIC_DOT, adsFov = 38f,
            moveSpeedMult = 0.93f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.RIFLE_M4, lengthScale = 1.00f, barrelLength = 0.46f,
            primaryColorHex = 0xFF475142.toInt(), accentColorHex = 0xFF2B302C.toInt()
        ),
        WeaponDef(
            "sg553", "SG 553", WeaponCategory.RIFLE, 3000, 31, 4.0f, 1.00f, 545f,
            30, 90, 2.8f, 2.1f, 0.65f, 0.32f, 3.4f, 120f,
            scopeStyle = ScopeStyle.OPTIC_DOT, adsFov = 38f,
            moveSpeedMult = 0.91f, killReward = 300, teamRestriction = Team.T,
            sound = WeaponSoundProfile.RIFLE_AK, lengthScale = 1.04f, barrelLength = 0.48f,
            primaryColorHex = 0xFF3B3F3B.toInt(), accentColorHex = 0xFF706352.toInt()
        ),

        // ========== SNIPERS (4) ==========
        WeaponDef(
            "awp", "AWP", WeaponCategory.SNIPER, 4750, 115, 4.0f, 0.97f, 41f,
            5, 30, 3.7f, 5.2f, 0.4f, 0.14f, 5.5f, 165f, isAutomatic = false,
            scopeStyle = ScopeStyle.SNIPER_MIL_DOT, adsFov = 20f,
            moveSpeedMult = 0.86f, killReward = 100,
            sound = WeaponSoundProfile.SNIPER_AWP, lengthScale = 1.38f, barrelLength = 0.68f,
            primaryColorHex = 0xFF3A4E3C.toInt(), accentColorHex = 0xFF1E2429.toInt()
        ),
        WeaponDef(
            "ssg08", "SSG 08", WeaponCategory.SNIPER, 1700, 82, 4.0f, 0.85f, 48f,
            10, 90, 3.7f, 3.0f, 0.35f, 0.18f, 2.2f, 155f, isAutomatic = false,
            scopeStyle = ScopeStyle.SNIPER_MIL_DOT, adsFov = 24f,
            moveSpeedMult = 0.99f, killReward = 300,
            sound = WeaponSoundProfile.SNIPER_LIGHT, lengthScale = 1.32f, barrelLength = 0.62f,
            primaryColorHex = 0xFF424A56.toInt(), accentColorHex = 0xFF20252C.toInt()
        ),
        WeaponDef(
            "g3sg1", "G3SG1", WeaponCategory.SNIPER, 5000, 74, 4.0f, 0.82f, 240f,
            20, 90, 4.7f, 2.7f, 0.65f, 0.25f, 4.6f, 150f, isAutomatic = true,
            scopeStyle = ScopeStyle.SNIPER_MIL_DOT, adsFov = 24f,
            moveSpeedMult = 0.88f, killReward = 300, teamRestriction = Team.T,
            sound = WeaponSoundProfile.SNIPER_LIGHT, lengthScale = 1.24f, barrelLength = 0.56f,
            primaryColorHex = 0xFF2C3136.toInt(), accentColorHex = 0xFF6B5C48.toInt()
        ),
        WeaponDef(
            "scar20", "SCAR-20", WeaponCategory.SNIPER, 5000, 72, 4.0f, 0.82f, 240f,
            20, 90, 3.1f, 2.5f, 0.6f, 0.24f, 4.5f, 150f, isAutomatic = true,
            scopeStyle = ScopeStyle.SNIPER_MIL_DOT, adsFov = 24f,
            moveSpeedMult = 0.88f, killReward = 300, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.SNIPER_LIGHT, lengthScale = 1.22f, barrelLength = 0.55f,
            primaryColorHex = 0xFF6F6554.toInt(), accentColorHex = 0xFF2D3238.toInt()
        ),

        // ========== SHOTGUNS (4) ==========
        WeaponDef(
            "nova", "Nova", WeaponCategory.SHOTGUN, 1050, 24, 2.4f, 0.50f, 68f,
            8, 32, 3.4f, 4.2f, 1.0f, 3.6f, 4.5f, 32f, pellets = 9, isAutomatic = false,
            moveSpeedMult = 0.94f, killReward = 900,
            sound = WeaponSoundProfile.SHOTGUN_PUMP, lengthScale = 1.12f, barrelLength = 0.52f,
            primaryColorHex = 0xFF2F343C.toInt(), accentColorHex = 0xFF7D5333.toInt()
        ),
        WeaponDef(
            "xm1014", "XM1014", WeaponCategory.SHOTGUN, 2000, 20, 2.2f, 0.80f, 171f,
            7, 32, 3.2f, 3.8f, 1.1f, 4.1f, 4.8f, 30f, pellets = 6, isAutomatic = true,
            moveSpeedMult = 0.93f, killReward = 900,
            sound = WeaponSoundProfile.SHOTGUN_AUTO, lengthScale = 1.08f, barrelLength = 0.48f,
            primaryColorHex = 0xFF2E3339.toInt(), accentColorHex = 0xFF5A626E.toInt()
        ),
        WeaponDef(
            "mag7", "MAG-7", WeaponCategory.SHOTGUN, 1300, 28, 2.3f, 0.75f, 71f,
            5, 32, 2.5f, 4.0f, 1.0f, 3.8f, 3.6f, 28f, pellets = 8, isAutomatic = false,
            moveSpeedMult = 0.96f, killReward = 900, teamRestriction = Team.CT,
            sound = WeaponSoundProfile.SHOTGUN_PUMP, lengthScale = 0.88f, barrelLength = 0.36f,
            primaryColorHex = 0xFF2B313B.toInt(), accentColorHex = 0xFF4F5C70.toInt()
        ),
        WeaponDef(
            "sawedoff", "Sawed-Off", WeaponCategory.SHOTGUN, 1100, 30, 2.2f, 0.75f, 71f,
            7, 32, 3.2f, 4.6f, 1.3f, 4.8f, 5.2f, 22f, pellets = 8, isAutomatic = false,
            moveSpeedMult = 0.94f, killReward = 900, teamRestriction = Team.T,
            sound = WeaponSoundProfile.SHOTGUN_PUMP, lengthScale = 0.82f, barrelLength = 0.30f,
            primaryColorHex = 0xFF33363C.toInt(), accentColorHex = 0xFF84552D.toInt()
        ),

        // ========== MACHINE GUNS (2) ==========
        WeaponDef(
            "m249", "M249", WeaponCategory.MG, 5200, 32, 3.6f, 0.80f, 750f,
            100, 200, 5.2f, 1.9f, 0.95f, 1.05f, 4.2f, 95f,
            moveSpeedMult = 0.82f, killReward = 300,
            sound = WeaponSoundProfile.MG_HEAVY, lengthScale = 1.26f, barrelLength = 0.56f,
            primaryColorHex = 0xFF313835.toInt(), accentColorHex = 0xFF6B715C.toInt()
        ),
        WeaponDef(
            "negev", "Negev", WeaponCategory.MG, 1700, 34, 3.5f, 0.71f, 800f,
            150, 300, 5.0f, 1.6f, 1.15f, 1.4f, 4.6f, 90f,
            moveSpeedMult = 0.80f, killReward = 300,
            sound = WeaponSoundProfile.MG_HEAVY, lengthScale = 1.22f, barrelLength = 0.54f,
            primaryColorHex = 0xFF353A3F.toInt(), accentColorHex = 0xFF5D666E.toInt()
        ),

        // ========== SPECIAL (2) ==========
        WeaponDef(
            "zeus", "Zeus x27", WeaponCategory.SPECIAL, 200, 125, 1.0f, 1.0f, 30f,
            1, 0, 1.0f, 2.0f, 0.3f, 0.1f, 0.5f, 6.2f, isAutomatic = false,
            scopeStyle = ScopeStyle.NONE, moveSpeedMult = 1.0f, killReward = 0,
            sound = WeaponSoundProfile.TASER, lengthScale = 0.52f, barrelLength = 0.18f,
            primaryColorHex = 0xFF282C33.toInt(), accentColorHex = 0xFFFFC107.toInt()
        ),
        WeaponDef(
            "c4", "C4 Explosive", WeaponCategory.SPECIAL, 0, 0, 1.0f, 1.0f, 10f,
            1, 0, 1.0f, 0f, 0f, 0f, 0f, 3.0f, isAutomatic = false,
            scopeStyle = ScopeStyle.NONE, moveSpeedMult = 1.04f, killReward = 0,
            teamRestriction = Team.T, sound = WeaponSoundProfile.C4_BEEP,
            lengthScale = 0.48f, barrelLength = 0.12f,
            primaryColorHex = 0xFF69614B.toInt(), accentColorHex = 0xFFEF4444.toInt()
        ),

        // ========== GRENADES (6) ==========
        WeaponDef(
            "smoke", "Smoke Grenade", WeaponCategory.GRENADE, 300, 0, 1f, 0f, 60f,
            1, 0, 0.5f, 0f, 0f, 0f, 0f, 28f, isAutomatic = false, scopeStyle = ScopeStyle.NONE,
            moveSpeedMult = 1.04f, sound = WeaponSoundProfile.GRENADE_THROW,
            primaryColorHex = 0xFF5A6572.toInt(), accentColorHex = 0xFF22C55E.toInt()
        ),
        WeaponDef(
            "hegrenade", "HE Grenade", WeaponCategory.GRENADE, 300, 96, 1f, 0.6f, 60f,
            1, 0, 0.5f, 0f, 0f, 0f, 0f, 28f, isAutomatic = false, scopeStyle = ScopeStyle.NONE,
            moveSpeedMult = 1.04f, sound = WeaponSoundProfile.GRENADE_THROW,
            primaryColorHex = 0xFF475442.toInt(), accentColorHex = 0xFFEF4444.toInt()
        ),
        WeaponDef(
            "flashbang", "Flashbang", WeaponCategory.GRENADE, 200, 0, 1f, 0f, 60f,
            1, 0, 0.5f, 0f, 0f, 0f, 0f, 28f, isAutomatic = false, scopeStyle = ScopeStyle.NONE,
            moveSpeedMult = 1.04f, sound = WeaponSoundProfile.GRENADE_THROW,
            primaryColorHex = 0xFFC5CCD6.toInt(), accentColorHex = 0xFF3B82F6.toInt()
        ),
        WeaponDef(
            "molotov", "Molotov", WeaponCategory.GRENADE, 400, 42, 1f, 0.9f, 60f,
            1, 0, 0.5f, 0f, 0f, 0f, 0f, 26f, isAutomatic = false, scopeStyle = ScopeStyle.NONE,
            moveSpeedMult = 1.04f, teamRestriction = Team.T, sound = WeaponSoundProfile.GRENADE_THROW,
            primaryColorHex = 0xFF9E5A2B.toInt(), accentColorHex = 0xFFFF6D00.toInt()
        ),
        WeaponDef(
            "incgrenade", "Incendiary", WeaponCategory.GRENADE, 600, 42, 1f, 0.9f, 60f,
            1, 0, 0.5f, 0f, 0f, 0f, 0f, 26f, isAutomatic = false, scopeStyle = ScopeStyle.NONE,
            moveSpeedMult = 1.04f, teamRestriction = Team.CT, sound = WeaponSoundProfile.GRENADE_THROW,
            primaryColorHex = 0xFF404854.toInt(), accentColorHex = 0xFFFF7A00.toInt()
        ),
        WeaponDef(
            "decoy", "Decoy", WeaponCategory.GRENADE, 50, 0, 1f, 0f, 60f,
            1, 0, 0.5f, 0f, 0f, 0f, 0f, 28f, isAutomatic = false, scopeStyle = ScopeStyle.NONE,
            moveSpeedMult = 1.04f, sound = WeaponSoundProfile.GRENADE_THROW,
            primaryColorHex = 0xFF4E5660.toInt(), accentColorHex = 0xFFF59E0B.toInt()
        ),

        // ========== KNIFE BASE ==========
        WeaponDef(
            "knife", "Tactical Knife", WeaponCategory.KNIFE, 0, 55, 1.0f, 0.85f, 110f,
            1, 0, 0.2f, 0f, 0f, 0f, 0f, 3.0f, isAutomatic = false, scopeStyle = ScopeStyle.NONE,
            moveSpeedMult = 1.08f, killReward = 1500, sound = WeaponSoundProfile.KNIFE_SLASH,
            lengthScale = 0.45f, barrelLength = 0.22f,
            primaryColorHex = 0xFFB0B8C4.toInt(), accentColorHex = 0xFF2B2F36.toInt()
        )
    )

    private val byId = all.associateBy { it.id }

    fun get(id: String): WeaponDef = byId[id] ?: byId.getValue("ak47")

    fun buyableFor(team: Team, category: WeaponCategory): List<WeaponDef> =
        all.filter {
            it.category == category &&
                it.price > 0 &&
                (it.teamRestriction == null || it.teamRestriction == team)
        }

    fun allFirearms(): List<WeaponDef> =
        all.filter { !it.isGrenade && !it.isBomb && !it.isKnife }
}
