package com.example.data

import com.example.bom.BomChecklistState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Room-backed persistence for per-project BOM shopping checklist state
 * (obtained toggle, obtained quantity, confirmed package override, and user notes).
 */
class BomChecklistRepository(private val dao: BomChecklistDao) {
  fun observeForProject(projectId: String): Flow<Map<String, BomChecklistState>> =
    dao.observeForProject(projectId).map { entities ->
      entities.associate { entity ->
        entity.entryKey to
          BomChecklistState(
            obtained = entity.obtained,
            obtainedQty = entity.obtainedQty,
            packageOverride = entity.packageOverride,
            notes = entity.notes,
          )
      }
    }

  suspend fun getForProject(projectId: String): Map<String, BomChecklistState> =
    withContext(Dispatchers.IO) {
      dao.getForProject(projectId).associate { entity ->
        entity.entryKey to
          BomChecklistState(
            obtained = entity.obtained,
            obtainedQty = entity.obtainedQty,
            packageOverride = entity.packageOverride,
            notes = entity.notes,
          )
      }
    }

  suspend fun saveState(projectId: String, entryKey: String, state: BomChecklistState) =
    withContext(Dispatchers.IO) {
      dao.upsert(
        BomChecklistEntity(
          projectId = projectId,
          entryKey = entryKey,
          obtained = state.obtained,
          obtainedQty = state.obtainedQty.coerceAtLeast(0),
          packageOverride = state.packageOverride.trim(),
          notes = state.notes.trim(),
          updatedAtMillis = System.currentTimeMillis(),
        ),
      )
    }

  suspend fun resetForProject(projectId: String) =
    withContext(Dispatchers.IO) {
      dao.deleteForProject(projectId)
    }
}
