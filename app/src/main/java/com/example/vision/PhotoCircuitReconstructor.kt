package com.example.vision

import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderConfig
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.network.AiCompletionRequest
import com.example.ai.network.AiImageAttachment
import com.example.ai.network.AiProtocolMessage
import com.example.ai.network.AiProviderRouter
import com.example.catalog.ComponentCatalog
import com.example.layout.AutoLayoutEngine
import com.example.model.CanvasAnnotation
import com.example.model.CircuitProject
import com.example.model.ComponentDefinition
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.model.Wire
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale
import java.util.UUID

@Serializable
enum class DraftConfidence(val label: String) {
  HIGH("High"),
  MEDIUM("Medium"),
  LOW("Low"),
  UNRESOLVED("Unresolved"),
}

@Serializable
data class PhotoDraftPart(
  val refId: String,
  val label: String,
  val typeId: String,
  val primaryParamKey: String,
  val primaryParamValue: String,
  val confidence: DraftConfidence = DraftConfidence.MEDIUM,
  val note: String = "",
)

@Serializable
data class PhotoDraftConnection(
  val id: String = UUID.randomUUID().toString(),
  val fromRefId: String,
  val fromPinId: String,
  val toRefId: String,
  val toPinId: String,
  val confidence: DraftConfidence = DraftConfidence.MEDIUM,
)

@Serializable
data class PhotoReconstructionDraft(
  val proposedName: String = "Photo Schematic",
  val summary: String = "",
  val parts: List<PhotoDraftPart> = emptyList(),
  val connections: List<PhotoDraftConnection> = emptyList(),
  val ambiguities: List<String> = emptyList(),
  val overallConfidence: DraftConfidence = DraftConfidence.MEDIUM,
)

data class VisionCapabilityCheck(
  val supported: Boolean,
  val reason: String? = null,
)

/**
 * Multimodal photo-to-circuit reconstructor powered by VoltLab's real AI provider clients.
 * Blocks providers/models without verified vision support cleanly, strips secrets via AiSecretRedactor,
 * and constructs an editable draft before creating a new CircuitProject.
 */
object PhotoCircuitReconstructor {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  fun checkVisionCapability(
    aiSettings: AiSettings,
  ): VisionCapabilityCheck {
    val provider = aiSettings.activeProvider
    val modelId = aiSettings.resolvedModelId(provider)
    val cfg: AiProviderConfig = aiSettings.configFor(provider)
    val desc = AiProviderCatalog.find(provider)
    val curated = desc.curatedModels.firstOrNull { it.id.equals(modelId, ignoreCase = true) }
    val discovered = cfg.discoveredModels.firstOrNull { it.id.equals(modelId, ignoreCase = true) }
    val knownOption = discovered ?: curated

    val lower = modelId.lowercase(Locale.ROOT)
    val explicitlyBlocked =
      lower == "openrouter/auto" ||
        "embedding" in lower ||
        "aqa" in lower ||
        "tts" in lower ||
        "imagen" in lower ||
        "veo" in lower ||
        "gemma-1" in lower ||
        "gemma-2" in lower ||
        "gemma-3-1b" in lower ||
        lower == "gemini-pro" ||
        lower.startsWith("gemini-1.0") ||
        lower.contains("claude-2") ||
        lower.contains("claude-instant")
    val hasGpt4Vision =
      lower.startsWith("gpt-4o") ||
        lower.startsWith("gpt-4.1") ||
        lower.startsWith("gpt-4.5") ||
        lower.startsWith("gpt-4-turbo") ||
        lower.startsWith("gpt-4-vision")
    val hasGeminiVision =
      !explicitlyBlocked && (
        "vision" in lower ||
          "gemini-1.5" in lower ||
          "gemini-2" in lower ||
          "gemini-3" in lower ||
          "gemini-exp" in lower ||
          "gemma-3" in lower ||
          "learnlm" in lower
        )
    val hasClaudeVision =
      !explicitlyBlocked && lower.contains("claude")
    val inferredVision =
      if (explicitlyBlocked) {
        false
      } else {
        when (provider) {
          AiProviderId.GEMINI -> knownOption?.supportsVision ?: hasGeminiVision
          AiProviderId.OPENAI ->
            knownOption?.supportsVision ?: (hasGpt4Vision || lower.startsWith("gpt-5") || lower.startsWith("o4") || (lower.startsWith("o3") && !lower.contains("mini")))
          AiProviderId.ANTHROPIC ->
            knownOption?.supportsVision ?: hasClaudeVision
          AiProviderId.XAI ->
            knownOption?.supportsVision ?: ("grok-4" in lower || "vision" in lower)
          AiProviderId.OPENROUTER ->
            knownOption?.supportsVision ?: (
              hasGeminiVision || hasClaudeVision || hasGpt4Vision ||
                "gpt-5" in lower || "vl" in lower || "vision" in lower || "pixtral" in lower
              )
          AiProviderId.MISTRAL ->
            knownOption?.supportsVision ?: ("pixtral" in lower || "mistral-small" in lower || "mistral-large" in lower)
          AiProviderId.ALIBABA_CLOUD ->
            knownOption?.supportsVision ?: ("vl" in lower || "qwen3.7" in lower || "qwen4" in lower)
          AiProviderId.MINIMAX ->
            knownOption?.supportsVision ?: ("vl" in lower || "vision" in lower)
          AiProviderId.CUSTOM ->
            knownOption?.supportsVision ?: (
              !"embedding".let { it in lower } &&
                (hasGeminiVision || hasClaudeVision || hasGpt4Vision || "gpt-5" in lower || "vl" in lower || "vision" in lower)
              )
        }
      }

    return if (inferredVision) {
      VisionCapabilityCheck(supported = true)
    } else {
      VisionCapabilityCheck(
        supported = false,
        reason = "Selected model '$modelId' on ${desc.displayName} does not support image/vision input. Switch to a vision-capable model (e.g., Gemini Flash, GPT-5/4.1, Claude 5.5, Pixtral, or Qwen-VL) in Settings > AI Tools.",
      )
    }
  }

