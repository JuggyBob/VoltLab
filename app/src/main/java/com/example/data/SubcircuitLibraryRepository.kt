package com.example.data

import com.example.model.HierarchicalSubcircuitDef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class SavedSubcircuitRecord(
  val id: String,
  val name: String,
  val shortPrefix: String,
  val category: String,
  val tags: List<String>,
  val description: String,
  val version: Int,
  val isFavorite: Boolean,
  val usageCount: Int,
  val definition: HierarchicalSubcircuitDef,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

/**
 * Room-backed cross-project library for reusable hierarchical subcircuits.
 * Updating a saved library definition bumps its version and never silently mutates
 * already-placed instances inside existing circuit projects.
 */
class SubcircuitLibraryRepository(private val dao: SavedSubcircuitDao) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      encodeDefaults = true
      isLenient = true
      classDiscriminator = "type"
    }

  val allSubcircuits: Flow<List<SavedSubcircuitRecord>> =
    dao.observeAll()
      .map { list -> list.mapNotNull { decodeEntity(it) } }
      .flowOn(Dispatchers.Default)

  suspend fun getById(id: String): SavedSubcircuitRecord? =
    withContext(Dispatchers.IO) {
      dao.getById(id)?.let { decodeEntity(it) }
    }

  suspend fun saveSubcircuit(
    definition: HierarchicalSubcircuitDef,
    category: String = "General",
    tags: List<String> = emptyList(),
    existingId: String? = null,
  ): SavedSubcircuitRecord =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val existing = existingId?.let { dao.getById(it) }
      val nextVersion = (existing?.version ?: 0) + 1
      val recordId = existing?.id ?: definition.id
      val normalizedDef = definition.copy(id = recordId, updatedAtMillis = now)
      val cleanTags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
      val entity =
        SavedSubcircuitEntity(
          id = recordId,
          name = normalizedDef.name.ifBlank { "Subcircuit" },
          shortPrefix = normalizedDef.shortPrefix.ifBlank { "BLK" }.uppercase(),
          category = category.ifBlank { "General" },
          tagsCsv = cleanTags.joinToString(","),
          description = normalizedDef.description,
          version = nextVersion,
          isFavorite = existing?.isFavorite ?: false,
          usageCount = existing?.usageCount ?: 0,
          defJson = json.encodeToString(normalizedDef),
          createdAtMillis = existing?.createdAtMillis ?: now,
          updatedAtMillis = now,
        )
      dao.upsert(entity)
      decodeEntity(entity)!!
    }

  suspend fun updateMetadata(
    id: String,
    name: String,
    category: String,
    tags: List<String>,
    description: String,
  ): SavedSubcircuitRecord? =
    withContext(Dispatchers.IO) {
      val existing = dao.getById(id) ?: return@withContext null
      val decoded = decodeEntity(existing) ?: return@withContext null
      val now = System.currentTimeMillis()
      val cleanName = name.trim().ifBlank { existing.name }
      val cleanDesc = description.trim()
      val updatedDef = decoded.definition.copy(name = cleanName, description = cleanDesc, updatedAtMillis = now)
      val entity =
        existing.copy(
          name = cleanName,
          category = category.trim().ifBlank { "General" },
          tagsCsv = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(","),
          description = cleanDesc,
          version = existing.version + 1,
          defJson = json.encodeToString(updatedDef),
          updatedAtMillis = now,
        )
      dao.upsert(entity)
      decodeEntity(entity)
    }

  suspend fun toggleFavorite(id: String, currentFav: Boolean) =
    withContext(Dispatchers.IO) {
      dao.setFavorite(id, !currentFav)
    }

  suspend fun incrementUsage(id: String) =
    withContext(Dispatchers.IO) {
      dao.incrementUsage(id, System.currentTimeMillis())
    }

  suspend fun deleteSubcircuit(id: String) =
    withContext(Dispatchers.IO) {
      dao.deleteById(id)
    }

  private fun decodeEntity(entity: SavedSubcircuitEntity): SavedSubcircuitRecord? {
    val def = runCatching { json.decodeFromString<HierarchicalSubcircuitDef>(entity.defJson) }.getOrNull() ?: return null
    return SavedSubcircuitRecord(
      id = entity.id,
      name = entity.name,
      shortPrefix = entity.shortPrefix,
      category = entity.category,
      tags = entity.tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() },
      description = entity.description,
      version = entity.version,
      isFavorite = entity.isFavorite,
      usageCount = entity.usageCount,
      definition = def,
      createdAtMillis = entity.createdAtMillis,
      updatedAtMillis = entity.updatedAtMillis,
    )
  }
}
