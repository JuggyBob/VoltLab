package com.example.catalog

import com.example.model.ComponentCategory
import com.example.model.ComponentDefinition
import com.example.model.EducationalInfo
import com.example.model.FormulaEntry
import com.example.model.ParamDefinition
import com.example.model.ParamType
import com.example.model.PinDefinition
import com.example.model.SimulationFidelity

object SemiconductorCatalog {
  private val diodePins =
    listOf(
      PinDefinition("anode", "A", -2f, 0f),
      PinDefinition("cathode", "K", 2f, 0f),
    )

  private val bjtPins =
    listOf(
      PinDefinition("b", "B", -2f, 0f),
      PinDefinition("c", "C", 1f, -2f),
      PinDefinition("e", "E", 1f, 2f),
    )

  private val mosfetPins =
    listOf(
      PinDefinition("g", "G", -2f, 0f),
      PinDefinition("d", "D", 1f, -2f),
      PinDefinition("s", "S", 1f, 2f),
    )

  private fun diodeInfo(name: String, vf: String, extra: String) =
    EducationalInfo(
      purpose = "Allows current to flow easily from Anode (A) to Cathode (K) while blocking reverse flow. $extra",
      operatingPrinciple = "A PN junction forms a depletion barrier; forward bias > $vf lowers the barrier and conducts exponentially.",
      characteristics =
        listOf(
          "Nominal forward drop ≈ $vf",
          "Exponential Shockley I–V curve",
          "Reverse blocking up to breakdown voltage",
        ),
      applications = listOf("Rectification", "Reverse polarity protection", "Flyback clamping", "Signal demodulation"),
      advantagesAndLimitations = "Fast and solid-state; introduces a forward voltage drop power loss P = Vf·I.",
      equations =
        listOf(
          FormulaEntry("Shockley Diode Equation", "I = Is · (exp(Vd / (n·Vt)) - 1)", "Vt ≈ 25.85 mV at 300 K."),
        ),
      practicalExample = "With 5 V DC and a 1N4148 diode in series with 1 kΩ, output voltage is ~4.3 V and current is ~4.3 mA.",
    )

