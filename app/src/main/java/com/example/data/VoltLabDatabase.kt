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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "circuit_projects")
data class ProjectEntity(
  @PrimaryKey val id: String,
  val name: String,
  val description: String,
  val projectJson: String,
  val isFavorite: Boolean,
  val componentCount: Int,
  val wireCount: Int,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
  val lastOpenedAtMillis: Long,
)

@Entity(tableName = "custom_labs")
data class CustomLabEntity(
  @PrimaryKey val id: String,
  val title: String,
  val category: String,
  val topicPrompt: String,
  val difficulty: String,
  val knowledgeLevel: String,
  val status: String,
  val attempts: Int,
  val hintsUsed: Int,
  val recordJson: String,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
  val solvedAtMillis: Long?,
)

@Entity(tableName = "bom_checklist_items", primaryKeys = ["projectId", "entryKey"])
data class BomChecklistEntity(
  val projectId: String,
  val entryKey: String,
  val obtained: Boolean,
  val obtainedQty: Int,
  val packageOverride: String,
  val notes: String,
  val updatedAtMillis: Long,
)

@Entity(tableName = "saved_subcircuits")
data class SavedSubcircuitEntity(
  @PrimaryKey val id: String,
  val name: String,
  val shortPrefix: String,
  val category: String,
  val tagsCsv: String,
  val description: String,
  val version: Int,
  val isFavorite: Boolean,
  val usageCount: Int,
  val defJson: String,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Entity(tableName = "review_cards")
data class ReviewCardEntity(
  @PrimaryKey val id: String,
  val topicKey: String,
  val sourceType: String,
  val sourceId: String,
  val cardType: String,
  val prompt: String,
  val choicesJson: String,
  val correctAnswer: String,
  val explanation: String,
  val metaJson: String,
  val easeFactor: Double,
  val intervalDays: Double,
  val repetitions: Int,
  val lapses: Int,
  val dueAtMillis: Long,
  val lastReviewedAtMillis: Long?,
  val lastQuality: Int?,
)

@Dao
interface ProjectDao {
  @Query("SELECT * FROM circuit_projects ORDER BY updatedAtMillis DESC")
  fun observeAll(): Flow<List<ProjectEntity>>

  @Query("SELECT * FROM circuit_projects WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): ProjectEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: ProjectEntity)

  @Query("DELETE FROM circuit_projects WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("SELECT COUNT(*) FROM circuit_projects")
  suspend fun count(): Int

  @Query("DELETE FROM circuit_projects")
  suspend fun deleteAll()
}

@Dao
interface CustomLabDao {
  @Query("SELECT * FROM custom_labs ORDER BY updatedAtMillis DESC")
  fun observeAll(): Flow<List<CustomLabEntity>>

  @Query("SELECT * FROM custom_labs WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): CustomLabEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: CustomLabEntity)

  @Query("DELETE FROM custom_labs WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("SELECT COUNT(*) FROM custom_labs")
  suspend fun count(): Int

  @Query("DELETE FROM custom_labs")
  suspend fun deleteAll()
}

@Dao
interface BomChecklistDao {
  @Query("SELECT * FROM bom_checklist_items WHERE projectId = :projectId")
  fun observeForProject(projectId: String): Flow<List<BomChecklistEntity>>

  @Query("SELECT * FROM bom_checklist_items WHERE projectId = :projectId")
  suspend fun getForProject(projectId: String): List<BomChecklistEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: BomChecklistEntity)

  @Query("DELETE FROM bom_checklist_items WHERE projectId = :projectId")
  suspend fun deleteForProject(projectId: String)
}

@Dao
interface SavedSubcircuitDao {
  @Query("SELECT * FROM saved_subcircuits ORDER BY isFavorite DESC, updatedAtMillis DESC")
  fun observeAll(): Flow<List<SavedSubcircuitEntity>>

  @Query("SELECT * FROM saved_subcircuits WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): SavedSubcircuitEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: SavedSubcircuitEntity)

  @Query("UPDATE saved_subcircuits SET usageCount = usageCount + 1, updatedAtMillis = :now WHERE id = :id")
  suspend fun incrementUsage(id: String, now: Long)

  @Query("UPDATE saved_subcircuits SET isFavorite = :fav WHERE id = :id")
  suspend fun setFavorite(id: String, fav: Boolean)

  @Query("DELETE FROM saved_subcircuits WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM saved_subcircuits")
  suspend fun deleteAll()
}

@Dao
interface ReviewCardDao {
  @Query("SELECT * FROM review_cards ORDER BY dueAtMillis ASC")
  fun observeAll(): Flow<List<ReviewCardEntity>>

  @Query("SELECT * FROM review_cards WHERE dueAtMillis <= :now ORDER BY lapses DESC, dueAtMillis ASC")
  suspend fun getDue(now: Long): List<ReviewCardEntity>

  @Query("SELECT * FROM review_cards WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): ReviewCardEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAllIgnore(cards: List<ReviewCardEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(card: ReviewCardEntity)

  @Query("DELETE FROM review_cards")
  suspend fun deleteAll()
}

@Database(
  entities = [
    ProjectEntity::class,
    CustomLabEntity::class,
    BomChecklistEntity::class,
    SavedSubcircuitEntity::class,
    ReviewCardEntity::class,
  ],
  version = 3,
  exportSchema = false,
)
abstract class VoltLabDatabase : RoomDatabase() {
  abstract fun projectDao(): ProjectDao
  abstract fun customLabDao(): CustomLabDao
  abstract fun bomChecklistDao(): BomChecklistDao
  abstract fun savedSubcircuitDao(): SavedSubcircuitDao
  abstract fun reviewCardDao(): ReviewCardDao

  companion object {
    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `custom_labs` (
              `id` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `category` TEXT NOT NULL,
              `topicPrompt` TEXT NOT NULL,
              `difficulty` TEXT NOT NULL,
              `knowledgeLevel` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `attempts` INTEGER NOT NULL,
              `hintsUsed` INTEGER NOT NULL,
              `recordJson` TEXT NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              `solvedAtMillis` INTEGER,
              PRIMARY KEY(`id`)
            )
            """.trimIndent(),
          )
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bom_checklist_items` (
              `projectId` TEXT NOT NULL,
              `entryKey` TEXT NOT NULL,
              `obtained` INTEGER NOT NULL,
              `obtainedQty` INTEGER NOT NULL,
              `packageOverride` TEXT NOT NULL,
              `notes` TEXT NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`projectId`, `entryKey`)
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `saved_subcircuits` (
              `id` TEXT NOT NULL,
              `name` TEXT NOT NULL,
              `shortPrefix` TEXT NOT NULL,
              `category` TEXT NOT NULL,
              `tagsCsv` TEXT NOT NULL,
              `description` TEXT NOT NULL,
              `version` INTEGER NOT NULL,
              `isFavorite` INTEGER NOT NULL,
              `usageCount` INTEGER NOT NULL,
              `defJson` TEXT NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `review_cards` (
              `id` TEXT NOT NULL,
              `topicKey` TEXT NOT NULL,
              `sourceType` TEXT NOT NULL,
              `sourceId` TEXT NOT NULL,
              `cardType` TEXT NOT NULL,
              `prompt` TEXT NOT NULL,
              `choicesJson` TEXT NOT NULL,
              `correctAnswer` TEXT NOT NULL,
              `explanation` TEXT NOT NULL,
              `metaJson` TEXT NOT NULL,
              `easeFactor` REAL NOT NULL,
              `intervalDays` REAL NOT NULL,
              `repetitions` INTEGER NOT NULL,
              `lapses` INTEGER NOT NULL,
              `dueAtMillis` INTEGER NOT NULL,
              `lastReviewedAtMillis` INTEGER,
              `lastQuality` INTEGER,
              PRIMARY KEY(`id`)
            )
            """.trimIndent(),
          )
        }
      }

    @Volatile private var instance: VoltLabDatabase? = null

    fun getInstance(context: Context): VoltLabDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                VoltLabDatabase::class.java,
                "voltlab_circuits.db",
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
              .build()
              .also { instance = it }
        }
    }
  }
}
