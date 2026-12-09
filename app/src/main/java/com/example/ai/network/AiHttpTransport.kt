package com.example.ai.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL

data class AiHttpResponse(
  val statusCode: Int,
  val body: String,
  val headers: Map<String, String> = emptyMap(),
)

interface AiHttpTransport {
  suspend fun get(
    url: String,
    headers: Map<String, String>,
    timeoutSec: Int,
  ): AiHttpResponse

  suspend fun postJson(
    url: String,
    headers: Map<String, String>,
    bodyJson: String,
    timeoutSec: Int,
  ): AiHttpResponse

  suspend fun postSseStream(
    url: String,
    headers: Map<String, String>,
    bodyJson: String,
    timeoutSec: Int,
    onEvent: suspend (eventName: String?, data: String) -> Unit,
  ): AiHttpResponse
}

object AiEndpointValidator {
  fun validateAndNormalizeBaseUrl(rawUrl: String, allowHttpLocal: Boolean = true): Result<String> {
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Endpoint URL is empty."))
    }
    val parsed = runCatching { URL(trimmed) }.getOrNull()
      ?: return Result.failure(IllegalArgumentException("Malformed endpoint URL."))
    val scheme = parsed.protocol.lowercase()
    val host = parsed.host.orEmpty().lowercase()
    if (host.isBlank()) {
      return Result.failure(IllegalArgumentException("Endpoint URL must include a valid host."))
    }
    if (scheme == "https") {
      return Result.success(trimmed)
    }
    if (scheme == "http" && allowHttpLocal && isLocalOrLanHost(host)) {
      return Result.success(trimmed)
    }
    return Result.failure(
      IllegalArgumentException("Only HTTPS endpoints are allowed (HTTP is permitted only for local/LAN hosts).")
    )
  }

  private fun isLocalOrLanHost(host: String): Boolean {
    if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "10.0.2.2" || host.endsWith(".local")) {
      return true
    }
    return runCatching {
      val addr = InetAddress.getByName(host)
      addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
    }.getOrDefault(false)
  }
}

