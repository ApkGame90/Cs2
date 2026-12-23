package com.example.game.sim

import com.example.game.audio.AudioEngine
import com.example.game.core.BombState
import com.example.game.core.BotDifficulty
import com.example.game.core.GameMode
import com.example.game.core.GameSettings
import com.example.game.core.RoundPhase
import com.example.game.core.Team
import com.example.game.core.Vec3
import com.example.game.core.clamp
import com.example.game.core.lerp
import com.example.game.core.normalizeAngleDeg
import com.example.game.engine.CharacterAnimState
import com.example.game.engine.ParticleSystem
import com.example.game.map.Dust2Map
import com.example.game.weapons.WeaponCatalog
import com.example.game.weapons.WeaponCategory
import com.example.game.weapons.WeaponDef
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Actor(
    val id: Int,
    var name: String,
    var team: Team,
    val isLocalPlayer: Boolean = false,
    val isBot: Boolean = false,
    val isRemoteHuman: Boolean = false,
    var pos: Vec3 = Vec3(),
    var vel: Vec3 = Vec3(),
    var yaw: Float = 0f, // 0 = -Z (north), +90 = +X (east)
    var pitch: Float = 0f, // + up, - down
    var hp: Int = 100,
    var armor: Int = 0,
    var hasHelmet: Boolean = false,
    var hasKit: Boolean = false,
    var hasBomb: Boolean = false,
    var alive: Boolean = true,
    var crouched: Boolean = false,
    var onGround: Boolean = true,
    var money: Int = 800,
    var kills: Int = 0,
    var deaths: Int = 0,
    var assists: Int = 0,
    var headshots: Int = 0,
    var mvps: Int = 0,
    var roundDamage: Int = 0,
    var roundKills: Int = 0,
    // Inventory slots: 0=primary, 1=secondary, 2=knife, 3=grenade list, 4=c4
    var primaryWeaponId: String? = null,
    var secondaryWeaponId: String = "usps",
    var grenades: MutableList<String> = mutableListOf(),
    var activeWeaponId: String = "usps",
    var magAmmo: MutableMap<String, Int> = mutableMapOf(),
    var reserveAmmo: MutableMap<String, Int> = mutableMapOf(),
    var fireCooldown: Float = 0f,
    var reloadTimer: Float = 0f,
    var switchAnimTimer: Float = 0f,
    var drawAnimTimer: Float = 0f,
    var shootAnimTimer: Float = 0f,
    var awpBoltTimer: Float = 0f,
    var inspectTimer: Float = 0f,
    var recoilOffset: Float = 0f,
    var recoilYawOffset: Float = 0f,
    var muzzleFlashTimer: Float = 0f,
    var flashBlindTimer: Float = 0f,
    var footstepTimer: Float = 0f,
    var walkBobPhase: Float = 0f,
    var attackSwingTimer: Float = 0f,
    // AI fields
    var botPath: List<Int> = emptyList(),
    var botPathIndex: Int = 0,
    var botTargetId: Int = -1,
    var botReactionTimer: Float = 0f,
    var botStrafeDir: Float = 1f,
    var botStrafeTimer: Float = 0f,
    var botGoalSite: String = "A",
    var botStuckTimer: Float = 0f,
    var lastPos: Vec3 = Vec3(),
    // 3D character model, scaling & skeletal animation state
    var modelVariantIdx: Int = 0,
    var modelScale: Float = 1.0f,
    var animState: CharacterAnimState = CharacterAnimState.IDLE,
    var prevAnimState: CharacterAnimState? = null,
    var animTime: Float = 0f,
    var prevAnimTime: Float = 0f,
    var animBlend: Float = 1f,
    var deathTimer: Float = 0f,
    var isPlanting: Boolean = false,
    var isDefusing: Boolean = false,
    // Smooth remote LAN interpolation targets
    var remoteTargetPos: Vec3? = null,
    var remoteTargetYaw: Float? = null
) {
    fun clampedModelScale(): Float = modelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
    fun effectiveScale(competitiveFixed: Boolean): Float = if (competitiveFixed) 1.0f else clampedModelScale()

    fun capsuleRadius(competitiveFixed: Boolean = false): Float = 0.44f * effectiveScale(competitiveFixed)
    fun capsuleHeight(competitiveFixed: Boolean = false): Float = (if (crouched) 1.28f else 1.76f) * effectiveScale(competitiveFixed)

    fun eyeHeight(competitiveFixed: Boolean = false): Float =
        (if (crouched) 1.18f else 1.62f) * effectiveScale(competitiveFixed)

    fun eyePos(competitiveFixed: Boolean = false): Vec3 =
        Vec3(pos.x, pos.y + eyeHeight(competitiveFixed), pos.z)

    fun headCenter(competitiveFixed: Boolean = false): Vec3 =
        Vec3(pos.x, pos.y + (if (crouched) 1.14f else 1.56f) * effectiveScale(competitiveFixed), pos.z)

    fun chestCenter(competitiveFixed: Boolean = false): Vec3 =
        Vec3(pos.x, pos.y + (if (crouched) 0.78f else 1.08f) * effectiveScale(competitiveFixed), pos.z)

    fun headHitboxRadius(competitiveFixed: Boolean = false): Float = 0.24f * effectiveScale(competitiveFixed)
    fun bodyHitboxRadius(competitiveFixed: Boolean = false): Float = 0.36f * effectiveScale(competitiveFixed)

    fun transitionAnimState(next: CharacterAnimState) {
        if (next == animState) return
        prevAnimState = animState
        prevAnimTime = animTime
        animState = next
        animTime = 0f
        animBlend = 0f
    }

    fun activeWeapon(): WeaponDef = WeaponCatalog.get(activeWeaponId)
    fun currentMag(): Int = magAmmo[activeWeaponId] ?: activeWeapon().magSize
    fun currentReserve(): Int = reserveAmmo[activeWeaponId] ?: activeWeapon().reserveAmmo
}

data class ThrownGrenade(
    val id: String,
    val ownerId: Int,
    val team: Team,
    val pos: Vec3,
    val vel: Vec3,
    var fuse: Float,
    var detonated: Boolean = false
)

data class ActiveHazard(
    val type: String, // "SMOKE", "FIRE", "DECOY"
    val pos: Vec3,
    var remaining: Float,
    var tickTimer: Float = 0f,
    val ownerId: Int
)

data class KillFeedEntry(
    val id: Long,
    val killerName: String,
    val killerTeam: Team,
    val victimName: String,
    val victimTeam: Team,
    val weaponName: String,
    val headshot: Boolean,
    var age: Float = 0f
)

data class HudSnapshot(
    val phase: RoundPhase = RoundPhase.BUY,
    val roundNumber: Int = 1,
    val ctScore: Int = 0,
    val tScore: Int = 0,
    val ctAlive: Int = 5,
    val tAlive: Int = 5,
    val phaseTimeSec: Float = 15f,
    val bombState: BombState = BombState.CARRIED,
    val bombSite: String = "",
    val bombTimerSec: Float = 40f,
    val bombActionProgress: Float = 0f,
    val bombActionLabel: String = "",
    val canPlantBomb: Boolean = false,
    val canDefuseBomb: Boolean = false,
    val playerHp: Int = 100,
    val playerArmor: Int = 0,
    val playerHasHelmet: Boolean = false,
    val playerHasKit: Boolean = false,
    val playerHasBomb: Boolean = false,
    val playerMoney: Int = 800,
    val playerAlive: Boolean = true,
    val playerTeam: Team = Team.T,
    val playerCallout: String = "T Spawn",
    val activeWeaponId: String = "glock18",
    val activeWeaponName: String = "Glock-18",
    val primaryWeaponId: String? = null,
    val secondaryWeaponId: String = "glock18",
    val grenades: List<String> = emptyList(),
    val magAmmo: Int = 20,
    val magSize: Int = 20,
    val reserveAmmo: Int = 120,
    val reloading: Boolean = false,
    val adsActive: Boolean = false,
    val scopeStyle: String = "NONE",
    val crouched: Boolean = false,
    val flashAlpha: Float = 0f,
    val damageFlashAlpha: Float = 0f,
    val hitmarkerAlpha: Float = 0f,
    val hitmarkerHeadshot: Boolean = false,
    val spectatingName: String = "",
    val killFeed: List<KillFeedEntry> = emptyList(),
    val roundBannerText: String = "",
    val roundBannerSub: String = "",
    val mvpName: String = "",
    val scoreboard: List<ScoreRow> = emptyList(),
    val matchWinner: Team? = null,
    val fps: Int = 60,
    val radarBlips: List<RadarBlip> = emptyList(),
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYaw: Float = 0f,
    val bombPosX: Float = 0f,
    val bombPosZ: Float = 0f
)

data class ScoreRow(
    val id: Int,
    val name: String,
    val team: Team,
    val kills: Int,
    val deaths: Int,
    val assists: Int,
    val headshots: Int,
    val mvps: Int,
    val money: Int,
    val alive: Boolean,
    val isLocal: Boolean,
    val isBot: Boolean
)

data class RadarBlip(
    val x: Float,
    val z: Float,
    val team: Team,
    val isLocal: Boolean,
    val hasBomb: Boolean
)

