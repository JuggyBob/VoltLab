package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.data.AiConversationRepository
import com.example.ai.model.AiChatMessage
import com.example.ai.model.AiChatRole
import com.example.ai.model.AiConversationThread
import com.example.ai.model.AiProjectConversationsFile
import com.example.ai.model.AiProviderConfig
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.model.AiToolActivityState
import com.example.ai.model.CustomAuthScheme
import com.example.ai.network.AiCompletionRequest
import com.example.ai.network.AiEndpointValidator
import com.example.ai.network.AiHttpResponse
import com.example.ai.network.AiHttpTransport
import com.example.ai.network.AiProtocolMessage
import com.example.ai.network.AiProviderErrorKind
import com.example.ai.network.AiProviderException
import com.example.ai.network.AiProviderRouter
import com.example.ai.network.AiToolCall
import com.example.ai.network.AiToolExecutionMessage
import com.example.ai.network.AnthropicClient
import com.example.ai.network.GeminiClient
import com.example.ai.network.OpenAiCompatibleClient
import com.example.ai.security.AiKeyVault
import com.example.ai.security.AiSecretRedactor
import com.example.ai.security.EphemeralAesGcmTestBackend
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiSecurityAndProvidersUnitTest {

  private fun tempDir(): File = Files.createTempDirectory("voltlab_ai_test").toFile()

  @Test
  fun keyVault_encryptsStoresMasksAndIsolatesProviders() {
    val dir = tempDir()
    val vaultFile = File(dir, "vault/ai_keys.enc")
    val vault = AiKeyVault(vaultFile, EphemeralAesGcmTestBackend())

    val geminiKey = "AIzaSyTestSecretKey_1234567890"
    val openAiKey = "sk-proj-testSecretOpenAi_abcdef1234"
    val anthropicKey = "sk-ant-api03-testSecretAnthropic_9876"

    assertTrue(vault.saveApiKey(AiProviderId.GEMINI, geminiKey))
    assertTrue(vault.saveApiKey(AiProviderId.OPENAI, openAiKey))
    assertTrue(vault.saveApiKey(AiProviderId.ANTHROPIC, anthropicKey))

    // Raw file on disk must never contain plaintext keys
    val diskText = vaultFile.readText()
    assertFalse(diskText.contains(geminiKey))
    assertFalse(diskText.contains(openAiKey))
    assertFalse(diskText.contains(anthropicKey))

    assertEquals(geminiKey, vault.getApiKey(AiProviderId.GEMINI))
    assertEquals(openAiKey, vault.getApiKey(AiProviderId.OPENAI))
    assertEquals(anthropicKey, vault.getApiKey(AiProviderId.ANTHROPIC))
    assertNull(vault.getApiKey(AiProviderId.XAI))

    val meta = vault.getAllKeyMetadata()
    assertTrue(meta.getValue(AiProviderId.GEMINI).isConfigured)
    assertFalse(meta.getValue(AiProviderId.GEMINI).maskedPreview.contains("1234567890"))
    assertTrue(meta.getValue(AiProviderId.GEMINI).maskedPreview.endsWith("7890"))
    assertFalse(meta.getValue(AiProviderId.XAI).isConfigured)

    // Delete one provider keeps others intact
    vault.deleteApiKey(AiProviderId.OPENAI)
    assertNull(vault.getApiKey(AiProviderId.OPENAI))
    assertEquals(geminiKey, vault.getApiKey(AiProviderId.GEMINI))

    // Corrupted vault file recovers gracefully without crashing
    vaultFile.writeText("{corrupted-json!!")
    assertNull(vault.getApiKey(AiProviderId.GEMINI))
  }

  @Test
  fun secretRedactor_andConversationRepository_scrubKeysAndResetStreaming() = runBlocking {
    val secret = "sk-secret-value-xyz-99999999"
    val leaked = "Error calling https://api.openai.com with key $secret and AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz"
    val redacted = AiSecretRedactor.redact(leaked, listOf(secret))
    assertFalse(redacted.contains(secret))
    assertFalse(redacted.contains("AIzaSyAbCdEf"))
    assertTrue(redacted.contains("[REDACTED_API_KEY]"))

    val repo = AiConversationRepository(File(tempDir(), "chats"))
    val data =
      AiProjectConversationsFile(
        projectId = "proj_1",
        activeThreadId = "t1",
        threads =
          listOf(
            AiConversationThread(
              id = "t1",
              projectId = "proj_1",
              title = "Debug",
              messages =
                listOf(
                  AiChatMessage(
                    id = "m1",
                    role = AiChatRole.ASSISTANT,
                    text = "Checked key $secret",
                    isStreaming = true,
                    toolActivities =
                      listOf(
                        AiToolActivityItem(
                          id = "a1",
                          toolName = "get_circuit_overview",
                          summary = "Inspect",
                          detail = "token=$secret",
                          state = AiToolActivityState.SUCCEEDED,
                        )
                      ),
                  )
                ),
            )
          ),
      )
    repo.saveProjectConversations(data, listOf(secret))
    val loaded = repo.loadProjectConversations("proj_1")
    val msg = loaded.threads.first().messages.first()
    assertFalse(msg.isStreaming)
    assertFalse(msg.text.contains(secret))
    assertFalse(msg.toolActivities.first().detail.contains(secret))
  }

  @Test
  fun endpointValidator_enforcesHttpsWithLocalException() {
    assertTrue(AiEndpointValidator.validateAndNormalizeBaseUrl("https://api.openai.com/v1/").isSuccess)
    assertTrue(AiEndpointValidator.validateAndNormalizeBaseUrl("http://localhost:11434/v1").isSuccess)
    assertTrue(AiEndpointValidator.validateAndNormalizeBaseUrl("http://192.168.1.42:8080/v1").isSuccess)
    assertTrue(AiEndpointValidator.validateAndNormalizeBaseUrl("http://api.public-example.com/v1").isFailure)
    assertTrue(AiEndpointValidator.validateAndNormalizeBaseUrl("").isFailure)
    assertTrue(AiEndpointValidator.validateAndNormalizeBaseUrl("ftp://example.com").isFailure)
  }

  @Test
  fun openAiCompatibleClient_parsesToolCallsReasoningParamsAndStreams() = runBlocking {
    val recordedRequests = mutableListOf<Pair<String, String>>()
    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int): AiHttpResponse {
          return AiHttpResponse(
            200,
            """{"data":[{"id":"gpt-4.1-mini"},{"id":"o4-mini"}]}""",
          )
        }

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          recordedRequests += url to bodyJson
          return AiHttpResponse(
            200,
            """{
              "choices": [{
                "finish_reason": "tool_calls",
                "message": {
                  "role": "assistant",
                  "content": null,
                  "tool_calls": [{
                    "id": "call_1",
                    "type": "function",
                    "function": {"name": "inspect_component", "arguments": "{\"componentId\":\"r1\"}"}
                  }]
                }
              }],
              "usage": {"prompt_tokens": 120, "completion_tokens": 24}
            }""",
          )
        }

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ): AiHttpResponse {
          onEvent(null, """{"choices":[{"delta":{"content":"Hello "}}]}""")
          onEvent(null, """{"choices":[{"delta":{"content":"VoltLab"},"finish_reason":"stop"}]}""")
          onEvent(null, "[DONE]")
          return AiHttpResponse(200, "")
        }
      }

    val client = OpenAiCompatibleClient(transport)
    val cfg = AiProviderConfig(customAuthScheme = CustomAuthScheme.BEARER_AUTHORIZATION)
    val models = client.listModels(AiProviderId.OPENAI, "https://api.openai.com/v1", "sk-test", cfg, 20)
    assertEquals(2, models.size)
    assertTrue(models.first { it.id == "o4-mini" }.isReasoningModel)

    // Reasoning model uses max_completion_tokens and omits temperature
    val resp =
      client.complete(
        providerId = AiProviderId.OPENAI,
        baseUrl = "https://api.openai.com/v1",
        apiKey = "sk-test",
        config = cfg,
        request =
          AiCompletionRequest(
            modelId = "o4-mini",
            messages = listOf(AiProtocolMessage.User("Inspect R1")),
            stream = false,
            maxOutputTokens = 1024,
            temperature = null,
          ),
      ) {}
    assertEquals(1, resp.toolCalls.size)
    assertEquals("inspect_component", resp.toolCalls.first().name)
    val sentBody = Json.parseToJsonElement(recordedRequests.first().second).jsonObject
    assertTrue("max_completion_tokens" in sentBody)
    assertFalse("temperature" in sentBody)

    // Streaming delta check
    val streamed = StringBuilder()
    val streamResp =
      client.complete(
        providerId = AiProviderId.OPENAI,
        baseUrl = "https://api.openai.com/v1",
        apiKey = "sk-test",
        config = cfg,
        request =
          AiCompletionRequest(
            modelId = "gpt-4.1-mini",
            messages = listOf(AiProtocolMessage.User("Hi")),
            stream = true,
          ),
      ) { streamed.append(it) }
    assertEquals("Hello VoltLab", streamed.toString())
    assertEquals("Hello VoltLab", streamResp.text)
  }

  @Test
  fun geminiClient_preservesThoughtSignatureAndBuildsFunctionResponses() = runBlocking {
    val postedPayloads = mutableListOf<String>()
    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int): AiHttpResponse =
          AiHttpResponse(
            200,
            """{"models":[{"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","supportedGenerationMethods":["generateContent"]}]}""",
          )

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          assertEquals("AIzaTestKey_999", headers["x-goog-api-key"])
          postedPayloads += bodyJson
          return AiHttpResponse(
            200,
            """{
              "candidates": [{
                "finishReason": "STOP",
                "content": {
                  "role": "model",
                  "parts": [{
                    "functionCall": {"name": "get_circuit_overview", "args": {}},
                    "thoughtSignature": "sig_abc_123"
                  }]
                }
              }]
            }""",
          )
        }

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ): AiHttpResponse = postJson(url, headers, bodyJson, timeoutSec)
      }

    val client = GeminiClient(transport)
    val models = client.listModels("https://generativelanguage.googleapis.com/v1beta", "AIzaTestKey_999", 20)
    assertEquals("gemini-2.5-flash", models.single().id)

    val turn1 =
      client.complete(
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        apiKey = "AIzaTestKey_999",
        request =
          AiCompletionRequest(
            modelId = "gemini-2.5-flash",
            messages = listOf(AiProtocolMessage.User("Overview")),
            stream = false,
          ),
      ) {}
    assertEquals("sig_abc_123", turn1.toolCalls.single().metadata["thoughtSignature"])

    // Next turn echoes thoughtSignature & wraps functionResponse
    client.complete(
      baseUrl = "https://generativelanguage.googleapis.com/v1beta",
      apiKey = "AIzaTestKey_999",
      request =
        AiCompletionRequest(
          modelId = "gemini-2.5-flash",
          messages =
            listOf(
              AiProtocolMessage.User("Overview"),
              AiProtocolMessage.Assistant("", toolCalls = turn1.toolCalls),
              AiProtocolMessage.ToolResults(
                listOf(
                  AiToolExecutionMessage(
                    toolCallId = turn1.toolCalls.single().id,
                    toolName = "get_circuit_overview",
                    resultJson = """{"success":true,"components":3}""",
                    isError = false,
                  )
                )
              ),
            ),
          stream = false,
        ),
    ) {}
    val turn2Obj = Json.parseToJsonElement(postedPayloads.last()).jsonObject
    val contents = turn2Obj["contents"]!!.jsonArray
    val modelParts = contents[1].jsonObject["parts"]!!.jsonArray
    assertEquals("sig_abc_123", modelParts[0].jsonObject["thoughtSignature"]!!.jsonPrimitive.content)
    val fnRespParts = contents[2].jsonObject["parts"]!!.jsonArray
    assertNotNull(fnRespParts[0].jsonObject["functionResponse"])
  }

  @Test
  fun anthropicClient_buffersSsePartialToolJsonAndMapsToolResults() = runBlocking {
    val postedBodies = mutableListOf<String>()
    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int): AiHttpResponse =
          AiHttpResponse(200, """{"data":[{"id":"claude-sonnet-4-5","display_name":"Claude 4.5"}]}""")

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse =
          AiHttpResponse(404, "{}")

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ): AiHttpResponse {
          assertEquals("sk-ant-test-key", headers["x-api-key"])
          postedBodies += bodyJson
          onEvent("content_block_start", """{"index":0,"content_block":{"type":"text","text":""}}""")
          onEvent("content_block_delta", """{"index":0,"delta":{"type":"text_delta","text":"Checking "}}""")
          onEvent("content_block_start", """{"index":1,"content_block":{"type":"tool_use","id":"toolu_1","name":"inspect_component","input":{}}}""")
          onEvent("content_block_delta", """{"index":1,"delta":{"type":"input_json_delta","partial_json":"{\"componentId\":"}}""")
          onEvent("content_block_delta", """{"index":1,"delta":{"type":"input_json_delta","partial_json":"\"r1\"}"}}""")
          onEvent("message_delta", """{"delta":{"stop_reason":"tool_use"}}""")
          return AiHttpResponse(200, "")
        }
      }

    val client = AnthropicClient(transport)
    val models = client.listModels("https://api.anthropic.com/v1", "sk-ant-test-key", 20)
    assertEquals("claude-sonnet-4-5", models.single().id)

    val streamed = StringBuilder()
    val resp =
      client.complete(
        baseUrl = "https://api.anthropic.com/v1",
        apiKey = "sk-ant-test-key",
        request =
          AiCompletionRequest(
            modelId = "claude-sonnet-4-5",
            messages =
              listOf(
                AiProtocolMessage.System("Be precise"),
                AiProtocolMessage.User("Inspect R1"),
              ),
            stream = true,
          ),
      ) { streamed.append(it) }

    assertEquals("Checking ", streamed.toString())
    assertEquals(1, resp.toolCalls.size)
    assertEquals("""{"componentId":"r1"}""", resp.toolCalls.single().rawArgumentsJson)
  }

  @Test
  fun providerRouter_retriesTransient429AndFailsFastOnAuthErrorWithoutLeakingKey() = runBlocking {
    var attempts = 0
    val secret = "sk-router-secret-key-99999"
    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int): AiHttpResponse =
          AiHttpResponse(200, "{}")

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          attempts++
          if (attempts < 3) {
            return AiHttpResponse(429, """{"error":{"message":"Rate limit hit"}}""", mapOf("retry-after" to "1"))
          }
          return AiHttpResponse(200, """{"choices":[{"finish_reason":"stop","message":{"content":"Recovered"}}]}""")
        }

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ): AiHttpResponse = postJson(url, headers, bodyJson, timeoutSec)
      }

    val router = AiProviderRouter(transport)
    val settings = AiSettings(activeProvider = AiProviderId.OPENAI, streamingEnabled = false)
    val ok =
      router.completeWithBoundedRetry(
        settings = settings,
        apiKey = secret,
        request = AiCompletionRequest(modelId = "gpt-4.1-mini", messages = listOf(AiProtocolMessage.User("Ping")), stream = false),
      ) {}
    assertEquals(3, attempts)
    assertEquals("Recovered", ok.text)

    // 401 should NOT retry and must scrub key from error text
    var authAttempts = 0
    val authTransport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(401, "{}")
        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          authAttempts++
          return AiHttpResponse(401, """{"error":{"message":"Invalid key $secret"}}""")
        }

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ) = postJson(url, headers, bodyJson, timeoutSec)
      }
    val authRouter = AiProviderRouter(authTransport)
    val thrown =
      try {
        authRouter.completeWithBoundedRetry(
          settings = settings,
          apiKey = secret,
          request = AiCompletionRequest(modelId = "gpt-4.1-mini", messages = listOf(AiProtocolMessage.User("Ping")), stream = false),
        ) {}
        null
      } catch (e: AiProviderException) {
        e
      }
    assertNotNull(thrown)
    assertEquals(AiProviderErrorKind.AUTH_FAILED, thrown!!.kind)
    assertEquals(1, authAttempts)
    assertFalse(thrown.message.contains(secret))
  }
}
