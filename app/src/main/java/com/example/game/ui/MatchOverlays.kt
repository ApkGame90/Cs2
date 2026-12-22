package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.core.RoundPhase
import com.example.game.core.Team
import com.example.game.sim.HudSnapshot
import com.example.game.weapons.WeaponCatalog
import com.example.game.weapons.WeaponCategory
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CtBlue
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TacticalGreen
import com.example.ui.theme.TacticalObsidian
import com.example.ui.theme.TacticalOutline
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceElevated
import com.example.ui.theme.TeamTAmber

@Composable
fun BuyMenuOverlay(
    hud: HudSnapshot,
    onBuyWeapon: (String) -> Unit,
    onBuyGear: (String) -> Unit,
    onClose: () -> Unit
) {
    val categories = listOf(
        WeaponCategory.PISTOL,
        WeaponCategory.SMG,
        WeaponCategory.RIFLE,
        WeaponCategory.SNIPER,
        WeaponCategory.SHOTGUN,
        WeaponCategory.MG,
        WeaponCategory.GRENADE,
        WeaponCategory.SPECIAL
    )
    var selected by remember { mutableStateOf(WeaponCategory.RIFLE) }
    val weapons = remember(selected, hud.playerTeam) {
        WeaponCatalog.buyableFor(hud.playerTeam, selected)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 780.dp)
                .border(1.dp, AmberGold.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("WEAPON SHOP", style = MaterialTheme.typography.headlineMedium, color = AmberGold)
                        Text(
                            "$${hud.playerMoney}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = TacticalGreen
                        )
                        if (hud.phase != RoundPhase.BUY) {
                            Text("BUY PHASE CLOSED", color = TacticalRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("buy_close_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close shop", tint = HudTextPrimary)
                    }
                }

                Spacer(Modifier.height(6.dp))
                // Gear bar (Kevlar, Helmet, Defuse Kit)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GearChip("KEVLAR ($650)", hud.playerMoney >= 650 && hud.playerArmor < 100 && hud.phase == RoundPhase.BUY) {
                        onBuyGear("kevlar")
                    }
                    GearChip("KEVLAR + HELM ($1000)", hud.playerMoney >= 350 && (!hud.playerHasHelmet || hud.playerArmor < 100) && hud.phase == RoundPhase.BUY) {
                        onBuyGear("kevlar_helmet")
                    }
                    if (hud.playerTeam == Team.CT) {
                        GearChip("DEFUSE KIT ($400)", hud.playerMoney >= 400 && !hud.playerHasKit && hud.phase == RoundPhase.BUY) {
                            onBuyGear("defuse_kit")
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth().height(230.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Category sidebar
                    LazyColumn(modifier = Modifier.width(135.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(categories) { cat ->
                            val isSel = cat == selected
                            Surface(
                                color = if (isSel) AmberGold else TacticalSurfaceElevated,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clickable { selected = cat }
                            ) {
                                Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(
                                        cat.label.uppercase(),
                                        color = if (isSel) TacticalObsidian else HudTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    // Weapons grid/list
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(weapons) { w ->
                            val affordable = hud.playerMoney >= w.price && hud.phase == RoundPhase.BUY
                            Surface(
                                color = TacticalSurfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, if (affordable) TacticalOutline else Color.Transparent, RoundedCornerShape(6.dp))
                                    .clickable(enabled = affordable) { onBuyWeapon(w.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            w.name,
                                            color = if (affordable) HudTextPrimary else HudTextSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            "DMG ${w.damage} • RPM ${w.fireRateRpm.toInt()} • MAG ${w.magSize}/${w.reserveAmmo}",
                                            color = HudTextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Text(
                                        "$${w.price}",
                                        color = if (affordable) TacticalGreen else TacticalRed,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GearChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (enabled) CtBlue.copy(alpha = 0.22f) else TacticalSurfaceElevated,
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier
            .height(48.dp)
            .border(1.dp, if (enabled) CtBlue else TacticalOutline, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled) { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(label, color = if (enabled) HudTextPrimary else HudTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ScoreboardOverlay(hud: HudSnapshot, onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable { onClose() }
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .border(1.dp, AmberGold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DUST II — SCOREBOARD", style = MaterialTheme.typography.headlineMedium, color = AmberGold)
                    Text("CT ${hud.ctScore}  :  ${hud.tScore} T", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = HudTextPrimary)
                }
                Spacer(Modifier.height(8.dp))
                ScoreTeamSection("COUNTER-TERRORISTS", CtBlue, hud.scoreboard.filter { it.team == Team.CT })
                Spacer(Modifier.height(8.dp))
                ScoreTeamSection("TERRORISTS", TeamTAmber, hud.scoreboard.filter { it.team == Team.T })
            }
        }
    }
}

@Composable
private fun ScoreTeamSection(title: String, accent: Color, rows: List<com.example.game.sim.ScoreRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.18f), RoundedCornerShape(3.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, color = accent, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(2.2f))
            Text("K", color = HudTextSecondary, fontSize = 11.sp, modifier = Modifier.weight(0.5f))
            Text("D", color = HudTextSecondary, fontSize = 11.sp, modifier = Modifier.weight(0.5f))
            Text("HS", color = HudTextSecondary, fontSize = 11.sp, modifier = Modifier.weight(0.5f))
            Text("MVP", color = HudTextSecondary, fontSize = 11.sp, modifier = Modifier.weight(0.6f))
            Text("$", color = HudTextSecondary, fontSize = 11.sp, modifier = Modifier.weight(0.8f))
        }
        rows.forEach { r ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (r.isLocal) AmberGold.copy(alpha = 0.14f) else TacticalSurfaceElevated)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${r.name}${if (!r.alive) " (DEAD)" else ""}",
                    color = if (r.alive) HudTextPrimary else HudTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (r.isLocal) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(2.2f)
                )
                Text("${r.kills}", color = HudTextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, modifier = Modifier.weight(0.5f))
                Text("${r.deaths}", color = HudTextSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, modifier = Modifier.weight(0.5f))
                Text("${r.headshots}", color = AmberGold, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, modifier = Modifier.weight(0.5f))
                Text("${r.mvps}", color = TacticalGreen, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, modifier = Modifier.weight(0.6f))
                Text("$${r.money}", color = AmberGold, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, modifier = Modifier.weight(0.8f))
            }
        }
    }
}

@Composable
fun PauseOverlay(
    onResume: () -> Unit,
    onOpenBuy: () -> Unit,
    onSettings: () -> Unit,
    onLeave: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .width(300.dp)
                .border(1.dp, AmberGold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("PAUSED", style = MaterialTheme.typography.headlineMedium, color = AmberGold)
                Button(
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_resume_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = TacticalObsidian)
                ) { Text("RESUME MATCH", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = onOpenBuy,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("BUY MENU", color = HudTextPrimary) }
                OutlinedButton(
                    onClick = onSettings,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("SETTINGS", color = HudTextPrimary) }
                OutlinedButton(
                    onClick = onLeave,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_leave_button")
                ) { Text("LEAVE TO MENU", color = TacticalRed) }
            }
        }
    }
}

@Composable
fun MatchResultOverlay(
    hud: HudSnapshot,
    onPlayAgain: () -> Unit,
    onMenu: () -> Unit
) {
    val playerWon = hud.matchWinner == hud.playerTeam
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .border(2.dp, if (playerWon) TacticalGreen else TacticalRed, RoundedCornerShape(12.dp))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (playerWon) "VICTORY" else "DEFEAT",
                    style = MaterialTheme.typography.displayLarge,
                    color = if (playerWon) TacticalGreen else TacticalRed
                )
                Text(
                    "CT ${hud.ctScore}  —  ${hud.tScore} T",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = HudTextPrimary
                )
                if (hud.mvpName.isNotEmpty()) {
                    Text("MATCH MVP: ${hud.mvpName}", color = AmberGold, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onPlayAgain,
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = TacticalObsidian)
                    ) { Text("REMATCH", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = onMenu,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("MAIN MENU", color = HudTextPrimary) }
                }
            }
        }
    }
}
