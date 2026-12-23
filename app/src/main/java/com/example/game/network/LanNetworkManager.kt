package com.example.game.network

import android.util.Log
import com.example.game.core.BombState
import com.example.game.core.GameSettings
import com.example.game.core.Team
import com.example.game.core.Vec3
import com.example.game.engine.CharacterAnimState
import com.example.game.sim.GameSimulation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

data class LanRoomInfo(
    val roomName: String,
    val hostIp: String,
    val playerCount: Int,
    val maxPlayers: Int = 10
)

data class LanPlayer(
    val id: Int,
    val name: String,
    val team: Team,
    val ip: String = ""
)

data class LanUiState(
    val isHost: Boolean = false,
    val isConnected: Boolean = false,
    val localIp: String = "0.0.0.0",
    val roomName: String = "Dust II LAN Room",
    val hostIp: String = "",
    val players: List<LanPlayer> = emptyList(),
    val discoveredRooms: List<LanRoomInfo> = emptyList(),
    val statusMessage: String = "Ready — same Wi-Fi or Hotspot required",
    val matchStarted: Boolean = false
)

/**
 * Host-authoritative Local Wi-Fi / Mobile Hotspot LAN multiplayer manager.
 * - UDP port 27017: Broadcast room discovery
 * - TCP port 27015: Lobby join, team changes, start match
 * - UDP port 27016: 20Hz position/yaw/weapon/health/bomb/round state sync (up to 10 players)
 */
