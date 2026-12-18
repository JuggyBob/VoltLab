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

@Database(entities = [ProjectEntity::class, CustomLabEntity::class], version = 2, exportSchema = false)
abstract class VoltLabDatabase : RoomDatabase() {
  abstract fun projectDao(): ProjectDao
  abstract fun customLabDao(): CustomLabDao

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
            """.trimIndent()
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
              .addMigrations(MIGRATION_1_2)
              .build()
              .also { instance = it }
        }
    }
  }
}
