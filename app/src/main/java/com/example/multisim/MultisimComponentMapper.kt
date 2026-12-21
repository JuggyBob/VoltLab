package com.example.multisim

import com.example.catalog.ComponentCatalog
import com.example.spice.SpiceCodec
import java.util.Locale

enum class MultisimComponentSupport {
  FULLY_IMPORTED,
  APPROXIMATED,
  UNSUPPORTED_COMPONENT,
  UNSUPPORTED_VIRTUAL_INSTRUMENT,
  MISSING_MODEL,
}

data class MultisimMappedSpec(
  val support: MultisimComponentSupport,
  val voltLabTypeId: String?,
  val defaultParams: Map<String, String> = emptyMap(),
  /** Maps normalized Multisim pin name or 1-based pin index to VoltLab pin ID. */
  val pinNameMap: Map<String, String> = emptyMap(),
  /** Fallback positional mapping ordered by Multisim pin declaration / index. */
  val positionalPins: List<String> = emptyList(),
  val reason: String = "",
)

/**
 * Maps National Instruments Multisim 10–14 part names, library IDs, reference prefixes, SPICE
 * models, and virtual instruments onto electrically equivalent VoltLab components.
 *
 * Unsupported or proprietary components and specialized instruments are explicitly classified and
 * NEVER silently replaced by resistors or unrelated symbols.
 */
object MultisimComponentMapper {
  fun mapComponent(
    refDes: String,
    componentName: String,
    partNumber: String,
    rawType: String,
    rawValue: String,
    spiceModel: String,
    pinCountHint: Int,
  ): MultisimMappedSpec {
    val refUpper = refDes.trim().uppercase(Locale.ROOT)
    val idBlob =
      listOf(componentName, partNumber, rawType, spiceModel)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .uppercase(Locale.ROOT)

    // 1. Virtual Instruments & Proprietary Bench Gear (check before generic prefix matching)
    if (isSpecializedUnsupportedInstrument(refUpper, idBlob)) {
      val instrLabel = componentName.ifBlank { partNumber }.ifBlank { refDes }
      return MultisimMappedSpec(
        support = MultisimComponentSupport.UNSUPPORTED_VIRTUAL_INSTRUMENT,
        voltLabTypeId = null,
        reason = "Multisim virtual instrument '$instrLabel' has no direct VoltLab schematic counterpart.",
      )
    }

    if (idBlob.contains("OSCILLOSCOPE") || refUpper.startsWith("XSC")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "oscilloscope",
        pinNameMap =
          mapOf(
            "A+" to "ch1", "CH1" to "ch1", "CHA" to "ch1", "A" to "ch1", "1" to "ch1",
            "B+" to "ch2", "CH2" to "ch2", "CHB" to "ch2", "B" to "ch2", "2" to "ch2",
            "A-" to "gnd", "B-" to "gnd", "GND" to "gnd", "COM" to "gnd", "0" to "gnd", "3" to "gnd",
          ),
        positionalPins = listOf("ch1", "ch2", "gnd"),
        reason = "Multisim virtual oscilloscope mapped to VoltLab 2-channel Oscilloscope (differential minus inputs tie to GND).",
      )
    }

