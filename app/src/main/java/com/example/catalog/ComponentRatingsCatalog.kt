package com.example.catalog

import com.example.model.PlacedComponent
import com.example.model.UnitFormatter

/**
 * Authentic nominal device ratings derived from standard engineering datasheets or component parameters.
 * Any dimension without an unambiguous physical rating is intentionally left `null` (unknown)
 * rather than invented.
 */
data class ComponentElectricalRating(
  val maxPowerWatts: Double? = null,
  val maxVoltageVolts: Double? = null,
  val maxCurrentAmps: Double? = null,
  val maxReverseVoltageVolts: Double? = null,
  val maxForwardCurrentAmps: Double? = null,
  val maxGateSourceVolts: Double? = null,
  val maxBaseEmitterReverseVolts: Double? = null,
  val isPolarized: Boolean = false,
  val positivePinId: String? = null,
  val negativePinId: String? = null,
  val ratingSource: String = "",
) {
  val hasAnyKnownRating: Boolean
    get() =
      maxPowerWatts != null ||
        maxVoltageVolts != null ||
        maxCurrentAmps != null ||
        maxReverseVoltageVolts != null ||
        maxForwardCurrentAmps != null ||
        maxGateSourceVolts != null ||
        maxBaseEmitterReverseVolts != null ||
        isPolarized
}

