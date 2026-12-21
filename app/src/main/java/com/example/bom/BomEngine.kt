package com.example.bom

import com.example.catalog.ComponentCatalog
import com.example.catalog.ComponentRatingsCatalog
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.simulation.SubcircuitExpander
import com.example.toolkit.ESeries
import com.example.toolkit.ElectronicsToolkitEngine
import kotlin.math.abs

data class StandardValueSuggestion(
  val series: ESeries,
  val valueOhms: Double,
  val formatted: String,
  val deltaPercent: Double,
)

data class BomEntry(
  val entryKey: String,
  val typeId: String,
  val componentName: String,
  val valueDisplay: String,
  val rawNumericValue: Double?,
  val primaryParamKey: String?,
  val references: List<String>,
  val componentIds: List<String>,
  val quantity: Int,
  val ratingSummary: String,
  val toleranceSummary: String,
  val defaultPackageHint: String?, // Null when no reliable package info exists — never invented!
  val specialNotes: String,
  val isStandardE12: Boolean?,
  val isStandardE24: Boolean?,
  val eSeriesSuggestions: List<StandardValueSuggestion>,
)

data class BomChecklistState(
  val obtained: Boolean = false,
  val obtainedQty: Int = 0,
  val packageOverride: String = "",
  val notes: String = "",
)

enum class BomExportFormat {
  CSV,
  MARKDOWN,
}

/**
 * Generates an accurate, electrically-grouped Bill of Materials from any VoltLab circuit
 * (including expanded hierarchical subcircuits). Equivalent parts are grouped ONLY when
 * type, primary value, rating-relevant params, and tolerance match.
 */
object BomEngine {
  private val nonPurchasableTypes =
    setOf(
      "ground",
      "junction",
      "test_point",
      "voltmeter",
      "ammeter",
      "wattmeter",
      "ohmmeter",
      "oscilloscope_probe",
      "logic_probe",
      "net_label",
    )

