package com.example.ai.data

import android.content.Context
import com.example.ai.model.AiConversationThread
import com.example.ai.model.AiProjectConversationsFile
import com.example.ai.model.AiToolActivityState
import com.example.ai.security.AiSecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Stores per-project VoltLab AI chat history in app-private storage.
 * Strips streaming flags and redacts any credential-shaped strings before writing.
 */
class AiConversationRepository(private val baseDir: File) {
  constructor(context: Context) : this(File(context.applicationContext.filesDir, "ai_chats"))

  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  private fun fileForProject(projectId: String): File {
    val safeId = projectId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "default" }
    return File(baseDir, "$safeId.json")
  }

  suspend fun loadProjectConversations(projectId: String): AiProjectConversationsFile {
    val file = fileForProject(projectId)
    return mutexFor(file).withLock {
      loadLocked(projectId, file)
    }
  }

  private suspend fun loadLocked(projectId: String, file: File): AiProjectConversationsFile =
    withContext(Dispatchers.IO) {
      if (!file.exists()) {
        return@withContext AiProjectConversationsFile(projectId = projectId)
      }
      val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        ?: return@withContext AiProjectConversationsFile(projectId = projectId)
      runCatching { json.decodeFromString<AiProjectConversationsFile>(raw) }
        .getOrDefault(AiProjectConversationsFile(projectId = projectId))
        .let { loaded ->
          // Ensure no message or tool activity remains stuck in running/streaming state after an app kill
          loaded.copy(
            threads =
              loaded.threads.map { th ->
                th.copy(
                  messages =
                    th.messages.map { msg ->
                      msg.copy(
                        isStreaming = false,
                        toolActivities =
                          msg.toolActivities.map { act ->
                            if (act.state == AiToolActivityState.RUNNING) {
                              act.copy(
                                state = AiToolActivityState.FAILED,
                                detail = act.detail.ifBlank { "Interrupted" },
                              )
                            } else {
                              act
                            }
                          },
                      )
                    }
                )
              }
          )
        }
    }

  suspend fun saveProjectConversations(
    data: AiProjectConversationsFile,
    knownSecrets: Collection<String> = emptyList(),
  ) {
    val file = fileForProject(data.projectId)
    mutexFor(file).withLock {
      saveLocked(data, file, knownSecrets)
    }
  }

  private suspend fun saveLocked(
    data: AiProjectConversationsFile,
    file: File,
    knownSecrets: Collection<String> = emptyList(),
  ) = withContext(Dispatchers.IO) {
    if (!baseDir.exists()) baseDir.mkdirs()
    val sanitized =
      data.copy(
        threads =
          data.threads.map { thread ->
            thread.copy(
              messages =
                thread.messages.map { msg ->
                  msg.copy(
                    text = AiSecretRedactor.redact(msg.text, knownSecrets),
                    reasoningContent = msg.reasoningContent?.let { AiSecretRedactor.redact(it, knownSecrets) },
                    isStreaming = false,
                    toolActivities =
                      msg.toolActivities.map { act ->
                        val nextState =
                          if (act.state == AiToolActivityState.RUNNING) AiToolActivityState.FAILED else act.state
                        val rawDetail =
                          if (act.state == AiToolActivityState.RUNNING && act.detail.isBlank()) "Interrupted"
                          else act.detail
                        act.copy(
                          state = nextState,
                          summary = AiSecretRedactor.redact(act.summary, knownSecrets),
                          detail = AiSecretRedactor.redact(rawDetail, knownSecrets),
                        )
                      },
                    replayExchanges =
                      msg.replayExchanges.map { ex ->
                        ex.copy(
                          assistantText = AiSecretRedactor.redact(ex.assistantText, knownSecrets),
                          reasoningContent = ex.reasoningContent?.let { AiSecretRedactor.redact(it, knownSecrets) },
                          toolCalls =
                            ex.toolCalls.map { tc ->
                              tc.copy(rawArgumentsJson = AiSecretRedactor.redact(tc.rawArgumentsJson, knownSecrets))
                            },
                          toolResults =
                            ex.toolResults.map { tr ->
                              val redacted = AiSecretRedactor.redact(tr.resultJson, knownSecrets)
                              val bounded = if (redacted.length > 24_576) redacted.take(24_576) else redacted
                              tr.copy(resultJson = bounded)
                            },
                        )
                      },
                  )
                }
            )
          }
      )
    val tmp = File(baseDir, "${file.name}.${UUID.randomUUID()}.tmp")
    val bytes = json.encodeToString(sanitized).toByteArray(Charsets.UTF_8)
    try {
      FileOutputStream(tmp).use { fos ->
        fos.write(bytes)
        fos.flush()
        runCatching { fos.fd.sync() }
      }
      if (!tmp.renameTo(file)) {
        throw IOException("Failed to rename ${tmp.name} to ${file.name}")
      }
    } catch (e: Exception) {
      runCatching { if (tmp.exists()) tmp.delete() }
      throw e
    }
  }

  suspend fun deleteThread(
    projectId: String,
    threadId: String,
    knownSecrets: Collection<String> = emptyList(),
  ): AiProjectConversationsFile {
    val file = fileForProject(projectId)
    return mutexFor(file).withLock {
      val current = loadLocked(projectId, file)
      val nextThreads = current.threads.filterNot { it.id == threadId }
      val nextActive =
        if (current.activeThreadId == threadId) nextThreads.firstOrNull()?.id.orEmpty()
        else current.activeThreadId
      val updated = current.copy(threads = nextThreads, activeThreadId = nextActive)
      saveLocked(updated, file, knownSecrets)
      updated
    }
  }

  suspend fun clearAllForProject(projectId: String) {
    val file = fileForProject(projectId)
    mutexFor(file).withLock {
      withContext(Dispatchers.IO) {
        if (file.exists()) file.delete()
      }
    }
  }

  fun upsertThread(
    current: AiProjectConversationsFile,
    thread: AiConversationThread,
  ): AiProjectConversationsFile {
    val filtered = current.threads.filterNot { it.id == thread.id }
    val ordered = (listOf(thread) + filtered).sortedByDescending { it.updatedAtMillis }
    return current.copy(activeThreadId = thread.id, threads = ordered)
  }

  companion object {
    private val fileMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(file: File): Mutex {
      val key = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
      return fileMutexes.getOrPut(key) { Mutex() }
    }
  }
}
