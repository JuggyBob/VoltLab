package com.example.ai.data

import android.content.Context
import com.example.ai.model.AiConversationThread
import com.example.ai.model.AiProjectConversationsFile
import com.example.ai.security.AiSecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Stores per-project VoltLab AI chat history in app-private storage.
 * Strips streaming flags and redacts any credential-shaped strings before writing.
 */
class AiConversationRepository(private val baseDir: File) {
  constructor(context: Context) : this(File(context.applicationContext.filesDir, "ai_chats"))

  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val mutex = Mutex()

  private fun fileForProject(projectId: String): File {
    val safeId = projectId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "default" }
    return File(baseDir, "$safeId.json")
  }

  suspend fun loadProjectConversations(projectId: String): AiProjectConversationsFile {
    return mutex.withLock {
      withContext(Dispatchers.IO) {
        val file = fileForProject(projectId)
        if (!file.exists()) {
          return@withContext AiProjectConversationsFile(projectId = projectId)
        }
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
          ?: return@withContext AiProjectConversationsFile(projectId = projectId)
        runCatching { json.decodeFromString<AiProjectConversationsFile>(raw) }
          .getOrDefault(AiProjectConversationsFile(projectId = projectId))
          .let { loaded ->
            // Ensure no message remains stuck in streaming state after an app kill
            loaded.copy(
              threads =
                loaded.threads.map { th ->
                  th.copy(messages = th.messages.map { it.copy(isStreaming = false) })
                }
            )
          }
      }
    }
  }

  suspend fun saveProjectConversations(
    data: AiProjectConversationsFile,
    knownSecrets: Collection<String> = emptyList(),
  ) {
    mutex.withLock {
      withContext(Dispatchers.IO) {
        if (!baseDir.exists()) baseDir.mkdirs()
        val sanitized =
          data.copy(
            threads =
              data.threads.take(20).map { thread ->
                thread.copy(
                  messages =
                    thread.messages.map { msg ->
                      msg.copy(
                        text = AiSecretRedactor.redact(msg.text, knownSecrets),
                        isStreaming = false,
                        toolActivities =
                          msg.toolActivities.map { act ->
                            act.copy(
                              summary = AiSecretRedactor.redact(act.summary, knownSecrets),
                              detail = AiSecretRedactor.redact(act.detail, knownSecrets),
                            )
                          },
                      )
                    }
                )
              }
          )
        val file = fileForProject(data.projectId)
        val tmp = File(baseDir, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(sanitized), Charsets.UTF_8)
        if (file.exists()) file.delete()
        tmp.renameTo(file)
      }
    }
  }

  suspend fun deleteThread(projectId: String, threadId: String): AiProjectConversationsFile {
    val current = loadProjectConversations(projectId)
    val nextThreads = current.threads.filterNot { it.id == threadId }
    val nextActive =
      if (current.activeThreadId == threadId) nextThreads.firstOrNull()?.id.orEmpty()
      else current.activeThreadId
    val updated = current.copy(threads = nextThreads, activeThreadId = nextActive)
    saveProjectConversations(updated)
    return updated
  }

  suspend fun clearAllForProject(projectId: String) {
    mutex.withLock {
      withContext(Dispatchers.IO) {
        val file = fileForProject(projectId)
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
}