  suspend fun reconstructFromImage(
    router: AiProviderRouter,
    aiSettings: AiSettings,
    apiKey: String?,
    imageBase64: String,
    mimeType: String = "image/jpeg",
  ): Result<PhotoReconstructionDraft> =
    runCatching {
      val normalizedMime = mimeType.trim().lowercase(Locale.ROOT)
      require(normalizedMime in setOf("image/jpeg", "image/png", "image/webp")) {
        "Unsupported image MIME type: $mimeType"
      }
      require(imageBase64.isNotBlank() && imageBase64.length <= 12_000_000) {
        "Image payload is empty or exceeds maximum supported size."
      }
      val check = checkVisionCapability(aiSettings)
      if (!check.supported) {
        error(check.reason ?: "Selected model does not support image vision.")
      }
      val supportedCatalogHint =
        "resistor(p1,p2; resistance), capacitor(p1,p2; capacitance), capacitor_electrolytic(p1,p2; capacitance), " +
          "inductor(p1,p2; inductance), dc_voltage_source(pos,neg; voltage), battery(pos,neg; voltage), ground(gnd), " +
          "diode(anode,cathode), led(anode,cathode; color), zener_diode(anode,cathode; zenerVoltage), " +
          "npn_bjt(b,c,e), pnp_bjt(b,c,e), nmos(g,d,s), pmos(g,d,s), opamp(in_p,in_n,out,vcc,vee), timer_555(vcc,reset,thresh,trig,disch,out,ctrl,gnd), spst_switch(p1,p2)."

      val systemPrompt =
        """
        You are an expert electronics schematic & breadboard reconstruction engine.
        Inspect the attached image of a schematic or physical circuit and extract ONLY what is genuinely legible.
        Never guess hidden values silently: if a component value, label, or wire connection is blurry or ambiguous, set confidence to "LOW" or "UNRESOLVED" and explain it in `ambiguities`.
        Use VoltLab canonical component typeIds and pinIds:
        $supportedCatalogHint
        Respond strictly with a single valid JSON object matching this schema:
        {
          "proposedName": "string",
          "summary": "string",
          "overallConfidence": "HIGH" | "MEDIUM" | "LOW" | "UNRESOLVED",
          "parts": [
            {
              "refId": "R1",
              "label": "R1",
              "typeId": "resistor",
              "primaryParamKey": "resistance",
              "primaryParamValue": "1000",
              "confidence": "HIGH" | "MEDIUM" | "LOW" | "UNRESOLVED",
              "note": "optional note"
            }
          ],
          "connections": [
            {
              "fromRefId": "V1",
              "fromPinId": "pos",
              "toRefId": "R1",
              "toPinId": "p1",
              "confidence": "HIGH" | "MEDIUM" | "LOW" | "UNRESOLVED"
            }
          ],
          "ambiguities": ["list of unclear markings or missing connections"]
        }
        """.trimIndent()

      val request =
        AiCompletionRequest(
          modelId = aiSettings.resolvedModelId(),
          messages =
            listOf(
              AiProtocolMessage.System(systemPrompt),
              AiProtocolMessage.User(
                text = "Reconstruct this circuit schematic/photo into VoltLab JSON parts and connections.",
                images = listOf(AiImageAttachment(mimeType = normalizedMime, base64Data = imageBase64)),
              ),
            ),
          temperature = 0.2f,
          maxOutputTokens = aiSettings.maxOutputTokens.coerceAtLeast(1500),
          stream = false,
          timeoutSec = aiSettings.requestTimeoutSec.coerceAtLeast(45),
        )

      val response =
        router.completeWithBoundedRetry(
          settings = aiSettings,
          apiKey = apiKey,
          request = request,
        ) {}
      val draft = parseDraftJson(response.text)
      if (draft.parts.isEmpty()) {
        val reason = draft.ambiguities.firstOrNull() ?: "No recognizable circuit components were extracted from the image."
        error(reason)
      }
      draft
    }

