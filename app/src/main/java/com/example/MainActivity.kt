package com.example

import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.core.BotDifficulty
import com.example.game.core.RoundPhase
import com.example.game.core.ScreenRoute
import com.example.game.core.Team
import com.example.game.ui.BuyMenuOverlay
import com.example.game.ui.CasesScreen
import com.example.game.ui.GameViewModel
import com.example.game.ui.HudOverlay
import com.example.game.ui.InventorySkinsScreen
import com.example.game.ui.LanLobbyScreen
import com.example.game.ui.MainMenuScreen
import com.example.game.ui.MatchResultOverlay
import com.example.game.ui.OfflineSetupScreen
import com.example.game.ui.PauseOverlay
import com.example.game.ui.ScoreboardOverlay
import com.example.game.ui.SettingsScreen
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CS2MobileTheme
import com.example.ui.theme.TacticalObsidian
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()
    private var glView: GLSurfaceView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            CS2MobileTheme {
                CS2RootApp(
                    viewModel = viewModel,
                    onGlViewCreated = { glView = it }
                )
            }
        }
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed) hideSystemBars()
        }, 450L)
    }

    override fun onResume() {
        super.onResume()
        glView?.onResume()
        viewModel.gyro.start()
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed) hideSystemBars()
        }, 350L)
    }

    override fun onPause() {
        super.onPause()
        glView?.onPause()
        viewModel.gyro.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.lan.stopAll()
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun CS2RootApp(
    viewModel: GameViewModel,
    onGlViewCreated: (GLSurfaceView) -> Unit
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val hud by viewModel.hud.collectAsStateWithLifecycle()
    val lan by viewModel.lanState.collectAsStateWithLifecycle()

    // Back button handling across custom state navigation
    BackHandler(enabled = ui.route != ScreenRoute.MAIN_MENU) {
        when {
            ui.showBuyMenu -> viewModel.setBuyMenuVisible(false)
            ui.showScoreboard -> viewModel.setScoreboardVisible(false)
            ui.route == ScreenRoute.IN_GAME -> viewModel.setPaused(!ui.paused)
            else -> viewModel.navigate(ScreenRoute.MAIN_MENU)
        }
    }

    // Auto-dismiss transient toast messages
    LaunchedEffect(ui.toastMessage) {
        if (ui.toastMessage != null) {
            delay(2600)
            viewModel.clearToast()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Persistent OpenGL ES 3.0 3D engine canvas (Dust II flythrough, live gameplay, & 3D weapon preview!)
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    holder.setFormat(android.graphics.PixelFormat.OPAQUE)
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 0, 16, 0)
                    preserveEGLContextOnPause = true
                    setRenderer(viewModel.renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    onGlViewCreated(this)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        DisposableEffect(Unit) {
            onDispose {
                viewModel.gyro.stop()
            }
        }

        // Compose UI Overlays
        when (ui.route) {
            ScreenRoute.MAIN_MENU -> MainMenuScreen(
                ui = ui,
                onNavigate = { viewModel.navigate(it) },
                onQuickPlay = { viewModel.startOffline(Team.T, 9, BotDifficulty.NORMAL) }
            )

            ScreenRoute.OFFLINE_SETUP -> OfflineSetupScreen(
                onStart = { team, bots, diff -> viewModel.startOffline(team, bots, diff) },
                onBack = { viewModel.navigate(ScreenRoute.MAIN_MENU) }
            )

            ScreenRoute.LAN_LOBBY -> LanLobbyScreen(
                lan = lan,
                playerName = ui.settings.playerName,
                onHost = { room, team -> viewModel.lan.hostRoom(room, ui.settings.playerName, team) },
                onJoin = { ip, team -> viewModel.lan.joinRoom(ip, ui.settings.playerName, team) },
                onSwitchTeam = { team -> viewModel.lan.switchLocalTeam(team) },
                onStartMatch = { viewModel.lan.startLanMatchAsHost() },
                onBack = { viewModel.navigate(ScreenRoute.MAIN_MENU) }
            )

            ScreenRoute.INVENTORY -> InventorySkinsScreen(
                cosmetics = ui.cosmetics,
                onPreview = { viewModel.selectPreview(it) },
                onRotatePreview = { dx, dy -> viewModel.rotatePreview(dx, dy) },
                onEquip = { viewModel.equipCosmetic(it) },
                onBack = { viewModel.navigate(ScreenRoute.MAIN_MENU) }
            )

            ScreenRoute.CASES -> CasesScreen(
                credits = ui.credits,
                lastUnboxed = ui.lastUnboxedItem,
                onOpenCase = { viewModel.openCase(it) },
                onClearDrop = { viewModel.clearUnboxedItem() },
                onEquip = { viewModel.equipCosmetic(it) },
                onBack = { viewModel.navigate(ScreenRoute.MAIN_MENU) }
            )

            ScreenRoute.SETTINGS -> SettingsScreen(
                settings = ui.settings,
                onUpdate = { viewModel.updateSettings(it) },
                onBack = {
                    if (viewModel.sim.gameMode != com.example.game.core.GameMode.MENU) {
                        viewModel.navigate(ScreenRoute.IN_GAME)
                    } else {
                        viewModel.navigate(ScreenRoute.MAIN_MENU)
                    }
                }
            )

            ScreenRoute.IN_GAME -> {
                HudOverlay(
                    hud = hud,
                    settings = ui.settings,
                    sim = viewModel.sim,
                    onOpenBuy = { viewModel.setBuyMenuVisible(true) },
                    onOpenScoreboard = { viewModel.setScoreboardVisible(true) },
                    onPause = { viewModel.setPaused(true) }
                )

                if (ui.showBuyMenu) {
                    BuyMenuOverlay(
                        hud = hud,
                        onBuyWeapon = { viewModel.buyWeapon(it) },
                        onBuyGear = { viewModel.buyGear(it) },
                        onClose = { viewModel.setBuyMenuVisible(false) }
                    )
                }

                if (ui.showScoreboard) {
                    ScoreboardOverlay(
                        hud = hud,
                        onClose = { viewModel.setScoreboardVisible(false) }
                    )
                }

                if (ui.paused) {
                    PauseOverlay(
                        onResume = { viewModel.setPaused(false) },
                        onOpenBuy = { viewModel.setBuyMenuVisible(true) },
                        onSettings = { viewModel.navigate(ScreenRoute.SETTINGS) },
                        onLeave = { viewModel.leaveMatch() }
                    )
                }

                if (hud.phase == RoundPhase.MATCH_END && hud.matchWinner != null) {
                    MatchResultOverlay(
                        hud = hud,
                        onPlayAgain = {
                            viewModel.startOffline(hud.playerTeam, 9, viewModel.sim.difficulty)
                        },
                        onMenu = { viewModel.leaveMatch() }
                    )
                }
            }
        }

        // Toast Banner
        AnimatedVisibility(
            visible = ui.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            Surface(
                color = AmberGold,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = ui.toastMessage ?: "",
                    color = TacticalObsidian,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}
