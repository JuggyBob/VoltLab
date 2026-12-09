package com.example.ai.network

import com.example.ai.model.AiModelOption
import com.example.ai.security.AiSecretRedactor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

class AnthropicClient(
  private val transport: AiHttpTransport,
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  suspend fun complete(
    baseUrl: String,
    apiKey: String,
    request: AiCompletionRequest,
    onTextDelta: suspend (String) -> Unit,
  ): AiCompletionResponse {
    val url = "${baseUrl.trimEnd('/')}/messages"
    val headers =
      mapOf(
        "x-api-key" to apiKey.trim(),
        "anthropic-version" to ANTHROPIC_VERSION,
      )
    val payload = buildRequestPayload(request)
    val knownSecrets = listOf(apiKey)

    if (!request.stream) {
      val resp = transport.postJson(url, headers, payload, request.timeoutSec)
      if (resp.statusCode !in 200..299) {
        throw mapHttpError(resp.statusCode, resp.body, resp.headers, knownSecrets)
      }
      return parseNonStreamingResponse(resp.body, knownSecrets)
    }

    val textBuf = StringBuilder()
    var finishReason = ""
    var inputTokens = 0
    var outputTokens = 0
    val blocks = sortedMapOf<Int, MutableBlock>()

    val streamResp =
      transport.postSseStream(url, headers, payload, request.timeoutSec) { eventName, data ->
        if (data.isBlank() || data == "[DONE]") return@postSseStream
        val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@postSseStream
        val type = root["type"]?.jsonPrimitive?.contentOrNull ?: eventName.orEmpty()

        when (type) {
          "error" -> {
            val errObj = root["error"] as? JsonObject
            val msg = errObj?.get("message")?.jsonPrimitive?.contentOrNull ?: root.toString()
            throw AiProviderException(
              kind = classifyError(400, msg),
              httpStatus = 400,
              message = AiSecretRedactor.redact(msg, knownSecrets),
            )
          }
          "message_start" -> {
            val msgObj = root["message"] as? JsonObject
            val usageObj = msgObj?.get("usage") as? JsonObject
            usageObj?.get("input_tokens")?.jsonPrimitive?.intOrNull?.let { inputTokens = it }
          }
          "content_block_start" -> {
            val idx = root["index"]?.jsonPrimitive?.intOrNull ?: return@postSseStream
            val cb = root["content_block"] as? JsonObject ?: return@postSseStream
            val cbType = cb["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (cbType == "tool_use") {
              val id = cb["id"]?.jsonPrimitive?.contentOrNull ?: "toolu_${UUID.randomUUID().toString().take(8)}"
              val name = cb["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
              val initialInput = (cb["input"] as? JsonObject)?.takeIf { it.isNotEmpty() }?.toString().orEmpty()
              blocks[idx] = MutableBlock(isToolUse = true, id = id, name = name, jsonBuf = StringBuilder(initialInput))
            } else if (cbType == "text") {
              blocks[idx] = MutableBlock(isToolUse = false)
            }
          }
          "content_block_delta" -> {
            val idx = root["index"]?.jsonPrimitive?.intOrNull ?: return@postSseStream
            val delta = root["delta"] as? JsonObject ?: return@postSseStream
            val deltaType = delta["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            when (deltaType) {
              "text_delta" -> {
                val piece = delta["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (piece.isNotEmpty()) {
                  textBuf.append(piece)
                  onTextDelta(piece)
                }
              }
              "input_json_delta" -> {
                val part = delta["partial_json"]?.jsonPrimitive?.contentOrNull.orEmpty()
                blocks[idx]?.jsonBuf?.append(part)
              }
            }
          }
          "content_block_stop" -> {
            val idx = root["index"]?.jsonPrimitive?.intOrNull ?: return@postSseStream
            blocks[idx]?.completed = true
          }
          "message_delta" -> {
            val delta = root["delta"] as? JsonObject
            delta?.get("stop_reason")?.jsonPrimitive?.contentOrNull?.let { finishReason = it }
            val usageObj = root["usage"] as? JsonObject
            usageObj?.get("output_tokens")?.jsonPrimitive?.intOrNull?.let { outputTokens = it }
          }
        }
      }

    if (streamResp.statusCode !in 200..299) {
      throw mapHttpError(streamResp.statusCode, streamResp.body, streamResp.headers, knownSecrets)
    }
    if (streamResp.body.isNotBlank() && textBuf.isEmpty() && blocks.values.none { it.isToolUse }) {
      val parsed = parseNonStreamingResponse(streamResp.body, knownSecrets)
      if (parsed.text.isNotEmpty()) onTextDelta(parsed.text)
      return parsed
    }

    val toolCalls =
      blocks.values
        .filter { it.isToolUse && it.name.isNotBlank() }
        .map { b ->
          AiToolCall(
            id = b.id,
            name = b.name,
            rawArgumentsJson = b.jsonBuf.toString().ifBlank { "{}" },
          )
        }

    return AiCompletionResponse(
      text = textBuf.toString(),
      toolCalls = toolCalls,
      finishReason = finishReason,
      usage = if (inputTokens > 0 || outputTokens > 0) AiTokenUsage(inputTokens, outputTokens) else null,
    )
  }

  suspend fun listModels(
    baseUrl: String,
    apiKey: String,
    timeoutSec: Int,
  ): List<AiModelOption> {
    val url = "${baseUrl.trimEnd('/')}/models"
    val headers =
      mapOf(
        "x-api-key" to apiKey.trim(),
        "anthropic-version" to ANTHROPIC_VERSION,
      )
    val resp = transport.get(url, headers, timeoutSec)
    val knownSecrets = listOf(apiKey)
    if (resp.statusCode !in 200..299) {
      throw mapHttpError(resp.statusCode, resp.body, resp.headers, knownSecrets)
    }
    val root =
      runCatching { json.parseToJsonElement(resp.body).jsonObject }.getOrNull()
        ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Malformed Anthropic /models JSON response.")

    val data = root["data"] as? JsonArray ?: JsonArray(emptyList())
    return data.mapNotNull { elem ->
      val obj = elem as? JsonObject ?: return@mapNotNull null
      val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      if (id.isBlank()) return@mapNotNull null
      val display = obj["display_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: id
      AiModelOption(id = id, displayName = display, supportsTools = true, supportsTemperature = true)
    }.distinctBy { it.id }
  }

  private fun buildRequestPayload(request: AiCompletionRequest): String {
    val systemPrompt =
      request.messages.filterIsInstance<AiProtocolMessage.System>().joinToString("\n\n") { it.text }.trim()

    val payload =
      buildJsonObject {
        put("model", request.modelId)
        put("max_tokens", request.maxOutputTokens.coerceAtLeast(128))
        put("stream", request.stream)
        request.temperature?.let { put("temperature", it.toDouble().coerceIn(0.0, 1.0)) }
        if (systemPrompt.isNotEmpty()) {
          put("system", systemPrompt)
        }
        put(
          "messages",
          buildJsonArray {
            for (msg in request.messages) {
              when (msg) {
                is AiProtocolMessage.System -> {}
                is AiProtocolMessage.User -> {
                  add(
                    buildJsonObject {
                      put("role", "user")
                      put("content", msg.text)
                    }
                  )
                }
                is AiProtocolMessage.Assistant -> {
                  add(
                    buildJsonObject {
                      put("role", "assistant")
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
                          for (tc in msg.toolCalls) {
                            val inputObj =
                              runCatching { json.parseToJsonElement(tc.rawArgumentsJson).jsonObject }
                                .getOrDefault(JsonObject(emptyMap()))
                            add(
                              buildJsonObject {
                                put("type", "tool_use")
                                put("id", tc.id)
                                put("name", tc.name)
                                put("input", inputObj)
                              }
                            )
                          }
                        }
                      )
                    }
                  )
                }
                is AiProtocolMessage.ToolResults -> {
                  add(
                    buildJsonObject {
                      put("role", "user")
                      put(
                        "content",
                        buildJsonArray {
                          for (res in msg.results) {
                            add(
                              buildJsonObject {
                                put("type", "tool_result")
                                put("tool_use_id", res.toolCallId)
                                put("content", res.resultJson)
                                if (res.isError) put("is_error", true)
                              }
                            )
                          }
                        }
                      )
                    }
                  )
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
                    put("name", tool.name)
                    put("description", tool.description)
                    put("input_schema", tool.parametersSchema)
                  }
                )
              }
            }
          )
        }
      }
    return payload.toString()
  }

  private fun parseNonStreamingResponse(
    rawBody: String,
    knownSecrets: List<String>,
  ): AiCompletionResponse {
    val root =
      runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        ?: throw AiProviderException(AiProviderErrorKind.INVALID_RESPONSE, message = "Invalid Anthropic JSON response.")

    root["error"]?.let { err ->
      val msg = (err as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull ?: err.toString()
      throw AiProviderException(
        kind = classifyError(400, msg),
        httpStatus = 400,
        message = AiSecretRedactor.redact(msg, knownSecrets),
      )
    }

    val contentBlocks = root["content"] as? JsonArray ?: JsonArray(emptyList())
    val textBuf = StringBuilder()
    val calls = mutableListOf<AiToolCall>()
    for (item in contentBlocks) {
      val block = item as? JsonObject ?: continue
      when (block["type"]?.jsonPrimitive?.contentOrNull) {
        "text" -> block["text"]?.jsonPrimitive?.contentOrNull?.let { textBuf.append(it) }
        "tool_use" -> {
          val id = block["id"]?.jsonPrimitive?.contentOrNull ?: "toolu_${UUID.randomUUID().toString().take(8)}"
          val name = block["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
          val input = (block["input"] as? JsonObject)?.toString() ?: "{}"
          if (name.isNotBlank()) {
            calls.add(AiToolCall(id = id, name = name, rawArgumentsJson = input))
          }
        }
      }
    }

    val usageObj = root["usage"] as? JsonObject
    val usage =
      usageObj?.let {
        AiTokenUsage(
          inputTokens = it["input_tokens"]?.jsonPrimitive?.intOrNull ?: 0,
          outputTokens = it["output_tokens"]?.jsonPrimitive?.intOrNull ?: 0,
        )
      }

    return AiCompletionResponse(
      text = textBuf.toString(),
      toolCalls = calls,
      finishReason = root["stop_reason"]?.jsonPrimitive?.contentOrNull.orEmpty(),
      usage = usage,
    )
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
    val lower = msg.lowercase()
    return when {
      status == 401 || status == 403 || "authentication_error" in lower || "invalid x-api-key" in lower ->
        AiProviderErrorKind.AUTH_FAILED
      status == 429 || status == 529 || "rate_limit" in lower || "overloaded" in lower ->
        AiProviderErrorKind.RATE_LIMITED
      status == 404 || "not_found_error" in lower || ("model" in lower && "not found" in lower) ->
        AiProviderErrorKind.MODEL_NOT_FOUND
      status >= 500 -> AiProviderErrorKind.SERVER_ERROR
      else -> AiProviderErrorKind.INVALID_RESPONSE
    }
  }

  private class MutableBlock(
    val isToolUse: Boolean,
    val id: String = "",
    val name: String = "",
    val jsonBuf: StringBuilder = StringBuilder(),
    var completed: Boolean = false,
  )

  companion object {
    const val ANTHROPIC_VERSION = "2023-06-01"
  }
}
