package com.example.spice

import com.example.catalog.ComponentCatalog
import com.example.layout.AutoLayoutEngine
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SubcircuitPinMapping
import com.example.model.SubcircuitPortSide
import com.example.model.UnitFormatter
import com.example.model.Wire
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.SubcircuitExpander
import kotlinx.serialization.Serializable
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

@Serializable
enum class SpiceDiagnosticSeverity {
  SUPPORTED,
  LOSSY,
  UNSUPPORTED,
}

@Serializable
data class SpiceDiagnostic(
  val lineNumber: Int,
  val rawLine: String,
  val severity: SpiceDiagnosticSeverity,
  val message: String,
)

@Serializable
data class SpiceImportResult(
  val project: CircuitProject,
  val diagnostics: List<SpiceDiagnostic>,
  val supportedCount: Int,
  val lossyCount: Int,
  val unsupportedCount: Int,
)

data class SpiceExportResult(
  val netlist: String,
  val exportedCount: Int,
  val omittedComponents: List<PlacedComponent>,
)

@Serializable
enum class SpiceDialect {
  STANDARD,
  MULTISIM,
}

/**
 * Bidirectional SPICE Netlist (.cir / .sp) parser and exporter supporting standard passive elements,
 * independent sources (DC, AC, SIN, PULSE), semiconductors (D, Q, M), subcircuits (.SUBCKT/.ENDS/X),
 * .MODEL, .PARAM substitution, SI/SPICE suffixes (including `meg` = 1e6), and analysis directives,
 * plus an NI Multisim 14 SPICE compatibility profile.
 */
object SpiceCodec {
  fun exportNetlist(project: CircuitProject): String = exportNetlistReport(project, SpiceDialect.STANDARD).netlist

  fun exportNetlist(project: CircuitProject, dialect: SpiceDialect): String =
    exportNetlistReport(project, dialect).netlist