  fun generate(project: CircuitProject): List<BomEntry> {
    val expanded = SubcircuitExpander.expand(project)
    val flat = expanded.flatProject
    val groups = linkedMapOf<String, MutableList<PlacedComponent>>()

    for (comp in flat.components) {
      if (comp.typeId in nonPurchasableTypes) continue
      val def = ComponentCatalog.find(comp.typeId) ?: continue
      val relevantParams =
        def.params
          .filter { it.key != "blown" && it.key != "closed" && it.key != "position" && it.key != "wiperPos" && it.key !in setOf("sw1", "sw2", "sw3", "sw4") }
          .sortedBy { it.key }
          .joinToString(";") { p ->
            val raw = comp.params[p.key] ?: p.defaultValue
            val num = UnitFormatter.parseSI(raw)
            val norm = if (num != null && num.isFinite()) String.format(java.util.Locale.US, "%.6g", num) else raw.trim()
            "${p.key}=$norm"
          }
      val topId = expanded.virtualToTopParentId[comp.id] ?: comp.id
      val tol = project.tolerances[topId] ?: project.tolerances[comp.id]
      val tolKey = tol?.let { "${it.percentTolerance}" } ?: "default"
      val key = "${comp.typeId}|$relevantParams|tol=$tolKey"
      groups.getOrPut(key) { mutableListOf() }.add(comp)
    }

    return groups.entries
      .map { (key, comps) ->
        val sample = comps.first()
        val def = ComponentCatalog.find(sample.typeId)
        val firstParam = def?.params?.firstOrNull()
        val rawStr = firstParam?.let { sample.params[it.key] ?: it.defaultValue }
        val rawNum = rawStr?.let { UnitFormatter.parseSI(it) }?.takeIf { it.isFinite() }
        val valueDisplay =
          if (firstParam != null && rawNum != null && firstParam.unit.isNotBlank()) {
            UnitFormatter.formatSI(rawNum, firstParam.unit, 3)
          } else if (firstParam != null && !rawStr.isNullOrBlank()) {
            "$rawStr ${firstParam.unit}".trim()
          } else {
            def?.name ?: sample.typeId
          }

        val rating = ComponentRatingsCatalog.ratingFor(sample)
        val ratingSummary =
          buildList {
            rating?.maxPowerWatts?.let { add(UnitFormatter.formatSI(it, "W", 2)) }
            rating?.maxVoltageVolts?.let { add(UnitFormatter.formatSI(it, "V", 1)) }
            (rating?.maxCurrentAmps ?: rating?.maxForwardCurrentAmps)?.let { add(UnitFormatter.formatSI(it, "A", 2)) }
          }.joinToString(" / ")

        val tolSpec = comps.firstNotNullOfOrNull { c ->
          val topId = expanded.virtualToTopParentId[c.id] ?: c.id
          project.tolerances[topId] ?: project.tolerances[c.id]
        }
        val tolSummary = tolSpec?.let { "±${UnitFormatter.formatNumber(it.percentTolerance, 1)}%" } ?: ""

        // Only provide package info when catalog/rating explicitly identifies a standard physical package.
        val packageHint = inferReliablePackageHint(sample)

        val specialNotes =
          buildList {
            if (rating?.isPolarized == true) add("Polarized — observe orientation")
            if (sample.typeId == "fuse") add("Sacrificial — pick holder + spare")
            if (sample.typeId == "polyfuse") add("Self-resetting polymeric PTC fuse")
            if (sample.typeId == "circuit_breaker") add("Resettable protection device")
            if (sample.typeId == "tvs_diode") add("Transient surge clamp diode")
            if (sample.typeId == "crystal") add("Match PCB load capacitors (CL)")
            if (sample.typeId == "capacitor_electrolytic") add("Verify voltage derating >= 1.5x")
            if (comps.any { it.params["blown"].equals("true", true) }) add("Currently tripped/blown in schematic")
          }.joinToString("; ")

        var isE12: Boolean? = null
        var isE24: Boolean? = null
        val suggestions = mutableListOf<StandardValueSuggestion>()
        if (sample.typeId == "resistor" && rawNum != null && rawNum > 0.0) {
          val e12 = ElectronicsToolkitEngine.nearestStandardValue(rawNum, ESeries.E12)
          val e24 = ElectronicsToolkitEngine.nearestStandardValue(rawNum, ESeries.E24)
          val e12Delta = ((e12.nearestValue - rawNum) / rawNum) * 100.0
          val e24Delta = ((e24.nearestValue - rawNum) / rawNum) * 100.0
          isE12 = abs(e12Delta) < 0.5
          isE24 = abs(e24Delta) < 0.5
          suggestions +=
            StandardValueSuggestion(
              series = ESeries.E12,
              valueOhms = e12.nearestValue,
              formatted = UnitFormatter.formatSI(e12.nearestValue, "Ω", 2),
              deltaPercent = e12Delta,
            )
          if (abs(e24.nearestValue - e12.nearestValue) / e12.nearestValue.coerceAtLeast(1.0) > 0.005) {
            suggestions +=
              StandardValueSuggestion(
                series = ESeries.E24,
                valueOhms = e24.nearestValue,
                formatted = UnitFormatter.formatSI(e24.nearestValue, "Ω", 2),
                deltaPercent = e24Delta,
              )
          }
        }

        val topIds = comps.map { expanded.virtualToTopParentId[it.id] ?: it.id }.distinct()
        BomEntry(
          entryKey = key,
          typeId = sample.typeId,
          componentName = def?.name ?: sample.typeId,
          valueDisplay = valueDisplay,
          rawNumericValue = rawNum,
          primaryParamKey = firstParam?.key,
          references = comps.map { it.label }.sorted(),
          componentIds = topIds,
          quantity = comps.size,
          ratingSummary = ratingSummary,
          toleranceSummary = tolSummary,
          defaultPackageHint = packageHint,
          specialNotes = specialNotes,
          isStandardE12 = isE12,
          isStandardE24 = isE24,
          eSeriesSuggestions = suggestions,
        )
      }
      .sortedWith(compareBy({ it.componentName }, { it.references.firstOrNull().orEmpty() }))
  }