class LanNetworkManager(private val sim: GameSimulation) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var discoverySocket: DatagramSocket? = null
    private var syncSocket: DatagramSocket? = null
    private var jobs = mutableListOf<Job>()

    private val _state = MutableStateFlow(LanUiState(localIp = findLocalIp()))
    val state: StateFlow<LanUiState> = _state.asStateFlow()

    private val clientWriters = mutableMapOf<Int, PrintWriter>()
    private val clientAddresses = mutableMapOf<Int, InetAddress>()
    private var nextPlayerId = 1
    var localPlayerId = 0

    fun refreshLocalIp() {
        _state.value = _state.value.copy(localIp = findLocalIp())
    }

    fun startDiscoveryListener() {
        jobs.add(scope.launch {
            runCatching {
                val sock = DatagramSocket(DISCOVERY_PORT)
                sock.broadcast = true
                discoverySocket = sock
                val buf = ByteArray(1024)
                while (isActive) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val msg = String(pkt.data, 0, pkt.length)
                    if (msg.startsWith("CS2ROOM:")) {
                        val parts = msg.removePrefix("CS2ROOM:").split("|")
                        if (parts.size >= 3) {
                            val room = LanRoomInfo(parts[0], parts[1], parts[2].toIntOrNull() ?: 1)
                            val existing = _state.value.discoveredRooms.filter { it.hostIp != room.hostIp }
                            _state.value = _state.value.copy(discoveredRooms = existing + room)
                        }
                    }
                }
            }
        })
    }

    fun hostRoom(roomName: String, hostName: String, hostTeam: Team) {
        stopAll()
        val ip = findLocalIp()
        localPlayerId = 0
        nextPlayerId = 1
        val hostPlayer = LanPlayer(0, hostName.ifBlank { "Host" }, hostTeam, ip)
        _state.value = LanUiState(
            isHost = true,
            isConnected = true,
            localIp = ip,
            roomName = roomName.ifBlank { "Dust II Server" },
            hostIp = ip,
            players = listOf(hostPlayer),
            statusMessage = "Hosting on $ip — share IP or wait for LAN discovery"
        )

        // TCP Lobby server
        jobs.add(scope.launch {
            runCatching {
                val srv = ServerSocket(TCP_PORT)
                serverSocket = srv
                while (isActive) {
                    val client = srv.accept()
                    handleClientConnection(client)
                }
            }.onFailure { e ->
                Log.w("LanNet", "Host TCP error: ${e.message}")
            }
        })

        // UDP Room beacon every 1.2s
        jobs.add(scope.launch {
            runCatching {
                val sock = DatagramSocket()
                sock.broadcast = true
                while (isActive) {
                    val payload = "CS2ROOM:${_state.value.roomName}|$ip|${_state.value.players.size}".toByteArray()
                    val bcast = InetAddress.getByName("255.255.255.255")
                    sock.send(DatagramPacket(payload, payload.size, bcast, DISCOVERY_PORT))
                    delay(1200)
                }
                sock.close()
            }
        })
    }

    private fun handleClientConnection(socket: Socket) {
        scope.launch {
            var assignedId = -1
            runCatching {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val writer = PrintWriter(socket.getOutputStream(), true)
                val firstLine = reader.readLine() ?: return@launch
                val joinObj = JSONObject(firstLine)
                if (joinObj.optString("type") == "JOIN" && _state.value.players.size < 10) {
                    assignedId = nextPlayerId++
                    val pName = joinObj.optString("name", "Player $assignedId")
                    val pTeam = if (joinObj.optString("team") == "CT") Team.CT else Team.T
                    clientWriters[assignedId] = writer
                    clientAddresses[assignedId] = socket.inetAddress

                    val updated = _state.value.players + LanPlayer(assignedId, pName, pTeam, socket.inetAddress.hostAddress ?: "")
                    _state.value = _state.value.copy(players = updated)
                    writer.println(JSONObject().put("type", "WELCOME").put("id", assignedId).toString())
                    broadcastLobby()
                }
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val msg = JSONObject(line)
                    if (msg.optString("type") == "TEAM" && assignedId >= 0) {
                        val newTeam = if (msg.optString("team") == "CT") Team.CT else Team.T
                        val updated = _state.value.players.map { if (it.id == assignedId) it.copy(team = newTeam) else it }
                        _state.value = _state.value.copy(players = updated)
                        broadcastLobby()
                    }
                }
            }
            if (assignedId >= 0) {
                clientWriters.remove(assignedId)
                clientAddresses.remove(assignedId)
                val updated = _state.value.players.filterNot { it.id == assignedId }
                _state.value = _state.value.copy(players = updated)
                broadcastLobby()
            }
            runCatching { socket.close() }
        }
    }

    fun joinRoom(hostIp: String, playerName: String, team: Team) {
        stopAll()
        _state.value = _state.value.copy(
            isHost = false,
            hostIp = hostIp,
            statusMessage = "Connecting to $hostIp..."
        )
        jobs.add(scope.launch {
            runCatching {
                val sock = Socket(hostIp.trim(), TCP_PORT)
                val writer = PrintWriter(sock.getOutputStream(), true)
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                clientWriters[-1] = writer
                writer.println(
                    JSONObject()
                        .put("type", "JOIN")
                        .put("name", playerName.ifBlank { "Player" })
                        .put("team", team.name)
                        .toString()
                )
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val msg = JSONObject(line)
                    when (msg.optString("type")) {
                        "WELCOME" -> {
                            localPlayerId = msg.optInt("id", 1)
                            _state.value = _state.value.copy(isConnected = true, statusMessage = "Connected to $hostIp")
                        }
                        "LOBBY" -> {
                            val arr = msg.getJSONArray("players")
                            val plist = mutableListOf<LanPlayer>()
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                plist.add(LanPlayer(o.getInt("id"), o.getString("name"), Team.valueOf(o.getString("team"))))
                            }
                            _state.value = _state.value.copy(players = plist)
                        }
                        "START" -> {
                            val list = _state.value.players
                            val me = list.find { it.id == localPlayerId }
                            if (me != null) {
                                sim.startLanMatch(
                                    isHost = false,
                                    localId = localPlayerId,
                                    localName = me.name,
                                    localTeam = me.team,
                                    peers = list.map { Triple(it.id, it.name, it.team) }
                                )
                                _state.value = _state.value.copy(matchStarted = true)
                                startUdpSyncLoop(isHost = false, hostAddr = InetAddress.getByName(hostIp.trim()))
                            }
                        }
                    }
                }
            }.onFailure { e ->
                _state.value = _state.value.copy(isConnected = false, statusMessage = "Connection failed: ${e.message}")
            }
        })
    }

    fun switchLocalTeam(team: Team) {
        if (_state.value.isHost) {
            val updated = _state.value.players.map { if (it.id == 0) it.copy(team = team) else it }
            _state.value = _state.value.copy(players = updated)
            broadcastLobby()
        } else {
            scope.launch {
                clientWriters[-1]?.println(JSONObject().put("type", "TEAM").put("team", team.name).toString())
            }
        }
    }

    fun startLanMatchAsHost() {
        if (!_state.value.isHost) return
        val list = _state.value.players
        val host = list.firstOrNull() ?: return
        sim.startLanMatch(
            isHost = true,
            localId = 0,
            localName = host.name,
            localTeam = host.team,
            peers = list.map { Triple(it.id, it.name, it.team) }
        )
        broadcastTcp(JSONObject().put("type", "START").toString())
        _state.value = _state.value.copy(matchStarted = true)
        startUdpSyncLoop(isHost = true, hostAddr = null)
    }

    private fun startUdpSyncLoop(isHost: Boolean, hostAddr: InetAddress?) {
        jobs.add(scope.launch {
            runCatching {
                val sock = DatagramSocket(UDP_SYNC_PORT)
                syncSocket = sock
                // Receiver loop
                launch {
                    val buf = ByteArray(4096)
                    while (isActive) {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val json = JSONObject(String(pkt.data, 0, pkt.length))
                        applyUdpPacket(json, isHost)
                    }
                }
                // Sender loop @ ~20Hz
                while (isActive) {
                    if (isHost) {
                        val actorsArr = JSONArray()
                        for (a in sim.getActorsCopy()) {
                            actorsArr.put(encodeActorState(a, includeHostFields = true))
                        }
                        val snap = JSONObject()
                            .put("t", "SNAP")
                            .put("cs", sim.ctScore)
                            .put("ts", sim.tScore)
                            .put("bs", sim.bombState.name)
                            .put("a", actorsArr)
                            .toString()
                            .toByteArray()
                        for (addr in clientAddresses.values) {
                            sock.send(DatagramPacket(snap, snap.size, addr, UDP_SYNC_PORT))
                        }
                    } else if (hostAddr != null) {
                        val me = sim.localActor()
                        if (me != null) {
                            val upd = encodeActorState(me, includeHostFields = false)
                                .put("t", "PLR")
                                .toString()
                                .toByteArray()
                            sock.send(DatagramPacket(upd, upd.size, hostAddr, UDP_SYNC_PORT))
                        }
                    }
                    delay(50)
                }
            }
        })
    }

    internal fun encodeActorState(a: com.example.game.sim.Actor, includeHostFields: Boolean): JSONObject {
        val obj = JSONObject()
            .put("i", a.id)
            .put("x", a.pos.x.toDouble())
            .put("y", a.pos.y.toDouble())
            .put("z", a.pos.z.toDouble())
            .put("yw", a.yaw.toDouble())
            .put("pt", a.pitch.toDouble())
            .put("w", a.activeWeaponId)
            .put("an", a.animState.clipName)
            .put("cr", a.crouched)
            .put("pl", a.isPlanting)
            .put("df", a.isDefusing)
            .put("v", a.modelVariantIdx)
            .put("sc", a.clampedModelScale().toDouble())
        if (includeHostFields) {
            obj.put("hp", a.hp).put("al", a.alive)
        }
        return obj
    }

    internal fun applyUdpPacket(json: JSONObject, isHost: Boolean) {
        when (json.optString("t")) {
            "PLR" -> if (isHost) {
                val id = json.getInt("i")
                sim.actors.find { it.id == id }?.let { a ->
                    val nx = json.getDouble("x").toFloat()
                    val ny = json.getDouble("y").toFloat()
                    val nz = json.getDouble("z").toFloat()
                    a.remoteTargetPos = Vec3(nx, ny, nz)
                    a.remoteTargetYaw = json.getDouble("yw").toFloat()
                    a.pitch = json.getDouble("pt").toFloat()
                    a.activeWeaponId = json.optString("w", a.activeWeaponId)
                    a.crouched = json.optBoolean("cr", a.crouched)
                    a.isPlanting = json.optBoolean("pl", false)
                    a.isDefusing = json.optBoolean("df", false)
                    a.modelVariantIdx = json.optInt("v", a.modelVariantIdx).mod(3)
                    a.modelScale = json.optDouble("sc", a.modelScale.toDouble()).toFloat()
                        .coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
                    a.transitionAnimState(CharacterAnimState.fromClipOrDefault(json.optString("an", "idle")))
                }
            }
            "SNAP" -> if (!isHost) {
                sim.ctScore = json.optInt("cs", sim.ctScore)
                sim.tScore = json.optInt("ts", sim.tScore)
                runCatching { sim.bombState = BombState.valueOf(json.optString("bs", sim.bombState.name)) }
                val arr = json.optJSONArray("a") ?: return
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getInt("i")
                    if (id == localPlayerId) continue
                    sim.actors.find { it.id == id }?.let { a ->
                        val nx = o.getDouble("x").toFloat()
                        val ny = o.getDouble("y").toFloat()
                        val nz = o.getDouble("z").toFloat()
                        a.remoteTargetPos = Vec3(nx, ny, nz)
                        a.remoteTargetYaw = o.getDouble("yw").toFloat()
                        a.pitch = o.getDouble("pt").toFloat()
                        a.hp = o.optInt("hp", a.hp)
                        val nowAlive = o.optBoolean("al", a.alive)
                        if (a.alive && !nowAlive) {
                            a.deathTimer = 0f
                        }
                        a.alive = nowAlive
                        a.activeWeaponId = o.optString("w", a.activeWeaponId)
                        a.crouched = o.optBoolean("cr", a.crouched)
                        a.isPlanting = o.optBoolean("pl", false)
                        a.isDefusing = o.optBoolean("df", false)
                        a.modelVariantIdx = o.optInt("v", a.modelVariantIdx).mod(3)
                        a.modelScale = o.optDouble("sc", a.modelScale.toDouble()).toFloat()
                            .coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
                        val remoteAnim = if (!a.alive) CharacterAnimState.DEATH
                            else CharacterAnimState.fromClipOrDefault(o.optString("an", "idle"))
                        a.transitionAnimState(remoteAnim)
                    }
                }
            }
        }
    }

    private fun broadcastLobby() {
        val arr = JSONArray()
        for (p in _state.value.players) {
            arr.put(JSONObject().put("id", p.id).put("name", p.name).put("team", p.team.name))
        }
        broadcastTcp(JSONObject().put("type", "LOBBY").put("players", arr).toString())
    }

    private fun broadcastTcp(json: String) {
        scope.launch {
            clientWriters.values.forEach { w -> runCatching { w.println(json) } }
        }
    }

    fun stopAll() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        runCatching { serverSocket?.close() }
        runCatching { discoverySocket?.close() }
        runCatching { syncSocket?.close() }
        serverSocket = null; discoverySocket = null; syncSocket = null
        clientWriters.clear(); clientAddresses.clear()
        _state.value = _state.value.copy(isConnected = false, matchStarted = false)
    }

    private fun findLocalIp(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress ?: "192.168.43.1"
        }.getOrDefault("192.168.43.1")
    }

    companion object {
        const val TCP_PORT = 27015
        const val UDP_SYNC_PORT = 27016
        const val DISCOVERY_PORT = 27017
    }
}
