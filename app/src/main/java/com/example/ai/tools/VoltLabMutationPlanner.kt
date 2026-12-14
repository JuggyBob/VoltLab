package com.example.ai.tools

import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiPendingMutationItem
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.layout.AutoLayoutEngine
import com.example.model.CircuitProject
import com.example.model.ComponentDefinition
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.ParamType
import com.example.model.PlacedComponent
import com.example.model.SubcircuitPinMapping
import com.example.model.SubcircuitPortSide
import com.example.model.UnitFormatter
import com.example.model.Wire
import com.example.simulation.ConnectivityAnalyzer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.util.Locale
import java.util.UUID

internal object VoltLabMutationPlanner {
  private val validWireColors = setOf("auto", "red", "black", "blue", "green", "amber")

  fun precheckMutation(
    toolName: String,
    args: JsonObject,
    snapshot: WorkbenchStateSnapshot,
  ): AiToolPrecheckResult {
    val rev = snapshot.circuitRevision
    val project = snapshot.project
    val ops = mutableListOf<AiValidatedBatchOp>()
    val previews = mutableListOf<AiPendingMutationItem>()

    // Track virtual state so multi-op batches and single mutations validate pin IDs, labels, and duplicates accurately
    val virtualComps = project.components.associateBy { it.id }.toMutableMap()
    val virtualWires = project.wires.toMutableList()
    val virtualSubcircuits = project.subcircuitDefinitions.toMutableList()
    val tempRefToId = mutableMapOf<String, String>()
    val usedLabels = project.components.map { it.label.lowercase(Locale.ROOT) }.toMutableSet()

    fun resolveRef(rawIdOrTemp: String, field: String): Pair<PlacedComponent?, AiToolPrecheckResult.ValidationError?> {
      val mappedId = tempRefToId[rawIdOrTemp] ?: rawIdOrTemp
      virtualComps[mappedId]?.let { return it to null }
      val labelMatches = virtualComps.values.filter { it.label.equals(rawIdOrTemp, ignoreCase = true) }
      if (labelMatches.size == 1) return labelMatches.first() to null
      val options = virtualComps.values.take(20).map { "${it.id} (${it.label}: ${it.typeId})" }
      return null to err(
        category = AiToolErrorCategory.COMPONENT_NOT_FOUND,
        message =
          if (labelMatches.size > 1) "Ambiguous component reference '$rawIdOrTemp'; pass the exact componentId."
          else "No component found matching '$rawIdOrTemp'.",
        field = field,
        expected = "Existing componentId (or tempRef declared earlier in operations)",
        received = rawIdOrTemp,
        rev = rev,
        options = options,
      )
    }

    fun buildStageOp(opName: String, obj: JsonObject, index: Int?): AiToolPrecheckResult.ValidationError? {
      val fieldPrefix = if (index != null) "operations[$index]." else ""
      when (opName) {
        "add_component" -> {
          val typeId = obj.reqString("typeId", "${fieldPrefix}typeId", rev)
            ?: return missingOrTypeErr(obj, "typeId", "${fieldPrefix}typeId", "string", rev)
          val def = ComponentCatalog.find(typeId)
            ?: return err(
              category = AiToolErrorCategory.UNKNOWN_COMPONENT_TYPE,
              message = "Unknown component typeId '$typeId'. Call list_available_component_types to inspect valid IDs.",
              field = "${fieldPrefix}typeId",
              expected = "Valid ComponentCatalog typeId",
              received = typeId,
              rev = rev,
              options = ComponentCatalog.search(typeId).take(12).map { "${it.typeId} (${it.name})" }
                .ifEmpty { ComponentCatalog.all.take(15).map { it.typeId } },
            )
          val tempRef = obj.optStringChecked("tempRef", rev, "${fieldPrefix}tempRef") { return it }?.takeIf { it.isNotBlank() }
          if (tempRef != null && tempRefToId.containsKey(tempRef)) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Duplicate tempRef '$tempRef' inside operations batch.",
              field = "${fieldPrefix}tempRef",
              expected = "Unique tempRef string",
              received = tempRef,
              rev = rev,
            )
          }
          val x = obj.optFloat("x", rev, "${fieldPrefix}x") { return it } ?: GeometryHelper.snap((virtualComps.size % 6) * 2f - 4f, true, 1f)
          val y = obj.optFloat("y", rev, "${fieldPrefix}y") { return it } ?: GeometryHelper.snap((virtualComps.size / 6) * 2f - 2f, true, 1f)
          if (x !in -500f..500f) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Coordinate x=$x is out of supported canvas bounds (-500..500).",
              field = "${fieldPrefix}x",
              expected = "-500..500",
              received = x.toString(),
              rev = rev,
            )
          }
          if (y !in -500f..500f) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Coordinate y=$y is out of supported canvas bounds (-500..500).",
              field = "${fieldPrefix}y",
              expected = "-500..500",
              received = y.toString(),
              rev = rev,
            )
          }
          val rot = obj.optInt("rotationDeg", rev, "${fieldPrefix}rotationDeg") { return it } ?: 0
          if (rot !in setOf(0, 90, 180, 270)) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "rotationDeg must be 0, 90, 180, or 270.",
              field = "${fieldPrefix}rotationDeg",
              expected = "0 | 90 | 180 | 270",
              received = rot.toString(),
              rev = rev,
            )
          }
          val customLabel = obj.optStringChecked("label", rev, "${fieldPrefix}label") { return it }?.trim()?.takeIf { it.isNotEmpty() }
          if (customLabel != null && customLabel.lowercase(Locale.ROOT) in usedLabels) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Component label '$customLabel' is already in use.",
              field = "${fieldPrefix}label",
              expected = "Unique component label",
              received = customLabel,
              rev = rev,
            )
          }
          val assignedLabel =
            customLabel ?: run {
              var n = 1
              while ("${def.defaultPrefix}$n".lowercase(Locale.ROOT) in usedLabels) n++
              "${def.defaultPrefix}$n"
            }
          usedLabels.add(assignedLabel.lowercase(Locale.ROOT))
          val annotation = obj.optStringChecked("annotation", rev, "${fieldPrefix}annotation") { return it }.orEmpty()
          val defaultParams = def.params.associate { it.key to it.defaultValue }.toMutableMap()
          val rawParams = obj["params"]
          if (rawParams != null) {
            val paramObj = (rawParams as? JsonObject)
              ?: return err(
                category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
                message = "params must be a JSON object mapping parameter keys to values.",
                field = "${fieldPrefix}params",
                expected = "JSON object",
                received = rawParams.toString(),
                rev = rev,
              )
            validateParamUpdates(def, paramObj, "${fieldPrefix}params", rev)?.let { return it }
            for ((k, v) in paramObj) {
              defaultParams[k] = jsonPrimitiveToString(v)
            }
          }
          val assignedId = UUID.randomUUID().toString()
          if (tempRef != null) tempRefToId[tempRef] = assignedId
          val placed =
            PlacedComponent(
              id = assignedId,
              typeId = def.typeId,
              label = assignedLabel,
              x = x,
              y = y,
              rotationDeg = rot,
              params = defaultParams,
              annotation = annotation,
            )
          virtualComps[assignedId] = placed
          ops += AiValidatedBatchOp.AddComponent(tempRef, assignedId, def.typeId, assignedLabel, x, y, rot, defaultParams, annotation)
          previews += AiPendingMutationItem("Add $assignedLabel (${def.name})", "Place at ($x, $y) rot ${rot}°")
        }

        "update_component_params" -> {
          val targetRef = obj.reqString("componentId", "${fieldPrefix}componentId", rev)
            ?: return missingOrTypeErr(obj, "componentId", "${fieldPrefix}componentId", "string", rev)
          val (comp, compErr) = resolveRef(targetRef, "${fieldPrefix}componentId")
          if (compErr != null || comp == null) return compErr
          val def = ComponentCatalog.resolve(comp, virtualSubcircuits)
            ?: return err(
              category = AiToolErrorCategory.UNKNOWN_COMPONENT_TYPE,
              message = "Component ${comp.label} uses unknown type '${comp.typeId}'.",
              field = "${fieldPrefix}componentId",
              rev = rev,
            )
          val newLabel = obj.optStringChecked("label", rev, "${fieldPrefix}label") { return it }?.trim()?.takeIf { it.isNotEmpty() }
          if (newLabel != null && !newLabel.equals(comp.label, ignoreCase = true) && newLabel.lowercase(Locale.ROOT) in usedLabels) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Component label '$newLabel' is already in use.",
              field = "${fieldPrefix}label",
              expected = "Unique component label",
              received = newLabel,
              rev = rev,
            )
          }
          val newAnnotation =
            if (obj.containsKey("annotation")) obj.optStringChecked("annotation", rev, "${fieldPrefix}annotation") { return it }.orEmpty()
            else null
          val rawParams = obj["params"]
          val paramUpdates = linkedMapOf<String, String>()
          if (rawParams != null) {
            val paramObj = (rawParams as? JsonObject)
              ?: return err(
                category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
                message = "params must be a JSON object.",
                field = "${fieldPrefix}params",
                expected = "JSON object",
                received = rawParams.toString(),
                rev = rev,
              )
            validateParamUpdates(def, paramObj, "${fieldPrefix}params", rev)?.let { return it }
            for ((k, v) in paramObj) {
              paramUpdates[k] = jsonPrimitiveToString(v)
            }
          }
          if (newLabel == null && newAnnotation == null && paramUpdates.isEmpty()) {
            return err(
              category = AiToolErrorCategory.MISSING_REQUIRED_PARAMETER,
              message = "Provide at least one of params, label, or annotation to update.",
              field = "${fieldPrefix}params",
              expected = "Non-empty params map, label, or annotation",
              received = "{}",
              rev = rev,
            )
          }
          if (newLabel != null) {
            usedLabels.remove(comp.label.lowercase(Locale.ROOT))
            usedLabels.add(newLabel.lowercase(Locale.ROOT))
          }
          val nextComp =
            comp.copy(
              label = newLabel ?: comp.label,
              annotation = newAnnotation ?: comp.annotation,
              params = comp.params + paramUpdates,
            )
          virtualComps[comp.id] = nextComp
          ops += AiValidatedBatchOp.UpdateComponentParams(comp.id, newLabel, newAnnotation, paramUpdates)
          val detail =
            buildList {
              paramUpdates.forEach { (k, v) -> add("$k=$v") }
              if (newLabel != null) add("label=$newLabel")
              if (newAnnotation != null) add("note updated")
            }.joinToString(", ")
          previews += AiPendingMutationItem("Update ${comp.label}", detail)
        }

        "move_or_rotate_component" -> {
          val targetRef = obj.reqString("componentId", "${fieldPrefix}componentId", rev)
            ?: return missingOrTypeErr(obj, "componentId", "${fieldPrefix}componentId", "string", rev)
          val (comp, compErr) = resolveRef(targetRef, "${fieldPrefix}componentId")
          if (compErr != null || comp == null) return compErr
          val nx = obj.optFloat("x", rev, "${fieldPrefix}x") { return it }
          val ny = obj.optFloat("y", rev, "${fieldPrefix}y") { return it }
          if (nx != null && nx !in -500f..500f) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Coordinate x=$nx is out of supported canvas bounds (-500..500).",
              field = "${fieldPrefix}x",
              expected = "-500..500",
              received = nx.toString(),
              rev = rev,
            )
          }
          if (ny != null && ny !in -500f..500f) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Coordinate y=$ny is out of supported canvas bounds (-500..500).",
              field = "${fieldPrefix}y",
              expected = "-500..500",
              received = ny.toString(),
              rev = rev,
            )
          }
          val rot = obj.optInt("rotationDeg", rev, "${fieldPrefix}rotationDeg") { return it }
          if (rot != null && rot !in setOf(0, 90, 180, 270)) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "rotationDeg must be 0, 90, 180, or 270.",
              field = "${fieldPrefix}rotationDeg",
              expected = "0 | 90 | 180 | 270",
              received = rot.toString(),
              rev = rev,
            )
          }
          val mir = obj.optBoolean("mirrored", rev, "${fieldPrefix}mirrored") { return it }
          if (nx == null && ny == null && rot == null && mir == null) {
            return err(
              category = AiToolErrorCategory.MISSING_REQUIRED_PARAMETER,
              message = "Specify at least one of x, y, rotationDeg, or mirrored.",
              field = "${fieldPrefix}x",
              rev = rev,
            )
          }
          virtualComps[comp.id] =
            comp.copy(
              x = nx ?: comp.x,
              y = ny ?: comp.y,
              rotationDeg = rot ?: comp.rotationDeg,
              mirrored = mir ?: comp.mirrored,
            )
          ops += AiValidatedBatchOp.MoveOrRotateComponent(comp.id, nx, ny, rot, mir)
          previews += AiPendingMutationItem("Reposition ${comp.label}", "pos=(${nx ?: comp.x}, ${ny ?: comp.y}), rot=${rot ?: comp.rotationDeg}°")
        }

        "remove_component" -> {
          val targetRef = obj.reqString("componentId", "${fieldPrefix}componentId", rev)
            ?: return missingOrTypeErr(obj, "componentId", "${fieldPrefix}componentId", "string", rev)
          val (comp, compErr) = resolveRef(targetRef, "${fieldPrefix}componentId")
          if (compErr != null || comp == null) return compErr
          val attachedWires = virtualWires.count { it.fromComponentId == comp.id || it.toComponentId == comp.id }
          virtualComps.remove(comp.id)
          usedLabels.remove(comp.label.lowercase(Locale.ROOT))
          virtualWires.removeAll { it.fromComponentId == comp.id || it.toComponentId == comp.id }
          ops += AiValidatedBatchOp.RemoveComponent(comp.id)
          previews += AiPendingMutationItem("Remove ${comp.label}", "Deletes component and $attachedWires attached wire(s)", isDestructive = true)
        }

        "connect_wire" -> {
          val fromRef =
            obj.reqString("fromComponentId", "${fieldPrefix}fromComponentId", rev)
              ?: obj.reqString("fromTempRef", "${fieldPrefix}fromTempRef", rev)
              ?: return missingOrTypeErr(obj, "fromComponentId", "${fieldPrefix}fromComponentId", "string", rev)
          val fromPinId = obj.reqString("fromPinId", "${fieldPrefix}fromPinId", rev)
            ?: return missingOrTypeErr(obj, "fromPinId", "${fieldPrefix}fromPinId", "string", rev)
          val toRef =
            obj.reqString("toComponentId", "${fieldPrefix}toComponentId", rev)
              ?: obj.reqString("toTempRef", "${fieldPrefix}toTempRef", rev)
              ?: return missingOrTypeErr(obj, "toComponentId", "${fieldPrefix}toComponentId", "string", rev)
          val toPinId = obj.reqString("toPinId", "${fieldPrefix}toPinId", rev)
            ?: return missingOrTypeErr(obj, "toPinId", "${fieldPrefix}toPinId", "string", rev)

          val (fromComp, fromErr) = resolveRef(fromRef, "${fieldPrefix}fromComponentId")
          if (fromErr != null || fromComp == null) return fromErr
          val (toComp, toErr) = resolveRef(toRef, "${fieldPrefix}toComponentId")
          if (toErr != null || toComp == null) return toErr

          val fromDef = ComponentCatalog.resolve(fromComp, virtualSubcircuits)
          if (fromDef == null || fromDef.pins.none { it.id == fromPinId }) {
            return err(
              category = AiToolErrorCategory.INVALID_PIN_ID,
              message = "Invalid pin '$fromPinId' on ${fromComp.label} (${fromComp.typeId}).",
              field = "${fieldPrefix}fromPinId",
              expected = "Valid pin id on ${fromComp.typeId}",
              received = fromPinId,
              rev = rev,
              options = fromDef?.pins?.map { "${it.id} (${it.name})" }.orEmpty(),
            )
          }
          val toDef = ComponentCatalog.resolve(toComp, virtualSubcircuits)
          if (toDef == null || toDef.pins.none { it.id == toPinId }) {
            return err(
              category = AiToolErrorCategory.INVALID_PIN_ID,
              message = "Invalid pin '$toPinId' on ${toComp.label} (${toComp.typeId}).",
              field = "${fieldPrefix}toPinId",
              expected = "Valid pin id on ${toComp.typeId}",
              received = toPinId,
              rev = rev,
              options = toDef?.pins?.map { "${it.id} (${it.name})" }.orEmpty(),
            )
          }
          if (fromComp.id == toComp.id && fromPinId == toPinId) {
            return err(
              category = AiToolErrorCategory.INVALID_CONNECTION,
              message = "Cannot wire a pin (${fromComp.label}.$fromPinId) directly to itself.",
              field = "${fieldPrefix}toPinId",
              rev = rev,
            )
          }
          val dup =
            virtualWires.any {
              (it.fromComponentId == fromComp.id && it.fromPinId == fromPinId && it.toComponentId == toComp.id && it.toPinId == toPinId) ||
                (it.fromComponentId == toComp.id && it.fromPinId == toPinId && it.toComponentId == fromComp.id && it.toPinId == fromPinId)
            }
          if (dup) {
            return err(
              category = AiToolErrorCategory.INVALID_CONNECTION,
              message = "A wire already exists between ${fromComp.label}.$fromPinId and ${toComp.label}.$toPinId.",
              field = "${fieldPrefix}fromPinId",
              rev = rev,
            )
          }
          val rawColor = obj.optStringChecked("colorTag", rev, "${fieldPrefix}colorTag") { return it }
          val colorTag = rawColor?.lowercase(Locale.ROOT)?.takeIf { it in validWireColors } ?: "auto"
          val newWire = Wire(UUID.randomUUID().toString(), fromComp.id, fromPinId, toComp.id, toPinId, colorTag = colorTag)
          virtualWires.add(newWire)
          ops += AiValidatedBatchOp.ConnectWire(fromComp.id, fromPinId, toComp.id, toPinId, colorTag)
          previews += AiPendingMutationItem("Wire ${fromComp.label}.$fromPinId → ${toComp.label}.$toPinId", "Color: $colorTag")
        }

        "remove_wire" -> {
          val wireId = obj.reqString("wireId", "${fieldPrefix}wireId", rev)
            ?: return missingOrTypeErr(obj, "wireId", "${fieldPrefix}wireId", "string", rev)
          val wire = virtualWires.firstOrNull { it.id == wireId }
            ?: return err(
              category = AiToolErrorCategory.WIRE_NOT_FOUND,
              message = "No wire found with id '$wireId'. Call list_nets_and_wires to inspect wire IDs.",
              field = "${fieldPrefix}wireId",
              expected = "Existing Wire.id",
              received = wireId,
              rev = rev,
              options = virtualWires.take(20).map { "${it.id} (${it.fromComponentId}.${it.fromPinId}->${it.toComponentId}.${it.toPinId})" },
            )
          virtualWires.remove(wire)
          ops += AiValidatedBatchOp.RemoveWire(wireId)
          val fromLbl = virtualComps[wire.fromComponentId]?.label ?: wire.fromComponentId
          val toLbl = virtualComps[wire.toComponentId]?.label ?: wire.toComponentId
          previews += AiPendingMutationItem("Remove wire $fromLbl.${wire.fromPinId} ↔ $toLbl.${wire.toPinId}", "Deletes connection", isDestructive = true)
        }

        "set_net_label" -> {
          val netId = obj.reqInt("netId", "${fieldPrefix}netId", rev)
            ?: return missingOrTypeErr(obj, "netId", "${fieldPrefix}netId", "integer", rev)
          val virtualConn =
            ConnectivityAnalyzer.analyze(
              components = virtualComps.values.toList(),
              wires = virtualWires,
              subcircuits = virtualSubcircuits,
            )
          val validNetIds = virtualConn.netByTerminal.values.toSet()
          if (netId < 0 || netId !in validNetIds) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Unknown netId $netId in current circuit.",
              field = "${fieldPrefix}netId",
              expected = "Existing non-negative netId",
              received = netId.toString(),
              rev = rev,
              options = validNetIds.sorted().take(20).map { it.toString() },
            )
          }
          val label = obj.optStringChecked("label", rev, "${fieldPrefix}label") { return it }.orEmpty().trim()
          ops += AiValidatedBatchOp.SetNetLabel(netId, label)
          previews += AiPendingMutationItem("Label Net $netId", if (label.isEmpty()) "Clear custom net label" else "Set name to '$label'")
        }

        "auto_arrange_circuit" -> {
          if (virtualComps.isEmpty()) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Cannot auto-arrange an empty circuit.",
              rev = rev,
            )
          }
          val virtualProj =
            project.copy(
              components = virtualComps.values.toList(),
              wires = virtualWires.toList(),
              subcircuitDefinitions = virtualSubcircuits.toList(),
            )
          val planPreview = AutoLayoutEngine.plan(virtualProj)
          ops += AiValidatedBatchOp.AutoArrangeCircuit
          previews +=
            AiPendingMutationItem(
              "Auto-arrange schematic",
              "Repositions ${planPreview.movedComponents} component(s); wire crossings ${planPreview.crossCountBefore} → ${planPreview.crossCountAfter}",
            )
        }

        "create_hierarchical_subcircuit" -> {
          val rawName = obj.reqString("name", "${fieldPrefix}name", rev)
            ?: return missingOrTypeErr(obj, "name", "${fieldPrefix}name", "string", rev)
          val prefix = (obj.optStringChecked("shortPrefix", rev, "${fieldPrefix}shortPrefix") { return it }?.trim()?.uppercase(Locale.ROOT)?.take(4)).orEmpty().ifBlank { "BLK" }
          val idsEl = obj["componentIds"]
            ?: return missingOrTypeErr(obj, "componentIds", "${fieldPrefix}componentIds", "array", rev)
          val idsArr = idsEl as? JsonArray
            ?: return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
              message = "componentIds must be a JSON array of component IDs.",
              field = "${fieldPrefix}componentIds",
              expected = "array of componentId strings",
              received = idsEl.toString(),
              rev = rev,
            )
          if (idsArr.isEmpty()) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "componentIds cannot be empty.",
              field = "${fieldPrefix}componentIds",
              expected = "at least 1 componentId",
              received = "[]",
              rev = rev,
            )
          }
          val resolvedIds = linkedSetOf<String>()
          for ((i, el) in idsArr.withIndex()) {
            val prim = el as? JsonPrimitive
            val rawRef = prim?.content?.trim().orEmpty()
            if (rawRef.isEmpty()) {
              return err(
                category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
                message = "componentIds[$i] must be a non-empty string.",
                field = "${fieldPrefix}componentIds[$i]",
                rev = rev,
              )
            }
            val (resolved, compErr) = resolveRef(rawRef, "${fieldPrefix}componentIds[$i]")
            if (compErr != null || resolved == null) return compErr
            resolvedIds.add(resolved.id)
          }
          val tempRef = obj.optStringChecked("tempRef", rev, "${fieldPrefix}tempRef") { return it }?.takeIf { it.isNotBlank() }
          if (tempRef != null && tempRefToId.containsKey(tempRef)) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Duplicate tempRef '$tempRef' inside operations batch.",
              field = "${fieldPrefix}tempRef",
              expected = "Unique tempRef string",
              received = tempRef,
              rev = rev,
            )
          }
          val subId = "sub_${UUID.randomUUID().toString().take(8)}"
          val instId = UUID.randomUUID().toString()
          if (tempRef != null) tempRefToId[tempRef] = instId
          val opObj = AiValidatedBatchOp.CreateHierarchicalSubcircuit(subId, instId, rawName.trim(), prefix, resolvedIds)
          val virtualStep =
            runCatching {
              applyCreateHierarchicalSubcircuit(
                op = opObj,
                comps = virtualComps.values.toList(),
                wires = virtualWires,
                subcircuits = virtualSubcircuits,
                tolerances = emptyMap(),
              )
            }.getOrElse { ex ->
              return err(
                category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
                message = ex.message ?: "Failed to build subcircuit preview.",
                field = "${fieldPrefix}componentIds",
                rev = rev,
              )
            }
          virtualComps.clear()
          virtualStep.components.forEach { virtualComps[it.id] = it }
          virtualWires.clear()
          virtualWires.addAll(virtualStep.wires)
          virtualSubcircuits.clear()
          virtualSubcircuits.addAll(virtualStep.subcircuits)
          usedLabels.clear()
          virtualStep.components.forEach { usedLabels.add(it.label.lowercase(Locale.ROOT)) }
          ops += opObj
          previews +=
            AiPendingMutationItem(
              "Create subcircuit '$rawName'",
              "Encapsulates ${resolvedIds.size} component(s) into reusable block $prefix",
              isDestructive = true,
            )
        }

        else -> {
          return err(
            category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
            message = "Unknown edit operation '$opName'.",
            field = "${fieldPrefix}op",
            expected = "add_component | update_component_params | move_or_rotate_component | remove_component | connect_wire | remove_wire | set_net_label",
            received = opName,
            rev = rev,
          )
        }
      }
      return null
    }

    if (toolName == "apply_circuit_edits") {
      val opsEl = args["operations"]
        ?: return err(
          category = AiToolErrorCategory.MISSING_REQUIRED_PARAMETER,
          message = "Missing required 'operations' array.",
          field = "operations",
          expected = "non-empty array of edit operations",
          rev = rev,
        )
      val arr = opsEl as? JsonArray
        ?: return err(
          category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
          message = "'operations' must be a JSON array.",
          field = "operations",
          expected = "array",
          received = opsEl.toString(),
          rev = rev,
        )
      if (arr.isEmpty()) {
        return err(
          category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
          message = "'operations' array cannot be empty.",
          field = "operations",
          expected = "at least 1 operation",
          received = "[]",
          rev = rev,
        )
      }
      if (arr.size > 40) {
        return err(
          category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
          message = "Batch exceeds maximum of 40 operations per call.",
          field = "operations",
          expected = "<= 40 operations",
          received = arr.size.toString(),
          rev = rev,
        )
      }
      arr.forEachIndexed { idx, elem ->
        val obj = elem as? JsonObject
          ?: return err(
            category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
            message = "operations[$idx] must be an object.",
            field = "operations[$idx]",
            expected = "object",
            rev = rev,
          )
        val opName = obj.reqString("op", "operations[$idx].op", rev)
          ?: return missingOrTypeErr(obj, "op", "operations[$idx].op", "string", rev)
        buildStageOp(opName, obj, idx)?.let { return it }
      }
    } else {
      buildStageOp(toolName, args, null)?.let { return it }
    }

    val summary =
      if (previews.size == 1) previews.first().actionTitle
      else "${previews.size} circuit changes (${previews.joinToString(", ") { it.actionTitle }.take(120)})"

    return AiToolPrecheckResult.ReadyMutation(
      AiValidatedMutationPlan(
        toolName = toolName,
        expectedRevision = rev,
        operations = ops,
        approvalItems = previews,
        summary = summary,
        hasDestructiveOps = previews.any { it.isDestructive },
      )
    )
  }

  suspend fun executeMutationPlan(
    gateway: CircuitWorkbenchGateway,
    plan: AiValidatedMutationPlan,
  ): AiToolExecutionOutcome {
    val result =
      gateway.applyMutation(plan.expectedRevision) { current ->
        runCatching { applyOpsToProject(current, plan.operations) }
      }
    return when (result) {
      is AiBatchApplyResult.StaleRevision -> {
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.STALE_CIRCUIT_STATE,
              message = "Circuit changed concurrently (expected revision ${result.expectedRevision}, actual revision ${result.actualRevision}). Re-inspect the circuit before retrying edits.",
              circuitRevision = result.actualRevision,
              retryable = true,
            ),
          activitySummary = "Circuit changed externally — refresh needed",
          activityDetail = "Revision ${result.expectedRevision} -> ${result.actualRevision}",
        )
      }
      is AiBatchApplyResult.ValidationFailure -> {
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = result.errorJson,
              circuitRevision = gateway.snapshot().circuitRevision,
              retryable = true,
            ),
          activitySummary = "Circuit edit failed validation",
          activityDetail = result.errorJson,
        )
      }
      is AiBatchApplyResult.Success -> {
        val conn = ConnectivityAnalyzer.analyze(result.updatedProject.components, result.updatedProject.wires, subcircuits = result.updatedProject.subcircuitDefinitions)
        val refs =
          (result.createdComponentIds + result.touchedComponentIds).distinct().mapNotNull { id ->
            result.updatedProject.components.firstOrNull { it.id == id }?.let { AiComponentRef(it.id, it.label, it.typeId) }
          }
        val json =
          buildJsonObject {
            put("success", true)
            put("circuitRevision", result.newRevision)
            put("summary", plan.summary)
            put("componentCount", result.updatedProject.components.size)
            put("wireCount", result.updatedProject.wires.size)
            put("netCount", conn.netCount)
            put("groundConnected", conn.groundNetId != null)
            put(
              "createdComponents",
              JsonArray(
                result.createdComponentIds.mapNotNull { cid ->
                  result.updatedProject.components.firstOrNull { it.id == cid }?.let { c ->
                    buildJsonObject {
                      put("id", c.id)
                      put("label", c.label)
                      put("typeId", c.typeId)
                    }
                  }
                }
              ),
            )
            put(
              "connectivityWarnings",
              JsonArray(
                conn.warnings.map { w ->
                  buildJsonObject {
                    put("severity", w.severity.name)
                    put("title", w.title)
                    put("message", w.message)
                  }
                }
              ),
            )
          }.toString()
        AiToolExecutionOutcome(
          isError = false,
          resultJson = json,
          activitySummary = plan.summary,
          activityDetail = "Applied (rev ${result.newRevision})",
          referencedComponents = refs,
          updatedRevision = result.newRevision,
        )
      }
    }
  }

  private fun applyOpsToProject(
    project: CircuitProject,
    ops: List<AiValidatedBatchOp>,
  ): CircuitMutationResult {
    val comps = project.components.toMutableList()
    val wires = project.wires.toMutableList()
    val netLabels = project.netLabels.toMutableMap()
    val subcircuits = project.subcircuitDefinitions.toMutableList()
    var tolerances = project.tolerances
    val createdIds = mutableListOf<String>()
    val touchedIds = mutableListOf<String>()

    for (op in ops) {
      when (op) {
        is AiValidatedBatchOp.AddComponent -> {
          comps.add(
            PlacedComponent(
              id = op.assignedId,
              typeId = op.typeId,
              label = op.label,
              x = op.x,
              y = op.y,
              rotationDeg = op.rotationDeg,
              params = op.params,
              annotation = op.annotation,
            )
          )
          createdIds.add(op.assignedId)
        }
        is AiValidatedBatchOp.UpdateComponentParams -> {
          val idx = comps.indexOfFirst { it.id == op.targetRef }
          require(idx >= 0) { "Component ${op.targetRef} no longer exists." }
          val cur = comps[idx]
          comps[idx] =
            cur.copy(
              label = op.newLabel ?: cur.label,
              annotation = op.newAnnotation ?: cur.annotation,
              params = cur.params + op.updatedParams,
            )
          touchedIds.add(cur.id)
        }
        is AiValidatedBatchOp.MoveOrRotateComponent -> {
          val idx = comps.indexOfFirst { it.id == op.targetRef }
          require(idx >= 0) { "Component ${op.targetRef} no longer exists." }
          val cur = comps[idx]
          comps[idx] =
            cur.copy(
              x = op.x ?: cur.x,
              y = op.y ?: cur.y,
              rotationDeg = op.rotationDeg ?: cur.rotationDeg,
              mirrored = op.mirrored ?: cur.mirrored,
            )
          touchedIds.add(cur.id)
        }
        is AiValidatedBatchOp.RemoveComponent -> {
          val removed = comps.removeAll { it.id == op.targetRef }
          require(removed) { "Component ${op.targetRef} no longer exists." }
          wires.removeAll { it.fromComponentId == op.targetRef || it.toComponentId == op.targetRef }
        }
        is AiValidatedBatchOp.ConnectWire -> {
          require(comps.any { it.id == op.fromRef } && comps.any { it.id == op.toRef }) {
            "Wire endpoint component no longer exists."
          }
          val dup =
            wires.any {
              (it.fromComponentId == op.fromRef && it.fromPinId == op.fromPinId && it.toComponentId == op.toRef && it.toPinId == op.toPinId) ||
                (it.fromComponentId == op.toRef && it.fromPinId == op.toPinId && it.toComponentId == op.fromRef && it.toPinId == op.fromPinId)
            }
          if (!dup) {
            wires.add(
              Wire(
                id = UUID.randomUUID().toString(),
                fromComponentId = op.fromRef,
                fromPinId = op.fromPinId,
                toComponentId = op.toRef,
                toPinId = op.toPinId,
                colorTag = op.colorTag,
              )
            )
          }
          touchedIds.add(op.fromRef)
          touchedIds.add(op.toRef)
        }
        is AiValidatedBatchOp.RemoveWire -> {
          val removed = wires.removeAll { it.id == op.wireId }
          require(removed) { "Wire ${op.wireId} no longer exists." }
        }
        is AiValidatedBatchOp.SetNetLabel -> {
          if (op.label.isBlank()) netLabels.remove(op.netId.toString())
          else netLabels[op.netId.toString()] = op.label
        }
        AiValidatedBatchOp.AutoArrangeCircuit -> {
          val snapshotProj = project.copy(components = comps.toList(), wires = wires.toList(), subcircuitDefinitions = subcircuits.toList())
          val plan = AutoLayoutEngine.plan(snapshotProj)
          comps.clear()
          comps.addAll(plan.updatedProject.components)
          wires.clear()
          wires.addAll(plan.updatedProject.wires)
          touchedIds.addAll(comps.map { it.id })
        }
        is AiValidatedBatchOp.CreateHierarchicalSubcircuit -> {
          val built =
            applyCreateHierarchicalSubcircuit(
              op = op,
              comps = comps,
              wires = wires,
              subcircuits = subcircuits,
              tolerances = tolerances,
            )
          comps.clear()
          comps.addAll(built.components)
          wires.clear()
          wires.addAll(built.wires)
          subcircuits.clear()
          subcircuits.addAll(built.subcircuits)
          tolerances = built.remainingTolerances
          createdIds.add(op.instanceId)
        }
      }
    }

    val updated =
      project.copy(
        components = comps,
        wires = wires,
        netLabels = netLabels,
        tolerances = tolerances,
        subcircuitDefinitions = subcircuits,
      )
    return CircuitMutationResult(
      updatedProject = updated,
      createdComponentIds = createdIds.distinct(),
      touchedComponentIds = touchedIds.distinct(),
    )
  }

  private data class HierarchicalBuildResult(
    val components: List<PlacedComponent>,
    val wires: List<Wire>,
    val subcircuits: List<HierarchicalSubcircuitDef>,
    val remainingTolerances: Map<String, com.example.model.ComponentToleranceSpec>,
  )

  private fun applyCreateHierarchicalSubcircuit(
    op: AiValidatedBatchOp.CreateHierarchicalSubcircuit,
    comps: List<PlacedComponent>,
    wires: List<Wire>,
    subcircuits: List<HierarchicalSubcircuitDef>,
    tolerances: Map<String, com.example.model.ComponentToleranceSpec>,
  ): HierarchicalBuildResult {
    val selSet = op.componentIds.filter { cid -> comps.any { it.id == cid } }.toSet()
    require(selSet.isNotEmpty()) { "Selected components for subcircuit no longer exist." }
    val internalComps = comps.filter { it.id in selSet }
    val internalWires = wires.filter { it.fromComponentId in selSet && it.toComponentId in selSet }
    val internalTols = tolerances.filterKeys { it in selSet }
    val cx = internalComps.map { it.x }.average().toFloat()
    val cy = internalComps.map { it.y }.average().toFloat()
    val recenteredComps = internalComps.map { c -> c.copy(x = c.x - cx, y = c.y - cy) }
    val recenteredWires =
      internalWires.map { w ->
        w.copy(waypoints = w.waypoints.map { wp -> wp.copy(x = wp.x - cx, y = wp.y - cy) })
      }

    val boundaryTerminals =
      wires.flatMap { w ->
        listOfNotNull(
          if (w.fromComponentId in selSet && w.toComponentId !in selSet) w.fromComponentId to w.fromPinId else null,
          if (w.toComponentId in selSet && w.fromComponentId !in selSet) w.toComponentId to w.toPinId else null,
        )
      }.distinct()
    val resolvedTerminals =
      if (boundaryTerminals.isNotEmpty()) {
        boundaryTerminals
      } else {
        internalComps.flatMap { c ->
          ComponentCatalog.resolve(c, subcircuits)?.pins.orEmpty().map { c.id to it.id }
        }.take(4)
      }
    val resolvedPins =
      resolvedTerminals.mapIndexed { idx, (cid, pid) ->
        val compObj = comps.firstOrNull { it.id == cid }
        val compLabel = compObj?.label ?: cid.take(4)
        val compX = compObj?.x ?: cx
        SubcircuitPinMapping(
          pinId = "p${idx + 1}",
          pinName = "$compLabel.$pid".take(10),
          internalComponentId = cid,
          internalPinId = pid,
          side = if (compX <= cx) SubcircuitPortSide.LEFT else SubcircuitPortSide.RIGHT,
        )
      }
    val def =
      HierarchicalSubcircuitDef(
        id = op.subcircuitId,
        name = op.name,
        shortPrefix = op.shortPrefix,
        description = "Reusable hierarchical module (${recenteredComps.size} parts, ${resolvedPins.size} pins)",
        pins = resolvedPins,
        internalComponents = recenteredComps,
        internalWires = recenteredWires,
        internalTolerances = internalTols,
      )
    val existingLabels = comps.map { it.label.lowercase(Locale.ROOT) }.toSet()
    var n = 1
    while ("${op.shortPrefix}$n".lowercase(Locale.ROOT) in existingLabels) n++
    val instanceComp =
      PlacedComponent(
        id = op.instanceId,
        typeId = HierarchicalSubcircuitDef.TYPE_ID,
        label = "${op.shortPrefix}$n",
        x = GeometryHelper.snap(cx, true, 1f),
        y = GeometryHelper.snap(cy, true, 1f),
        customComponentId = op.subcircuitId,
        annotation = op.name,
        params = mapOf("subcircuitId" to op.subcircuitId),
      )
    val pinLookup = resolvedPins.associateBy { it.internalComponentId to it.internalPinId }
    val outsideWires =
      wires.mapNotNull { w ->
        val fIn = w.fromComponentId in selSet
        val tIn = w.toComponentId in selSet
        when {
          fIn && tIn -> null
          !fIn && !tIn -> w
          fIn && !tIn -> {
            val mapped = pinLookup[w.fromComponentId to w.fromPinId] ?: return@mapNotNull null
            w.copy(fromComponentId = op.instanceId, fromPinId = mapped.pinId, waypoints = emptyList())
          }
          else -> {
            val mapped = pinLookup[w.toComponentId to w.toPinId] ?: return@mapNotNull null
            w.copy(toComponentId = op.instanceId, toPinId = mapped.pinId, waypoints = emptyList())
          }
        }
      }
    return HierarchicalBuildResult(
      components = comps.filterNot { it.id in selSet } + instanceComp,
      wires = outsideWires,
      subcircuits = subcircuits + def,
      remainingTolerances = tolerances.filterKeys { it !in selSet },
    )
  }

  fun previewProjectWithPlan(
    project: CircuitProject,
    plan: AiValidatedMutationPlan,
  ): CircuitProject? =
    runCatching { applyOpsToProject(project, plan.operations).updatedProject }.getOrNull()

  private fun validateParamUpdates(
    def: ComponentDefinition,
    paramObj: JsonObject,
    fieldPath: String,
    rev: Long,
  ): AiToolPrecheckResult.ValidationError? {
    val validKeys = def.params.map { "${it.key} (${it.type.name}${if (it.unit.isNotBlank()) ", ${it.unit}" else ""})" }
    for ((key, elem) in paramObj) {
      val paramDef = def.params.firstOrNull { it.key == key }
        ?: return err(
          category = AiToolErrorCategory.UNSUPPORTED_PROPERTY,
          message = "Parameter '$key' is not valid on component type '${def.typeId}'.",
          field = "$fieldPath.$key",
          expected = "One of supported parameter keys",
          received = key,
          rev = rev,
          options = validKeys,
        )
      if (elem !is JsonPrimitive) {
        return err(
          category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
          message = "Parameter '$key' must be a scalar value.",
          field = "$fieldPath.$key",
          expected = paramDef.type.name,
          received = elem.toString(),
          rev = rev,
        )
      }
      val strVal = elem.content
      when (paramDef.type) {
        ParamType.DOUBLE -> {
          val parsed = UnitFormatter.parseSI(strVal)
          if (parsed == null || parsed.isNaN() || parsed.isInfinite()) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Parameter '$key' must be a valid number (supports SI suffixes p, n, u, m, k, M).",
              field = "$fieldPath.$key",
              expected = "Numeric value${if (paramDef.unit.isNotBlank()) " in ${paramDef.unit}" else ""}",
              received = strVal,
              rev = rev,
            )
          }
          if (paramDef.min != null && parsed < paramDef.min) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Parameter '$key' ($strVal -> $parsed) is below minimum ${paramDef.min}.",
              field = "$fieldPath.$key",
              expected = ">= ${paramDef.min}",
              received = strVal,
              rev = rev,
            )
          }
          if (paramDef.max != null && parsed > paramDef.max) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Parameter '$key' ($strVal -> $parsed) exceeds maximum ${paramDef.max}.",
              field = "$fieldPath.$key",
              expected = "<= ${paramDef.max}",
              received = strVal,
              rev = rev,
            )
          }
        }
        ParamType.INT -> {
          val parsed = strVal.trim().toIntOrNull()
            ?: return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Parameter '$key' must be an integer.",
              field = "$fieldPath.$key",
              expected = "integer",
              received = strVal,
              rev = rev,
            )
          if (paramDef.min != null && parsed < paramDef.min) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Parameter '$key' must be >= ${paramDef.min.toInt()}.",
              field = "$fieldPath.$key",
              expected = ">= ${paramDef.min.toInt()}",
              received = strVal,
              rev = rev,
            )
          }
          if (paramDef.max != null && parsed > paramDef.max) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Parameter '$key' must be <= ${paramDef.max.toInt()}.",
              field = "$fieldPath.$key",
              expected = "<= ${paramDef.max.toInt()}",
              received = strVal,
              rev = rev,
            )
          }
        }
        ParamType.BOOLEAN -> {
          val low = strVal.trim().lowercase(Locale.ROOT)
          if (low != "true" && low != "false") {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Parameter '$key' must be 'true' or 'false'.",
              field = "$fieldPath.$key",
              expected = "true | false",
              received = strVal,
              rev = rev,
            )
          }
        }
        ParamType.CHOICE -> {
          if (paramDef.choices.isNotEmpty() && strVal !in paramDef.choices) {
            return err(
              category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
              message = "Invalid choice '$strVal' for '$key'.",
              field = "$fieldPath.$key",
              expected = "One of choices",
              received = strVal,
              rev = rev,
              options = paramDef.choices,
            )
          }
        }
      }
    }
    return null
  }

  private fun jsonPrimitiveToString(el: JsonElement): String =
    when (el) {
      is JsonPrimitive -> el.content
      else -> el.toString()
    }

  private fun err(
    category: AiToolErrorCategory,
    message: String,
    field: String? = null,
    expected: String? = null,
    received: String? = null,
    rev: Long? = null,
    options: List<String> = emptyList(),
  ): AiToolPrecheckResult.ValidationError =
    AiToolPrecheckResult.ValidationError(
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
        activitySummary = "Validation error: ${field ?: category.name}",
        activityDetail = message,
      )
    )
}

