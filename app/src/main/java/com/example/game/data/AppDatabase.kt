package com.example.game.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.game.core.GameSettings
import com.example.game.core.GraphicsQuality
import com.example.game.weapons.OwnedCosmetic
import com.example.game.weapons.SkinCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "owned_cosmetics")
data class CosmeticEntity(
    @PrimaryKey val uid: String,
    val itemType: String,
    val targetWeaponId: String,
    val skinId: String,
    val knifeModelId: String,
    val wearFloat: Float,
    val patternSeed: Int,
    val equipped: Boolean
) {
    fun toModel(): OwnedCosmetic = OwnedCosmetic(
        uid = uid,
        itemType = itemType,
        targetWeaponId = targetWeaponId,
        skinId = skinId,
        knifeModelId = knifeModelId,
        wearFloat = wearFloat,
        patternSeed = patternSeed,
        equipped = equipped
    )

    companion object {
        fun fromModel(m: OwnedCosmetic): CosmeticEntity = CosmeticEntity(
            uid = m.uid,
            itemType = m.itemType,
            targetWeaponId = m.targetWeaponId,
            skinId = m.skinId,
            knifeModelId = m.knifeModelId,
            wearFloat = m.wearFloat,
            patternSeed = m.patternSeed,
            equipped = m.equipped
        )
    }
}

@Entity(tableName = "player_profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val playerName: String = "Operator",
    val credits: Int = 1500,
    val matchesPlayed: Int = 0,
    val matchesWon: Int = 0,
    val totalKills: Int = 0,
    val totalDeaths: Int = 0,
    val totalHeadshots: Int = 0,
    val totalMvps: Int = 0,
    val graphicsQuality: String = GraphicsQuality.ULTRA.name,
    val touchSensitivity: Float = 1.0f,
    val gyroEnabled: Boolean = false,
    val gyroSensitivity: Float = 1.1f,
    val hudScale: Float = 1.0f,
    val hudOpacity: Float = 0.88f,
    val masterVolume: Float = 0.85f,
    val sfxVolume: Float = 0.9f,
    val crosshairColorIdx: Int = 0,
    val crosshairGap: Float = 5f,
    val crosshairLength: Float = 8f,
    val autoFire: Boolean = false,
    val showFps: Boolean = true,
    val leftHandedHud: Boolean = false,
    val roundsToWin: Int = 8,
    val playerModelScale: Float = 1.0f
) {
    fun toSettings(): GameSettings {
        val gq = runCatching { GraphicsQuality.valueOf(graphicsQuality) }
            .getOrDefault(GraphicsQuality.ULTRA)
        return GameSettings(
            playerName = playerName,
            graphicsQuality = gq,
            touchSensitivity = touchSensitivity,
            gyroEnabled = gyroEnabled,
            gyroSensitivity = gyroSensitivity,
            hudScale = hudScale,
            hudOpacity = hudOpacity,
            masterVolume = masterVolume,
            sfxVolume = sfxVolume,
            crosshairColorIdx = crosshairColorIdx,
            crosshairGap = crosshairGap,
            crosshairLength = crosshairLength,
            autoFire = autoFire,
            showFps = showFps,
            leftHandedHud = leftHandedHud,
            roundsToWin = roundsToWin,
            playerModelScale = playerModelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
        )
    }
}

@Dao
interface GameDao {
    @Query("SELECT * FROM owned_cosmetics")
    fun observeCosmetics(): Flow<List<CosmeticEntity>>

    @Query("SELECT COUNT(*) FROM owned_cosmetics")
    suspend fun cosmeticCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCosmetic(entity: CosmeticEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCosmetics(entities: List<CosmeticEntity>)

    @Query("UPDATE owned_cosmetics SET equipped = 0 WHERE itemType = :itemType AND targetWeaponId = :targetWeaponId")
    suspend fun clearEquipped(itemType: String, targetWeaponId: String)

    @Query("UPDATE owned_cosmetics SET equipped = 1 WHERE uid = :uid")
    suspend fun markEquipped(uid: String)

    @Query("SELECT * FROM player_profile WHERE id = 1")
    fun observeProfile(): Flow<ProfileEntity?>

    @Query("SELECT * FROM player_profile WHERE id = 1")
    suspend fun getProfileOnce(): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: ProfileEntity)
}

@Database(
    entities = [CosmeticEntity::class, ProfileEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "cs2_mobile.db"
            ).fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}

class GameRepository(private val dao: GameDao) {
    val cosmeticsFlow: Flow<List<OwnedCosmetic>> = dao.observeCosmetics().map { list ->
        list.map { it.toModel() }
    }

    val profileFlow: Flow<ProfileEntity> = dao.observeProfile().map { it ?: ProfileEntity() }

    suspend fun ensureSeeded() {
        if (dao.getProfileOnce() == null) {
            dao.upsertProfile(ProfileEntity())
        }
        if (dao.cosmeticCount() == 0) {
            dao.insertCosmetics(SkinCatalog.starterInventory().map { CosmeticEntity.fromModel(it) })
        }
    }

    suspend fun saveSettings(settings: GameSettings) {
        val current = dao.getProfileOnce() ?: ProfileEntity()
        dao.upsertProfile(
            current.copy(
                playerName = settings.playerName,
                graphicsQuality = settings.graphicsQuality.name,
                touchSensitivity = settings.touchSensitivity,
                gyroEnabled = settings.gyroEnabled,
                gyroSensitivity = settings.gyroSensitivity,
                hudScale = settings.hudScale,
                hudOpacity = settings.hudOpacity,
                masterVolume = settings.masterVolume,
                sfxVolume = settings.sfxVolume,
                crosshairColorIdx = settings.crosshairColorIdx,
                crosshairGap = settings.crosshairGap,
                crosshairLength = settings.crosshairLength,
                autoFire = settings.autoFire,
                showFps = settings.showFps,
                leftHandedHud = settings.leftHandedHud,
                roundsToWin = settings.roundsToWin,
                playerModelScale = settings.playerModelScale.coerceIn(GameSettings.PLAYER_SCALE_SMALL, GameSettings.PLAYER_SCALE_LARGE)
            )
        )
    }

    suspend fun addCredits(delta: Int) {
        val current = dao.getProfileOnce() ?: ProfileEntity()
        dao.upsertProfile(current.copy(credits = (current.credits + delta).coerceAtLeast(0)))
    }

    suspend fun recordMatchStats(won: Boolean, kills: Int, deaths: Int, headshots: Int, mvps: Int, creditReward: Int) {
        val current = dao.getProfileOnce() ?: ProfileEntity()
        dao.upsertProfile(
            current.copy(
                credits = current.credits + creditReward,
                matchesPlayed = current.matchesPlayed + 1,
                matchesWon = current.matchesWon + if (won) 1 else 0,
                totalKills = current.totalKills + kills,
                totalDeaths = current.totalDeaths + deaths,
                totalHeadshots = current.totalHeadshots + headshots,
                totalMvps = current.totalMvps + mvps
            )
        )
    }

    suspend fun addCosmetic(item: OwnedCosmetic) {
        dao.insertCosmetic(CosmeticEntity.fromModel(item))
    }

    suspend fun equipCosmetic(item: OwnedCosmetic) {
        dao.clearEquipped(item.itemType, item.targetWeaponId)
        dao.markEquipped(item.uid)
    }
}