  val items: List<ComponentDefinition> =
    listOf(
      ComponentDefinition(
        typeId = "diode",
        name = "Standard Diode (1N4148)",
        defaultPrefix = "D",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Fast switching silicon PN junction diode modeled with Shockley exponential I–V.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = diodePins,
        params =
          listOf(
            ParamDefinition("forwardVoltage", "Forward Drop Vf", ParamType.DOUBLE, "0.7", "V", 0.1, 3.0),
            ParamDefinition("saturationCurrent", "Is", ParamType.DOUBLE, "2.5e-9", "A", 1e-15, 1e-3),
            ParamDefinition("ideality", "Ideality (n)", ParamType.DOUBLE, "1.8", "", 1.0, 3.0),
          ),
        educationalInfo = diodeInfo("1N4148", "0.7 V", "Ideal for high-speed signal switching."),
      ),
      ComponentDefinition(
        typeId = "rectifier_diode",
        name = "Rectifier Diode (1N4007)",
        defaultPrefix = "D",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "High-current 1 A / 1000 V silicon power rectifier diode.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = diodePins,
        params =
          listOf(
            ParamDefinition("forwardVoltage", "Forward Drop Vf", ParamType.DOUBLE, "0.75", "V", 0.2, 2.0),
            ParamDefinition("saturationCurrent", "Is", ParamType.DOUBLE, "1e-8", "A", 1e-14, 1e-3),
            ParamDefinition("ideality", "Ideality (n)", ParamType.DOUBLE, "1.9", "", 1.0, 3.0),
          ),
        educationalInfo = diodeInfo("1N4007", "0.75 V", "Designed for AC-to-DC mains power rectification."),
      ),
      ComponentDefinition(
        typeId = "schottky_diode",
        name = "Schottky Diode (1N5819)",
        defaultPrefix = "SD",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Metal–semiconductor barrier diode with ultra-low ~0.3 V forward drop.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = diodePins,
        params =
          listOf(
            ParamDefinition("forwardVoltage", "Forward Drop Vf", ParamType.DOUBLE, "0.32", "V", 0.15, 0.8),
            ParamDefinition("saturationCurrent", "Is", ParamType.DOUBLE, "1e-5", "A", 1e-10, 1e-2),
            ParamDefinition("ideality", "Ideality (n)", ParamType.DOUBLE, "1.1", "", 1.0, 2.0),
          ),
        educationalInfo = diodeInfo("Schottky", "0.3 V", "Zero reverse-recovery delay for switching converters."),
      ),
      ComponentDefinition(
        typeId = "zener_diode",
        name = "Zener Diode",
        defaultPrefix = "ZD",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Voltage-regulating diode engineered to conduct reliably at reverse breakdown Vz.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = diodePins,
        params =
          listOf(
            ParamDefinition("zenerVoltage", "Zener Voltage Vz", ParamType.DOUBLE, "5.1", "V", 1.8, 100.0),
            ParamDefinition("forwardVoltage", "Forward Drop Vf", ParamType.DOUBLE, "0.7", "V", 0.2, 2.0),
            ParamDefinition("zenerResistance", "Dynamic Impedance Rz", ParamType.DOUBLE, "8.0", "Ω", 0.5, 500.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Clamps and regulates a reference voltage by operating in reverse breakdown.",
            operatingPrinciple = "Forward biased like a normal diode (0.7 V), but in reverse clamps voltage tightly near Vz.",
            characteristics = listOf("Sharp reverse avalanche/Zener knee at Vz", "Requires series current-limiting resistor"),
            applications = listOf("Shunt voltage regulators", "Overvoltage ESD clamping", "Voltage references"),
            advantagesAndLimitations = "Simple regulator; inefficient for high load currents compared to linear/buck ICs.",
            equations = listOf(FormulaEntry("Series Resistor", "R_s = (V_in - V_z) / (I_z + I_load)", "Ensure Iz ≥ 5 mA for regulation.")),
            practicalExample = "A 5.1 V Zener with a 220 Ω resistor from 9 V holds ~5.1 V across the load.",
          ),
      ),
      ComponentDefinition(
        typeId = "led",
        name = "LED",
        defaultPrefix = "LED",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Light-Emitting Diode whose brightness scales dynamically with forward current.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = diodePins,
        params =
          listOf(
            ParamDefinition("color", "Color", ParamType.CHOICE, "Red", choices = listOf("Red", "Green", "Blue", "Yellow", "White")),
            ParamDefinition("forwardVoltage", "Forward Voltage Vf", ParamType.DOUBLE, "2.0", "V", 1.2, 4.5),
            ParamDefinition("ratedCurrent", "Nominal Current", ParamType.DOUBLE, "0.02", "A", 0.001, 0.5),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Emits visible light proportional to forward current through electroluminescence.",
            operatingPrinciple = "Electrons recombine with holes across a direct-bandgap semiconductor, releasing photons of wavelength set by bandgap energy.",
            characteristics = listOf("Red ≈ 1.8–2.0 V, Green ≈ 2.2 V, Blue/White ≈ 3.0–3.3 V", "Must ALWAYS use a series resistor on stiff voltage sources"),
            applications = listOf("Status indicators", "Optoelectronic links", "7-segment displays & lighting"),
            advantagesAndLimitations = "High efficiency and long lifetime; damaged by excess current or reverse voltage > 5 V.",
            equations = listOf(FormulaEntry("Current Limiting", "R = (V_supply - V_f) / I_led", "Typically target 10–20 mA.")),
            practicalExample = "5 V source → 220 Ω → Red LED (Vf=2.0 V) yields I = 3.0 / 220 ≈ 13.6 mA (bright glow).",
          ),
      ),
      ComponentDefinition(
        typeId = "photodiode",
        name = "Photodiode",
        defaultPrefix = "PD",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Optical sensor diode generating photocurrent proportional to incident light lux.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = diodePins,
        params =
          listOf(
            ParamDefinition("lux", "Light Level", ParamType.DOUBLE, "500", "lux", 0.0, 100000.0),
            ParamDefinition("sensitivity", "Sensitivity", ParamType.DOUBLE, "2e-6", "A/lux", 1e-8, 1e-3),
          ),
        educationalInfo = diodeInfo("Photodiode", "0.65 V", "Generates reverse photocurrent proportional to illumination."),
      ),
      ComponentDefinition(
        typeId = "npn_bjt",
        name = "NPN Transistor (2N2222)",
        defaultPrefix = "Q",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "NPN Bipolar Junction Transistor for low-side switching and linear amplification.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = bjtPins,
        params =
          listOf(
            ParamDefinition("beta", "Current Gain (β / hFE)", ParamType.DOUBLE, "150", "", 10.0, 800.0),
            ParamDefinition("vbeOn", "Vbe(on)", ParamType.DOUBLE, "0.7", "V", 0.4, 1.0),
            ParamDefinition("isCurrent", "Saturation Is", ParamType.DOUBLE, "1e-14", "A", 1e-16, 1e-9),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Amplifies small base currents into large collector–emitter currents or acts as an electronic switch.",
            operatingPrinciple = "Forward-biasing the Base–Emitter junction (~0.7 V) injects carriers into the base, allowing β·Ib to flow from Collector to Emitter.",
            characteristics = listOf("Cutoff (Vbe < 0.5 V), Active (Ic = β·Ib), Saturation (Vce ≈ 0.2 V)", "Current-controlled device"),
            applications = listOf("Common-emitter voltage amplifiers", "Relay/LED/motor low-side drivers", "Differential pairs"),
            advantagesAndLimitations = "High transconductance and linear audio gain; draws continuous base current unlike MOSFETs.",
            equations =
              listOf(
                FormulaEntry("Active Collector Current", "I_C = β · I_B", "When Vce > Vce(sat)."),
                FormulaEntry("Emitter Current", "I_E = I_B + I_C = (β + 1) · I_B", "Kirchhoff current sum."),
              ),
            practicalExample = "Drive a 5 V relay coil from a 3.3 V GPIO through a 1 kΩ base resistor: Ib ≈ 2.6 mA saturates Q1.",
          ),
      ),
      ComponentDefinition(
        typeId = "pnp_bjt",
        name = "PNP Transistor (2N3906)",
        defaultPrefix = "Q",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "PNP Bipolar Junction Transistor for high-side switching and complementary stages.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = bjtPins,
        params =
          listOf(
            ParamDefinition("beta", "Current Gain (β)", ParamType.DOUBLE, "140", "", 10.0, 800.0),
            ParamDefinition("vbeOn", "Veb(on)", ParamType.DOUBLE, "0.7", "V", 0.4, 1.0),
            ParamDefinition("isCurrent", "Saturation Is", ParamType.DOUBLE, "1e-14", "A", 1e-16, 1e-9),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Complementary PNP transistor conducting from Emitter to Collector when Base is pulled ~0.7 V below Emitter.",
            operatingPrinciple = "Hole conduction dominates when Emitter is positive relative to Base.",
            characteristics = listOf("High-side switch topology", "Active when Ve > Vb + 0.7 V"),
            applications = listOf("Push-pull Class-AB output stages", "Current mirrors", "High-side load switching"),
            advantagesAndLimitations = "Pairs directly with NPN BJTs; base must reach near Vcc to turn off.",
            equations = listOf(FormulaEntry("Collector Current", "I_C = β · I_B (out of collector)", "Emitter sources Ie = Ib + Ic.")),
            practicalExample = "Emitter at +5 V; pulling Base to 0 V via 4.7 kΩ turns the load on.",
          ),
      ),
      ComponentDefinition(
        typeId = "nmos",
        name = "N-Channel MOSFET",
        defaultPrefix = "M",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Voltage-controlled enhancement N-MOSFET modeled with Shichman–Hodges equations.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = mosfetPins,
        params =
          listOf(
            ParamDefinition("vth", "Threshold Voltage Vth", ParamType.DOUBLE, "2.0", "V", 0.5, 6.0),
            ParamDefinition("kp", "Transconductance Kp", ParamType.DOUBLE, "0.25", "A/V²", 0.001, 20.0),
            ParamDefinition("rdsOn", "Min Rds(on)", ParamType.DOUBLE, "0.1", "Ω", 0.005, 100.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Ultra-efficient voltage-controlled switch and amplifier drawing near-zero steady-state gate current.",
            operatingPrinciple = "Positive Gate–Source voltage Vgs > Vth forms an inverted N-channel between Drain and Source.",
            characteristics = listOf("Insulated gate (~10¹² Ω DC impedance)", "Cutoff, Triode/Ohmic, and Saturation regions"),
            applications = listOf("PWM motor & LED dimming", "SMPS power stages", "CMOS logic inverters"),
            advantagesAndLimitations = "Very low conduction loss and zero DC gate drive current; sensitive to ESD on the gate. Note: this simplified Shichman–Hodges model omits the intrinsic body diode—always add an external flyback diode across inductive loads.",
            equations =
              listOf(
                FormulaEntry("Saturation Region", "I_D = ½ · K_p · (V_GS - V_th)²", "When V_DS ≥ V_GS - V_th."),
                FormulaEntry("Triode Region", "I_D = K_p · ((V_GS - V_th)·V_DS - ½·V_DS²)", "Low V_DS ohmic region."),
              ),
            practicalExample = "With Vth = 2.0 V, applying 5 V to Gate drives the MOSFET deep into low-Rds(on) conduction.",
          ),
      ),
      ComponentDefinition(
        typeId = "pmos",
        name = "P-Channel MOSFET",
        defaultPrefix = "M",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Voltage-controlled enhancement P-MOSFET for high-side switching.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = mosfetPins,
        params =
          listOf(
            ParamDefinition("vth", "Threshold |Vth|", ParamType.DOUBLE, "2.0", "V", 0.5, 6.0),
            ParamDefinition("kp", "Transconductance Kp", ParamType.DOUBLE, "0.18", "A/V²", 0.001, 20.0),
            ParamDefinition("rdsOn", "Min Rds(on)", ParamType.DOUBLE, "0.15", "Ω", 0.005, 100.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "High-side voltage-controlled switch conducting when Gate is pulled below Source by |Vth|.",
            operatingPrinciple = "Negative Vgs induces a P-type conductive channel from Source to Drain.",
            characteristics = listOf("Turns ON when V_S - V_G > |Vth|", "Complements N-MOSFET in CMOS"),
            applications = listOf("Reverse-polarity protection", "High-side battery switching", "CMOS gates"),
            advantagesAndLimitations = "Slightly higher Rds(on) than equivalent N-MOSFETs due to lower hole mobility. Note: this simplified Shichman–Hodges model omits the intrinsic body diode—add an external flyback diode across inductive loads.",
            equations = listOf(FormulaEntry("Conduction Condition", "V_SG > |V_th|", "Source at positive rail, Drain to load.")),
            practicalExample = "Tie Source to +12 V; pulling Gate to 0 V switches the load fully on.",
          ),
      ),
      ComponentDefinition(
        typeId = "jfet_n",
        name = "N-Channel JFET",
        defaultPrefix = "J",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Depletion-mode Junction FET for low-noise analog preamps and current limiters.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = mosfetPins,
        params =
          listOf(
            ParamDefinition("idss", "Idss", ParamType.DOUBLE, "0.01", "A", 0.0005, 0.2),
            ParamDefinition("vp", "Pinch-off |Vp|", ParamType.DOUBLE, "3.0", "V", 0.5, 10.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Normally-on transistor pinched off by reverse-biasing the Gate relative to Source.",
            operatingPrinciple = "Conducting channel narrows as depletion region widens under negative Vgs.",
            characteristics = listOf("Conducts Idss at Vgs = 0 V", "Low 1/f flicker noise"),
            applications = listOf("Guitar & microphone preamps", "Constant-current diodes"),
            advantagesAndLimitations = "Extremely low audio noise; limited to small-signal powers.",
            equations = listOf(FormulaEntry("Shockley JFET Law", "I_D = I_DSS · (1 - V_GS / V_P)²", "Valid for V_P ≤ V_GS ≤ 0.")),
            practicalExample = "Short Gate to Source to form a ~10 mA constant-current regulator.",
          ),
      ),
      ComponentDefinition(
        typeId = "igbt",
        name = "IGBT",
        defaultPrefix = "IG",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Insulated-Gate Bipolar Transistor combining MOSFET gate drive with high-current BJT output.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("g", "G", -2f, 0f),
            PinDefinition("c", "C", 1f, -2f),
            PinDefinition("e", "E", 1f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("vth", "Gate Threshold Vge(th)", ParamType.DOUBLE, "4.0", "V", 1.0, 8.0),
            ParamDefinition("vceSat", "Vce(sat)", ParamType.DOUBLE, "1.5", "V", 0.5, 4.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Switches high voltages and currents efficiently in inverters, induction heaters, and EV drives.",
            operatingPrinciple = "MOSFET input gate drives an internal bipolar conductivity-modulated output stage.",
            characteristics = listOf("Voltage-controlled gate", "Low saturation drop at high current"),
            applications = listOf("Motor VFDs", "Solar inverters", "Welding & induction power"),
            advantagesAndLimitations = "Handles kilowatts; slower turn-off tail current than pure MOSFETs.",
            equations = listOf(FormulaEntry("Conduction Loss", "P_cond ≈ V_CE(sat) · I_C", "Linear drop rather than I²R.")),
            practicalExample = "Drive the gate with +12 V to switch high-voltage DC bus loads.",
          ),
      ),
      ComponentDefinition(
        typeId = "scr",
        name = "SCR (Thyristor)",
        defaultPrefix = "SCR",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Silicon-Controlled Rectifier that latches ON when triggered at the Gate until current drops below holding threshold.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("anode", "A", -2f, 0f),
            PinDefinition("cathode", "K", 2f, 0f),
            PinDefinition("gate", "G", 0f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("triggerV", "Gate Trigger Vgt", ParamType.DOUBLE, "0.8", "V", 0.4, 3.0),
            ParamDefinition("holdCurrent", "Holding Current Ih", ParamType.DOUBLE, "0.005", "A", 0.0005, 0.2),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Latching unidirectional power switch used in phase-control dimmers and crowbar protection.",
            operatingPrinciple = "Regenerative PNPN feedback latches conduction once Gate triggers until Anode current drops below Ih.",
            characteristics = listOf("Latches ON after pulse trigger", "Turns OFF naturally at AC zero-crossing"),
            applications = listOf("Overvoltage crowbar circuits", "Controlled DC rectifiers"),
            advantagesAndLimitations = "Handles huge surge currents; cannot be turned off by gate in DC circuits.",
            equations = listOf(FormulaEntry("Latch Condition", "Trigger if V_GK > V_gt and V_AK > 0.7 V", "Remains ON while I_A > I_h.")),
            practicalExample = "In a DC circuit, pulse the Gate briefly to latch a lamp ON until supply is interrupted.",
          ),
      ),
      ComponentDefinition(
        typeId = "triac",
        name = "TRIAC",
        defaultPrefix = "TR",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Bidirectional AC thyristor switch for AC dimmers and motor speed control.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("mt1", "MT1", -2f, 0f),
            PinDefinition("mt2", "MT2", 2f, 0f),
            PinDefinition("gate", "G", 0f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("triggerV", "Gate Trigger Vgt", ParamType.DOUBLE, "1.2", "V", 0.4, 5.0),
            ParamDefinition("holdCurrent", "Holding Current", ParamType.DOUBLE, "0.005", "A", 0.0005, 0.2),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Conducts AC current in both directions once triggered by a gate pulse.",
            operatingPrinciple = "Anti-parallel thyristor structure triggers in positive or negative AC half-cycles.",
            characteristics = listOf("Bidirectional AC conduction", "Resets each AC zero-crossing"),
            applications = listOf("AC light dimmers", "Solid-state relays", "AC fan speed controllers"),
            advantagesAndLimitations = "Compact single-device AC phase control; needs snubber for inductive loads.",
            equations = listOf(FormulaEntry("Phase Control Power", "P ∝ ½ · (π - α + ½ sin(2α)) / π", "α is firing angle.")),
            practicalExample = "Pair with a DIAC and RC phase-shift network to dim an AC lamp.",
          ),
      ),
      ComponentDefinition(
        typeId = "diac",
        name = "DIAC",
        defaultPrefix = "DC",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Bidirectional trigger diode that breaks over symmetrically at ±Vbo (~32 V).",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins =
          listOf(
            PinDefinition("p1", "1", -2f, 0f),
            PinDefinition("p2", "2", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("breakoverV", "Breakover Voltage Vbo", ParamType.DOUBLE, "32.0", "V", 5.0, 100.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Provides a sharp bidirectional trigger pulse once capacitor voltage reaches ±Vbo.",
            operatingPrinciple = "Symmetrical avalanche breakdown exhibits negative differential resistance above Vbo.",
            characteristics = listOf("Non-polarized bidirectional threshold", "Clean snap-on pulse"),
            applications = listOf("TRIAC gate triggering", "Relaxation oscillators"),
            advantagesAndLimitations = "Eliminates hysteresis asymmetry in AC dimmer circuits.",
            equations = listOf(FormulaEntry("Breakover", "Conducts sharply when |V| ≥ V_bo", "Symmetrical AC trigger.")),
            practicalExample = "Charge a 100 nF capacitor through a pot until it hits 32 V and snaps the DIAC on.",
          ),
      ),
      ComponentDefinition(
        typeId = "bridge_rectifier",
        name = "Bridge Rectifier",
        defaultPrefix = "BR",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Four-diode full-wave rectifier converting AC input into pulsating DC output.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("ac1", "AC1", -2f, -1f),
            PinDefinition("ac2", "AC2", -2f, 1f),
            PinDefinition("pos", "+", 2f, -1f, isPositivePower = true),
            PinDefinition("neg", "-", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("vfPerDiode", "Diode Vf", ParamType.DOUBLE, "0.7", "V", 0.2, 1.5),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts bidirectional AC waveforms into unidirectional full-wave DC.",
            operatingPrinciple = "Four internal diodes steer both positive and negative AC half-cycles to the + and - terminals.",
            characteristics = listOf("Full-wave ripple at 2× line frequency", "Two diode drops (~1.4 V total) per half-cycle"),
            applications = listOf("DC power supplies", "Polarity-agnostic DC inputs"),
            advantagesAndLimitations = "Utilizes 100% of AC waveform; loses ~1.4 V across two diodes.",
            equations = listOf(FormulaEntry("Peak DC Output", "V_dc(peak) = V_ac(peak) - 2 · V_f", "Add filter capacitor to smooth ripple.")),
            practicalExample = "Feed 12 V peak AC into AC1/AC2 and attach a 470 µF cap + 1 kΩ load on +/-.",
          ),
      ),
      ComponentDefinition(
        typeId = "optocoupler",
        name = "Optocoupler (PC817)",
        defaultPrefix = "OK",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Optically isolated LED-to-phototransistor coupler for safe signal isolation.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("a", "LED+", -2f, -1f),
            PinDefinition("k", "LED-", -2f, 1f),
            PinDefinition("c", "COL", 2f, -1f),
            PinDefinition("e", "EM", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("ctr", "CTR (%)", ParamType.DOUBLE, "100", "%", 10.0, 500.0),
            ParamDefinition("ledVf", "LED Vf", ParamType.DOUBLE, "1.2", "V", 0.8, 2.5),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Transfers electrical signals across an optical air gap with kilovolt galvanic isolation.",
            operatingPrinciple = "Input current lights an internal IR LED whose photons turn on the output phototransistor.",
            characteristics = listOf("Current Transfer Ratio (CTR = Ic / If)", "Breaks ground loops"),
            applications = listOf("SMPS feedback isolation", "PLC digital inputs", "Microcontroller mains interface"),
            advantagesAndLimitations = "High isolation voltage; slower bandwidth than digital isolators.",
            equations = listOf(FormulaEntry("Output Current", "I_C(max) = (CTR / 100) · I_F", "Bounded by load circuit.")),
            practicalExample = "10 mA through LED+ / LED- enables up to 10 mA through the isolated phototransistor.",
          ),
      ),
      ComponentDefinition(
        typeId = "varactor_diode",
        name = "Varactor Diode",
        defaultPrefix = "VD",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Voltage-controlled variable-capacitance PN junction diode for RF tuning and VCOs.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = diodePins,
        params =
          listOf(
            ParamDefinition("capacitanceZero", "Zero-Bias C0", ParamType.DOUBLE, "30e-12", "F", 1e-12, 1e-9),
            ParamDefinition("junctionPotential", "Built-In Vj", ParamType.DOUBLE, "0.7", "V", 0.3, 1.2),
            ParamDefinition("gradingCoeff", "Grading Coeff m", ParamType.DOUBLE, "0.5", "", 0.3, 2.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Acts as a voltage-variable capacitor when reverse-biased for electronic frequency tuning.",
            operatingPrinciple = "Increasing reverse bias widens the PN depletion region, reducing junction capacitance Cj(VR) monotonically.",
            characteristics = listOf("Tunable capacitance C0 / (1 + VR/Vj)^m", "Requires reverse DC bias for tuning", "Responds in both Transient and AC Sweep"),
            applications = listOf("Voltage-Controlled Oscillators (VCO)", "PLL RF tuners", "Frequency-agile bandpass filters"),
            advantagesAndLimitations = "No moving mechanical parts; nonlinear capacitance distorts large AC swings.",
            equations = listOf(FormulaEntry("Junction Capacitance", "C_j(V_R) = \\frac{C_0}{(1 + V_R / V_j)^m}", "Inverse dependence on reverse bias VR.")),
            practicalExample = "Reverse-bias K higher than A by 4 V to shrink a 30 pF varactor down toward ~11.6 pF in an LC tank.",
          ),
      ),
      ComponentDefinition(
        typeId = "pjfet",
        name = "P-Channel JFET",
        defaultPrefix = "J",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Depletion-mode P-channel junction FET conducting maximally at Vgs = 0 V and pinching off when Gate rises above Source.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = mosfetPins,
        params =
          listOf(
            ParamDefinition("idss", "IDSS", ParamType.DOUBLE, "0.008", "A", 1e-4, 1.0),
            ParamDefinition("vp", "Pinch-Off |Vp|", ParamType.DOUBLE, "2.5", "V", 0.5, 12.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Complementary high-impedance analog switch, preamplifier, or current source.",
            operatingPrinciple = "A P-type conducting channel stays normally ON at Vgs = 0 V; positive Vgs (+1..+Vp above Source) pinches off current.",
            characteristics = listOf("Normally ON at Vgs = 0 V", "High input impedance (>10 MΩ)", "Low-noise Shockley square-law transfer"),
            applications = listOf("Complementary JFET buffers", "Analog muting switches", "Negative-rail constant-current sinks"),
            advantagesAndLimitations = "Ultra-low flicker noise; narrow Vp spread requires source bias resistor.",
            equations = listOf(FormulaEntry("Shockley Law", "I_D = I_{\\text{DSS}} \\left(1 - \\frac{V_{\\text{GS}}}{V_P}\\right)^2", "Pinches off for Vgs ≥ +Vp.")),
            practicalExample = "Short Gate to Source (Vgs = 0 V) to source steady IDSS across a load.",
          ),
      ),
      ComponentDefinition(
        typeId = "darlington_npn",
        name = "NPN Darlington Pair",
        defaultPrefix = "Q",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Cascaded dual-NPN compound power transistor (TIP120 class) with huge β ≈ 10,000 and ~1.35 V Vbe.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = bjtPins,
        params =
          listOf(
            ParamDefinition("beta", "Composite Gain β", ParamType.DOUBLE, "10000", "A/A", 500.0, 1e5),
            ParamDefinition("vbeOn", "Vbe Turn-On", ParamType.DOUBLE, "1.35", "V", 0.9, 2.2),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Drives heavy relays, lamps, solenoids, and motors directly from microamp-level logic outputs.",
            operatingPrinciple = "First transistor's emitter feeds the second transistor's base, multiplying current gain (β ≈ β1·β2) while doubling base-emitter turn-on drop to ~1.35 V.",
            characteristics = listOf("Ultra-high DC current gain (~1,000–20,000)", "Dual Vbe turn-on drop (~1.35 V)", "Higher Vce(sat) (~0.8–1.2 V) than single BJT"),
            applications = listOf("Solenoid & relay drivers", "Linear power pass stages", "High-current motor switching"),
            advantagesAndLimitations = "Minimal base drive current needed; slower turn-off and higher saturation drop than MOSFETs.",
            equations = listOf(FormulaEntry("Composite Gain", "\\beta_{\\text{total}} = \\beta_1 \\cdot \\beta_2 + \\beta_1 + \\beta_2", "Two cascaded base-emitter junctions.")),
            practicalExample = "Just 0.1 mA into Base switches up to 1 A through the Collector-Emitter load path.",
          ),
      ),
      ComponentDefinition(
        typeId = "phototransistor",
        name = "Phototransistor (NPN)",
        defaultPrefix = "PT",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Light-sensitive NPN BJT whose collector current scales proportionally with incident illuminance (lux).",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = bjtPins,
        params =
          listOf(
            ParamDefinition("lux", "Illuminance", ParamType.DOUBLE, "500.0", "lx", 0.0, 50000.0),
            ParamDefinition("sensitivity", "Photo Sensitivity", ParamType.DOUBLE, "1.5e-5", "A/lx", 1e-7, 1e-3),
            ParamDefinition("beta", "Electrical β", ParamType.DOUBLE, "120.0", "", 10.0, 1000.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts ambient light or IR pulses directly into amplified collector-emitter current.",
            operatingPrinciple = "Photons absorbed in the collector-base junction generate base photocurrent, which is then amplified by transistor gain β.",
            characteristics = listOf("Much higher sensitivity than a bare photodiode", "Base pin optional (leave open or bias for sensitivity tuning)"),
            applications = listOf("Optical interrupters & shaft encoders", "IR remote receivers", "Twilight light sensors"),
            advantagesAndLimitations = "High sensitivity without external op-amp; slower switching speed than PIN photodiodes.",
            equations = listOf(FormulaEntry("Photocurrent Output", "I_C \\approx S \\cdot E_v + \\beta \\cdot I_B", "Collector current increases linearly with lux Ev.")),
            practicalExample = "Connect Collector to +5 V via 1 kΩ, Emitter to GND, and vary Illuminance between 0 and 1000 lx.",
          ),
      ),
      ComponentDefinition(
        typeId = "solar_cell",
        name = "Solar Photovoltaic Cell",
        defaultPrefix = "PV",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Illuminated photovoltaic cell modeled as a light-driven current source in parallel with a PN junction diode.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("pos", "+", 0f, -2f, isPositivePower = true),
            PinDefinition("neg", "-", 0f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("voc", "Open-Circuit Voc", ParamType.DOUBLE, "5.0", "V", 0.4, 60.0),
            ParamDefinition("isc", "Short-Circuit Isc", ParamType.DOUBLE, "0.2", "A", 0.001, 20.0),
            ParamDefinition("irradiance", "Irradiance (Suns)", ParamType.DOUBLE, "1.0", "sun", 0.0, 1.5),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Harvests optical energy into electrical DC voltage and current with a realistic solar I–V curve.",
            operatingPrinciple = "Sunlight generates photocurrent Iph = Isc × irradiance; an internal forward diode limits open-circuit voltage to Voc.",
            characteristics = listOf("True nonlinear I–V curve from Isc to Voc", "Supports open-circuit, MPP load, and short-circuit regimes"),
            applications = listOf("Solar battery chargers", "MPPT converter testing", "Off-grid sensor harvesting"),
            advantagesAndLimitations = "Zero fuel renewable energy; output voltage droops sharply above maximum power point current.",
            equations = listOf(FormulaEntry("PV Cell Equation", "I = I_{\\text{ph}} - I_s \\left(e^{V / (n V_T)} - 1\\right)", "Norton current source shunted by PN diode.")),
            practicalExample = "Sweep a load resistor across a 5 V / 200 mA solar panel to find its maximum power point near ~35 Ω.",
          ),
      ),
    )
}