  fun exportNetlistReport(
    project: CircuitProject,
    dialect: SpiceDialect = SpiceDialect.STANDARD,
  ): SpiceExportResult {
    val expanded = SubcircuitExpander.expand(project)
    val flat = expanded.flatProject
    val conn = ConnectivityAnalyzer.analyze(flat.components, flat.wires)
    val body = StringBuilder()

    val unconnectedNets = mutableMapOf<Pair<String, String>, String>()
    var ncCounter = 1
    fun netName(compId: String, pinId: String): String {
      val n = conn.netByTerminal[compId to pinId]
      if (n == null) {
        return unconnectedNets.getOrPut(compId to pinId) {
          "NC_${ncCounter++}_${sanitizeSpiceName(compId, "C")}_${sanitizeSpiceName(pinId, "P")}"
        }
      }
      return if (n == 0) "0" else "N${n.toString().padStart(3, '0')}"
    }

    val usedNames = mutableSetOf<String>()
    fun uniqueRef(rawLabel: String, prefix: Char, fallbackIdx: Int): String {
      val base = ensurePrefix(sanitizeSpiceName(rawLabel, "${prefix}$fallbackIdx"), prefix)
      var candidate = base
      var suffix = 2
      while (!usedNames.add(candidate.uppercase(Locale.US))) {
        candidate = "${base}_$suffix"
        suffix++
      }
      return candidate
    }

    val usedModels = linkedMapOf<String, String>()
    val omitted = mutableListOf<PlacedComponent>()
    var exportedCount = 0
    var prefixIdx = 1

    for (c in flat.components) {
      val def = ComponentCatalog.find(c.typeId) ?: continue
      val idx = prefixIdx++
      when (c.typeId) {
        "ground", "junction", "test_point", "voltage_probe" -> Unit
        "resistor" -> {
          val r = UnitFormatter.getDouble(def, c.params, "resistance").coerceAtLeast(1e-3)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "variable_resistor" -> {
          val rMax = UnitFormatter.getDouble(def, c.params, "maxResistance")
          val wiper = UnitFormatter.getDouble(def, c.params, "wiperPos").coerceIn(0.01, 1.0)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum((rMax * wiper).coerceAtLeast(0.1))}")
          exportedCount++
        }
        "potentiometer", "trimmer" -> {
          val rTot = UnitFormatter.getDouble(def, c.params, "resistance")
          val pos = UnitFormatter.getDouble(def, c.params, "wiperPos").coerceIn(0.01, 0.99)
          val taper = if (c.typeId == "potentiometer") UnitFormatter.getString(def, c.params, "taper") else "Linear"
          val eff = if (taper == "Logarithmic") (10.0.pow(pos) - 1.0) / 9.0 else pos
          val rA = (rTot * eff).coerceAtLeast(0.5)
          val rB = (rTot * (1.0 - eff)).coerceAtLeast(0.5)
          body.appendLine("${uniqueRef("${c.label}_A", 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "wiper")} ${formatSpiceNum(rA)}")
          body.appendLine("${uniqueRef("${c.label}_B", 'R', idx)} ${netName(c.id, "wiper")} ${netName(c.id, "p2")} ${formatSpiceNum(rB)}")
          exportedCount++
        }
        "thermistor_ntc" -> {
          val r25 = UnitFormatter.getDouble(def, c.params, "r25")
          val beta = UnitFormatter.getDouble(def, c.params, "beta")
          val tempK = UnitFormatter.getDouble(def, c.params, "temperatureC") + 273.15
          val r = (r25 * kotlin.math.exp(beta * (1.0 / tempK - 1.0 / 298.15))).coerceAtLeast(1.0)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "thermistor_ptc" -> {
          val r25 = UnitFormatter.getDouble(def, c.params, "r25")
          val alpha = UnitFormatter.getDouble(def, c.params, "alpha")
          val tempC = UnitFormatter.getDouble(def, c.params, "temperatureC")
          val r = (r25 * (1.0 + alpha * (tempC - 25.0))).coerceAtLeast(0.5)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "ldr" -> {
          val lux = UnitFormatter.getDouble(def, c.params, "lux").coerceAtLeast(0.1)
          val r10 = UnitFormatter.getDouble(def, c.params, "r10Lux")
          val gamma = UnitFormatter.getDouble(def, c.params, "gamma")
          val r = (r10 * (10.0 / lux).pow(gamma)).coerceIn(20.0, 5e6)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "fuse", "circuit_breaker" -> {
          val blown = UnitFormatter.getBool(def, c.params, "blown")
          val r = if (blown) 1e8 else 0.05
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "polyfuse" -> {
          val rCold = UnitFormatter.getDouble(def, c.params, "coldResistance").coerceAtLeast(0.01)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(rCold)}")
          exportedCount++
        }
        "varistor" -> {
          body.appendLine("* MOV Varistor ${c.label} Vv=${UnitFormatter.getDouble(def, c.params, "varistorVoltage")}V approximated statically")
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} 100meg")
          exportedCount++
        }
        "ssr_relay" -> {
          val rOn = UnitFormatter.getDouble(def, c.params, "onResistance").coerceAtLeast(0.01)
          body.appendLine("* Solid-State Relay ${c.label} (static open load approximation; Ron=${formatSpiceNum(rOn)})")
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "out1")} ${netName(c.id, "out2")} 100meg")
          exportedCount++
        }
        "spst_switch", "push_button", "toggle_switch" -> {
          val closed = UnitFormatter.getBool(def, c.params, "closed")
          val r = if (closed) 0.01 else 1e8
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "spdt_switch" -> {
          val pos = UnitFormatter.getString(def, c.params, "position")
          body.appendLine("${uniqueRef("${c.label}_A", 'R', idx)} ${netName(c.id, "com")} ${netName(c.id, "a")} ${formatSpiceNum(if (pos == "A") 0.01 else 1e8)}")
          body.appendLine("${uniqueRef("${c.label}_B", 'R', idx)} ${netName(c.id, "com")} ${netName(c.id, "b")} ${formatSpiceNum(if (pos == "B") 0.01 else 1e8)}")
          exportedCount++
        }
        "dpst_switch" -> {
          val closed = UnitFormatter.getBool(def, c.params, "closed")
          val r = formatSpiceNum(if (closed) 0.01 else 1e8)
          body.appendLine("${uniqueRef("${c.label}_P1", 'R', idx)} ${netName(c.id, "a1")} ${netName(c.id, "a2")} $r")
          body.appendLine("${uniqueRef("${c.label}_P2", 'R', idx)} ${netName(c.id, "b1")} ${netName(c.id, "b2")} $r")
          exportedCount++
        }
        "dpdt_switch" -> {
          val pos = UnitFormatter.getString(def, c.params, "position")
          val rA = formatSpiceNum(if (pos == "A") 0.01 else 1e8)
          val rB = formatSpiceNum(if (pos == "B") 0.01 else 1e8)
          body.appendLine("${uniqueRef("${c.label}_1A", 'R', idx)} ${netName(c.id, "c1")} ${netName(c.id, "a1")} $rA")
          body.appendLine("${uniqueRef("${c.label}_1B", 'R', idx)} ${netName(c.id, "c1")} ${netName(c.id, "b1")} $rB")
          body.appendLine("${uniqueRef("${c.label}_2A", 'R', idx)} ${netName(c.id, "c2")} ${netName(c.id, "a2")} $rA")
          body.appendLine("${uniqueRef("${c.label}_2B", 'R', idx)} ${netName(c.id, "c2")} ${netName(c.id, "b2")} $rB")
          exportedCount++
        }
        "dip_switch_4" -> {
          for (ch in 1..4) {
            val closed = UnitFormatter.getBool(def, c.params, "sw$ch")
            val r = formatSpiceNum(if (closed) 0.01 else 1e8)
            body.appendLine("${uniqueRef("${c.label}_S$ch", 'R', idx)} ${netName(c.id, "a$ch")} ${netName(c.id, "b$ch")} $r")
          }
          exportedCount++
        }
        "rotary_switch" -> {
          val active = UnitFormatter.getString(def, c.params, "position").toIntOrNull()?.coerceIn(1, 4) ?: 1
          for (ch in 1..4) {
            val r = formatSpiceNum(if (ch == active) 0.01 else 1e8)
            body.appendLine("${uniqueRef("${c.label}_P$ch", 'R', idx)} ${netName(c.id, "com")} ${netName(c.id, "p$ch")} $r")
          }
          exportedCount++
        }
        "lamp" -> {
          val vR = UnitFormatter.getDouble(def, c.params, "ratedV")
          val wR = UnitFormatter.getDouble(def, c.params, "ratedW").coerceAtLeast(0.05)
          val r = (vR * vR / wR).coerceIn(1.0, 50000.0)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "buzzer" -> {
          val r = UnitFormatter.getDouble(def, c.params, "resistance").coerceAtLeast(8.0)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "pos")} ${netName(c.id, "neg")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "speaker" -> {
          val r = UnitFormatter.getDouble(def, c.params, "impedance").coerceAtLeast(2.0)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(r)}")
          exportedCount++
        }
        "voltmeter" -> {
          val rIn = UnitFormatter.getDouble(def, c.params, "rIn").coerceAtLeast(1e4)
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, "pos")} ${netName(c.id, "neg")} ${formatSpiceNum(rIn)}")
          exportedCount++
        }
        "ammeter", "current_probe" -> {
          val rShunt = if (c.typeId == "ammeter") UnitFormatter.getDouble(def, c.params, "rShunt").coerceAtLeast(1e-4) else 0.005
          val pA = if (c.typeId == "ammeter") "pos" else "p1"
          val pB = if (c.typeId == "ammeter") "neg" else "p2"
          body.appendLine("${uniqueRef(c.label, 'R', idx)} ${netName(c.id, pA)} ${netName(c.id, pB)} ${formatSpiceNum(rShunt)}")
          exportedCount++
        }
        "capacitor", "capacitor_ceramic", "capacitor_film", "capacitor_variable", "capacitor_electrolytic" -> {
          val cap = UnitFormatter.getDouble(def, c.params, "capacitance")
          val ic = UnitFormatter.getDouble(def, c.params, "initialVoltage")
          val icPart = if (ic != 0.0) " IC=${formatSpiceNum(ic)}" else ""
          body.appendLine("${uniqueRef(c.label, 'C', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(cap)}$icPart")
          exportedCount++
        }
        "inductor", "ferrite_bead" -> {
          val ind = UnitFormatter.getDouble(def, c.params, "inductance")
          val ic = UnitFormatter.getDouble(def, c.params, "initialCurrent")
          val icPart = if (ic != 0.0) " IC=${formatSpiceNum(ic)}" else ""
          body.appendLine("${uniqueRef(c.label, 'L', idx)} ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(ind)}$icPart")
          exportedCount++
        }
        "transformer", "coupled_inductor" -> {
          val ratio = UnitFormatter.getDouble(def, c.params, "ratio").coerceAtLeast(0.05)
          val lp = 0.1
          val ls = lp / (ratio * ratio)
          val lpName = uniqueRef("${c.label}_P", 'L', idx)
          val lsName = uniqueRef("${c.label}_S", 'L', idx)
          val kName = uniqueRef(c.label, 'K', idx)
          body.appendLine("$lpName ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(lp)}")
          body.appendLine("$lsName ${netName(c.id, "s1")} ${netName(c.id, "s2")} ${formatSpiceNum(ls)}")
          body.appendLine("$kName $lpName $lsName 0.999")
          exportedCount++
        }
        "transformer_ct" -> {
          val ratio = UnitFormatter.getDouble(def, c.params, "ratio").coerceAtLeast(0.05)
          val lp = UnitFormatter.getDouble(def, c.params, "magnetizingL").coerceAtLeast(1e-3)
          val lsHalf = lp / (4.0 * ratio * ratio)
          val lpName = uniqueRef("${c.label}_P", 'L', idx)
          val ls1Name = uniqueRef("${c.label}_S1", 'L', idx)
          val ls2Name = uniqueRef("${c.label}_S2", 'L', idx)
          val kName = uniqueRef(c.label, 'K', idx)
          body.appendLine("$lpName ${netName(c.id, "p1")} ${netName(c.id, "p2")} ${formatSpiceNum(lp)}")
          body.appendLine("$ls1Name ${netName(c.id, "s1")} ${netName(c.id, "ct")} ${formatSpiceNum(lsHalf)}")
          body.appendLine("$ls2Name ${netName(c.id, "ct")} ${netName(c.id, "s2")} ${formatSpiceNum(lsHalf)}")
          body.appendLine("$kName $lpName $ls1Name $ls2Name 0.999")
          exportedCount++
        }
        "crystal" -> {
          val fs = UnitFormatter.getDouble(def, c.params, "frequency").coerceAtLeast(1000.0)
          val rs = UnitFormatter.getDouble(def, c.params, "esr").coerceAtLeast(0.5)
          val cm = UnitFormatter.getDouble(def, c.params, "motionalC").coerceAtLeast(1e-16)
          val cp = UnitFormatter.getDouble(def, c.params, "shuntC").coerceAtLeast(1e-14)
          val w = 2.0 * PI * fs
          val lm = 1.0 / (w * w * cm)
          val p1 = netName(c.id, "p1")
          val p2 = netName(c.id, "p2")
          val mid1 = "${sanitizeSpiceName(c.label, "Y")}_M1"
          val mid2 = "${sanitizeSpiceName(c.label, "Y")}_M2"
          body.appendLine("${uniqueRef("${c.label}_LM", 'L', idx)} $p1 $mid1 ${formatSpiceNum(lm)}")
          body.appendLine("${uniqueRef("${c.label}_CM", 'C', idx)} $mid1 $mid2 ${formatSpiceNum(cm)}")
          body.appendLine("${uniqueRef("${c.label}_RS", 'R', idx)} $mid2 $p2 ${formatSpiceNum(rs)}")
          body.appendLine("${uniqueRef("${c.label}_CP", 'C', idx)} $p1 $p2 ${formatSpiceNum(cp)}")
          exportedCount++
        }
        "dc_voltage_source", "battery", "battery_pack" -> {
          val v = UnitFormatter.getDouble(def, c.params, "voltage")
          body.appendLine("${uniqueRef(c.label, 'V', idx)} ${netName(c.id, "pos")} ${netName(c.id, "neg")} DC ${formatSpiceNum(v)}")
          exportedCount++
        }
        "power_rail" -> {
          val v = UnitFormatter.getDouble(def, c.params, "voltage")
          body.appendLine("${uniqueRef(c.label, 'V', idx)} ${netName(c.id, "vcc")} 0 DC ${formatSpiceNum(v)}")
          exportedCount++
        }
        "ac_voltage_source" -> {
          val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
          val freq = UnitFormatter.getDouble(def, c.params, "frequency")
          val off = UnitFormatter.getDouble(def, c.params, "offset")
          body.appendLine("${uniqueRef(c.label, 'V', idx)} ${netName(c.id, "pos")} ${netName(c.id, "neg")} SIN(${formatSpiceNum(off)} ${formatSpiceNum(amp)} ${formatSpiceNum(freq)}) AC ${formatSpiceNum(amp)}")
          exportedCount++
        }
        "pulse_generator", "clock_generator" -> {
          val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
          val vLow = if (c.typeId == "clock_generator") 0.0 else UnitFormatter.getDouble(def, c.params, "vLow")
          val freq = UnitFormatter.getDouble(def, c.params, "frequency").coerceAtLeast(0.1)
          val duty = (UnitFormatter.getDouble(def, c.params, "dutyCycle") / 100.0).coerceIn(0.01, 0.99)
          val per = 1.0 / freq
          val edge = (per * 0.01).coerceAtMost(1e-6)
          val pw = (per * duty - edge).coerceAtLeast(1e-9)
          val pinPos = if (c.typeId == "clock_generator") "out" else "pos"
          val pinNeg = if (c.typeId == "clock_generator") "gnd" else "neg"
          body.appendLine(
            "${uniqueRef(c.label, 'V', idx)} ${netName(c.id, pinPos)} ${netName(c.id, pinNeg)} PULSE(${formatSpiceNum(vLow)} ${formatSpiceNum(vHigh)} 0 ${formatSpiceNum(edge)} ${formatSpiceNum(edge)} ${formatSpiceNum(pw)} ${formatSpiceNum(per)})"
          )
          exportedCount++
        }
        "function_generator" -> {
          val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
          val off = UnitFormatter.getDouble(def, c.params, "offset")
          val freq = UnitFormatter.getDouble(def, c.params, "frequency").coerceAtLeast(0.1)
          val duty = (UnitFormatter.getDouble(def, c.params, "dutyCycle") / 100.0).coerceIn(0.01, 0.99)
          val waveform = UnitFormatter.getString(def, c.params, "waveform")
          val per = 1.0 / freq
          val ref = uniqueRef(c.label, 'V', idx)
          val nPos = netName(c.id, "pos")
          val nNeg = netName(c.id, "neg")
          when (waveform) {
            "Sine" -> body.appendLine("$ref $nPos $nNeg SIN(${formatSpiceNum(off)} ${formatSpiceNum(amp)} ${formatSpiceNum(freq)}) AC ${formatSpiceNum(amp)}")
            "DC" -> body.appendLine("$ref $nPos $nNeg DC ${formatSpiceNum(off + amp)}")
            "Square" -> {
              val edge = (per * 0.01).coerceAtMost(1e-6)
              val pw = (per * duty - edge).coerceAtLeast(1e-9)
              body.appendLine("$ref $nPos $nNeg PULSE(${formatSpiceNum(off - amp)} ${formatSpiceNum(off + amp)} 0 ${formatSpiceNum(edge)} ${formatSpiceNum(edge)} ${formatSpiceNum(pw)} ${formatSpiceNum(per)})")
            }
            "Triangle" -> {
              val half = per * 0.5
              body.appendLine("$ref $nPos $nNeg PULSE(${formatSpiceNum(off - amp)} ${formatSpiceNum(off + amp)} 0 ${formatSpiceNum(half)} ${formatSpiceNum(half)} 1n ${formatSpiceNum(per)})")
            }
            "Sawtooth" -> {
              val tr = per * 0.98
              val tf = per * 0.02
              body.appendLine("$ref $nPos $nNeg PULSE(${formatSpiceNum(off - amp)} ${formatSpiceNum(off + amp)} 0 ${formatSpiceNum(tr)} ${formatSpiceNum(tf)} 1n ${formatSpiceNum(per)})")
            }
            else -> {
              val edge = (per * 0.01).coerceAtMost(1e-6)
              val pw = (per * duty - edge).coerceAtLeast(1e-9)
              body.appendLine("$ref $nPos $nNeg PULSE(${formatSpiceNum(off)} ${formatSpiceNum(off + amp)} 0 ${formatSpiceNum(edge)} ${formatSpiceNum(edge)} ${formatSpiceNum(pw)} ${formatSpiceNum(per)})")
            }
          }
          exportedCount++
        }
        "dc_current_source" -> {
          val iVal = UnitFormatter.getDouble(def, c.params, "current")
          body.appendLine("${uniqueRef(c.label, 'I', idx)} ${netName(c.id, "in")} ${netName(c.id, "out")} DC ${formatSpiceNum(iVal)}")
          exportedCount++
        }
        "ac_current_source" -> {
          val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
          val freq = UnitFormatter.getDouble(def, c.params, "frequency")
          val off = UnitFormatter.getDouble(def, c.params, "offset")
          body.appendLine("${uniqueRef(c.label, 'I', idx)} ${netName(c.id, "in")} ${netName(c.id, "out")} SIN(${formatSpiceNum(off)} ${formatSpiceNum(amp)} ${formatSpiceNum(freq)})")
          exportedCount++
        }
        "diode", "rectifier_diode", "schottky_diode", "zener_diode", "led", "photodiode", "tvs_diode", "varactor_diode" -> {
          val modelName =
            when (c.typeId) {
              "rectifier_diode" -> "D1N4007"
              "schottky_diode" -> "D1N5819"
              "zener_diode" -> {
                val vz = UnitFormatter.getDouble(def, c.params, "zenerVoltage")
                val m = "DZ_${formatSpiceNum(vz).replace('.', '_')}"
                usedModels[m] = ".MODEL $m D(BV=${formatSpiceNum(vz)} IBV=5m N=1.5)"
                m
              }
              "tvs_diode" -> {
                val vbr = UnitFormatter.getDouble(def, c.params, "clampVoltage")
                val m = "DTVS_${formatSpiceNum(vbr).replace('.', '_')}"
                usedModels[m] = ".MODEL $m D(BV=${formatSpiceNum(vbr)} IBV=10m RS=${formatSpiceNum(UnitFormatter.getDouble(def, c.params, "rClamp"))})"
                m
              }
              "varactor_diode" -> {
                val c0 = UnitFormatter.getDouble(def, c.params, "capacitanceZero")
                val vj = UnitFormatter.getDouble(def, c.params, "junctionPotential")
                val mj = UnitFormatter.getDouble(def, c.params, "gradingCoeff")
                val m = "DVAR_${formatSpiceNum(c0).replace('.', '_')}"
                usedModels[m] = ".MODEL $m D(IS=1e-14 CJO=${formatSpiceNum(c0)} VJ=${formatSpiceNum(vj)} M=${formatSpiceNum(mj)})"
                m
              }
              "led" -> "D_LED"
              "photodiode" -> "D_PHOTO"
              else -> "D1N4148"
            }
          when (modelName) {
            "D1N4148" -> usedModels[modelName] = ".MODEL D1N4148 D(IS=2.5n N=1.8)"
            "D1N4007" -> usedModels[modelName] = ".MODEL D1N4007 D(IS=10n N=1.9 BV=1000)"
            "D1N5819" -> usedModels[modelName] = ".MODEL D1N5819 D(IS=10u N=1.1)"
            "D_LED" -> usedModels[modelName] = ".MODEL D_LED D(IS=1e-18 N=2.2)"
            "D_PHOTO" -> usedModels[modelName] = ".MODEL D_PHOTO D(IS=1n N=1.5)"
          }
          val nA = netName(c.id, if (c.typeId == "tvs_diode") "p1" else "anode")
          val nK = netName(c.id, if (c.typeId == "tvs_diode") "p2" else "cathode")
          body.appendLine("${uniqueRef(c.label, 'D', idx)} $nA $nK $modelName")
          if (c.typeId == "photodiode") {
            val iPhoto = UnitFormatter.getDouble(def, c.params, "lux") * UnitFormatter.getDouble(def, c.params, "sensitivity")
            if (iPhoto > 0.0) {
              body.appendLine("${uniqueRef("${c.label}_PH", 'I', idx)} $nK $nA DC ${formatSpiceNum(iPhoto)}")
            }
          }
          exportedCount++
        }
        "rgb_led" -> {
          usedModels["D_LED_R"] = ".MODEL D_LED_R D(IS=1e-16 N=2.0)"
          usedModels["D_LED_G"] = ".MODEL D_LED_G D(IS=1e-20 N=2.4)"
          usedModels["D_LED_B"] = ".MODEL D_LED_B D(IS=1e-22 N=2.5)"
          val nK = netName(c.id, "cathode")
          body.appendLine("${uniqueRef("${c.label}_R", 'D', idx)} ${netName(c.id, "r")} $nK D_LED_R")
          body.appendLine("${uniqueRef("${c.label}_G", 'D', idx)} ${netName(c.id, "g")} $nK D_LED_G")
          body.appendLine("${uniqueRef("${c.label}_B", 'D', idx)} ${netName(c.id, "b")} $nK D_LED_B")
          exportedCount++
        }
        "solar_cell" -> {
          val iPh = (UnitFormatter.getDouble(def, c.params, "isc") * UnitFormatter.getDouble(def, c.params, "irradiance")).coerceAtLeast(0.0)
          val nPos = netName(c.id, "pos")
          val nNeg = netName(c.id, "neg")
          usedModels["D_PV_CELL"] = ".MODEL D_PV_CELL D(IS=1e-9 N=1.5)"
          body.appendLine("${uniqueRef("${c.label}_PH", 'I', idx)} $nNeg $nPos DC ${formatSpiceNum(iPh)}")
          body.appendLine("${uniqueRef("${c.label}_D", 'D', idx)} $nPos $nNeg D_PV_CELL")
          exportedCount++
        }
        "bridge_rectifier" -> {
          val m = "D_BRIDGE"
          usedModels[m] = ".MODEL $m D(IS=10n N=1.8)"
          val ac1 = netName(c.id, "ac1")
          val ac2 = netName(c.id, "ac2")
          val pos = netName(c.id, "pos")
          val neg = netName(c.id, "neg")
          body.appendLine("${uniqueRef("${c.label}_D1", 'D', idx)} $ac1 $pos $m")
          body.appendLine("${uniqueRef("${c.label}_D2", 'D', idx)} $ac2 $pos $m")
          body.appendLine("${uniqueRef("${c.label}_D3", 'D', idx)} $neg $ac1 $m")
          body.appendLine("${uniqueRef("${c.label}_D4", 'D', idx)} $neg $ac2 $m")
          exportedCount++
        }
        "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor" -> {
          val isPnp = c.typeId == "pnp_bjt"
          val beta = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(10.0)
          val m =
            when (c.typeId) {
              "pnp_bjt" -> "Q2N3906"
              "darlington_npn" -> "Q_DARL_${formatSpiceNum(beta).replace('.', '_')}"
              "phototransistor" -> "Q_PHOTO_${formatSpiceNum(beta).replace('.', '_')}"
              else -> "Q2N2222"
            }
          usedModels[m] = ".MODEL $m ${if (isPnp) "PNP" else "NPN"}(BF=${formatSpiceNum(beta)} IS=1e-14)"
          val nC = netName(c.id, "c")
          val nB = netName(c.id, "b")
          val nE = netName(c.id, "e")
          body.appendLine("${uniqueRef(c.label, 'Q', idx)} $nC $nB $nE $m")
          if (c.typeId == "phototransistor") {
            val iPhoto = (UnitFormatter.getDouble(def, c.params, "lux") * UnitFormatter.getDouble(def, c.params, "sensitivity")) / beta.coerceAtLeast(1.0)
            if (iPhoto > 0.0) {
              body.appendLine("${uniqueRef("${c.label}_PH", 'I', idx)} $nC $nB DC ${formatSpiceNum(iPhoto)}")
            }
          }
          exportedCount++
        }
        "jfet_n", "pjfet" -> {
          val isP = c.typeId == "pjfet"
          val idss = UnitFormatter.getDouble(def, c.params, "idss").coerceAtLeast(1e-5)
          val vp = kotlin.math.abs(UnitFormatter.getDouble(def, c.params, "vp")).coerceAtLeast(0.2)
          val beta = idss / (vp * vp)
          val vto = if (isP) vp else -vp
          val m = if (isP) "JPJF_${formatSpiceNum(vp).replace('.', '_')}" else "JNJF_${formatSpiceNum(vp).replace('.', '_')}"
          usedModels[m] = ".MODEL $m ${if (isP) "PJF" else "NJF"}(VTO=${formatSpiceNum(vto)} BETA=${formatSpiceNum(beta)})"
          body.appendLine("${uniqueRef(c.label, 'J', idx)} ${netName(c.id, "d")} ${netName(c.id, "g")} ${netName(c.id, "s")} $m")
          exportedCount++
        }
        "nmos", "pmos" -> {
          val isN = c.typeId == "nmos"
          val vth = UnitFormatter.getDouble(def, c.params, "vth")
          val kp = UnitFormatter.getDouble(def, c.params, "kp")
          val m = if (isN) "MN_STD" else "MP_STD"
          val signedVto = if (isN) vth else -absVal(vth)
          usedModels[m] = ".MODEL $m ${if (isN) "NMOS" else "PMOS"}(VTO=${formatSpiceNum(signedVto)} KP=${formatSpiceNum(kp)})"
          body.appendLine("${uniqueRef(c.label, 'M', idx)} ${netName(c.id, "d")} ${netName(c.id, "g")} ${netName(c.id, "s")} ${netName(c.id, "s")} $m")
          exportedCount++
        }
        "vcvs" -> {
          val gain = UnitFormatter.getDouble(def, c.params, "gain")
          body.appendLine("${uniqueRef(c.label, 'E', idx)} ${netName(c.id, "out_p")} ${netName(c.id, "out_n")} ${netName(c.id, "ctrl_p")} ${netName(c.id, "ctrl_n")} ${formatSpiceNum(gain)}")
          exportedCount++
        }
        "vccs" -> {
          val gm = UnitFormatter.getDouble(def, c.params, "transconductance")
          body.appendLine("${uniqueRef(c.label, 'G', idx)} ${netName(c.id, "out_p")} ${netName(c.id, "out_n")} ${netName(c.id, "ctrl_p")} ${netName(c.id, "ctrl_n")} ${formatSpiceNum(gm)}")
          exportedCount++
        }
        "ccvs" -> {
          val rm = UnitFormatter.getDouble(def, c.params, "transresistance")
          val senseV = uniqueRef("${c.label}_SENSE", 'V', idx)
          body.appendLine("$senseV ${netName(c.id, "ctrl_p")} ${netName(c.id, "ctrl_n")} DC 0")
          body.appendLine("${uniqueRef(c.label, 'H', idx)} ${netName(c.id, "out_p")} ${netName(c.id, "out_n")} $senseV ${formatSpiceNum(rm)}")
          exportedCount++
        }
        "cccs" -> {
          val gain = UnitFormatter.getDouble(def, c.params, "gain")
          val senseV = uniqueRef("${c.label}_SENSE", 'V', idx)
          body.appendLine("$senseV ${netName(c.id, "ctrl_p")} ${netName(c.id, "ctrl_n")} DC 0")
          body.appendLine("${uniqueRef(c.label, 'F', idx)} ${netName(c.id, "out_p")} ${netName(c.id, "out_n")} $senseV ${formatSpiceNum(gain)}")
          exportedCount++
        }
        "opamp" -> {
          if (dialect == SpiceDialect.MULTISIM) {
            usedModels["__OPAMP_SUBCKT"] =
              ".SUBCKT OPAMP_VOLTLAB INP INN OUT\n" +
              "E_OPAMP OUT 0 VALUE = { LIMIT(100000*(V(INP)-V(INN)), -15, 15) }\n" +
              ".ENDS OPAMP_VOLTLAB"
            body.appendLine("${uniqueRef(c.label, 'X', idx)} ${netName(c.id, "in_p")} ${netName(c.id, "in_n")} ${netName(c.id, "out")} OPAMP_VOLTLAB")
            exportedCount++
          } else {
            omitted.add(c)
            body.appendLine("* OMITTED non-SPICE behavioral/virtual component: ${c.label} (${c.typeId})")
          }
        }
        else -> {
          omitted.add(c)
          body.appendLine("* OMITTED non-SPICE behavioral/virtual component: ${c.label} (${c.typeId})")
        }
      }
    }