internal fun JsonObject.reqString(key: String, field: String, rev: Long): String? {
  val el = this[key] as? JsonPrimitive ?: return null
  if (!el.isString || el is JsonNull) return null
  val content = el.content.trim()
  return content.takeIf { it.isNotEmpty() }
}

internal fun JsonObject.reqInt(key: String, field: String, rev: Long): Int? {
  val el = this[key] as? JsonPrimitive ?: return null
  if (el is JsonNull) return null
  return el.intOrNull ?: el.content.trim().toIntOrNull()
}

internal fun JsonObject.optString(key: String): String? {
  val el = this[key] as? JsonPrimitive ?: return null
  if (!el.isString || el is JsonNull) return null
  return el.content
}

internal inline fun JsonObject.optStringChecked(
  key: String,
  rev: Long,
  field: String,
  onError: (AiToolPrecheckResult.ValidationError) -> Nothing,
): String? {
  val el = this[key] ?: return null
  if (el is JsonNull) return null
  val prim = el as? JsonPrimitive
  if (prim == null || !prim.isString) {
    onError(
      AiToolPrecheckResult.ValidationError(
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
              message = "Field '$field' must be a string.",
              field = field,
              expected = "string",
              received = el.toString(),
              circuitRevision = rev,
            ),
          activitySummary = "Invalid string for $field",
        )
      )
    )
  }
  return prim.content
}

