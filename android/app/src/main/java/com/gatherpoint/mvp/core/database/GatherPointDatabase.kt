package com.gatherpoint.mvp.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "squad_profiles")
data class SquadProfileEntity(
    @PrimaryKey val squadId: String,
    val squadName: String,
    val membersJson: String,
    val createdAt: String,
    val updatedAt: String,
)

@Entity(tableName = "merchant_preferences")
data class MerchantPreferenceEntity(
    @PrimaryKey val poiId: String,
    val poiName: String,
    val categoryGroup: String,
    val verdict: String,
    val note: String? = null,
    val updatedAt: String,
    val city: String? = null,
    val address: String? = null,
    val gcj02Lat: Double? = null,
    val gcj02Lng: Double? = null,
)

@Entity(
    tableName = "party_footprints",
    indices = [Index(value = ["sessionId"], unique = true)],
)
data class PartyFootprintEntity(
    @PrimaryKey val footprintId: String,
    val sessionId: String,
    val title: String,
    val city: String,
    val visitedAt: String,
    val hubName: String,
    val diningPoiId: String,
    val diningPoiName: String,
    val diningGcj02Lat: Double,
    val diningGcj02Lng: Double,
    val afterPoiId: String? = null,
    val afterPoiName: String? = null,
    val planSummaryJson: String,
    val participantsJson: String,
    val attendedMembersJson: String,
    val budgetPerPerson: Double? = null,
    val actualCostPerPerson: Double? = null,
    val photoUrisJson: String,
    val ratingLevel: String? = null,
    val summaryNote: String? = null,
    val createdAt: String,
)

@Entity(tableName = "local_sessions")
data class LocalSessionEntity(
    @PrimaryKey val sessionId: String,
    val shareCode: String,
    val joinUrl: String,
    val organizerToken: String,
    val title: String,
    val city: String,
    val targetTime: String,
    val timeSlot: String,
    val mode: String,
    val status: String,
    val lastOpenedAt: String,
    val createdAt: String,
    val updatedAt: String,
    val myNickname: String? = null,
    val expectedParticipants: Int? = null,
)

@Entity(tableName = "confirmed_plan_snapshots")
data class ConfirmedPlanSnapshotEntity(
    @PrimaryKey val sessionId: String,
    val planId: String,
    val title: String,
    val city: String,
    val targetTime: String,
    val hubName: String,
    val hubGcj02Lat: Double,
    val hubGcj02Lng: Double,
    val weatherSummary: String? = null,
    val weatherIsRainy: Boolean = false,
    val diningPoiJson: String,
    val afterPoiJson: String? = null,
    val sameMallComplex: Boolean = false,
    val walkSecondsBetween: Int? = null,
    val totalCostEstimate: Double? = null,
    val costCompleteFlag: Boolean = false,
    val matchScore: Double? = null,
    val memberCommutesJson: String,
    val explainReasonsJson: String,
    val savedAt: String,
)

@Entity(tableName = "travel_briefing_cache")
data class TravelBriefingCacheEntity(
    @PrimaryKey val cacheKey: String,
    val payloadJson: String,
    val cachedAt: String,
    val isStale: Boolean = false,
)

@Dao
interface GatherPointDao {

    // Squad profiles (local-only)
    @Query("SELECT * FROM squad_profiles ORDER BY updatedAt DESC")
    fun observeSquads(): Flow<List<SquadProfileEntity>>

    @Query("SELECT * FROM squad_profiles WHERE squadId = :squadId LIMIT 1")
    suspend fun getSquad(squadId: String): SquadProfileEntity?

    @Upsert
    suspend fun upsertSquad(entity: SquadProfileEntity)

    @Query("DELETE FROM squad_profiles WHERE squadId = :squadId")
    suspend fun deleteSquad(squadId: String)

