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

@Database(entities = [ProjectEntity::class], version = 1, exportSchema = false)
abstract class VoltLabDatabase : RoomDatabase() {
  abstract fun projectDao(): ProjectDao

  companion object {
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
              .build()
              .also { instance = it }
        }
    }
  }
}