internal inline fun JsonObject.optFloat(
  key: String,
  rev: Long,
  field: String,
  onError: (AiToolPrecheckResult.ValidationError) -> Nothing,
): Float? {
  val el = this[key] ?: return null
  val prim = el as? JsonPrimitive
  val v = prim?.doubleOrNull ?: prim?.content?.toDoubleOrNull()
  if (v == null || v.isNaN() || v.isInfinite()) {
    onError(
      AiToolPrecheckResult.ValidationError(
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
              message = "Field '$field' must be a finite number.",
              field = field,
              expected = "number",
              received = el.toString(),
              circuitRevision = rev,
            ),
          activitySummary = "Invalid number for $field",
        )
      )
    )
  }
  return v.toFloat()
}

internal inline fun JsonObject.optInt(
  key: String,
  rev: Long,
  field: String,
  onError: (AiToolPrecheckResult.ValidationError) -> Nothing,
): Int? {
  val el = this[key] ?: return null
  val prim = el as? JsonPrimitive
  val v = prim?.intOrNull ?: prim?.content?.trim()?.toIntOrNull()
  if (v == null) {
    onError(
      AiToolPrecheckResult.ValidationError(
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
              message = "Field '$field' must be an integer.",
              field = field,
              expected = "integer",
              received = el.toString(),
              circuitRevision = rev,
            ),
          activitySummary = "Invalid integer for $field",
        )
      )
    )
  }
  return v
}

