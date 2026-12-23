package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.core.BombState
import com.example.game.core.GameSettings
import com.example.game.core.RoundPhase
import com.example.game.core.Team
import com.example.game.sim.GameSimulation
import com.example.game.sim.HudSnapshot
import com.example.game.weapons.WeaponCatalog
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CtBlue
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TacticalGreen
import com.example.ui.theme.TacticalObsidian
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TacticalSurfaceGlass
import com.example.ui.theme.TeamTAmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun HudOverlay(
    hud: HudSnapshot,
    settings: GameSettings,
    sim: GameSimulation,
    onOpenBuy: () -> Unit,
    onOpenScoreboard: () -> Unit,
    onPause: () -> Unit
) {
    val hudAlpha = settings.hudOpacity.coerceIn(0.4f, 1.0f)
    val btnScale = settings.hudScale.coerceIn(0.75f, 1.35f)
    var joystickKnob by remember { mutableStateOf(Offset.Zero) }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. RIGHT-SIDE CAMERA AIM TOUCH ZONE (underneath buttons so every button stays crisp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.touchSensitivity) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val sens = 0.22f * settings.touchSensitivity
                        sim.addLookDelta(dragAmount.x * sens, -dragAmount.y * sens)
                    }
                }
        )

        // 2. SNIPER MIL-DOT OR OPTIC SCOPE OVERLAY
        if (hud.adsActive && hud.playerAlive && hud.scopeStyle == "SNIPER_MIL_DOT") {
            SniperScopeOverlay()
        } else if (hud.adsActive && hud.playerAlive && hud.scopeStyle == "OPTIC_DOT") {
            OpticDotOverlay()
        }

        // 3. CROSSHAIR + HITMARKER (Center Screen)
        if (hud.playerAlive && hud.scopeStyle != "SNIPER_MIL_DOT") {
            CrosshairOverlay(settings, hud.hitmarkerAlpha, hud.hitmarkerHeadshot)
        } else if (hud.playerAlive && hud.hitmarkerAlpha > 0.01f) {
            CrosshairOverlay(settings, hud.hitmarkerAlpha, hud.hitmarkerHeadshot, hitmarkerOnly = true)
        }

        // 4. DAMAGE VIGNETTE & FLASHBANG BLIND OVERLAY
        if (hud.damageFlashAlpha > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TacticalRed.copy(alpha = hud.damageFlashAlpha * 0.45f))
            )
        }
        if (hud.flashAlpha > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = hud.flashAlpha))
            )
        }

        // 5. TOP BAR: Radar + Match Score/Timer + KillFeed + Action Buttons
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Top-Left: Dust II Radar + Callout
            Column(modifier = Modifier.align(Alignment.TopStart)) {
                Dust2Radar(hud = hud, size = (88 * btnScale).dp)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = hud.playerCallout.uppercase(),
                    color = AmberGold,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(TacticalSurfaceGlass, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            // Top-Center: 5v5 Scoreboard Clock & Bomb status
            Column(
                modifier = Modifier.align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .background(TacticalSurfaceGlass, RoundedCornerShape(6.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                        .clickable { onOpenScoreboard() }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "${hud.ctScore}",
                        color = CtBlue,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val timerVal = if (hud.phase == RoundPhase.BOMB_PLANTED) hud.bombTimerSec else hud.phaseTimeSec
                        val mins = (timerVal.toInt() / 60).coerceAtLeast(0)
                        val secs = (timerVal.toInt() % 60).coerceAtLeast(0)
                        Text(
                            text = if (hud.phase == RoundPhase.BOMB_PLANTED) "C4 ${secs}s" else String.format("%d:%02d", mins, secs),
                            color = if (hud.phase == RoundPhase.BOMB_PLANTED) TacticalRed else HudTextPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "R${hud.roundNumber} • ${hud.ctAlive}v${hud.tAlive}",
                            color = HudTextSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp
                        )
                    }
                    Text(
                        "${hud.tScore}",
                        color = TeamTAmber,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }

                if (hud.roundBannerText.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = TacticalObsidian.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                hud.roundBannerText,
                                color = AmberGold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (hud.roundBannerSub.isNotEmpty()) {
                                Text(hud.roundBannerSub, color = HudTextSecondary, fontSize = 10.sp)
                            }
                            if (hud.mvpName.isNotEmpty() && hud.phase == RoundPhase.ROUND_END) {
                                Text("MVP: ${hud.mvpName}", color = TacticalGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Top-Right: Menu/Scoreboard/FPS + Kill Feed
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (settings.showFps) {
                        Text(
                            "${hud.fps} FPS",
                            color = TacticalGreen,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .background(TacticalSurfaceGlass, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenScoreboard,
                        modifier = Modifier.testTag("hud_scoreboard_button")
                    ) {
                        Icon(
                            Icons.Default.Assessment,
                            contentDescription = stringResource(R.string.cd_scoreboard_button),
                            tint = HudTextPrimary
                        )
                    }
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier.testTag("hud_pause_button")
                    ) {
                        Icon(
                            Icons.Default.Pause,
                            contentDescription = stringResource(R.string.cd_pause_button),
                            tint = HudTextPrimary
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                hud.killFeed.take(4).forEach { entry ->
                    Row(
                        modifier = Modifier
                            .padding(vertical = 1.dp)
                            .background(TacticalObsidian.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            entry.killerName,
                            color = if (entry.killerTeam == Team.CT) CtBlue else TeamTAmber,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (entry.headshot) "[HS ${entry.weaponName}]" else "[${entry.weaponName}]",
                            color = if (entry.headshot) TacticalRed else HudTextSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp
                        )
                        Text(
                            entry.victimName,
                            color = if (entry.victimTeam == Team.CT) CtBlue else TeamTAmber,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // 6. LEFT MOVEMENT JOYSTICK (independent multi-touch)
            if (hud.playerAlive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 54.dp)
                        .size((126 * btnScale).dp)
                        .alpha(hudAlpha)
                        .pointerInput(Unit) {
                            val maxR = size.width * 0.42f
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                val updateJoy: (Offset) -> Unit = { pos ->
                                    val dx = pos.x - center.x
                                    val dy = pos.y - center.y
                                    val d = hypot(dx, dy)
                                    val clamped = d.coerceAtMost(maxR)
                                    val nx = if (d > 1f) (dx / d) * (clamped / maxR) else 0f
                                    val ny = if (d > 1f) (dy / d) * (clamped / maxR) else 0f
                                    joystickKnob = Offset(nx * maxR, ny * maxR)
                                    sim.moveInputX = nx
                                    sim.moveInputY = -ny // Up on joystick = +forward
                                }
                                updateJoy(down.position)
                                do {
                                    val event = awaitPointerEvent()
                                    val pt = event.changes.firstOrNull { it.id == down.id }
                                    if (pt != null && pt.pressed) {
                                        pt.consume()
                                        updateJoy(pt.position)
                                    } else {
                                        break
                                    }
                                } while (true)
                                joystickKnob = Offset.Zero
                                sim.moveInputX = 0f
                                sim.moveInputY = 0f
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                        drawCircle(Color.Black.copy(alpha = 0.28f), size.width * 0.46f, c)
                        drawCircle(Color.White.copy(alpha = 0.28f), size.width * 0.46f, c, style = Stroke(2.5f))
                        drawCircle(AmberGold.copy(alpha = 0.72f), size.width * 0.19f, c + joystickKnob)
                    }
                }

                // 7. RIGHT COMBAT BUTTON CLUSTER (Fire + Aim while firing!)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 52.dp)
                        .alpha(hudAlpha)
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Buy Menu quick trigger during Buy Phase
                            if (hud.phase == RoundPhase.BUY) {
                                HudIconPill(Icons.Default.ShoppingCart, "BUY", AmberGold, (50 * btnScale).dp, "buy_button", onOpenBuy)
                            }
                            // Plant / Defuse hold button when inside zone / near bomb
                            if (hud.canPlantBomb || hud.canDefuseBomb) {
                                Box(
                                    modifier = Modifier
                                        .size((58 * btnScale).dp)
                                        .clip(CircleShape)
                                        .background(if (hud.canPlantBomb) AmberGold.copy(alpha = 0.85f) else CtBlue.copy(alpha = 0.85f))
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown()
                                                down.consume()
                                                sim.bombHoldInput = true
                                                do {
                                                    val ev = awaitPointerEvent()
                                                    val p = ev.changes.firstOrNull { it.id == down.id }
                                                    if (p == null || !p.pressed) break
                                                    p.consume()
                                                } while (true)
                                                sim.bombHoldInput = false
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (hud.canPlantBomb) "PLANT" else "DEFUSE",
                                        color = TacticalObsidian,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            HudIconPill(Icons.Default.AutoAwesome, "INSP", HudTextPrimary, (48 * btnScale).dp, "inspect_button") {
                                sim.triggerInspect()
                            }
                            HudIconPill(Icons.Default.Refresh, "RLD", HudTextPrimary, (48 * btnScale).dp, "reload_button") {
                                sim.triggerReload()
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                HudIconPill(
                                    Icons.Default.AdsClick,
                                    "ADS",
                                    if (hud.adsActive) AmberGold else HudTextPrimary,
                                    (50 * btnScale).dp,
                                    "ads_button"
                                ) { sim.toggleAds() }
                                HudIconPill(
                                    Icons.Default.ArrowUpward,
                                    "JMP",
                                    HudTextPrimary,
                                    (50 * btnScale).dp,
                                    "jump_button"
                                ) { sim.jumpQueued = true }
                            }

                            // Primary FIRE button (supports drag-aim while holding fire!)
                            Box(
                                modifier = Modifier
                                    .size((84 * btnScale).dp)
                                    .clip(CircleShape)
                                    .background(TacticalRed.copy(alpha = 0.62f))
                                    .border(2.dp, AmberGold.copy(alpha = 0.9f), CircleShape)
                                    .testTag("fire_button")
                                    .pointerInput(settings.touchSensitivity) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown()
                                            down.consume()
                                            var lastPos = down.position
                                            sim.firingInput = true
                                            do {
                                                val ev = awaitPointerEvent()
                                                val p = ev.changes.firstOrNull { it.id == down.id }
                                                if (p == null || !p.pressed) break
                                                val d = p.position - lastPos
                                                lastPos = p.position
                                                val sens = 0.22f * settings.touchSensitivity
                                                sim.addLookDelta(d.x * sens, -d.y * sens)
                                                p.consume()
                                            } while (true)
                                            sim.firingInput = false
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.CrisisAlert,
                                    contentDescription = stringResource(R.string.cd_fire_button),
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HudIconPill(
                                Icons.Default.Security,
                                if (hud.crouched) "STAND" else "CROUCH",
                                if (hud.crouched) AmberGold else HudTextPrimary,
                                (48 * btnScale).dp,
                                "crouch_button"
                            ) { sim.toggleCrouch() }
                        }
                    }
                }
            }

            // 8. BOMB ACTION PROGRESS RING
            if (hud.bombActionProgress > 0.01f) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(92.dp))
                    CircularProgressIndicator(
                        progress = { hud.bombActionProgress },
                        color = if (hud.canPlantBomb) AmberGold else CtBlue,
                        modifier = Modifier.size(56.dp),
                        strokeWidth = 5.dp
                    )
                    Text(hud.bombActionLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            // 9. SPECTATOR BAR (when eliminated)
            if (!hud.playerAlive) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 52.dp)
                        .background(TacticalSurfaceGlass, RoundedCornerShape(8.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = AmberGold, modifier = Modifier.size(18.dp))
                    Text("SPECTATING: ${hud.spectatingName}", color = HudTextPrimary, fontWeight = FontWeight.Bold)
                    Surface(
                        color = AmberGold,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.clickable { sim.cycleSpectate() }
                    ) {
                        Text("NEXT", color = TacticalObsidian, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }

            // 10. BOTTOM STATUS BAR: HP/Armor/Money + Weapon Switch Bar + Ammo
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // HP / Armor / Cash
                Row(
                    modifier = Modifier
                        .background(TacticalSurfaceGlass, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "HP ${hud.playerHp}",
                        color = if (hud.playerHp > 35) TacticalGreen else TacticalRed,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        "AP ${hud.playerArmor}${if (hud.playerHasHelmet) "+" else ""}",
                        color = CtBlue,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        "$${hud.playerMoney}",
                        color = AmberGold,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (hud.playerHasKit) {
                        Icon(Icons.Default.Build, contentDescription = "Defuse Kit", tint = CtBlue, modifier = Modifier.size(16.dp))
                    }
                }

                // Weapon Quick Switch Slots
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    hud.primaryWeaponId?.let { pid ->
                        WeaponSlotChip(WeaponCatalog.get(pid).name, hud.activeWeaponId == pid) { sim.switchWeaponSlot(0) }
                    }
                    WeaponSlotChip(WeaponCatalog.get(hud.secondaryWeaponId).name, hud.activeWeaponId == hud.secondaryWeaponId) { sim.switchWeaponSlot(1) }
                    WeaponSlotChip("KNIFE", hud.activeWeaponId == "knife") { sim.switchWeaponSlot(2) }
                    if (hud.grenades.isNotEmpty()) {
                        WeaponSlotChip("UTIL (${hud.grenades.size})", hud.grenades.contains(hud.activeWeaponId)) { sim.switchWeaponSlot(3) }
                    }
                    if (hud.playerHasBomb) {
                        WeaponSlotChip("C4", hud.activeWeaponId == "c4", accent = TacticalRed) { sim.switchWeaponSlot(4) }
                    }
                }

                // Ammo Counter
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .background(TacticalSurfaceGlass, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (hud.reloading) "RELOADING" else "${hud.magAmmo} / ${hud.reserveAmmo}",
                        color = if (hud.reloading) AmberGold else HudTextPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        hud.activeWeaponName.uppercase(),
                        color = HudTextSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun HudIconPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    size: Dp,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = TacticalSurfaceGlass,
        shape = CircleShape,
        modifier = Modifier
            .size(size.coerceAtLeast(48.dp))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .testTag(tag)
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, color = tint, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WeaponSlotChip(label: String, active: Boolean, accent: Color = AmberGold, onClick: () -> Unit) {
    Surface(
        color = if (active) accent.copy(alpha = 0.88f) else TacticalSurfaceGlass,
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier
            .height(48.dp)
            .border(1.dp, if (active) accent else Color.White.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                label.take(10).uppercase(),
                color = if (active) TacticalObsidian else HudTextPrimary,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun CrosshairOverlay(
    settings: GameSettings,
    hitmarkerAlpha: Float,
    headshot: Boolean,
    hitmarkerOnly: Boolean = false
) {
    val chColor = when (settings.crosshairColorIdx) {
        1 -> Color(0xFF00E5FF)
        2 -> AmberGold
        3 -> Color.White
        4 -> TacticalRed
        else -> Color(0xFF39FF14)
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        if (!hitmarkerOnly) {
            val g = settings.crosshairGap * density * 0.65f
            val l = settings.crosshairLength * density * 0.85f
            val w = 2.2f * density * 0.5f
            drawLine(chColor, Offset(c.x - g - l, c.y), Offset(c.x - g, c.y), w)
            drawLine(chColor, Offset(c.x + g, c.y), Offset(c.x + g + l, c.y), w)
            drawLine(chColor, Offset(c.x, c.y - g - l), Offset(c.x, c.y - g), w)
            drawLine(chColor, Offset(c.x, c.y + g), Offset(c.x, c.y + g + l), w)
            drawCircle(chColor, 1.8f, c)
        }
        if (hitmarkerAlpha > 0.02f) {
            val hc = if (headshot) TacticalRed.copy(alpha = hitmarkerAlpha) else Color.White.copy(alpha = hitmarkerAlpha)
            val d1 = 6f * density * 0.6f
            val d2 = 16f * density * 0.6f
            drawLine(hc, Offset(c.x - d2, c.y - d2), Offset(c.x - d1, c.y - d1), 3f)
            drawLine(hc, Offset(c.x + d1, c.y + d1), Offset(c.x + d2, c.y + d2), 3f)
            drawLine(hc, Offset(c.x - d2, c.y + d2), Offset(c.x - d1, c.y + d1), 3f)
            drawLine(hc, Offset(c.x + d1, c.y - d1), Offset(c.x + d2, c.y - d2), 3f)
        }
    }
}

@Composable
private fun SniperScopeOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.height * 0.44f
        // Dark matte vignette sides
        drawRect(Color.Black, Offset.Zero, Size(cx - r, size.height))
        drawRect(Color.Black, Offset(cx + r, 0f), Size(cx - r, size.height))
        drawRect(Color.Black, Offset(cx - r, 0f), Size(r * 2, cy - r))
        drawRect(Color.Black, Offset(cx - r, cy + r), Size(r * 2, cy - r))
        // Crisp circle rim & mil-dot crosshair
        drawCircle(Color.Black, r * 1.15f, Offset(cx, cy), style = Stroke(r * 0.3f))
        drawLine(Color.Black, Offset(0f, cy), Offset(size.width, cy), 3f)
        drawLine(Color.Black, Offset(cx, 0f), Offset(cx, size.height), 3f)
        drawCircle(TacticalRed, 4f, Offset(cx, cy))
        for (i in 1..4) {
            val d = i * (r * 0.16f)
            drawCircle(Color.Black, 3f, Offset(cx + d, cy))
            drawCircle(Color.Black, 3f, Offset(cx - d, cy))
            drawCircle(Color.Black, 3f, Offset(cx, cy + d))
            drawCircle(Color.Black, 3f, Offset(cx, cy - d))
        }
    }
}

@Composable
private fun OpticDotOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(Color.Black.copy(alpha = 0.5f), size.height * 0.24f, c, style = Stroke(8f))
        drawCircle(TacticalGreen, 5f, c)
    }
}

@Composable
private fun Dust2Radar(hud: HudSnapshot, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(TacticalObsidian.copy(alpha = 0.78f))
            .border(1.5.dp, AmberGold.copy(alpha = 0.55f), CircleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val range = 52f
            val scale = (this.size.width * 0.45f) / range
            val radYaw = -hud.playerYaw * (PI.toFloat() / 180f)
            val cs = cos(radYaw)
            val sn = sin(radYaw)

            fun worldToRadar(wx: Float, wz: Float): Offset {
                val dx = wx - hud.playerX
                val dz = wz - hud.playerZ
                val rx = dx * cs - dz * sn
                val rz = dx * sn + dz * cs
                return Offset(c.x + rx * scale, c.y + rz * scale)
            }

            // Bomb site markers aligned to real dust2.glb bomb decals
            val siteA = worldToRadar(26.4f, -23.6f)
            val siteB = worldToRadar(-23.5f, -27.6f)
            drawCircle(TacticalRed.copy(alpha = 0.45f), 5f, siteA)
            drawCircle(TacticalRed.copy(alpha = 0.45f), 5f, siteB)

            // Radar ring grid
            drawCircle(Color.White.copy(alpha = 0.12f), this.size.width * 0.24f, c, style = Stroke(1f))

            // Planted/dropped bomb beacon
            if (hud.bombState == BombState.PLANTED || hud.bombState == BombState.DROPPED) {
                val bp = worldToRadar(hud.bombPosX, hud.bombPosZ)
                drawCircle(TacticalRed, 5.5f, bp)
            }

            // Team blips
            hud.radarBlips.forEach { b ->
                val p = worldToRadar(b.x, b.z)
                val col = when {
                    b.isLocal -> Color.White
                    b.team == Team.CT -> CtBlue
                    else -> TeamTAmber
                }
                drawCircle(col, if (b.isLocal) 5f else 3.8f, p)
            }
        }
    }
}
