package com.example.ai.network

import com.example.ai.model.AiModelOption
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderConfig
import com.example.ai.model.AiProviderId
import com.example.ai.model.CustomAuthScheme
import com.example.ai.model.OpenAiTokenParamMode
import com.example.ai.security.AiSecretRedactor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Locale
import java.util.UUID

class OpenAiCompatibleClient(
  private val transport: AiHttpTransport,
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  suspend fun complete(
    providerId: AiProviderId,
    baseUrl: String,
    apiKey: String?,
    config: AiProviderConfig,
    request: AiCompletionRequest,
    onTextDelta: suspend (String) -> Unit,
  ): AiCompletionResponse {
    val chatPath =
      if (providerId == AiProviderId.CUSTOM) {
        val raw = config.customChatPath.trim().ifBlank { "/chat/completions" }
        if (raw.startsWith("/")) raw else "/$raw"
      } else {
        "/chat/completions"
      }
    val url = "${baseUrl.trimEnd('/')}$chatPath"
    val headers = buildHeaders(providerId, apiKey, config)
    val payload = buildRequestPayload(providerId, config, request)

    val knownSecrets = listOfNotNull(apiKey)

    if (!request.stream) {
      val resp = transport.postJson(url, headers, payload, request.timeoutSec)
      if (resp.statusCode !in 200..299) {
        throw mapHttpError(resp.statusCode, resp.body, resp.headers, knownSecrets)
      }
      return parseNonStreamingResponse(resp.body, knownSecrets)
    }

    val textBuf = StringBuilder()
    val reasoningBuf = StringBuilder()
    var finishReason = ""
    var usage: AiTokenUsage? = null
    val toolAccumulators = sortedMapOf<Int, MutableToolCallBuilder>()

    val streamResp =
      transport.postSseStream(url, headers, payload, request.timeoutSec) { _, data ->
        if (data == "[DONE]") return@postSseStream
        val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@postSseStream
        // Some providers emit mid-stream error objects
        root["error"]?.let { errElem ->
          val msg = extractErrorMessage(errElem)
          throw AiProviderException(
            kind = classifyErrorMessage(400, msg),
            httpStatus = 400,
            message = AiSecretRedactor.redact(msg, knownSecrets),
          )
        }
        parseUsage(root["usage"])?.let { usage = it }

        val choices = root["choices"] as? JsonArray ?: return@postSseStream
        val first = choices.firstOrNull() as? JsonObject ?: return@postSseStream
        first["finish_reason"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) finishReason = it }

        val delta = (first["delta"] as? JsonObject) ?: (first["message"] as? JsonObject) ?: return@postSseStream
        delta["content"]?.jsonPrimitive?.contentOrNull?.let { piece ->
          if (piece.isNotEmpty()) {
            textBuf.append(piece)
            onTextDelta(piece)
          }
        }
        delta["reasoning_content"]?.jsonPrimitive?.contentOrNull?.let { rPiece ->
          reasoningBuf.append(rPiece)
        }

        val toolCallsArr = delta["tool_calls"] as? JsonArray
        toolCallsArr?.forEachIndexed { fallbackIdx, item ->
          val tcObj = item as? JsonObject ?: return@forEachIndexed
          val idx = tcObj["index"]?.jsonPrimitive?.intOrNull ?: fallbackIdx
          val builder = toolAccumulators.getOrPut(idx) { MutableToolCallBuilder() }
          tcObj["id"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) builder.id = it }
          val fnObj = tcObj["function"] as? JsonObject
          if (fnObj != null) {
            fnObj["name"]?.jsonPrimitive?.contentOrNull?.let { namePart ->
              if (namePart.isNotEmpty()) builder.name.append(namePart)
            }
            val argsElem = fnObj["arguments"]
            when (argsElem) {
              is JsonPrimitive -> argsElem.contentOrNull?.let { builder.args.append(it) }
              is JsonObject -> builder.args.append(argsElem.toString())
              else -> {}
            }
          }
        }
      }

    if (streamResp.statusCode !in 200..299) {
      throw mapHttpError(streamResp.statusCode, streamResp.body, streamResp.headers, knownSecrets)
    }

    // Provider returned a single JSON payload instead of SSE
    if (streamResp.body.isNotBlank() && textBuf.isEmpty() && toolAccumulators.isEmpty()) {
      val parsed = parseNonStreamingResponse(streamResp.body, knownSecrets)
      if (parsed.text.isNotEmpty()) onTextDelta(parsed.text)
      return parsed
    }

    val calls =
      toolAccumulators.values
        .filter { it.name.isNotBlank() }
        .mapIndexed { i, b ->
          val rawArgs = b.args.toString().ifBlank { "{}" }
          val isValidObj = runCatching { json.parseToJsonElement(rawArgs) is JsonObject }.getOrDefault(false)
          if (!isValidObj) {
            throw AiProviderException(
              AiProviderErrorKind.INVALID_RESPONSE,
              message = "Streaming tool call '${b.name}' arguments were incomplete or truncated (finishReason=${finishReason.ifBlank { "unknown" }}).",
            )
          }
          AiToolCall(
            id = b.id.ifBlank { "call_${UUID.randomUUID().toString().take(8)}_$i" },
            name = b.name.toString().trim(),
            rawArgumentsJson = rawArgs,
          )
        }

    return AiCompletionResponse(
      text = textBuf.toString(),
      toolCalls = calls,
      reasoningContent = reasoningBuf.toString().takeIf { it.isNotBlank() },
      finishReason = finishReason,
      usage = usage,
    )
  }

  suspend fun listModels(
    providerId: AiProviderId,
    baseUrl: String,
    apiKey: String?,
    config: AiProviderConfig,
    timeoutSec: Int,
  ): List<AiModelOption> {
    val url = "${baseUrl.trimEnd('/')}/models"
    val headers = buildHeaders(providerId, apiKey, config)
    val resp = transport.get(url, headers, timeoutSec)
    val knownSecrets = listOfNotNull(apiKey)
    if (resp.statusCode !in 200..299) {
      throw mapHttpError(resp.statusCode, resp.body, resp.headers, knownSecrets)
    }
    val root =
      runCatching { json.parseToJsonElement(resp.body).jsonObject }.getOrNull()
        ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Malformed /models JSON response.")

    val dataArray = root["data"] as? JsonArray ?: root["models"] as? JsonArray ?: JsonArray(emptyList())
    return dataArray.mapNotNull { elem ->
      val obj = elem as? JsonObject ?: return@mapNotNull null
      val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      if (id.isBlank()) return@mapNotNull null
      val lower = id.lowercase(Locale.ROOT)
      if (providerId != AiProviderId.CUSTOM && isNonChatModelId(lower)) {
        return@mapNotNull null
      }
      val displayName = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: id
      val supportedParams = (obj["supported_parameters"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
      val supportsTools =
        when {
          supportedParams != null -> "tools" in supportedParams || "tool_choice" in supportedParams
          else -> true
        }
      val isReasoning = AiProviderCatalog.isReasoningModelId(id)
      AiModelOption(
        id = id,
        displayName = displayName,
        supportsTools = supportsTools,
        supportsTemperature = !isReasoning,
        isReasoningModel = isReasoning,
      )
    }.distinctBy { it.id }.sortedBy { it.id }
  }

  private fun isNonChatModelId(lower: String): Boolean {
    return listOf(
      "embedding",
      "embed",
      "tts",
      "whisper",
      "transcribe",
      "realtime",
      "audio",
      "dall-e",
      "imagen",
      "veo",
      "moderation",
      "rerank",
      "grok-imagine",
      "grok-image",
      "grok-voice",
      "speech-",
      "music-",
      "mistral-ocr",
      "voxtral",
    ).any { it in lower } || lower.startsWith("sora") || lower.contains("/image")
  }

  private fun buildHeaders(
    providerId: AiProviderId,
    apiKey: String?,
    config: AiProviderConfig,
  ): Map<String, String> {
    val map = linkedMapOf<String, String>()
    val cleanKey = apiKey?.trim().orEmpty()
    if (cleanKey.isNotEmpty()) {
      when (providerId) {
        AiProviderId.CUSTOM -> {
          when (config.customAuthScheme) {
            CustomAuthScheme.BEARER_AUTHORIZATION -> map["Authorization"] = "Bearer $cleanKey"
            CustomAuthScheme.RAW_AUTHORIZATION -> map["Authorization"] = cleanKey
            CustomAuthScheme.X_API_KEY -> map["x-api-key"] = cleanKey
            CustomAuthScheme.CUSTOM_HEADER -> {
              val hName = config.customAuthHeaderName.trim().ifBlank { "Authorization" }
              map[hName] = if (hName.equals("Authorization", ignoreCase = true) && !cleanKey.startsWith("Bearer ", true)) "Bearer $cleanKey" else cleanKey
            }
          }
        }
        else -> {
          map["Authorization"] = "Bearer $cleanKey"
        }
      }
    }
    if (providerId == AiProviderId.OPENROUTER) {
      map["HTTP-Referer"] = "https://github.com/JuggyBob/VoltLab"
      map["X-Title"] = "VoltLab"
    }
    return map
  }

  private fun buildRequestPayload(
    providerId: AiProviderId,
    config: AiProviderConfig,
    request: AiCompletionRequest,
  ): String {
    val isReasoning = AiProviderCatalog.isReasoningModelId(request.modelId)
    val tokenKey =
      when (config.customTokenParamMode) {
        OpenAiTokenParamMode.MAX_COMPLETION_TOKENS -> "max_completion_tokens"
        OpenAiTokenParamMode.MAX_TOKENS -> "max_tokens"
        OpenAiTokenParamMode.AUTO ->
          if (providerId == AiProviderId.OPENAI && isReasoning) "max_completion_tokens" else "max_tokens"
      }

    val obj =
      buildJsonObject {
        put("model", request.modelId)
        put("stream", request.stream)
        put(tokenKey, request.maxOutputTokens.coerceIn(1, 16384))
        if (!isReasoning && request.temperature != null) {
          put("temperature", request.temperature.toDouble().coerceIn(0.0, 2.0))
        }
        put(
          "messages",
          buildJsonArray {
            for (msg in request.messages) {
              when (msg) {
                is AiProtocolMessage.System -> {
                  add(
                    buildJsonObject {
                      put("role", "system")
                      put("content", msg.text)
                    }
                  )
                }
                is AiProtocolMessage.User -> {
                  add(
                    buildJsonObject {
                      put("role", "user")
                      if (msg.images.isEmpty()) {
                        put("content", msg.text)
                      } else {
                        put(
                          "content",
                          buildJsonArray {
                            if (msg.text.isNotEmpty()) {
                              add(
                                buildJsonObject {
                                  put("type", "text")
                                  put("text", msg.text)
                                }
                              )
                            }
                            for (img in msg.images) {
                              add(
                                buildJsonObject {
                                  put("type", "image_url")
                                  put(
                                    "image_url",
                                    buildJsonObject {
                                      put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                    }
                                  )
                                }
                              )
                            }
                          }
                        )
                      }
                    }
                  )
                }
                is AiProtocolMessage.Assistant -> {
                  add(
                    buildJsonObject {
                      put("role", "assistant")
                      if (msg.text.isNotEmpty()) put("content", msg.text) else put("content", JsonNull)
                      if (!msg.reasoningContent.isNullOrBlank()) {
                        put("reasoning_content", msg.reasoningContent)
                      }
                      if (msg.toolCalls.isNotEmpty()) {
                        put(
                          "tool_calls",
                          buildJsonArray {
                            for (tc in msg.toolCalls) {
                              add(
                                buildJsonObject {
                                  put("id", tc.id)
                                  put("type", "function")
                                  put(
                                    "function",
                                    buildJsonObject {
                                      put("name", tc.name)
                                      put("arguments", tc.rawArgumentsJson)
                                    }
                                  )
                                }
                              )
                            }
                          }
                        )
                      }
                    }
                  )
                }
                is AiProtocolMessage.ToolResults -> {
                  for (res in msg.results) {
                    add(
                      buildJsonObject {
                        put("role", "tool")
                        put("tool_call_id", res.toolCallId)
                        put("name", res.toolName)
                        put("content", res.resultJson)
                      }
                    )
                  }
                }
              }
            }
          }
        )
        if (request.tools.isNotEmpty()) {
          put(
            "tools",
            buildJsonArray {
              for (tool in request.tools) {
                add(
                  buildJsonObject {
                    put("type", "function")
                    put(
                      "function",
                      buildJsonObject {
                        put("name", tool.name)
                        put("description", tool.description)
                        put("parameters", tool.parametersSchema)
                      }
                    )
                  }
                )
              }
            }
          )
          put("tool_choice", "auto")
        }
      }
    return obj.toString()
  }

  private fun parseNonStreamingResponse(
    rawBody: String,
    knownSecrets: List<String>,
  ): AiCompletionResponse {
    val root =
      runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Response is not valid JSON.")

    root["error"]?.let { err ->
      val msg = extractErrorMessage(err)
      throw AiProviderException(
        kind = classifyErrorMessage(400, msg),
        httpStatus = 400,
        message = AiSecretRedactor.redact(msg, knownSecrets),
      )
    }

    val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
      ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Provider returned no choices.")

    val finishReason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val message = choice["message"] as? JsonObject
      ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Choice missing message object.")

    val contentText =
      when (val c = message["content"]) {
        is JsonPrimitive -> c.contentOrNull.orEmpty()
        is JsonArray -> c.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }.joinToString("")
        else -> ""
      }
    val reasoning = message["reasoning_content"]?.jsonPrimitive?.contentOrNull

    val toolCalls =
      (message["tool_calls"] as? JsonArray)?.mapIndexedNotNull { idx, elem ->
        val tc = elem as? JsonObject ?: return@mapIndexedNotNull null
        val fn = tc["function"] as? JsonObject ?: return@mapIndexedNotNull null
        val name = fn["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (name.isBlank()) return@mapIndexedNotNull null
        val id = tc["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "call_$idx"
        val argsElem = fn["arguments"]
        val rawArgs =
          when (argsElem) {
            is JsonPrimitive -> argsElem.contentOrNull ?: "{}"
            is JsonObject -> argsElem.toString()
            else -> "{}"
          }
        AiToolCall(id = id, name = name, rawArgumentsJson = rawArgs)
      } ?: emptyList()

    return AiCompletionResponse(
      text = contentText,
      toolCalls = toolCalls,
      reasoningContent = reasoning,
      finishReason = finishReason,
      usage = parseUsage(root["usage"]),
    )
  }

  private fun parseUsage(elem: JsonElement?): AiTokenUsage? {
    val obj = elem as? JsonObject ?: return null
    val inp = obj["prompt_tokens"]?.jsonPrimitive?.intOrNull ?: 0
    val out = obj["completion_tokens"]?.jsonPrimitive?.intOrNull ?: 0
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
        obj["error"]?.let { extractErrorMessage(it) }
          ?: obj["message"]?.jsonPrimitive?.contentOrNull
      }.getOrNull()?.takeIf { it.isNotBlank() } ?: rawBody.take(300).ifBlank { "HTTP $statusCode" }

    val safeMsg = AiSecretRedactor.redact(parsedMsg, knownSecrets)
    val retryAfter = headers["retry-after"]?.trim()?.toIntOrNull()
    val kind = classifyErrorMessage(statusCode, safeMsg)
    return AiProviderException(
      kind = kind,
      httpStatus = statusCode,
      retryAfterSec = retryAfter,
      message = safeMsg,
    )
  }

  private fun extractErrorMessage(err: JsonElement): String {
    return when (err) {
      is JsonObject -> err["message"]?.jsonPrimitive?.contentOrNull ?: err.toString()
      is JsonPrimitive -> err.contentOrNull ?: err.toString()
      else -> err.toString()
    }
  }

  private fun classifyErrorMessage(status: Int, msg: String): AiProviderErrorKind {
    val lower = msg.lowercase(Locale.ROOT)
    return when {
      status == 401 || status == 403 || "invalid api key" in lower || "incorrect api key" in lower || "unauthorized" in lower ->
        AiProviderErrorKind.AUTH_FAILED
      status == 429 || "rate limit" in lower || "quota" in lower || "too many requests" in lower ->
        AiProviderErrorKind.RATE_LIMITED
      ("tool" in lower || "function" in lower) && ("not support" in lower || "unsupported" in lower || "does not support" in lower) ->
        AiProviderErrorKind.TOOLS_UNSUPPORTED
      status == 404 || "model_not_found" in lower || ("model" in lower && "not found" in lower) || "does not exist" in lower ->
        AiProviderErrorKind.MODEL_NOT_FOUND
      status >= 500 -> AiProviderErrorKind.SERVER_ERROR
      else -> AiProviderErrorKind.INVALID_RESPONSE
    }
  }

  private class MutableToolCallBuilder {
    var id: String = ""
    val name: StringBuilder = StringBuilder()
    val args: StringBuilder = StringBuilder()
  }
}