internal inline fun JsonObject.optBoolean(
  key: String,
  rev: Long,
  field: String,
  onError: (AiToolPrecheckResult.ValidationError) -> Nothing,
): Boolean? {
  val el = this[key] ?: return null
  val prim = el as? JsonPrimitive
  val v = prim?.booleanOrNull ?: prim?.content?.lowercase(Locale.ROOT)?.let {
    when (it) {
      "true" -> true
      "false" -> false
      else -> null
    }
  }
  if (v == null) {
    onError(
      AiToolPrecheckResult.ValidationError(
        AiToolExecutionOutcome(
          isError = true,
          resultJson =
            AiToolErrorBuilder.build(
              category = AiToolErrorCategory.INVALID_PARAMETER_TYPE,
              message = "Field '$field' must be a boolean.",
              field = field,
              expected = "boolean",
              received = el.toString(),
              circuitRevision = rev,
            ),
          activitySummary = "Invalid boolean for $field",
        )
      )
    )
  }
  return v
}

internal fun missingOrTypeErr(
  obj: JsonObject,
  key: String,
  field: String,
  expectedType: String,
  rev: Long,
): AiToolPrecheckResult.ValidationError {
  val present = obj.containsKey(key)
  val cat = if (present) AiToolErrorCategory.INVALID_PARAMETER_TYPE else AiToolErrorCategory.MISSING_REQUIRED_PARAMETER
  return AiToolPrecheckResult.ValidationError(
    AiToolExecutionOutcome(
      isError = true,
      resultJson =
        AiToolErrorBuilder.build(
          category = cat,
          message = if (present) "Parameter '$field' has invalid type or empty value." else "Missing required parameter '$field'.",
          field = field,
          expected = expectedType,
          received = obj[key]?.toString() ?: "<missing>",
          circuitRevision = rev,
        ),
      activitySummary = if (present) "Invalid parameter: $field" else "Missing parameter: $field",
    )
  )
}