  private fun inferReliablePackageHint(comp: PlacedComponent): String? =
    when (comp.typeId) {
      "npn_bjt", "pnp_bjt", "pjfet", "jfet_n" -> "TO-92 (nominal)"
      "tl431" -> "TO-92 / SOT-23 (verify REF/A/K)"
      "nmos", "pmos", "vreg_7805", "vreg_7905", "vreg_lm317" -> "TO-220 (confirm heatsink)"
      "darlington_npn" -> "TO-220 (TIP120 class)"
      "opamp", "comparator", "timer_555", "ina_amp" -> "DIP-8 / SOIC-8 (confirm)"
      "schmitt_inverter" -> "DIP-14 / SOIC-14 (74HC14)"
      "dip_switch_4" -> "DIP-8 (2.54mm pitch)"
      "crystal" -> "HC-49S / SMD 3225"
      "rectifier_diode" -> "DO-41 (1N4007 class)"
      "diode" -> "DO-35 (1N4148 class)"
      "schottky_diode" -> "DO-41 (1N5819 class)"
      "tvs_diode" -> "DO-201 / SMB"
      else -> null // Do not invent packages for generic resistors, caps, sensors, connectors, etc.
    }

  fun export(
    project: CircuitProject,
    entries: List<BomEntry>,
    checklist: Map<String, BomChecklistState>,
    format: BomExportFormat,
  ): String =
    when (format) {
      BomExportFormat.CSV ->
        buildString {
          appendLine("Status,Qty,ObtainedQty,References,Type,Value,Ratings,Tolerance,Package_Footprint,E_Series,Notes")
          entries.forEach { e ->
            val st = checklist[e.entryKey] ?: BomChecklistState()
            val pkg = st.packageOverride.ifBlank { e.defaultPackageHint ?: "Unconfirmed" }
            val es =
              when {
                e.isStandardE12 == true -> "E12"
                e.isStandardE24 == true -> "E24"
                e.eSeriesSuggestions.isNotEmpty() -> "Non-standard (nearest E24: ${e.eSeriesSuggestions.last().formatted})"
                else -> ""
              }
            val notes = listOf(e.specialNotes, st.notes).filter { it.isNotBlank() }.joinToString(" | ")
            appendLine(
              listOf(
                if (st.obtained) "Obtained" else "Needed",
                e.quantity.toString(),
                st.obtainedQty.toString(),
                e.references.joinToString(" "),
                e.componentName,
                e.valueDisplay,
                e.ratingSummary,
                e.toleranceSummary,
                pkg,
                es,
                notes,
              ).joinToString(",") { csvEscape(it) },
            )
          }
        }

      BomExportFormat.MARKDOWN ->
        buildString {
          val doneCount = entries.count { checklist[it.entryKey]?.obtained == true }
          appendLine("# ${project.name} — Bill of Materials")
          appendLine()
          appendLine("- **Line items:** ${entries.size} (${entries.sumOf { it.quantity }} total parts)")
          appendLine("- **Checklist progress:** $doneCount / ${entries.size} obtained")
          appendLine()
          appendLine("| ✓ | Qty | RefDes | Part | Value | Ratings | Package | Notes |")
          appendLine("|---|---|---|---|---|---|---|---|")
          entries.forEach { e ->
            val st = checklist[e.entryKey] ?: BomChecklistState()
            val mark = if (st.obtained) "[x]" else "[ ]"
            val pkg = st.packageOverride.ifBlank { e.defaultPackageHint ?: "Unconfirmed" }
            val notes = listOf(e.specialNotes, st.notes).filter { it.isNotBlank() }.joinToString("; ")
            appendLine(
              "| $mark | ${e.quantity} | ${e.references.joinToString(", ")} | ${escMd(e.componentName)} | ${escMd(e.valueDisplay)} | ${escMd(e.ratingSummary)} | ${escMd(pkg)} | ${escMd(notes)} |",
            )
          }
        }
    }

  private fun escMd(s: String): String = s.replace("|", "\\|").replace("\n", " ")

  private fun csvEscape(s: String): String {
    val clean = if (s.isNotEmpty() && s[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) "'$s" else s
    return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
      "\"${clean.replace("\"", "\"\"")}\""
    } else {
      clean
    }
  }
}