class UrlConnectionAiHttpTransport : AiHttpTransport {
  override suspend fun get(
    url: String,
    headers: Map<String, String>,
    timeoutSec: Int,
  ): AiHttpResponse =
    withContext(Dispatchers.IO) {
      val conn = (URL(url).openConnection() as HttpURLConnection)
      val jobHandle = currentCoroutineContext()[kotlinx.coroutines.Job]
      val reg = jobHandle?.invokeOnCompletion { runCatching { conn.disconnect() } }
      try {
        conn.requestMethod = "GET"
        conn.connectTimeout = (timeoutSec.coerceIn(5, 120)) * 1000
        conn.readTimeout = (timeoutSec.coerceIn(5, 120)) * 1000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val headerMap =
          conn.headerFields
            .filterKeys { it != null }
            .mapKeys { it.key.lowercase() }
            .mapValues { it.value.firstOrNull().orEmpty() }
        AiHttpResponse(statusCode = code, body = body, headers = headerMap)
      } catch (e: CancellationException) {
        throw e
      } catch (e: SocketTimeoutException) {
        throw AiProviderException(AiProviderErrorKind.TIMEOUT, message = "Request timed out after ${timeoutSec}s.", cause = e)
      } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw AiProviderException(AiProviderErrorKind.NETWORK_ERROR, message = e.message ?: "Network error", cause = e)
      } finally {
        reg?.dispose()
        runCatching { conn.disconnect() }
      }
    }

  override suspend fun postJson(
    url: String,
    headers: Map<String, String>,
    bodyJson: String,
    timeoutSec: Int,
  ): AiHttpResponse =
    withContext(Dispatchers.IO) {
      val conn = (URL(url).openConnection() as HttpURLConnection)
      val jobHandle = currentCoroutineContext()[kotlinx.coroutines.Job]
      val reg = jobHandle?.invokeOnCompletion { runCatching { conn.disconnect() } }
      try {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15_000
        conn.readTimeout = (timeoutSec.coerceIn(10, 180)) * 1000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

        conn.outputStream.use { os ->
          os.write(bodyJson.toByteArray(Charsets.UTF_8))
          os.flush()
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val headerMap =
          conn.headerFields
            .filterKeys { it != null }
            .mapKeys { it.key.lowercase() }
            .mapValues { it.value.firstOrNull().orEmpty() }
        AiHttpResponse(statusCode = code, body = body, headers = headerMap)
      } catch (e: CancellationException) {
        throw e
      } catch (e: SocketTimeoutException) {
        throw AiProviderException(AiProviderErrorKind.TIMEOUT, message = "Request timed out after ${timeoutSec}s.", cause = e)
      } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw AiProviderException(AiProviderErrorKind.NETWORK_ERROR, message = e.message ?: "Network error", cause = e)
      } finally {
        reg?.dispose()
        runCatching { conn.disconnect() }
      }
    }

  override suspend fun postSseStream(
    url: String,
    headers: Map<String, String>,
    bodyJson: String,
    timeoutSec: Int,
    onEvent: suspend (eventName: String?, data: String) -> Unit,
  ): AiHttpResponse =
    withContext(Dispatchers.IO) {
      val conn = (URL(url).openConnection() as HttpURLConnection)
      val jobHandle = currentCoroutineContext()[kotlinx.coroutines.Job]
      val reg = jobHandle?.invokeOnCompletion { runCatching { conn.disconnect() } }
      try {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15_000
        conn.readTimeout = (timeoutSec.coerceIn(10, 180)) * 1000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "text/event-stream, application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

        conn.outputStream.use { os ->
          os.write(bodyJson.toByteArray(Charsets.UTF_8))
          os.flush()
        }

        val code = conn.responseCode
        val headerMap =
          conn.headerFields
            .filterKeys { it != null }
            .mapKeys { it.key.lowercase() }
            .mapValues { it.value.firstOrNull().orEmpty() }

        if (code !in 200..299) {
          val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
          return@withContext AiHttpResponse(statusCode = code, body = errBody, headers = headerMap)
        }

        val contentType = (headerMap["content-type"] ?: "").lowercase()
        if (!contentType.contains("text/event-stream") && contentType.contains("application/json")) {
          // Provider returned a single JSON payload instead of SSE
          val jsonBody = conn.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
          return@withContext AiHttpResponse(statusCode = code, body = jsonBody, headers = headerMap)
        }

        val reader = conn.inputStream?.bufferedReader(Charsets.UTF_8)
        if (reader != null) {
          var currentEvent: String? = null
          val dataBuffer = StringBuilder()
          reader.use { br ->
            while (true) {
              currentCoroutineContext().ensureActive()
              val line = br.readLine() ?: break
              if (line.isEmpty()) {
                if (dataBuffer.isNotEmpty()) {
                  val payload = dataBuffer.toString().trimEnd('\n')
                  dataBuffer.clear()
                  onEvent(currentEvent, payload)
                }
                currentEvent = null
              } else if (line.startsWith(":")) {
                // SSE keepalive comment
              } else if (line.startsWith("event:")) {
                currentEvent = line.removePrefix("event:").trim()
              } else if (line.startsWith("data:")) {
                val chunk = line.removePrefix("data:").trimStart()
                if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                dataBuffer.append(chunk)
              }
            }
            if (dataBuffer.isNotEmpty()) {
              onEvent(currentEvent, dataBuffer.toString().trimEnd('\n'))
            }
          }
        }
        AiHttpResponse(statusCode = code, body = "", headers = headerMap)
      } catch (e: CancellationException) {
        throw e
      } catch (e: SocketTimeoutException) {
        throw AiProviderException(AiProviderErrorKind.TIMEOUT, message = "Stream timed out after ${timeoutSec}s.", cause = e)
      } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw AiProviderException(AiProviderErrorKind.NETWORK_ERROR, message = e.message ?: "Stream network error", cause = e)
      } finally {
        reg?.dispose()
        runCatching { conn.disconnect() }
      }
    }
}
