package com.example.multisim

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.SubcircuitExpander

enum class PartsNetTableFormat {
  MARKDOWN,
  CSV,
  PLAIN_TEXT,
}

/**
 * Generates structured Bill of Materials + Pin-to-Net connectivity tables from any VoltLab circuit
 * so students can reliably reconstruct a VoltLab schematic manually inside NI Multisim 14 (without
 * falsely claiming a `.cir` netlist creates a native editable Multisim schematic).
 */
object PartsNetTableExporter {
  fun export(
    project: CircuitProject,
    format: PartsNetTableFormat = PartsNetTableFormat.MARKDOWN,
  ): String {
    val expanded = SubcircuitExpander.expand(project)
    val flat = expanded.flatProject
    val conn = ConnectivityAnalyzer.analyze(flat.components, flat.wires)

    fun netName(compId: String, pinId: String): String {
      val n = conn.netByTerminal[compId to pinId] ?: return "NC"
      return if (n == 0) "0 (GND)" else "N${n.toString().padStart(3, '0')}"
    }

    fun primarySpec(c: PlacedComponent): String {
      val def = ComponentCatalog.find(c.typeId) ?: return c.typeId
      val p = def.params.firstOrNull() ?: return def.name
      val raw = c.params[p.key] ?: p.defaultValue
      val num = UnitFormatter.parseSI(raw)
      return if (num != null && num.isFinite() && p.unit.isNotBlank()) {
        UnitFormatter.formatSI(num, p.unit, 3)
      } else {
        "$raw ${p.unit}".trim()
      }
    }

    val rows =
      flat.components.map { c ->
        val def = ComponentCatalog.find(c.typeId)
        val partType = def?.name ?: c.typeId
        val valueStr = primarySpec(c)
        val pinMap =
          def?.pins?.joinToString(", ") { pin ->
            "${pin.name} -> ${netName(c.id, pin.id)}"
          }.orEmpty()
        listOf(c.label, partType, valueStr, pinMap)
      }

    val netSummary =
      conn.netByTerminal.entries
        .groupBy { it.value }
        .toSortedMap()
        .map { (netId, entries) ->
          val netLabel = if (netId == 0) "0 (GND)" else "N${netId.toString().padStart(3, '0')}"
          val pins =
            entries.mapNotNull { (term, _) ->
              val comp = flat.components.firstOrNull { it.id == term.first } ?: return@mapNotNull null
              "${comp.label}.${term.second}"
            }.distinct().sorted().joinToString(", ")
          netLabel to pins
        }

    return when (format) {
      PartsNetTableFormat.CSV -> buildString {
        appendLine("RefDes,Component,Value,Pin_Net_Connections")
        rows.forEach { cols ->
          appendLine(cols.joinToString(",") { csvCell(it) })
        }
        appendLine()
        appendLine("Net,Connected_Terminals")
        netSummary.forEach { (netLbl, pins) ->
          appendLine("${csvCell(netLbl)},${csvCell(pins)}")
        }
      }
      PartsNetTableFormat.PLAIN_TEXT -> buildString {
        appendLine("VoltLab -> NI Multisim 14 Parts & Net Reference")
        appendLine("Project: ${project.name}")
        appendLine("Parts: ${flat.components.size}   Nets: ${netSummary.size}")
        appendLine("=".repeat(64))
        appendLine("PARTS & PIN CONNECTIONS:")
        rows.forEach { (ref, type, value, pins) ->
          appendLine("  $ref  |  $type  |  $value")
          if (pins.isNotBlank()) appendLine("      Pins: $pins")
        }
        appendLine()
        appendLine("NET LIST:")
        netSummary.forEach { (netLbl, pins) ->
          appendLine("  $netLbl : $pins")
        }
        appendLine()
        appendLine("MULTISIM 14 WORKFLOW NOTE:")
        appendLine("  1. Use this table to place parts and wire identical node names in NI Multisim 14.")
        appendLine("  2. Or export Multisim SPICE (.cir) in VoltLab and simulate via Multisim ARBITRARY_SPICE_BLOCK.")
      }
      PartsNetTableFormat.MARKDOWN -> buildString {
        appendLine("# ${project.name} — Multisim 14 Parts & Net Table")
        appendLine()
        appendLine("> Note: `.cir` SPICE netlists carry electrical connectivity and models for simulation, not a native `.ms14` schematic layout. Use this Parts & Net Table to place & wire components in NI Multisim 14.")
        appendLine()
        appendLine("## 1. Components & Pin Connections")
        appendLine("| RefDes | Component | Value | Pin → Net |")
        appendLine("|---|---|---|---|")
        rows.forEach { (ref, type, value, pins) ->
          appendLine("| `${escMd(ref)}` | ${escMd(type)} | ${escMd(value)} | ${escMd(pins)} |")
        }
        appendLine()
        appendLine("## 2. Net Connectivity")
        appendLine("| Net | Connected Pins |")
        appendLine("|---|---|")
        netSummary.forEach { (netLbl, pins) ->
          appendLine("| `$netLbl` | ${escMd(pins)} |")
        }
      }
    }
  }

  private fun escMd(s: String): String = s.replace("|", "\\|")

  private fun csvCell(s: String): String {
    val sanitized = if (s.isNotEmpty() && s[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) "'$s" else s
    return if (sanitized.contains(",") || sanitized.contains("\"") || sanitized.contains("\n")) {
      "\"${sanitized.replace("\"", "\"\"")}\""
    } else {
      sanitized
    }
  }
}
