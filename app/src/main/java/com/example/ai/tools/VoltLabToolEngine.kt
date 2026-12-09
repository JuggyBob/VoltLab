package com.example.ai.tools

import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiPermissionMode
import com.example.ai.network.AiToolCall
import com.example.catalog.ComponentCatalog
import com.example.model.AnalysisMode
import com.example.model.ComponentCategory
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.simulation.ConnectivityAnalyzer
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

class VoltLabToolEngine(
  private val gateway: CircuitWorkbenchGateway,
  private val toolTimeoutMs: Long = 15_000L,
) {
  private val json = Json { ignoreUnknownKeys = true }

  fun precheck(
    call: AiToolCall,
    permissionMode: AiPermissionMode,
  ): AiToolPrecheckResult {
    val snapshot = gateway.snapshot()
    val rev = snapshot.circuitRevision

    val entry = VoltLabToolSchemas.find(call.name)
      ?: return AiToolPrecheckResult.ValidationError(
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.UNKNOWN_TOOL,
              message = "Unknown tool '${call.name}'. Call only declared tools.",
              field = "toolName",
              expected = "Declared tool name",
              received = call.name,
              circuitRevision = rev,
              availableOptions = VoltLabToolSchemas.all.map { it.spec.name },
            ),
          activitySummary = "Unknown tool: ${call.name}",
        )
      )

    if (entry.isMutating && permissionMode == AiPermissionMode.EXPLAIN) {
      return AiToolPrecheckResult.ValidationError(
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.PERMISSION_DENIED,
              message = "Tool '${call.name}' modifies the circuit, which is disabled in EXPLAIN (read-only) mode. Explain the proposed change to the user instead of mutating.",
              retryable = false,
              circuitRevision = rev,
            ),
          activitySummary = "Blocked in Explain mode: ${call.name}",
        )
      )
    }

    val (argsObj, parseErr) = parseArgsObject(call.rawArgumentsJson, rev)
    if (parseErr != null || argsObj == null) {
      return AiToolPrecheckResult.ValidationError(parseErr!!)
    }

    return if (entry.isMutating) {
      VoltLabMutationPlanner.precheckMutation(call.name, argsObj, snapshot)
    } else {
      AiToolPrecheckResult.ReadyReadOnly(call.name, argsObj)
    }
  }

  suspend fun executeReadOnly(precheck: AiToolPrecheckResult.ReadyReadOnly): AiToolExecutionOutcome {
    return try {
      withTimeout(toolTimeoutMs) {
        when (precheck.toolName) {
          "get_circuit_overview" -> runGetOverview()
          "list_components" -> runListComponents(precheck.normalizedArgs)
          "inspect_component" -> runInspectComponent(precheck.normalizedArgs)
          "list_nets_and_wires" -> runListNetsAndWires(precheck.normalizedArgs)
          "get_simulation_results" -> runGetSimulationResults(precheck.normalizedArgs)
          "list_available_component_types" -> runListCatalogTypes(precheck.normalizedArgs)
          "run_simulation_analysis" -> runSimulationAnalysis(precheck.normalizedArgs)
          "run_parameter_sweep" -> runParameterSweep(precheck.normalizedArgs)
          "compute_thevenin_equivalent" -> runComputeThevenin(precheck.normalizedArgs)
          else ->
            AiToolExecutionOutcome(
              isError = true,
              resultJson =
                AiToolErrorBuilder.build(
                  category = AiToolErrorCategory.UNKNOWN_TOOL,
                  message = "Unknown tool '${precheck.toolName}'.",
                  circuitRevision = gateway.snapshot().circuitRevision,
                ),
              activitySummary = "Unknown tool: ${precheck.toolName}",
            )
        }
      }
    } catch (_: TimeoutCancellationException) {
      AiToolExecutionOutcome(
        isError = true,
        resultJson =
          AiToolErrorBuilder.build(
            category = AiToolErrorCategory.TOOL_TIMEOUT,
            message = "Tool '${precheck.toolName}' timed out after ${toolTimeoutMs}ms.",
            retryable = true,
            circuitRevision = gateway.snapshot().circuitRevision,
          ),
        activitySummary = "${precheck.toolName} timed out",
      )
    }
  }

  suspend fun executeApprovedMutation(plan: AiValidatedMutationPlan): AiToolExecutionOutcome {
    return try {
      withTimeout(toolTimeoutMs) {
        VoltLabMutationPlanner.executeMutationPlan(gateway, plan)
      }
    } catch (_: TimeoutCancellationException) {
      AiToolExecutionOutcome(
        isError = true,
        resultJson =
          AiToolErrorBuilder.build(
            category = AiToolErrorCategory.TOOL_TIMEOUT,
            message = "Circuit edit '${plan.toolName}' timed out.",
            retryable = true,
            circuitRevision = gateway.snapshot().circuitRevision,
          ),
        activitySummary = "Circuit edit timed out",
      )
    }
  }

  private fun parseArgsObject(raw: String, rev: Long): Pair<JsonObject?, AiToolExecutionOutcome?> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return JsonObject(emptyMap()) to null
    return try {
      val parsed = json.parseToJsonElement(trimmed)
      if (parsed is JsonObject) {
        parsed to null
      } else {
        null to
          AiToolExecutionOutcome(
            isError = true,
            resultJson =
              AiToolErrorBuilder.build(
                category = AiToolErrorCategory.INVALID_ARGUMENTS_JSON,
                message = "Tool arguments must be a JSON object.",
                expected = "JSON object {...}",
                received = trimmed.take(120),
                circuitRevision = rev,
              ),
            activitySummary = "Invalid tool arguments type",
          )
      }
    } catch (e: Exception) {
      null to
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.INVALID_ARGUMENTS_JSON,
              message = "Malformed JSON arguments: ${e.message ?: "parse error"}. Fix syntax and retry.",
              expected = "Valid JSON object",
              received = trimmed.take(160),
              circuitRevision = rev,
            ),
          activitySummary = "Malformed tool JSON arguments",
        )
    }
  }

  private fun runGetOverview(): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val proj = st.project
    val conn = ConnectivityAnalyzer.analyze(proj.components, proj.wires, st.localization?.ui, st.localization)
    val selectedComps = proj.components.filter { it.id in st.selectedComponentIds }
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("projectId", proj.id)
        put("projectName", st.localization?.projectDisplayName(proj) ?: proj.name)
        put("description", proj.description)
        put("circuitRevision", st.circuitRevision)
        put("componentCount", proj.components.size)
        put("wireCount", proj.wires.size)
        put("netCount", conn.netCount)
        put("hasExplicitGround", proj.components.any { it.typeId == "ground" })
        put("analysisMode", proj.simulationSettings.analysisMode.name)
        put("simulationStatus", st.simulation.status.name)
        put("converged", st.simulation.converged)
        put("totalPowerWatts", st.simulation.totalPowerWatts)
        put("floatingComponentCount", conn.floatingComponents.size)
        put("unconnectedPinCount", conn.unconnectedPins.size)
        put(
          "selectedComponents",
          JsonArray(
            selectedComps.map { c ->
              buildJsonObject {
                put("id", c.id)
                put("label", c.label)
                put("typeId", c.typeId)
              }
            }
          ),
        )
        put(
          "warnings",
          JsonArray(
            (st.simulation.warnings.ifEmpty { conn.warnings }).map { w ->
              buildJsonObject {
                put("severity", w.severity.name)
                put("title", w.title)
                put("message", w.message)
                w.componentId?.let { put("componentId", it) }
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Inspected circuit overview (${proj.components.size} parts, ${proj.wires.size} wires)",
      referencedComponents = selectedComps.map { AiComponentRef(it.id, it.label, it.typeId) },
    )
  }

  private fun runListComponents(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val categoryStr = args.optString("category")?.trim()?.uppercase()
    val categoryFilter =
      if (!categoryStr.isNullOrBlank()) {
        ComponentCategory.entries.firstOrNull { it.name == categoryStr }
          ?: return errorOutcome(
            AiToolErrorCategory.INVALID_PARAMETER_VALUE,
            "Unknown category '$categoryStr'.",
            field = "category",
            expected = ComponentCategory.entries.joinToString(" | ") { it.name },
            received = categoryStr,
            rev = rev,
          )
      } else null
    val typeFilter = args.optString("typeId")?.trim()?.takeIf { it.isNotEmpty() }
    val search = args.optString("search")?.trim()?.lowercase().orEmpty()
    val limit = (args.optInt("limit", rev, "limit") { return it.outcome } ?: 40).coerceIn(1, 100)
    val offset = (args.optInt("offset", rev, "offset") { return it.outcome } ?: 0).coerceAtLeast(0)

    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires)
    val filtered =
      st.project.components.filter { comp ->
        val def = ComponentCatalog.find(comp.typeId)
        val catOk = categoryFilter == null || def?.category == categoryFilter
        val typeOk = typeFilter == null || comp.typeId == typeFilter
        val searchOk =
          search.isEmpty() ||
            comp.label.lowercase().contains(search) ||
            comp.typeId.lowercase().contains(search) ||
            comp.annotation.lowercase().contains(search) ||
            (def?.name?.lowercase()?.contains(search) == true)
        catOk && typeOk && searchOk
      }
    val paged = filtered.drop(offset).take(limit)

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("totalMatching", filtered.size)
        put("offset", offset)
        put("limit", limit)
        put("hasMore", offset + paged.size < filtered.size)
        put(
          "components",
          JsonArray(
            paged.map { c ->
              val def = ComponentCatalog.find(c.typeId)
              val rt = st.simulation.componentStates[c.id]
              buildJsonObject {
                put("id", c.id)
                put("label", c.label)
                put("typeId", c.typeId)
                put("name", def?.name ?: c.typeId)
                put("x", c.x)
                put("y", c.y)
                put("rotationDeg", c.rotationDeg)
                if (c.annotation.isNotBlank()) put("annotation", c.annotation)
                put("params", buildJsonObject { c.params.forEach { (k, v) -> put(k, v) } })
                put(
                  "pinNets",
                  buildJsonObject {
                    def?.pins?.forEach { p ->
                      conn.netByTerminal[c.id to p.id]?.let { put(p.id, it) }
                    }
                  },
                )
                if (rt != null) {
                  put("branchCurrentAmps", rt.branchCurrentAmps)
                  put("voltageDropVolts", rt.voltageDropVolts)
                  put("powerWatts", rt.powerWatts)
                  if (rt.operatingRegion.isNotBlank()) put("operatingRegion", rt.operatingRegion)
                }
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Listed ${paged.size} of ${filtered.size} components",
      referencedComponents = paged.take(10).map { AiComponentRef(it.id, it.label, it.typeId) },
    )
  }

  private fun runInspectComponent(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val rawId = args.reqString("componentId", "componentId", rev)
      ?: return missingOrTypeErr(args, "componentId", "componentId", "string", rev).outcome

    val comp =
      when (val lookup = resolveComponentLookup(st.project.components, rawId, rev)) {
        is ComponentLookup.Found -> lookup.component
        is ComponentLookup.Err -> return lookup.outcome
      }
    val def = ComponentCatalog.find(comp.typeId)
    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires)
    val rt = st.simulation.componentStates[comp.id]

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("id", comp.id)
        put("label", comp.label)
        put("typeId", comp.typeId)
        put("name", def?.name ?: comp.typeId)
        put("category", def?.category?.name ?: "UNKNOWN")
        put("fidelity", def?.fidelity?.name ?: "UNKNOWN")
        put("x", comp.x)
        put("y", comp.y)
        put("rotationDeg", comp.rotationDeg)
        put("mirrored", comp.mirrored)
        if (comp.annotation.isNotBlank()) put("annotation", comp.annotation)
        put(
          "pins",
          JsonArray(
            def?.pins.orEmpty().map { p ->
              val key = comp.id to p.id
              val pinState = st.simulation.pinStates[key]
              val netId = conn.netByTerminal[key]
              buildJsonObject {
                put("id", p.id)
                put("name", p.name)
                if (netId != null) put("netId", netId)
                put("isConnected", conn.isConnected(comp.id, p.id))
                if (pinState != null) {
                  put("voltageVolts", pinState.voltage)
                  put("currentIntoPinAmps", pinState.currentIntoPin)
                }
              }
            }
          ),
        )
        put(
          "parameters",
          JsonArray(
            def?.params.orEmpty().map { p ->
              buildJsonObject {
                put("key", p.key)
                put("label", p.label)
                put("type", p.type.name)
                put("value", comp.params[p.key] ?: p.defaultValue)
                if (p.unit.isNotBlank()) put("unit", p.unit)
                p.min?.let { put("min", it) }
                p.max?.let { put("max", it) }
                if (p.choices.isNotEmpty()) put("choices", JsonArray(p.choices.map { JsonPrimitive(it) }))
              }
            }
          ),
        )
        if (rt != null) {
          put(
            "runtimeState",
            buildJsonObject {
              put("branchCurrentAmps", rt.branchCurrentAmps)
              put("voltageDropVolts", rt.voltageDropVolts)
              put("powerWatts", rt.powerWatts)
              put("storedEnergyJoules", rt.storedEnergyJoules)
              if (rt.operatingRegion.isNotBlank()) put("operatingRegion", rt.operatingRegion)
              rt.logicHigh?.let { put("logicHigh", it) }
              put("blown", rt.blown)
              if (rt.meterReading.isNotBlank()) put("meterReading", rt.meterReading)
            },
          )
        }
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Inspected ${comp.label} (${def?.name ?: comp.typeId})",
      referencedComponents = listOf(AiComponentRef(comp.id, comp.label, comp.typeId)),
    )
  }

  private fun runListNetsAndWires(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val netFilter = args.optInt("netId", rev, "netId") { return it.outcome }
    val limit = (args.optInt("limit", rev, "limit") { return it.outcome } ?: 60).coerceIn(1, 100)
    val offset = (args.optInt("offset", rev, "offset") { return it.outcome } ?: 0).coerceAtLeast(0)
    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires)
    val compMap = st.project.components.associateBy { it.id }

    val allWiresWithNet =
      st.project.wires.map { w ->
        val netId = conn.netByTerminal[w.fromComponentId to w.fromPinId] ?: conn.netByTerminal[w.toComponentId to w.toPinId]
        w to netId
      }.filter { (_, nid) -> netFilter == null || nid == netFilter }

    val pagedWires = allWiresWithNet.drop(offset).take(limit)
    val allNets = conn.netByTerminal.values.distinct().sorted()
    val filteredNets = if (netFilter != null) allNets.filter { it == netFilter } else allNets

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("groundNetId", conn.groundNetId)
        put("totalWiresMatching", allWiresWithNet.size)
        put(
          "nets",
          JsonArray(
            filteredNets.map { nid ->
              val terms = conn.netByTerminal.filterValues { it == nid }.keys
              buildJsonObject {
                put("netId", nid)
                st.project.netLabels[nid.toString()]?.let { put("label", it) }
                st.simulation.nodeVoltages[nid]?.let { put("voltageVolts", it) }
                put(
                  "terminals",
                  JsonArray(
                    terms.take(25).map { (cid, pid) ->
                      val lbl = compMap[cid]?.label ?: cid
                      JsonPrimitive("$lbl.$pid ($cid.$pid)")
                    }
                  ),
                )
              }
            }
          ),
        )
        put(
          "wires",
          JsonArray(
            pagedWires.map { (w, nid) ->
              buildJsonObject {
                put("wireId", w.id)
                put("fromComponentId", w.fromComponentId)
                put("fromLabel", compMap[w.fromComponentId]?.label ?: w.fromComponentId)
                put("fromPinId", w.fromPinId)
                put("toComponentId", w.toComponentId)
                put("toLabel", compMap[w.toComponentId]?.label ?: w.toComponentId)
                put("toPinId", w.toPinId)
                if (nid != null) put("netId", nid)
              }
            }
          ),
        )
        put(
          "unconnectedPins",
          JsonArray(
            conn.unconnectedPins.take(40).map { (cid, pid) ->
              val lbl = compMap[cid]?.label ?: cid
              JsonPrimitive("$lbl.$pid ($cid)")
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Inspected ${filteredNets.size} nets and ${pagedWires.size} wires",
    )
  }

  private fun runGetSimulationResults(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val includeWaveforms = args.optBoolean("includeWaveforms", rev, "includeWaveforms") { return it.outcome } ?: true
    val limit = (args.optInt("limit", rev, "limit") { return it.outcome } ?: 40).coerceIn(1, 100)
    return formatSimulationOutcome(
      snap = st.simulation,
      rev = rev,
      compMap = st.project.components.associateBy { it.id },
      includeWaveforms = includeWaveforms,
      limit = limit,
      activitySummary = "Read current simulation snapshot (${st.simulation.status.name})",
    )
  }

  private fun runListCatalogTypes(args: JsonObject): AiToolExecutionOutcome {
    val rev = gateway.snapshot().circuitRevision
    val query = args.optString("query").orEmpty()
    val categoryStr = args.optString("category")?.trim()?.uppercase()
    val categoryFilter =
      if (!categoryStr.isNullOrBlank()) {
        ComponentCategory.entries.firstOrNull { it.name == categoryStr }
          ?: return errorOutcome(
            AiToolErrorCategory.INVALID_PARAMETER_VALUE,
            "Unknown category '$categoryStr'.",
            field = "category",
            expected = ComponentCategory.entries.joinToString(" | ") { it.name },
            received = categoryStr,
            rev = rev,
          )
      } else null
    val limit = (args.optInt("limit", rev, "limit") { return it.outcome } ?: 20).coerceIn(1, 50)
    val matches = ComponentCatalog.search(query, categoryFilter, gateway.snapshot().localization).take(limit)

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("count", matches.size)
        put(
          "componentTypes",
          JsonArray(
            matches.map { def ->
              buildJsonObject {
                put("typeId", def.typeId)
                put("name", def.name)
                put("category", def.category.name)
                put("defaultPrefix", def.defaultPrefix)
                put(
                  "pins",
                  JsonArray(
                    def.pins.map { p ->
                      buildJsonObject {
                        put("id", p.id)
                        put("name", p.name)
                      }
                    }
                  ),
                )
                put(
                  "params",
                  JsonArray(
                    def.params.map { p ->
                      buildJsonObject {
                        put("key", p.key)
                        put("type", p.type.name)
                        put("defaultValue", p.defaultValue)
                        if (p.unit.isNotBlank()) put("unit", p.unit)
                        if (p.choices.isNotEmpty()) put("choices", JsonArray(p.choices.map { JsonPrimitive(it) }))
                      }
                    }
                  ),
                )
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Searched component catalog (${matches.size} matches)",
    )
  }

  private suspend fun runSimulationAnalysis(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val modeStr = args.optString("analysisMode")?.trim()?.uppercase()
    val mode =
      if (modeStr.isNullOrBlank()) st.project.simulationSettings.analysisMode
      else AnalysisMode.entries.firstOrNull { it.name == modeStr }
        ?: return errorOutcome(
          AiToolErrorCategory.INVALID_PARAMETER_VALUE,
          "Invalid analysisMode '$modeStr'.",
          field = "analysisMode",
          expected = "DC_OP | TRANSIENT | AC_SWEEP",
          received = modeStr,
          rev = rev,
        )
    val duration = args.optDoubleChecked("durationSec", rev, 1e-4, 60.0) { return it }
    val dt = args.optDoubleChecked("timeStepSec", rev, 1e-6, 0.05) { return it }
    val acStart = args.optDoubleChecked("acStartHz", rev, 0.1, 1e9) { return it }
    val acStop = args.optDoubleChecked("acStopHz", rev, 0.1, 1e10) { return it }
    val ppd = args.optInt("acPointsPerDecade", rev, "acPointsPerDecade") { return it.outcome }?.coerceIn(4, 50)
    if (acStart != null && acStop != null && acStop <= acStart) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "acStopHz ($acStop) must be strictly greater than acStartHz ($acStart).",
        field = "acStopHz",
        expected = "> $acStart",
        received = acStop.toString(),
        rev = rev,
      )
    }

    val (runRev, snap) = gateway.runSimulation(mode, duration, dt, acStart, acStop, ppd)
    val compMap = st.project.components.associateBy { it.id }
    return formatSimulationOutcome(
      snap = snap,
      rev = runRev,
      compMap = compMap,
      includeWaveforms = true,
      limit = 50,
      activitySummary = "Ran ${mode.name} simulation (${if (snap.status == SimulationStatus.ERROR) "error" else "converged"})",
    )
  }

  private suspend fun runParameterSweep(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val compIdRaw = args.reqString("componentId", "componentId", rev)
      ?: return missingOrTypeErr(args, "componentId", "componentId", "string", rev).outcome
    val paramKey = args.reqString("paramKey", "paramKey", rev)
      ?: return missingOrTypeErr(args, "paramKey", "paramKey", "string", rev).outcome
    val startVal = args.reqDouble("startVal", rev) { return it }
    val stopVal = args.reqDouble("stopVal", rev) { return it }
    val steps = (args.optInt("steps", rev, "steps") { return it.outcome } ?: 10).coerceIn(2, 60)
    val log = args.optBoolean("logarithmic", rev, "logarithmic") { return it.outcome } ?: false
    val probeNet = args.optInt("probeNetId", rev, "probeNetId") { return it.outcome }

    val comp =
      when (val lookup = resolveComponentLookup(st.project.components, compIdRaw, rev)) {
        is ComponentLookup.Found -> lookup.component
        is ComponentLookup.Err -> return lookup.outcome
      }
    val def = ComponentCatalog.find(comp.typeId)
    val paramDef = def?.params?.firstOrNull { it.key == paramKey }
      ?: return errorOutcome(
        AiToolErrorCategory.UNSUPPORTED_PROPERTY,
        "Component '${comp.label}' has no parameter '$paramKey'.",
        field = "paramKey",
        expected = "Valid Double parameter key",
        received = paramKey,
        rev = rev,
        options = def?.params?.filter { it.type == ParamType.DOUBLE }?.map { it.key }.orEmpty(),
      )
    if (paramDef.type != ParamType.DOUBLE) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "Parameter '$paramKey' has type ${paramDef.type.name}; parameter sweep requires DOUBLE.",
        field = "paramKey",
        expected = "DOUBLE parameter",
        received = paramDef.type.name,
        rev = rev,
      )
    }
    if (log && (startVal <= 0.0 || stopVal <= 0.0)) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "Logarithmic sweep requires positive startVal and stopVal.",
        field = "startVal",
        expected = "> 0",
        received = "startVal=$startVal, stopVal=$stopVal",
        rev = rev,
      )
    }

    val points = gateway.runParameterSweep(comp.id, paramKey, startVal, stopVal, steps, log, probeNet)
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("componentId", comp.id)
        put("componentLabel", comp.label)
        put("paramKey", paramKey)
        put("pointCount", points.size)
        put(
          "points",
          JsonArray(
            points.map { pt ->
              buildJsonObject {
                put("paramValue", pt.paramValue)
                put("outputVoltageVolts", pt.outputVoltage)
                put("outputCurrentAmps", pt.outputCurrent)
                put("totalPowerWatts", pt.totalPowerWatts)
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Swept ${comp.label}.$paramKey (${points.size} points)",
      referencedComponents = listOf(AiComponentRef(comp.id, comp.label, comp.typeId)),
    )
  }

  private suspend fun runComputeThevenin(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val netA = args.reqInt("netA", "netA", rev)
      ?: return missingOrTypeErr(args, "netA", "netA", "integer", rev).outcome
    val netB = args.reqInt("netB", "netB", rev)
      ?: return missingOrTypeErr(args, "netB", "netB", "integer", rev).outcome
    if (netA == netB) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "netA and netB must be distinct electrical nets.",
        field = "netB",
        expected = "netB != $netA",
        received = netB.toString(),
        rev = rev,
      )
    }
    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires)
    val validNets = conn.netByTerminal.values.toSet()
    if (netA !in validNets || netB !in validNets) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "One or both nets ($netA, $netB) do not exist in current circuit connectivity.",
        field = if (netA !in validNets) "netA" else "netB",
        expected = "Existing net ID",
        received = "netA=$netA, netB=$netB",
        rev = rev,
        options = validNets.sorted().map { it.toString() },
      )
    }

    val th = gateway.computeThevenin(netA, netB)
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("netA", th.netA)
        put("netB", th.netB)
        put("vThVolts", th.vThVolts)
        put("rThOhms", th.rThOhms)
        put("iNortonAmps", th.iNortonAmps)
        put("isOpenCircuit", th.isOpenCircuit)
        put("note", th.note)
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Computed Thevenin (Net $netA ↔ Net $netB): Vth=${UnitFormatter.formatSI(th.vThVolts, "V")}",
    )
  }

  private fun formatSimulationOutcome(
    snap: SimulationSnapshot,
    rev: Long,
    compMap: Map<String, PlacedComponent>,
    includeWaveforms: Boolean,
    limit: Int,
    activitySummary: String,
  ): AiToolExecutionOutcome {
    val failed = snap.status == SimulationStatus.ERROR || !snap.converged || snap.errorMessage != null
    val jsonStr =
      buildJsonObject {
        put("success", !failed)
        if (failed) {
          put("errorCategory", AiToolErrorCategory.SIMULATION_FAILED.name)
          put("retryable", true)
        }
        put("circuitRevision", rev)
        put("status", snap.status.name)
        put("analysisMode", snap.analysisMode.name)
        put("converged", snap.converged)
        put("simTimeSec", snap.simTimeSec)
        put("iterationCount", snap.iterationCount)
        put("totalPowerWatts", snap.totalPowerWatts)
        snap.errorMessage?.let { put("errorMessage", it) }
        put(
          "warnings",
          JsonArray(
            snap.warnings.map { w ->
              buildJsonObject {
                put("severity", w.severity.name)
                put("title", w.title)
                put("message", w.message)
                w.componentId?.let { put("componentId", it) }
              }
            }
          ),
        )
        put(
          "nodeVoltagesVolts",
          buildJsonObject {
            snap.nodeVoltages.toSortedMap().forEach { (netId, v) -> put(netId.toString(), v) }
          },
        )
        val sortedStates =
          snap.componentStates.values
            .sortedByDescending { abs(it.powerWatts) + abs(it.branchCurrentAmps) }
            .take(limit)
        put(
          "componentStates",
          JsonArray(
            sortedStates.map { rt ->
              val c = compMap[rt.componentId]
              buildJsonObject {
                put("componentId", rt.componentId)
                c?.let {
                  put("label", it.label)
                  put("typeId", it.typeId)
                }
                put("branchCurrentAmps", rt.branchCurrentAmps)
                put("voltageDropVolts", rt.voltageDropVolts)
                put("powerWatts", rt.powerWatts)
                if (rt.operatingRegion.isNotBlank()) put("operatingRegion", rt.operatingRegion)
                rt.logicHigh?.let { put("logicHigh", it) }
                if (rt.blown) put("blown", true)
              }
            }
          ),
        )
        if (includeWaveforms && snap.oscilloscopeHistory.isNotEmpty()) {
          val channels = snap.oscilloscopeHistory.flatMap { it.channelVoltages.keys }.distinct()
          put(
            "waveformSummary",
            buildJsonObject {
              put("sampleCount", snap.oscilloscopeHistory.size)
              put("startTimeSec", snap.oscilloscopeHistory.first().timeSec)
              put("endTimeSec", snap.oscilloscopeHistory.last().timeSec)
              put(
                "channels",
                buildJsonObject {
                  channels.forEach { ch ->
                    val vals = snap.oscilloscopeHistory.mapNotNull { it.channelVoltages[ch] }
                    if (vals.isNotEmpty()) {
                      val minV = vals.minOrNull() ?: 0.0
                      val maxV = vals.maxOrNull() ?: 0.0
                      val avgV = vals.average()
                      val rmsV = sqrt(vals.sumOf { it * it } / max(1, vals.size))
                      put(
                        ch,
                        buildJsonObject {
                          put("minVolts", minV)
                          put("maxVolts", maxV)
                          put("vppVolts", maxV - minV)
                          put("avgVolts", avgV)
                          put("rmsVolts", rmsV)
                        },
                      )
                    }
                  }
                },
              )
            },
          )
        }
        if (snap.acSweepPoints.isNotEmpty()) {
          val peakPt = snap.acSweepPoints.maxBy { it.magnitudeDb }
          val cutoffPt = snap.acSweepPoints.firstOrNull { it.magnitudeDb <= peakPt.magnitudeDb - 3.0 }
          put(
            "acSweepSummary",
            buildJsonObject {
              put("pointCount", snap.acSweepPoints.size)
              put("startHz", snap.acSweepPoints.first().frequencyHz)
              put("stopHz", snap.acSweepPoints.last().frequencyHz)
              put("peakGainDb", peakPt.magnitudeDb)
              put("peakGainHz", peakPt.frequencyHz)
              cutoffPt?.let {
                put("minus3DbHz", it.frequencyHz)
                put("minus3DbPhaseDeg", it.phaseDeg)
              }
            },
          )
        }
      }.toString()

    return AiToolExecutionOutcome(
      isError = false, // Diagnostic JSON lets the model read why the simulation failed accurately
      resultJson = jsonStr,
      activitySummary = activitySummary,
      activityDetail = snap.errorMessage.orEmpty(),
    )
  }

  private sealed interface ComponentLookup {
    data class Found(val component: PlacedComponent) : ComponentLookup
    data class Err(val outcome: AiToolExecutionOutcome) : ComponentLookup
  }

  private fun resolveComponentLookup(
    components: List<PlacedComponent>,
    idOrLabel: String,
    rev: Long,
  ): ComponentLookup {
    components.firstOrNull { it.id == idOrLabel }?.let { return ComponentLookup.Found(it) }
    val labelMatches = components.filter { it.label.equals(idOrLabel, ignoreCase = true) }
    if (labelMatches.size == 1) return ComponentLookup.Found(labelMatches.first())
    val msg =
      if (labelMatches.size > 1) "Ambiguous component label '$idOrLabel'; pass exact componentId."
      else "Component '$idOrLabel' was not found in the circuit."
    val options = components.take(20).map { "${it.id} (${it.label}: ${it.typeId})" }
    return ComponentLookup.Err(
      errorOutcome(
        category = AiToolErrorCategory.COMPONENT_NOT_FOUND,
        message = msg,
        field = "componentId",
        expected = "Valid componentId",
        received = idOrLabel,
        rev = rev,
        options = options,
      )
    )
  }

  private inline fun JsonObject.optDoubleChecked(
    key: String,
    rev: Long,
    min: Double,
    max: Double,
    onError: (AiToolExecutionOutcome) -> Nothing,
  ): Double? {
    val el = this[key] ?: return null
    val prim = el as? JsonPrimitive
    val v = prim?.doubleOrNull ?: prim?.content?.toDoubleOrNull()
    if (v == null || v.isNaN() || v.isInfinite()) {
      onError(errorOutcome(AiToolErrorCategory.INVALID_PARAMETER_TYPE, "Parameter '$key' must be a number.", field = key, expected = "number", received = el.toString(), rev = rev))
    }
    if (v < min || v > max) {
      onError(errorOutcome(AiToolErrorCategory.INVALID_PARAMETER_VALUE, "Parameter '$key' ($v) must be within [$min, $max].", field = key, expected = "$min .. $max", received = v.toString(), rev = rev))
    }
    return v
  }

  private inline fun JsonObject.reqDouble(
    key: String,
    rev: Long,
    onError: (AiToolExecutionOutcome) -> Nothing,
  ): Double {
    val el = this[key]
      ?: onError(errorOutcome(AiToolErrorCategory.MISSING_REQUIRED_PARAMETER, "Missing required numeric parameter '$key'.", field = key, expected = "number", received = "<missing>", rev = rev))
    val prim = el as? JsonPrimitive
    val v = prim?.doubleOrNull ?: prim?.content?.toDoubleOrNull()
    if (v == null || v.isNaN() || v.isInfinite()) {
      onError(errorOutcome(AiToolErrorCategory.INVALID_PARAMETER_TYPE, "Parameter '$key' must be a finite number.", field = key, expected = "number", received = el.toString(), rev = rev))
    }
    return v
  }

  private fun errorOutcome(
    category: AiToolErrorCategory,
    message: String,
    field: String? = null,
    expected: String? = null,
    received: String? = null,
    rev: Long? = null,
    options: List<String> = emptyList(),
  ): AiToolExecutionOutcome =
    AiToolExecutionOutcome(
      isError = true,
      resultJson =
        AiToolErrorBuilder.build(
          category = category,
          message = message,
          field = field,
          expected = expected,
          received = received,
          retryable = true,
          circuitRevision = rev,
          availableOptions = options,
        ),
      activitySummary = "Tool validation failed: ${field ?: category.name}",
      activityDetail = message,
    )

  private class ToolParseException(val outcome: AiToolExecutionOutcome) : Exception(outcome.activityDetail)
}
