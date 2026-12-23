package com.example.game.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.audio.AudioEngine
import com.example.game.core.BotDifficulty
import com.example.game.core.GameMode
import com.example.game.core.GameSettings
import com.example.game.core.ScreenRoute
import com.example.game.core.Team
import com.example.game.data.AppDatabase
import com.example.game.data.GameRepository
import com.example.game.engine.Dust2Renderer
import com.example.game.engine.ParticleSystem
import com.example.game.input.GyroController
import com.example.game.map.Dust2Map
import com.example.game.network.LanNetworkManager
import com.example.game.network.LanUiState
import com.example.game.sim.GameSimulation
import com.example.game.sim.HudSnapshot
import com.example.game.weapons.OwnedCosmetic
import com.example.game.weapons.SkinCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppUiState(
    val route: ScreenRoute = ScreenRoute.MAIN_MENU,
    val paused: Boolean = false,
    val showBuyMenu: Boolean = false,
    val showScoreboard: Boolean = false,
    val credits: Int = 1500,
    val matchesPlayed: Int = 0,
    val matchesWon: Int = 0,
    val totalKills: Int = 0,
    val totalDeaths: Int = 0,
    val totalHeadshots: Int = 0,
    val totalMvps: Int = 0,
    val settings: GameSettings = GameSettings(),
    val cosmetics: List<OwnedCosmetic> = SkinCatalog.starterInventory(),
    val lastUnboxedItem: OwnedCosmetic? = null,
    val toastMessage: String? = null,
    val mapStatus: String = "Checking assets/maps/dust2.glb..."
)

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    val repository = GameRepository(db.gameDao())

    val map = Dust2Map()
    val particles = ParticleSystem(420)
    val audio = AudioEngine()
    val sim = GameSimulation(map, particles, audio)
    val lan = LanNetworkManager(sim)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val _hud = MutableStateFlow(HudSnapshot())
    val hud: StateFlow<HudSnapshot> = _hud.asStateFlow()

    val lanState: StateFlow<LanUiState> = lan.state

    val gyro = GyroController(application) { dYaw, dPitch ->
        if (_uiState.value.route == ScreenRoute.IN_GAME && !_uiState.value.paused && !_uiState.value.showBuyMenu) {
            sim.addLookDelta(dYaw, dPitch)
        }
    }

    val renderer = Dust2Renderer(
        assets = application.assets,
        sim = sim,
        onHudSnapshot = { snapshot -> _hud.value = snapshot },
        onMapStatus = { status -> _uiState.update { it.copy(mapStatus = status) } }
    )

    init {
        sim.onMatchFinished = { won, kills, deaths, headshots, mvps ->
            val reward = if (won) 350 else 180
            viewModelScope.launch {
                repository.recordMatchStats(won, kills, deaths, headshots, mvps, reward)
                showToast(if (won) "Victory! +$reward Credits earned" else "Match complete. +$reward Credits")
            }
        }

        viewModelScope.launch {
            repository.ensureSeeded()
            launch {
                repository.profileFlow.collect { profile ->
                    val settings = profile.toSettings()
                    sim.settings = settings
                    audio.masterVolume = settings.masterVolume
                    audio.sfxVolume = settings.sfxVolume
                    gyro.enabled = settings.gyroEnabled
                    gyro.sensitivity = settings.gyroSensitivity
                    _uiState.update {
                        it.copy(
                            credits = profile.credits,
                            matchesPlayed = profile.matchesPlayed,
                            matchesWon = profile.matchesWon,
                            totalKills = profile.totalKills,
                            totalDeaths = profile.totalDeaths,
                            totalHeadshots = profile.totalHeadshots,
                            totalMvps = profile.totalMvps,
                            settings = settings
                        )
                    }
                }
            }
            launch {
                repository.cosmeticsFlow.collect { items ->
                    val list = items.ifEmpty { SkinCatalog.starterInventory() }
                    renderer.equippedCosmetics = list
                    _uiState.update { it.copy(cosmetics = list) }
                }
            }
            launch {
                lan.state.collect { ls ->
                    if (ls.matchStarted && _uiState.value.route == ScreenRoute.LAN_LOBBY) {
                        renderer.previewMode = false
                        _uiState.update { it.copy(route = ScreenRoute.IN_GAME, paused = false, showBuyMenu = false, showScoreboard = false) }
                    }
                }
            }
        }
    }

    fun navigate(route: ScreenRoute) {
        if (route == ScreenRoute.LAN_LOBBY) {
            lan.refreshLocalIp()
            lan.startDiscoveryListener()
        }
        renderer.previewMode = (route == ScreenRoute.INVENTORY)
        if (route == ScreenRoute.MAIN_MENU) {
            sim.gameMode = GameMode.MENU
            sim.firingInput = false
            sim.moveInputX = 0f
            sim.moveInputY = 0f
        }
        _uiState.update { it.copy(route = route, paused = false, showBuyMenu = false, showScoreboard = false) }
    }

    fun startOffline(team: Team, botCount: Int, difficulty: BotDifficulty) {
        renderer.previewMode = false
        sim.startOfflineMatch(team, botCount, difficulty, _uiState.value.settings.playerName)
        _hud.value = sim.getSnapshot(60)
        _uiState.update { it.copy(route = ScreenRoute.IN_GAME, paused = false, showBuyMenu = false, showScoreboard = false) }
    }

    fun setPaused(paused: Boolean) {
        if (paused) {
            sim.firingInput = false
            sim.moveInputX = 0f
            sim.moveInputY = 0f
        }
        _uiState.update { it.copy(paused = paused, showBuyMenu = false) }
    }

    fun setBuyMenuVisible(visible: Boolean) {
        if (visible) {
            sim.firingInput = false
            sim.moveInputX = 0f
            sim.moveInputY = 0f
        }
        _uiState.update { it.copy(showBuyMenu = visible, showScoreboard = false) }
    }

    fun setScoreboardVisible(visible: Boolean) {
        _uiState.update { it.copy(showScoreboard = visible) }
    }

    fun buyWeapon(weaponId: String) {
        if (!sim.buyWeaponForLocal(weaponId)) {
            showToast("Insufficient funds or Buy Phase ended")
        }
    }

    fun buyGear(gearId: String) {
        if (!sim.buyGearForLocal(gearId)) {
            showToast("Cannot buy item right now")
        }
    }

    fun leaveMatch() {
        lan.stopAll()
        sim.gameMode = GameMode.MENU
        sim.firingInput = false
        sim.moveInputX = 0f
        sim.moveInputY = 0f
        renderer.previewMode = false
        _uiState.update { it.copy(route = ScreenRoute.MAIN_MENU, paused = false, showBuyMenu = false, showScoreboard = false) }
    }

    fun updateSettings(settings: GameSettings) {
        sim.settings = settings
        sim.applyPlayerScaleSetting(settings.playerModelScale)
        audio.masterVolume = settings.masterVolume
        audio.sfxVolume = settings.sfxVolume
        gyro.enabled = settings.gyroEnabled
        gyro.sensitivity = settings.gyroSensitivity
        _uiState.update { it.copy(settings = settings) }
        viewModelScope.launch { repository.saveSettings(settings) }
    }

    fun equipCosmetic(item: OwnedCosmetic) {
        viewModelScope.launch {
            repository.equipCosmetic(item)
            showToast("Equipped ${SkinCatalog.getSkin(item.skinId).name}")
        }
    }

    fun selectPreview(item: OwnedCosmetic) {
        renderer.previewWeaponId = item.targetWeaponId.let { if (it == "gloves") "ak47" else it }
        renderer.previewSkinId = if (item.itemType == "GLOVE") "night_carbon" else item.skinId
        renderer.previewKnifeModelId = item.knifeModelId.ifEmpty { "karambit" }
        renderer.previewWearFloat = item.wearFloat
    }

    fun rotatePreview(dx: Float, dy: Float) {
        renderer.previewYawDeg += dx * 0.45f
        renderer.previewPitchDeg = (renderer.previewPitchDeg + dy * 0.35f).coerceIn(-35f, 35f)
    }

    fun openCase(caseId: String): OwnedCosmetic? {
        val c = SkinCatalog.cases.find { it.id == caseId } ?: return null
        if (_uiState.value.credits < c.costCredits) {
            showToast("Need ${c.costCredits} Credits to open case")
            return null
        }
        val drop = SkinCatalog.rollCaseDrop(c)
        viewModelScope.launch {
            repository.addCredits(-c.costCredits)
            repository.addCosmetic(drop)
            _uiState.update { it.copy(lastUnboxedItem = drop) }
        }
        return drop
    }

    fun clearUnboxedItem() {
        _uiState.update { it.copy(lastUnboxedItem = null) }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        gyro.stop()
        lan.stopAll()
    }
}