    val sb = StringBuilder()
    sb.appendLine("* ${project.name.ifBlank { "VoltLab Circuit" }}")
    if (dialect == SpiceDialect.MULTISIM) {
      sb.appendLine("* Exported by VoltLab — NI Multisim 14 Compatible SPICE Netlist Profile")
      sb.appendLine("* Note: SPICE .cir carries electrical simulation topology & models (not schematic X/Y layout).")
      sb.appendLine("* Multisim 14 import: Place -> Component -> Misc -> ARBITRARY_SPICE_BLOCK, or open netlist directly for SPICE simulation.")
    } else {
      sb.appendLine("* Exported by VoltLab Circuit Simulator")
    }
    if (project.tolerances.isNotEmpty()) {
      sb.appendLine("* Component tolerances: ${project.tolerances.size} configured")
    }
    if (omitted.isNotEmpty()) {
      sb.appendLine("* WARNING: INCOMPLETE NETLIST — ${omitted.size} non-SPICE component(s) omitted: ${omitted.joinToString { "${it.label}(${it.typeId})" }}")
    }
    sb.appendLine()
    sb.append(body)

    if (usedModels.isNotEmpty()) {
      sb.appendLine()
      usedModels.values.forEach { sb.appendLine(it) }
    }

    sb.appendLine()
    when (project.simulationSettings.analysisMode) {
      AnalysisMode.DC_OP -> sb.appendLine(".OP")
      AnalysisMode.TRANSIENT ->
        sb.appendLine(".TRAN ${formatSpiceNum(project.simulationSettings.timeStepSec)} ${formatSpiceNum(project.simulationSettings.durationSec)}")
      AnalysisMode.AC_SWEEP ->
        sb.appendLine(".AC DEC ${project.simulationSettings.acPointsPerDecade} ${formatSpiceNum(project.simulationSettings.acStartHz)} ${formatSpiceNum(project.simulationSettings.acStopHz)}")
    }
    sb.appendLine(".END")
    return SpiceExportResult(
      netlist = sb.toString(),
      exportedCount = exportedCount,
      omittedComponents = omitted,
    )
  }

  private data class RawElementLine(
    val lineNo: Int,
    val raw: String,
    val trimmed: String,
  )

  fun importNetlist(
    rawText: String,
    projectNameHint: String = "SPICE Import",
    dialect: SpiceDialect? = null,
  ): SpiceImportResult {
    val resolvedDialect = dialect ?: detectDialect(rawText)
    return importNetlistInternal(
      rawText = rawText,
      projectNameHint = projectNameHint,
      subcircuitPortNames = emptySet(),
      externalParams = emptyMap(),
      externalModels = emptyMap(),
      dialect = resolvedDialect,
    )
  }

  fun detectDialect(rawText: String): SpiceDialect {
    val upper = rawText.take(4096).uppercase(Locale.US)
    val looksMultisim =
      upper.contains("MULTISIM") ||
        upper.contains("ELECTRONICS WORKBENCH") ||
        upper.contains("ARBITRARY_SPICE_BLOCK") ||
        Regex("""^\s*(?:XMM|XSC|XFG|XBP|XLA)\w*""", RegexOption.MULTILINE).containsMatchIn(upper) ||
        Regex("""^\s*[RCLVIQD]_[A-Z0-9_]+""", RegexOption.MULTILINE).containsMatchIn(upper)
    return if (looksMultisim) SpiceDialect.MULTISIM else SpiceDialect.STANDARD
  }

  private fun importNetlistInternal(
    rawText: String,
    projectNameHint: String,
    subcircuitPortNames: Set<String>,
    externalParams: Map<String, Double>,
    externalModels: Map<String, ParsedModel>,
    dialect: SpiceDialect = SpiceDialect.STANDARD,
  ): SpiceImportResult {
    val lines = mergeContinuationLines(rawText)
    val params = linkedMapOf<String, Double>().apply { putAll(externalParams) }
    val models = linkedMapOf<String, ParsedModel>().apply { putAll(externalModels) }
    val diagnostics = mutableListOf<SpiceDiagnostic>()
    val pendingElementLines = mutableListOf<RawElementLine>()
    val subcktDefs = linkedMapOf<String, MutableList<Pair<Int, String>>>()
    val subcktHeaders = linkedMapOf<String, List<String>>()

    var title = projectNameHint
    var simSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP)
    var currentSubckt: String? = null
    val isSubcircuitBody = subcircuitPortNames.isNotEmpty()

    // Pass 1: collect .SUBCKT blocks, .PARAM, .MODEL, and simulation directives so forward references work
    for ((idx, lineEntry) in lines.withIndex()) {
      val (lineNo, raw) = lineEntry
      val trimmed = stripInlineComment(raw).trim()
      if (trimmed.isEmpty()) continue
      if (!isSubcircuitBody && idx == 0 && !trimmed.startsWith(".") && !trimmed.startsWith("*")) {
        val firstChar = trimmed.first().uppercaseChar()
        if (firstChar !in setOf('R', 'C', 'L', 'V', 'I', 'D', 'Q', 'M', 'X', 'E', 'F', 'G', 'H', 'J', 'K')) {
          title = trimmed.take(40)
          continue
        }
      }
      if (trimmed.startsWith("*")) {
        if (!isSubcircuitBody && lineNo == 1 && trimmed.length > 2) {
          title = trimmed.drop(1).trim().take(40)
        }
        continue
      }

      val upper = trimmed.uppercase(Locale.US)
      if (upper.startsWith(".SUBCKT")) {
        val toks = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (toks.size >= 3) {
          val subName = toks[1].uppercase(Locale.US)
          currentSubckt = subName
          subcktHeaders[subName] = toks.drop(2)
          subcktDefs[subName] = mutableListOf()
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Subcircuit definition '$subName' (${toks.size - 2} pins)"))
        } else {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Malformed .SUBCKT header"))
        }
        continue
      }
      if (upper.startsWith(".ENDS")) {
        currentSubckt = null
        continue
      }
      if (currentSubckt != null) {
        subcktDefs[currentSubckt]?.add(lineNo to trimmed)
        continue
      }

      if (trimmed.startsWith(".")) {
        when {
          upper.startsWith(".PARAM") -> {
            parseParams(trimmed.drop(6), params)
            diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Parsed .PARAM definitions"))
          }
          upper.startsWith(".MODEL") -> {
            val parsedModel = parseModelDirective(trimmed, params)
            if (parsedModel != null) {
              models[parsedModel.name.uppercase(Locale.US)] = parsedModel
              diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Parsed .MODEL ${parsedModel.name} (${parsedModel.type})"))
            } else {
              diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.LOSSY, "Partially parsed .MODEL directive"))
            }
          }
          upper.startsWith(".OP") -> {
            simSettings = simSettings.copy(analysisMode = AnalysisMode.DC_OP)
            diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "DC Operating Point analysis (.OP)"))
          }
          upper.startsWith(".TRAN") -> {
            val toks = tokenizeSpice(trimmed.drop(5))
            val tStep = toks.getOrNull(0)?.let { evalSpiceValue(it, params) }?.takeIf { it.isFinite() && it > 0.0 }
            val tStop = toks.getOrNull(1)?.let { evalSpiceValue(it, params) }?.takeIf { it.isFinite() && it > 0.0 }
            var clamped = false
            val singleArgStop = tStep != null && tStop == null
            simSettings =
              if (tStop != null) {
                val rawStep = tStep ?: (tStop / 200.0)
                val finalStep = rawStep.coerceIn(1e-9, 1.0)
                val finalDur = tStop.coerceIn(1e-6, 3600.0)
                clamped = (finalStep != rawStep) || (finalDur != tStop)
                simSettings.copy(
                  analysisMode = AnalysisMode.TRANSIENT,
                  timeStepSec = finalStep,
                  durationSec = finalDur,
                )
              } else if (tStep != null) {
                val rawDur = tStep
                val rawStep = tStep / 200.0
                val finalDur = rawDur.coerceIn(1e-6, 3600.0)
                val finalStep = rawStep.coerceIn(1e-9, 1.0)
                clamped = (finalDur != rawDur) || (finalStep != rawStep)
                simSettings.copy(
                  analysisMode = AnalysisMode.TRANSIENT,
                  durationSec = finalDur,
                  timeStepSec = finalStep,
                )
              } else {
                clamped = true
                simSettings.copy(analysisMode = AnalysisMode.TRANSIENT)
              }
            if (clamped || singleArgStop) {
              diagnostics.add(
                SpiceDiagnostic(
                  lineNo,
                  raw,
                  SpiceDiagnosticSeverity.LOSSY,
                  "Transient directive (.TRAN) normalized to dt=${formatSpiceNum(simSettings.timeStepSec)}, stop=${formatSpiceNum(simSettings.durationSec)}",
                )
              )
            } else {
              diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Transient simulation directive (.TRAN)"))
            }
          }
          upper.startsWith(".AC") -> {
            val toks = tokenizeSpice(trimmed.drop(3))
            val sweepType = toks.getOrNull(0)?.uppercase(Locale.US) ?: "DEC"
            val rawN = toks.getOrNull(1)?.let { evalSpiceValue(it, params) }?.takeIf { it.isFinite() && it > 0.0 } ?: 12.0
            val rawStart = toks.getOrNull(2)?.let { evalSpiceValue(it, params) }?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            val rawStop = toks.getOrNull(3)?.let { evalSpiceValue(it, params) }?.takeIf { it.isFinite() && it > 0.0 } ?: 1_000_000.0
            val fStart = rawStart.coerceAtLeast(0.1)
            val fStop = rawStop.coerceAtLeast(fStart * 1.1)
            val rawPpd =
              when (sweepType) {
                "OCT" -> (rawN * 3.321928094887362).roundToInt()
                "LIN" -> {
                  val decades = log10((fStop / fStart).coerceAtLeast(1.1)).coerceAtLeast(0.1)
                  (rawN / decades).roundToInt()
                }
                else -> rawN.roundToInt()
              }
            val ppd = rawPpd.coerceIn(4, 200)
            val lossyAc = (sweepType != "DEC") || (ppd != rawPpd) || (fStart != rawStart) || (fStop != rawStop) || toks.size < 4
            simSettings =
              simSettings.copy(
                analysisMode = AnalysisMode.AC_SWEEP,
                acPointsPerDecade = ppd,
                acStartHz = fStart,
                acStopHz = fStop,
              )
            if (lossyAc) {
              diagnostics.add(
                SpiceDiagnostic(
                  lineNo,
                  raw,
                  SpiceDiagnosticSeverity.LOSSY,
                  "AC $sweepType sweep imported as DEC ($ppd pts/dec, ${formatSpiceNum(fStart)}..${formatSpiceNum(fStop)} Hz)",
                )
              )
            } else {
              diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "AC sweep directive (.AC)"))
            }
          }
          upper.startsWith(".END") -> Unit
          upper.startsWith(".BACKANNO") || upper.startsWith(".LIB") || upper.startsWith(".INCLUDE") || upper.startsWith(".OPTION") ||
            upper.startsWith(".PRINT") || upper.startsWith(".PROBE") || upper.startsWith(".SAVE") || upper.startsWith(".TEMP") ||
            upper.startsWith(".IC") || upper.startsWith(".NODESET") -> {
            diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.LOSSY, "Directive ignored during schematic import: ${trimmed.take(36)}"))
          }
          else -> {
            diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Unsupported SPICE directive: ${trimmed.take(36)}"))
          }
        }
        continue
      }

      pendingElementLines.add(RawElementLine(lineNo, raw, trimmed))
    }

    // Build hierarchical subcircuit definitions with real external port pin bindings
    val subcircuitDefs = mutableListOf<HierarchicalSubcircuitDef>()
    val subcircuitLookup = mutableMapOf<String, HierarchicalSubcircuitDef>()
    for ((subName, bodyLines) in subcktDefs) {
      val pinList = subcktHeaders[subName].orEmpty()
      val portSet = pinList.map { it.uppercase(Locale.US) }.toSet()
      val subText = bodyLines.joinToString("\n") { it.second }
      val subRes =
        importNetlistInternal(
          rawText = subText,
          projectNameHint = subName,
          subcircuitPortNames = portSet,
          externalParams = params,
          externalModels = models,
          dialect = dialect,
        )
      val subBuilt = subRes.project
      if (pinList.isNotEmpty() && subBuilt.components.isNotEmpty()) {
        // Resolve first matching terminal inside subcircuit body for each port name
        val terminalByNode = linkedMapOf<String, Pair<String, String>>()
        // Re-scan parsed bindings via wires/component order inside subRes
        val subPortBindings = extractNodeToTerminalMap(subText, subBuilt.components, params, models, portSet)
        val pinMappings =
          pinList.mapIndexedNotNull { pIdx, rawPort ->
            val key = rawPort.uppercase(Locale.US)
            val bound = subPortBindings[key] ?: terminalByNode[key] ?: return@mapIndexedNotNull null
            SubcircuitPinMapping(
              pinId = "p${pIdx + 1}",
              pinName = rawPort,
              internalComponentId = bound.first,
              internalPinId = bound.second,
              side = if (pIdx % 2 == 0) SubcircuitPortSide.LEFT else SubcircuitPortSide.RIGHT,
            )
          }
        val hDef =
          HierarchicalSubcircuitDef(
            id = UUID.randomUUID().toString(),
            name = subName,
            shortPrefix = "X",
            pins = pinMappings,
            internalComponents = subBuilt.components,
            internalWires = subBuilt.wires,
          )
        subcircuitDefs.addAll(subBuilt.subcircuitDefinitions)
        subcircuitDefs.add(hDef)
        subcircuitLookup[subName] = hDef
      }
    }

    // Pass 2: parse element & X subcircuit instantiation lines with full models, params & subcircuit lookup
    val rawParsedElements = mutableListOf<ParsedElement>()
    for (elLine in pendingElementLines) {
      val elem = parseElementLine(elLine.lineNo, elLine.raw, elLine.trimmed, params, models, subcircuitLookup, diagnostics, dialect)
      if (elem != null) {
        rawParsedElements.add(elem)
      }
    }

    // Resolve SPICE F/H current-sense 0V V-sources into direct (ctrl_p, ctrl_n) ports
    val vSenseByName =
      rawParsedElements
        .filter { it.typeId == "dc_voltage_source" && (it.params["voltage"]?.toDoubleOrNull() ?: 1.0) == 0.0 }
        .associateBy { it.label.uppercase(Locale.US) }
    val consumedSenseLabels = mutableSetOf<String>()
    val parsedElements =
      rawParsedElements.mapNotNull { el ->
        val senseRef = el.pendingSenseVName?.uppercase(Locale.US)
        if ((el.typeId == "cccs" || el.typeId == "ccvs") && senseRef != null) {
          val vEl = vSenseByName[senseRef]
          if (vEl != null) {
            consumedSenseLabels.add(senseRef)
            val posNode = vEl.nodeBindings.firstOrNull { it.first == "pos" }?.second ?: "0"
            val negNode = vEl.nodeBindings.firstOrNull { it.first == "neg" }?.second ?: "0"
            el.copy(
              nodeBindings = el.nodeBindings + listOf("ctrl_p" to posNode, "ctrl_n" to negNode),
              pendingSenseVName = null,
            )
          } else {
            el
          }
        } else {
          el
        }
      }.filterNot { it.typeId == "dc_voltage_source" && it.label.uppercase(Locale.US) in consumedSenseLabels }

    val components = mutableListOf<PlacedComponent>()
    val nodeTerminals = linkedMapOf<String, MutableList<Pair<String, String>>>()

    for ((idx, el) in parsedElements.withIndex()) {
      val cid = "sp_${idx}_${UUID.randomUUID().toString().take(12)}"
      val col = idx % 4
      val row = idx / 4
      val xPos = (col - 1.5f) * 8f
      val yPos = (row - 1f) * 6f
      val comp =
        PlacedComponent(
          id = cid,
          typeId = el.typeId,
          label = el.label,
          x = xPos,
          y = yPos,
          params = el.params,
          customComponentId = el.customComponentId,
        )
      components.add(comp)
      el.nodeBindings.forEach { (pinId, rawNodeName) ->
        val normNode =
          if (isSubcircuitBody && rawNodeName.uppercase(Locale.US) in subcircuitPortNames) {
            rawNodeName.trim().uppercase(Locale.US)
          } else {
            normalizeNodeName(rawNodeName)
          }
        nodeTerminals.getOrPut(normNode) { mutableListOf() }.add(cid to pinId)
      }
    }

    // Connect explicit ground component to top-level node "0" (not inside subcircuit bodies when 0 is a port)
    val groundList = nodeTerminals["0"]
    if (!isSubcircuitBody && !groundList.isNullOrEmpty()) {
      val gndId = "sp_gnd_${UUID.randomUUID().toString().take(12)}"
      components.add(PlacedComponent(id = gndId, typeId = "ground", label = "GND1", x = 0f, y = 8f))
      groundList.add(gndId to "gnd")
    }

    // Connect all terminals sharing the same net in a clean spanning chain
    val wires = mutableListOf<Wire>()
    var wireCounter = 1
    for ((_, terms) in nodeTerminals) {
      if (terms.size < 2) continue
      for (i in 0 until terms.size - 1) {
        val a = terms[i]
        val b = terms[i + 1]
        wires.add(
          Wire(
            id = "sw_${wireCounter++}",
            fromComponentId = a.first,
            fromPinId = a.second,
            toComponentId = b.first,
            toPinId = b.second,
          )
        )
      }
    }

    val netLabels = mutableMapOf<String, String>()
    val project =
      CircuitProject(
        id = UUID.randomUUID().toString(),
        name = title.ifBlank { projectNameHint },
        description = "Imported from SPICE netlist (${components.size} parts, ${wires.size} wires)",
        components = components,
        wires = wires,
        simulationSettings = simSettings,
        netLabels = netLabels,
        subcircuitDefinitions = subcircuitDefs,
      )

    val arrangedProject =
      if (!isSubcircuitBody && components.isNotEmpty()) AutoLayoutEngine.plan(project).updatedProject
      else project

    val sup = diagnostics.count { it.severity == SpiceDiagnosticSeverity.SUPPORTED }
    val lossy = diagnostics.count { it.severity == SpiceDiagnosticSeverity.LOSSY }
    val unsup = diagnostics.count { it.severity == SpiceDiagnosticSeverity.UNSUPPORTED }
    return SpiceImportResult(
      project = arrangedProject,
      diagnostics = diagnostics,
      supportedCount = sup,
      lossyCount = lossy,
      unsupportedCount = unsup,
    )
  }

  private fun extractNodeToTerminalMap(
    subText: String,
    builtComponents: List<PlacedComponent>,
    params: Map<String, Double>,
    models: Map<String, ParsedModel>,
    portSet: Set<String>,
  ): Map<String, Pair<String, String>> {
    val map = linkedMapOf<String, Pair<String, String>>()
    val compByLabel = builtComponents.associateBy { it.label.uppercase(Locale.US) }
    val dummyDiags = mutableListOf<SpiceDiagnostic>()
    for ((idx, lineEntry) in mergeContinuationLines(subText).withIndex()) {
      val trimmed = stripInlineComment(lineEntry.second).trim()
      if (trimmed.isEmpty() || trimmed.startsWith("*") || trimmed.startsWith(".")) continue
      val el = parseElementLine(idx + 1, trimmed, trimmed, params, models, emptyMap(), dummyDiags) ?: continue
      val comp = compByLabel[el.label.uppercase(Locale.US)] ?: continue
      for ((pinId, rawNode) in el.nodeBindings) {
        val norm =
          if (rawNode.trim().uppercase(Locale.US) in portSet) rawNode.trim().uppercase(Locale.US)
          else normalizeNodeName(rawNode)
        map.putIfAbsent(norm, comp.id to pinId)
      }
    }
    return map
  }

  private data class ParsedModel(
    val name: String,
    val type: String,
    val params: Map<String, Double>,
  )

  private data class ParsedElement(
    val label: String,
    val typeId: String,
    val params: Map<String, String>,
    val nodeBindings: List<Pair<String, String>>,
    val customComponentId: String? = null,
    val pendingSenseVName: String? = null,
  )

  private fun parseElementLine(
    lineNo: Int,
    raw: String,
    line: String,
    params: Map<String, Double>,
    models: Map<String, ParsedModel>,
    subcircuits: Map<String, HierarchicalSubcircuitDef>,
    diagnostics: MutableList<SpiceDiagnostic>,
    dialect: SpiceDialect = SpiceDialect.STANDARD,
  ): ParsedElement? {
    val toks = tokenizeSpice(line)
    if (toks.isEmpty()) return null
    val name = toks[0]
    val kind = name.first().uppercaseChar()
    when (kind) {
      'R' -> {
        if (toks.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Resistor line missing nodes or value"))
          return null
        }
        val rVal = evalSpiceValue(toks[3], params)
        if (rVal == null || rVal <= 0.0) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Could not parse resistance '${toks[3]}'"))
          return null
        }
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Resistor $name = ${UnitFormatter.formatSI(rVal, "Ω")}"))
        return ParsedElement(name, "resistor", mapOf("resistance" to formatParamScalar(rVal)), listOf("p1" to toks[1], "p2" to toks[2]))
      }
      'C' -> {
        if (toks.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Capacitor line missing nodes or value"))
          return null
        }
        val cVal = evalSpiceValue(toks[3], params)
        if (cVal == null || cVal <= 0.0) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Could not parse capacitance '${toks[3]}'"))
          return null
        }
        val ic = extractIcParam(toks.drop(4), params) ?: 0.0
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Capacitor $name = ${UnitFormatter.formatSI(cVal, "F")}"))
        return ParsedElement(
          name,
          "capacitor",
          mapOf("capacitance" to cVal.toString(), "initialVoltage" to ic.toString()),
          listOf("p1" to toks[1], "p2" to toks[2]),
        )
      }
      'L' -> {
        if (toks.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Inductor line missing nodes or value"))
          return null
        }
        val lVal = evalSpiceValue(toks[3], params)
        if (lVal == null || lVal <= 0.0) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Could not parse inductance '${toks[3]}'"))
          return null
        }
        val ic = extractIcParam(toks.drop(4), params) ?: 0.0
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Inductor $name = ${UnitFormatter.formatSI(lVal, "H")}"))
        return ParsedElement(
          name,
          "inductor",
          mapOf("inductance" to lVal.toString(), "initialCurrent" to ic.toString()),
          listOf("p1" to toks[1], "p2" to toks[2]),
        )
      }
      'V' -> {
        if (toks.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Voltage source missing parameters"))
          return null
        }
        val restJoined = toks.drop(3).joinToString(" ")
        val upperRest = restJoined.uppercase(Locale.US)
        return when {
          upperRest.contains("SIN") -> {
            val args = extractParenArgs(restJoined, "SIN", params)
            val off = args.getOrNull(0) ?: 0.0
            val amp = args.getOrNull(1) ?: 5.0
            val freq = args.getOrNull(2) ?: 1000.0
            val td = args.getOrNull(3) ?: 0.0
            val theta = args.getOrNull(4) ?: 0.0
            val phaseDeg = args.getOrNull(5) ?: 0.0
            val missingRequired = args.size < 3 || args.take(3).any { it == null }
            val hasUnmodeled = abs(td) > 0.0 || abs(theta) > 0.0
            val severity = if (missingRequired || hasUnmodeled) SpiceDiagnosticSeverity.LOSSY else SpiceDiagnosticSeverity.SUPPORTED
            val msg = if (hasUnmodeled) "AC Sine source $name (Td/Theta delay/damping omitted)" else "AC Sine source $name"
            diagnostics.add(SpiceDiagnostic(lineNo, raw, severity, msg))
            ParsedElement(
              name,
              "ac_voltage_source",
              mapOf(
                "offset" to formatParamScalar(off),
                "amplitude" to formatParamScalar(amp),
                "frequency" to formatParamScalar(freq),
                "phase" to formatParamScalar(phaseDeg),
              ),
              listOf("pos" to toks[1], "neg" to toks[2]),
            )
          }
          upperRest.contains("PULSE") -> {
            val args = extractParenArgs(restJoined, "PULSE", params)
            val v1 = args.getOrNull(0) ?: 0.0
            val v2 = args.getOrNull(1) ?: 5.0
            val td = args.getOrNull(2) ?: 0.0
            val tr = args.getOrNull(3) ?: 0.0
            val tf = args.getOrNull(4) ?: 0.0
            val pw = args.getOrNull(5) ?: 0.0005
            val per = (args.getOrNull(6) ?: (pw * 2.0)).coerceAtLeast(1e-9)
            val freq = 1.0 / per
            val rawDuty = (pw / per) * 100.0
            val duty = rawDuty.coerceIn(0.1, 99.9)
            val lossyPulse = (args.getOrNull(0) == null || args.getOrNull(1) == null || args.getOrNull(5) == null) ||
              abs(td) > 0.0 || tr > per * 0.05 || tf > per * 0.05 || abs(duty - rawDuty) > 0.05
            val severity = if (lossyPulse) SpiceDiagnosticSeverity.LOSSY else SpiceDiagnosticSeverity.SUPPORTED
            val msg = if (lossyPulse) "Pulse source $name (delay/edge times or extreme duty simplified)" else "Pulse source $name"
            diagnostics.add(SpiceDiagnostic(lineNo, raw, severity, msg))
            ParsedElement(
              name,
              "pulse_generator",
              mapOf(
                "vLow" to formatParamScalar(v1),
                "vHigh" to formatParamScalar(v2),
                "frequency" to formatParamScalar(freq),
                "dutyCycle" to formatParamScalar(duty),
              ),
              listOf("pos" to toks[1], "neg" to toks[2]),
            )
          }
          else -> {
            val extra = toks.drop(3)
            val acIdx = extra.indexOfFirst { it.equals("AC", true) }
            val dcIdx = extra.indexOfFirst { it.equals("DC", true) }
            val hasExplicitDcVal = dcIdx >= 0 && extra.getOrNull(dcIdx + 1)?.let { evalSpiceValue(it, params) } != null
            val positionalDcVal =
              if (dcIdx < 0 && acIdx != 0) extra.firstOrNull()?.takeIf { !it.equals("AC", true) }?.let { evalSpiceValue(it, params) }
              else null
            val acMag =
              if (acIdx >= 0) extra.getOrNull(acIdx + 1)?.let { evalSpiceValue(it, params) } ?: 1.0
              else null
            if (acMag != null && !hasExplicitDcVal && positionalDcVal == null) {
              diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "AC voltage source $name = ${UnitFormatter.formatSI(acMag, "V")}"))
              ParsedElement(
                name,
                "ac_voltage_source",
                mapOf("amplitude" to acMag.toString(), "offset" to "0.0", "frequency" to "1000"),
                listOf("pos" to toks[1], "neg" to toks[2]),
              )
            } else {
              val dcV =
                when {
                  dcIdx >= 0 -> extra.getOrNull(dcIdx + 1)?.let { evalSpiceValue(it, params) } ?: 5.0
                  positionalDcVal != null -> positionalDcVal
                  else -> 5.0
                }
              diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "DC voltage source $name = ${UnitFormatter.formatSI(dcV, "V")}"))
              ParsedElement(
                name,
                "dc_voltage_source",
                mapOf("voltage" to dcV.toString()),
                listOf("pos" to toks[1], "neg" to toks[2]),
              )
            }
          }
        }
      }
      'I' -> {
        if (toks.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Current source missing parameters"))
          return null
        }
        val valToken = toks.drop(3).firstOrNull { !it.equals("DC", true) } ?: "0.01"
        val iVal = evalSpiceValue(valToken, params) ?: 0.01
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "DC current source $name = ${UnitFormatter.formatSI(iVal, "A")}"))
        return ParsedElement(
          name,
          "dc_current_source",
          mapOf("current" to iVal.toString()),
          listOf("in" to toks[1], "out" to toks[2]),
        )
      }
      'D' -> {
        if (toks.size < 3) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Diode line missing terminals"))
          return null
        }
        val modelKey = toks.getOrNull(3)?.uppercase(Locale.US).orEmpty()
        val m = models[modelKey]
        val typeId =
          when {
            m != null && m.params.containsKey("BV") && (m.params["BV"] ?: 0.0) in 1.8..100.0 -> "zener_diode"
            "LED" in modelKey -> "led"
            "5819" in modelKey || "BAT" in modelKey || "SCHOTTKY" in modelKey -> "schottky_diode"
            "400" in modelKey -> "rectifier_diode"
            else -> "diode"
          }
        val elParams = mutableMapOf<String, String>()
        m?.params?.get("BV")?.let { bv -> if (typeId == "zener_diode") elParams["zenerVoltage"] = bv.toString() }
        m?.params?.get("N")?.let { n -> elParams["ideality"] = n.toString() }
        m?.params?.get("IS")?.let { iSat -> elParams["saturationCurrent"] = iSat.toString() }
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Diode $name ($typeId)"))
        return ParsedElement(name, typeId, elParams, listOf("anode" to toks[1], "cathode" to toks[2]))
      }
      'Q' -> {
        if (toks.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "BJT line missing terminals"))
          return null
        }
        val modelKey = toks.getOrNull(4)?.uppercase(Locale.US).orEmpty()
        val m = models[modelKey]
        val isPnp = m?.type?.equals("PNP", true) == true || "3906" in modelKey || "PNP" in modelKey
        val typeId = if (isPnp) "pnp_bjt" else "npn_bjt"
        val elParams = mutableMapOf<String, String>()
        m?.params?.get("BF")?.let { bf -> elParams["beta"] = bf.toString() }
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "BJT $name ($typeId)"))
        return ParsedElement(name, typeId, elParams, listOf("c" to toks[1], "b" to toks[2], "e" to toks[3]))
      }
      'M' -> {
        val nodeAndModel = toks.drop(1).takeWhile { !it.contains('=') }
        if (nodeAndModel.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "MOSFET line missing terminals"))
          return null
        }
        val modelKey =
          (if (nodeAndModel.size >= 5) nodeAndModel[4] else nodeAndModel[3]).uppercase(Locale.US)
        val m = models[modelKey]
        val isPmos = m?.type?.equals("PMOS", true) == true || "PMOS" in modelKey || "IRF9" in modelKey
        val typeId = if (isPmos) "pmos" else "nmos"
        val elParams = mutableMapOf<String, String>()
        m?.params?.get("VTO")?.let { vto -> elParams["vth"] = kotlin.math.abs(vto).toString() }
        m?.params?.get("KP")?.let { kp -> elParams["kp"] = kp.toString() }
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "MOSFET $name ($typeId)"))
        return ParsedElement(name, typeId, elParams, listOf("d" to nodeAndModel[0], "g" to nodeAndModel[1], "s" to nodeAndModel[2]))
      }
      'X' -> {
        val cleanedToks = toks.takeWhile { !it.equals("PARAMS:", true) && !it.contains('=') }
        if (cleanedToks.size < 3) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Subcircuit call $name missing nodes or subcircuit name"))
          return null
        }
        val subName = cleanedToks.last().uppercase(Locale.US)
        val nodeArgs = cleanedToks.drop(1).dropLast(1)
        val nameUpper = name.uppercase(Locale.US)
        // Multisim virtual instrument netlist lines (e.g. XMM1, XSC1, XFG1, XBP1)
        if (dialect == SpiceDialect.MULTISIM && nameUpper.startsWith("XBP")) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Multisim Bode Plotter '$name' is not supported in schematic import"))
          return null
        }
        if (dialect == SpiceDialect.MULTISIM && (nameUpper.startsWith("XLA") || nameUpper.startsWith("XWG") || nameUpper.startsWith("XWM") || nameUpper.startsWith("XSA"))) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Multisim virtual instrument '$name' is unsupported"))
          return null
        }
        val hDef = subcircuits[subName]
        if (hDef == null) {
          // Recognize standard Multisim op-amp subcircuit calls when inline .SUBCKT wasn't bundled
          if (dialect == SpiceDialect.MULTISIM && (subName.contains("741") || subName.contains("358") || subName.contains("TL0") || subName.contains("OPAMP")) && nodeArgs.size >= 3) {
            diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.LOSSY, "Multisim Op-Amp subcircuit $name ($subName) mapped to 3-terminal ideal Op-Amp"))
            return ParsedElement(
              label = name,
              typeId = "opamp",
              params = emptyMap(),
              nodeBindings = listOf("in_p" to nodeArgs[0], "in_n" to nodeArgs[1], "out" to nodeArgs[2]),
            )
          }
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Unknown subcircuit '$subName' for $name"))
          return null
        }
        if (hDef.pins.size != nodeArgs.size) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.LOSSY, "Subcircuit $name pin count (${nodeArgs.size}) differs from $subName (${hDef.pins.size})"))
        } else {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "Subcircuit instance $name -> $subName"))
        }
        val bindings = hDef.pins.zip(nodeArgs).map { (pin, node) -> pin.pinId to node }
        return ParsedElement(
          label = name,
          typeId = HierarchicalSubcircuitDef.TYPE_ID,
          params = mapOf("subcircuitId" to hDef.id),
          nodeBindings = bindings,
          customComponentId = hDef.id,
        )
      }
      'J' -> {
        val nodeAndModel = toks.drop(1).takeWhile { !it.contains('=') }
        if (nodeAndModel.size < 4) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "JFET line missing terminals"))
          return null
        }
        val modelKey = nodeAndModel[3].uppercase(Locale.US)
        val m = models[modelKey]
        val isPjfet = m?.type?.equals("PJF", true) == true || "PJF" in modelKey || "PJFET" in modelKey
        val typeId = if (isPjfet) "pjfet" else "jfet_n"
        val vp = m?.params?.get("VTO")?.let { kotlin.math.abs(it) } ?: if (isPjfet) 2.5 else 3.0
        val beta = m?.params?.get("BETA") ?: (0.008 / (vp * vp))
        val idss = (beta * vp * vp).coerceIn(1e-4, 1.0)
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "JFET $name ($typeId)"))
        return ParsedElement(
          name,
          typeId,
          mapOf("vp" to formatParamScalar(vp), "idss" to formatParamScalar(idss)),
          listOf("d" to nodeAndModel[0], "g" to nodeAndModel[1], "s" to nodeAndModel[2]),
        )
      }
      'E', 'G' -> {
        val upper = line.uppercase(Locale.US)
        if (upper.contains("VALUE") || upper.contains("POLY") || toks.any { it.contains('=') } || toks.size < 6) {
          val msg =
            if (dialect == SpiceDialect.MULTISIM) "Multisim controlled/behavioral source '$name' ($kind) cannot be converted automatically without losing its equation"
            else "Unsupported controlled/behavioral source '$name'"
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, msg))
          return null
        }
        val gainVal = evalSpiceValue(toks[5], params)
        if (gainVal == null || !gainVal.isFinite()) {
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Could not parse $kind gain '${toks[5]}'"))
          return null
        }
        val typeId = if (kind == 'E') "vcvs" else "vccs"
        val pKey = if (kind == 'E') "gain" else "transconductance"
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "${typeId.uppercase(Locale.US)} $name = ${formatParamScalar(gainVal)}"))
        return ParsedElement(
          name,
          typeId,
          mapOf(pKey to formatParamScalar(gainVal)),
          listOf("out_p" to toks[1], "out_n" to toks[2], "ctrl_p" to toks[3], "ctrl_n" to toks[4]),
        )
      }
      'F', 'H' -> {
        val upper = line.uppercase(Locale.US)
        if (upper.contains("VALUE") || upper.contains("POLY") || toks.any { it.contains('=') }) {
          val msg =
            if (dialect == SpiceDialect.MULTISIM) "Multisim controlled/behavioral source '$name' ($kind) cannot be converted automatically without losing its equation"
            else "Unsupported controlled/behavioral source '$name'"
          diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, msg))
          return null
        }
        val typeId = if (kind == 'H') "ccvs" else "cccs"
        val pKey = if (kind == 'H') "transresistance" else "gain"
        if (toks.size >= 6) {
          val gainVal = evalSpiceValue(toks[5], params)
          if (gainVal != null && gainVal.isFinite()) {
            diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "${typeId.uppercase(Locale.US)} $name = ${formatParamScalar(gainVal)}"))
            return ParsedElement(
              name,
              typeId,
              mapOf(pKey to formatParamScalar(gainVal)),
              listOf("out_p" to toks[1], "out_n" to toks[2], "ctrl_p" to toks[3], "ctrl_n" to toks[4]),
            )
          }
        }
        if (toks.size >= 5) {
          val gainVal = evalSpiceValue(toks[4], params)
          if (gainVal != null && gainVal.isFinite()) {
            diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.SUPPORTED, "${typeId.uppercase(Locale.US)} $name = ${formatParamScalar(gainVal)}"))
            return ParsedElement(
              name,
              typeId,
              mapOf(pKey to formatParamScalar(gainVal)),
              listOf("out_p" to toks[1], "out_n" to toks[2]),
              pendingSenseVName = toks[3],
            )
          }
        }
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Unsupported $kind controlled source '$name'"))
        return null
      }
      'B' -> {
        val msg =
          if (dialect == SpiceDialect.MULTISIM) "Multisim controlled/behavioral source '$name' ($kind) cannot be converted automatically without losing its equation"
          else "Unsupported controlled/behavioral source '$name'"
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, msg))
        return null
      }
      else -> {
        diagnostics.add(SpiceDiagnostic(lineNo, raw, SpiceDiagnosticSeverity.UNSUPPORTED, "Unsupported SPICE element '$name'"))
        return null
      }
    }
  }

  private fun mergeContinuationLines(rawText: String): List<Pair<Int, String>> {
    val rawLines = rawText.replace("\r\n", "\n").split('\n')
    val out = mutableListOf<Pair<Int, String>>()
    for ((idx, line) in rawLines.withIndex()) {
      val trimmedStart = line.trimStart()
      if (trimmedStart.startsWith("+") && out.isNotEmpty()) {
        val prev = out.removeAt(out.lastIndex)
        out.add(prev.first to "${prev.second} ${trimmedStart.drop(1).trim()}")
      } else {
        out.add((idx + 1) to line)
      }
    }
    return out
  }

  private fun stripInlineComment(line: String): String {
    val semiIdx = line.indexOf(';')
    return if (semiIdx >= 0) line.substring(0, semiIdx) else line
  }

  private fun tokenizeSpice(line: String): List<String> {
    val out = mutableListOf<String>()
    var i = 0
    while (i < line.length) {
      while (i < line.length && line[i].isWhitespace()) i++
      if (i >= line.length) break
      val start = i
      var depth = 0
      while (i < line.length) {
        val ch = line[i]
        if (ch == '(') depth++
        else if (ch == ')' && depth > 0) depth--
        else if (ch.isWhitespace() && depth == 0) break
        i++
      }
      out.add(line.substring(start, i))
    }
    return out
  }

  private fun parseParams(
    body: String,
    out: MutableMap<String, Double>,
  ) {
    val regex = Regex("""([A-Za-z_][A-Za-z0-9_]*)\s*=\s*([^\s]+)""")
    for (m in regex.findAll(body)) {
      val k = m.groupValues[1].uppercase(Locale.US)
      val v = evalSpiceValue(m.groupValues[2], out) ?: continue
      out[k] = v
    }
  }

  private fun parseModelDirective(
    line: String,
    params: Map<String, Double>,
  ): ParsedModel? {
    val regex = Regex("""^\.MODEL\s+([^\s]+)\s+([A-Za-z]+)\s*(?:\(([^)]*)\))?""", RegexOption.IGNORE_CASE)
    val m = regex.find(line.trim()) ?: return null
    val name = m.groupValues[1]
    val type = m.groupValues[2].uppercase(Locale.US)
    val body = m.groupValues.getOrNull(3).orEmpty()
    val parsed = linkedMapOf<String, Double>()
    val kvRegex = Regex("""([A-Za-z_][A-Za-z0-9_]*)\s*=\s*([^\s,)]+)""")
    for (kv in kvRegex.findAll(body)) {
      val k = kv.groupValues[1].uppercase(Locale.US)
      evalSpiceValue(kv.groupValues[2], params)?.let { parsed[k] = it }
    }
    return ParsedModel(name = name, type = type, params = parsed)
  }

  private fun extractIcParam(
    extraToks: List<String>,
    params: Map<String, Double>,
  ): Double? {
    for (tok in extraToks) {
      if (tok.startsWith("IC=", ignoreCase = true)) {
        return evalSpiceValue(tok.substring(3), params)
      }
    }
    return null
  }

  private fun extractParenArgs(
    text: String,
    fnName: String,
    params: Map<String, Double>,
  ): List<Double?> {
    val regex = Regex("""$fnName\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE)
    val match = regex.find(text) ?: return emptyList()
    return match.groupValues[1]
      .split(Regex("""[\s,]+"""))
      .filter { it.isNotBlank() }
      .map { evalSpiceValue(it, params) }
  }

  fun evalSpiceValue(
    rawToken: String,
    params: Map<String, Double> = emptyMap(),
  ): Double? {
    var clean = rawToken.trim()
    if (clean.startsWith("{") && clean.endsWith("}")) {
      clean = clean.substring(1, clean.length - 1).trim()
    }
    if (clean.isEmpty()) return null
    params[clean.uppercase(Locale.US)]?.let { return it }

    // Evaluate simple +/-/*/// arithmetic expressions (respecting scientific E+/- exponents)
    evalSpiceArithmetic(clean, params)?.let { return it }

    // BS notation (metric prefix in place of decimal point): e.g. 4k7 -> 4.7k, 2R2 -> 2.2, 1u5 -> 1.5u
    Regex("""^([+-]?\d+)(meg|[tgkrmuµnpf])(\d+)$""", RegexOption.IGNORE_CASE).matchEntire(clean)?.let { bs ->
      val intPart = bs.groupValues[1]
      val sym = bs.groupValues[2].lowercase(Locale.US)
      val fracPart = bs.groupValues[3]
      val baseVal = "$intPart.$fracPart".toDoubleOrNull() ?: return@let null
      val mult = if (sym == "r") 1.0 else spicePrefixMultiplier(sym) ?: return@let null
      return baseVal * mult
    }

    // Match optional leading sign + numeric mantissa + optional SPICE prefix & physical unit word
    val match = Regex("""^([+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?)([A-Za-zµΩ]*)$""").matchEntire(clean)
      ?: return clean.toDoubleOrNull()
    val base = match.groupValues[1].toDoubleOrNull() ?: return null
    val suffix = match.groupValues[2].lowercase(Locale.US)
    if (suffix.isEmpty()) return base
    val suffixMatch =
      Regex("""^(meg|mil|t|g|k|m|u|µ|n|p|f)?(r|ohms?|kilohms?|megaohms?|volts?|amps?|farads?|henr(?:y|ies)|watts?|hz|v|a|w|ω)?$""").matchEntire(suffix)
        ?: return null
    val prefix = suffixMatch.groupValues[1]
    val mult = spicePrefixMultiplier(prefix) ?: return null
    return base * mult
  }

  private fun spicePrefixMultiplier(prefix: String): Double? =
    when (prefix.lowercase(Locale.US)) {
      "" -> 1.0
      "meg" -> 1e6
      "mil" -> 25.4e-6
      "t" -> 1e12
      "g" -> 1e9
      "k" -> 1e3
      "m" -> 1e-3
      "u", "µ" -> 1e-6
      "n" -> 1e-9
      "p" -> 1e-12
      "f" -> 1e-15
      else -> null
    }

  private fun evalSpiceArithmetic(
    expr: String,
    params: Map<String, Double>,
  ): Double? {
    val s = expr.trim()
    if (s.isEmpty()) return null
    // Strip outer wrapping parentheses
    if (s.startsWith("(") && s.endsWith(")")) {
      var depth = 0
      var wrapsWhole = true
      for (i in 0 until s.length - 1) {
        if (s[i] == '(') depth++ else if (s[i] == ')') depth--
        if (depth == 0) {
          wrapsWhole = false
          break
        }
      }
      if (wrapsWhole) return evalSpiceValue(s.substring(1, s.length - 1), params)
    }
    var depth = 0
    // Scan right-to-left for lowest-precedence + or - not preceded by E/e exponent or operator start
    for (i in s.lastIndex downTo 1) {
      val ch = s[i]
      if (ch == ')') depth++
      else if (ch == '(') depth--
      else if (depth == 0 && (ch == '+' || ch == '-')) {
        val prev = s[i - 1]
        if (prev != 'e' && prev != 'E' && prev != '+' && prev != '-' && prev != '*' && prev != '/') {
          val l = evalSpiceValue(s.substring(0, i), params) ?: return null
          val r = evalSpiceValue(s.substring(i + 1), params) ?: return null
          return if (ch == '+') l + r else l - r
        }
      }
    }
    depth = 0
    for (i in s.lastIndex downTo 1) {
      val ch = s[i]
      if (ch == ')') depth++
      else if (ch == '(') depth--
      else if (depth == 0 && (ch == '*' || ch == '/')) {
        val l = evalSpiceValue(s.substring(0, i), params) ?: return null
        val r = evalSpiceValue(s.substring(i + 1), params) ?: return null
        if (ch == '/' && kotlin.math.abs(r) < 1e-18) return null
        return if (ch == '*') l * r else l / r
      }
    }
    return null
  }

  private fun normalizeNodeName(raw: String): String {
    val clean = raw.trim()
    return if (clean == "0" || clean.equals("gnd", ignoreCase = true)) "0" else clean.uppercase(Locale.US)
  }

  private fun sanitizeSpiceName(raw: String, fallback: String): String {
    val cleaned = raw.replace(Regex("[^A-Za-z0-9_]"), "_")
    return cleaned.ifBlank { fallback }
  }

  private fun ensurePrefix(name: String, prefix: Char): String =
    if (name.firstOrNull()?.uppercaseChar() == prefix.uppercaseChar()) name else "$prefix$name"

  private fun formatSpiceNum(v: Double): String {
    if (!v.isFinite() || v == 0.0) return "0"
    val absV = absVal(v)
    return when {
      absV >= 1e9 -> trimSignificant(v) // pure scientific without suffix
      absV >= 1e6 -> "${trimScaled(v / 1e6)}meg"
      absV >= 1e3 -> "${trimScaled(v / 1e3)}k"
      absV >= 1.0 -> trimScaled(v)
      absV >= 1e-3 -> "${trimScaled(v * 1e3)}m"
      absV >= 1e-6 -> "${trimScaled(v * 1e6)}u"
      absV >= 1e-9 -> "${trimScaled(v * 1e9)}n"
      absV >= 1e-12 -> "${trimScaled(v * 1e12)}p"
      absV >= 1e-15 -> "${trimScaled(v * 1e15)}f"
      else -> trimSignificant(v)
    }
  }

  private fun trimScaled(scaledInOneToThousand: Double): String {
    val bd = java.math.BigDecimal.valueOf(scaledInOneToThousand)
      .round(java.math.MathContext(10))
      .stripTrailingZeros()
    return bd.toPlainString()
  }

  private fun trimSignificant(x: Double): String {
    val bd = java.math.BigDecimal.valueOf(x)
      .round(java.math.MathContext(10))
      .stripTrailingZeros()
    return bd.toString()
  }

  private fun formatParamScalar(v: Double): String {
    if (v == kotlin.math.floor(v) && absVal(v) < 1e12) {
      return v.toLong().toString()
    }
    return v.toString()
  }

  private fun absVal(x: Double) = if (x < 0.0) -x else x
}
