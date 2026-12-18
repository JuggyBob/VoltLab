package com.example.data

import com.example.model.CircuitProject
import com.example.model.CustomLabRecord
import com.example.model.CustomLabSpec
import com.example.model.CustomLabStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class CustomLabRepository(private val dao: CustomLabDao) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      encodeDefaults = true
      isLenient = true
      classDiscriminator = "type"
    }

  val allLabs: Flow<List<CustomLabRecord>> =
    dao.observeAll()
      .map { entities ->
        entities.mapNotNull { entity -> decodeEntity(entity) }
      }
      .flowOn(Dispatchers.Default)

  suspend fun getLab(id: String): CustomLabRecord? =
    withContext(Dispatchers.IO) {
      dao.getById(id)?.let { decodeEntity(it) }
    }

  suspend fun saveNewLab(spec: CustomLabSpec): CustomLabRecord =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val record =
        CustomLabRecord(
          spec = spec,
          currentProject = spec.faultedProject,
          status = CustomLabStatus.NOT_STARTED,
          attempts = 0,
          hintsUsed = 0,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      saveRecordInternal(record)
      record
    }

  suspend fun saveRecord(record: CustomLabRecord) =
    withContext(Dispatchers.IO) {
      saveRecordInternal(record.copy(updatedAtMillis = System.currentTimeMillis()))
    }

  suspend fun updateWorkbenchProject(
    labId: String,
    currentProject: CircuitProject,
    hintsUsed: Int? = null,
    status: CustomLabStatus? = null,
  ): CustomLabRecord? =
    withContext(Dispatchers.IO) {
      val existing = dao.getById(labId)?.let { decodeEntity(it) } ?: return@withContext null
      val nextStatus =
        when {
          status != null -> status
          existing.status == CustomLabStatus.NOT_STARTED || existing.status == CustomLabStatus.STUDYING ->
            CustomLabStatus.IN_PROGRESS
          else -> existing.status
        }
      val updated =
        existing.copy(
          currentProject = currentProject,
          hintsUsed = hintsUsed ?: existing.hintsUsed,
          status = nextStatus,
          updatedAtMillis = System.currentTimeMillis(),
        )
      saveRecordInternal(updated)
      updated
    }

  suspend fun markStudying(labId: String): CustomLabRecord? =
    withContext(Dispatchers.IO) {
      val existing = dao.getById(labId)?.let { decodeEntity(it) } ?: return@withContext null
      if (existing.status != CustomLabStatus.NOT_STARTED) return@withContext existing
      val updated = existing.copy(status = CustomLabStatus.STUDYING, updatedAtMillis = System.currentTimeMillis())
      saveRecordInternal(updated)
      updated
    }

  suspend fun recordVerificationResult(
    labId: String,
    currentProject: CircuitProject,
    passed: Boolean,
    message: String,
    hintsUsed: Int,
  ): CustomLabRecord? =
    withContext(Dispatchers.IO) {
      val existing = dao.getById(labId)?.let { decodeEntity(it) } ?: return@withContext null
      val now = System.currentTimeMillis()
      val nextStatus =
        if (passed) CustomLabStatus.SOLVED
        else if (existing.status == CustomLabStatus.SOLVED) CustomLabStatus.SOLVED
        else CustomLabStatus.IN_PROGRESS
      val updated =
        existing.copy(
          currentProject = currentProject,
          attempts = existing.attempts + 1,
          hintsUsed = maxOf(existing.hintsUsed, hintsUsed),
          status = nextStatus,
          lastVerificationPassed = passed,
          lastVerificationMessage = message,
          updatedAtMillis = now,
          solvedAtMillis = existing.solvedAtMillis ?: if (passed) now else null,
        )
      saveRecordInternal(updated)
      updated
    }

  suspend fun resetLabToFaulted(labId: String): CustomLabRecord? =
    withContext(Dispatchers.IO) {
      val existing = dao.getById(labId)?.let { decodeEntity(it) } ?: return@withContext null
      val now = System.currentTimeMillis()
      val updated =
        existing.copy(
          currentProject = existing.spec.faultedProject,
          status = CustomLabStatus.IN_PROGRESS,
          lastVerificationPassed = null,
          lastVerificationMessage = null,
          updatedAtMillis = now,
        )
      saveRecordInternal(updated)
      updated
    }

  suspend fun deleteLab(labId: String) =
    withContext(Dispatchers.IO) {
      dao.deleteById(labId)
    }

  private suspend fun saveRecordInternal(record: CustomLabRecord) {
    val encoded = json.encodeToString(record)
    dao.upsert(
      CustomLabEntity(
        id = record.spec.id,
        title = record.spec.title,
        category = record.spec.category,
        topicPrompt = record.spec.topicPrompt,
        difficulty = record.spec.difficulty.name,
        knowledgeLevel = record.spec.knowledgeLevel.name,
        status = record.status.name,
        attempts = record.attempts,
        hintsUsed = record.hintsUsed,
        recordJson = encoded,
        createdAtMillis = record.createdAtMillis,
        updatedAtMillis = record.updatedAtMillis,
        solvedAtMillis = record.solvedAtMillis,
      )
    )
  }

  private fun decodeEntity(entity: CustomLabEntity): CustomLabRecord? =
    runCatching { json.decodeFromString<CustomLabRecord>(entity.recordJson) }.getOrNull()
}
