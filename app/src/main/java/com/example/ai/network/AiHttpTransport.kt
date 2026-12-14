package com.example.ai.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.Reader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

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
  fun validateUrlSyntax(
    rawUrl: String,
    allowHttpLocal: Boolean = true,
    allowPrivateHosts: Boolean = allowHttpLocal,
  ): Result<String> {
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Endpoint URL is empty."))
    }
    val parsed = runCatching { URL(trimmed) }.getOrNull()
      ?: return Result.failure(IllegalArgumentException("Malformed endpoint URL."))
    if (!parsed.userInfo.isNullOrBlank()) {
      return Result.failure(IllegalArgumentException("Endpoint URL must not embed credentials."))
    }
    val scheme = parsed.protocol.lowercase(Locale.ROOT)
    val host = parsed.host.orEmpty().lowercase(Locale.ROOT)
    if (host.isBlank()) {
      return Result.failure(IllegalArgumentException("Endpoint URL must include a valid host."))
    }
    val isPrivateOrLocal = isLocalOrLanHostSyntax(host)
    if (scheme == "https") {
      if (!allowPrivateHosts && isPrivateOrLocal) {
        return Result.failure(
          IllegalArgumentException("Private or local network hosts are not allowed for this provider.")
        )
      }
      return Result.success(trimmed)
    }
    if (scheme == "http" && allowHttpLocal && allowPrivateHosts && isPrivateOrLocal) {
      return Result.success(trimmed)
    }
    return Result.failure(
      IllegalArgumentException("Only HTTPS endpoints are allowed (HTTP is permitted only for local/LAN hosts on custom endpoints).")
    )
  }

  fun isLocalOrLanUrl(rawUrl: String): Boolean {
    val host = runCatching { URL(rawUrl.trim()) }.getOrNull()?.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return false
    return isLocalOrLanHostSyntax(host)
  }

  private val HTTP_HEADER_NAME_REGEX = Regex("^[!#$%&'*+.^_`|~0-9A-Za-z-]+$")

  fun isValidHeaderName(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.isNotEmpty() && HTTP_HEADER_NAME_REGEX.matches(trimmed)
  }

  fun validateAndNormalizeBaseUrl(
    rawUrl: String,
    allowHttpLocal: Boolean = true,
    allowPrivateHosts: Boolean = allowHttpLocal,
  ): Result<String> {
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Endpoint URL is empty."))
    }
    val parsed = runCatching { URL(trimmed) }.getOrNull()
      ?: return Result.failure(IllegalArgumentException("Malformed endpoint URL."))
    if (!parsed.userInfo.isNullOrBlank()) {
      return Result.failure(IllegalArgumentException("Endpoint URL must not embed credentials."))
    }
    val scheme = parsed.protocol.lowercase(Locale.ROOT)
    val host = parsed.host.orEmpty().lowercase(Locale.ROOT)
    if (host.isBlank()) {
      return Result.failure(IllegalArgumentException("Endpoint URL must include a valid host."))
    }
    val isPrivateOrLocal = isLocalOrLanHost(host)
    if (scheme == "https") {
      if (!allowPrivateHosts && isPrivateOrLocal) {
        return Result.failure(
          IllegalArgumentException("Private or local network hosts are not allowed for this provider.")
        )
      }
      return Result.success(trimmed)
    }
    if (scheme == "http" && allowHttpLocal && allowPrivateHosts && isPrivateOrLocal) {
      return Result.success(trimmed)
    }
    return Result.failure(
      IllegalArgumentException("Only HTTPS endpoints are allowed (HTTP is permitted only for local/LAN hosts on custom endpoints).")
    )
  }

  private fun isLocalOrLanHostSyntax(host: String): Boolean {
    val bare = host.removePrefix("[").removeSuffix("]")
    if (
      bare == "localhost" ||
      bare == "localhost.localdomain" ||
      bare == "127.0.0.1" ||
      bare == "::1" ||
      bare == "0.0.0.0" ||
      bare == "10.0.2.2" ||
      bare.endsWith(".local")
    ) {
      return true
    }
    val parts = bare.split('.')
    if (parts.size == 4) {
      val nums = parts.map { it.toIntOrNull() }
      if (nums.all { it != null && it in 0..255 }) {
        val a = nums[0]!!
        val b = nums[1]!!
        if (a == 10 || a == 127 || a == 0) return true
        if (a == 192 && b == 168) return true
        if (a == 169 && b == 254) return true
        if (a == 172 && b in 16..31) return true
      }
    }
    if (bare.contains(':')) {
      if (bare == "::" || bare == "::1" || bare.startsWith("fe80:") || bare.startsWith("fc") || bare.startsWith("fd")) {
        return true
      }
    }
    return false
  }

  private fun isLocalOrLanHost(host: String): Boolean {
    if (isLocalOrLanHostSyntax(host)) return true
    val bare = host.removePrefix("[").removeSuffix("]")
    return runCatching {
      val addrs = InetAddress.getAllByName(bare)
      addrs.any { addr ->
        val bytes = addr.address
        val isIpv6Ula = bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC
        addr.isLoopbackAddress ||
          addr.isSiteLocalAddress ||
          addr.isLinkLocalAddress ||
          addr.isAnyLocalAddress ||
          addr.isMulticastAddress ||
          isIpv6Ula
      }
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
      var conn: HttpURLConnection? = null
      var reg: kotlinx.coroutines.DisposableHandle? = null
      try {
        val opened = (URL(url).openConnection() as? HttpURLConnection)
          ?: throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = "Endpoint URL must use HTTP or HTTPS.")
        conn = opened
        val jobHandle = currentCoroutineContext()[kotlinx.coroutines.Job]
        reg = jobHandle?.invokeOnCompletion { runCatching { opened.disconnect() } }
        opened.requestMethod = "GET"
        opened.connectTimeout = (timeoutSec.coerceIn(5, 120)) * 1000
        opened.readTimeout = (timeoutSec.coerceIn(5, 120)) * 1000
        opened.instanceFollowRedirects = false
        opened.setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> opened.setRequestProperty(k, v) }

        val code = opened.responseCode
        val stream = if (code in 200..299) opened.inputStream else opened.errorStream
        val body =
          if (code in 200..299) readBoundedText(stream, MAX_JSON_RESPONSE_CHARS, truncateInsteadOfFail = false)
          else readBoundedText(stream, MAX_ERROR_BODY_CHARS, truncateInsteadOfFail = true)
        val headerMap =
          opened.headerFields
            .filterKeys { it != null }
            .mapKeys { it.key.lowercase(Locale.ROOT) }
            .mapValues { it.value.firstOrNull().orEmpty() }
        AiHttpResponse(statusCode = code, body = body, headers = headerMap)
      } catch (e: CancellationException) {
        throw e
      } catch (e: AiProviderException) {
        throw e
      } catch (e: MalformedURLException) {
        throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = e.message ?: "Malformed endpoint URL.", cause = e)
      } catch (e: IllegalArgumentException) {
        throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = e.message ?: "Invalid endpoint URL.", cause = e)
      } catch (e: SocketTimeoutException) {
        throw AiProviderException(AiProviderErrorKind.TIMEOUT, message = "Request timed out after ${timeoutSec}s.", cause = e)
      } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw AiProviderException(AiProviderErrorKind.NETWORK_ERROR, message = e.message ?: "Network error", cause = e)
      } finally {
        reg?.dispose()
        runCatching { conn?.disconnect() }
      }
    }

  override suspend fun postJson(
    url: String,
    headers: Map<String, String>,
    bodyJson: String,
    timeoutSec: Int,
  ): AiHttpResponse =
    withContext(Dispatchers.IO) {
      var conn: HttpURLConnection? = null
      var reg: kotlinx.coroutines.DisposableHandle? = null
      try {
        val opened = (URL(url).openConnection() as? HttpURLConnection)
          ?: throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = "Endpoint URL must use HTTP or HTTPS.")
        conn = opened
        val jobHandle = currentCoroutineContext()[kotlinx.coroutines.Job]
        reg = jobHandle?.invokeOnCompletion { runCatching { opened.disconnect() } }
        opened.requestMethod = "POST"
        opened.doOutput = true
        opened.connectTimeout = 15_000
        opened.readTimeout = (timeoutSec.coerceIn(10, 180)) * 1000
        opened.instanceFollowRedirects = false
        opened.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        opened.setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> opened.setRequestProperty(k, v) }

        opened.outputStream.use { os ->
          os.write(bodyJson.toByteArray(Charsets.UTF_8))
          os.flush()
        }

        val code = opened.responseCode
        val stream = if (code in 200..299) opened.inputStream else opened.errorStream
        val body =
          if (code in 200..299) readBoundedText(stream, MAX_JSON_RESPONSE_CHARS, truncateInsteadOfFail = false)
          else readBoundedText(stream, MAX_ERROR_BODY_CHARS, truncateInsteadOfFail = true)
        val headerMap =
          opened.headerFields
            .filterKeys { it != null }
            .mapKeys { it.key.lowercase(Locale.ROOT) }
            .mapValues { it.value.firstOrNull().orEmpty() }
        AiHttpResponse(statusCode = code, body = body, headers = headerMap)
      } catch (e: CancellationException) {
        throw e
      } catch (e: AiProviderException) {
        throw e
      } catch (e: MalformedURLException) {
        throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = e.message ?: "Malformed endpoint URL.", cause = e)
      } catch (e: IllegalArgumentException) {
        throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = e.message ?: "Invalid endpoint URL.", cause = e)
      } catch (e: SocketTimeoutException) {
        throw AiProviderException(AiProviderErrorKind.TIMEOUT, message = "Request timed out after ${timeoutSec}s.", cause = e)
      } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw AiProviderException(AiProviderErrorKind.NETWORK_ERROR, message = e.message ?: "Network error", cause = e)
      } finally {
        reg?.dispose()
        runCatching { conn?.disconnect() }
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
      var conn: HttpURLConnection? = null
      var reg: kotlinx.coroutines.DisposableHandle? = null
      try {
        val opened = (URL(url).openConnection() as? HttpURLConnection)
          ?: throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = "Endpoint URL must use HTTP or HTTPS.")
        conn = opened
        val jobHandle = currentCoroutineContext()[kotlinx.coroutines.Job]
        reg = jobHandle?.invokeOnCompletion { runCatching { opened.disconnect() } }
        opened.requestMethod = "POST"
        opened.doOutput = true
        opened.connectTimeout = 15_000
        opened.readTimeout = (timeoutSec.coerceIn(10, 180)) * 1000
        opened.instanceFollowRedirects = false
        opened.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        opened.setRequestProperty("Accept", "text/event-stream, application/json")
        headers.forEach { (k, v) -> opened.setRequestProperty(k, v) }

        opened.outputStream.use { os ->
          os.write(bodyJson.toByteArray(Charsets.UTF_8))
          os.flush()
        }

        val code = opened.responseCode
        val headerMap =
          opened.headerFields
            .filterKeys { it != null }
            .mapKeys { it.key.lowercase(Locale.ROOT) }
            .mapValues { it.value.firstOrNull().orEmpty() }

        if (code !in 200..299) {
          val errBody = readBoundedText(opened.errorStream, MAX_ERROR_BODY_CHARS, truncateInsteadOfFail = true)
          return@withContext AiHttpResponse(statusCode = code, body = errBody, headers = headerMap)
        }

        val contentType = (headerMap["content-type"] ?: "").lowercase(Locale.ROOT)
        if (!contentType.contains("text/event-stream") && contentType.contains("application/json")) {
          // Provider returned a single JSON payload instead of SSE
          val jsonBody = readBoundedText(opened.inputStream, MAX_JSON_RESPONSE_CHARS, truncateInsteadOfFail = false)
          return@withContext AiHttpResponse(statusCode = code, body = jsonBody, headers = headerMap)
        }

        val rawFallbackBuf = StringBuilder()
        var sawSseDirective = false
        val reader = opened.inputStream?.bufferedReader(Charsets.UTF_8)
        if (reader != null) {
          var currentEvent: String? = null
          val dataBuffer = StringBuilder()
          var totalStreamChars = 0L
          reader.use { br ->
            while (true) {
              currentCoroutineContext().ensureActive()
              val line = readBoundedLine(br, MAX_SSE_LINE_CHARS) ?: break
              totalStreamChars += line.length + 1
              if (totalStreamChars > MAX_SSE_STREAM_CHARS) {
                throw AiProviderException(
                  AiProviderErrorKind.INVALID_RESPONSE,
                  message = "Streaming response exceeded maximum allowed size.",
                )
              }
              if (line.isEmpty()) {
                if (dataBuffer.isNotEmpty()) {
                  val payload = dataBuffer.toString().trimEnd('\n')
                  dataBuffer.clear()
                  onEvent(currentEvent, payload)
                }
                currentEvent = null
              } else if (line.startsWith(":")) {
                sawSseDirective = true
              } else if (line.startsWith("event:")) {
                sawSseDirective = true
                currentEvent = line.removePrefix("event:").trim()
              } else if (line.startsWith("data:")) {
                sawSseDirective = true
                val chunk = line.removePrefix("data:").trimStart()
                if (dataBuffer.length + chunk.length + 1 > MAX_SSE_EVENT_CHARS) {
                  throw AiProviderException(
                    AiProviderErrorKind.INVALID_RESPONSE,
                    message = "Streaming event exceeded maximum allowed size.",
                  )
                }
                if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                dataBuffer.append(chunk)
              } else if (!sawSseDirective && rawFallbackBuf.length < MAX_JSON_RESPONSE_CHARS) {
                if (rawFallbackBuf.isNotEmpty()) rawFallbackBuf.append('\n')
                val remaining = MAX_JSON_RESPONSE_CHARS - rawFallbackBuf.length
                rawFallbackBuf.append(if (line.length > remaining) line.take(remaining) else line)
              }
            }
            if (dataBuffer.isNotEmpty()) {
              onEvent(currentEvent, dataBuffer.toString().trimEnd('\n'))
            }
          }
        }
        val fallbackBody = if (!sawSseDirective && rawFallbackBuf.isNotBlank()) rawFallbackBuf.toString() else ""
        AiHttpResponse(statusCode = code, body = fallbackBody, headers = headerMap)
      } catch (e: CancellationException) {
        throw e
      } catch (e: AiProviderException) {
        throw e
      } catch (e: MalformedURLException) {
        throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = e.message ?: "Malformed endpoint URL.", cause = e)
      } catch (e: IllegalArgumentException) {
        throw AiProviderException(AiProviderErrorKind.INVALID_ENDPOINT, message = e.message ?: "Invalid endpoint URL.", cause = e)
      } catch (e: SocketTimeoutException) {
        throw AiProviderException(AiProviderErrorKind.TIMEOUT, message = "Stream timed out after ${timeoutSec}s.", cause = e)
      } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw AiProviderException(AiProviderErrorKind.NETWORK_ERROR, message = e.message ?: "Stream network error", cause = e)
      } finally {
        reg?.dispose()
        runCatching { conn?.disconnect() }
      }
    }

  private fun readBoundedText(
    stream: InputStream?,
    maxChars: Int,
    truncateInsteadOfFail: Boolean,
  ): String {
    if (stream == null) return ""
    val sb = StringBuilder()
    val buf = CharArray(4096)
    stream.bufferedReader(Charsets.UTF_8).use { reader ->
      while (true) {
        val read = reader.read(buf)
        if (read < 0) break
        val remaining = maxChars - sb.length
        if (read > remaining) {
          if (truncateInsteadOfFail) {
            if (remaining > 0) sb.appendRange(buf, 0, remaining)
            break
          } else {
            throw AiProviderException(
              AiProviderErrorKind.INVALID_RESPONSE,
              message = "Provider response exceeded maximum allowed size.",
            )
          }
        }
        sb.appendRange(buf, 0, read)
      }
    }
    return sb.toString()
  }

  private fun readBoundedLine(
    reader: Reader,
    maxLineChars: Int,
  ): String? {
    val sb = StringBuilder()
    var sawAny = false
    while (true) {
      val ch = reader.read()
      if (ch == -1) {
        return if (sawAny) sb.toString() else null
      }
      sawAny = true
      if (ch == '\n'.code) {
        return sb.toString()
      }
      if (ch == '\r'.code) {
        reader.mark(1)
        val next = reader.read()
        if (next != '\n'.code && next != -1) {
          reader.reset()
        }
        return sb.toString()
      }
      if (sb.length >= maxLineChars) {
        throw AiProviderException(
          AiProviderErrorKind.INVALID_RESPONSE,
          message = "Streaming line exceeded maximum allowed size.",
        )
      }
      sb.append(ch.toChar())
    }
  }

  companion object {
    private const val MAX_JSON_RESPONSE_CHARS = 2 * 1024 * 1024
    private const val MAX_ERROR_BODY_CHARS = 64 * 1024
    private const val MAX_SSE_LINE_CHARS = 512 * 1024
    private const val MAX_SSE_EVENT_CHARS = 2 * 1024 * 1024
    private const val MAX_SSE_STREAM_CHARS = 16L * 1024 * 1024
  }
}