    if (idBlob.contains("FUNCTION_GENERATOR") || idBlob.contains("FUNC_GEN") || refUpper.startsWith("XFG")) {
      val params = parseGeneratorParams(rawValue)
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "function_generator",
        defaultParams = params,
        pinNameMap = mapOf("+" to "pos", "POS" to "pos", "OUT" to "pos", "1" to "pos", "COM" to "neg", "-" to "neg", "NEG" to "neg", "GND" to "neg", "2" to "neg"),
        positionalPins = listOf("pos", "neg"),
        reason = "Multisim function generator mapped to VoltLab Function Generator.",
      )
    }

    if (idBlob.contains("MULTIMETER") || idBlob.contains("DMM") || refUpper.startsWith("XMM")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "voltmeter",
        pinNameMap = mapOf("+" to "pos", "POS" to "pos", "1" to "pos", "-" to "neg", "NEG" to "neg", "COM" to "neg", "2" to "neg"),
        positionalPins = listOf("pos", "neg"),
        reason = "Multisim multimeter mapped to VoltLab Voltmeter (configure Multimeter sheet for current/resistance probing).",
      )
    }

    if (idBlob.contains("PROBE") || refUpper.startsWith("PR")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "voltage_probe",
        pinNameMap = mapOf("1" to "p", "IN" to "p", "P" to "p", "PROBE" to "p"),
        positionalPins = listOf("p"),
      )
    }

    // 2. Ground & Power Rails
    if (idBlob.contains("DGND") || idBlob.contains("AGND") || idBlob.contains("GROUND") || idBlob == "GND" || refUpper.startsWith("GND")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "ground",
        pinNameMap = mapOf("GND" to "gnd", "0" to "gnd", "1" to "gnd"),
        positionalPins = listOf("gnd"),
      )
    }

    if (idBlob.contains("VCC") || idBlob.contains("VDD") || idBlob.contains("POWER_RAIL") || idBlob.contains("POWER_SOURCE") ||
      Regex("^\\+\\d+(\\.\\d+)?V?$").matches(idBlob.trim())
    ) {
      val v = extractVoltageParam(rawValue.ifBlank { idBlob }, defaultVolts = 5.0)
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "power_rail",
        defaultParams = mapOf("voltage" to formatScalar(v)),
        pinNameMap = mapOf("VCC" to "vcc", "VDD" to "vcc", "1" to "vcc", "OUT" to "vcc"),
        positionalPins = listOf("vcc"),
      )
    }

    // 3. Switches, Relays, Fuses, Lamps
    if (idBlob.contains("DIPSW4") || idBlob.contains("DIP_4") || idBlob.contains("4_DIP") || (idBlob.contains("DIPSW") && pinCountHint == 8)) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "dip_switch_4",
        pinNameMap = mapOf("1A" to "a1", "1" to "a1", "1B" to "b1", "8" to "b1", "2A" to "a2", "2" to "a2", "2B" to "b2", "7" to "b2", "3A" to "a3", "3" to "a3", "3B" to "b3", "6" to "b3", "4A" to "a4", "4" to "a4", "4B" to "b4", "5" to "b4"),
        positionalPins = listOf("a1", "b1", "a2", "b2", "a3", "b3", "a4", "b4"),
      )
    }
    if (idBlob.contains("ROTARY")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "rotary_switch",
        pinNameMap = mapOf("COM" to "com", "1" to "com", "P1" to "p1", "2" to "p1", "P2" to "p2", "3" to "p2", "P3" to "p3", "4" to "p3", "P4" to "p4", "5" to "p4"),
        positionalPins = listOf("com", "p1", "p2", "p3", "p4"),
      )
    }
    if (idBlob.contains("SOLID_STATE_RELAY") || idBlob.contains("SSR")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "ssr_relay",
        pinNameMap = mapOf("IN+" to "in_p", "1" to "in_p", "IN-" to "in_n", "2" to "in_n", "OUT1" to "out1", "3" to "out1", "OUT2" to "out2", "4" to "out2"),
        positionalPins = listOf("in_p", "in_n", "out1", "out2"),
        reason = "Solid-state relay mapped to VoltLab SSR model.",
      )
    }
    if (idBlob.contains("SPDT") || (idBlob.contains("SWITCH") && pinCountHint == 3)) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "spdt_switch",
        pinNameMap = mapOf("COM" to "com", "1" to "com", "A" to "a", "NO" to "a", "2" to "a", "B" to "b", "NC" to "b", "3" to "b"),
        positionalPins = listOf("com", "a", "b"),
      )
    }
    if (idBlob.contains("PUSH_BUTTON") || idBlob.contains("PB_") || idBlob.contains("MOMENTARY")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "push_button",
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
      )
    }
    if (idBlob.contains("SPST") || idBlob.contains("SWITCH") || refUpper.startsWith("SW") || refUpper.startsWith("S")) {
      if (idBlob.contains("SWITCH") || idBlob.contains("SPST") || idBlob.contains("DIPSW")) {
        return MultisimMappedSpec(
          support = MultisimComponentSupport.FULLY_IMPORTED,
          voltLabTypeId = "spst_switch",
          pinNameMap = mapOf("1" to "p1", "2" to "p2"),
          positionalPins = listOf("p1", "p2"),
        )
      }
    }
    if (idBlob.contains("POLYFUSE") || idBlob.contains("PTC_FUSE") || idBlob.contains("RXEF")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "polyfuse",
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
      )
    }
    if (idBlob.contains("FUSE") || refUpper.startsWith("F")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "fuse",
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
      )
    }
    if (idBlob.contains("LAMP") || idBlob.contains("BULB")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "lamp",
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
        reason = "Lamp mapped with default rated voltage/wattage if ratings were omitted in Multisim.",
      )
    }

    // 4. Passives (Resistors, Potentiometers, Capacitors, Inductors, Transformers)
    if (idBlob.contains("POTENTIOMETER") || idBlob.contains("POT_") || idBlob.contains("R_VAR") ||
      (refUpper.startsWith("R") && pinCountHint == 3)
    ) {
      val r = parseNumericOrNull(rawValue) ?: 10_000.0
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "potentiometer",
        defaultParams = mapOf("resistance" to formatScalar(r.coerceAtLeast(1.0)), "wiperPos" to "0.5"),
        pinNameMap = mapOf("1" to "p1", "A" to "p1", "2" to "wiper", "W" to "wiper", "WIPER" to "wiper", "3" to "p2", "B" to "p2"),
        positionalPins = listOf("p1", "wiper", "p2"),
      )
    }

    if (idBlob.contains("RESISTOR") || idBlob.contains("RES") || refUpper.startsWith("R")) {
      val r = parseNumericOrNull(rawValue)
      val exact = r != null && r > 0.0
      return MultisimMappedSpec(
        support = if (exact) MultisimComponentSupport.FULLY_IMPORTED else MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "resistor",
        defaultParams = mapOf("resistance" to formatScalar((r ?: 1000.0).coerceIn(1e-3, 1e9))),
        pinNameMap = mapOf("1" to "p1", "A" to "p1", "2" to "p2", "B" to "p2"),
        positionalPins = listOf("p1", "p2"),
        reason = if (exact) "" else "Resistor '$refDes' had missing/unreadable value ('$rawValue'); defaulted to 1 kΩ.",
      )
    }

    if (idBlob.contains("CAP_ELECTRO") || idBlob.contains("POLARIZED_CAP") || idBlob.contains("ELECTROLYTIC")) {
      val c = parseNumericOrNull(rawValue)
      return MultisimMappedSpec(
        support = if (c != null) MultisimComponentSupport.FULLY_IMPORTED else MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "capacitor_electrolytic",
        defaultParams = mapOf("capacitance" to formatScalar((c ?: 10e-6).coerceIn(1e-12, 1.0))),
        pinNameMap = mapOf("+" to "p1", "POS" to "p1", "1" to "p1", "-" to "p2", "NEG" to "p2", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
        reason = if (c != null) "" else "Electrolytic capacitor '$refDes' missing value; defaulted to 10 µF.",
      )
    }

    if (idBlob.contains("CAPACITOR") || idBlob.contains("CAP") || refUpper.startsWith("C")) {
      val c = parseNumericOrNull(rawValue)
      val typeId = if (idBlob.contains("CERAMIC")) "capacitor_ceramic" else "capacitor"
      return MultisimMappedSpec(
        support = if (c != null) MultisimComponentSupport.FULLY_IMPORTED else MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = typeId,
        defaultParams = mapOf("capacitance" to formatScalar((c ?: 1e-6).coerceIn(1e-13, 1.0))),
        pinNameMap = mapOf("1" to "p1", "2" to "p2", "+" to "p1", "-" to "p2"),
        positionalPins = listOf("p1", "p2"),
        reason = if (c != null) "" else "Capacitor '$refDes' missing value; defaulted to 1 µF.",
      )
    }

    if (idBlob.contains("CRYSTAL") || idBlob.contains("XTAL") || idBlob.contains("HC49") || refUpper.startsWith("Y")) {
      val f = extractFrequencyParam(rawValue, 4_000_000.0)
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "crystal",
        defaultParams = mapOf("frequency" to formatScalar(f)),
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
      )
    }

    if (idBlob.contains("VARISTOR") || idBlob.contains("MOV")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "varistor",
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
        reason = "Metal-oxide varistor mapped to VoltLab MOV model.",
      )
    }

    if (idBlob.contains("CENTER_TAP") || idBlob.contains("CT_XFMR") || (idBlob.contains("TRANSFORMER") && pinCountHint == 5)) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "transformer_ct",
        pinNameMap = mapOf("1" to "p1", "P1" to "p1", "2" to "p2", "P2" to "p2", "3" to "s1", "S1" to "s1", "4" to "ct", "CT" to "ct", "5" to "s2", "S2" to "s2"),
        positionalPins = listOf("p1", "p2", "s1", "ct", "s2"),
        reason = "Center-tapped transformer approximated using VoltLab Center-Tapped Transformer model.",
      )
    }

    if (idBlob.contains("TRANSFORMER") || idBlob.contains("XFMR") || refUpper.startsWith("T")) {
      if (idBlob.contains("TRANSFORMER") || idBlob.contains("XFMR") || pinCountHint == 4) {
        return MultisimMappedSpec(
          support = MultisimComponentSupport.APPROXIMATED,
          voltLabTypeId = "transformer",
          pinNameMap = mapOf("1" to "p1", "2" to "p2", "3" to "s1", "4" to "s2", "P1" to "p1", "P2" to "p2", "S1" to "s1", "S2" to "s2"),
          positionalPins = listOf("p1", "p2", "s1", "s2"),
          reason = "Transformer winding ratio/inductance approximated using VoltLab Transformer model.",
        )
      }
    }

    if (idBlob.contains("INDUCTOR") || idBlob.contains("COIL") || refUpper.startsWith("L")) {
      val l = parseNumericOrNull(rawValue)
      return MultisimMappedSpec(
        support = if (l != null) MultisimComponentSupport.FULLY_IMPORTED else MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "inductor",
        defaultParams = mapOf("inductance" to formatScalar((l ?: 1e-3).coerceIn(1e-9, 100.0))),
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
        reason = if (l != null) "" else "Inductor '$refDes' missing value; defaulted to 1 mH.",
      )
    }

    // 5. Independent Voltage & Current Sources
    if (idBlob.contains("AC_CURRENT") || (refUpper.startsWith("I") && idBlob.contains("AC"))) {
      val amp = parseNumericOrNull(rawValue) ?: 0.01
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "ac_current_source",
        defaultParams = mapOf("amplitude" to formatScalar(amp.coerceIn(1e-6, 100.0)), "frequency" to "1000"),
        pinNameMap = mapOf("+" to "out", "1" to "out", "OUT" to "out", "-" to "in", "2" to "in", "IN" to "in"),
        positionalPins = listOf("out", "in"),
        reason = "AC current source defaults to 1 kHz if waveform frequency was omitted.",
      )
    }

    if (idBlob.contains("DC_CURRENT") || idBlob.contains("CURRENT_SOURCE") || refUpper.startsWith("I")) {
      val iVal = parseNumericOrNull(rawValue) ?: 0.01
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "dc_current_source",
        defaultParams = mapOf("current" to formatScalar(iVal.coerceIn(1e-6, 100.0))),
        pinNameMap = mapOf("+" to "out", "1" to "out", "OUT" to "out", "-" to "in", "2" to "in", "IN" to "in"),
        positionalPins = listOf("out", "in"),
      )
    }

    if (idBlob.contains("PULSE_VOLTAGE") || idBlob.contains("CLOCK_VOLTAGE") || idBlob.contains("SQUARE_VOLTAGE")) {
      val vHigh = extractVoltageParam(rawValue, 5.0)
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "pulse_generator",
        defaultParams = mapOf("vHigh" to formatScalar(vHigh), "vLow" to "0", "frequency" to "1000", "dutyCycle" to "50"),
        pinNameMap = mapOf("+" to "pos", "POS" to "pos", "1" to "pos", "-" to "neg", "NEG" to "neg", "2" to "neg"),
        positionalPins = listOf("pos", "neg"),
        reason = "Multisim pulse/clock source mapped to Pulse Generator (review edge/frequency settings if customized).",
      )
    }

    if (idBlob.contains("AC_POWER") || idBlob.contains("AC_VOLTAGE") || idBlob.contains("VAC") || idBlob.contains("SINE")) {
      val amp = extractVoltageParam(rawValue, 5.0)
      val freq = extractFrequencyParam(rawValue, 1000.0)
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "ac_voltage_source",
        defaultParams = mapOf("amplitude" to formatScalar(amp), "frequency" to formatScalar(freq), "offset" to "0"),
        pinNameMap = mapOf("+" to "pos", "POS" to "pos", "1" to "pos", "-" to "neg", "NEG" to "neg", "2" to "neg"),
        positionalPins = listOf("pos", "neg"),
      )
    }

    if (idBlob.contains("BATTERY")) {
      val v = extractVoltageParam(rawValue, 9.0)
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "battery",
        defaultParams = mapOf("voltage" to formatScalar(v)),
        pinNameMap = mapOf("+" to "pos", "POS" to "pos", "1" to "pos", "-" to "neg", "NEG" to "neg", "2" to "neg"),
        positionalPins = listOf("pos", "neg"),
      )
    }

    if (idBlob.contains("DC_POWER") || idBlob.contains("DC_VOLTAGE") || idBlob.contains("VDC") || refUpper.startsWith("V")) {
      val v = extractVoltageParam(rawValue, 5.0)
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "dc_voltage_source",
        defaultParams = mapOf("voltage" to formatScalar(v)),
        pinNameMap = mapOf("+" to "pos", "POS" to "pos", "1" to "pos", "-" to "neg", "NEG" to "neg", "2" to "neg"),
        positionalPins = listOf("pos", "neg"),
      )
    }

    if (idBlob.contains("SOLAR") || idBlob.contains("PV_CELL")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "solar_cell",
        pinNameMap = mapOf("+" to "pos", "1" to "pos", "-" to "neg", "2" to "neg"),
        positionalPins = listOf("pos", "neg"),
        reason = "Photovoltaic panel mapped to VoltLab Solar Cell.",
      )
    }

    if (idBlob.contains("VCVS") || (refUpper.startsWith("E") && pinCountHint == 4)) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "vcvs",
        pinNameMap = mapOf("+IN" to "ctrl_p", "1" to "ctrl_p", "-IN" to "ctrl_n", "2" to "ctrl_n", "+OUT" to "out_p", "3" to "out_p", "-OUT" to "out_n", "4" to "out_n"),
        positionalPins = listOf("ctrl_p", "ctrl_n", "out_p", "out_n"),
      )
    }
    if (idBlob.contains("VCCS") || (refUpper.startsWith("G") && pinCountHint == 4)) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "vccs",
        pinNameMap = mapOf("+IN" to "ctrl_p", "1" to "ctrl_p", "-IN" to "ctrl_n", "2" to "ctrl_n", "+OUT" to "out_p", "3" to "out_p", "-OUT" to "out_n", "4" to "out_n"),
        positionalPins = listOf("ctrl_p", "ctrl_n", "out_p", "out_n"),
      )
    }
    if (idBlob.contains("CCVS")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "ccvs",
        pinNameMap = mapOf("+IS" to "ctrl_p", "1" to "ctrl_p", "-IS" to "ctrl_n", "2" to "ctrl_n", "+OUT" to "out_p", "3" to "out_p", "-OUT" to "out_n", "4" to "out_n"),
        positionalPins = listOf("ctrl_p", "ctrl_n", "out_p", "out_n"),
      )
    }
    if (idBlob.contains("CCCS")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "cccs",
        pinNameMap = mapOf("+IS" to "ctrl_p", "1" to "ctrl_p", "-IS" to "ctrl_n", "2" to "ctrl_n", "+OUT" to "out_p", "3" to "out_p", "-OUT" to "out_n", "4" to "out_n"),
        positionalPins = listOf("ctrl_p", "ctrl_n", "out_p", "out_n"),
      )
    }

    // 6. Diodes, LEDs, Zeners, Schottky, TVS, Varactor
    if (idBlob.contains("RGB_LED") || idBlob.contains("LED_RGB") || (idBlob.contains("RGB") && idBlob.contains("LED"))) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "rgb_led",
        pinNameMap = mapOf("R" to "r", "1" to "r", "G" to "g", "2" to "g", "B" to "b", "3" to "b", "K" to "cathode", "GND" to "cathode", "4" to "cathode"),
        positionalPins = listOf("r", "g", "b", "cathode"),
      )
    }
    if (idBlob.contains("LED") || refUpper.startsWith("LED")) {
      val color =
        when {
          idBlob.contains("GREEN") -> "Green"
          idBlob.contains("BLUE") -> "Blue"
          idBlob.contains("YELLOW") || idBlob.contains("AMBER") -> "Yellow"
          idBlob.contains("WHITE") -> "White"
          else -> "Red"
        }
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "led",
        defaultParams = mapOf("color" to color),
        pinNameMap = mapOf("A" to "anode", "ANODE" to "anode", "1" to "anode", "K" to "cathode", "C" to "cathode", "CATHODE" to "cathode", "2" to "cathode"),
        positionalPins = listOf("anode", "cathode"),
      )
    }
    if (idBlob.contains("TVS") || idBlob.contains("P6KE") || idBlob.contains("SMBJ")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "tvs_diode",
        pinNameMap = mapOf("1" to "p1", "2" to "p2"),
        positionalPins = listOf("p1", "p2"),
        reason = "TVS protection diode mapped with VoltLab clamping characteristics.",
      )
    }
    if (idBlob.contains("VARACTOR") || idBlob.contains("MV210") || idBlob.contains("BB13")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "varactor_diode",
        pinNameMap = mapOf("A" to "anode", "1" to "anode", "K" to "cathode", "2" to "cathode"),
        positionalPins = listOf("anode", "cathode"),
        reason = "Varactor diode mapped to VoltLab reverse-capacitance junction model.",
      )
    }

    if (idBlob.contains("ZENER") || idBlob.contains("1N47") || idBlob.contains("BZX")) {
      val vz = parseNumericOrNull(rawValue)?.takeIf { it in 1.8..60.0 } ?: 5.1
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "zener_diode",
        defaultParams = mapOf("zenerVoltage" to formatScalar(vz)),
        pinNameMap = mapOf("A" to "anode", "1" to "anode", "K" to "cathode", "C" to "cathode", "2" to "cathode"),
        positionalPins = listOf("anode", "cathode"),
        reason = "Zener diode mapped using ${formatScalar(vz)}V breakdown model; proprietary SPICE parameters approximated.",
      )
    }

    if (idBlob.contains("SCHOTTKY") || idBlob.contains("1N58") || idBlob.contains("BAT54")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "schottky_diode",
        pinNameMap = mapOf("A" to "anode", "1" to "anode", "K" to "cathode", "C" to "cathode", "2" to "cathode"),
        positionalPins = listOf("anode", "cathode"),
        reason = "Schottky diode mapped with standard VoltLab Schottky parameters.",
      )
    }

    if (idBlob.contains("DIODE") || idBlob.contains("1N4148") || idBlob.contains("1N400") || refUpper.startsWith("D")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "diode",
        pinNameMap = mapOf("A" to "anode", "ANODE" to "anode", "1" to "anode", "K" to "cathode", "C" to "cathode", "CATHODE" to "cathode", "2" to "cathode"),
        positionalPins = listOf("anode", "cathode"),
      )
    }

    // 7. BJTs & MOSFETs
    if (idBlob.contains("PHOTOTRANSISTOR") || idBlob.contains("L14G") || idBlob.contains("BPW")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "phototransistor",
        pinNameMap = mapOf("C" to "c", "1" to "c", "B" to "b", "2" to "b", "E" to "e", "3" to "e"),
        positionalPins = listOf("c", "b", "e"),
        reason = "Phototransistor mapped to VoltLab optical NPN BJT model.",
      )
    }
    if (idBlob.contains("DARLINGTON") || idBlob.contains("TIP120") || idBlob.contains("TIP122")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "darlington_npn",
        pinNameMap = mapOf("C" to "c", "1" to "c", "B" to "b", "2" to "b", "E" to "e", "3" to "e"),
        positionalPins = listOf("c", "b", "e"),
        reason = "Darlington transistor mapped to VoltLab NPN Darlington Pair.",
      )
    }
    if (idBlob.contains("PJFET") || idBlob.contains("2N5460") || idBlob.contains("J175")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "pjfet",
        pinNameMap = mapOf("D" to "d", "1" to "d", "G" to "g", "2" to "g", "S" to "s", "3" to "s"),
        positionalPins = listOf("d", "g", "s"),
        reason = "P-Channel JFET mapped to VoltLab P-JFET model.",
      )
    }
    if (idBlob.contains("PNP") || idBlob.contains("2N3906") || idBlob.contains("2N2907") || idBlob.contains("BC557") || idBlob.contains("BC558")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "pnp_bjt",
        pinNameMap = mapOf("C" to "c", "1" to "c", "COLLECTOR" to "c", "B" to "b", "2" to "b", "BASE" to "b", "E" to "e", "3" to "e", "EMITTER" to "e"),
        positionalPins = listOf("c", "b", "e"),
        reason = "PNP transistor '$partNumber' mapped to VoltLab PNP BJT model (check β and C/B/E pinout).",
      )
    }

    if (idBlob.contains("NPN") || idBlob.contains("2N2222") || idBlob.contains("2N3904") || idBlob.contains("BC547") || idBlob.contains("TIP31") ||
      (refUpper.startsWith("Q") && !idBlob.contains("MOS"))
    ) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "npn_bjt",
        pinNameMap = mapOf("C" to "c", "1" to "c", "COLLECTOR" to "c", "B" to "b", "2" to "b", "BASE" to "b", "E" to "e", "3" to "e", "EMITTER" to "e"),
        positionalPins = listOf("c", "b", "e"),
        reason = "NPN transistor '$partNumber' mapped to VoltLab NPN BJT model (verify part β if exact gain matters).",
      )
    }

    if (idBlob.contains("PMOS") || idBlob.contains("P_MOS") || idBlob.contains("IRF9") || idBlob.contains("BS250")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "pmos",
        pinNameMap = mapOf("D" to "d", "1" to "d", "DRAIN" to "d", "G" to "g", "2" to "g", "GATE" to "g", "S" to "s", "3" to "s", "SOURCE" to "s"),
        positionalPins = listOf("d", "g", "s"),
        reason = "P-MOSFET mapped using VoltLab Shichman–Hodges P-MOS model.",
      )
    }

    if (idBlob.contains("NMOS") || idBlob.contains("N_MOS") || idBlob.contains("MOSFET") || idBlob.contains("2N7000") ||
      idBlob.contains("BS170") || idBlob.contains("IRF5") || refUpper.startsWith("M")
    ) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "nmos",
        pinNameMap = mapOf("D" to "d", "1" to "d", "DRAIN" to "d", "G" to "g", "2" to "g", "GATE" to "g", "S" to "s", "3" to "s", "SOURCE" to "s"),
        positionalPins = listOf("d", "g", "s"),
        reason = "N-MOSFET mapped using VoltLab Shichman–Hodges N-MOS model.",
      )
    }

    // 8. ICs: 555 Timer, Op-Amps, Voltage Regulators, Logic Gates
    if (idBlob.contains("555")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.FULLY_IMPORTED,
        voltLabTypeId = "timer_555",
        pinNameMap =
          mapOf(
            "GND" to "gnd", "1" to "gnd",
            "TRIG" to "trig", "TRG" to "trig", "TRIGGER" to "trig", "2" to "trig",
            "OUT" to "out", "Q" to "out", "3" to "out",
            "RESET" to "reset", "RST" to "reset", "4" to "reset",
            "CTRL" to "ctrl", "CV" to "ctrl", "CON" to "ctrl", "CONT" to "ctrl", "5" to "ctrl",
            "THRESH" to "thresh", "THR" to "thresh", "THRES" to "thresh", "6" to "thresh",
            "DISCH" to "disch", "DIS" to "disch", "7" to "disch",
            "VCC" to "vcc", "VDD" to "vcc", "8" to "vcc",
          ),
        positionalPins = listOf("gnd", "trig", "out", "reset", "ctrl", "thresh", "disch", "vcc"),
      )
    }

    if (idBlob.contains("LM7805") || idBlob.contains("7805")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "vreg_7805",
        pinNameMap = mapOf("IN" to "in", "VI" to "in", "1" to "in", "GND" to "gnd", "COM" to "gnd", "2" to "gnd", "OUT" to "out", "VO" to "out", "3" to "out"),
        positionalPins = listOf("in", "gnd", "out"),
        reason = "7805 voltage regulator mapped to VoltLab behavioral 5V regulator.",
      )
    }

    if (idBlob.contains("LM7905") || idBlob.contains("7905")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "vreg_7905",
        pinNameMap = mapOf("GND" to "gnd", "1" to "gnd", "IN" to "vin", "VI" to "vin", "2" to "vin", "OUT" to "vout", "VO" to "vout", "3" to "vout"),
        positionalPins = listOf("gnd", "vin", "vout"),
        reason = "7905 negative voltage regulator mapped to VoltLab -5V regulator.",
      )
    }

    if (idBlob.contains("TL431")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "tl431",
        pinNameMap = mapOf("REF" to "ref", "1" to "ref", "A" to "anode", "ANODE" to "anode", "2" to "anode", "K" to "cathode", "CATHODE" to "cathode", "3" to "cathode"),
        positionalPins = listOf("ref", "anode", "cathode"),
        reason = "TL431 shunt reference mapped to VoltLab TL431 model.",
      )
    }

    if (idBlob.contains("INA128") || idBlob.contains("INA129") || idBlob.contains("INSTRUMENTATION")) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "ina_amp",
        pinNameMap = mapOf("RG1" to "rg1", "1" to "rg1", "IN-" to "in_n", "2" to "in_n", "IN+" to "in_p", "3" to "in_p", "V-" to "vee", "4" to "vee", "REF" to "ref", "5" to "ref", "OUT" to "out", "6" to "out", "V+" to "vcc", "7" to "vcc", "RG2" to "rg2", "8" to "rg2"),
        positionalPins = listOf("rg1", "in_n", "in_p", "vee", "ref", "out", "vcc", "rg2"),
        reason = "Instrumentation amplifier mapped to VoltLab INA128 model.",
      )
    }

    if (idBlob.contains("OPAMP") || idBlob.contains("OP_AMP") || idBlob.contains("LM741") || idBlob.contains("UA741") ||
      idBlob.contains("TL07") || idBlob.contains("TL08") || idBlob.contains("LM358") || idBlob.contains("LM324") || idBlob.contains("OP07")
    ) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.APPROXIMATED,
        voltLabTypeId = "opamp",
        pinNameMap =
          mapOf(
            "IN+" to "in_p", "INP" to "in_p", "V+" to "in_p", "+" to "in_p", "NONINV" to "in_p", "3" to "in_p",
            "IN-" to "in_n", "INN" to "in_n", "V-" to "in_n", "-" to "in_n", "INV" to "in_n", "2" to "in_n",
            "OUT" to "out", "VO" to "out", "6" to "out", "1" to "out",
          ),
        positionalPins = listOf("in_p", "in_n", "out"),
        reason = "Op-Amp mapped to VoltLab 3-terminal macro-model (power supply pins omitted in ideal 3-pin op-amp).",
      )
    }

    // Logic Gates (Multisim 74xx / 40xx / generic gate names)
    mapLogicGate(idBlob)?.let { return it }

    // If component specifies an unsupported external SPICE model or unknown IC
    if (spiceModel.isNotBlank() && ComponentCatalog.find(rawType.lowercase(Locale.ROOT)) == null) {
      return MultisimMappedSpec(
        support = MultisimComponentSupport.MISSING_MODEL,
        voltLabTypeId = null,
        reason = "Component '$refDes' ($componentName $partNumber) relies on Multisim/SPICE model '$spiceModel' which is not supported in VoltLab.",
      )
    }

    return MultisimMappedSpec(
      support = MultisimComponentSupport.UNSUPPORTED_COMPONENT,
      voltLabTypeId = null,
      reason = "Unsupported Multisim component '$refDes' (${componentName.ifBlank { partNumber }.ifBlank { rawType }}).",
    )
  }

  private fun isSpecializedUnsupportedInstrument(refUpper: String, idBlob: String): Boolean {
    val prefixes = listOf("XBP", "XLA", "XWG", "XWM", "XSA", "XDA", "XNA", "XIV", "XLC")
    if (prefixes.any { refUpper.startsWith(it) }) return true
    val keywords = listOf(
      "BODE_PLOTTER", "BODE PLOTTER",
      "LOGIC_ANALYZER", "LOGIC ANALYZER",
      "WORD_GENERATOR", "WORD GENERATOR",
      "WATTMETER",
      "SPECTRUM_ANALYZER", "SPECTRUM ANALYZER",
      "DISTORTION_ANALYZER", "DISTORTION ANALYZER",
      "NETWORK_ANALYZER", "IV_ANALYZER",
      "TEKTRO", "AGILENT", "LABVIEW_INSTR",
    )
    return keywords.any { idBlob.contains(it) }
  }

  private fun mapLogicGate(idBlob: String): MultisimMappedSpec? {
    val twoInMap = mapOf("A" to "a", "IN1" to "a", "1" to "a", "B" to "b", "IN2" to "b", "2" to "b", "Y" to "y", "OUT" to "y", "3" to "y")
    val twoInPos = listOf("a", "b", "y")
    return when {
      idBlob.contains("XNOR") || idBlob.contains("74LS266") ->
        MultisimMappedSpec(MultisimComponentSupport.APPROXIMATED, "gate_xnor", pinNameMap = twoInMap, positionalPins = twoInPos, reason = "Logic gate mapped to 2-input XNOR gate (5V logic).")
      idBlob.contains("XOR") || idBlob.contains("74LS86") || idBlob.contains("4070") ->
        MultisimMappedSpec(MultisimComponentSupport.APPROXIMATED, "gate_xor", pinNameMap = twoInMap, positionalPins = twoInPos, reason = "Logic gate mapped to 2-input XOR gate (5V logic).")
      idBlob.contains("NAND") || idBlob.contains("74LS00") || idBlob.contains("7400") || idBlob.contains("4011") ->
        MultisimMappedSpec(MultisimComponentSupport.APPROXIMATED, "gate_nand", pinNameMap = twoInMap, positionalPins = twoInPos, reason = "Logic gate mapped to 2-input NAND gate (5V logic).")
      idBlob.contains("NOR") || idBlob.contains("74LS02") || idBlob.contains("7402") || idBlob.contains("4001") ->
        MultisimMappedSpec(MultisimComponentSupport.APPROXIMATED, "gate_nor", pinNameMap = twoInMap, positionalPins = twoInPos, reason = "Logic gate mapped to 2-input NOR gate (5V logic).")
      idBlob.contains("AND2") || idBlob.contains("AND_2") || idBlob.contains("74LS08") || idBlob.contains("7408") || idBlob.contains("4081") ->
        MultisimMappedSpec(MultisimComponentSupport.APPROXIMATED, "gate_and", pinNameMap = twoInMap, positionalPins = twoInPos, reason = "Logic gate mapped to 2-input AND gate (5V logic).")
      idBlob.contains("OR2") || idBlob.contains("OR_2") || idBlob.contains("74LS32") || idBlob.contains("7432") || idBlob.contains("4071") ->
        MultisimMappedSpec(MultisimComponentSupport.APPROXIMATED, "gate_or", pinNameMap = twoInMap, positionalPins = twoInPos, reason = "Logic gate mapped to 2-input OR gate (5V logic).")
      idBlob.contains("74HC14") || idBlob.contains("74LS14") || idBlob.contains("SCHMITT") ->
        MultisimMappedSpec(
          MultisimComponentSupport.APPROXIMATED,
          "schmitt_inverter",
          pinNameMap = mapOf("A" to "a", "IN" to "a", "1" to "a", "Y" to "y", "OUT" to "y", "2" to "y"),
          positionalPins = listOf("a", "y"),
          reason = "Schmitt inverter mapped to 74HC14 hysteretic inverter (5V logic).",
        )
      idBlob.contains("INVERTER") || idBlob.contains("GATE_NOT") || idBlob.contains("74LS04") || idBlob.contains("7404") || idBlob.contains("4049") ->
        MultisimMappedSpec(
          MultisimComponentSupport.APPROXIMATED,
          "gate_not",
          pinNameMap = mapOf("A" to "a", "IN" to "a", "1" to "a", "Y" to "y", "OUT" to "y", "2" to "y"),
          positionalPins = listOf("a", "y"),
          reason = "Logic inverter mapped to NOT gate (5V logic).",
        )
      idBlob.contains("BUFFER") || idBlob.contains("74LS07") ->
        MultisimMappedSpec(
          MultisimComponentSupport.APPROXIMATED,
          "gate_buffer",
          pinNameMap = mapOf("A" to "a", "IN" to "a", "1" to "a", "Y" to "y", "OUT" to "y", "2" to "y"),
          positionalPins = listOf("a", "y"),
          reason = "Digital buffer mapped to Buffer gate (5V logic).",
        )
      else -> null
    }
  }

  fun parseNumericOrNull(raw: String): Double? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    SpiceCodec.evalSpiceValue(clean)?.let { if (it.isFinite()) return it }
    val tokenMatch = Regex("""([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?\s*(?:meg|t|g|k|m|u|µ|n|p|f|r)?)\s*(?:ohms?|Ω|v|volts?|a|amps?|f|farads?|h|henrys?|hz)?""", RegexOption.IGNORE_CASE)
      .find(clean)
      ?.groupValues
      ?.getOrNull(1)
      ?.replace(" ", "")
      ?: return null
    return SpiceCodec.evalSpiceValue(tokenMatch)?.takeIf { it.isFinite() }
  }

  private fun extractVoltageParam(raw: String, defaultVolts: Double): Double {
    val vMatch = Regex("""([+-]?\d+(?:\.\d+)?)\s*(?:mV|kV|V)\b""", RegexOption.IGNORE_CASE).find(raw)
    if (vMatch != null) {
      val num = vMatch.value.replace(" ", "")
      SpiceCodec.evalSpiceValue(num)?.takeIf { it.isFinite() }?.let { return it.coerceIn(-1000.0, 1000.0) }
    }
    return parseNumericOrNull(raw)?.takeIf { it in -1000.0..1000.0 } ?: defaultVolts
  }

  private fun extractFrequencyParam(raw: String, defaultHz: Double): Double {
    val fMatch = Regex("""(\d+(?:\.\d+)?)\s*(?:MHz|kHz|Hz)\b""", RegexOption.IGNORE_CASE).find(raw)
    if (fMatch != null) {
      val num = fMatch.value.replace(" ", "")
      SpiceCodec.evalSpiceValue(num)?.takeIf { it.isFinite() && it > 0.0 }?.let { return it.coerceIn(0.1, 1e9) }
    }
    return defaultHz
  }

  private fun parseGeneratorParams(raw: String): Map<String, String> {
    val amp = extractVoltageParam(raw, 5.0).coerceIn(0.1, 100.0)
    val freq = extractFrequencyParam(raw, 1000.0)
    val wave =
      when {
        raw.contains("SQUARE", ignoreCase = true) -> "Square"
        raw.contains("TRI", ignoreCase = true) -> "Triangle"
        raw.contains("SAW", ignoreCase = true) -> "Sawtooth"
        else -> "Sine"
      }
    return mapOf(
      "amplitude" to formatScalar(amp),
      "frequency" to formatScalar(freq),
      "waveform" to wave,
    )
  }

  private fun formatScalar(v: Double): String =
    if (v == kotlin.math.floor(v) && kotlin.math.abs(v) < 1e9) v.toLong().toString()
    else String.format(Locale.US, "%.6g", v)
}
