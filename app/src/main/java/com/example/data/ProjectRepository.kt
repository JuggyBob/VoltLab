package com.example.data

import com.example.catalog.DemoCircuitsCatalog
import com.example.model.CircuitProject
import com.example.toolkit.GeneratedSubcircuitBlueprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class ProjectRepository(private val dao: ProjectDao) {
  val allProjects: Flow<List<CircuitProject>> =
    dao.observeAll()
      .map { entities ->
        entities.mapNotNull { entity ->
          val decoded = CircuitJsonSerializer.decode(entity.projectJson)
          decoded.getOrNull()?.copy(
            id = entity.id,
            name = entity.name,
            description = entity.description,
            isFavorite = entity.isFavorite,
            createdAtMillis = entity.createdAtMillis,
            updatedAtMillis = entity.updatedAtMillis,
            lastOpenedAtMillis = entity.lastOpenedAtMillis,
          )
        }
      }
      .flowOn(Dispatchers.Default)

  suspend fun seedInitialProjectsIfEmpty() =
    withContext(Dispatchers.IO) {
      if (dao.count() == 0) {
        // Seed 3 starter circuits so first launch is immediately productive
        val starters =
          listOf(
            DemoCircuitsCatalog.all[0].project.copy(
              id = "starter_divider",
              name = "Starter: Voltage Divider",
              isDemo = false,
              isFavorite = true,
            ),
            DemoCircuitsCatalog.all[2].project.copy(
              id = "starter_led",
              name = "Starter: Battery & LED",
              isDemo = false,
            ),
            DemoCircuitsCatalog.all[4].project.copy(
              id = "starter_rc_scope",
              name = "Starter: RC Filter & Scope",
              isDemo = false,
            ),
          )
        for (p in starters) {
          saveProjectInternal(p)
        }
      }
    }

  suspend fun getProject(id: String): CircuitProject? =
    withContext(Dispatchers.IO) {
      getProjectInternal(id)
    }

  private suspend fun getProjectInternal(id: String): CircuitProject? {
    val entity = dao.getById(id) ?: return null
    return CircuitJsonSerializer.decode(entity.projectJson).getOrNull()?.copy(
      id = entity.id,
      name = entity.name,
      description = entity.description,
      isFavorite = entity.isFavorite,
      createdAtMillis = entity.createdAtMillis,
      updatedAtMillis = entity.updatedAtMillis,
      lastOpenedAtMillis = entity.lastOpenedAtMillis,
    )
  }

  suspend fun saveProject(project: CircuitProject) =
    withContext(Dispatchers.IO) {
      saveProjectInternal(project)
    }

  private suspend fun saveProjectInternal(project: CircuitProject) {
    val now = System.currentTimeMillis()
    val updated = project.copy(updatedAtMillis = now)
    val jsonStr = CircuitJsonSerializer.encodeCompact(updated)
    dao.upsert(
      ProjectEntity(
        id = updated.id,
        name = updated.name,
        description = updated.description,
        projectJson = jsonStr,
        isFavorite = updated.isFavorite,
        componentCount = updated.components.size,
        wireCount = updated.wires.size,
        createdAtMillis = updated.createdAtMillis,
        updatedAtMillis = updated.updatedAtMillis,
        lastOpenedAtMillis = updated.lastOpenedAtMillis,
      )
    )
  }

  suspend fun markOpened(id: String) =
    withContext(Dispatchers.IO) {
      val proj = getProjectInternal(id) ?: return@withContext
      val now = System.currentTimeMillis()
      dao.upsert(
        ProjectEntity(
          id = proj.id,
          name = proj.name,
          description = proj.description,
          projectJson = CircuitJsonSerializer.encodeCompact(proj.copy(lastOpenedAtMillis = now)),
          isFavorite = proj.isFavorite,
          componentCount = proj.components.size,
          wireCount = proj.wires.size,
          createdAtMillis = proj.createdAtMillis,
          updatedAtMillis = proj.updatedAtMillis,
          lastOpenedAtMillis = now,
        )
      )
    }

  suspend fun createBlankProject(
    name: String = "Untitled Circuit",
    description: String = "",
    untitledFallback: String = "Untitled Circuit",
  ): CircuitProject =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val project =
        CircuitProject(
          id = UUID.randomUUID().toString(),
          name = name.ifBlank { untitledFallback },
          description = description,
          createdAtMillis = now,
          updatedAtMillis = now,
          lastOpenedAtMillis = now,
        )
      saveProjectInternal(project)
      project
    }

  suspend fun createProjectFromBlueprint(blueprint: GeneratedSubcircuitBlueprint): CircuitProject =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val project =
        CircuitProject(
          id = UUID.randomUUID().toString(),
          name = blueprint.title.ifBlank { "Toolkit Circuit" },
          description = "Generated from VoltLab Electronics Toolkit",
          components = blueprint.components,
          wires = blueprint.wires,
          createdAtMillis = now,
          updatedAtMillis = now,
          lastOpenedAtMillis = now,
        )
      saveProjectInternal(project)
      project
    }

  suspend fun duplicateProject(
    source: CircuitProject,
    copyFormat: String = "%s (Copy)",
    displayName: String = source.name,
  ): CircuitProject =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val copiedName = runCatching { String.format(copyFormat, displayName) }.getOrDefault("$displayName (Copy)")
      val copy =
        source.copy(
          id = UUID.randomUUID().toString(),
          name = copiedName,
          isDemo = false,
          createdAtMillis = now,
          updatedAtMillis = now,
          lastOpenedAtMillis = now,
        )
      saveProjectInternal(copy)
      copy
    }

  suspend fun renameProject(id: String, newName: String, newDescription: String? = null) =
    withContext(Dispatchers.IO) {
      val proj = getProjectInternal(id) ?: return@withContext
      saveProjectInternal(
        proj.copy(
          name = newName.trim().ifBlank { proj.name },
          description = newDescription ?: proj.description,
        )
      )
    }

  suspend fun toggleFavorite(id: String) =
    withContext(Dispatchers.IO) {
      val proj = getProjectInternal(id) ?: return@withContext
      saveProjectInternal(proj.copy(isFavorite = !proj.isFavorite))
    }

  suspend fun setFavorites(ids: Set<String>, favorite: Boolean) =
    withContext(Dispatchers.IO) {
      for (id in ids) {
        val proj = getProjectInternal(id) ?: continue
        if (proj.isFavorite != favorite) {
          saveProjectInternal(proj.copy(isFavorite = favorite))
        }
      }
    }

  suspend fun duplicateProjects(
    sources: List<CircuitProject>,
    copyFormat: String = "%s (Copy)",
  ) =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      for ((idx, source) in sources.withIndex()) {
        val copiedName = runCatching { String.format(copyFormat, source.name) }.getOrDefault("${source.name} (Copy)")
        val copy =
          source.copy(
            id = UUID.randomUUID().toString(),
            name = copiedName,
            isDemo = false,
            createdAtMillis = now + idx,
            updatedAtMillis = now + idx,
            lastOpenedAtMillis = now + idx,
          )
        saveProjectInternal(copy)
      }
    }

  suspend fun deleteProject(id: String) =
    withContext(Dispatchers.IO) {
      dao.deleteById(id)
    }

  suspend fun deleteProjects(ids: Set<String>) =
    withContext(Dispatchers.IO) {
      for (id in ids) {
        dao.deleteById(id)
      }
    }

  suspend fun clearAllUserProjects() =
    withContext(Dispatchers.IO) {
      dao.deleteAll()
    }

  suspend fun importFromJson(rawJson: String, importedFallback: String = "Imported Circuit"): Result<CircuitProject> =
    withContext(Dispatchers.IO) {
      CircuitJsonSerializer.decode(rawJson).mapCatching { decoded ->
        val now = System.currentTimeMillis()
        val imported =
          decoded.copy(
            id = UUID.randomUUID().toString(),
            name = decoded.name.ifBlank { importedFallback },
            isDemo = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            lastOpenedAtMillis = now,
          )
        saveProjectInternal(imported)
        imported
      }
    }

  suspend fun importWorkspaceFromJson(
    rawJson: String,
    importedFallback: String = "Imported Circuit",
  ): Result<List<CircuitProject>> =
    withContext(Dispatchers.IO) {
      CircuitJsonSerializer.decodeWorkspace(rawJson).mapCatching { decodedList ->
        val now = System.currentTimeMillis()
        decodedList.mapIndexed { idx, decoded ->
          val imported =
            decoded.copy(
              id = UUID.randomUUID().toString(),
              name = decoded.name.ifBlank { importedFallback },
              isDemo = false,
              createdAtMillis = now + idx,
              updatedAtMillis = now + idx,
              lastOpenedAtMillis = now + idx,
            )
          saveProjectInternal(imported)
          imported
        }
      }
    }
}
