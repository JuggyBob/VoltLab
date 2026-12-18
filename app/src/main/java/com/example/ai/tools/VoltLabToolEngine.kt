package com.example.ai.tools

import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiPermissionMode
import com.example.ai.network.AiToolCall
import com.example.breadboard.BreadboardEngine
import com.example.breadboard.BreadboardWiringGuide
import com.example.catalog.ComponentCatalog
import com.example.math.CircuitMathSolver
import com.example.math.MathAnalysisTopic
import com.example.model.AnalysisMode
import com.example.model.ComponentCategory
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.simulation.AcPhasorSolver
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.MonteCarloConfig
import com.example.simulation.MonteCarloTarget
import com.example.simulation.PhasorConvention
import com.example.spice.SpiceCodec
import com.example.toolkit.ESeries
import com.example.toolkit.ElectronicsToolkitEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

class VoltLabToolEngine(
  private val gateway: CircuitWorkbenchGateway,
  private val toolTimeoutMs: Long = 15_000L,
) {
  private val json = Json { ignoreUnknownKeys = true }

  fun precheck(
    call: AiToolCall,
    permissionMode: AiPermissionMode,
    snapshotOverride: WorkbenchStateSnapshot? = null,
  ): AiToolPrecheckResult {
    val snapshot = snapshotOverride ?: gateway.snapshot()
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
        withContext(Dispatchers.Default) {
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
            "analyze_overstress" -> runAnalyzeOverstress()
            "run_monte_carlo" -> runMonteCarlo(precheck.normalizedArgs)
            "diagnose_troubleshooting_coach" -> runTroubleshootingCoach()
            "export_spice_netlist" -> runExportSpiceNetlist()
            "inspect_subcircuit" -> runInspectSubcircuit(precheck.normalizedArgs)
            "inspect_breadboard" -> runInspectBreadboard()
            "solve_circuit_math" -> runSolveCircuitMath(precheck.normalizedArgs)
            "analyze_ac_phasors" -> runAnalyzeAcPhasors(precheck.normalizedArgs)
            "get_breadboard_wiring_guide" -> runGetBreadboardWiringGuide()
            "electronics_calculator_helper" -> runElectronicsCalculatorHelper(precheck.normalizedArgs)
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
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      AiToolExecutionOutcome(
        isError = true,
        resultJson =
          AiToolErrorBuilder.build(
            category = AiToolErrorCategory.INTERNAL_ERROR,
            message = "Tool '${precheck.toolName}' failed: ${e.message ?: "unexpected error"}.",
            retryable = false,
            circuitRevision = gateway.snapshot().circuitRevision,
          ),
        activitySummary = "${precheck.toolName} failed",
      )
    }
  }

  suspend fun executeApprovedMutation(plan: AiValidatedMutationPlan): AiToolExecutionOutcome {
    return try {
      withTimeout(toolTimeoutMs) {
        withContext(Dispatchers.Default) {
          VoltLabMutationPlanner.executeMutationPlan(gateway, plan)
        }
      }
    } catch (_: TimeoutCancellationException) {
      AiToolExecutionOutcome(
        isError = true,
        resultJson =
          AiToolErrorBuilder.build(
            category = AiToolErrorCategory.TOOL_TIMEOUT,
            message = "Circuit edit '${plan.toolName}' timed out; verify circuit state before retrying.",
            retryable = false,
            circuitRevision = gateway.snapshot().circuitRevision,
          ),
        activitySummary = "Circuit edit timed out",
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      AiToolExecutionOutcome(
        isError = true,
        resultJson =
          AiToolErrorBuilder.build(
            category = AiToolErrorCategory.INTERNAL_ERROR,
            message = "Circuit edit '${plan.toolName}' failed: ${e.message ?: "unexpected error"}.",
            retryable = false,
            circuitRevision = gateway.snapshot().circuitRevision,
          ),
        activitySummary = "Circuit edit failed",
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
    val conn = ConnectivityAnalyzer.analyze(proj.components, proj.wires, st.localization?.ui, st.localization, proj.subcircuitDefinitions)
    val selectedComps = proj.components.filter { it.id in st.selectedComponentIds }
    val stress = gateway.analyzeOverstress()
    val mergedWarnings =
      st.simulation.warnings.map { "simulation" to it } +
        conn.warnings.map { "connectivity" to it }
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
        put("hierarchicalSubcircuitDefCount", proj.subcircuitDefinitions.size)
        put("toleranceSpecCount", proj.tolerances.size)
        put("hasBreadboardLayout", proj.breadboardState != null)
        put("overstressExceedingCount", stress.exceedingCount)
        put("overstressApproachingCount", stress.approachingCount)
        put("hasExplicitGround", proj.components.any { it.typeId == "ground" })
        put("analysisMode", proj.simulationSettings.analysisMode.name)
        put("simulationStatus", st.simulation.status.name)
        put("converged", st.simulation.converged)
        putFinite("totalPowerWatts", st.simulation.totalPowerWatts)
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
            mergedWarnings.map { (source, w) ->
              buildJsonObject {
                put("source", source)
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
      activitySummary = uiFmt(st, "ai_tool_sum_overview", "Inspected circuit overview (%d parts, %d wires)", proj.components.size, proj.wires.size),
      referencedComponents = selectedComps.map { AiComponentRef(it.id, it.label, it.typeId) },
    )
  }

  private fun runListComponents(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val categoryStr = args.optString("category")?.trim()?.uppercase(Locale.ROOT)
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
    val search = args.optString("search")?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val limit = (args.optInt("limit", rev, "limit") { return it.outcome } ?: 40).coerceIn(1, 100)
    val offset = (args.optInt("offset", rev, "offset") { return it.outcome } ?: 0).coerceAtLeast(0)

    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires, subcircuits = st.project.subcircuitDefinitions)
    val resolvedPairs =
      st.project.components.map { comp ->
        comp to ComponentCatalog.resolve(comp, st.project.subcircuitDefinitions)
      }
    val filtered =
      resolvedPairs.filter { (comp, def) ->
        val catOk = categoryFilter == null || def?.category == categoryFilter
        val typeOk = typeFilter == null || comp.typeId == typeFilter
        val searchOk =
          search.isEmpty() ||
            comp.label.lowercase(Locale.ROOT).contains(search) ||
            comp.typeId.lowercase(Locale.ROOT).contains(search) ||
            comp.annotation.lowercase(Locale.ROOT).contains(search) ||
            (def?.name?.lowercase(Locale.ROOT)?.contains(search) == true)
        catOk && typeOk && searchOk
      }
    val paged = filtered.drop(offset).take(limit)

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("simulationStatus", st.simulation.status.name)
        put("converged", st.simulation.converged)
        put("totalMatching", filtered.size)
        put("offset", offset)
        put("limit", limit)
        put("hasMore", offset + paged.size < filtered.size)
        put(
          "components",
          JsonArray(
            paged.map { (c, def) ->
              val rt = st.simulation.componentStates[c.id]
              buildJsonObject {
                put("id", c.id)
                put("label", c.label)
                put("typeId", c.typeId)
                put("definitionFound", def != null)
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
                  putFinite("branchCurrentAmps", rt.branchCurrentAmps)
                  putFinite("voltageDropVolts", rt.voltageDropVolts)
                  putFinite("powerWatts", rt.powerWatts)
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
      activitySummary = uiFmt(st, "ai_tool_sum_list_comps", "Listed %d of %d components", paged.size, filtered.size),
      referencedComponents = paged.take(10).map { (c, _) -> AiComponentRef(c.id, c.label, c.typeId) },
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
    val def = ComponentCatalog.resolve(comp, st.project.subcircuitDefinitions)
    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires, subcircuits = st.project.subcircuitDefinitions)
    val rt = st.simulation.componentStates[comp.id]

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("simulationStatus", st.simulation.status.name)
        put("converged", st.simulation.converged)
        put("definitionFound", def != null)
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
                  putFinite("voltageVolts", pinState.voltage)
                  putFinite("currentIntoPinAmps", pinState.currentIntoPin)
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
              putFinite("branchCurrentAmps", rt.branchCurrentAmps)
              putFinite("voltageDropVolts", rt.voltageDropVolts)
              putFinite("powerWatts", rt.powerWatts)
              putFinite("storedEnergyJoules", rt.storedEnergyJoules)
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
      activitySummary = uiFmt(st, "ai_tool_sum_inspect_comp", "Inspected %s (%s)", comp.label, def?.name ?: comp.typeId),
      referencedComponents = listOf(AiComponentRef(comp.id, comp.label, comp.typeId)),
    )
  }

  private fun runListNetsAndWires(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val netFilter = args.optInt("netId", rev, "netId") { return it.outcome }
    val limit = (args.optInt("limit", rev, "limit") { return it.outcome } ?: 60).coerceIn(1, 100)
    val offset = (args.optInt("offset", rev, "offset") { return it.outcome } ?: 0).coerceAtLeast(0)
    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires, subcircuits = st.project.subcircuitDefinitions)
    val compMap = st.project.components.associateBy { it.id }
    val terminalsByNet = conn.netByTerminal.entries.groupBy({ it.value }, { it.key })

    val allWiresWithNet =
      st.project.wires.map { w ->
        val netId = conn.netByTerminal[w.fromComponentId to w.fromPinId] ?: conn.netByTerminal[w.toComponentId to w.toPinId]
        w to netId
      }.filter { (_, nid) -> netFilter == null || nid == netFilter }

    val pagedWires = allWiresWithNet.drop(offset).take(limit)
    val allNets = terminalsByNet.keys.sorted()
    val filteredNets = if (netFilter != null) allNets.filter { it == netFilter } else allNets
    val shownUnconnected = conn.unconnectedPins.take(40)

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("groundNetId", conn.groundNetId)
        put("totalWiresMatching", allWiresWithNet.size)
        put("hasMoreWires", offset + pagedWires.size < allWiresWithNet.size)
        put(
          "nets",
          JsonArray(
            filteredNets.map { nid ->
              val terms = terminalsByNet[nid].orEmpty()
              val shownTerms = terms.take(25)
              buildJsonObject {
                put("netId", nid)
                st.project.netLabels[nid.toString()]?.let { put("label", it) }
                st.simulation.nodeVoltages[nid]?.let { putFinite("voltageVolts", it) }
                put("totalTerminals", terms.size)
                put("terminalsTruncated", terms.size > shownTerms.size)
                put(
                  "terminals",
                  JsonArray(
                    shownTerms.map { (cid, pid) ->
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
        put("totalUnconnectedPins", conn.unconnectedPins.size)
        put("unconnectedPinsTruncated", conn.unconnectedPins.size > shownUnconnected.size)
        put(
          "unconnectedPins",
          JsonArray(
            shownUnconnected.map { (cid, pid) ->
              val lbl = compMap[cid]?.label ?: cid
              JsonPrimitive("$lbl.$pid ($cid)")
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = uiFmt(st, "ai_tool_sum_list_nets", "Inspected %d nets and %d wires", filteredNets.size, pagedWires.size),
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
      activitySummary = uiFmt(st, "ai_tool_sum_sim_snapshot", "Read current simulation snapshot (%s)", st.simulation.status.name),
    )
  }

  private fun runListCatalogTypes(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val query = args.optString("query").orEmpty()
    val categoryStr = args.optString("category")?.trim()?.uppercase(Locale.ROOT)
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
    val allMatches = ComponentCatalog.search(query, categoryFilter, st.localization)
    val matches = allMatches.take(limit)

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("count", matches.size)
        put("totalMatching", allMatches.size)
        put("hasMore", allMatches.size > matches.size)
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
      activitySummary = uiFmt(st, "ai_tool_sum_catalog", "Searched component catalog (%d matches)", allMatches.size),
    )
  }

  private suspend fun runSimulationAnalysis(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val modeStr = args.optString("analysisMode")?.trim()?.uppercase(Locale.ROOT)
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

    if (mode != AnalysisMode.TRANSIENT && (duration != null || dt != null)) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "durationSec/timeStepSec apply only to TRANSIENT analysis, not ${mode.name}.",
        field = if (duration != null) "durationSec" else "timeStepSec",
        expected = "Omit transient parameters when analysisMode is ${mode.name}",
        received = (duration ?: dt).toString(),
        rev = rev,
      )
    }
    if (mode != AnalysisMode.AC_SWEEP && (acStart != null || acStop != null || ppd != null)) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "acStartHz/acStopHz/acPointsPerDecade apply only to AC_SWEEP analysis, not ${mode.name}.",
        field = when {
          acStart != null -> "acStartHz"
          acStop != null -> "acStopHz"
          else -> "acPointsPerDecade"
        },
        expected = "Omit AC sweep parameters when analysisMode is ${mode.name}",
        received = (acStart ?: acStop ?: ppd).toString(),
        rev = rev,
      )
    }

    val simCfg = st.project.simulationSettings
    val effectiveDuration = duration ?: simCfg.durationSec
    val effectiveDt = dt ?: simCfg.timeStepSec
    if (mode == AnalysisMode.TRANSIENT && effectiveDt >= effectiveDuration) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "timeStepSec ($effectiveDt) must be strictly less than durationSec ($effectiveDuration).",
        field = if (dt != null) "timeStepSec" else "durationSec",
        expected = "timeStepSec < durationSec",
        received = "timeStepSec=$effectiveDt, durationSec=$effectiveDuration",
        rev = rev,
      )
    }

    val effectiveAcStart = acStart ?: simCfg.acStartHz
    val effectiveAcStop = acStop ?: simCfg.acStopHz
    if (mode == AnalysisMode.AC_SWEEP && effectiveAcStop <= effectiveAcStart) {
      return errorOutcome(
        AiToolErrorCategory.INVALID_PARAMETER_VALUE,
        "acStopHz ($effectiveAcStop) must be strictly greater than acStartHz ($effectiveAcStart).",
        field = if (acStop != null) "acStopHz" else "acStartHz",
        expected = "> $effectiveAcStart",
        received = effectiveAcStop.toString(),
        rev = rev,
      )
    }

    val (runRev, snap) = gateway.runSimulation(mode, duration, dt, acStart, acStop, ppd)
    val compMap = st.project.components.associateBy { it.id }
    val failed = snap.status == SimulationStatus.ERROR || !snap.converged || snap.errorMessage != null
    val summary =
      if (failed) uiFmt(st, "ai_tool_sum_sim_failed", "Ran %s simulation (failed)", mode.name)
      else uiFmt(st, "ai_tool_sum_sim_converged", "Ran %s simulation (converged)", mode.name)
    return formatSimulationOutcome(
      snap = snap,
      rev = runRev,
      compMap = compMap,
      includeWaveforms = true,
      limit = 50,
      activitySummary = summary,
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
    val def = ComponentCatalog.resolve(comp, st.project.subcircuitDefinitions)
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

    paramDef.min?.let { minVal ->
      if (startVal < minVal || stopVal < minVal) {
        return errorOutcome(
          AiToolErrorCategory.INVALID_PARAMETER_VALUE,
          "Sweep range [$startVal, $stopVal] is below minimum $minVal for '${paramDef.key}'.",
          field = if (startVal < minVal) "startVal" else "stopVal",
          expected = ">= $minVal",
          received = "startVal=$startVal, stopVal=$stopVal",
          rev = rev,
        )
      }
    }
    paramDef.max?.let { maxVal ->
      if (startVal > maxVal || stopVal > maxVal) {
        return errorOutcome(
          AiToolErrorCategory.INVALID_PARAMETER_VALUE,
          "Sweep range [$startVal, $stopVal] exceeds maximum $maxVal for '${paramDef.key}'.",
          field = if (startVal > maxVal) "startVal" else "stopVal",
          expected = "<= $maxVal",
          received = "startVal=$startVal, stopVal=$stopVal",
          rev = rev,
        )
      }
    }

    val points = gateway.runParameterSweep(comp.id, paramKey, startVal, stopVal, steps, log, probeNet)
    val failedPoints = points.count { !it.converged }
    val jsonStr =
      buildJsonObject {
        put("success", failedPoints < points.size)
        put("circuitRevision", rev)
        put("componentId", comp.id)
        put("componentLabel", comp.label)
        put("paramKey", paramKey)
        put("pointCount", points.size)
        put("failedPointCount", failedPoints)
        put(
          "points",
          JsonArray(
            points.map { pt ->
              buildJsonObject {
                putFinite("paramValue", pt.paramValue)
                putFinite("outputVoltageVolts", pt.outputVoltage)
                putFinite("outputCurrentAmps", pt.outputCurrent)
                putFinite("totalPowerWatts", pt.totalPowerWatts)
                put("converged", pt.converged)
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = points.isEmpty() || failedPoints == points.size,
      resultJson = jsonStr,
      activitySummary = uiFmt(st, "ai_tool_sum_sweep", "Swept %s.%s (%d/%d converged)", comp.label, paramKey, points.size - failedPoints, points.size),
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
    val conn = ConnectivityAnalyzer.analyze(st.project.components, st.project.wires, subcircuits = st.project.subcircuitDefinitions)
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
        putFinite("vThVolts", th.vThVolts)
        putFinite("rThOhms", th.rThOhms)
        putFinite("iNortonAmps", th.iNortonAmps)
        put("isOpenCircuit", th.isOpenCircuit)
        put("note", th.note)
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = uiFmt(st, "ai_tool_sum_thevenin", "Computed Thevenin (Net %d ↔ Net %d): Vth=%s", netA, netB, UnitFormatter.formatSI(th.vThVolts, "V")),
    )
  }

  private fun runAnalyzeOverstress(): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val summary = gateway.analyzeOverstress()
    val alerts = summary.rankedAlerts
    val sortedReports =
      summary.reportsByComponentId.values.sortedWith(
        compareBy<com.example.simulation.ComponentStressReport> {
          when (it.overallStatus) {
            com.example.simulation.StressLevel.EXCEEDING -> 0
            com.example.simulation.StressLevel.APPROACHING -> 1
            com.example.simulation.StressLevel.SAFE -> 2
            com.example.simulation.StressLevel.UNKNOWN -> 3
          }
        }.thenByDescending { it.maxUtilizationRatio ?: -1.0 }
      )
    val shownReports = sortedReports.take(40)
    val refs =
      alerts.take(10).mapNotNull { r ->
        st.project.components.firstOrNull { it.id == r.componentId }?.let { AiComponentRef(it.id, it.label, it.typeId) }
      }
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("exceedingCount", summary.exceedingCount)
        put("approachingCount", summary.approachingCount)
        put("safeCount", summary.safeCount)
        put("unknownCount", summary.unknownCount)
        put("totalComponentCount", sortedReports.size)
        put("reportsTruncated", sortedReports.size > shownReports.size)
        put(
          "reports",
          JsonArray(
            shownReports.map { r ->
              buildJsonObject {
                put("componentId", r.componentId)
                put("componentLabel", r.componentLabel)
                put("typeId", r.typeId)
                put("overallStatus", r.overallStatus.name)
                r.maxUtilizationRatio?.let { putFinite("maxUtilizationRatio", it) }
                putFinite("powerWatts", r.powerWatts)
                putFinite("peakPowerWatts", r.peakPowerWatts)
                putFinite("voltageDropVolts", r.voltageDropVolts)
                putFinite("peakCurrentAmps", r.peakCurrentAmps)
                putFinite("rmsCurrentAmps", r.rmsCurrentAmps)
                put("polarityReversed", r.polarityReversed)
                put(
                  "checks",
                  JsonArray(
                    r.checks.map { ck ->
                      buildJsonObject {
                        put("dimension", ck.dimensionLabel)
                        putFinite("measuredValue", ck.measuredValue)
                        ck.ratedLimit?.let { putFinite("ratedLimit", it) }
                        put("unit", ck.unit)
                        ck.ratio?.let { putFinite("ratio", it) }
                        put("status", ck.status.name)
                        put("explanation", ck.explanation)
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
      activitySummary = uiFmt(st, "ai_tool_sum_overstress", "Overstress scan: %d exceeding, %d approaching", summary.exceedingCount, summary.approachingCount),
      referencedComponents = refs,
    )
  }

  private suspend fun runMonteCarlo(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val trials = (args.optInt("trialCount", rev, "trialCount") { return it.outcome } ?: 40).coerceIn(10, 200)
    val seed = (args.optInt("seed", rev, "seed") { return it.outcome } ?: 42).toLong()
    val modeStr = args.optString("analysisMode")?.trim()?.uppercase(Locale.ROOT)
    val mode =
      if (modeStr.isNullOrBlank()) AnalysisMode.DC_OP
      else AnalysisMode.entries.firstOrNull { it.name == modeStr }
        ?: return errorOutcome(
          AiToolErrorCategory.INVALID_PARAMETER_VALUE,
          "Invalid analysisMode '$modeStr'.",
          field = "analysisMode",
          expected = "DC_OP | TRANSIENT | AC_SWEEP",
          received = modeStr,
          rev = rev,
        )
    val targetStr = args.optString("target")?.trim()?.uppercase(Locale.ROOT)
    val target =
      if (targetStr.isNullOrBlank()) MonteCarloTarget.NODE_VOLTAGE
      else MonteCarloTarget.entries.firstOrNull { it.name == targetStr }
        ?: return errorOutcome(
          AiToolErrorCategory.INVALID_PARAMETER_VALUE,
          "Invalid Monte Carlo target '$targetStr'.",
          field = "target",
          expected = "NODE_VOLTAGE | COMPONENT_CURRENT | COMPONENT_POWER",
          received = targetStr,
          rev = rev,
        )
    val targetNetId = args.optInt("targetNetId", rev, "targetNetId") { return it.outcome }
    val rawCompId = args.optString("targetComponentId")?.trim()?.takeIf { it.isNotEmpty() }
    val resolvedCompId =
      if (rawCompId != null) {
        when (val lookup = resolveComponentLookup(st.project.components, rawCompId, rev)) {
          is ComponentLookup.Found -> lookup.component.id
          is ComponentLookup.Err -> return lookup.outcome
        }
      } else null
    val globalTol = args.optDoubleChecked("globalTolerancePercent", rev, 0.1, 50.0) { return it }

    val res =
      gateway.runMonteCarlo(
        MonteCarloConfig(
          trialCount = trials,
          seed = seed,
          analysisMode = mode,
          target = target,
          targetNetId = targetNetId,
          targetComponentId = resolvedCompId,
          globalToleranceOverridePercent = globalTol,
        )
      )

    val distNames = st.project.tolerances.values.map { it.distribution.name }.distinct().ifEmpty { listOf("UNIFORM") }
    val allFailed = res.succeededTrials == 0
    val jsonStr =
      buildJsonObject {
        put("success", !allFailed)
        if (allFailed) {
          put("errorCategory", AiToolErrorCategory.SIMULATION_FAILED.name)
          put("retryable", true)
        }
        put("circuitRevision", rev)
        put("trialCount", trials)
        put("seed", seed)
        put("distributionInfo", "Per-component ComponentToleranceSpec (${distNames.joinToString(", ")}; defaults to UNIFORM)")
        put("targetDescription", res.targetDescription)
        put("unit", res.unit)
        putFinite("nominalValue", res.nominalValue)
        put("succeededTrials", res.succeededTrials)
        put("failedTrials", res.failedTrials)
        putFinite("meanValue", res.meanValue)
        putFinite("stdDevValue", res.stdDevValue)
        putFinite("minValue", res.minValue)
        putFinite("maxValue", res.maxValue)
        putFinite("p5Value", res.p5Value)
        putFinite("p50Value", res.p50Value)
        putFinite("p95Value", res.p95Value)
        putFinite("worstCaseLow", res.worstCaseLow)
        putFinite("worstCaseHigh", res.worstCaseHigh)
        put("activePartsSummary", JsonArray(res.activePartsSummary.map { JsonPrimitive(it) }))
        if (res.note.isNotBlank()) put("note", res.note)
      }.toString()

    return AiToolExecutionOutcome(
      isError = allFailed,
      resultJson = jsonStr,
      activitySummary =
        if (allFailed) uiFmt(st, "ai_tool_sum_mc_failed", "Monte Carlo failed (0/%d trials converged)", trials)
        else uiFmt(st, "ai_tool_sum_mc_ok", "Monte Carlo (%d/%d): mean=%s", res.succeededTrials, trials, UnitFormatter.formatSI(res.meanValue, res.unit)),
    )
  }

  private fun runTroubleshootingCoach(): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val report = gateway.diagnoseTroubleshootingCoach()
    val refs =
      report.allHighlightComponentIds.take(12).mapNotNull { cid ->
        st.project.components.firstOrNull { it.id == cid }?.let { AiComponentRef(it.id, it.label, it.typeId) }
      }
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("readOnly", true)
        put("healthSummary", report.healthSummary)
        put(
          "confirmedFaults",
          JsonArray(
            report.confirmedFaults.map { f ->
              buildJsonObject {
                put("id", f.id)
                put("title", f.title)
                put("detail", f.detail)
                put("componentIds", JsonArray(f.componentIds.map { JsonPrimitive(it) }))
              }
            }
          ),
        )
        put(
          "possibleCauses",
          JsonArray(
            report.possibleCauses.map { f ->
              buildJsonObject {
                put("id", f.id)
                put("title", f.title)
                put("detail", f.detail)
                put("componentIds", JsonArray(f.componentIds.map { JsonPrimitive(it) }))
              }
            }
          ),
        )
        put(
          "progressiveHints",
          JsonArray(
            report.hints.map { h ->
              buildJsonObject {
                put("level", h.level)
                put("heading", h.heading)
                put("message", h.message)
                put("highlightComponentIds", JsonArray(h.highlightComponentIds.map { JsonPrimitive(it) }))
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = uiFmt(st, "ai_tool_sum_coach", "Coach diagnosis: %d confirmed, %d possible", report.confirmedFaults.size, report.possibleCauses.size),
      referencedComponents = refs,
    )
  }

  private fun runExportSpiceNetlist(): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val netlist = SpiceCodec.exportNetlist(st.project)
    val lines = netlist.lines()
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("lineCount", lines.size)
        put("spiceNetlist", netlist)
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = uiFmt(st, "ai_tool_sum_spice", "Exported SPICE netlist (%d lines)", lines.size),
    )
  }

  private fun runInspectSubcircuit(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val defs = st.project.subcircuitDefinitions
    val subIdArg = args.optString("subcircuitId")?.trim()?.takeIf { it.isNotEmpty() }
    val compIdArg = args.optString("componentId")?.trim()?.takeIf { it.isNotEmpty() }

    val resolvedSubId =
      when {
        subIdArg != null -> subIdArg
        compIdArg != null -> {
          val comp =
            when (val lookup = resolveComponentLookup(st.project.components, compIdArg, rev)) {
              is ComponentLookup.Found -> lookup.component
              is ComponentLookup.Err -> return lookup.outcome
            }
          val subId = comp.customComponentId ?: comp.params["subcircuitId"]
          if (subId.isNullOrBlank()) {
            return errorOutcome(
              AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              "Component '${comp.label}' (${comp.typeId}) is not a hierarchical subcircuit instance.",
              field = "componentId",
              expected = "Placed hierarchical_subcircuit component",
              received = comp.typeId,
              rev = rev,
            )
          }
          subId
        }
        else -> null
      }

    if (resolvedSubId != null) {
      val def = defs.firstOrNull { it.id == resolvedSubId }
        ?: return errorOutcome(
          AiToolErrorCategory.COMPONENT_NOT_FOUND,
          "Hierarchical subcircuit definition '$resolvedSubId' was not found.",
          field = "subcircuitId",
          expected = "Existing subcircuit definition ID",
          received = resolvedSubId,
          rev = rev,
          options = defs.map { "${it.id} (${it.name})" },
        )
      val jsonStr =
        buildJsonObject {
          put("success", true)
          put("circuitRevision", rev)
          put("id", def.id)
          put("name", def.name)
          put("shortPrefix", def.shortPrefix)
          put("description", def.description)
          put(
            "pins",
            JsonArray(
              def.pins.map { p ->
                buildJsonObject {
                  put("pinId", p.pinId)
                  put("pinName", p.pinName)
                  put("internalComponentId", p.internalComponentId)
                  put("internalPinId", p.internalPinId)
                  put("side", p.side.name)
                }
              }
            ),
          )
          put(
            "internalComponents",
            JsonArray(
              def.internalComponents.map { ic ->
                buildJsonObject {
                  put("id", ic.id)
                  put("label", ic.label)
                  put("typeId", ic.typeId)
                  put("params", buildJsonObject { ic.params.forEach { (k, v) -> put(k, v) } })
                }
              }
            ),
          )
          val internalCompMap = def.internalComponents.associateBy { it.id }
          val shownInternalWires = def.internalWires.take(60)
          put("internalWireCount", def.internalWires.size)
          put("internalWiresTruncated", def.internalWires.size > shownInternalWires.size)
          put(
            "internalWires",
            JsonArray(
              shownInternalWires.map { w ->
                buildJsonObject {
                  put("wireId", w.id)
                  put("fromComponentId", w.fromComponentId)
                  put("fromLabel", internalCompMap[w.fromComponentId]?.label ?: w.fromComponentId)
                  put("fromPinId", w.fromPinId)
                  put("toComponentId", w.toComponentId)
                  put("toLabel", internalCompMap[w.toComponentId]?.label ?: w.toComponentId)
                  put("toPinId", w.toPinId)
                }
              }
            ),
          )
        }.toString()
      return AiToolExecutionOutcome(
        isError = false,
        resultJson = jsonStr,
        activitySummary = uiFmt(st, "ai_tool_sum_sub_one", "Inspected subcircuit %s (%d parts)", def.name, def.internalComponents.size),
      )
    }

    val instances = st.project.components.filter { it.typeId == HierarchicalSubcircuitDef.TYPE_ID }
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("definitionCount", defs.size)
        put("placedInstanceCount", instances.size)
        put(
          "definitions",
          JsonArray(
            defs.map { d ->
              buildJsonObject {
                put("id", d.id)
                put("name", d.name)
                put("shortPrefix", d.shortPrefix)
                put("pinCount", d.pins.size)
                put("internalPartCount", d.internalComponents.size)
                put("internalWireCount", d.internalWires.size)
              }
            }
          ),
        )
        put(
          "instances",
          JsonArray(
            instances.map { inst ->
              buildJsonObject {
                put("componentId", inst.id)
                put("label", inst.label)
                put("subcircuitId", inst.customComponentId ?: inst.params["subcircuitId"] ?: "")
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = uiFmt(st, "ai_tool_sum_sub_all", "Listed %d hierarchical subcircuit(s)", defs.size),
    )
  }

  private fun runInspectBreadboard(): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val hasSavedLayout = st.project.breadboardState != null
    val bb = BreadboardEngine.ensureSynchronizedLayout(st.project)
    val shorts = BreadboardEngine.detectStripShorts(bb, st.project)
    val compMap = st.project.components.associateBy { it.id }
    val shownPlacements = bb.placements.values.take(40)
    val shownJumpers = bb.jumpers.take(50)

    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("hasSavedBreadboardLayout", hasSavedLayout)
        put("isSynthesizedPreview", !hasSavedLayout)
        put("columns", bb.columns)
        put("placedPartCount", bb.placements.size)
        put("placementsTruncated", bb.placements.size > shownPlacements.size)
        put("jumperCount", bb.jumpers.size)
        put("jumpersTruncated", bb.jumpers.size > shownJumpers.size)
        put("stripShortCount", shorts.size)
        put(
          "stripShortWarnings",
          JsonArray(
            shorts.map { sw ->
              buildJsonObject {
                put("componentId", sw.componentId)
                put("componentLabel", sw.componentLabel)
                put("stripId", sw.stripId)
                put("message", sw.message)
              }
            }
          ),
        )
        put(
          "placements",
          JsonArray(
            shownPlacements.map { pl ->
              val c = compMap[pl.componentId]
              buildJsonObject {
                put("componentId", pl.componentId)
                put("label", c?.label ?: pl.componentId)
                put(
                  "pinHoles",
                  buildJsonObject {
                    pl.pinHoles.forEach { (pinId, holeId) ->
                      val strip = BreadboardEngine.stripIdForHole(holeId, bb.columns) ?: "UNKNOWN"
                      put(pinId, "$holeId ($strip)")
                    }
                  },
                )
              }
            }
          ),
        )
        put(
          "jumpers",
          JsonArray(
            shownJumpers.map { j ->
              buildJsonObject {
                put("id", j.id)
                put("fromHole", j.fromHole)
                put("toHole", j.toHole)
                put("colorTag", j.colorTag)
              }
            }
          ),
        )
      }.toString()

    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = uiFmt(st, "ai_tool_sum_breadboard", "Inspected breadboard (%d parts, %d jumpers, %d shorts)", bb.placements.size, bb.jumpers.size, shorts.size),
    )
  }

  private fun runSolveCircuitMath(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val topicStr = args.optString("topic")?.trim()?.uppercase(Locale.ROOT)
    val topic =
      if (topicStr.isNullOrBlank()) {
        MathAnalysisTopic.AUTO_OVERVIEW
      } else {
        MathAnalysisTopic.entries.firstOrNull { it.name == topicStr }
          ?: return errorOutcome(
            AiToolErrorCategory.INVALID_PARAMETER_VALUE,
            "Unknown math topic '$topicStr'.",
            field = "topic",
            expected = MathAnalysisTopic.entries.joinToString(" | ") { it.name },
            received = topicStr,
            rev = rev,
          )
      }
    val res = CircuitMathSolver.solve(st.project, st.simulation, topic)
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("topic", res.topic.name)
        put("summary", res.summary)
        put("availableTopics", JsonArray(res.availableTopics.map { JsonPrimitive(it.name) }))
        put(
          "steps",
          JsonArray(
            res.steps.map { step ->
              buildJsonObject {
                put("stepNumber", step.stepNumber)
                put("title", step.title)
                put("equationLatex", step.equationLatex)
                put("substitutionText", step.substitutionText)
                put("resultSummary", step.resultSummary)
                put("relatedComponentIds", JsonArray(step.relatedComponentIds.map { JsonPrimitive(it) }))
              }
            },
          ),
        )
        put(
          "comparisons",
          JsonArray(
            res.comparisons.map { cmp ->
              buildJsonObject {
                put("label", cmp.quantityLabel)
                putFinite("theoreticalValue", cmp.theoreticalValue)
                putFinite("simulatedValue", cmp.simulatedValue)
                put("unit", cmp.unit)
                cmp.percentError?.let { putFinite("percentError", it) }
              }
            },
          ),
        )
        put("limitations", JsonArray(res.limitations.map { JsonPrimitive(it) }))
      }.toString()
    val refs =
      res.steps.flatMap { it.relatedComponentIds }.distinct().mapNotNull { cid ->
        st.project.components.firstOrNull { it.id == cid }?.let { AiComponentRef(it.id, it.label, it.typeId) }
      }
    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Solved step-by-step math (${res.steps.size} steps)",
      referencedComponents = refs,
    )
  }

  private fun runAnalyzeAcPhasors(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val freqHz =
      args.optDoubleChecked("frequencyHz", rev, min = 1e-3, max = 1e9) { return it }
        ?: AcPhasorSolver.defaultFrequencyFor(st.project)
    val convStr = args.optString("convention")?.trim()?.uppercase(Locale.ROOT)
    val convention =
      when {
        convStr.isNullOrBlank() || convStr == "RMS" -> PhasorConvention.RMS
        convStr == "PEAK" -> PhasorConvention.PEAK
        else ->
          return errorOutcome(
            AiToolErrorCategory.INVALID_PARAMETER_VALUE,
            "Invalid convention '$convStr'.",
            field = "convention",
            expected = "RMS | PEAK",
            received = convStr,
            rev = rev,
          )
      }
    val res = AcPhasorSolver.analyze(st.project, frequencyHz = freqHz, convention = convention)
    val apparentVa = kotlin.math.hypot(res.totalRealPowerWatts, res.totalReactivePowerVar)
    val jsonStr =
      buildJsonObject {
        put("success", res.converged)
        put("circuitRevision", rev)
        putFinite("frequencyHz", res.frequencyHz)
        putFinite("omegaRadPerSec", res.omegaRadPerSec)
        put("convention", res.convention.name)
        res.sourceLabel?.let { put("sourceLabel", it) }
        put("dominantPhaseCharacter", res.dominantPhaseCharacter.name)
        putFinite("realPowerWatts", res.totalRealPowerWatts)
        putFinite("reactivePowerVar", res.totalReactivePowerVar)
        putFinite("apparentPowerVa", apparentVa)
        res.powerFactor?.let { putFinite("powerFactor", it) }
        put(
          "nodePhasors",
          JsonArray(
            res.nodePhasors.take(25).map { np ->
              buildJsonObject {
                put("netId", np.netId)
                put("netName", np.netName)
                put("polar", np.voltagePhasor.formatPolar("V", 3))
                put("rect", np.voltagePhasor.formatRect("V", 3))
                putFinite("magnitudeVolts", np.voltagePhasor.mag)
                putFinite("angleDeg", np.voltagePhasor.angleDeg)
              }
            },
          ),
        )
        put(
          "componentImpedances",
          JsonArray(
            res.componentImpedances.take(25).map { ci ->
              buildJsonObject {
                put("componentId", ci.componentId)
                put("label", ci.label)
                put("behavior", ci.behavior.name)
                put("impedanceRect", ci.impedance.formatRect("Ω", 3))
                put("impedancePolar", ci.impedance.formatPolar("Ω", 3))
                put("currentPolar", ci.currentPhasor.formatPolar("A", 3))
                put("voltagePolar", ci.voltagePhasor.formatPolar("V", 3))
              }
            },
          ),
        )
        res.resonance?.let { ri ->
          put(
            "resonance",
            buildJsonObject {
              putFinite("resonantFreqHz", ri.resonantFreqHz)
              putFinite("effectiveInductanceH", ri.effectiveInductanceH)
              putFinite("effectiveCapacitanceF", ri.effectiveCapacitanceF)
              ri.qualityFactor?.let { putFinite("qualityFactor", it) }
              put("relationToSelectedFreq", ri.relationToSelectedFreq)
            },
          )
        }
        put("limitations", JsonArray(res.limitations.map { JsonPrimitive(it) }))
        res.errorMessage?.let { put("errorMessage", it) }
      }.toString()
    val pfStr = res.powerFactor?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"
    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Analyzed AC phasors @ ${UnitFormatter.formatSI(res.frequencyHz, "Hz", 2)} (PF=$pfStr)",
    )
  }

  private fun runGetBreadboardWiringGuide(): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val plan = BreadboardWiringGuide.generate(project = st.project, snapshot = st.simulation)
    val jsonStr =
      buildJsonObject {
        put("success", true)
        put("circuitRevision", rev)
        put("stepCount", plan.steps.size)
        put("stripShortCount", plan.stripShortWarnings.size)
        put("unplacedComponents", JsonArray(plan.unplacedComponentLabels.map { JsonPrimitive(it) }))
        put("hardwareNotes", JsonArray(plan.hardwareNotes.map { JsonPrimitive(it) }))
        put(
          "steps",
          JsonArray(
            plan.steps.map { step ->
              buildJsonObject {
                put("stepNumber", step.stepNumber)
                put("type", step.type.name)
                put("title", step.title)
                put("instruction", step.instruction)
                put("holes", JsonArray(step.highlightHoles.map { JsonPrimitive(it) }))
                put("pinToHoleSummary", JsonArray(step.pinToHoleSummary.map { JsonPrimitive(it) }))
                step.polarityWarning?.let { put("polarityWarning", it) }
                step.safetyNote?.let { put("safetyNote", it) }
              }
            },
          ),
        )
      }.toString()
    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Generated breadboard guide (${plan.steps.size} steps)",
    )
  }

  private fun runElectronicsCalculatorHelper(args: JsonObject): AiToolExecutionOutcome {
    val st = gateway.snapshot()
    val rev = st.circuitRevision
    val mode = args.reqString("mode", "mode", rev)?.trim()?.uppercase(Locale.ROOT)
      ?: return missingOrTypeErr(args, "mode", "mode", "string", rev).outcome
    val v = args.optDoubleChecked("voltageV", rev, -1e9, 1e9) { return it }
    val i = args.optDoubleChecked("currentA", rev, -1e9, 1e9) { return it }
    val r1 = args.optDoubleChecked("r1Ohms", rev, 0.0, 1e12) { return it }
    val r2 = args.optDoubleChecked("r2Ohms", rev, 0.0, 1e12) { return it }
    val c = args.optDoubleChecked("capacitanceF", rev, 0.0, 10.0) { return it }
    val l = args.optDoubleChecked("inductanceH", rev, 0.0, 1000.0) { return it }
    val f = args.optDoubleChecked("frequencyHz", rev, 0.0, 1e9) { return it }
    val vf = args.optDoubleChecked("forwardVoltageV", rev, 0.0, 50.0) { return it } ?: 2.0
    val flag = (args["flag"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true

    val jsonStr =
      when (mode) {
        "OHMS_LAW" -> {
          val res = ElectronicsToolkitEngine.solveOhmsLaw(v, i, r1, null)
          buildJsonObject {
            put("success", res.valid)
            putFinite("voltageV", res.voltageV)
            putFinite("currentA", res.currentA)
            putFinite("resistanceOhms", res.resistanceOhms)
            putFinite("powerW", res.powerW)
            res.errorNote?.let { put("errorNote", it) }
          }.toString()
        }
        "VOLTAGE_DIVIDER" -> {
          val res = ElectronicsToolkitEngine.solveVoltageDivider(v ?: 5.0, r1 ?: 1000.0, r2 ?: 1000.0, null)
          buildJsonObject {
            put("success", true)
            putFinite("vOutUnloaded", res.vOutUnloaded)
            putFinite("totalCurrentA", res.totalCurrentA)
            putFinite("powerR1W", res.powerR1W)
            putFinite("powerR2W", res.powerR2W)
            putFinite("nearestR1E24", res.nearestR1E24)
            putFinite("nearestR2E24", res.nearestR2E24)
          }.toString()
        }
        "LED_RESISTOR" -> {
          val res = ElectronicsToolkitEngine.solveLedResistor(v ?: 5.0, vf, (i ?: 0.015) * 1000.0)
          buildJsonObject {
            put("success", res.valid)
            putFinite("exactOhms", res.exactOhms)
            putFinite("nearestE24Ohms", res.nearestE24Ohms)
            putFinite("nearestE12Ohms", res.nearestE12Ohms)
            putFinite("actualCurrentA", res.actualCurrentA)
            putFinite("resistorPowerW", res.resistorPowerW)
            putFinite("recommendedWattageW", res.recommendedWattageW)
            res.errorNote?.let { put("errorNote", it) }
          }.toString()
        }
        "RC_RL_FILTER" -> {
          val res = ElectronicsToolkitEngine.solveRcRlFilter(isRc = flag, rOhms = r1 ?: 1000.0, reactiveValue = if (flag) (c ?: 100e-9) else (l ?: 10e-3), testFreqHz = f)
          buildJsonObject {
            put("success", true)
            putFinite("tauSec", res.tauSec)
            putFinite("cutoffFreqHz", res.cutoffFreqHz)
            putFinite("settleTime5TauSec", res.settleTime5TauSec)
            res.gainDbAtTestFreq?.let { putFinite("gainDbAtTestFreq", it) }
            res.phaseDegAtTestFreq?.let { putFinite("phaseDegAtTestFreq", it) }
          }.toString()
        }
        "OPAMP_GAIN" -> {
          val res = ElectronicsToolkitEngine.solveOpAmpGain(isInverting = flag, r1Ohms = r1 ?: 1000.0, rfOhms = r2 ?: 10000.0, vIn = v ?: 1.0)
          buildJsonObject {
            put("success", true)
            putFinite("gain", res.gain)
            putFinite("vOutIdeal", res.vOutIdeal)
            putFinite("gainDb", res.gainDb)
          }.toString()
        }
        "TIMER_555" -> {
          val res = ElectronicsToolkitEngine.solveTimer555(astable = flag, r1Ohms = r1 ?: 1000.0, r2Ohms = r2 ?: 10000.0, capF = c ?: 10e-6)
          buildJsonObject {
            put("success", true)
            res.frequencyHz?.let { putFinite("frequencyHz", it) }
            putFinite("periodSec", res.periodSec)
            putFinite("highTimeSec", res.highTimeSec)
            res.lowTimeSec?.let { putFinite("lowTimeSec", it) }
            res.dutyCyclePct?.let { putFinite("dutyCyclePct", it) }
          }.toString()
        }
        "AC_IMPEDANCE" -> {
          val res = ElectronicsToolkitEngine.solveAcImpedance(f ?: 1000.0, r1 ?: 100.0, l ?: 10e-3, c ?: 1e-6)
          buildJsonObject {
            put("success", true)
            putFinite("xlOhms", res.xlOhms)
            putFinite("xcOhms", res.xcOhms)
            putFinite("netReactanceOhms", res.netReactanceOhms)
            putFinite("impedanceMagOhms", res.impedanceMagOhms)
            putFinite("impedancePhaseDeg", res.impedancePhaseDeg)
            res.resonantFreqHz?.let { putFinite("resonantFreqHz", it) }
          }.toString()
        }
        "E_SERIES_MATCH" -> {
          val target = (r1 ?: v ?: 1000.0).coerceAtLeast(0.01)
          val e12 = ElectronicsToolkitEngine.nearestStandardValue(target, ESeries.E12)
          val e24 = ElectronicsToolkitEngine.nearestStandardValue(target, ESeries.E24)
          val bands4 = ElectronicsToolkitEngine.encodeResistorValue(e24.nearestValue, 4)
          buildJsonObject {
            put("success", true)
            putFinite("targetValue", target)
            putFinite("nearestE12", e12.nearestValue)
            putFinite("e12ErrorPct", e12.percentError)
            putFinite("nearestE24", e24.nearestValue)
            putFinite("e24ErrorPct", e24.percentError)
            put("bands4Color", bands4.bands.joinToString("-") { it.label })
          }.toString()
        }
        else ->
          return errorOutcome(
            AiToolErrorCategory.INVALID_PARAMETER_VALUE,
            "Unsupported calculator mode '$mode'.",
            field = "mode",
            expected = "OHMS_LAW | VOLTAGE_DIVIDER | LED_RESISTOR | RC_RL_FILTER | OPAMP_GAIN | TIMER_555 | AC_IMPEDANCE | E_SERIES_MATCH",
            received = mode,
            rev = rev,
          )
      }
    return AiToolExecutionOutcome(
      isError = false,
      resultJson = jsonStr,
      activitySummary = "Evaluated $mode formula",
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
        putFinite("simTimeSec", snap.simTimeSec)
        put("iterationCount", snap.iterationCount)
        putFinite("totalPowerWatts", snap.totalPowerWatts)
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
            snap.nodeVoltages.toSortedMap().forEach { (netId, v) -> putFinite(netId.toString(), v) }
          },
        )
        val sortedStates =
          snap.componentStates.values
            .sortedWith(compareBy({ compMap[it.componentId]?.label ?: "" }, { it.componentId }))
            .take(limit)
        put("totalComponentStates", snap.componentStates.size)
        put("componentStatesTruncated", snap.componentStates.size > sortedStates.size)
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
                putFinite("branchCurrentAmps", rt.branchCurrentAmps)
                putFinite("voltageDropVolts", rt.voltageDropVolts)
                putFinite("powerWatts", rt.powerWatts)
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
              putFinite("startTimeSec", snap.oscilloscopeHistory.first().timeSec)
              putFinite("endTimeSec", snap.oscilloscopeHistory.last().timeSec)
              put(
                "channels",
                buildJsonObject {
                  channels.forEach { ch ->
                    val samples =
                      snap.oscilloscopeHistory.mapNotNull { pt ->
                        pt.channelVoltages[ch]?.let { v -> pt.timeSec to v }
                      }
                    if (samples.isNotEmpty()) {
                      var minV = Double.POSITIVE_INFINITY
                      var maxV = Double.NEGATIVE_INFINITY
                      for ((_, v) in samples) {
                        if (v < minV) minV = v
                        if (v > maxV) maxV = v
                      }
                      val tStart = samples.first().first
                      val tEnd = samples.last().first
                      val totalDt = tEnd - tStart
                      val (avgV, rmsV) =
                        if (samples.size >= 2 && totalDt > 1e-18) {
                          var area = 0.0
                          var sqArea = 0.0
                          for (idx in 0 until samples.lastIndex) {
                            val (t0, v0) = samples[idx]
                            val (t1, v1) = samples[idx + 1]
                            val dtStep = (t1 - t0).coerceAtLeast(0.0)
                            area += 0.5 * (v0 + v1) * dtStep
                            sqArea += ((v0 * v0 + v0 * v1 + v1 * v1) / 3.0) * dtStep
                          }
                          (area / totalDt) to sqrt((sqArea / totalDt).coerceAtLeast(0.0))
                        } else {
                          val v0 = samples.first().second
                          v0 to abs(v0)
                        }
                      put(
                        ch,
                        buildJsonObject {
                          put("sampleCount", samples.size)
                          putFinite("startTimeSec", tStart)
                          putFinite("endTimeSec", tEnd)
                          putFinite("minVolts", minV)
                          putFinite("maxVolts", maxV)
                          putFinite("vppVolts", maxV - minV)
                          putFinite("avgVolts", avgV)
                          putFinite("rmsVolts", rmsV)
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
          val pts = snap.acSweepPoints
          var peakIdx = 0
          for (i in pts.indices) {
            if (pts[i].magnitudeDb > pts[peakIdx].magnitudeDb) peakIdx = i
          }
          val peakPt = pts[peakIdx]
          val targetDb = peakPt.magnitudeDb - 3.0
          val lowerCut = findCutoffCrossing(pts, startIdx = peakIdx, step = -1, targetDb = targetDb)
          val upperCut = findCutoffCrossing(pts, startIdx = peakIdx, step = 1, targetDb = targetDb)
          val primaryCut = upperCut ?: lowerCut
          put(
            "acSweepSummary",
            buildJsonObject {
              put("pointCount", pts.size)
              putFinite("startHz", pts.first().frequencyHz)
              putFinite("stopHz", pts.last().frequencyHz)
              putFinite("peakGainDb", peakPt.magnitudeDb)
              putFinite("peakGainHz", peakPt.frequencyHz)
              lowerCut?.let { (hz, ph) ->
                putFinite("lowerMinus3DbHz", hz)
                putFinite("lowerMinus3DbPhaseDeg", ph)
              }
              upperCut?.let { (hz, ph) ->
                putFinite("upperMinus3DbHz", hz)
                putFinite("upperMinus3DbPhaseDeg", ph)
              }
              primaryCut?.let { (hz, ph) ->
                putFinite("minus3DbHz", hz)
                putFinite("minus3DbPhaseDeg", ph)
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

  private fun findCutoffCrossing(
    pts: List<com.example.model.AcFrequencyPoint>,
    startIdx: Int,
    step: Int,
    targetDb: Double,
  ): Pair<Double, Double>? {
    var i = startIdx
    while (i + step in pts.indices) {
      val a = pts[i]
      val b = pts[i + step]
      if (b.magnitudeDb <= targetDb) {
        val denom = b.magnitudeDb - a.magnitudeDb
        val t = if (abs(denom) > 1e-12) ((targetDb - a.magnitudeDb) / denom).coerceIn(0.0, 1.0) else 1.0
        val hz = a.frequencyHz + (b.frequencyHz - a.frequencyHz) * t
        val ph = a.phaseDeg + (b.phaseDeg - a.phaseDeg) * t
        return hz to ph
      }
      i += step
    }
    return null
  }

  private fun JsonObjectBuilder.putFinite(key: String, value: Double) {
    if (value.isFinite()) put(key, value) else put(key, JsonNull)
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
    val needle = idOrLabel.trim().lowercase(Locale.ROOT)
    val ranked =
      components.sortedBy { c ->
        val lbl = c.label.lowercase(Locale.ROOT)
        val tid = c.typeId.lowercase(Locale.ROOT)
        val id = c.id.lowercase(Locale.ROOT)
        when {
          lbl == needle || id == needle -> 0
          lbl.startsWith(needle) -> 1
          lbl.contains(needle) -> 2
          tid.contains(needle) || id.contains(needle) -> 3
          else -> 4
        }
      }
    val msg =
      when {
        labelMatches.size > 1 -> "Ambiguous component label '$idOrLabel'; pass exact componentId."
        components.size > 20 -> "Component '$idOrLabel' was not found in the circuit (showing top 20 of ${components.size} candidates)."
        else -> "Component '$idOrLabel' was not found in the circuit."
      }
    val options = ranked.take(20).map { "${it.id} (${it.label}: ${it.typeId})" }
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

  private fun uiFmt(
    st: WorkbenchStateSnapshot,
    key: String,
    fallback: String,
    vararg args: Any?,
  ): String {
    val nonNullArgs: Array<Any> = Array(args.size) { args[it] ?: "" }
    val ui = st.localization?.ui
    val raw = ui?.get(key)?.takeIf { it != key }
    return if (raw != null) ui.format(key, *nonNullArgs) else String.format(Locale.US, fallback, *nonNullArgs)
  }

  private inline fun JsonObject.optDoubleChecked(
    key: String,
    rev: Long,
    min: Double,
    max: Double,
    onError: (AiToolExecutionOutcome) -> Nothing,
  ): Double? {
    val el = this[key] ?: return null
    if (el is JsonNull) return null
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
