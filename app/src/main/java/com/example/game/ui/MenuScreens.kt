package com.example.game.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.core.BotDifficulty
import com.example.game.core.GameSettings
import com.example.game.core.GraphicsQuality
import com.example.game.core.ScreenRoute
import com.example.game.core.Team
import com.example.game.network.LanUiState
import com.example.game.weapons.KnifeModel
import com.example.game.weapons.OwnedCosmetic
import com.example.game.weapons.SkinCatalog
import com.example.game.weapons.WeaponCatalog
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
import com.example.ui.theme.TacticalSurfaceGlass
import com.example.ui.theme.TeamTAmber
import kotlinx.coroutines.launch

@Composable
fun MainMenuScreen(
    ui: AppUiState,
    onNavigate: (ScreenRoute) -> Unit,
    onQuickPlay: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle atmospheric hero art overlay on left side while keeping live 3D Dust II visible
        Image(
            painter = painterResource(id = R.drawable.dust2_hero_banner_1797957043889),
            contentDescription = "Dust II Courtyard Banner",
            contentScale = ContentScale.Crop,
            alpha = 0.28f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to TacticalObsidian.copy(alpha = 0.94f),
                        0.5f to TacticalObsidian.copy(alpha = 0.62f),
                        1f to TacticalObsidian.copy(alpha = 0.20f)
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left tactical menu column
            Column(
                modifier = Modifier.width(300.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "CS2 MOBILE",
                    style = MaterialTheme.typography.displayLarge,
                    color = HudTextPrimary
                )
                Text(
                    "DUST II  //  5V5 TACTICAL FPS",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AmberGold
                )
                Spacer(Modifier.height(6.dp))

                MenuActionButton(
                    label = "QUICK PLAY (DUST II)",
                    icon = Icons.Default.PlayArrow,
                    primary = true,
                    tag = "menu_quick_play",
                    onClick = onQuickPlay
                )
                MenuActionButton(
                    label = "OFFLINE BOTS (0–9)",
                    icon = Icons.Default.PlayArrow,
                    tag = "menu_offline_setup",
                    onClick = { onNavigate(ScreenRoute.OFFLINE_SETUP) }
                )
                MenuActionButton(
                    label = "LAN MULTIPLAYER",
                    icon = Icons.Default.Wifi,
                    tag = "menu_lan",
                    onClick = { onNavigate(ScreenRoute.LAN_LOBBY) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallMenuCard(
                        "SKINS",
                        Icons.Default.Palette,
                        Modifier.weight(1f),
                        "menu_inventory"
                    ) { onNavigate(ScreenRoute.INVENTORY) }
                    SmallMenuCard(
                        "CASES",
                        Icons.Default.CardGiftcard,
                        Modifier.weight(1f),
                        "menu_cases"
                    ) { onNavigate(ScreenRoute.CASES) }
                    SmallMenuCard(
                        "SETTINGS",
                        Icons.Default.Settings,
                        Modifier.weight(1f),
                        "menu_settings"
                    ) { onNavigate(ScreenRoute.SETTINGS) }
                }
            }

            // Right profile telemetry card
            Surface(
                color = TacticalSurfaceGlass,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .width(230.dp)
                    .border(1.dp, AmberGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(ui.settings.playerName.uppercase(), color = HudTextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("${ui.credits} CREDITS", color = AmberGold, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    StatLine("GRAPHICS", ui.settings.graphicsQuality.label.uppercase())
                    StatLine("MATCHES", "${ui.matchesWon}W / ${ui.matchesPlayed}P")
                    StatLine("KILLS / HS", "${ui.totalKills} / ${ui.totalHeadshots}")
                    StatLine("MVPs", "${ui.totalMvps}")
                    StatLine("WEAPONS", "${WeaponCatalog.all.size} MODELS")
                    StatLine("KNIVES", "${KnifeModel.entries.size} TYPES")
                    StatLine("MAP", if (ui.mapStatus.startsWith("GLB:")) "DUST2.GLB" else "FALLBACK")
                    Text(
                        ui.mapStatus,
                        color = if (ui.mapStatus.startsWith("GLB:")) TacticalGreen else AmberGold,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 8.sp,
                        lineHeight = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean = false,
    tag: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag(tag),
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) AmberGold else TacticalSurfaceElevated,
            contentColor = if (primary) TacticalObsidian else HudTextPrimary
        )
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun SmallMenuCard(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = TacticalSurfaceElevated,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
            .height(54.dp)
            .border(1.dp, TacticalOutline, RoundedCornerShape(6.dp))
            .testTag(tag)
            .clickable { onClick() }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = label, tint = AmberGold, modifier = Modifier.size(18.dp))
            Text(label, color = HudTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatLine(k: String, v: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = HudTextSecondary, fontSize = 10.sp)
        Text(v, color = HudTextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun OfflineSetupScreen(
    onStart: (Team, Int, BotDifficulty) -> Unit,
    onBack: () -> Unit
) {
    var team by remember { mutableStateOf(Team.T) }
    var botCount by remember { mutableIntStateOf(9) }
    var diff by remember { mutableStateOf(BotDifficulty.NORMAL) }

    ScreenScaffold(title = "OFFLINE 5V5 — DUST II", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("SELECT TEAM", color = HudTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TeamSelectCard("COUNTER-TERRORISTS", CtBlue, team == Team.CT, Modifier.weight(1f)) { team = Team.CT }
                    TeamSelectCard("TERRORISTS", TeamTAmber, team == Team.T, Modifier.weight(1f)) { team = Team.T }
                }

                Text("AI BOTS: $botCount (TOTAL PLAYERS: ${botCount + 1}/10)", color = HudTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = botCount.toFloat(),
                    onValueChange = { botCount = it.toInt() },
                    valueRange = 0f..9f,
                    steps = 8,
                    colors = SliderDefaults.colors(thumbColor = AmberGold, activeTrackColor = AmberGold)
                )

                Text("BOT DIFFICULTY", color = HudTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotDifficulty.entries.forEach { d ->
                        val sel = d == diff
                        Surface(
                            color = if (sel) AmberGold else TacticalSurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { diff = d }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(d.label.uppercase(), color = if (sel) TacticalObsidian else HudTextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onStart(team, botCount, diff) },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("offline_start_button"),
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = TacticalObsidian)
            ) {
                Text("DEPLOY TO DUST II", fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp)
            }
        }
    }
}

@Composable
private fun TeamSelectCard(title: String, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        color = if (selected) color.copy(alpha = 0.25f) else TacticalSurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(54.dp)
            .border(2.dp, if (selected) color else TacticalOutline, RoundedCornerShape(8.dp))
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(title, color = if (selected) color else HudTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
fun LanLobbyScreen(
    lan: LanUiState,
    playerName: String,
    onHost: (String, Team) -> Unit,
    onJoin: (String, Team) -> Unit,
    onSwitchTeam: (Team) -> Unit,
    onStartMatch: () -> Unit,
    onBack: () -> Unit
) {
    var roomName by remember { mutableStateOf("Dust II Hotspot") }
    var targetIp by remember { mutableStateOf(lan.localIp.substringBeforeLast(".") + ".1") }
    var team by remember { mutableStateOf(Team.T) }

    ScreenScaffold(title = "LOCAL LAN MULTIPLAYER", onBack = onBack) {
        Row(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left: Create / Join Controls
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("YOUR DEVICE IP: ${lan.localIp}", color = AmberGold, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(lan.statusMessage, color = HudTextSecondary, fontSize = 11.sp)

                OutlinedTextField(
                    value = roomName,
                    onValueChange = { roomName = it },
                    label = { Text("Room Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onHost(roomName, team) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = TacticalObsidian)
                ) { Text("CREATE LAN ROOM (HOST)", fontWeight = FontWeight.Bold) }

                OutlinedTextField(
                    value = targetIp,
                    onValueChange = { targetIp = it },
                    label = { Text("Host IP Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onJoin(targetIp, team) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("JOIN BY IP", color = CtBlue, fontWeight = FontWeight.Bold) }

                if (lan.discoveredRooms.isNotEmpty()) {
                    Text("DISCOVERED ON WI-FI", color = TacticalGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    lan.discoveredRooms.forEach { r ->
                        Surface(
                            color = TacticalSurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onJoin(r.hostIp, team) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(r.roomName, color = HudTextPrimary, fontWeight = FontWeight.Bold)
                                Text("${r.hostIp} (${r.playerCount}/10)", color = AmberGold, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Right: Lobby Roster (up to 10 players)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LOBBY PLAYERS (${lan.players.size}/10)", color = HudTextPrimary, fontWeight = FontWeight.Bold)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(TacticalSurface, RoundedCornerShape(6.dp)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(lan.players) { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().background(TacticalSurfaceElevated, RoundedCornerShape(4.dp)).padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(p.name, color = HudTextPrimary, fontWeight = FontWeight.Bold)
                            Text(p.team.shortLabel, color = if (p.team == Team.CT) CtBlue else TeamTAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { team = Team.CT; onSwitchTeam(Team.CT) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("JOIN CT", color = CtBlue)
                    }
                    OutlinedButton(onClick = { team = Team.T; onSwitchTeam(Team.T) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("JOIN T", color = TeamTAmber)
                    }
                }
                if (lan.isHost) {
                    Button(
                        onClick = onStartMatch,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalGreen, contentColor = TacticalObsidian)
                    ) { Text("START 5V5 MATCH", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
fun InventorySkinsScreen(
    cosmetics: List<OwnedCosmetic>,
    onPreview: (OwnedCosmetic) -> Unit,
    onRotatePreview: (Float, Float) -> Unit,
    onEquip: (OwnedCosmetic) -> Unit,
    onBack: () -> Unit
) {
    var filterTab by remember { mutableStateOf("ALL") }
    val filtered = remember(cosmetics, filterTab) {
        when (filterTab) {
            "WEAPONS" -> cosmetics.filter { it.itemType == "WEAPON_SKIN" }
            "KNIVES" -> cosmetics.filter { it.itemType == "KNIFE" }
            "GLOVES" -> cosmetics.filter { it.itemType == "GLOVE" }
            else -> cosmetics
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Drag anywhere on the right/center transparent stage to spin the live 3D weapon/knife!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onRotatePreview(dragAmount.x, dragAmount.y)
                    }
                }
        )

        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            TopBar("INVENTORY & 3D INSPECT", onBack)
            Row(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Left list panel (compact so the 3D preview shines clearly on the right!)
                Column(modifier = Modifier.width(320.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL", "WEAPONS", "KNIVES", "GLOVES").forEach { tab ->
                            val sel = filterTab == tab
                            Surface(
                                color = if (sel) AmberGold else TacticalSurfaceGlass,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.weight(1f).height(48.dp).clickable { filterTab = tab }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(tab, color = if (sel) TacticalObsidian else HudTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.uid }) { item ->
                            val skin = if (item.itemType == "GLOVE") null else SkinCatalog.getSkin(item.skinId)
                            val title = when (item.itemType) {
                                "KNIFE" -> SkinCatalog.getKnife(item.knifeModelId).displayName
                                "GLOVE" -> SkinCatalog.getGlove(item.skinId).name
                                else -> WeaponCatalog.get(item.targetWeaponId).name
                            }
                            val subtitle = skin?.name ?: "Tactical Gloves"
                            val rarityColor = skin?.rarity?.color ?: SkinCatalog.getGlove(item.skinId).rarity.color
                            Surface(
                                color = TacticalSurfaceGlass,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, if (item.equipped) TacticalGreen else rarityColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .clickable { onPreview(item) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("$title | $subtitle", color = HudTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            "${item.wearLevel.label} (${String.format("%.2f", item.wearFloat)}) • Seed #${item.patternSeed}",
                                            color = HudTextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Surface(
                                        color = if (item.equipped) TacticalGreen else AmberGold,
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier.clickable { onEquip(item) }.padding(horizontal = 2.dp)
                                    ) {
                                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (item.equipped) Icon(Icons.Default.Check, contentDescription = null, tint = TacticalObsidian, modifier = Modifier.size(14.dp))
                                            Text(if (item.equipped) "ON" else "EQUIP", color = TacticalObsidian, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Right transparent 3D drag-to-inspect label
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    Text(
                        "DRAG TO ROTATE 3D MODEL • ${KnifeModel.entries.size} KNIFE SILHOUETTES INCLUDED",
                        color = HudTextSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .background(TacticalSurfaceGlass, RoundedCornerShape(4.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CasesScreen(
    credits: Int,
    lastUnboxed: OwnedCosmetic?,
    onOpenCase: (String) -> OwnedCosmetic?,
    onClearDrop: () -> Unit,
    onEquip: (OwnedCosmetic) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var spinning by remember { mutableStateOf(false) }
    val spinProgress = remember { Animatable(0f) }

    ScreenScaffold(title = "COSMETIC CASES ($credits CR)", onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(SkinCatalog.cases) { c ->
                    Surface(
                        color = TacticalSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .width(235.dp)
                            .border(1.dp, Color(c.accentHex).copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Brush.linearGradient(listOf(Color(c.primaryHex), Color(c.accentHex)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            Text(c.name, color = HudTextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(c.subtitle, color = HudTextSecondary, fontSize = 11.sp)
                            Button(
                                onClick = {
                                    if (!spinning) {
                                        spinning = true
                                        scope.launch {
                                            spinProgress.snapTo(0f)
                                            spinProgress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
                                            onOpenCase(c.id)
                                            spinning = false
                                        }
                                    }
                                },
                                enabled = !spinning && credits >= c.costCredits,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = TacticalObsidian)
                            ) {
                                Text(if (spinning) "OPENING..." else "OPEN • ${c.costCredits} CR", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (lastUnboxed != null) {
                val skin = if (lastUnboxed.itemType == "GLOVE") null else SkinCatalog.getSkin(lastUnboxed.skinId)
                val title = when (lastUnboxed.itemType) {
                    "KNIFE" -> SkinCatalog.getKnife(lastUnboxed.knifeModelId).displayName
                    "GLOVE" -> SkinCatalog.getGlove(lastUnboxed.skinId).name
                    else -> WeaponCatalog.get(lastUnboxed.targetWeaponId).name
                }
                val rColor = skin?.rarity?.color ?: SkinCatalog.getGlove(lastUnboxed.skinId).rarity.color
                Surface(
                    color = TacticalSurface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().border(2.dp, rColor, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("UNBOXED ITEM!", color = rColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("$title | ${skin?.name ?: "Gloves"}", color = HudTextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("${lastUnboxed.wearLevel.label} • Seed #${lastUnboxed.patternSeed}", color = HudTextSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onEquip(lastUnboxed); onClearDrop() }, colors = ButtonDefaults.buttonColors(containerColor = TacticalGreen, contentColor = TacticalObsidian)) {
                                Text("EQUIP", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = onClearDrop) { Text("CLOSE", color = HudTextPrimary) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: GameSettings,
    onUpdate: (GameSettings) -> Unit,
    onBack: () -> Unit
) {
    ScreenScaffold(title = "SETTINGS", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = settings.playerName,
                    onValueChange = { onUpdate(settings.copy(playerName = it.take(18))) },
                    label = { Text("Operator Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Text("GRAPHICS QUALITY (DEFAULT: ULTRA)", color = AmberGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    GraphicsQuality.entries.forEach { q ->
                        val sel = settings.graphicsQuality == q
                        Surface(
                            color = if (sel) AmberGold else TacticalSurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f).height(48.dp).clickable { onUpdate(settings.copy(graphicsQuality = q)) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(q.label.uppercase(), color = if (sel) TacticalObsidian else HudTextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item {
                val scaleLabel = when {
                    settings.playerModelScale <= 0.92f -> "SMALL"
                    settings.playerModelScale >= 1.08f -> "LARGE"
                    else -> "NORMAL"
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("PLAYER MODEL SIZE ($scaleLabel)", color = AmberGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(String.format("%.2fx", settings.playerModelScale), color = HudTextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = settings.playerModelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE),
                        onValueChange = { v ->
                            val snapped = (kotlin.math.round(v * 20f) / 20f).coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
                            onUpdate(settings.copy(playerModelScale = snapped))
                        },
                        valueRange = GameSettings.PLAYER_SCALE_SMALL..GameSettings.PLAYER_SCALE_LARGE,
                        steps = 5,
                        modifier = Modifier.testTag("player_scale_slider"),
                        colors = SliderDefaults.colors(thumbColor = AmberGold, activeTrackColor = AmberGold)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Small (0.85x)" to GameSettings.PLAYER_SCALE_SMALL,
                            "Normal (1.0x)" to GameSettings.PLAYER_SCALE_NORMAL,
                            "Large (1.15x)" to GameSettings.PLAYER_SCALE_LARGE
                        ).forEach { (label, valScale) ->
                            val sel = kotlin.math.abs(settings.playerModelScale - valScale) < 0.03f
                            Surface(
                                color = if (sel) AmberGold else TacticalSurfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("player_scale_${(valScale * 100).toInt()}")
                                    .clickable { onUpdate(settings.copy(playerModelScale = valScale)) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(label, color = if (sel) TacticalObsidian else HudTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Text(
                        "Uniform realistic proportions. Competitive LAN keeps gameplay hitboxes standardized at 1.0x.",
                        color = HudTextSecondary,
                        fontSize = 10.sp
                    )
                }
            }
            item {
                SliderSetting("Touch Aim Sensitivity", settings.touchSensitivity, 0.3f..2.5f) {
                    onUpdate(settings.copy(touchSensitivity = it))
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Gyroscope Aiming", color = HudTextPrimary, fontWeight = FontWeight.Bold)
                    Switch(checked = settings.gyroEnabled, onCheckedChange = { onUpdate(settings.copy(gyroEnabled = it)) })
                }
            }
            if (settings.gyroEnabled) {
                item {
                    SliderSetting("Gyro Sensitivity", settings.gyroSensitivity, 0.4f..3.0f) {
                        onUpdate(settings.copy(gyroSensitivity = it))
                    }
                }
            }
            item {
                SliderSetting("HUD Button Scale", settings.hudScale, 0.8f..1.3f) {
                    onUpdate(settings.copy(hudScale = it))
                }
            }
            item {
                SliderSetting("HUD Opacity", settings.hudOpacity, 0.45f..1.0f) {
                    onUpdate(settings.copy(hudOpacity = it))
                }
            }
            item {
                SliderSetting("SFX Volume", settings.sfxVolume, 0.0f..1.0f) {
                    onUpdate(settings.copy(sfxVolume = it))
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Show FPS Counter", color = HudTextPrimary, fontWeight = FontWeight.Bold)
                    Switch(checked = settings.showFps, onCheckedChange = { onUpdate(settings.copy(showFps = it)) })
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Fire on Target", color = HudTextPrimary, fontWeight = FontWeight.Bold)
                    Switch(checked = settings.autoFire, onCheckedChange = { onUpdate(settings.copy(autoFire = it)) })
                }
            }
        }
    }
}

@Composable
private fun SliderSetting(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = HudTextPrimary, fontSize = 13.sp)
            Text(String.format("%.2f", value), color = AmberGold, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = AmberGold, activeTrackColor = AmberGold)
        )
    }
}

@Composable
private fun ScreenScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalObsidian.copy(alpha = 0.90f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TopBar(title, onBack)
        content()
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TacticalSurface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("screen_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = HudTextPrimary)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = AmberGold)
    }
}
