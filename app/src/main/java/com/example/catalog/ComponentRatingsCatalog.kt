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
  val thermalResistanceCPerW: Double? = null,
  val maxJunctionTempC: Double? = null,
  val thermalBasis: String = "",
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
        // Typical axial film resistor RthetaJA scales inversely with body wattage (~250 C/W for 1/4W, ~150 C/W for 1/2W, ~100 C/W for 1W)
        val rTheta = (62.5 / pMax.coerceAtLeast(0.125)).coerceIn(25.0, 400.0)
        ComponentElectricalRating(
          maxPowerWatts = pMax,
          maxVoltageVolts = 250.0,
          thermalResistanceCPerW = rTheta,
          maxJunctionTempC = 155.0,
          thermalBasis = "Estimated axial film RθJA ≈ ${rTheta.toInt()} °C/W (max 155 °C surface)",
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
          thermalResistanceCPerW = 200.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated TO-92 RθJA ≈ 200 °C/W (Tj max 150 °C)",
          ratingSource = "TO-92 BJT (40V Vce / 5V Vebo / 600mA Ic / 625mW Pd)",
        )
      "nmos", "pmos" ->
        ComponentElectricalRating(
          maxVoltageVolts = 55.0,
          maxGateSourceVolts = 20.0,
          maxCurrentAmps = 10.0,
          maxPowerWatts = 2.0,
          thermalResistanceCPerW = 62.5,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated TO-220 unheatsinked RθJA ≈ 62.5 °C/W (Tj max 150 °C)",
          ratingSource = "Power MOSFET (55V Vds / ±20V Vgs / 2W unheatsinked)",
        )
      "vreg_7805" ->
        ComponentElectricalRating(
          maxVoltageVolts = 35.0,
          maxCurrentAmps = 1.0,
          maxPowerWatts = 2.0,
          thermalResistanceCPerW = 65.0,
          maxJunctionTempC = 125.0,
          thermalBasis = "Estimated TO-220 unheatsinked RθJA ≈ 65 °C/W (Tj max 125 °C)",
          ratingSource = "LM78xx Linear Regulator (35V Vin / 1A / 2W without heatsink)",
        )
      "vreg_lm317" ->
        ComponentElectricalRating(
          maxVoltageVolts = 40.0,
          maxCurrentAmps = 1.5,
          maxPowerWatts = 2.0,
          thermalResistanceCPerW = 65.0,
          maxJunctionTempC = 125.0,
          thermalBasis = "Estimated TO-220 unheatsinked RθJA ≈ 65 °C/W (Tj max 125 °C)",
          ratingSource = "LM317 Adjustable Regulator (40V Vin-Vout / 1.5A / 2W ambient)",
        )
      "opamp" ->
        ComponentElectricalRating(
          maxVoltageVolts = 32.0,
          maxCurrentAmps = 0.04,
          maxPowerWatts = 0.5,
          thermalResistanceCPerW = 125.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated DIP-8 RθJA ≈ 125 °C/W (Tj max 150 °C)",
          ratingSource = "Op-Amp (32V total supply / 40mA output / 500mW)",
        )
      "comparator" ->
        ComponentElectricalRating(
          maxVoltageVolts = 36.0,
          maxCurrentAmps = 0.02,
          maxPowerWatts = 0.57,
          thermalResistanceCPerW = 125.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated DIP-8 RθJA ≈ 125 °C/W (Tj max 150 °C)",
          ratingSource = "LM393 Open-Collector Comparator (36V supply / 20mA sink / 570mW)",
        )
      "timer_555" ->
        ComponentElectricalRating(
          maxVoltageVolts = 16.0,
          maxCurrentAmps = 0.2,
          maxPowerWatts = 0.6,
          thermalResistanceCPerW = 115.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated DIP-8 RθJA ≈ 115 °C/W (Tj max 150 °C)",
          ratingSource = "NE555 Timer IC (16V Vcc / 200mA out / 600mW)",
        )
      "vreg_7905" ->
        ComponentElectricalRating(
          maxVoltageVolts = 35.0,
          maxCurrentAmps = 1.0,
          maxPowerWatts = 2.0,
          thermalResistanceCPerW = 65.0,
          maxJunctionTempC = 125.0,
          thermalBasis = "Estimated TO-220 unheatsinked RθJA ≈ 65 °C/W (Tj max 125 °C)",
          ratingSource = "LM79xx Negative Linear Regulator (-35V Vin / 1A / 2W unheatsinked)",
        )
      "tl431" ->
        ComponentElectricalRating(
          maxVoltageVolts = 36.0,
          maxCurrentAmps = 0.1,
          maxPowerWatts = 0.77,
          thermalResistanceCPerW = 140.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated TO-92 RθJA ≈ 140 °C/W (Tj max 150 °C)",
          ratingSource = "TL431 Precision Shunt Reference (36V Vka / 100mA / 770mW)",
        )
      "ina_amp" ->
        ComponentElectricalRating(
          maxVoltageVolts = 36.0,
          maxCurrentAmps = 0.025,
          maxPowerWatts = 0.6,
          thermalResistanceCPerW = 110.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated DIP-8 RθJA ≈ 110 °C/W (Tj max 150 °C)",
          ratingSource = "INA128 Instrumentation Amplifier (±18V total / 25mA / 600mW)",
        )
      "tvs_diode" ->
        ComponentElectricalRating(
          maxVoltageVolts = 400.0,
          maxCurrentAmps = 20.0,
          maxPowerWatts = 5.0,
          thermalResistanceCPerW = 75.0,
          maxJunctionTempC = 175.0,
          thermalBasis = "Estimated SMB/DO-214AA RθJA ≈ 75 °C/W (Tj max 175 °C)",
          ratingSource = "SMBJ Series TVS Diode (600W peak pulse / 5W steady)",
        )
      "varistor" ->
        ComponentElectricalRating(
          maxVoltageVolts = 600.0,
          maxCurrentAmps = 25.0,
          maxPowerWatts = 1.0,
          thermalResistanceCPerW = 90.0,
          maxJunctionTempC = 125.0,
          thermalBasis = "Estimated 10mm Disc MOV RθJA ≈ 90 °C/W (125 °C max)",
          ratingSource = "10D Metal-Oxide Varistor (1W continuous steady-state)",
        )
      "polyfuse" ->
        ComponentElectricalRating(
          maxVoltageVolts = 60.0,
          maxCurrentAmps = 20.0,
          maxPowerWatts = 1.2,
          thermalResistanceCPerW = 85.0,
          maxJunctionTempC = 125.0,
          thermalBasis = "Estimated Radial PTC Polyfuse RθJA ≈ 85 °C/W (trip 125 °C)",
          ratingSource = "RXEF/MF-R Radial PTC Resettable Fuse (60V / 1.2W)",
        )
      "crystal" ->
        ComponentElectricalRating(
          maxVoltageVolts = 15.0,
          maxCurrentAmps = 0.015,
          maxPowerWatts = 0.001,
          thermalResistanceCPerW = 150.0,
          maxJunctionTempC = 85.0,
          thermalBasis = "HC-49 Quartz Resonator (1mW max drive level)",
          ratingSource = "HC-49S Quartz Crystal (1mW max drive level)",
        )
      "varactor_diode" ->
        ComponentElectricalRating(
          maxVoltageVolts = 30.0,
          maxCurrentAmps = 0.02,
          maxPowerWatts = 0.25,
          thermalResistanceCPerW = 200.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "SOD-323 RF Varactor RθJA ≈ 200 °C/W",
          ratingSource = "BB910/SMV Series Varactor (30V Vr / 250mW)",
        )
      "pjfet" ->
        ComponentElectricalRating(
          maxVoltageVolts = 30.0,
          maxGateSourceVolts = 30.0,
          maxCurrentAmps = 0.05,
          maxPowerWatts = 0.35,
          thermalResistanceCPerW = 200.0,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated TO-92 RθJA ≈ 200 °C/W (Tj max 150 °C)",
          ratingSource = "J175/J177 P-Channel JFET (30V Vds / 50mA / 350mW)",
        )
      "darlington_npn" ->
        ComponentElectricalRating(
          maxVoltageVolts = 60.0,
          maxCurrentAmps = 5.0,
          maxPowerWatts = 2.0,
          thermalResistanceCPerW = 62.5,
          maxJunctionTempC = 150.0,
          thermalBasis = "Estimated TO-220 unheatsinked RθJA ≈ 62.5 °C/W (Tj max 150 °C)",
          ratingSource = "TIP120 NPN Darlington (60V Vce / 5A / 2W ambient)",
        )
      "phototransistor" ->
        ComponentElectricalRating(
          maxVoltageVolts = 30.0,
          maxCurrentAmps = 0.05,
          maxPowerWatts = 0.15,
          thermalResistanceCPerW = 220.0,
          maxJunctionTempC = 100.0,
          thermalBasis = "Estimated T-1 3/4 optical package RθJA ≈ 220 °C/W",
          ratingSource = "L-53P3C NPN Phototransistor (30V Vce / 50mA / 150mW)",
        )
      "rgb_led" ->
        ComponentElectricalRating(
          maxVoltageVolts = 5.0,
          maxCurrentAmps = 0.03,
          maxPowerWatts = 0.25,
          thermalResistanceCPerW = 180.0,
          maxJunctionTempC = 100.0,
          thermalBasis = "5mm RGB LED total package power ≤ 250 mW",
          ratingSource = "Common-Cathode 5mm RGB LED (30mA/ch / 250mW total)",
        )
      "ssr_relay" ->
        ComponentElectricalRating(
          maxVoltageVolts = 60.0,
          maxCurrentAmps = 2.0,
          maxPowerWatts = 1.5,
          thermalResistanceCPerW = 75.0,
          maxJunctionTempC = 125.0,
          thermalBasis = "Estimated DIP-4 PhotoMOS SSR RθJA ≈ 75 °C/W",
          ratingSource = "CPC1017N/PhotoMOS SSR (60V load / 2A / 1.5W)",
        )
      else -> null
    }
  }
}
