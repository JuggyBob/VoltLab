package com.example.ai.network

import com.example.ai.model.AiModelOption
import com.example.ai.security.AiSecretRedactor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

class GeminiClient(
  private val transport: AiHttpTransport,
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  suspend fun complete(
    baseUrl: String,
    apiKey: String,
    request: AiCompletionRequest,
    onTextDelta: suspend (String) -> Unit,
  ): AiCompletionResponse {
    val cleanModel = request.modelId.trim().removePrefix("models/")
    val encodedModel = URLEncoder.encode(cleanModel, "UTF-8").replace("+", "%20")
    val endpoint =
      if (request.stream) {
        "${baseUrl.trimEnd('/')}/models/$encodedModel:streamGenerateContent?alt=sse"
      } else {
        "${baseUrl.trimEnd('/')}/models/$encodedModel:generateContent"
      }

    val headers = mapOf("x-goog-api-key" to apiKey.trim())
    val payload = buildRequestPayload(request)
    val knownSecrets = listOf(apiKey)

    if (!request.stream) {
      val resp = transport.postJson(endpoint, headers, payload, request.timeoutSec)
      if (resp.statusCode !in 200..299) {
        throw mapHttpError(resp.statusCode, resp.body, resp.headers, knownSecrets)
      }
      return parseSingleResponse(resp.body, knownSecrets)
    }

    val textBuf = StringBuilder()
    val collectedCalls = mutableListOf<AiToolCall>()
    var finishReason = ""
    var usage: AiTokenUsage? = null

    val streamResp =
      transport.postSseStream(endpoint, headers, payload, request.timeoutSec) { _, data ->
        if (data == "[DONE]") return@postSseStream
        val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@postSseStream
        root["error"]?.let { err ->
          val msg = (err as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull ?: err.toString()
          throw AiProviderException(
            kind = classifyError(400, msg),
            httpStatus = 400,
            message = AiSecretRedactor.redact(msg, knownSecrets),
          )
        }
        parseUsage(root["usageMetadata"])?.let { usage = it }

        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return@postSseStream
        candidate["finishReason"]?.jsonPrimitive?.contentOrNull?.let { finishReason = it }
        val content = candidate["content"] as? JsonObject ?: return@postSseStream
        val parts = content["parts"] as? JsonArray ?: return@postSseStream

        for (partElem in parts) {
          val part = partElem as? JsonObject ?: continue
          val isThought =
            part["thought"]?.jsonPrimitive?.booleanOrNull == true ||
              part["thought"]?.jsonPrimitive?.contentOrNull == "true"
          val textPiece = part["text"]?.jsonPrimitive?.contentOrNull
          if (!isThought && !textPiece.isNullOrEmpty()) {
            textBuf.append(textPiece)
            onTextDelta(textPiece)
          }
          val fc = part["functionCall"] as? JsonObject
          if (fc != null) {
            extractFunctionCall(fc, part)?.let { collectedCalls.add(it) }
          }
        }
      }

    if (streamResp.statusCode !in 200..299) {
      throw mapHttpError(streamResp.statusCode, streamResp.body, streamResp.headers, knownSecrets)
    }
    if (streamResp.body.isNotBlank() && textBuf.isEmpty() && collectedCalls.isEmpty()) {
      val parsed = parseSingleResponse(streamResp.body, knownSecrets)
      if (parsed.text.isNotEmpty()) onTextDelta(parsed.text)
      return parsed
    }

    return AiCompletionResponse(
      text = textBuf.toString(),
      toolCalls = collectedCalls,
      finishReason = finishReason,
      usage = usage,
    )
  }

  suspend fun listModels(
    baseUrl: String,
    apiKey: String,
    timeoutSec: Int,
  ): List<AiModelOption> {
    val headers = mapOf("x-goog-api-key" to apiKey.trim())
    val knownSecrets = listOf(apiKey)
    val collected = mutableListOf<AiModelOption>()
    var pageToken: String? = null
    val seenTokens = mutableSetOf<String>()

    for (page in 0 until 10) {
      val url =
        if (pageToken == null) "${baseUrl.trimEnd('/')}/models"
        else "${baseUrl.trimEnd('/')}/models?pageToken=${URLEncoder.encode(pageToken, "UTF-8")}"
      val resp = transport.get(url, headers, timeoutSec)
      if (resp.statusCode !in 200..299) {
        throw mapHttpError(resp.statusCode, resp.body, resp.headers, knownSecrets)
      }
      val root =
        runCatching { json.parseToJsonElement(resp.body).jsonObject }.getOrNull()
          ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Malformed Gemini /models response.")

      val models = root["models"] as? JsonArray ?: JsonArray(emptyList())
      models.mapNotNullTo(collected) { elem ->
        val obj = elem as? JsonObject ?: return@mapNotNullTo null
        val methods = (obj["supportedGenerationMethods"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        if ("generateContent" !in methods) return@mapNotNullTo null
        val fullName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val id = fullName.removePrefix("models/")
        if (id.isBlank()) return@mapNotNullTo null
        val lower = id.lowercase(Locale.ROOT)
        if (
          listOf("embedding", "imagen", "veo", "lyria", "-tts", "native-audio", "live", "aqa", "robotics", "decision")
            .any { it in lower }
        ) {
          return@mapNotNullTo null
        }
        val display = obj["displayName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: id
        AiModelOption(
          id = id,
          displayName = display,
          supportsTools = !lower.contains("gemma"),
          supportsTemperature = true,
        )
      }
      val nextToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
      if (nextToken == null || !seenTokens.add(nextToken)) break
      pageToken = nextToken
    }
    return collected.distinctBy { it.id }
  }

  private fun extractFunctionCall(fc: JsonObject, part: JsonObject): AiToolCall? {
    val fnName = fc["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (fnName.isEmpty()) return null
    val callId = fc["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
    val argsJson = (fc["args"] as? JsonObject)?.toString() ?: "{}"
    val sig =
      part["thoughtSignature"]?.jsonPrimitive?.contentOrNull
        ?: part["thought_signature"]?.jsonPrimitive?.contentOrNull
    val meta = buildMap {
      if (!sig.isNullOrBlank()) put(META_THOUGHT_SIGNATURE, sig)
      if (!callId.isNullOrBlank()) put(META_CALL_ID, callId)
    }
    return AiToolCall(
      id = callId ?: "gemini_${UUID.randomUUID().toString().take(8)}",
      name = fnName,
      rawArgumentsJson = argsJson,
      metadata = meta,
    )
  }

  private fun buildRequestPayload(request: AiCompletionRequest): String {
    val systemTexts = request.messages.filterIsInstance<AiProtocolMessage.System>().map { it.text }.filter { it.isNotBlank() }
    val callLookup = mutableMapOf<String, AiToolCall>()
    val turns = mutableListOf<Pair<String, MutableList<JsonObject>>>()

    fun appendTurn(role: String, parts: List<JsonObject>) {
      if (parts.isEmpty()) return
      if (turns.isNotEmpty() && turns.last().first == role) {
        turns.last().second.addAll(parts)
      } else {
        turns.add(role to parts.toMutableList())
      }
    }

    for (msg in request.messages) {
      when (msg) {
        is AiProtocolMessage.System -> {}
        is AiProtocolMessage.User -> {
          val parts = mutableListOf<JsonObject>()
          if (msg.text.isNotEmpty()) {
            parts.add(buildJsonObject { put("text", msg.text) })
          }
          for (img in msg.images) {
            parts.add(
              buildJsonObject {
                put(
                  "inlineData",
                  buildJsonObject {
                    put("mimeType", img.mimeType)
                    put("data", img.base64Data)
                  }
                )
              }
            )
          }
          if (parts.isNotEmpty()) {
            appendTurn("user", parts)
          }
        }
        is AiProtocolMessage.Assistant -> {
          val parts = mutableListOf<JsonObject>()
          if (msg.text.isNotEmpty()) {
            parts.add(buildJsonObject { put("text", msg.text) })
          }
          for (tc in msg.toolCalls) {
            callLookup[tc.id] = tc
            val argsObj =
              runCatching { json.parseToJsonElement(tc.rawArgumentsJson).jsonObject }
                .getOrDefault(JsonObject(emptyMap()))
            parts.add(
              buildJsonObject {
                tc.metadata[META_THOUGHT_SIGNATURE]?.takeIf { it.isNotBlank() }?.let { sig ->
                  put("thoughtSignature", sig)
                }
                put(
                  "functionCall",
                  buildJsonObject {
                    tc.metadata[META_CALL_ID]?.takeIf { it.isNotBlank() }?.let { cid ->
                      put("id", cid)
                    }
                    put("name", tc.name)
                    put("args", argsObj)
                  }
                )
              }
            )
          }
          appendTurn("model", parts)
        }
        is AiProtocolMessage.ToolResults -> {
          // Gemini generateContent strictly requires role "user" (never "function") for functionResponse parts.
          val parts =
            msg.results.map { res ->
              val parsedObj = runCatching { json.parseToJsonElement(res.resultJson).jsonObject }.getOrNull()
              val responseObj =
                parsedObj ?: buildJsonObject {
                  put(if (res.isError) "error" else "output", res.resultJson)
                }
              val callId = callLookup[res.toolCallId]?.metadata?.get(META_CALL_ID)?.takeIf { it.isNotBlank() }
              buildJsonObject {
                put(
                  "functionResponse",
                  buildJsonObject {
                    if (callId != null) put("id", callId)
                    put("name", res.toolName)
                    put("response", responseObj)
                  }
                )
              }
            }
          appendTurn("user", parts)
        }
      }
    }

    val payload =
      buildJsonObject {
        if (systemTexts.isNotEmpty()) {
          put(
            "systemInstruction",
            buildJsonObject {
              put("parts", buildJsonArray { add(buildJsonObject { put("text", systemTexts.joinToString("\n\n")) }) })
            }
          )
        }

        put(
          "contents",
          buildJsonArray {
            for ((role, parts) in turns) {
              add(
                buildJsonObject {
                  put("role", role)
                  put(
                    "parts",
                    buildJsonArray {
                      parts.forEach { add(it) }
                    }
                  )
                }
              )
            }
          }
        )

        if (request.tools.isNotEmpty()) {
          put(
            "tools",
            buildJsonArray {
              add(
                buildJsonObject {
                  put(
                    "functionDeclarations",
                    buildJsonArray {
                      for (tool in request.tools) {
                        add(
                          buildJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", tool.parametersSchema)
                          }
                        )
                      }
                    }
                  )
                }
              )
            }
          )
        }

        put(
          "generationConfig",
          buildJsonObject {
            put("maxOutputTokens", request.maxOutputTokens.coerceIn(1, 16384))
            request.temperature?.let { put("temperature", it.toDouble().coerceIn(0.0, 2.0)) }
          }
        )
      }
    return payload.toString()
  }

  private fun parseSingleResponse(
    rawBody: String,
    knownSecrets: List<String>,
  ): AiCompletionResponse {
    val root =
      runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Invalid Gemini JSON response.")

    root["error"]?.let { err ->
      val msg = (err as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull ?: err.toString()
      throw AiProviderException(
        kind = classifyError(400, msg),
        httpStatus = 400,
        message = AiSecretRedactor.redact(msg, knownSecrets),
      )
    }

    val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
      ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Gemini returned no candidates.")

    val finishReason = candidate["finishReason"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val parts = (candidate["content"] as? JsonObject)?.get("parts") as? JsonArray ?: JsonArray(emptyList())

    val textBuf = StringBuilder()
    val calls = mutableListOf<AiToolCall>()
    for (partElem in parts) {
      val part = partElem as? JsonObject ?: continue
      val isThought =
        part["thought"]?.jsonPrimitive?.booleanOrNull == true ||
          part["thought"]?.jsonPrimitive?.contentOrNull == "true"
      if (!isThought) {
        part["text"]?.jsonPrimitive?.contentOrNull?.let { textBuf.append(it) }
      }
      val fc = part["functionCall"] as? JsonObject
      if (fc != null) {
        extractFunctionCall(fc, part)?.let { calls.add(it) }
      }
    }

    return AiCompletionResponse(
      text = textBuf.toString(),
      toolCalls = calls,
      finishReason = finishReason,
      usage = parseUsage(root["usageMetadata"]),
    )
  }

  private fun parseUsage(elem: JsonElement?): AiTokenUsage? {
    val obj = elem as? JsonObject ?: return null
    val inp = obj["promptTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
    val out = obj["candidatesTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
    return if (inp == 0 && out == 0) null else AiTokenUsage(inp, out)
  }

  private fun mapHttpError(
    statusCode: Int,
    rawBody: String,
    headers: Map<String, String>,
    knownSecrets: List<String>,
  ): AiProviderException {
    val parsedMsg =
      runCatching {
        val obj = json.parseToJsonElement(rawBody).jsonObject
        (obj["error"] as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
          ?: obj["message"]?.jsonPrimitive?.contentOrNull
      }.getOrNull()?.takeIf { it.isNotBlank() } ?: rawBody.take(300).ifBlank { "HTTP $statusCode" }

    val safeMsg = AiSecretRedactor.redact(parsedMsg, knownSecrets)
    return AiProviderException(
      kind = classifyError(statusCode, safeMsg),
      httpStatus = statusCode,
      retryAfterSec = headers["retry-after"]?.trim()?.toIntOrNull(),
      message = safeMsg,
    )
  }

  private fun classifyError(status: Int, msg: String): AiProviderErrorKind {
    val lower = msg.lowercase(Locale.ROOT)
    return when {
      status == 401 || status == 403 || "api key not valid" in lower || "api_key_invalid" in lower || "permission_denied" in lower ->
        AiProviderErrorKind.AUTH_FAILED
      status == 429 || "resource_exhausted" in lower || "quota" in lower || "rate limit" in lower ->
        AiProviderErrorKind.RATE_LIMITED
      "function calling is not enabled" in lower || ("tools" in lower && "not supported" in lower) ->
        AiProviderErrorKind.TOOLS_UNSUPPORTED
      status == 404 || ("not found" in lower && "model" in lower) ->
        AiProviderErrorKind.MODEL_NOT_FOUND
      status >= 500 -> AiProviderErrorKind.SERVER_ERROR
      else -> AiProviderErrorKind.INVALID_RESPONSE
    }
  }

  companion object {
    const val META_THOUGHT_SIGNATURE = "thoughtSignature"
    const val META_CALL_ID = "callId"
  }
}
