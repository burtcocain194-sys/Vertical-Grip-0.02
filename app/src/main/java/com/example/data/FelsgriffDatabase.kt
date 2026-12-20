package com.example.data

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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.model.CareerCatalog
import com.example.model.CharacterSkills
import com.example.model.SkillType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "route_records")
data class RouteRecord(
    @PrimaryKey val routeId: String,
    val bestTimeMs: Long? = null,
    val bestFalls: Int? = null,
    val completedCount: Int = 0,
    val totalAttempts: Int = 0
)

@Entity(tableName = "career_characters")
data class CareerCharacterEntity(
    @PrimaryKey val characterId: String,
    val unlockedLevel: Int = 1,
    val completedLevels: Int = 0,
    val ausdauer: Float = 18f,
    val kraft: Float = 18f,
    val gelenkigkeit: Float = 18f,
    val mut: Float = 18f,
    val balance: Float = 18f,
    val griffkraft: Float = 18f,
    val konzentration: Float = 18f,
    val gewicht: Float = 26f,
    val vorstiegUnlocked: Boolean = false,
    val belayExamPassed: Boolean = false,
    val leadClipExamPassed: Boolean = false,
    val isActive: Boolean = false
) {
    fun toSkills(): CharacterSkills = CharacterSkills(
        ausdauer = ausdauer,
        kraft = kraft,
        gelenkigkeit = gelenkigkeit,
        mut = mut,
        balance = balance,
        griffkraft = griffkraft,
        konzentration = konzentration,
        gewicht = gewicht
    )
}

@Dao
interface RouteRecordDao {
    @Query("SELECT * FROM route_records")
    fun observeAll(): Flow<List<RouteRecord>>

    @Query("SELECT * FROM route_records WHERE routeId = :routeId LIMIT 1")
    suspend fun getByRouteId(routeId: String): RouteRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: RouteRecord)
}

@Dao
interface CareerDao {
    @Query("SELECT * FROM career_characters")
    fun observeAll(): Flow<List<CareerCharacterEntity>>

    @Query("SELECT * FROM career_characters WHERE characterId = :id LIMIT 1")
    suspend fun getById(id: String): CareerCharacterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CareerCharacterEntity)

    @Query("UPDATE career_characters SET isActive = (characterId = :activeId)")
    suspend fun setActive(activeId: String)
}

@Database(
    entities = [RouteRecord::class, CareerCharacterEntity::class],
    version = 4,
    exportSchema = false
)
abstract class FelsgriffDatabase : RoomDatabase() {
    abstract fun routeRecordDao(): RouteRecordDao
    abstract fun careerDao(): CareerDao

    companion object {
        @Volatile
        private var INSTANCE: FelsgriffDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS career_characters (
                        characterId TEXT NOT NULL PRIMARY KEY,
                        unlockedLevel INTEGER NOT NULL,
                        completedLevels INTEGER NOT NULL,
                        ausdauer REAL NOT NULL,
                        kraft REAL NOT NULL,
                        gelenkigkeit REAL NOT NULL,
                        mut REAL NOT NULL,
                        balance REAL NOT NULL,
                        griffkraft REAL NOT NULL,
                        konzentration REAL NOT NULL,
                        isActive INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE career_characters ADD COLUMN gewicht REAL NOT NULL DEFAULT 26.0")
                db.execSQL("ALTER TABLE career_characters ADD COLUMN vorstiegUnlocked INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE career_characters ADD COLUMN belayExamPassed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE career_characters ADD COLUMN leadClipExamPassed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE career_characters SET belayExamPassed = vorstiegUnlocked, leadClipExamPassed = vorstiegUnlocked")
            }
        }

        fun getInstance(context: Context): FelsgriffDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FelsgriffDatabase::class.java,
                    "felsgriff_logbook.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}

class RouteProgressRepository(private val dao: RouteRecordDao) {
    val allRecords: Flow<List<RouteRecord>> = dao.observeAll()

    suspend fun recordAttempt(routeId: String) {
        val existing = dao.getByRouteId(routeId) ?: RouteRecord(routeId = routeId)
        dao.upsert(existing.copy(totalAttempts = existing.totalAttempts + 1))
    }

    suspend fun recordSummit(routeId: String, timeMs: Long, falls: Int): Boolean {
        val existing = dao.getByRouteId(routeId) ?: RouteRecord(routeId = routeId)
        val isNewBest = existing.bestTimeMs == null || timeMs < existing.bestTimeMs
        val updatedBestFalls = when {
            existing.bestFalls == null -> falls
            falls < existing.bestFalls -> falls
            else -> existing.bestFalls
        }
        dao.upsert(
            existing.copy(
                bestTimeMs = if (isNewBest) timeMs else existing.bestTimeMs,
                bestFalls = updatedBestFalls,
                completedCount = existing.completedCount + 1
            )
        )
        return isNewBest
    }
}

class CareerRepository(private val dao: CareerDao) {
    val allCharacters: Flow<List<CareerCharacterEntity>> = dao.observeAll()