  private fun JsonElement?.safeString(): String? =
    (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

  fun parseDraftJson(rawText: String): PhotoReconstructionDraft {
    val cleanJson = extractFirstJsonObject(rawText)
    val obj =
      runCatching { json.parseToJsonElement(cleanJson) as? JsonObject }.getOrNull()
        ?: return PhotoReconstructionDraft(
          proposedName = "Unparsed Photo Draft",
          summary = rawText.take(300),
          ambiguities = listOf("Model output could not be parsed cleanly as JSON. Review or add parts manually."),
          overallConfidence = DraftConfidence.UNRESOLVED,
        )

    val extraAmbiguities = mutableListOf<String>()
    val skippedRefs = mutableSetOf<String>()
    val usedRefs = linkedSetOf<String>()
    val partDefsByRef = linkedMapOf<String, ComponentDefinition>()

    val parts =
      (obj["parts"] as? JsonArray)?.mapNotNull { el ->
        val po = el as? JsonObject ?: return@mapNotNull null
        val rawRefId = po["refId"].safeString()?.trim().orEmpty()
        if (rawRefId.isBlank()) return@mapNotNull null
        val rawTypeId = po["typeId"].safeString()?.trim().orEmpty()
        val normalizedType = normalizeTypeId(rawTypeId)
        val def = ComponentCatalog.find(normalizedType)
        if (def == null) {
          skippedRefs += rawRefId
          extraAmbiguities += "Unrecognised component '${rawTypeId.ifBlank { "<empty>" }}' ($rawRefId) was skipped."
          return@mapNotNull null
        }

        var refId = rawRefId
        var suffix = 2
        while (!usedRefs.add(refId)) {
          refId = "${rawRefId}_$suffix"
          suffix++
        }
        if (refId != rawRefId) {
          extraAmbiguities += "Duplicate component reference '$rawRefId' was renamed to '$refId'."
        }

        val label = po["label"].safeString()?.trim()?.ifBlank { refId } ?: refId
        val pDef =
          po["primaryParamKey"].safeString()?.trim()?.let { k -> def.params.firstOrNull { it.key == k } }
            ?: def.params.firstOrNull()
        val pKey = pDef?.key.orEmpty()
        val rawPVal = po["primaryParamValue"].safeString()?.trim()
        val defaultPVal = pDef?.defaultValue.orEmpty()

        var conf = parseConfidence(po["confidence"].safeString())
        val rawNote = po["note"].safeString().orEmpty().trim()
        var partNote = rawNote
        val pVal =
          if (pDef == null || rawPVal.isNullOrEmpty()) {
            defaultPVal
          } else {
            val coercedVal =
              if (pDef.type == ParamType.CHOICE) {
                pDef.choices.firstOrNull { it.equals(rawPVal, ignoreCase = true) } ?: rawPVal
              } else {
                rawPVal
              }
            val validation = UnitFormatter.validateParams(def, mapOf(pDef.key to coercedVal))[pDef.key]
            if (validation == null || validation.isValid) {
              coercedVal
            } else {
              if (conf != DraftConfidence.UNRESOLVED) conf = DraftConfidence.LOW
              extraAmbiguities += "Rejected invalid ${pDef.key} '$rawPVal' on $refId (${validation.errorMessage ?: "out of range"}); defaulted to $defaultPVal."
              partNote = listOfNotNull(partNote.takeIf { it.isNotBlank() }, "Invalid AI value '$rawPVal' -> defaulted").joinToString(". ")
              defaultPVal
            }
          }

        partDefsByRef[refId] = def
        PhotoDraftPart(
          refId = refId,
          label = label,
          typeId = def.typeId,
          primaryParamKey = pKey,
          primaryParamValue = pVal,
          confidence = conf,
          note = partNote,
        )
      }.orEmpty()

    val validRefs = parts.map { it.refId }.toSet()
    val connections =
      (obj["connections"] as? JsonArray)?.mapNotNull { el ->
        val co = el as? JsonObject ?: return@mapNotNull null
        val fromRef = co["fromRefId"].safeString()?.trim().orEmpty()
        val fromPin = co["fromPinId"].safeString()?.trim().orEmpty()
        val toRef = co["toRefId"].safeString()?.trim().orEmpty()
        val toPin = co["toPinId"].safeString()?.trim().orEmpty()
        if (fromRef !in validRefs || toRef !in validRefs || fromPin.isBlank() || toPin.isBlank()) {
          if (fromRef.isNotBlank() && toRef.isNotBlank() && (fromRef in skippedRefs || toRef in skippedRefs || fromPin.isBlank() || toPin.isBlank())) {
            extraAmbiguities += "Skipped connection $fromRef.${fromPin.ifBlank { "?" }} → $toRef.${toPin.ifBlank { "?" }} (missing/unrecognised endpoint)."
          }
          return@mapNotNull null
        }
        val d1 = partDefsByRef[fromRef]
        val d2 = partDefsByRef[toRef]
        val resolvedFrom = d1?.let { resolvePinId(it, fromPin) }
        val resolvedTo = d2?.let { resolvePinId(it, toPin) }
        if (resolvedFrom == null || resolvedTo == null) {
          extraAmbiguities += "Connection $fromRef.$fromPin → $toRef.$toPin has unrecognised pin ID — verify wiring."
          return@mapNotNull null
        }
        PhotoDraftConnection(
          fromRefId = fromRef,
          fromPinId = resolvedFrom,
          toRefId = toRef,
          toPinId = resolvedTo,
          confidence = parseConfidence(co["confidence"].safeString()),
        )
      }.orEmpty()

    val modelAmbiguities =
      (obj["ambiguities"] as? JsonArray)?.mapNotNull { item ->
        item.safeString()?.trim()?.takeIf { s -> s.isNotBlank() }
      }.orEmpty()
    val ambiguities = (modelAmbiguities + extraAmbiguities).distinct()
    val parsedOverall = parseConfidence(obj["overallConfidence"].safeString())
    val overallConfidence =
      if (extraAmbiguities.isNotEmpty() && parsedOverall == DraftConfidence.HIGH) {
        DraftConfidence.MEDIUM
      } else {
        parsedOverall
      }

    return PhotoReconstructionDraft(
      proposedName = obj["proposedName"].safeString()?.trim()?.takeIf { it.isNotBlank() } ?: "Photo Schematic",
      summary = obj["summary"].safeString().orEmpty(),
      parts = parts,
      connections = connections,
      ambiguities = ambiguities,
      overallConfidence = overallConfidence,
    )
  }

  fun buildNewProject(draft: PhotoReconstructionDraft): CircuitProject {
    val refToId = linkedMapOf<String, String>()
    val buildWarnings = mutableListOf<String>()
    val comps =
      draft.parts.mapIndexed { idx, part ->
        val cid = "ph_${idx}_${UUID.randomUUID().toString().take(6)}"
        refToId[part.refId] = cid
        val def = ComponentCatalog.find(part.typeId)
        val defaultParams = def?.params?.associate { it.key to it.defaultValue }.orEmpty().toMutableMap()
        var needsReviewFlag = part.confidence == DraftConfidence.LOW || part.confidence == DraftConfidence.UNRESOLVED
        var noteText = part.note
        if (def != null && part.primaryParamKey.isNotBlank() && part.primaryParamValue.isNotBlank()) {
          val pDef = def.params.firstOrNull { it.key == part.primaryParamKey }
          val candidate =
            if (pDef?.type == ParamType.CHOICE) {
              pDef.choices.firstOrNull { it.equals(part.primaryParamValue, ignoreCase = true) } ?: part.primaryParamValue
            } else {
              part.primaryParamValue
            }
          val res = UnitFormatter.validateParams(def, mapOf(part.primaryParamKey to candidate))[part.primaryParamKey]
          if (res == null || res.isValid) {
            defaultParams[part.primaryParamKey] = candidate
          } else {
            needsReviewFlag = true
            buildWarnings += "Invalid ${part.primaryParamKey} on ${part.label}: ${res.errorMessage ?: "defaulted"}."
            noteText = listOfNotNull(noteText.takeIf { it.isNotBlank() }, "Check ${part.primaryParamKey}").joinToString(". ")
          }
        }
        PlacedComponent(
          id = cid,
          typeId = part.typeId,
          label = part.label,
          x = (idx % 4 - 1.5f) * 8f,
          y = (idx / 4 - 1f) * 6f,
          params = defaultParams,
          annotation = if (needsReviewFlag) "? $noteText".trim() else noteText,
        )
      }

    val compMap = comps.associateBy { it.id }
    val wires =
      draft.connections.mapIndexedNotNull { idx, conn ->
        val c1 = refToId[conn.fromRefId]?.let { compMap[it] } ?: run {
          buildWarnings += "Dropped wire ${conn.fromRefId}.${conn.fromPinId} → ${conn.toRefId}.${conn.toPinId} (missing source part)."
          return@mapIndexedNotNull null
        }
        val c2 = refToId[conn.toRefId]?.let { compMap[it] } ?: run {
          buildWarnings += "Dropped wire ${conn.fromRefId}.${conn.fromPinId} → ${conn.toRefId}.${conn.toPinId} (missing target part)."
          return@mapIndexedNotNull null
        }
        val d1 = ComponentCatalog.find(c1.typeId) ?: return@mapIndexedNotNull null
        val d2 = ComponentCatalog.find(c2.typeId) ?: return@mapIndexedNotNull null
        val p1 = resolvePinId(d1, conn.fromPinId) ?: run {
          buildWarnings += "Dropped wire ${conn.fromRefId}.${conn.fromPinId} → ${conn.toRefId}.${conn.toPinId} (unknown pin)."
          return@mapIndexedNotNull null
        }
        val p2 = resolvePinId(d2, conn.toPinId) ?: run {
          buildWarnings += "Dropped wire ${conn.fromRefId}.${conn.fromPinId} → ${conn.toRefId}.${conn.toPinId} (unknown pin)."
          return@mapIndexedNotNull null
        }
        Wire(
          id = "phw_${idx}_${UUID.randomUUID().toString().take(6)}",
          fromComponentId = c1.id,
          fromPinId = p1,
          toComponentId = c2.id,
          toPinId = p2,
        )
      }

    val allAmbiguities = (draft.ambiguities + buildWarnings).distinct()
    val baseSummary = draft.summary.ifBlank { "Reconstructed from circuit image (${comps.size} parts)." }
    val ambiguityText =
      if (allAmbiguities.isNotEmpty()) {
        " | Review: " + allAmbiguities.take(5).joinToString("; ")
      } else {
        ""
      }
    val richDescription = "$baseSummary [Confidence: ${draft.overallConfidence.label}$ambiguityText]"

    val rawProj =
      CircuitProject(
        id = UUID.randomUUID().toString(),
        name = draft.proposedName.ifBlank { "Photo Schematic" },
        description = richDescription,
        components = comps,
        wires = wires,
      )
    val laidOut = AutoLayoutEngine.plan(rawProj).updatedProject
    val noteAnchorX = (laidOut.components.minOfOrNull { it.x } ?: 0f)
    val noteStartY = (laidOut.components.maxOfOrNull { it.y } ?: 0f) + 5f
    val reviewAnnotations =
      buildList {
        if (draft.overallConfidence != DraftConfidence.HIGH || allAmbiguities.isNotEmpty()) {
          add(
            CanvasAnnotation(
              id = "ph_conf_${UUID.randomUUID().toString().take(6)}",
              x = noteAnchorX,
              y = noteStartY,
              text = "Photo Confidence: ${draft.overallConfidence.label}",
              colorTag = if (draft.overallConfidence == DraftConfidence.MEDIUM) "amber" else "red",
            ),
          )
        }
        allAmbiguities.take(5).forEachIndexed { idx, amb ->
          add(
            CanvasAnnotation(
              id = "ph_amb_${idx}_${UUID.randomUUID().toString().take(6)}",
              x = noteAnchorX,
              y = noteStartY + (idx + 1) * 2.2f,
              text = "? $amb",
              colorTag = "amber",
            ),
          )
        }
      }
    return if (reviewAnnotations.isEmpty()) laidOut else laidOut.copy(annotations = laidOut.annotations + reviewAnnotations)
  }

  private fun normalizeTypeId(rawTypeId: String): String {
    if (ComponentCatalog.find(rawTypeId) != null) return rawTypeId
    return when (rawTypeId.lowercase(Locale.ROOT).replace('-', '_').replace(' ', '_')) {
      "switch_spst", "spst", "switch" -> "spst_switch"
      "op_amp", "op_amplifier" -> "opamp"
      "gnd" -> "ground"
      "vdc", "voltage_source", "dc_source" -> "dc_voltage_source"
      "vac", "ac_source" -> "ac_voltage_source"
      "ne555", "555", "555_timer" -> "timer_555"
      "bjt_npn", "npn" -> "npn_bjt"
      "bjt_pnp", "pnp" -> "pnp_bjt"
      "zener" -> "zener_diode"
      else -> rawTypeId
    }
  }

  private fun resolvePinId(def: ComponentDefinition, rawPin: String): String? {
    val trimmed = rawPin.trim()
    if (trimmed.isEmpty()) return null
    def.pins.firstOrNull { it.id.equals(trimmed, ignoreCase = true) }?.let { return it.id }
    val normalized =
      when (trimmed.lowercase(Locale.ROOT)) {
        "in_pos", "in+", "non_inverting", "noninverting", "plus" -> "in_p"
        "in_neg", "in-", "inverting", "minus" -> "in_n"
        "a", "plus_anode" -> "anode"
        "k", "c_cathode" -> "cathode"
        "+", "positive", "v+" -> if (def.pins.any { it.id == "pos" }) "pos" else "vcc"
        "-", "negative" -> if (def.pins.any { it.id == "neg" }) "neg" else "vee"
        "1", "pin1" -> "p1"
        "2", "pin2" -> "p2"
        "base" -> "b"
        "collector" -> "c"
        "emitter" -> "e"
        "gate" -> "g"
        "drain" -> "d"
        "source" -> "s"
        "v-" -> "vee"
        "rst" -> "reset"
        "thrs", "threshold" -> "thresh"
        "disc", "discharge" -> "disch"
        "trigger" -> "trig"
        "control" -> "ctrl"
        "w" -> "wiper"
        else -> trimmed
      }
    return def.pins.firstOrNull { it.id.equals(normalized, ignoreCase = true) }?.id
      ?: def.pins.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.id
  }

  private fun parseConfidence(raw: String?): DraftConfidence =
    when (raw?.trim()?.uppercase(Locale.ROOT)) {
      "HIGH" -> DraftConfidence.HIGH
      "LOW" -> DraftConfidence.LOW
      "UNRESOLVED" -> DraftConfidence.UNRESOLVED
      else -> DraftConfidence.MEDIUM
    }

  private fun extractFirstJsonObject(raw: String): String {
    val trimmed = raw.trim()
    val fencedMatch = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(trimmed)
    val candidate = fencedMatch?.groupValues?.getOrNull(1)?.trim() ?: trimmed

    var startIdx = -1
    var depth = 0
    var inString = false
    var escaped = false
    for (i in candidate.indices) {
      val ch = candidate[i]
      if (inString) {
        if (escaped) {
          escaped = false
        } else if (ch == '\\') {
          escaped = true
        } else if (ch == '"') {
          inString = false
        }
        continue
      }
      when (ch) {
        '"' -> if (startIdx >= 0) inString = true
        '{' -> {
          if (startIdx < 0) startIdx = i
          depth++
        }
        '}' -> {
          if (startIdx >= 0) {
            depth--
            if (depth == 0) {
              return candidate.substring(startIdx, i + 1)
            }
          }
        }
      }
    }
    return candidate
  }
}