class GameSimulation(
    val map: Dust2Map,
    val particles: ParticleSystem,
    val audio: AudioEngine
) {
    val actors = mutableListOf<Actor>()
    val thrownGrenades = mutableListOf<ThrownGrenade>()
    val hazards = mutableListOf<ActiveHazard>()
    val killFeed = mutableListOf<KillFeedEntry>()

    @Volatile var settings: GameSettings = GameSettings()
    @Volatile var gameMode: GameMode = GameMode.MENU
    @Volatile var difficulty: BotDifficulty = BotDifficulty.NORMAL

    // Match state
    @Volatile var phase: RoundPhase = RoundPhase.BUY
    @Volatile var roundNumber: Int = 1
    @Volatile var ctScore: Int = 0
    @Volatile var tScore: Int = 0
    @Volatile var ctLossStreak: Int = 0
    @Volatile var tLossStreak: Int = 0
    @Volatile var phaseTimer: Float = 15f
    @Volatile var matchWinner: Team? = null
    @Volatile var roundBannerText: String = ""
    @Volatile var roundBannerSub: String = ""
    @Volatile var mvpName: String = ""

    // Bomb state
    @Volatile var bombState: BombState = BombState.CARRIED
    var bombPos: Vec3 = Vec3()
    var bombSite: String = ""
    var bombFuseTimer: Float = 40f
    private var bombBeepTimer: Float = 1.0f
    private var bombActionTimer: Float = 0f
    private var bombActionActorId: Int = -1

    // Local player input state (updated from Compose touch controls)
    @Volatile var moveInputX: Float = 0f // -1 left .. +1 right
    @Volatile var moveInputY: Float = 0f // +1 forward .. -1 back
    @Volatile var firingInput: Boolean = false
    @Volatile var adsActive: Boolean = false
    @Volatile var bombHoldInput: Boolean = false
    @Volatile var jumpQueued: Boolean = false
    @Volatile var localPlayerTeam: Team = Team.T
    @Volatile var localActorId: Int = 0
    @Volatile var spectateIndex: Int = 0
    @Volatile var onMatchFinished: ((won: Boolean, kills: Int, deaths: Int, headshots: Int, mvps: Int) -> Unit)? = null

    // Dynamic light for renderer (muzzle flash / explosion)
    var dynLightPos = Vec3()
    var dynLightColor = Vec3(1f, 0.72f, 0.35f)
    var dynLightRadius = 0f

    // Visual feedback timers
    private var hitmarkerTimer = 0f
    private var hitmarkerHeadshot = false
    private var damageFlashTimer = 0f
    private var screenShake = 0f
    private var killFeedIdSeq = 1L
    private var pendingMatchCallback = false

    val botNamesCT = listOf("Vanguard", "Sable", "Echo", "Kestrel", "Bram")
    val botNamesT = listOf("Raza", "Nomad", "Viper", "Scorpion", "Drifter")

    private val simLock = Any()

    fun isCompetitiveLan(): Boolean = gameMode == GameMode.LAN_HOST || gameMode == GameMode.LAN_CLIENT

    fun applyPlayerScaleSetting(scale: Float) {
        val clamped = scale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
        synchronized(simLock) {
            localActor()?.modelScale = clamped
        }
    }

    fun startOfflineMatch(playerTeam: Team, botCount: Int, botDiff: BotDifficulty, playerName: String) {
        synchronized(simLock) {
            gameMode = GameMode.OFFLINE
            difficulty = botDiff
            localPlayerTeam = playerTeam
            ctScore = 0
            tScore = 0
            ctLossStreak = 0
            tLossStreak = 0
            roundNumber = 1
            matchWinner = null
            pendingMatchCallback = false
            killFeed.clear()
            thrownGrenades.clear()
            hazards.clear()
            actors.clear()

            // Create local player
            val local = Actor(
                id = 0,
                name = playerName.ifBlank { "Operator" },
                team = playerTeam,
                isLocalPlayer = true,
                money = 800,
                secondaryWeaponId = if (playerTeam == Team.CT) "usps" else "glock18",
                activeWeaponId = if (playerTeam == Team.CT) "usps" else "glock18",
                modelVariantIdx = 0,
                modelScale = settings.playerModelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
            )
            actors.add(local)
            localActorId = 0

            // Balance total bots (0..9) across both teams up to 5v5
            val clampedBots = botCount.coerceIn(0, 9)
            var tCount = if (playerTeam == Team.T) 1 else 0
            var ctCount = if (playerTeam == Team.CT) 1 else 0
            var nextId = 1

            for (b in 0 until clampedBots) {
                val assignTeam = when {
                    tCount < ctCount && tCount < 5 -> Team.T
                    ctCount < tCount && ctCount < 5 -> Team.CT
                    tCount < 5 && ctCount < 5 -> if (playerTeam == Team.T) Team.CT else Team.T
                    tCount < 5 -> Team.T
                    else -> Team.CT
                }
                val variantIdx = if (assignTeam == Team.CT) ctCount % 3 else tCount % 3
                val botName = if (assignTeam == Team.CT) botNamesCT[ctCount % botNamesCT.size] else botNamesT[tCount % botNamesT.size]
                if (assignTeam == Team.CT) ctCount++ else tCount++
                actors.add(
                    Actor(
                        id = nextId++,
                        name = "[BOT] $botName",
                        team = assignTeam,
                        isBot = true,
                        money = 800,
                        secondaryWeaponId = if (assignTeam == Team.CT) "usps" else "glock18",
                        activeWeaponId = if (assignTeam == Team.CT) "usps" else "glock18",
                        modelVariantIdx = variantIdx,
                        modelScale = 1.0f
                    )
                )
            }

            startNewRound(isPistolRound = true)
        }
    }

    fun startLanMatch(
        isHost: Boolean,
        localId: Int,
        localName: String,
        localTeam: Team,
        peers: List<Triple<Int, String, Team>>
    ) {
        synchronized(simLock) {
            gameMode = if (isHost) GameMode.LAN_HOST else GameMode.LAN_CLIENT
            localPlayerTeam = localTeam
            localActorId = localId
            ctScore = 0
            tScore = 0
            roundNumber = 1
            matchWinner = null
            killFeed.clear()
            thrownGrenades.clear()
            hazards.clear()
            actors.clear()

            actors.add(
                Actor(
                    id = localId,
                    name = localName,
                    team = localTeam,
                    isLocalPlayer = true,
                    money = 800,
                    secondaryWeaponId = if (localTeam == Team.CT) "usps" else "glock18",
                    activeWeaponId = if (localTeam == Team.CT) "usps" else "glock18",
                    modelVariantIdx = localId.mod(3),
                    modelScale = settings.playerModelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
                )
            )
            for ((pid, pname, pteam) in peers) {
                if (pid == localId) continue
                actors.add(
                    Actor(
                        id = pid,
                        name = pname,
                        team = pteam,
                        isRemoteHuman = true,
                        money = 800,
                        secondaryWeaponId = if (pteam == Team.CT) "usps" else "glock18",
                        activeWeaponId = if (pteam == Team.CT) "usps" else "glock18",
                        modelVariantIdx = pid.mod(3),
                        modelScale = 1.0f
                    )
                )
            }
            startNewRound(isPistolRound = true)
        }
    }

    private fun startNewRound(isPistolRound: Boolean = false) {
        phase = RoundPhase.BUY
        phaseTimer = 15f
        bombState = BombState.CARRIED
        bombSite = ""
        bombFuseTimer = 40f
        bombBeepTimer = 1f
        bombActionTimer = 0f
        bombActionActorId = -1
        roundBannerText = "ROUND $roundNumber"
        roundBannerSub = if (isPistolRound) "PISTOL ROUND — BUY PHASE" else "BUY PHASE"
        thrownGrenades.clear()
        hazards.clear()
        adsActive = false

        var ctIdx = 0
        var tIdx = 0
        var bombGiven = false

        for (a in actors) {
            val sp = if (a.team == Team.CT) {
                map.ctSpawns[ctIdx++ % map.ctSpawns.size]
            } else {
                map.tSpawns[tIdx++ % map.tSpawns.size]
            }
            a.pos.set(sp.x, sp.y, sp.z)
            a.lastPos.set(sp.x, sp.y, sp.z)
            a.vel.set(0f, 0f, 0f)
            a.yaw = if (a.team == Team.CT) 180f else 0f // CT faces south (+Z), T faces north (-Z)
            a.pitch = 0f
            a.hp = 100
            a.alive = true
            a.crouched = false
            a.onGround = true
            a.reloadTimer = 0f
            a.fireCooldown = 0f
            a.flashBlindTimer = 0f
            a.roundDamage = 0
            a.roundKills = 0
            a.recoilOffset = 0f
            a.recoilYawOffset = 0f
            a.hasBomb = false
            a.isPlanting = false
            a.isDefusing = false
            a.deathTimer = 0f
            a.animState = CharacterAnimState.IDLE
            a.prevAnimState = null
            a.animTime = 0f
            a.prevAnimTime = 0f
            a.animBlend = 1f
            a.remoteTargetPos = null
            a.remoteTargetYaw = null
            if (a.isLocalPlayer) {
                a.modelScale = settings.playerModelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
            }

            if (isPistolRound) {
                a.money = 800
                a.armor = 0
                a.hasHelmet = false
                a.hasKit = false
                a.primaryWeaponId = null
                a.secondaryWeaponId = if (a.team == Team.CT) "usps" else "glock18"
                a.grenades.clear()
            }
            // Refill weapon mags for living survivors
            a.activeWeaponId = a.primaryWeaponId ?: a.secondaryWeaponId
            val prim = a.primaryWeaponId?.let { WeaponCatalog.get(it) }
            if (prim != null) {
                a.magAmmo[prim.id] = prim.magSize
                a.reserveAmmo[prim.id] = prim.reserveAmmo
            }
            val sec = WeaponCatalog.get(a.secondaryWeaponId)
            a.magAmmo[sec.id] = sec.magSize
            a.reserveAmmo[sec.id] = sec.reserveAmmo

            // Give C4 to first Terrorist
            if (a.team == Team.T && !bombGiven) {
                a.hasBomb = true
                bombGiven = true
            }

            // Reset bot plans
            a.botGoalSite = if (Random.nextBoolean()) "A" else "B"
            a.botTargetId = -1
            a.botPath = emptyList()
            a.botPathIndex = 0

            if (a.isBot) {
                performBotBuy(a, isPistolRound)
            }
        }

        // Fallback if local player is T and bomb wasn't set
        if (!bombGiven) {
            actors.firstOrNull { it.team == Team.T }?.hasBomb = true
        }
    }

    private fun performBotBuy(bot: Actor, isPistolRound: Boolean) {
        if (isPistolRound) {
            if (bot.money >= 650 && Random.nextFloat() < 0.55f) {
                bot.money -= 650
                bot.armor = 100
            }
            return
        }
        // Armor + Helmet
        if (bot.money >= 1000 && (!bot.hasHelmet || bot.armor < 80)) {
            bot.money -= 1000
            bot.armor = 100
            bot.hasHelmet = true
        }
        // CT Defuse kit
        if (bot.team == Team.CT && !bot.hasKit && bot.money >= 400 && Random.nextFloat() < 0.5f) {
            bot.money -= 400
            bot.hasKit = true
        }
        // Primary weapon buy
        if (bot.primaryWeaponId == null) {
            val pickId = when {
                bot.money >= 4750 && Random.nextFloat() < 0.18f -> "awp"
                bot.team == Team.T && bot.money >= 2700 -> "ak47"
                bot.team == Team.CT && bot.money >= 2900 -> if (Random.nextBoolean()) "m4a1s" else "m4a4"
                bot.team == Team.T && bot.money >= 1800 -> "galil"
                bot.team == Team.CT && bot.money >= 2050 -> "famas"
                bot.money >= 1200 -> if (bot.team == Team.CT) "mp9" else "mac10"
                else -> null
            }
            if (pickId != null) {
                val w = WeaponCatalog.get(pickId)
                if (bot.money >= w.price) {
                    bot.money -= w.price
                    bot.primaryWeaponId = w.id
                    bot.activeWeaponId = w.id
                    bot.magAmmo[w.id] = w.magSize
                    bot.reserveAmmo[w.id] = w.reserveAmmo
                }
            }
        }
        // Utility
        if (bot.grenades.size < 2 && bot.money >= 300 && Random.nextFloat() < 0.4f) {
            val util = if (Random.nextBoolean()) "smoke" else "hegrenade"
            bot.money -= 300
            bot.grenades.add(util)
        }
    }

    fun buyWeaponForLocal(weaponId: String): Boolean {
        synchronized(simLock) {
            val local = localActor() ?: return false
            if (!local.alive || phase != RoundPhase.BUY) return false
            val def = WeaponCatalog.get(weaponId)
            if (def.teamRestriction != null && def.teamRestriction != local.team) return false
            if (local.money < def.price) return false

            when (def.category) {
                WeaponCategory.GRENADE -> {
                    if (local.grenades.size >= 4) return false
                    local.money -= def.price
                    local.grenades.add(def.id)
                }
                WeaponCategory.PISTOL -> {
                    local.money -= def.price
                    local.secondaryWeaponId = def.id
                    local.magAmmo[def.id] = def.magSize
                    local.reserveAmmo[def.id] = def.reserveAmmo
                    local.activeWeaponId = def.id
                    local.switchAnimTimer = 0.25f
                }
                else -> {
                    local.money -= def.price
                    local.primaryWeaponId = def.id
                    local.magAmmo[def.id] = def.magSize
                    local.reserveAmmo[def.id] = def.reserveAmmo
                    local.activeWeaponId = def.id
                    local.switchAnimTimer = 0.30f
                    local.drawAnimTimer = when (def.id) {
                        "ak47" -> 0.92f
                        "m4a4" -> 0.96f
                        "awp" -> 1.15f
                        else -> 0.45f
                    }
                    playWeaponDrawSound(def.id)
                }
            }
            audio.playEvent("buy", 0f, 0f)
            return true
        }
    }

    fun buyGearForLocal(item: String): Boolean {
        synchronized(simLock) {
            val local = localActor() ?: return false
            if (!local.alive || phase != RoundPhase.BUY) return false
            when (item) {
                "kevlar" -> {
                    if (local.armor >= 100 || local.money < 650) return false
                    local.money -= 650; local.armor = 100
                }
                "kevlar_helmet" -> {
                    val cost = if (local.armor >= 100 && !local.hasHelmet) 350 else 1000
                    if (local.armor >= 100 && local.hasHelmet) return false
                    if (local.money < cost) return false
                    local.money -= cost; local.armor = 100; local.hasHelmet = true
                }
                "defuse_kit" -> {
                    if (local.team != Team.CT || local.hasKit || local.money < 400) return false
                    local.money -= 400; local.hasKit = true
                }
                else -> return false
            }
            audio.playEvent("buy", 0f, 0f)
            return true
        }
    }

    fun localActor(): Actor? = actors.find { it.id == localActorId }

    fun activeCameraActor(): Actor? {
        val local = localActor() ?: return null
        if (local.alive) return local
        val living = actors.filter { it.alive }
        if (living.isEmpty()) return local
        return living[spectateIndex.mod(living.size)]
    }

    fun cycleSpectate() {
        val living = actors.filter { it.alive }
        if (living.isNotEmpty()) spectateIndex = (spectateIndex + 1) % living.size
    }

    fun addLookDelta(dYawDeg: Float, dPitchDeg: Float) {
        val local = localActor() ?: return
        if (!local.alive) return
        val scopeScale = if (adsActive && local.activeWeapon().category == WeaponCategory.SNIPER) 0.42f else if (adsActive) 0.7f else 1f
        local.yaw = normalizeAngleDeg(local.yaw + dYawDeg * scopeScale)
        local.pitch = clamp(local.pitch + dPitchDeg * scopeScale, -82f, 82f)
    }

    fun toggleCrouch() {
        val local = localActor() ?: return
        if (local.alive) local.crouched = !local.crouched
    }

    fun toggleAds() {
        val local = localActor() ?: return
        if (!local.alive) return
        val w = local.activeWeapon()
        if (w.isKnife || w.isGrenade || w.isBomb) {
            adsActive = false
        } else {
            adsActive = !adsActive
        }
    }

    fun switchWeaponSlot(slot: Int) {
        synchronized(simLock) {
            val local = localActor() ?: return
            if (!local.alive) return
            val targetId = when (slot) {
                0 -> local.primaryWeaponId ?: return
                1 -> local.secondaryWeaponId
                2 -> "knife"
                3 -> local.grenades.firstOrNull() ?: return
                4 -> if (local.hasBomb) "c4" else return
                else -> return
            }
            if (local.activeWeaponId != targetId) {
                local.activeWeaponId = targetId
                local.reloadTimer = 0f
                local.inspectTimer = 0f
                local.shootAnimTimer = 0f
                local.awpBoltTimer = 0f
                local.switchAnimTimer = 0.30f
                local.drawAnimTimer = when (targetId) {
                    "ak47" -> 0.92f
                    "m4a4" -> 0.96f
                    "awp" -> 1.15f
                    else -> 0.45f
                }
                adsActive = false
                playWeaponDrawSound(targetId)
            } else if (slot == 3 && local.grenades.size > 1) {
                val idx = local.grenades.indexOf(targetId)
                local.activeWeaponId = local.grenades[(idx + 1) % local.grenades.size]
                local.switchAnimTimer = 0.25f
                local.drawAnimTimer = 0.42f
            }
        }
    }

    private fun playWeaponDrawSound(weaponId: String) {
        when (weaponId) {
            "ak47" -> audio.playEvent("draw_ak", 0f, 0f, 0.85f)
            "m4a4" -> audio.playEvent("draw_m4", 0f, 0f, 0.85f)
            "awp" -> audio.playEvent("draw_awp", 0f, 0f, 0.9f)
        }
    }

    fun triggerReload() {
        synchronized(simLock) {
            val local = localActor() ?: return
            startReload(local)
        }
    }

    fun triggerInspect() {
        val local = localActor() ?: return
        if (local.alive && local.reloadTimer <= 0f) {
            local.inspectTimer = when (local.activeWeaponId) {
                "ak47" -> 4.2f
                "m4a4" -> 4.4f
                "awp" -> 4.6f
                else -> 2.6f
            }
            audio.playEvent("inspect", 0f, 0f, 0.7f)
        }
    }

    private fun startReload(a: Actor) {
        if (!a.alive || a.reloadTimer > 0f) return
        val w = a.activeWeapon()
        if (w.isKnife || w.isGrenade || w.isBomb) return
        val cur = a.currentMag()
        val res = a.currentReserve()
        if (cur >= w.magSize || res <= 0) return
        a.reloadTimer = w.reloadTimeSec
        a.inspectTimer = 0f
        a.awpBoltTimer = 0f
        adsActive = false
        if (a.isLocalPlayer) {
            val reloadKey = when (w.id) {
                "ak47" -> "reload_ak"
                "m4a4" -> "reload_m4"
                "awp" -> "reload_awp"
                else -> "reload"
            }
            audio.playEvent(reloadKey, 0f, 0f)
        }
    }

    fun step(rawDt: Float) {
        if (gameMode == GameMode.MENU) return
        val dt = rawDt.coerceIn(0f, 0.05f)

        synchronized(simLock) {
            // Decay feedback timers
            if (hitmarkerTimer > 0f) hitmarkerTimer -= dt
            if (damageFlashTimer > 0f) damageFlashTimer -= dt
            if (dynLightRadius > 0f) dynLightRadius = (dynLightRadius - dt * 42f).coerceAtLeast(0f)
            if (screenShake > 0f) screenShake = (screenShake - dt * 12f).coerceAtLeast(0f)

            // Update killfeed aging
            val kIt = killFeed.iterator()
            while (kIt.hasNext()) {
                val k = kIt.next()
                k.age += dt
                if (k.age > 6.5f) kIt.remove()
            }

            // Round phase timer & logic
            phaseTimer -= dt
            when (phase) {
                RoundPhase.BUY -> {
                    if (phaseTimer <= 0f) {
                        phase = RoundPhase.LIVE
                        phaseTimer = 115f
                        roundBannerText = ""
                        roundBannerSub = ""
                    }
                }
                RoundPhase.LIVE -> {
                    checkRoundEndConditions()
                    if (phaseTimer <= 0f && phase == RoundPhase.LIVE) {
                        endRound(Team.CT, "TIME EXPIRED", "Counter-Terrorists held the sites")
                    }
                }
                RoundPhase.BOMB_PLANTED -> {
                    bombFuseTimer -= dt
                    bombBeepTimer -= dt
                    val beepInterval = (bombFuseTimer / 40f).coerceIn(0.11f, 0.95f)
                    if (bombBeepTimer <= 0f) {
                        bombBeepTimer = beepInterval
                        val cam = activeCameraActor()?.pos ?: bombPos
                        val d = cam.distTo(bombPos)
                        audio.playEvent("bomb_beep", d, stereoPan(bombPos), 0.95f)
                        dynLightPos.set(bombPos.x, bombPos.y + 0.4f, bombPos.z)
                        dynLightColor.set(1f, 0.14f, 0.14f)
                        dynLightRadius = 5.5f
                    }
                    if (bombFuseTimer <= 0f) {
                        detonateBomb()
                    }
                }
                RoundPhase.ROUND_END -> {
                    if (phaseTimer <= 0f) {
                        if (ctScore >= settings.roundsToWin || tScore >= settings.roundsToWin) {
                            phase = RoundPhase.MATCH_END
                            matchWinner = if (ctScore >= settings.roundsToWin) Team.CT else Team.T
                            roundBannerText = if (matchWinner == localPlayerTeam) "VICTORY" else "DEFEAT"
                            roundBannerSub = "${matchWinner!!.label} win $ctScore — $tScore"
                            if (!pendingMatchCallback) {
                                pendingMatchCallback = true
                                val l = localActor()
                                onMatchFinished?.invoke(
                                    matchWinner == localPlayerTeam,
                                    l?.kills ?: 0,
                                    l?.deaths ?: 0,
                                    l?.headshots ?: 0,
                                    l?.mvps ?: 0
                                )
                            }
                        } else {
                            roundNumber++
                            startNewRound(isPistolRound = false)
                        }
                    }
                }
                RoundPhase.MATCH_END -> {}
            }

            // Update all actors
            val compLan = isCompetitiveLan()
            for (a in actors) {
                updateActorTimers(a, dt)
                if (!a.alive) {
                    a.isPlanting = false
                    a.isDefusing = false
                    a.vel.set(0f, 0f, 0f)
                    a.deathTimer += dt
                    updateActorAnimation(a, dt)
                    continue
                }
                if (a.isLocalPlayer) {
                    a.modelScale = settings.playerModelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
                    updateLocalPlayer(a, dt, compLan)
                } else if (a.isBot && gameMode != GameMode.LAN_CLIENT) {
                    updateBotAI(a, dt, compLan)
                } else if (a.isRemoteHuman) {
                    updateRemoteInterpolation(a, dt)
                }
            }

            // Soft actor-to-actor collision separation (prevents players/bots overlapping!)
            resolveActorSeparation(compLan)

            // Update skeletal animation state machines cleanly after final positions/velocities
            for (a in actors) {
                if (a.alive) updateActorAnimation(a, dt)
            }

            // Update thrown grenades & hazards
            updateGrenades(dt)
            updateHazards(dt)

            // Update particles
            particles.update(dt)
        }
    }

    private fun updateActorTimers(a: Actor, dt: Float) {
        if (a.fireCooldown > 0f) a.fireCooldown -= dt
        if (a.switchAnimTimer > 0f) a.switchAnimTimer -= dt
        if (a.drawAnimTimer > 0f) a.drawAnimTimer -= dt
        if (a.shootAnimTimer > 0f) a.shootAnimTimer -= dt
        if (a.awpBoltTimer > 0f) {
            a.awpBoltTimer -= dt
            if (a.awpBoltTimer <= 0f && a.alive && a.activeWeaponId == "awp" && a.isLocalPlayer) {
                audio.playEvent("awp_bolt", 0f, 0f, 0.92f)
            }
        }
        if (a.inspectTimer > 0f) a.inspectTimer -= dt
        if (a.muzzleFlashTimer > 0f) a.muzzleFlashTimer -= dt
        if (a.flashBlindTimer > 0f) a.flashBlindTimer -= dt
        if (a.attackSwingTimer > 0f) a.attackSwingTimer -= dt

        a.recoilOffset = lerp(a.recoilOffset, 0f, (dt * 7.5f).coerceAtMost(1f))
        a.recoilYawOffset = lerp(a.recoilYawOffset, 0f, (dt * 7.5f).coerceAtMost(1f))

        if (a.reloadTimer > 0f) {
            a.reloadTimer -= dt
            if (a.reloadTimer <= 0f) {
                val w = a.activeWeapon()
                val cur = a.currentMag()
                val res = a.currentReserve()
                val need = w.magSize - cur
                val take = need.coerceAtMost(res)
                a.magAmmo[w.id] = cur + take
                a.reserveAmmo[w.id] = res - take
            }
        }
    }

    private fun updateRemoteInterpolation(a: Actor, dt: Float) {
        val tgt = a.remoteTargetPos
        if (tgt != null) {
            val d = a.pos.distTo(tgt)
            if (d > 6.5f) {
                a.pos.set(tgt.x, tgt.y, tgt.z)
                a.vel.set(0f, 0f, 0f)
            } else {
                val blend = (dt * 12f).coerceAtMost(1f)
                val prevX = a.pos.x; val prevZ = a.pos.z
                a.pos.x = lerp(a.pos.x, tgt.x, blend)
                a.pos.y = lerp(a.pos.y, tgt.y, blend)
                a.pos.z = lerp(a.pos.z, tgt.z, blend)
                if (dt > 0.0001f) {
                    a.vel.x = (a.pos.x - prevX) / dt
                    a.vel.z = (a.pos.z - prevZ) / dt
                }
            }
        }
        val tyaw = a.remoteTargetYaw
        if (tyaw != null) {
            a.yaw = normalizeAngleDeg(a.yaw + normalizeAngleDeg(tyaw - a.yaw) * (dt * 14f).coerceAtMost(1f))
        }
    }

    private fun resolveActorSeparation(compLan: Boolean) {
        val n = actors.size
        for (i in 0 until n) {
            val a = actors[i]
            if (!a.alive) continue
            val rA = a.capsuleRadius(compLan)
            for (j in i + 1 until n) {
                val b = actors[j]
                if (!b.alive) continue
                if (kotlin.math.abs(a.pos.y - b.pos.y) > 1.5f) continue
                val minDist = (rA + b.capsuleRadius(compLan)) * 0.92f
                val dx = b.pos.x - a.pos.x
                val dz = b.pos.z - a.pos.z
                val dSq = dx * dx + dz * dz
                if (dSq < minDist * minDist) {
                    val d = sqrt(dSq)
                    val nx: Float; val nz: Float
                    if (d > 0.001f) { nx = dx / d; nz = dz / d } else { nx = 1f; nz = 0f }
                    val push = (minDist - d) * 0.5f
                    // Push movable actors cleanly and keep inside map geometry
                    if (!a.isRemoteHuman) { a.pos.x -= nx * push; a.pos.z -= nz * push }
                    if (!b.isRemoteHuman) { b.pos.x += nx * push; b.pos.z += nz * push }
                }
            }
        }
    }

    private fun updateActorAnimation(a: Actor, dt: Float) {
        val desired = when {
            !a.alive -> CharacterAnimState.DEATH
            a.isPlanting -> CharacterAnimState.PLANT
            a.isDefusing -> CharacterAnimState.DEFUSE
            !a.onGround -> CharacterAnimState.JUMP
            a.attackSwingTimer > 0f && a.activeWeapon().isKnife -> CharacterAnimState.KNIFE
            a.reloadTimer > 0f -> CharacterAnimState.RELOAD
            a.muzzleFlashTimer > 0f -> CharacterAnimState.SHOOT
            a.crouched -> CharacterAnimState.CROUCH
            a.vel.lengthXZ() > 4.2f -> CharacterAnimState.RUN
            a.vel.lengthXZ() > 0.35f -> CharacterAnimState.WALK
            else -> CharacterAnimState.IDLE
        }
        // Keep remote human's explicit anim state when alive and stationary/performing actions
        if (!a.isRemoteHuman || !a.alive) {
            a.transitionAnimState(desired)
        } else if (desired == CharacterAnimState.SHOOT || desired == CharacterAnimState.RELOAD ||
            desired == CharacterAnimState.KNIFE || desired == CharacterAnimState.PLANT ||
            desired == CharacterAnimState.DEFUSE || desired == CharacterAnimState.JUMP
        ) {
            a.transitionAnimState(desired)
        }

        val speedScale = when (a.animState) {
            CharacterAnimState.WALK -> (a.vel.lengthXZ() / 3.2f).coerceIn(0.75f, 1.45f)
            CharacterAnimState.RUN -> (a.vel.lengthXZ() / 5.8f).coerceIn(0.8f, 1.35f)
            else -> 1.0f
        }
        a.animTime += dt * speedScale
        a.prevAnimTime += dt
        if (a.animBlend < 1f) {
            a.animBlend = (a.animBlend + dt / a.animState.blendSec.coerceAtLeast(0.05f)).coerceAtMost(1f)
        }
    }

    private fun updateLocalPlayer(p: Actor, dt: Float, compLan: Boolean) {
        val weapon = p.activeWeapon()
        val speedBase = when {
            phase == RoundPhase.BUY -> 3.6f
            p.crouched -> 3.1f
            else -> 6.4f
        } * weapon.moveSpeedMult

        val radYaw = p.yaw * (PI.toFloat() / 180f)
        val fwdX = sin(radYaw)
        val fwdZ = -cos(radYaw)
        val rightX = cos(radYaw)
        val rightZ = sin(radYaw)

        val mx = moveInputX
        val my = moveInputY
        val mag = sqrt(mx * mx + my * my).coerceAtMost(1f)
        val normX = if (mag > 0.01f) mx / mag else 0f
        val normY = if (mag > 0.01f) my / mag else 0f

        val wishX = (fwdX * normY + rightX * normX) * speedBase * mag
        val wishZ = (fwdZ * normY + rightZ * normX) * speedBase * mag

        p.vel.x = lerp(p.vel.x, wishX, (dt * 14f).coerceAtMost(1f))
        p.vel.z = lerp(p.vel.z, wishZ, (dt * 14f).coerceAtMost(1f))

        if (jumpQueued && p.onGround) {
            p.vel.y = 6.3f
            p.onGround = false
        }
        jumpQueued = false

        p.vel.y -= 17.5f * dt
        p.pos.x += p.vel.x * dt
        p.pos.z += p.vel.z * dt
        p.pos.y += p.vel.y * dt

        val groundY = map.resolveMovement(p.pos, p.capsuleRadius(compLan), p.capsuleHeight(compLan))
        if (p.pos.y <= groundY) {
            p.pos.y = groundY
            p.vel.y = 0f
            p.onGround = true
        } else {
            p.onGround = false
        }

        // Walk bob & footsteps
        val speed = p.vel.lengthXZ()
        if (speed > 1.2f && p.onGround) {
            p.walkBobPhase += dt * speed * 1.75f
            p.footstepTimer -= dt
            if (p.footstepTimer <= 0f) {
                p.footstepTimer = if (p.crouched) 0.56f else 0.34f
                audio.playEvent("footstep", 0f, 0f, if (p.crouched) 0.25f else 0.48f)
            }
        }

        // Bomb planting / defusing interaction
        p.isPlanting = false
        p.isDefusing = false
        if (bombHoldInput && (phase == RoundPhase.LIVE || phase == RoundPhase.BOMB_PLANTED)) {
            if (p.team == Team.T && p.hasBomb && bombState == BombState.CARRIED && map.isInBombZone(p.pos) != null) {
                p.isPlanting = true
                bombActionActorId = p.id
                bombActionTimer += dt
                if (bombActionTimer >= 3.2f) {
                    p.isPlanting = false
                    plantBomb(p, map.isInBombZone(p.pos) ?: "A")
                }
            } else if (p.team == Team.CT && bombState == BombState.PLANTED && p.pos.distTo(bombPos) <= 3.0f) {
                p.isDefusing = true
                bombActionActorId = p.id
                bombActionTimer += dt
                val needed = if (p.hasKit) 5.0f else 10.0f
                if (bombActionTimer >= needed) {
                    p.isDefusing = false
                    defuseBomb(p)
                }
            } else {
                resetBombAction(p.id)
            }
        } else {
            resetBombAction(p.id)
        }

        // Firing or auto-fire
        val autoTarget = settings.autoFire && hasEnemyUnderCrosshair(p, compLan)
        if ((firingInput || autoTarget) && phase != RoundPhase.BUY && phase != RoundPhase.ROUND_END && phase != RoundPhase.MATCH_END) {
            tryFireWeapon(p)
        }
    }

    private fun hasEnemyUnderCrosshair(p: Actor, compLan: Boolean = isCompetitiveLan()): Boolean {
        val eye = p.eyePos(compLan)
        val dir = lookDir(p.yaw, p.pitch)
        val wDist = map.raycastWorld(eye.x, eye.y, eye.z, dir.x, dir.y, dir.z, 90f)
        for (e in actors) {
            if (!e.alive || e.team == p.team) continue
            val t = raySphereHit(eye, dir, e.headCenter(compLan), 0.55f * e.effectiveScale(compLan))
            if (t >= 0f && t < wDist) return true
        }
        return false
    }

    private fun resetBombAction(actorId: Int) {
        if (bombActionActorId == actorId) {
            bombActionActorId = -1
            bombActionTimer = 0f
        }
    }

    private fun plantBomb(p: Actor, site: String) {
        bombState = BombState.PLANTED
        bombSite = site
        bombPos.set(p.pos.x, p.pos.y, p.pos.z)
        bombFuseTimer = 40f
        bombBeepTimer = 0.9f
        p.hasBomb = false
        if (p.activeWeaponId == "c4") p.activeWeaponId = p.primaryWeaponId ?: p.secondaryWeaponId
        p.money = (p.money + 300).coerceAtMost(16000)
        phase = RoundPhase.BOMB_PLANTED
        phaseTimer = 40f
        roundBannerText = "BOMB PLANTED AT $site"
        roundBannerSub = "40 SECONDS TO DETONATION"
        bombActionTimer = 0f
        bombActionActorId = -1
        audio.playEvent("bomb_plant", p.pos.distTo(activeCameraActor()?.pos ?: p.pos), 0f)
    }

    private fun defuseBomb(p: Actor) {
        bombState = BombState.DEFUSED
        p.money = (p.money + 300).coerceAtMost(16000)
        p.mvps++
        audio.playEvent("bomb_defuse", 0f, 0f)
        endRound(Team.CT, "BOMB DEFUSED", "${p.name} saved the round!")
    }

    private fun detonateBomb() {
        bombState = BombState.DETONATED
        particles.burstExplosion(bombPos)
        audio.playEvent("explosion", 0f, 0f, 1.0f)
        dynLightPos.set(bombPos.x, bombPos.y + 1.5f, bombPos.z)
        dynLightColor.set(1f, 0.5f, 0.1f)
        dynLightRadius = 35f
        for (a in actors) {
            if (!a.alive) continue
            val d = a.pos.distTo(bombPos)
            if (d < 22f) {
                val dmg = ((1f - d / 22f) * 140f).toInt()
                a.hp -= dmg
                if (a.hp <= 0) {
                    a.hp = 0; a.alive = false; a.deaths++
                    a.isPlanting = false; a.isDefusing = false
                    a.deathTimer = 0f; a.transitionAnimState(CharacterAnimState.DEATH)
                }
            }
        }
        endRound(Team.T, "TARGET DESTROYED", "Bomb detonated on Site $bombSite")
    }

    private fun tryFireWeapon(a: Actor) {
        if (a.fireCooldown > 0f || a.reloadTimer > 0f || a.switchAnimTimer > 0.05f) return
        val w = a.activeWeapon()

        if (w.isBomb) return

        // Throw grenade
        if (w.isGrenade) {
            throwGrenade(a, w)
            return
        }

        // Knife slash
        if (w.isKnife) {
            a.fireCooldown = w.fireIntervalSec
            a.attackSwingTimer = 0.28f
            val camPos = activeCameraActor()?.pos ?: a.pos
            audio.playWeaponShot(w.sound, a.pos.distTo(camPos), stereoPan(a.pos))
            performMeleeHit(a, w)
            return
        }

        val mag = a.currentMag()
        if (mag <= 0) {
            startReload(a)
            return
        }

        a.magAmmo[w.id] = mag - 1
        a.fireCooldown = w.fireIntervalSec
        a.muzzleFlashTimer = 0.07f
        a.shootAnimTimer = when (w.id) {
            "ak47" -> 0.55f
            "m4a4" -> 0.32f
            "awp" -> 1.48f
            else -> 0.25f
        }
        if (w.id == "awp" && a.isLocalPlayer) {
            a.awpBoltTimer = 0.26f
        }
        a.inspectTimer = 0f

        val eye = a.eyePos()
        val dirBase = lookDir(a.yaw + a.recoilYawOffset, a.pitch + a.recoilOffset)

        // Dynamic muzzle flash light & audio
        val muzzlePos = eye.add(dirBase.scale(0.85f))
        if (a.isLocalPlayer || a.pos.distTo(activeCameraActor()?.pos ?: a.pos) < 35f) {
            dynLightPos.set(muzzlePos.x, muzzlePos.y, muzzlePos.z)
            dynLightColor.set(1f, 0.78f, 0.35f)
            dynLightRadius = 8.5f
        }
        val camPos = activeCameraActor()?.pos ?: a.pos
        audio.playWeaponShot(w.sound, a.pos.distTo(camPos), if (a.isLocalPlayer) 0f else stereoPan(a.pos))

        // Recoil kick
        a.recoilOffset = clamp(a.recoilOffset + w.recoilPitch * (if (adsActive && a.isLocalPlayer) 0.72f else 1f), 0f, 11f)
        a.recoilYawOffset = clamp(a.recoilYawOffset + (Random.nextFloat() - 0.5f) * w.recoilYaw * 1.4f, -4.5f, 4.5f)
        if (a.isLocalPlayer) screenShake = (screenShake + 0.12f * w.recoilPitch).coerceAtMost(0.9f)

        val moveSpeed = a.vel.lengthXZ()
        val spreadDeg = w.spreadBase * (if (adsActive && a.isLocalPlayer) 0.42f else 1f) +
            (moveSpeed / 6.5f) * w.spreadMove +
            (if (a.isBot) difficulty.aimErrorDeg else 0f)

        repeat(w.pellets) {
            val rx = (Random.nextFloat() - 0.5f) * spreadDeg * 2f
            val ry = (Random.nextFloat() - 0.5f) * spreadDeg * 2f
            val shotDir = lookDir(a.yaw + a.recoilYawOffset + rx, a.pitch + a.recoilOffset + ry)
            fireHitscanRay(a, w, eye, shotDir, muzzlePos)
        }

        // Unscope bolt snipers after shot feel
        if (a.isLocalPlayer && (w.id == "awp" || w.id == "ssg08")) {
            adsActive = false
        }
    }

    private fun performMeleeHit(attacker: Actor, w: WeaponDef) {
        val eye = attacker.eyePos()
        val dir = lookDir(attacker.yaw, attacker.pitch)
        for (target in actors) {
            if (!target.alive || target.team == attacker.team) continue
            val dist = eye.distTo(target.pos.add(Vec3(0f, 1.0f, 0f)))
            if (dist <= w.rangeMeters) {
                val toT = target.headCenter().sub(eye).normalized()
                if (toT.dot(dir) > 0.65f) {
                    applyDamage(attacker, target, w, w.damage, false, target.headCenter())
                    return
                }
            }
        }
    }

    private fun fireHitscanRay(attacker: Actor, w: WeaponDef, eye: Vec3, dir: Vec3, muzzlePos: Vec3) {
        val worldDist = map.raycastWorld(eye.x, eye.y, eye.z, dir.x, dir.y, dir.z, w.rangeMeters)
        var bestT = worldDist
        var hitActor: Actor? = null
        var isHeadshot = false

        val compLan = isCompetitiveLan()
        for (target in actors) {
            if (!target.alive || target.id == attacker.id || target.team == attacker.team) continue
            // Head sphere hitbox (standardized 1.0x in competitive LAN for fairness!)
            val headT = raySphereHit(eye, dir, target.headCenter(compLan), target.headHitboxRadius(compLan))
            if (headT in 0f..bestT) {
                bestT = headT
                hitActor = target
                isHeadshot = true
                continue
            }
            // Body capsule approximation (chest + lower torso spheres)
            val bodyT = raySphereHit(eye, dir, target.chestCenter(compLan), target.bodyHitboxRadius(compLan))
            if (bodyT in 0f..bestT) {
                bestT = bodyT
                hitActor = target
                isHeadshot = false
            }
        }

        val endPos = eye.add(dir.scale(bestT))
        particles.addTracer(muzzlePos, endPos)

        if (hitActor != null) {
            particles.burstImpact(endPos, isBlood = true)
            val falloff = (1f - (bestT / (w.rangeMeters * 1.6f))).coerceIn(0.45f, 1.0f)
            var rawDmg = w.damage * falloff
            if (isHeadshot) rawDmg *= w.headshotMult
            val armored = hitActor.armor > 0 && (!isHeadshot || hitActor.hasHelmet)
            val finalDmg = if (armored) {
                val penetrated = rawDmg * w.armorPen
                hitActor.armor = (hitActor.armor - ((rawDmg - penetrated) * 0.55f).toInt()).coerceAtLeast(0)
                penetrated.toInt()
            } else {
                rawDmg.toInt()
            }
            applyDamage(attacker, hitActor, w, finalDmg.coerceAtLeast(1), isHeadshot, endPos)
        } else if (worldDist < w.rangeMeters - 0.1f) {
            particles.burstImpact(endPos, isBlood = false)
        }
    }

    private fun applyDamage(attacker: Actor, victim: Actor, w: WeaponDef, dmg: Int, isHeadshot: Boolean, hitPos: Vec3) {
        if (!victim.alive) return
        victim.hp -= dmg
        attacker.roundDamage += dmg

        if (attacker.isLocalPlayer) {
            hitmarkerTimer = 0.22f
            hitmarkerHeadshot = isHeadshot
            audio.playEvent(if (isHeadshot) "headshot" else "hitmarker", 0f, 0f)
        }
        if (victim.isLocalPlayer) {
            damageFlashTimer = 0.35f
            screenShake = (screenShake + 0.45f).coerceAtMost(1f)
        }

        if (victim.hp <= 0) {
            victim.hp = 0
            victim.alive = false
            victim.deaths++
            victim.isPlanting = false
            victim.isDefusing = false
            victim.deathTimer = 0f
            victim.transitionAnimState(CharacterAnimState.DEATH)
            attacker.kills++
            attacker.roundKills++
            if (isHeadshot) attacker.headshots++
            attacker.money = (attacker.money + w.killReward).coerceAtMost(16000)

            // Drop bomb if carrier dies
            if (victim.hasBomb && bombState == BombState.CARRIED) {
                victim.hasBomb = false
                bombState = BombState.DROPPED
                bombPos.set(victim.pos.x, victim.pos.y, victim.pos.z)
            }

            killFeed.add(
                0,
                KillFeedEntry(
                    id = killFeedIdSeq++,
                    killerName = attacker.name,
                    killerTeam = attacker.team,
                    victimName = victim.name,
                    victimTeam = victim.team,
                    weaponName = w.name,
                    headshot = isHeadshot
                )
            )
            if (killFeed.size > 5) killFeed.removeAt(killFeed.lastIndex)
            checkRoundEndConditions()
        }
    }

    private fun throwGrenade(a: Actor, w: WeaponDef) {
        a.grenades.remove(w.id)
        a.activeWeaponId = a.primaryWeaponId ?: a.secondaryWeaponId
        a.switchAnimTimer = 0.3f
        val dir = lookDir(a.yaw, a.pitch + 8f)
        val start = a.eyePos().add(dir.scale(0.6f))
        thrownGrenades.add(
            ThrownGrenade(
                id = w.id,
                ownerId = a.id,
                team = a.team,
                pos = start,
                vel = dir.scale(19.5f).add(Vec3(0f, 3.8f, 0f)),
                fuse = if (w.id == "flashbang") 1.55f else 1.85f
            )
        )
        audio.playWeaponShot(w.sound, 0f, 0f)
    }

    private fun updateGrenades(dt: Float) {
        val it = thrownGrenades.iterator()
        while (it.hasNext()) {
            val g = it.next()
            g.fuse -= dt
            g.vel.y -= 16f * dt
            val next = g.pos.add(g.vel.scale(dt))
            val ground = map.resolveMovement(next, 0.16f, 0.2f)
            if (next.y <= ground + 0.15f) {
                next.y = ground + 0.15f
                g.vel.y = -g.vel.y * 0.42f
                g.vel.x *= 0.65f
                g.vel.z *= 0.65f
                if (g.id == "molotov" || g.id == "incgrenade") {
                    g.fuse = 0f
                }
            }
            g.pos.set(next.x, next.y, next.z)
            if (g.fuse <= 0f) {
                detonateGrenade(g)
                it.remove()
            }
        }
    }

    private fun detonateGrenade(g: ThrownGrenade) {
        val owner = actors.find { it.id == g.ownerId }
        val camPos = activeCameraActor()?.pos ?: g.pos
        val d = camPos.distTo(g.pos)
        when (g.id) {
            "smoke" -> {
                hazards.add(ActiveHazard("SMOKE", g.pos.copyVec(), 14f, 0f, g.ownerId))
                particles.emitSmokeCloud(g.pos)
                audio.playEvent("grenade_throw", d, stereoPan(g.pos), 0.7f)
            }
            "hegrenade" -> {
                particles.burstExplosion(g.pos)
                audio.playEvent("explosion", d, stereoPan(g.pos), 0.9f)
                dynLightPos.set(g.pos.x, g.pos.y + 0.6f, g.pos.z)
                dynLightColor.set(1f, 0.55f, 0.15f)
                dynLightRadius = 18f
                for (a in actors) {
                    if (!a.alive) continue
                    val dist = a.pos.distTo(g.pos)
                    if (dist < 9.5f && owner != null && a.team != owner.team) {
                        val dmg = ((1f - dist / 9.5f) * 86f).toInt().coerceAtLeast(8)
                        applyDamage(owner, a, WeaponCatalog.get("hegrenade"), dmg, false, a.headCenter())
                    }
                }
            }
            "flashbang" -> {
                audio.playEvent("explosion", d, stereoPan(g.pos), 0.5f)
                dynLightPos.set(g.pos.x, g.pos.y + 0.6f, g.pos.z)
                dynLightColor.set(1f, 1f, 1f)
                dynLightRadius = 22f
                for (a in actors) {
                    if (!a.alive) continue
                    val dist = a.eyePos().distTo(g.pos)
                    if (dist < 22f && map.hasLineOfSight(a.eyePos(), g.pos)) {
                        a.flashBlindTimer = ((1f - dist / 22f) * 3.0f).coerceIn(0.6f, 3.0f)
                    }
                }
            }
            "molotov", "incgrenade" -> {
                hazards.add(ActiveHazard("FIRE", g.pos.copyVec(), 7.5f, 0f, g.ownerId))
                particles.emitFirePatch(g.pos)
                audio.playEvent("explosion", d, stereoPan(g.pos), 0.45f)
            }
            "decoy" -> {
                hazards.add(ActiveHazard("DECOY", g.pos.copyVec(), 9f, 0.4f, g.ownerId))
            }
        }
    }

    private fun updateHazards(dt: Float) {
        val it = hazards.iterator()
        while (it.hasNext()) {
            val h = it.next()
            h.remaining -= dt
            h.tickTimer -= dt
            if (h.tickTimer <= 0f) {
                when (h.type) {
                    "SMOKE" -> {
                        particles.emitSmokeCloud(h.pos)
                        h.tickTimer = 0.65f
                    }
                    "FIRE" -> {
                        particles.emitFirePatch(h.pos)
                        val owner = actors.find { it.id == h.ownerId }
                        if (owner != null) {
                            for (a in actors) {
                                if (!a.alive || a.pos.distXZTo(h.pos) > 3.6f) continue
                                if (a.team != owner.team || a.id == owner.id) {
                                    applyDamage(owner, a, WeaponCatalog.get("molotov"), 7, false, a.pos)
                                }
                            }
                        }
                        h.tickTimer = 0.35f
                    }
                    "DECOY" -> {
                        val cam = activeCameraActor()?.pos ?: h.pos
                        audio.playWeaponShot(WeaponCatalog.get("ak47").sound, h.pos.distTo(cam), stereoPan(h.pos))
                        h.tickTimer = 0.55f + Random.nextFloat() * 0.4f
                    }
                }
            }
            if (h.remaining <= 0f) it.remove()
        }
    }

    // ==================== AI BOTS ====================
    private fun updateBotAI(bot: Actor, dt: Float, compLan: Boolean = isCompetitiveLan()) {
        bot.isPlanting = false
        bot.isDefusing = false
        if (phase == RoundPhase.BUY || phase == RoundPhase.ROUND_END || phase == RoundPhase.MATCH_END) {
            bot.vel.x *= 0.8f; bot.vel.z *= 0.8f
            return
        }
        if (bot.flashBlindTimer > 0.6f) {
            bot.vel.x *= 0.8f; bot.vel.z *= 0.8f
            return
        }

        val eye = bot.eyePos(compLan)
        val startX = bot.pos.x
        val startZ = bot.pos.z

        // 1. Scan for visible enemies (strict wall-occlusion LOS check!)
        var visibleEnemy: Actor? = null
        var bestEnemyDist = 58f
        for (other in actors) {
            if (!other.alive || other.team == bot.team) continue
            val d = eye.distTo(other.headCenter(compLan))
            if (d < bestEnemyDist && map.hasLineOfSight(eye, other.headCenter(compLan))) {
                val smoked = hazards.any { h -> h.type == "SMOKE" && lineNearPoint(eye, other.headCenter(compLan), h.pos, 3.3f) }
                if (!smoked) {
                    bestEnemyDist = d
                    visibleEnemy = other
                }
            }
        }

        // 2. Combat behavior
        if (visibleEnemy != null) {
            if (bot.botTargetId != visibleEnemy.id) {
                bot.botTargetId = visibleEnemy.id
                bot.botReactionTimer = difficulty.reactionTimeSec
            }
            val targetPt = if (Random.nextFloat() < difficulty.headshotChance) {
                visibleEnemy.headCenter(compLan)
            } else {
                visibleEnemy.chestCenter(compLan)
            }
            val dx = targetPt.x - eye.x
            val dy = targetPt.y - eye.y
            val dz = targetPt.z - eye.z
            val desiredYaw = (atan2(dx.toDouble(), (-dz).toDouble()) * 180.0 / PI).toFloat()
            val desiredPitch = (atan2(dy.toDouble(), sqrt((dx * dx + dz * dz).toDouble())) * 180.0 / PI).toFloat()
            val turnRate = 10f * dt * difficulty.moveSpeedScale
            bot.yaw = normalizeAngleDeg(bot.yaw + normalizeAngleDeg(desiredYaw - bot.yaw) * turnRate.coerceAtMost(1f))
            bot.pitch = lerp(bot.pitch, clamp(desiredPitch, -75f, 75f), turnRate.coerceAtMost(1f))

            // Strafe / seek cover while engaging
            bot.botStrafeTimer -= dt
            if (bot.botStrafeTimer <= 0f) {
                bot.botStrafeTimer = 0.6f + Random.nextFloat() * 0.9f
                bot.botStrafeDir = if (Random.nextBoolean()) 1f else -1f
            }
            val rightYaw = (bot.yaw + 90f) * (PI.toFloat() / 180f)
            val strafeSpeed = if (bot.hp < 35) 3.4f else 2.2f
            bot.pos.x += sin(rightYaw) * bot.botStrafeDir * strafeSpeed * dt
            bot.pos.z -= cos(rightYaw) * bot.botStrafeDir * strafeSpeed * dt
            bot.crouched = bot.hp < 30 && bestEnemyDist > 10f

            // Fire when reaction timer finishes
            bot.botReactionTimer -= dt
            if (bot.botReactionTimer <= 0f && Random.nextFloat() < difficulty.fireRateScale) {
                tryFireWeapon(bot)
            }
            if (bot.currentMag() == 0) startReload(bot)
        } else {
            bot.crouched = false
            bot.botTargetId = -1
            if (bot.currentMag() < bot.activeWeapon().magSize / 3 && bot.currentReserve() > 0) startReload(bot)

            // 3. Objective & waypoint navigation
            val goalPos = chooseBotObjective(bot)
            // Handle bot bomb planting or defusing
            if (bot.team == Team.T && bot.hasBomb && bombState == BombState.CARRIED && map.isInBombZone(bot.pos) != null) {
                bot.isPlanting = true
                bot.vel.set(0f, 0f, 0f)
                bombActionActorId = bot.id
                bombActionTimer += dt
                if (bombActionTimer >= 3.2f) {
                    bot.isPlanting = false
                    plantBomb(bot, map.isInBombZone(bot.pos) ?: "A")
                }
                return
            }
            if (bot.team == Team.CT && bombState == BombState.PLANTED && bot.pos.distTo(bombPos) < 2.8f) {
                bot.isDefusing = true
                bot.vel.set(0f, 0f, 0f)
                bombActionActorId = bot.id
                bombActionTimer += dt
                if (bombActionTimer >= if (bot.hasKit) 5.0f else 10.0f) {
                    bot.isDefusing = false
                    defuseBomb(bot)
                }
                return
            }

            if (bot.botPath.isEmpty() || bot.botPathIndex >= bot.botPath.size) {
                val startWp = map.nearestWaypoint(bot.pos).id
                val endWp = map.nearestWaypoint(goalPos).id
                bot.botPath = map.findPath(startWp, endWp)
                bot.botPathIndex = 0
            }

            val wpPos = map.waypoints[bot.botPath[bot.botPathIndex]].pos
            val dx = wpPos.x - bot.pos.x
            val dz = wpPos.z - bot.pos.z
            val d = sqrt(dx * dx + dz * dz)
            if (d < 2.2f) {
                bot.botPathIndex++
            } else {
                val moveYaw = (atan2(dx.toDouble(), (-dz).toDouble()) * 180.0 / PI).toFloat()
                bot.yaw = normalizeAngleDeg(bot.yaw + normalizeAngleDeg(moveYaw - bot.yaw) * (dt * 6f).coerceAtMost(1f))
                bot.pitch = lerp(bot.pitch, 0f, dt * 4f)
                val spd = 4.6f * difficulty.moveSpeedScale * bot.activeWeapon().moveSpeedMult
                bot.pos.x += (dx / d) * spd * dt
                bot.pos.z += (dz / d) * spd * dt
                bot.walkBobPhase += dt * spd * 1.4f
            }

            // Detect stuck bot & re-plan
            bot.botStuckTimer += dt
            if (bot.botStuckTimer > 1.8f) {
                if (bot.pos.distXZTo(bot.lastPos) < 0.7f) {
                    bot.botPath = emptyList()
                    bot.botGoalSite = if (bot.botGoalSite == "A") "B" else "A"
                }
                bot.lastPos.set(bot.pos.x, bot.pos.y, bot.pos.z)
                bot.botStuckTimer = 0f
            }
        }

        // Resolve bot collisions & ground height
        val gY = map.resolveMovement(bot.pos, bot.capsuleRadius(compLan), bot.capsuleHeight(compLan))
        bot.pos.y = gY
        bot.onGround = true
        if (dt > 0.0001f) {
            bot.vel.x = (bot.pos.x - startX) / dt
            bot.vel.z = (bot.pos.z - startZ) / dt
        }
    }

    private fun chooseBotObjective(bot: Actor): Vec3 {
        if (bombState == BombState.PLANTED) return bombPos
        if (bombState == BombState.DROPPED && bot.team == Team.T) return bombPos
        return if (bot.botGoalSite == "A") map.bombZoneA.center else map.bombZoneB.center
    }

    private fun checkRoundEndConditions() {
        if (phase != RoundPhase.LIVE && phase != RoundPhase.BOMB_PLANTED) return
        val ctAlive = actors.count { it.team == Team.CT && it.alive }
        val tAlive = actors.count { it.team == Team.T && it.alive }
        if (ctAlive == 0 && tAlive >= 0) {
            endRound(Team.T, "TERRORISTS WIN", "All Counter-Terrorists eliminated")
        } else if (tAlive == 0 && bombState != BombState.PLANTED) {
            endRound(Team.CT, "COUNTER-TERRORISTS WIN", "All Terrorists eliminated")
        }
    }

    private fun endRound(winner: Team, title: String, subtitle: String) {
        if (phase == RoundPhase.ROUND_END || phase == RoundPhase.MATCH_END) return
        phase = RoundPhase.ROUND_END
        phaseTimer = 4.5f
        roundBannerText = title
        roundBannerSub = subtitle

        if (winner == Team.CT) {
            ctScore++
            ctLossStreak = 0
            tLossStreak = (tLossStreak + 1).coerceAtMost(4)
        } else {
            tScore++
            tLossStreak = 0
            ctLossStreak = (ctLossStreak + 1).coerceAtMost(4)
        }

        val mvp = actors.filter { it.team == winner }.maxByOrNull { it.roundKills * 100 + it.roundDamage }
        mvp?.mvps = (mvp?.mvps ?: 0) + 1
        mvpName = mvp?.name ?: ""

        // Economy payout
        val winReward = if (bombState == BombState.DETONATED || bombState == BombState.DEFUSED) 3500 else 3250
        for (a in actors) {
            val bonus = if (a.team == winner) {
                winReward
            } else {
                val streak = if (a.team == Team.CT) ctLossStreak else tLossStreak
                (1400 + streak * 500).coerceAtMost(3400) + (if (a.team == Team.T && bombState == BombState.DEFUSED) 800 else 0)
            }
            a.money = (a.money + bonus).coerceAtMost(16000)
        }
    }

    fun getSnapshot(fps: Int): HudSnapshot {
        val local = localActor() ?: return HudSnapshot()
        val cam = activeCameraActor() ?: local
        val activeW = local.activeWeapon()
        val canPlant = local.alive && local.team == Team.T && local.hasBomb && bombState == BombState.CARRIED && map.isInBombZone(local.pos) != null
        val canDefuse = local.alive && local.team == Team.CT && bombState == BombState.PLANTED && local.pos.distTo(bombPos) <= 3.0f
        val actionTotal = if (canPlant) 3.2f else if (local.hasKit) 5.0f else 10.0f
        val progress = if (bombActionActorId == local.id) (bombActionTimer / actionTotal).coerceIn(0f, 1f) else 0f

        val board = actors.sortedWith(compareByDescending<Actor> { it.kills }.thenBy { it.deaths })
            .map {
                ScoreRow(it.id, it.name, it.team, it.kills, it.deaths, it.assists, it.headshots, it.mvps, it.money, it.alive, it.isLocalPlayer, it.isBot)
            }

        val blips = actors.filter { it.alive && (it.team == local.team || it.isLocalPlayer) }.map {
            RadarBlip(it.pos.x, it.pos.z, it.team, it.isLocalPlayer, it.hasBomb)
        }

        return HudSnapshot(
            phase = phase,
            roundNumber = roundNumber,
            ctScore = ctScore,
            tScore = tScore,
            ctAlive = actors.count { it.team == Team.CT && it.alive },
            tAlive = actors.count { it.team == Team.T && it.alive },
            phaseTimeSec = phaseTimer.coerceAtLeast(0f),
            bombState = bombState,
            bombSite = bombSite,
            bombTimerSec = bombFuseTimer.coerceAtLeast(0f),
            bombActionProgress = progress,
            bombActionLabel = if (canPlant) "PLANTING" else if (canDefuse) "DEFUSING" else "",
            canPlantBomb = canPlant,
            canDefuseBomb = canDefuse,
            playerHp = local.hp,
            playerArmor = local.armor,
            playerHasHelmet = local.hasHelmet,
            playerHasKit = local.hasKit,
            playerHasBomb = local.hasBomb,
            playerMoney = local.money,
            playerAlive = local.alive,
            playerTeam = local.team,
            playerCallout = map.calloutAt(cam.pos),
            activeWeaponId = activeW.id,
            activeWeaponName = activeW.name,
            primaryWeaponId = local.primaryWeaponId,
            secondaryWeaponId = local.secondaryWeaponId,
            grenades = local.grenades.toList(),
            magAmmo = local.currentMag(),
            magSize = activeW.magSize,
            reserveAmmo = local.currentReserve(),
            reloading = local.reloadTimer > 0f,
            adsActive = adsActive,
            scopeStyle = activeW.scopeStyle.name,
            crouched = local.crouched,
            flashAlpha = (local.flashBlindTimer / 2.2f).coerceIn(0f, 0.96f),
            damageFlashAlpha = (damageFlashTimer / 0.35f).coerceIn(0f, 0.55f),
            hitmarkerAlpha = (hitmarkerTimer / 0.22f).coerceIn(0f, 1f),
            hitmarkerHeadshot = hitmarkerHeadshot,
            spectatingName = if (!local.alive) cam.name else "",
            killFeed = killFeed.toList(),
            roundBannerText = roundBannerText,
            roundBannerSub = roundBannerSub,
            mvpName = mvpName,
            scoreboard = board,
            matchWinner = matchWinner,
            fps = fps,
            radarBlips = blips,
            playerX = cam.pos.x,
            playerZ = cam.pos.z,
            playerYaw = cam.yaw,
            bombPosX = bombPos.x,
            bombPosZ = bombPos.z
        )
    }

    fun getActorsCopy(): List<Actor> = synchronized(simLock) { actors.map { it.copy(pos = it.pos.copyVec(), vel = it.vel.copyVec()) } }

    fun getScreenShake(): Float = screenShake

    private fun stereoPan(worldPos: Vec3): Float {
        val cam = activeCameraActor() ?: return 0f
        val dx = worldPos.x - cam.pos.x
        val dz = worldPos.z - cam.pos.z
        val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
        val rightYaw = (cam.yaw + 90f) * (PI.toFloat() / 180f)
        return ((dx / dist) * sin(rightYaw) + (dz / dist) * (-cos(rightYaw))).coerceIn(-1f, 1f)
    }

    private fun lookDir(yawDeg: Float, pitchDeg: Float): Vec3 {
        val y = yawDeg * (PI.toFloat() / 180f)
        val p = pitchDeg * (PI.toFloat() / 180f)
        val cp = cos(p)
        return Vec3(sin(y) * cp, sin(p), -cos(y) * cp)
    }

    private fun raySphereHit(origin: Vec3, dir: Vec3, center: Vec3, radius: Float): Float {
        val ocX = origin.x - center.x
        val ocY = origin.y - center.y
        val ocZ = origin.z - center.z
        val b = ocX * dir.x + ocY * dir.y + ocZ * dir.z
        val c = ocX * ocX + ocY * ocY + ocZ * ocZ - radius * radius
        val disc = b * b - c
        if (disc < 0f) return -1f
        val t = -b - sqrt(disc)
        return if (t >= 0f) t else -1f
    }

    private fun lineNearPoint(a: Vec3, b: Vec3, p: Vec3, radius: Float): Boolean {
        val ab = b.sub(a)
        val lenSq = ab.dot(ab)
        if (lenSq < 0.001f) return false
        val t = (p.sub(a).dot(ab) / lenSq).coerceIn(0f, 1f)
        val proj = a.add(ab.scale(t))
        return proj.distTo(p) <= radius
    }
}