    // Merchant preferences (local-only WHITELIST / BLACKLIST)
    @Query("SELECT * FROM merchant_preferences ORDER BY updatedAt DESC")
    fun observeMerchantPreferences(): Flow<List<MerchantPreferenceEntity>>

    @Query("SELECT * FROM merchant_preferences ORDER BY updatedAt DESC")
    suspend fun getMerchantPreferences(): List<MerchantPreferenceEntity>

    @Query("SELECT * FROM merchant_preferences WHERE verdict = :verdict ORDER BY updatedAt DESC")
    suspend fun getMerchantPreferencesByVerdict(verdict: String): List<MerchantPreferenceEntity>

    @Upsert
    suspend fun upsertMerchantPreference(entity: MerchantPreferenceEntity)

    @Query("DELETE FROM merchant_preferences WHERE poiId = :poiId")
    suspend fun deleteMerchantPreference(poiId: String)

    // Party footprints (local-only; photos never leave device)
    @Query("SELECT * FROM party_footprints ORDER BY visitedAt DESC, createdAt DESC")
    fun observeFootprints(): Flow<List<PartyFootprintEntity>>

    @Query("SELECT * FROM party_footprints WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getFootprintBySessionId(sessionId: String): PartyFootprintEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFootprintIgnore(entity: PartyFootprintEntity): Long

    @Upsert
    suspend fun upsertFootprint(entity: PartyFootprintEntity)

    @Transaction
    suspend fun upsertFootprintIfAbsent(entity: PartyFootprintEntity): Boolean {
        return insertFootprintIgnore(entity) != -1L
    }

    @Query(
        """
        UPDATE party_footprints
        SET attendedMembersJson = :attendedMembersJson,
            actualCostPerPerson = :actualCostPerPerson,
            photoUrisJson = :photoUrisJson,
            ratingLevel = :ratingLevel,
            summaryNote = :summaryNote
        WHERE footprintId = :footprintId
        """,
    )
    suspend fun updateFootprintDetails(
        footprintId: String,
        attendedMembersJson: String,
        actualCostPerPerson: Double?,
        photoUrisJson: String,
        ratingLevel: String?,
        summaryNote: String?,
    )

    @Query("DELETE FROM party_footprints WHERE footprintId = :footprintId")
    suspend fun deleteFootprint(footprintId: String)

    // Local sessions (multi-session registry ordered by most recently opened)
    @Query("SELECT * FROM local_sessions ORDER BY lastOpenedAt DESC")
    fun observeLocalSessions(): Flow<List<LocalSessionEntity>>

    @Query("SELECT * FROM local_sessions ORDER BY lastOpenedAt DESC")
    suspend fun getLocalSessions(): List<LocalSessionEntity>

    @Query("SELECT * FROM local_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getLocalSession(sessionId: String): LocalSessionEntity?

    @Upsert
    suspend fun upsertLocalSession(entity: LocalSessionEntity)

    @Query(
        """
        UPDATE local_sessions
        SET status = :status,
            updatedAt = :updatedAt
        WHERE sessionId = :sessionId
        """,
    )
    suspend fun updateLocalSessionStatus(
        sessionId: String,
        status: String,
        updatedAt: String,
    )

    @Query(
        """
        UPDATE local_sessions
        SET lastOpenedAt = :lastOpenedAt,
            updatedAt = :updatedAt
        WHERE sessionId = :sessionId
        """,
    )
    suspend fun touchLocalSession(
        sessionId: String,
        lastOpenedAt: String,
        updatedAt: String,
    )

    @Query(
        """
        UPDATE local_sessions
        SET myNickname = :myNickname,
            updatedAt = :updatedAt
        WHERE sessionId = :sessionId
        """,
    )
    suspend fun updateLocalSessionMyNickname(
        sessionId: String,
        myNickname: String?,
        updatedAt: String,
    )

    @Query("DELETE FROM local_sessions WHERE sessionId = :sessionId")
    suspend fun deleteLocalSession(sessionId: String)

    // Confirmed plan snapshots (offline viewing & 12h auto-archive source)
    @Query("SELECT * FROM confirmed_plan_snapshots WHERE sessionId = :sessionId LIMIT 1")
    fun observeConfirmedSnapshot(sessionId: String): Flow<ConfirmedPlanSnapshotEntity?>

    @Query("SELECT * FROM confirmed_plan_snapshots WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getConfirmedSnapshot(sessionId: String): ConfirmedPlanSnapshotEntity?

    @Query("SELECT * FROM confirmed_plan_snapshots ORDER BY savedAt DESC")
    fun observeAllConfirmedSnapshots(): Flow<List<ConfirmedPlanSnapshotEntity>>

    @Query("SELECT * FROM confirmed_plan_snapshots ORDER BY savedAt DESC")
    suspend fun getAllConfirmedSnapshots(): List<ConfirmedPlanSnapshotEntity>

    @Upsert
    suspend fun upsertConfirmedSnapshot(entity: ConfirmedPlanSnapshotEntity)

    @Query("DELETE FROM confirmed_plan_snapshots WHERE sessionId = :sessionId")
    suspend fun deleteConfirmedSnapshot(sessionId: String)

    // Travel briefing cache (Tab 1 real cached fallback)
    @Query("SELECT * FROM travel_briefing_cache WHERE cacheKey = :cacheKey LIMIT 1")
    fun observeTravelBriefing(cacheKey: String): Flow<TravelBriefingCacheEntity?>

    @Query("SELECT * FROM travel_briefing_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getLatestTravelBriefing(cacheKey: String): TravelBriefingCacheEntity?

    @Query("SELECT * FROM travel_briefing_cache ORDER BY cachedAt DESC LIMIT 1")
    suspend fun getMostRecentTravelBriefing(): TravelBriefingCacheEntity?

    @Upsert
    suspend fun upsertTravelBriefing(entity: TravelBriefingCacheEntity)

    @Query("UPDATE travel_briefing_cache SET isStale = :isStale WHERE cacheKey = :cacheKey")
    suspend fun markTravelBriefingStale(cacheKey: String, isStale: Boolean)

    @Query("DELETE FROM travel_briefing_cache WHERE cacheKey = :cacheKey")
    suspend fun deleteTravelBriefing(cacheKey: String)
}

@Database(
    entities = [
        SquadProfileEntity::class,
        MerchantPreferenceEntity::class,
        PartyFootprintEntity::class,
        LocalSessionEntity::class,
        ConfirmedPlanSnapshotEntity::class,
        TravelBriefingCacheEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class GatherPointDatabase : RoomDatabase() {
    abstract fun gatherPointDao(): GatherPointDao

    companion object {
        private const val DATABASE_NAME = "gatherpoint_local.db"

        val MIGRATION_1_2_STATEMENTS: List<String> = listOf(
            "ALTER TABLE merchant_preferences ADD COLUMN city TEXT",
            "ALTER TABLE merchant_preferences ADD COLUMN address TEXT",
            "ALTER TABLE merchant_preferences ADD COLUMN gcj02Lat REAL",
            "ALTER TABLE merchant_preferences ADD COLUMN gcj02Lng REAL",
            "ALTER TABLE local_sessions ADD COLUMN myNickname TEXT",
        )

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2_STATEMENTS.forEach { sql ->
                    db.execSQL(sql)
                }
            }
        }

        val MIGRATION_2_3_STATEMENTS: List<String> = listOf(
            "ALTER TABLE local_sessions ADD COLUMN expectedParticipants INTEGER",
        )

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_STATEMENTS.forEach { sql ->
                    db.execSQL(sql)
                }
            }
        }

        @Volatile
        private var instance: GatherPointDatabase? = null

        fun getInstance(context: Context): GatherPointDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GatherPointDatabase::class.java,
                    DATABASE_NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