    private fun defaultEntity(characterId: String, active: Boolean = false): CareerCharacterEntity {
        val base = CareerCatalog.characterById(characterId).baseSkills
        return CareerCharacterEntity(
            characterId = characterId,
            unlockedLevel = 1,
            completedLevels = 0,
            ausdauer = base.ausdauer,
            kraft = base.kraft,
            gelenkigkeit = base.gelenkigkeit,
            mut = base.mut,
            balance = base.balance,
            griffkraft = base.griffkraft,
            konzentration = base.konzentration,
            gewicht = base.gewicht,
            vorstiegUnlocked = false,
            isActive = active
        )
    }

    suspend fun selectCharacter(characterId: String): CareerCharacterEntity {
        val existing = dao.getById(characterId) ?: defaultEntity(characterId, active = true)
        dao.upsert(existing.copy(isActive = true))
        dao.setActive(characterId)
        return existing.copy(isActive = true)
    }

    suspend fun completeCareerLevel(characterId: String, levelNumber: Int): CareerCharacterEntity {
        val existing = dao.getById(characterId) ?: defaultEntity(characterId, active = true)
        val nextUnlocked = maxOf(existing.unlockedLevel, (levelNumber + 1).coerceAtMost(5))
        val nextCompleted = maxOf(existing.completedLevels, levelNumber)
        val boosted = existing.toSkills().addAll(2.8f)
        val updated = existing.copy(
            unlockedLevel = nextUnlocked,
            completedLevels = nextCompleted,
            ausdauer = boosted.ausdauer,
            kraft = boosted.kraft,
            gelenkigkeit = boosted.gelenkigkeit,
            mut = boosted.mut,
            balance = boosted.balance,
            griffkraft = boosted.griffkraft,
            konzentration = boosted.konzentration
        )
        dao.upsert(updated)
        return updated
    }

    suspend fun applySkillGain(characterId: String, skill: SkillType, amount: Float): CareerCharacterEntity {
        val existing = dao.getById(characterId) ?: defaultEntity(characterId, active = true)
        val skills = existing.toSkills().add(skill, amount)
        val updated = existing.copy(
            ausdauer = skills.ausdauer,
            kraft = skills.kraft,
            gelenkigkeit = skills.gelenkigkeit,
            mut = skills.mut,
            balance = skills.balance,
            griffkraft = skills.griffkraft,
            konzentration = skills.konzentration
        )
        dao.upsert(updated)
        return updated
    }

    suspend fun applyHolisticGain(characterId: String, amountEach: Float): CareerCharacterEntity {
        val existing = dao.getById(characterId) ?: defaultEntity(characterId, active = true)
        val skills = existing.toSkills().addAll(amountEach)
        val updated = existing.copy(
            ausdauer = skills.ausdauer,
            kraft = skills.kraft,
            gelenkigkeit = skills.gelenkigkeit,
            mut = skills.mut,
            balance = skills.balance,
            griffkraft = skills.griffkraft,
            konzentration = skills.konzentration,
            gewicht = skills.gewicht
        )
        dao.upsert(updated)
        return updated
    }

    suspend fun markBelayExamPassed(characterId: String): CareerCharacterEntity {
        val existing = dao.getById(characterId) ?: defaultEntity(characterId, active = true)
        val boosted = existing.toSkills()
            .add(SkillType.MUT, 2.0f)
            .add(SkillType.KONZENTRATION, 2.5f)
        val bothPassed = true && existing.leadClipExamPassed
        val updated = existing.copy(
            belayExamPassed = true,
            vorstiegUnlocked = bothPassed || existing.vorstiegUnlocked,
            mut = boosted.mut,
            konzentration = boosted.konzentration
        )
        dao.upsert(updated)
        return updated
    }

    suspend fun markLeadClipExamPassed(characterId: String): CareerCharacterEntity {
        val existing = dao.getById(characterId) ?: defaultEntity(characterId, active = true)
        val boosted = existing.toSkills()
            .add(SkillType.MUT, 2.5f)
            .add(SkillType.KONZENTRATION, 2.0f)
        val bothPassed = existing.belayExamPassed && true
        val updated = existing.copy(
            leadClipExamPassed = true,
            vorstiegUnlocked = bothPassed,
            mut = boosted.mut,
            konzentration = boosted.konzentration
        )
        dao.upsert(updated)
        return updated
    }

    suspend fun unlockVorstieg(characterId: String): CareerCharacterEntity =
        markBelayExamPassed(characterId)
}