object ComponentRatingsCatalog {
  fun ratingFor(comp: PlacedComponent): ComponentElectricalRating? {
    val def = ComponentCatalog.find(comp.typeId) ?: return null
    return when (comp.typeId) {
      "resistor" -> {
        val pMax = UnitFormatter.getDouble(def, comp.params, "powerRating").takeIf { it > 0.0 } ?: 0.25
        ComponentElectricalRating(
          maxPowerWatts = pMax,
          maxVoltageVolts = 250.0,
          ratingSource = "IEC 60115 Film Resistor (${UnitFormatter.formatSI(pMax, "W")} / 250V)",
        )
      }
      "variable_resistor", "potentiometer", "trimmer" ->
        ComponentElectricalRating(
          maxPowerWatts = 0.2,
          maxVoltageVolts = 200.0,
          ratingSource = "Assumed nominal default: Carbon Potentiometer (0.2W / 200V)",
        )
      "thermistor_ntc", "thermistor_ptc", "ldr" ->
        ComponentElectricalRating(
          maxPowerWatts = 0.25,
          maxVoltageVolts = 150.0,
          ratingSource = "Assumed nominal default: Disc Sensor (0.25W / 150V)",
        )
      "capacitor" ->
        ComponentElectricalRating(
          maxVoltageVolts = 50.0,
          ratingSource = "Assumed nominal default: Film/Ceramic Cap (50V)",
        )
      "capacitor_ceramic" ->
        ComponentElectricalRating(
          maxVoltageVolts = 50.0,
          ratingSource = "Assumed nominal default: MLCC Class-2 (50V DCWV)",
        )
      "capacitor_film" ->
        ComponentElectricalRating(
          maxVoltageVolts = 100.0,
          ratingSource = "Assumed nominal default: Polyester/PP Film (100V)",
        )
      "capacitor_variable" ->
        ComponentElectricalRating(
          maxVoltageVolts = 100.0,
          ratingSource = "Assumed nominal default: Air/Film Trimmer Cap (100V)",
        )
      "capacitor_electrolytic" -> {
        val vRated = UnitFormatter.getDouble(def, comp.params, "ratedVoltage").takeIf { it > 0.0 } ?: 25.0
        ComponentElectricalRating(
          maxVoltageVolts = vRated,
          maxReverseVoltageVolts = 0.5,
          isPolarized = true,
          positivePinId = "p1",
          negativePinId = "p2",
          ratingSource = "Polarized Aluminum Electrolytic (${UnitFormatter.formatSI(vRated, "V")}, 0.5V max rev)",
        )
      }
      "inductor" ->
        ComponentElectricalRating(
          maxCurrentAmps = 1.0,
          maxPowerWatts = 0.5,
          ratingSource = "Assumed nominal default: Choke Inductor (1.0A / 0.5W)",
        )
      "ferrite_bead" ->
        ComponentElectricalRating(
          maxCurrentAmps = 1.5,
          ratingSource = "Assumed nominal default: SMD Ferrite Bead (1.5A DC)",
        )
      "fuse", "circuit_breaker" -> {
        val iTrip = UnitFormatter.getDouble(def, comp.params, "ratedCurrent").takeIf { it > 0.0 } ?: 0.5
        ComponentElectricalRating(
          maxCurrentAmps = iTrip,
          ratingSource = "Overcurrent Trip Threshold (${UnitFormatter.formatSI(iTrip, "A")})",
        )
      }
      "diode" ->
        ComponentElectricalRating(
          maxForwardCurrentAmps = 0.2,
          maxReverseVoltageVolts = 75.0,
          maxPowerWatts = 0.5,
          isPolarized = true,
          positivePinId = "anode",
          negativePinId = "cathode",
          ratingSource = "1N4148 Small-Signal Diode (200mA / 75V / 500mW)",
        )
      "rectifier_diode" ->
        ComponentElectricalRating(
          maxForwardCurrentAmps = 1.0,
          maxReverseVoltageVolts = 1000.0,
          maxPowerWatts = 1.2,
          isPolarized = true,
          positivePinId = "anode",
          negativePinId = "cathode",
          ratingSource = "1N4007 Power Rectifier (1.0A / 1000V)",
        )
      "schottky_diode" ->
        ComponentElectricalRating(
          maxForwardCurrentAmps = 1.0,
          maxReverseVoltageVolts = 40.0,
          maxPowerWatts = 0.6,
          isPolarized = true,
          positivePinId = "anode",
          negativePinId = "cathode",
          ratingSource = "1N5819 Schottky Barrier (1.0A / 40V)",
        )
      "zener_diode" -> {
        val vz = UnitFormatter.getDouble(def, comp.params, "zenerVoltage").takeIf { it > 0.0 } ?: 5.1
        val pdMax = 0.5
        val izMax = (pdMax / vz).coerceAtLeast(0.005)
        ComponentElectricalRating(
          maxPowerWatts = pdMax,
          maxForwardCurrentAmps = 0.25,
          maxReverseVoltageVolts = vz,
          isPolarized = true,
          positivePinId = "anode",
          negativePinId = "cathode",
          ratingSource =
            "500mW Zener Diode (Vz=${UnitFormatter.formatSI(vz, "V")}, Iz_max≈${UnitFormatter.formatSI(izMax, "A")})",
        )
      }
      "led" -> {
        val iNom = UnitFormatter.getDouble(def, comp.params, "ratedCurrent").takeIf { it > 0.0 } ?: 0.02
        val vf = UnitFormatter.getDouble(def, comp.params, "forwardVoltage").takeIf { it > 0.0 } ?: 2.0
        val iMax = iNom * 1.25
        ComponentElectricalRating(
          maxForwardCurrentAmps = iMax,
          maxReverseVoltageVolts = 5.0,
          maxPowerWatts = iMax * vf,
          isPolarized = true,
          positivePinId = "anode",
          negativePinId = "cathode",
          ratingSource =
            "Indicator LED (${UnitFormatter.formatSI(iNom, "A")} nom, ${UnitFormatter.formatSI(iMax, "A")} peak If / ${UnitFormatter.formatSI(vf, "V")} Vf / 5V VR)",
        )
      }
      "npn_bjt", "pnp_bjt" ->
        ComponentElectricalRating(
          maxVoltageVolts = 40.0,
          maxBaseEmitterReverseVolts = 5.0,
          maxCurrentAmps = 0.6,
          maxPowerWatts = 0.625,
          ratingSource = "TO-92 BJT (40V Vce / 5V Vebo / 600mA Ic / 625mW Pd)",
        )
      "nmos", "pmos" ->
        ComponentElectricalRating(
          maxVoltageVolts = 55.0,
          maxGateSourceVolts = 20.0,
          maxCurrentAmps = 10.0,
          maxPowerWatts = 2.0,
          ratingSource = "Power MOSFET (55V Vds / ±20V Vgs / 2W unheatsinked)",
        )
      "vreg_7805" ->
        ComponentElectricalRating(
          maxVoltageVolts = 35.0,
          maxCurrentAmps = 1.0,
          maxPowerWatts = 2.0,
          ratingSource = "LM78xx Linear Regulator (35V Vin / 1A / 2W without heatsink)",
        )
      "vreg_lm317" ->
        ComponentElectricalRating(
          maxVoltageVolts = 40.0,
          maxCurrentAmps = 1.5,
          maxPowerWatts = 2.0,
          ratingSource = "LM317 Adjustable Regulator (40V Vin-Vout / 1.5A / 2W ambient)",
        )
      "opamp" ->
        ComponentElectricalRating(
          maxVoltageVolts = 32.0,
          maxCurrentAmps = 0.04,
          maxPowerWatts = 0.5,
          ratingSource = "Op-Amp (32V total supply / 40mA output / 500mW)",
        )
      "comparator" ->
        ComponentElectricalRating(
          maxVoltageVolts = 36.0,
          maxCurrentAmps = 0.02,
          maxPowerWatts = 0.57,
          ratingSource = "LM393 Open-Collector Comparator (36V supply / 20mA sink / 570mW)",
        )
      "timer_555" ->
        ComponentElectricalRating(
          maxVoltageVolts = 16.0,
          maxCurrentAmps = 0.2,
          maxPowerWatts = 0.6,
          ratingSource = "NE555 Timer IC (16V Vcc / 200mA out / 600mW)",
        )
      else -> null
    }
  }
}
