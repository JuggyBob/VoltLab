package com.example.catalog

import com.example.model.ComponentCategory
import com.example.model.ComponentDefinition
import com.example.model.EducationalInfo
import com.example.model.FormulaEntry
import com.example.model.ParamDefinition
import com.example.model.ParamType
import com.example.model.PinDefinition
import com.example.model.SimulationFidelity

object ElectroDigitalMcuCatalog {
  private val twoPins =
    listOf(
      PinDefinition("p1", "1", -2f, 0f),
      PinDefinition("p2", "2", 2f, 0f),
    )

  private val gateTwoIn =
    listOf(
      PinDefinition("a", "A", -2f, -1f),
      PinDefinition("b", "B", -2f, 1f),
      PinDefinition("y", "Y", 2f, 0f),
    )

  private fun gateInfo(name: String, expr: String, truth: String) =
    EducationalInfo(
      purpose = "Implements the Boolean $name logic operation on thresholded analog/digital signals.",
      operatingPrinciple = "Inputs ≥ 2.2 V register as Logic 1; < 2.2 V register as Logic 0 (keep drivers ≥ 2.5 V / ≤ 1.5 V for clean margin). Output drives 0 V or Vhigh.",
      characteristics = listOf("Truth table: $truth", "Co-simulated seamlessly with resistors, LEDs, and RC delays"),
      applications = listOf("Combinational logic", "Control interlocks", "Arithmetic & decoding"),
      advantagesAndLimitations = "Outputs can directly drive LEDs through current-limiting resistors.",
      equations = listOf(FormulaEntry("Boolean Function", expr, truth)),
      practicalExample = "Connect Logic Switches to A and B and a Logic Indicator or LED+Resistor to Y.",
    )

  val items: List<ComponentDefinition> =
    listOf(
      // --- ELECTROMECHANICAL ---
      ComponentDefinition(
        typeId = "spst_switch",
        name = "SPST Switch",
        defaultPrefix = "SW",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Single-Pole Single-Throw interactive toggle switch (tap to open/close).",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = twoPins,
        params = listOf(ParamDefinition("closed", "Closed", ParamType.BOOLEAN, "true")),
        educationalInfo =
          EducationalInfo(
            purpose = "Makes or breaks a single electrical path manually.",
            operatingPrinciple = "Conducts with ~0.01 Ω when closed; opens to >100 MΩ when open.",
            characteristics = listOf("Toggleable live during simulation"),
            applications = listOf("Power switches", "Series lamp control"),
            advantagesAndLimitations = "Simple mechanical isolation.",
            equations = listOf(FormulaEntry("Contact Resistance", "R_on ≈ 10 mΩ, R_off ≈ 100 MΩ", "Two-state branch.")),
            practicalExample = "Wire in series with a 9 V battery, 330 Ω resistor, and LED.",
          ),
      ),
      ComponentDefinition(
        typeId = "push_button",
        name = "Push Button (NO)",
        defaultPrefix = "BTN",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Normally-open tactile push button switch.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = twoPins,
        params = listOf(ParamDefinition("closed", "Pressed", ParamType.BOOLEAN, "false")),
        educationalInfo =
          EducationalInfo(
            purpose = "Connects circuit momentarily when pressed.",
            operatingPrinciple = "Spring-return normally-open contacts bridge pin 1 and pin 2 when active.",
            characteristics = listOf("Toggleable in inspector or canvas quick-action"),
            applications = listOf("Reset buttons", "555 monostable trigger", "Digital inputs"),
            advantagesAndLimitations = "Real tactile switches exhibit contact bounce (~5 ms).",
            equations = listOf(FormulaEntry("Pull-Down Input", "V_pin = V_cc when pressed else 0 V", "Use 10 kΩ pull-down.")),
            practicalExample = "Trigger a 555 monostable timer or MCU digital input.",
          ),
      ),
      ComponentDefinition(
        typeId = "toggle_switch",
        name = "Toggle Switch",
        defaultPrefix = "TSW",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Maintained panel toggle switch for circuit power and mode selection.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = twoPins,
        params = listOf(ParamDefinition("closed", "On", ParamType.BOOLEAN, "true")),
        educationalInfo =
          EducationalInfo(
            purpose = "Maintains ON or OFF contact position until toggled again.",
            operatingPrinciple = "Mechanical snap-action lever closes or opens terminals.",
            characteristics = listOf("Maintained state"),
            applications = listOf("Main power control", "Circuit path enable"),
            advantagesAndLimitations = "Clear physical lever position.",
            equations = listOf(FormulaEntry("Switch State", "R = 0.01 Ω (ON) / 100 MΩ (OFF)", "Idealized contact.")),
            practicalExample = "Interrupt power to a lamp or motor circuit.",
          ),
      ),
      ComponentDefinition(
        typeId = "spdt_switch",
        name = "SPDT Switch",
        defaultPrefix = "SW",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Single-Pole Double-Throw selector switching Common between Terminal A and B.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("com", "COM", -2f, 0f),
            PinDefinition("a", "NO", 2f, -1f),
            PinDefinition("b", "NC", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("position", "Active Throw", ParamType.CHOICE, "A", choices = listOf("A", "B")),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Routes one common line to either of two selectable outputs.",
            operatingPrinciple = "Connects COM to A (NO) or B (NC) exclusively.",
            characteristics = listOf("Break-before-make changeover"),
            applications = listOf("2-way hallway lighting", "Source selection", "Cap charge/discharge switch"),
            advantagesAndLimitations = "Cannot leave both outputs connected.",
            equations = listOf(FormulaEntry("Routing", "COM↔A when Pos=A; COM↔B when Pos=B", "Exclusive throw.")),
            practicalExample = "Switch a capacitor between charging from +5 V (A) and discharging through a resistor (B).",
          ),
      ),
      ComponentDefinition(
        typeId = "dpst_switch",
        name = "DPST Switch",
        defaultPrefix = "SW",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Double-Pole Single-Throw switch simultaneously interrupting two isolated lines.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("a1", "1A", -2f, -1f),
            PinDefinition("a2", "1B", 2f, -1f),
            PinDefinition("b1", "2A", -2f, 1f),
            PinDefinition("b2", "2B", 2f, 1f),
          ),
        params = listOf(ParamDefinition("closed", "Closed", ParamType.BOOLEAN, "true")),
        educationalInfo =
          EducationalInfo(
            purpose = "Simultaneously switches two independent circuits (e.g., Live + Neutral or +V + -V).",
            operatingPrinciple = "Mechanically ganged contacts actuate together.",
            characteristics = listOf("Two isolated poles, single throw"),
            applications = listOf("Dual-rail supply isolation", "Mains power switches"),
            advantagesAndLimitations = "Ensures both supply poles disconnect together.",
            equations = listOf(FormulaEntry("Dual Pole", "1A↔1B and 2A↔2B simultaneously", "Mechanically coupled.")),
            practicalExample = "Disconnect both +12 V and -12 V op-amp rails simultaneously.",
          ),
      ),
      ComponentDefinition(
        typeId = "dpdt_switch",
        name = "DPDT Switch",
        defaultPrefix = "SW",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Double-Pole Double-Throw changeover switch (ideal for manual motor H-bridge reversal).",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("c1", "C1", -2f, -1f),
            PinDefinition("a1", "A1", 2f, -2f),
            PinDefinition("b1", "B1", 2f, 0f),
            PinDefinition("c2", "C2", -2f, 1f),
            PinDefinition("a2", "A2", 2f, 0.0f).copy(id = "a2", name = "A2", offsetX = 2f, offsetY = 1f),
            PinDefinition("b2", "B2", 2f, 2f),
          ),
        params = listOf(ParamDefinition("position", "Position", ParamType.CHOICE, "A", choices = listOf("A", "B"))),
        educationalInfo =
          EducationalInfo(
            purpose = "Two synchronized SPDT poles for polarity reversal or dual-channel routing.",
            operatingPrinciple = "Connects C1↔A1 & C2↔A2 in Pos A, or C1↔B1 & C2↔B2 in Pos B.",
            characteristics = listOf("Dual changeover poles"),
            applications = listOf("DC motor direction reverser", "Stereo audio selector"),
            advantagesAndLimitations = "Manual actuation.",
            equations = listOf(FormulaEntry("Polarity Swap", "Cross-wire A1-B2 and B1-A2 to reverse load", "Classic motor reverser.")),
            practicalExample = "Reverse battery polarity across a DC motor.",
          ),
      ),
      ComponentDefinition(
        typeId = "relay_spdt",
        name = "Electromagnetic Relay (SPDT)",
        defaultPrefix = "RLY",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Coil-actuated electromechanical switch isolating control coil from load contacts.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("coil1", "COIL+", -2f, -1f),
            PinDefinition("coil2", "COIL-", -2f, 1f),
            PinDefinition("com", "COM", 2f, 0f),
            PinDefinition("no", "NO", 2f, -2f),
            PinDefinition("nc", "NC", 2f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("coilR", "Coil Resistance", ParamType.DOUBLE, "120.0", "Ω", 10.0, 5000.0),
            ParamDefinition("pullInV", "Pull-in Voltage", ParamType.DOUBLE, "3.6", "V", 1.0, 48.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Uses a low-power electromagnet coil to switch isolated high-current NO/NC contacts.",
            operatingPrinciple = "When |V_coil| ≥ pullInV, magnetic force pulls the armature from NC to NO.",
            characteristics = listOf("Galvanic isolation between coil & contacts", "Shows live energized state"),
            applications = listOf("Microcontroller AC/DC load switching", "Automotive starters", "Safety interlocks"),
            advantagesAndLimitations = "High isolation & low contact R; mechanical switching speed (~10 ms) and needs flyback diode.",
            equations = listOf(FormulaEntry("Coil Current", "I_coil = V_coil / R_coil", "Energizes when |V_coil| ≥ V_pullin.")),
            practicalExample = "Drive the coil from a 5 V NPN transistor + flyback diode to switch a 12 V lamp.",
          ),
      ),
      ComponentDefinition(
        typeId = "dc_motor",
        name = "DC Motor",
        defaultPrefix = "M",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Permanent-magnet DC motor displaying live RPM and rotor animation from electrical current.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins = twoPins,
        params =
          listOf(
            ParamDefinition("armatureR", "Armature Resistance", ParamType.DOUBLE, "6.0", "Ω", 0.2, 500.0),
            ParamDefinition("kv", "Speed Constant (RPM/V)", ParamType.DOUBLE, "300.0", "RPM/V", 10.0, 5000.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts DC electrical energy into continuous rotational mechanical torque and speed.",
            operatingPrinciple = "Armature current creates Lorentz torque; speed scales with applied voltage and reverses when polarity flips.",
            characteristics = listOf("Bidirectional rotation (CW / CCW)", "Live animated rotor & RPM readout"),
            applications = listOf("Robotics wheels", "Fans & pumps", "H-bridge motor control demos"),
            advantagesAndLimitations = "Simple voltage speed control; brushed commutators generate electrical noise.",
            equations = listOf(FormulaEntry("Steady Speed", "RPM ≈ K_v · (V - I · R_a)", "Reverses sign with negative V.")),
            practicalExample = "Connect through an L293D driver or SPST switch to a 6 V battery pack.",
          ),
      ),
      ComponentDefinition(
        typeId = "servo_motor",
        name = "Servo Motor",
        defaultPrefix = "SRV",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Closed-loop position servo controlled by 50 Hz PWM pulse duty cycle (0°–180°).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("vcc", "VCC", -2f, -1f, isPositivePower = true),
            PinDefinition("sig", "SIG", -2f, 0f),
            PinDefinition("gnd", "GND", -2f, 1f, isGround = true),
          ),
        params =
          listOf(
            ParamDefinition("loadCurrent", "Idle/Load Current", ParamType.DOUBLE, "0.02", "A", 0.001, 2.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Rotates horn precisely to a target angle between 0° and 180° based on control pulse width.",
            operatingPrinciple = "Measures PWM duty / average control voltage on SIG pin (1 ms = 0°, 1.5 ms = 90°, 2 ms = 180°).",
            characteristics = listOf("Live horn angle indicator", "Internal geared potentiometer feedback"),
            applications = listOf("Robotic arms", "RC steering", "Pan-tilt gimbals"),
            advantagesAndLimitations = "Built-in closed-loop position control; typically limited to 180° travel.",
            equations = listOf(FormulaEntry("Pulse Angle", "θ = clamp((t_pulse - 1 ms) / 1 ms · 180°, 0°, 180°)", "Or proportional to analog SIG voltage.")),
            practicalExample = "Drive SIG with a Pulse Generator (50 Hz, 5–10% duty) or Arduino Servo Sweep firmware.",
          ),
      ),
      ComponentDefinition(
        typeId = "stepper_motor",
        name = "Stepper Motor (Bipolar)",
        defaultPrefix = "STP",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "4-wire bipolar stepper motor stepping rotor angle in response to coil phase pulses.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("a1", "A+", -2f, -1f),
            PinDefinition("a2", "A-", -2f, 1f),
            PinDefinition("b1", "B+", 2f, -1f),
            PinDefinition("b2", "B-", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("coilR", "Coil Resistance", ParamType.DOUBLE, "15.0", "Ω", 1.0, 500.0),
            ParamDefinition("stepAngle", "Step Angle", ParamType.DOUBLE, "15.0", "deg", 1.8, 90.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Moves in discrete angular steps for open-loop precision positioning.",
            operatingPrinciple = "Alternating phase excitation on coils A and B pulls the toothed magnetic rotor step-by-step.",
            characteristics = listOf("Dual isolated coils", "Live rotor angle tracking"),
            applications = listOf("3D printers", "CNC stages", "Camera sliders"),
            advantagesAndLimitations = "Accurate position without encoders; loses steps if overloaded.",
            equations = listOf(FormulaEntry("Steps/Rev", "N = 360° / θ_step", "E.g. 200 steps/rev for 1.8°.")),
            practicalExample = "Excite Coil A and Coil B in quadrature to observe smooth stepping rotation.",
          ),
      ),
      ComponentDefinition(
        typeId = "lamp",
        name = "Incandescent Lamp",
        defaultPrefix = "LP",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Filament indicator lamp whose brightness & warm glow respond to dissipated power.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = twoPins,
        params =
          listOf(
            ParamDefinition("ratedV", "Rated Voltage", ParamType.DOUBLE, "6.0", "V", 1.0, 240.0),
            ParamDefinition("ratedW", "Rated Power", ParamType.DOUBLE, "1.5", "W", 0.05, 100.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Produces omni-directional warm light when heated by electrical current.",
            operatingPrinciple = "Joule heating raises filament temperature until thermal radiation emits visible light; resistance R = V_rated² / P_rated.",
            characteristics = listOf("Non-polarized load", "Glow intensity scales with P / P_rated"),
            applications = listOf("Switch circuit demos", "Series/parallel brightness comparisons"),
            advantagesAndLimitations = "Simple resistive load; much lower luminous efficiency than LEDs.",
            equations = listOf(FormulaEntry("Nominal Resistance", "R = V_rated² / P_rated", "Power P = V² / R.")),
            practicalExample = "Wire two lamps in series vs. parallel across 6 V to compare brightness immediately.",
          ),
      ),
      ComponentDefinition(
        typeId = "buzzer",
        name = "Piezo Buzzer",
        defaultPrefix = "BZ",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Active acoustic buzzer indicating energized state and drive frequency.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins =
          listOf(
            PinDefinition("pos", "+", -2f, 0f, isPositivePower = true),
            PinDefinition("neg", "-", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("minV", "Min Activation V", ParamType.DOUBLE, "2.0", "V", 0.5, 12.0),
            ParamDefinition("resistance", "Impedance", ParamType.DOUBLE, "100.0", "Ω", 8.0, 5000.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Generates audible alerts from DC or pulsed alarm circuits.",
            operatingPrinciple = "Piezoelectric crystal flexes when energized above activation voltage.",
            characteristics = listOf("Visual sound-wave animation when active"),
            applications = listOf("Continuity testers", "Timer alarms", "555 tone circuits"),
            advantagesAndLimitations = "Low current draw.",
            equations = listOf(FormulaEntry("Power", "P = V² / R_buzzer", "Active when V_+ - V_- ≥ V_min.")),
            practicalExample = "Drive from a 555 astable output to pulse an audible alarm.",
          ),
      ),
      ComponentDefinition(
        typeId = "speaker",
        name = "Speaker (8 Ω)",
        defaultPrefix = "SPK",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Moving-coil loudspeaker modeled as 8 Ω voice coil load with excursion indicator.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins = twoPins,
        params =
          listOf(
            ParamDefinition("impedance", "Nominal Impedance", ParamType.DOUBLE, "8.0", "Ω", 2.0, 64.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts alternating electrical audio currents into acoustic pressure waves.",
            operatingPrinciple = "Voice coil current in a permanent magnetic field moves the cone proportionally to I(t).",
            characteristics = listOf("8 Ω standard voice coil", "Use AC coupling capacitor to block DC"),
            applications = listOf("Audio amplifier loads", "555 siren / tone outputs"),
            advantagesAndLimitations = "Never apply heavy continuous DC across an 8 Ω speaker.",
            equations = listOf(FormulaEntry("Audio Power", "P_avg = V_rms² / R_speaker", "E.g. 2.83 Vrms into 8 Ω = 1 W.")),
            practicalExample = "Couple a 100 µF capacitor in series between a 555 timer OUT and the 8 Ω speaker.",
          ),
      ),
      ComponentDefinition(
        typeId = "microphone",
        name = "Electret Microphone",
        defaultPrefix = "MIC",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Acoustic transducer generating millivolt AC signal proportional to sound SPL.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        pins =
          listOf(
            PinDefinition("pos", "+", 2f, 0f),
            PinDefinition("neg", "-", -2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("amplitude", "Signal Level", ParamType.DOUBLE, "0.05", "V", 0.001, 2.0),
            ParamDefinition("frequency", "Test Tone Freq", ParamType.DOUBLE, "440.0", "Hz", 20.0, 20000.0),
            ParamDefinition("rOut", "Source Impedance", ParamType.DOUBLE, "2000.0", "Ω", 100.0, 10000.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Produces a small AC voltage representing sound waves for preamplifier circuits.",
            operatingPrinciple = "Acoustic vibrations modulate diaphragm capacitance, producing a small AC voltage across ~2 kΩ.",
            characteristics = listOf("Low amplitude (~10–100 mV)", "Needs preamp gain stage"),
            applications = listOf("Common-emitter & op-amp preamps", "Sound-triggered switches"),
            advantagesAndLimitations = "Requires amplification before driving speakers or ADCs.",
            equations = listOf(FormulaEntry("Preamp Gain Needed", "A_v = V_out / V_mic", "Typically 20× to 100×.")),
            practicalExample = "Feed through a 1 µF coupling cap into an op-amp non-inverting amplifier (gain = 50).",
          ),
      ),

      // --- DIGITAL ELECTRONICS ---
      ComponentDefinition(
        typeId = "gate_and",
        name = "AND Gate",
        defaultPrefix = "AND",
        category = ComponentCategory.DIGITAL,
        summary = "2-input Boolean AND gate: Y = A · B.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins = gateTwoIn,
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("AND", "Y = A · B", "Y=1 only when A=1 and B=1"),
      ),
      ComponentDefinition(
        typeId = "gate_or",
        name = "OR Gate",
        defaultPrefix = "OR",
        category = ComponentCategory.DIGITAL,
        summary = "2-input Boolean OR gate: Y = A + B.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins = gateTwoIn,
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("OR", "Y = A + B", "Y=1 when A=1 or B=1"),
      ),
      ComponentDefinition(
        typeId = "gate_not",
        name = "NOT Gate (Inverter)",
        defaultPrefix = "INV",
        category = ComponentCategory.DIGITAL,
        summary = "Logical inverter: Y = ¬A.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 2f,
        pins =
          listOf(
            PinDefinition("a", "A", -2f, 0f),
            PinDefinition("y", "Y", 2f, 0f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("NOT", "Y = ¬A", "Inverts 0→1 and 1→0"),
      ),
      ComponentDefinition(
        typeId = "gate_nand",
        name = "NAND Gate",
        defaultPrefix = "NAND",
        category = ComponentCategory.DIGITAL,
        summary = "Universal 2-input NAND gate: Y = ¬(A · B).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins = gateTwoIn,
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("NAND", "Y = ¬(A · B)", "Y=0 only when both A=1 and B=1"),
      ),
      ComponentDefinition(
        typeId = "gate_nor",
        name = "NOR Gate",
        defaultPrefix = "NOR",
        category = ComponentCategory.DIGITAL,
        summary = "Universal 2-input NOR gate: Y = ¬(A + B).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins = gateTwoIn,
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("NOR", "Y = ¬(A + B)", "Y=1 only when A=0 and B=0"),
      ),
      ComponentDefinition(
        typeId = "gate_xor",
        name = "XOR Gate",
        defaultPrefix = "XOR",
        category = ComponentCategory.DIGITAL,
        summary = "Exclusive-OR gate: Y = A ⊕ B (outputs 1 when inputs differ).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins = gateTwoIn,
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("XOR", "Y = A ⊕ B", "Y=1 when A ≠ B (half-adder sum)"),
      ),
      ComponentDefinition(
        typeId = "gate_xnor",
        name = "XNOR Gate",
        defaultPrefix = "XNOR",
        category = ComponentCategory.DIGITAL,
        summary = "Equivalence gate: Y = ¬(A ⊕ B) (outputs 1 when inputs match).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins = gateTwoIn,
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("XNOR", "Y = ¬(A ⊕ B)", "Y=1 when A == B"),
      ),
      ComponentDefinition(
        typeId = "gate_buffer",
        name = "Digital Buffer",
        defaultPrefix = "BUF",
        category = ComponentCategory.DIGITAL,
        summary = "Non-inverting logic driver strengthening weak digital signals.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 2f,
        pins =
          listOf(
            PinDefinition("a", "A", -2f, 0f),
            PinDefinition("y", "Y", 2f, 0f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo = gateInfo("Buffer", "Y = A", "Isolates and boosts fan-out"),
      ),
      ComponentDefinition(
        typeId = "gate_tristate",
        name = "Tri-State Buffer",
        defaultPrefix = "TRI",
        category = ComponentCategory.DIGITAL,
        summary = "Bus buffer driving Y=A when EN=1, or high-impedance Hi-Z when EN=0.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("a", "A", -2f, 0f),
            PinDefinition("en", "EN", 0f, -2f),
            PinDefinition("y", "Y", 2f, 0f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Allows multiple logic outputs to share a single bus wire safely.",
            operatingPrinciple = "When EN is HIGH, Y tracks A; when EN is LOW, Y disconnects into Hi-Z (>10 MΩ).",
            characteristics = listOf("3 output states: 0, 1, Hi-Z"),
            applications = listOf("Shared CPU data buses", "Memory output enables"),
            advantagesAndLimitations = "Never enable two conflicting drivers on the same bus simultaneously.",
            equations = listOf(FormulaEntry("Tri-State", "Y = A if EN=1 else Hi-Z", "Bus multiplexing.")),
            practicalExample = "Wire two tri-state buffers to a shared LED with complementary EN switches.",
          ),
      ),
      ComponentDefinition(
        typeId = "flipflop_d",
        name = "D Flip-Flop",
        defaultPrefix = "DFF",
        category = ComponentCategory.DIGITAL,
        summary = "Rising-edge triggered D-type Flip-Flop storing 1 bit of state (Q, ¬Q).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("d", "D", -2f, -1f),
            PinDefinition("clk", "CLK", -2f, 1f),
            PinDefinition("q", "Q", 2f, -1f),
            PinDefinition("qn", "Q'", 2f, 1f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Captures input D on the rising edge of CLK and holds it until the next clock edge.",
            operatingPrinciple = "Master-slave edge-triggered latch prevents race-around conditions.",
            characteristics = listOf("Complementary Q and Q' outputs", "Connect Q' back to D for a divide-by-2 toggle!"),
            applications = listOf("Registers", "Frequency dividers", "Synchronizers"),
            advantagesAndLimitations = "Fundamental sequential memory cell.",
            equations = listOf(FormulaEntry("Characteristic", "Q(next) = D on ↑CLK", "Holds state between edges.")),
            practicalExample = "Wire Q' back to D and feed a 4 Hz clock to CLK to get a clean 2 Hz 50%-duty square wave on Q.",
          ),
      ),
      ComponentDefinition(
        typeId = "flipflop_jk",
        name = "JK Flip-Flop",
        defaultPrefix = "JK",
        category = ComponentCategory.DIGITAL,
        summary = "Versatile edge-triggered JK Flip-Flop supporting Hold, Set, Reset, and Toggle (J=K=1).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("j", "J", -2f, -1f),
            PinDefinition("clk", "CLK", -2f, 0f),
            PinDefinition("k", "K", -2f, 1f),
            PinDefinition("q", "Q", 2f, -1f),
            PinDefinition("qn", "Q'", 2f, 1f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Universal clocked flip-flop supporting Hold (0,0), Reset (0,1), Set (1,0), and Toggle (1,1).",
            operatingPrinciple = "Evaluates J and K on each rising CLK edge.",
            characteristics = listOf("No invalid input state", "Toggles cleanly when J=K=1"),
            applications = listOf("Ripple counters", "State machines"),
            advantagesAndLimitations = "More flexible than SR latches.",
            equations = listOf(FormulaEntry("Characteristic", "Q(next) = J·¬Q + ¬K·Q", "On rising clock edge.")),
            practicalExample = "Tie J and K to +5 V to toggle Q on every clock pulse.",
          ),
      ),
      ComponentDefinition(
        typeId = "latch_sr",
        name = "SR Latch",
        defaultPrefix = "SR",
        category = ComponentCategory.DIGITAL,
        summary = "Asynchronous Set-Reset bistable memory latch.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("s", "S", -2f, -1f),
            PinDefinition("r", "R", -2f, 1f),
            PinDefinition("q", "Q", 2f, -1f),
            PinDefinition("qn", "Q'", 2f, 1f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Stores 1 bit asynchronously via Set and Reset pulses.",
            operatingPrinciple = "S=1 sets Q=1; R=1 resets Q=0; S=R=0 holds previous state.",
            characteristics = listOf("Level-triggered asynchronous storage"),
            applications = listOf("Switch debouncing", "Fault latching"),
            advantagesAndLimitations = "Avoid S=R=1 simultaneously.",
            equations = listOf(FormulaEntry("Latch State", "Q=1 on S=1; Q=0 on R=1", "Holds on 0,0.")),
            practicalExample = "Use two push buttons on S and R to build a start/stop latch.",
          ),
      ),
      ComponentDefinition(
        typeId = "logic_switch",
        name = "Logic Switch (0 / 1)",
        defaultPrefix = "IN",
        category = ComponentCategory.DIGITAL,
        summary = "Interactive digital input source toggling cleanly between 0 V (LOW) and 5 V (HIGH).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 3f,
        heightUnits = 2f,
        pins = listOf(PinDefinition("out", "OUT", 2f, 0f)),
        params =
          listOf(
            ParamDefinition("state", "Logic State", ParamType.BOOLEAN, "true"),
            ParamDefinition("vHigh", "High Voltage", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Provides a clean, bounce-free digital 0 or 1 source for testing gates and ICs.",
            operatingPrinciple = "Drives OUT to Vhigh when ON or 0 V when OFF relative to ground.",
            characteristics = listOf("One-tap toggle in editor"),
            applications = listOf("Gate truth-table testing", "Digital control inputs"),
            advantagesAndLimitations = "Referenced to global ground.",
            equations = listOf(FormulaEntry("Output", "V_out = V_high (1) or 0 V (0)", "Ideal digital rail.")),
            practicalExample = "Place two Logic Switches at the inputs of an XOR gate.",
          ),
      ),
      ComponentDefinition(
        typeId = "logic_indicator",
        name = "Logic Indicator",
        defaultPrefix = "IND",
        category = ComponentCategory.DIGITAL,
        summary = "High-impedance digital probe displaying live 0 / 1 / Floating state.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 3f,
        heightUnits = 2f,
        pins = listOf(PinDefinition("in", "IN", -2f, 0f)),
        params = listOf(ParamDefinition("threshold", "Logic Threshold", ParamType.DOUBLE, "2.2", "V", 0.5, 10.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Visualizes digital HIGH (1) vs LOW (0) without loading the circuit.",
            operatingPrinciple = "Draws < 1 µA and illuminates bright green/cyan when V_in ≥ threshold.",
            characteristics = listOf("High input impedance (10 MΩ)", "Live 1 / 0 readout"),
            applications = listOf("Logic gate debugging", "Counter output monitoring"),
            advantagesAndLimitations = "Does not require an external series resistor.",
            equations = listOf(FormulaEntry("Logic High", "State = 1 iff V_in ≥ V_th", "Non-loading probe.")),
            practicalExample = "Attach to Q0..Q3 of a counter or gate outputs.",
          ),
      ),
      ComponentDefinition(
        typeId = "seven_segment",
        name = "7-Segment Display",
        defaultPrefix = "SEG",
        category = ComponentCategory.DIGITAL,
        summary = "Common-cathode 7-segment numeric LED display driven by segments a–g or 4-bit BCD.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 6f,
        pins =
          listOf(
            PinDefinition("a", "A", -2f, -2f),
            PinDefinition("b", "B", -2f, -1f),
            PinDefinition("c", "C", -2f, 0f),
            PinDefinition("d", "D", -2f, 1f),
            PinDefinition("e", "E", 2f, -2f),
            PinDefinition("f", "F", 2f, -1f),
            PinDefinition("g", "G", 2f, 0f),
            PinDefinition("com", "COM", 2f, 2f, isGround = true),
          ),
        params =
          listOf(
            ParamDefinition("color", "LED Color", ParamType.CHOICE, "Red", choices = listOf("Red", "Green", "Amber", "Cyan")),
            ParamDefinition("vf", "Segment Vf", ParamType.DOUBLE, "2.0", "V", 1.5, 3.5),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Displays hexadecimal digits 0–9 and custom patterns using seven individual LED segments.",
            operatingPrinciple = "Common-cathode segments A–G light up whenever driven above Vf relative to COM.",
            characteristics = listOf("7 individually simulated LED segments", "Realistic glowing digits"),
            applications = listOf("Digital clocks", "Frequency & voltage readouts", "Counters"),
            advantagesAndLimitations = "Use current-limiting resistors when driving from stiff voltage rails.",
            equations = listOf(FormulaEntry("Segment Current", "I_seg = (V_pin - V_com - V_f) / R", "Target ~10 mA.")),
            practicalExample = "Drive segments A–G from Logic Switches or MCU GPIO pins.",
          ),
      ),
      ComponentDefinition(
        typeId = "led_array",
        name = "4-LED Bar Graph",
        defaultPrefix = "BAR",
        category = ComponentCategory.DIGITAL,
        summary = "Four parallel LED indicators sharing a common cathode ground rail.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("d0", "1", -2f, -2f),
            PinDefinition("d1", "2", -2f, -1f),
            PinDefinition("d2", "3", -2f, 1f),
            PinDefinition("d3", "4", -2f, 2f),
            PinDefinition("com", "GND", 2f, 0f, isGround = true),
          ),
        params = listOf(ParamDefinition("vf", "LED Vf", ParamType.DOUBLE, "2.0", "V", 1.5, 3.5)),
        educationalInfo =
          EducationalInfo(
            purpose = "Displays 4-bit binary counts, VU meter levels, or MCU Knight-Rider patterns cleanly.",
            operatingPrinciple = "Four independent diodes share a common cathode terminal.",
            characteristics = listOf("Compact 4-channel optical output"),
            applications = listOf("Binary counter output", "Arduino GPIO demo"),
            advantagesAndLimitations = "Saves board space over 4 discrete LEDs.",
            equations = listOf(FormulaEntry("Channel Illumination", "L_i ∝ I_i", "Proportional to segment current.")),
            practicalExample = "Wire to a 4-bit binary counter or Arduino pins D10–D13.",
          ),
      ),
      ComponentDefinition(
        typeId = "digital_io_pin",
        name = "Digital I/O Pin",
        defaultPrefix = "IO",
        category = ComponentCategory.DIGITAL,
        summary = "Configurable digital input/output port pin for modular subcircuits.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 3f,
        heightUnits = 2f,
        pins = listOf(PinDefinition("pin", "IO", 2f, 0f)),
        params =
          listOf(
            ParamDefinition("direction", "Direction", ParamType.CHOICE, "Output", choices = listOf("Output", "Input")),
            ParamDefinition("level", "Output Level", ParamType.BOOLEAN, "true"),
            ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Acts as a named digital boundary pin in Input (monitor) or Output (drive) mode.",
            operatingPrinciple = "In Output mode drives Vhigh/0V; in Input mode senses node logic state.",
            characteristics = listOf("Switchable Input/Output direction"),
            applications = listOf("Testing sub-blocks", "Digital bus probing"),
            advantagesAndLimitations = "Single-bit digital port.",
            equations = listOf(FormulaEntry("Logic Threshold", "High ≥ 2.2 V", "CMOS-compatible threshold.")),
            practicalExample = "Use as clean inputs to combinational logic circuits.",
          ),
      ),

      // --- MEASUREMENT INSTRUMENTS ---
      ComponentDefinition(
        typeId = "voltmeter",
        name = "Voltmeter",
        defaultPrefix = "VM",
        category = ComponentCategory.INSTRUMENTS,
        summary = "Differential DC/AC voltmeter with 10 MΩ input impedance and live digital readout.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("pos", "+", -2f, 0f),
            PinDefinition("neg", "-", 2f, 0f),
          ),
        params = listOf(ParamDefinition("rIn", "Input Impedance", ParamType.DOUBLE, "1e7", "Ω", 1e4, 1e10)),
        educationalInfo =
          EducationalInfo(
            purpose = "Measures potential difference V(+) - V(-) across two circuit nodes without loading the circuit.",
            operatingPrinciple = "Connects in PARALLEL across the component or nodes of interest using 10 MΩ sense impedance.",
            characteristics = listOf("Ultra-high 10 MΩ impedance", "Live signed voltage display"),
            applications = listOf("Voltage divider verification", "Node drop checks"),
            advantagesAndLimitations = "Must be placed in parallel, never in series with a load.",
            equations = listOf(FormulaEntry("Measurement", "V_read = V(+) - V(-)", "Minimal <1 µA load.")),
            practicalExample = "Connect + and - across the bottom resistor of a divider to confirm output voltage.",
          ),
      ),
      ComponentDefinition(
        typeId = "ammeter",
        name = "Ammeter",
        defaultPrefix = "AM",
        category = ComponentCategory.INSTRUMENTS,
        summary = "In-line current meter with 1 mΩ low-burden shunt displaying live branch current.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("pos", "IN+", -2f, 0f),
            PinDefinition("neg", "OUT-", 2f, 0f),
          ),
        params = listOf(ParamDefinition("rShunt", "Shunt Resistance", ParamType.DOUBLE, "0.005", "Ω", 1e-4, 10.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Measures electric current flowing through a branch in Amperes / mA.",
            operatingPrinciple = "Placed in SERIES with the branch; calculates I = (V_in - V_out) / R_shunt.",
            characteristics = listOf("Near-zero burden voltage", "Signed direction indication"),
            applications = listOf("LED current checks", "Total supply current monitoring"),
            advantagesAndLimitations = "Never place directly across a voltage source (causes short circuit!).",
            equations = listOf(FormulaEntry("Shunt Law", "I = V_shunt / R_shunt", "In series with load.")),
            practicalExample = "Insert between a 5 V source and an LED+220 Ω branch to read ~13.6 mA.",
          ),
      ),
      ComponentDefinition(
        typeId = "ohmmeter",
        name = "Ohmmeter",
        defaultPrefix = "OM",
        category = ComponentCategory.INSTRUMENTS,
        summary = "Resistance & continuity tester injecting safe 1 mA test current to compute R = V / I.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("pos", "+", -2f, 0f),
            PinDefinition("neg", "-", 2f, 0f),
          ),
        params = listOf(ParamDefinition("testCurrent", "Test Current", ParamType.DOUBLE, "0.001", "A", 1e-5, 0.05)),
        educationalInfo =
          EducationalInfo(
            purpose = "Measures equivalent resistance of passive resistor networks.",
            operatingPrinciple = "Injects a known 1 mA test current and measures resulting voltage V to calculate R = V / I_test.",
            characteristics = listOf("True MNA-computed equivalent resistance", "Detects continuity (< 10 Ω)"),
            applications = listOf("Series/parallel network verification", "Continuity checks"),
            advantagesAndLimitations = "Use on unpowered passive networks only.",
            equations = listOf(FormulaEntry("Resistance Calc", "R_eq = (V_+ - V_-) / I_test", "Exact network Thevenin R.")),
            practicalExample = "Connect across two parallel 1 kΩ resistors (with one end grounded) to read 500 Ω.",
          ),
      ),
      ComponentDefinition(
        typeId = "multimeter",
        name = "Digital Multimeter",
        defaultPrefix = "DMM",
        category = ComponentCategory.INSTRUMENTS,
        summary = "Selectable Voltmeter / Ammeter / Ohmmeter / Continuity bench instrument.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("pos", "V/Ω/A", -2f, 0f),
            PinDefinition("neg", "COM", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("mode", "Mode", ParamType.CHOICE, "Voltage", choices = listOf("Voltage", "Current", "Resistance", "Continuity", "Diode")),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "All-in-one bench multimeter measuring Voltage (10 MΩ), Current (5 mΩ shunt), Resistance, Continuity, or Diode forward voltage.",
            operatingPrinciple = "Dynamically configures its MNA impedance based on selected dial mode.",
            characteristics = listOf("4 measurement modes", "Live display on component body & DMM panel"),
            applications = listOf("General circuit troubleshooting", "Lab verification"),
            advantagesAndLimitations = "Switch to Current mode only when wired in series.",
            equations = listOf(FormulaEntry("Ohm's Law", "V = I · R", "Governs all DMM modes.")),
            practicalExample = "Set to Voltage to probe rails, or Resistance across unpowered resistor networks.",
          ),
      ),
      ComponentDefinition(
        typeId = "wattmeter",
        name = "Wattmeter",
        defaultPrefix = "WM",
        category = ComponentCategory.INSTRUMENTS,
        summary = "4-terminal active power meter computing instantaneous & average P = V · I.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("in_p", "I+", -2f, -1f),
            PinDefinition("out_p", "I-", 2f, -1f),
            PinDefinition("v_p", "V+", -2f, 1f),
            PinDefinition("v_n", "V-", 2f, 1f),
          ),
        params = listOf(),
        educationalInfo =
          EducationalInfo(
            purpose = "Measures true electrical power P = V · I delivered to a load.",
            operatingPrinciple = "Combines series current sensing (I+ to I-) with parallel voltage sensing (V+ to V-).",
            characteristics = listOf("Displays Watts / mW directly"),
            applications = listOf("Amplifier efficiency", "Power supply load testing"),
            advantagesAndLimitations = "Requires both current loop and voltage sense connections.",
            equations = listOf(FormulaEntry("Electrical Power", "P = (V_+ - V_-) · I_sense", "Watts (J/s).")),
            practicalExample = "Wire I+→I- in series with load and V+→V- across the load.",
          ),
      ),
      ComponentDefinition(
        typeId = "oscilloscope",
        name = "Oscilloscope (2-Channel)",
        defaultPrefix = "OSC",
        category = ComponentCategory.INSTRUMENTS,
        summary = "Dual-channel waveform scope capturing real-time CH1 & CH2 voltages into the Scope drawer.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 5f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("ch1", "CH1", -2f, -1f),
            PinDefinition("ch2", "CH2", -2f, 1f),
            PinDefinition("gnd", "GND", 2f, 1f, isGround = true),
          ),
        params = listOf(),
        educationalInfo =
          EducationalInfo(
            purpose = "Plots CH1 and CH2 voltage waveforms over time with trigger, cursors, Vpp, Vrms, and frequency readout.",
            operatingPrinciple = "High-impedance (10 MΩ) scope inputs sample transient node voltages into the interactive waveform analyzer.",
            characteristics = listOf("2 dedicated probe channels", "Automatic Vpp, Vrms, frequency & Δt cursors"),
            applications = listOf("RC/RLC transients", "555 oscillator waveforms", "Amplifier clipping inspection"),
            advantagesAndLimitations = "Always reference GND probe to circuit ground.",
            equations = listOf(FormulaEntry("Vrms", "V_rms = √( (1/N) Σ v_k² )", "Computed over visible window.")),
            practicalExample = "Probe Function Generator on CH1 and Capacitor voltage on CH2 in an RC filter.",
          ),
      ),
      ComponentDefinition(
        typeId = "logic_analyzer",
        name = "Logic Analyzer (4-Ch)",
        defaultPrefix = "LA",
        category = ComponentCategory.INSTRUMENTS,
        summary = "4-channel digital timing analyzer plotting D0–D3 logic transitions in the Scope view.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("d0", "D0", -2f, -2f),
            PinDefinition("d1", "D1", -2f, -1f),
            PinDefinition("d2", "D2", -2f, 1f),
            PinDefinition("d3", "D3", -2f, 2f),
          ),
        params = listOf(ParamDefinition("threshold", "Threshold", ParamType.DOUBLE, "2.2", "V", 0.5, 10.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Captures simultaneous multi-channel digital timing diagrams.",
            operatingPrinciple = "Samples D0–D3 against logic threshold and streams waveforms to the Oscilloscope/Analyzer view.",
            characteristics = listOf("4 simultaneous digital channels"),
            applications = listOf("Counter & flip-flop timing", "Shift register verification"),
            advantagesAndLimitations = "Measures timing relative to circuit ground.",
            equations = listOf(FormulaEntry("Sample State", "Bit = 1 if V ≥ V_th else 0", "Digital timing.")),
            practicalExample = "Attach D0–D3 to Q0–Q3 of a 4-bit counter.",
          ),
      ),
      ComponentDefinition(
        typeId = "frequency_counter",
        name = "Frequency Counter",
        defaultPrefix = "FC",
        category = ComponentCategory.INSTRUMENTS,
        summary = "Measures signal frequency in Hz / kHz via rising-edge zero/threshold crossings.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("in", "IN", -2f, 0f),
            PinDefinition("gnd", "GND", 2f, 0f, isGround = true),
          ),
        params = listOf(ParamDefinition("threshold", "Trigger Level", ParamType.DOUBLE, "1.5", "V", -50.0, 50.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Computes periodic signal frequency from transient edge intervals.",
            operatingPrinciple = "Detects successive rising crossings of trigger level and computes f = 1 / ΔT.",
            characteristics = listOf("Live Hz / kHz readout"),
            applications = listOf("555 oscillator tuning", "Clock verification"),
            advantagesAndLimitations = "Requires at least 2 cycles in the transient window.",
            equations = listOf(FormulaEntry("Frequency", "f = 1 / T_period", "Measured from rising crossings.")),
            practicalExample = "Attach to a 555 timer OUT pin to confirm theoretical f = 1.44 / ((R1+2R2)C).",
          ),
      ),
      ComponentDefinition(
        typeId = "voltage_probe",
        name = "Voltage Probe",
        defaultPrefix = "VP",
        category = ComponentCategory.INSTRUMENTS,
        summary = "Single-pin node voltage test probe that streams to Oscilloscope and displays live V.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 2f,
        heightUnits = 2f,
        pins = listOf(PinDefinition("p", "P", 0f, 1f)),
        params = listOf(ParamDefinition("channelName", "Scope Label", ParamType.CHOICE, "Probe", choices = listOf("Probe", "Vout", "Vin", "Vgate", "Vcap"))),
        educationalInfo =
          EducationalInfo(
            purpose = "Compact single-wire probe for inspecting node voltage and plotting on the Oscilloscope.",
            operatingPrinciple = "Samples node potential relative to global circuit ground.",
            characteristics = listOf("Zero circuit loading", "Streams straight to Oscilloscope"),
            applications = listOf("Quick node probing", "Multi-point waveform comparison"),
            advantagesAndLimitations = "Requires a ground reference in the circuit.",
            equations = listOf(FormulaEntry("Node Potential", "V_probe = V_node - V_GND", "Direct nodal readout.")),
            practicalExample = "Drop a Voltage Probe on any wire junction to chart its waveform.",
          ),
      ),
      ComponentDefinition(
        typeId = "current_probe",
        name = "Current Probe",
        defaultPrefix = "IP",
        category = ComponentCategory.INSTRUMENTS,
        summary = "Compact inline current sensor plotting branch current in Amperes/mA.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 2f,
        pins = twoPins,
        params = listOf(),
        educationalInfo =
          EducationalInfo(
            purpose = "Measures and charts branch current without bulky meter graphics.",
            operatingPrinciple = "Low-impedance 5 mΩ inline sensor reporting exact MNA branch current.",
            characteristics = listOf("Negligible voltage drop", "Live mA/A badge"),
            applications = listOf("Capacitor inrush current", "Inductor current ramps"),
            advantagesAndLimitations = "Insert in series with the branch to measure.",
            equations = listOf(FormulaEntry("Branch Current", "I = (V1 - V2) / 0.005 Ω", "Series current probe.")),
            practicalExample = "Place in series with an inductor to view triangular/exponential current waveforms.",
          ),
      ),

      // --- MICROCONTROLLERS & DEVELOPMENT BOARDS ---
      ComponentDefinition(
        typeId = "arduino_uno",
        name = "Arduino Uno",
        defaultPrefix = "MCU",
        category = ComponentCategory.MICROCONTROLLERS,
        summary = "Behavioral firmware model of Arduino Uno (5V GPIO, D9 PWM, D13 LED, A0 analog sense).",
        fidelity = SimulationFidelity.BEHAVIORAL_FIRMWARE,
        widthUnits = 6f,
        heightUnits = 6f,
        pins =
          listOf(
            PinDefinition("v5", "5V", -3f, -2f, isPositivePower = true),
            PinDefinition("gnd", "GND", -3f, 0f, isGround = true),
            PinDefinition("a0", "A0", -3f, 2f),
            PinDefinition("d2", "D2", 3f, -2f),
            PinDefinition("d9", "D9~", 3f, -1f),
            PinDefinition("d12", "D12", 3f, 1f),
            PinDefinition("d13", "D13", 3f, 2f),
          ),
        params =
          listOf(
            ParamDefinition(
              "firmware",
              "Firmware Sketch",
              ParamType.CHOICE,
              "Blink (D13)",
              choices = listOf("Blink (D13)", "PWM Fade (D9)", "Button -> LED (D2->D13)", "Traffic Light (D9,D12,D13)", "Analog Threshold (A0->D13)", "Servo Sweep (D9)"),
            ),
            ParamDefinition("blinkHz", "Clock/Rate Hz", ParamType.DOUBLE, "2.0", "Hz", 0.2, 50.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Behavioral microcontroller model executing selectable embedded sketches driving real electrical GPIO pins.",
            operatingPrinciple = "NOTE: Runs a deterministic behavioral firmware engine (not AVR instruction-set emulation). Output pins D9/D12/D13 drive real 5 V electrical sources into connected LEDs, resistors, transistors, or servos; D2 and A0 read real circuit node voltages.",
            characteristics = listOf("5 V regulated rail & GND", "6 selectable built-in sketches", "Real electrical GPIO loading"),
            applications = listOf("LED blinking & fading", "Sensor-triggered actuators", "Servo sweep demos"),
            advantagesAndLimitations = "Behavioral firmware presets only—does not compile arbitrary C++ sketches.",
            equations = listOf(FormulaEntry("GPIO Drive", "V_out = 5.0 V (HIGH) / 0.0 V (LOW), R_out ≈ 25 Ω", "Real electrical pin drive.")),
            practicalExample = "Wire D13 → 220 Ω → LED → GND and run 'Blink (D13)' or wire a button to D2 with 'Button -> LED'.",
          ),
      ),
      ComponentDefinition(
        typeId = "arduino_nano",
        name = "Arduino Nano",
        defaultPrefix = "NANO",
        category = ComponentCategory.MICROCONTROLLERS,
        summary = "Compact behavioral Arduino Nano (5V) with selectable GPIO & PWM sketches.",
        fidelity = SimulationFidelity.BEHAVIORAL_FIRMWARE,
        widthUnits = 5f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("v5", "5V", -2f, -2f, isPositivePower = true),
            PinDefinition("gnd", "GND", -2f, 2f, isGround = true),
            PinDefinition("a0", "A0", -2f, 0f),
            PinDefinition("d2", "D2", 2f, -2f),
            PinDefinition("d9", "D9~", 2f, 0f),
            PinDefinition("d13", "D13", 2f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("firmware", "Firmware Sketch", ParamType.CHOICE, "Blink (D13)", choices = listOf("Blink (D13)", "PWM Fade (D9)", "Button -> LED (D2->D13)", "Analog Threshold (A0->D13)")),
            ParamDefinition("blinkHz", "Rate Hz", ParamType.DOUBLE, "2.0", "Hz", 0.2, 50.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Breadboard-friendly 5 V behavioral MCU module for compact embedded prototypes.",
            operatingPrinciple = "Behavioral firmware model driving real electrical 5 V GPIO pins.",
            characteristics = listOf("5 V logic", "Behavioral firmware presets"),
            applications = listOf("Wearables", "Compact sensor nodes"),
            advantagesAndLimitations = "Behavioral simulation only (preset sketches).",
            equations = listOf(FormulaEntry("ADC Threshold", "D13 = HIGH if V_A0 ≥ 2.5 V", "In Analog Threshold mode.")),
            practicalExample = "Connect an LDR + 10 kΩ divider to A0 and an LED to D13 in Analog Threshold mode.",
          ),
      ),
      ComponentDefinition(
        typeId = "arduino_mega",
        name = "Arduino Mega",
        defaultPrefix = "MEGA",
        category = ComponentCategory.MICROCONTROLLERS,
        summary = "Extended behavioral 5 V MCU board with multi-channel GPIO outputs.",
        fidelity = SimulationFidelity.BEHAVIORAL_FIRMWARE,
        widthUnits = 6f,
        heightUnits = 6f,
        pins =
          listOf(
            PinDefinition("v5", "5V", -3f, -2f, isPositivePower = true),
            PinDefinition("gnd", "GND", -3f, 0f, isGround = true),
            PinDefinition("a0", "A0", -3f, 2f),
            PinDefinition("d2", "D2", 3f, -2f),
            PinDefinition("d9", "D9~", 3f, -1f),
            PinDefinition("d12", "D12", 3f, 1f),
            PinDefinition("d13", "D13", 3f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("firmware", "Firmware Sketch", ParamType.CHOICE, "Traffic Light (D9,D12,D13)", choices = listOf("Traffic Light (D9,D12,D13)", "Blink (D13)", "PWM Fade (D9)", "Button -> LED (D2->D13)")),
            ParamDefinition("blinkHz", "Cycle Rate Hz", ParamType.DOUBLE, "1.0", "Hz", 0.2, 20.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Multi-pin 5 V behavioral board suited to multi-LED traffic lights and motor interfaces.",
            operatingPrinciple = "Executes behavioral timing state machines driving electrical GPIO pins.",
            characteristics = listOf("5 V GPIO", "Behavioral firmware model"),
            applications = listOf("Multi-channel sequencing", "Robotics"),
            advantagesAndLimitations = "Preset behavioral sketches only.",
            equations = listOf(FormulaEntry("Traffic Sequence", "Green(D9) → Yellow(D12) → Red(D13)", "3-phase state cycle.")),
            practicalExample = "Attach Green, Yellow, and Red LEDs with 220 Ω resistors to D9, D12, and D13.",
          ),
      ),
      ComponentDefinition(
        typeId = "esp32",
        name = "ESP32 DevKit",
        defaultPrefix = "ESP",
        category = ComponentCategory.MICROCONTROLLERS,
        summary = "3.3 V behavioral dual-core Wi-Fi/IoT MCU board model with GPIO & PWM presets.",
        fidelity = SimulationFidelity.BEHAVIORAL_FIRMWARE,
        widthUnits = 6f,
        heightUnits = 6f,
        pins =
          listOf(
            PinDefinition("v33", "3V3", -3f, -2f, isPositivePower = true),
            PinDefinition("gnd", "GND", -3f, 0f, isGround = true),
            PinDefinition("a0", "GPIO34", -3f, 2f),
            PinDefinition("d2", "GPIO4", 3f, -2f),
            PinDefinition("d9", "GPIO18", 3f, -1f),
            PinDefinition("d12", "GPIO19", 3f, 1f),
            PinDefinition("d13", "GPIO2", 3f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("firmware", "Firmware Sketch", ParamType.CHOICE, "Blink (D13)", choices = listOf("Blink (D13)", "PWM Fade (D9)", "Button -> LED (D2->D13)", "Analog Threshold (A0->D13)")),
            ParamDefinition("blinkHz", "Rate Hz", ParamType.DOUBLE, "2.0", "Hz", 0.2, 50.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Models 3.3 V LVCMOS ESP32 GPIO behavior driving external electronics.",
            operatingPrinciple = "Behavioral 3.3 V GPIO & ADC simulator (Wi-Fi radio is not simulated).",
            characteristics = listOf("3.3 V logic level", "1.65 V analog threshold"),
            applications = listOf("3.3 V sensor interfacing", "Low-voltage MOSFET gate drive"),
            advantagesAndLimitations = "Behavioral GPIO simulation only; wireless protocols are not modeled.",
            equations = listOf(FormulaEntry("3.3V Logic", "V_OH = 3.3 V, V_OL = 0 V", "LVCMOS output drive.")),
            practicalExample = "Check how 3.3 V GPIO behaves with a blue LED vs. red LED.",
          ),
      ),
      ComponentDefinition(
        typeId = "rpi_pico",
        name = "Raspberry Pi Pico",
        defaultPrefix = "PICO",
        category = ComponentCategory.MICROCONTROLLERS,
        summary = "RP2040 3.3 V behavioral microcontroller board with GP pins and PWM.",
        fidelity = SimulationFidelity.BEHAVIORAL_FIRMWARE,
        widthUnits = 6f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("v33", "3V3", -3f, -2f, isPositivePower = true),
            PinDefinition("gnd", "GND", -3f, 0f, isGround = true),
            PinDefinition("a0", "ADC0", -3f, 2f),
            PinDefinition("d2", "GP2", 3f, -2f),
            PinDefinition("d9", "GP15", 3f, 0f),
            PinDefinition("d13", "GP25", 3f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("firmware", "Firmware Sketch", ParamType.CHOICE, "Blink (D13)", choices = listOf("Blink (D13)", "PWM Fade (D9)", "Button -> LED (D2->D13)", "Analog Threshold (A0->D13)")),
            ParamDefinition("blinkHz", "Rate Hz", ParamType.DOUBLE, "2.0", "Hz", 0.2, 50.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Behavioral 3.3 V RP2040 board model for LED, PWM, and sensor circuits.",
            operatingPrinciple = "Preset MicroPython/C-style behavioral state machine driving 3.3 V GPIO nodes.",
            characteristics = listOf("3.3 V GPIO", "Behavioral simulation"),
            applications = listOf("PWM dimming", "Sensor thresholding"),
            advantagesAndLimitations = "Behavioral presets only.",
            equations = listOf(FormulaEntry("PWM Output", "GP15 duty modulated 0–100%", "Smooth LED fade.")),
            practicalExample = "Wire GP15 through 100 Ω to an LED and select 'PWM Fade (D9)'.",
          ),
      ),
      ComponentDefinition(
        typeId = "generic_mcu",
        name = "Generic MCU / GPIO",
        defaultPrefix = "MCU",
        category = ComponentCategory.MICROCONTROLLERS,
        summary = "Configurable 3.3 V / 5 V generic microcontroller behavioral block.",
        fidelity = SimulationFidelity.BEHAVIORAL_FIRMWARE,
        widthUnits = 5f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("vcc", "VCC", -2f, -2f, isPositivePower = true),
            PinDefinition("gnd", "GND", -2f, 2f, isGround = true),
            PinDefinition("a0", "AIN", -2f, 0f),
            PinDefinition("d2", "DIN", 2f, -2f),
            PinDefinition("d9", "PWM", 2f, 0f),
            PinDefinition("d13", "DOUT", 2f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("vLogic", "Logic Voltage", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0),
            ParamDefinition("firmware", "Behavior", ParamType.CHOICE, "Blink (D13)", choices = listOf("Blink (D13)", "PWM Fade (D9)", "Button -> LED (D2->D13)", "Analog Threshold (A0->D13)")),
            ParamDefinition("blinkHz", "Rate Hz", ParamType.DOUBLE, "2.0", "Hz", 0.2, 50.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Generic configurable MCU block for arbitrary 1.8 V–12 V logic experiments.",
            operatingPrinciple = "Behavioral GPIO controller tied to real MNA nodes.",
            characteristics = listOf("Adjustable logic voltage"),
            applications = listOf("Custom embedded experiments"),
            advantagesAndLimitations = "Behavioral preset firmware.",
            equations = listOf(FormulaEntry("GPIO", "V_out = V_logic when HIGH", "25 Ω output impedance.")),
            practicalExample = "Adjust Logic Voltage to test 3.3 V vs 5 V MOSFET gate drive.",
          ),
      ),

      // --- CONNECTORS & MISCELLANEOUS ---
      ComponentDefinition(
        typeId = "ground",
        name = "Ground (GND)",
        defaultPrefix = "GND",
        category = ComponentCategory.CONNECTORS,
        summary = "0 V reference node required by nodal circuit analysis.",
        fidelity = SimulationFidelity.PASSIVE_HELPER,
        widthUnits = 2f,
        heightUnits = 2f,
        pins = listOf(PinDefinition("gnd", "GND", 0f, -1f, isGround = true)),
        params = listOf(),
        educationalInfo =
          EducationalInfo(
            purpose = "Establishes the 0.0 V reference potential for all nodal voltage calculations.",
            operatingPrinciple = "All Ground symbols in a circuit belong to the same electrical reference node (Net 0).",
            characteristics = listOf("Required for valid MNA simulation"),
            applications = listOf("Every schematic circuit"),
            advantagesAndLimitations = "Multiple GND symbols automatically tie together.",
            equations = listOf(FormulaEntry("Reference", "V_GND ≡ 0.000 V", "By definition.")),
            practicalExample = "Connect to the negative terminal of your power supply.",
          ),
      ),
      ComponentDefinition(
        typeId = "power_rail",
        name = "Power Rail (VCC)",
        defaultPrefix = "VCC",
        category = ComponentCategory.CONNECTORS,
        summary = "Global DC supply rail terminal (+5V, +3.3V, +9V, +12V) referenced to Ground.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 2f,
        heightUnits = 2f,
        pins = listOf(PinDefinition("vcc", "VCC", 0f, 1f, isPositivePower = true)),
        params = listOf(ParamDefinition("voltage", "Rail Voltage", ParamType.DOUBLE, "5.0", "V", -48.0, 48.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Clean schematic power supply flag referenced directly to global Ground (0 V).",
            operatingPrinciple = "Holds connected net at fixed rail voltage relative to GND.",
            characteristics = listOf("Eliminates long power return wires on schematics"),
            applications = listOf("Digital logic Vcc", "Op-amp +/- rails"),
            advantagesAndLimitations = "Requires a GND node elsewhere in the circuit.",
            equations = listOf(FormulaEntry("Rail Potential", "V_node = V_rail", "Relative to GND.")),
            practicalExample = "Use +5 V Power Rails to feed pull-up resistors cleanly.",
          ),
      ),
      ComponentDefinition(
        typeId = "junction",
        name = "Wire Junction",
        defaultPrefix = "J",
        category = ComponentCategory.CONNECTORS,
        summary = "4-way electrical solder dot for splitting and branching wires cleanly.",
        fidelity = SimulationFidelity.PASSIVE_HELPER,
        widthUnits = 1f,
        heightUnits = 1f,
        pins = listOf(PinDefinition("node", "•", 0f, 0f)),
        params = listOf(),
        educationalInfo =
          EducationalInfo(
            purpose = "Joins three or more wire segments at a single electrical node.",
            operatingPrinciple = "Zero-resistance solder connection; automatically inserted when tapping an existing wire.",
            characteristics = listOf("Single shared electrical net"),
            applications = listOf("Parallel branches", "Feedback taps"),
            advantagesAndLimitations = "Crossing wires without a junction dot remain electrically isolated.",
            equations = listOf(FormulaEntry("KCL at Junction", "Σ I_k = 0", "Net current entering equals zero.")),
            practicalExample = "Drag a wire onto another wire or place a Junction to split a rail.",
          ),
      ),
      ComponentDefinition(
        typeId = "terminal_block",
        name = "Terminal Block (2-Pin)",
        defaultPrefix = "TB",
        category = ComponentCategory.CONNECTORS,
        summary = "Screw terminal header for external board power or load connections.",
        fidelity = SimulationFidelity.PASSIVE_HELPER,
        widthUnits = 3f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("p1", "1", -1f, -1f),
            PinDefinition("p2", "2", -1f, 1f),
          ),
        params = listOf(ParamDefinition("labelText", "Note", ParamType.CHOICE, "EXT", choices = listOf("EXT", "PWR", "LOAD", "SENS"))),
        educationalInfo =
          EducationalInfo(
            purpose = "Marks external wire connection points on a PCB or prototype.",
            operatingPrinciple = "Passive termination pins for clean schematic organization.",
            characteristics = listOf("2 isolated screw terminals"),
            applications = listOf("External power input", "Sensor headers"),
            advantagesAndLimitations = "Passive mechanical connector.",
            equations = listOf(FormulaEntry("Connectivity", "Isolated pins 1 and 2", "Connect externally via wires.")),
            practicalExample = "Use to label input and output ports of an amplifier stage.",
          ),
      ),
      ComponentDefinition(
        typeId = "breadboard_mini",
        name = "Breadboard Strip (5-Tie)",
        defaultPrefix = "BB",
        category = ComponentCategory.CONNECTORS,
        summary = "Solderless 5-hole conductive tie strip uniting connected leads on one node.",
        fidelity = SimulationFidelity.PASSIVE_HELPER,
        widthUnits = 5f,
        heightUnits = 2f,
        pins =
          listOf(
            PinDefinition("h1", "1", -2f, 0f),
            PinDefinition("h2", "2", -1f, 0f),
            PinDefinition("h3", "3", 0f, 0f),
            PinDefinition("h4", "4", 1f, 0f),
            PinDefinition("h5", "5", 2f, 0f),
          ),
        params = listOf(),
        educationalInfo =
          EducationalInfo(
            purpose = "Models a 5-hole solderless breadboard tie strip—all 5 holes are shorted internally.",
            operatingPrinciple = "Spring clips connect holes 1–5 into a single electrical bus node.",
            characteristics = listOf("All 5 holes share one electrical net"),
            applications = listOf("Tinkercad-style breadboard prototyping", "Multi-lead junctions"),
            advantagesAndLimitations = "Do not connect both ends of a single component into the same 5-hole strip!",
            equations = listOf(FormulaEntry("Equipotential Bus", "V₁ = V₂ = V₃ = V₄ = V₅", "Internal spring clip.")),
            practicalExample = "Plug a power wire, two resistor leads, and a probe into holes 1–4.",
          ),
      ),
      ComponentDefinition(
        typeId = "test_point",
        name = "Test Point",
        defaultPrefix = "TP",
        category = ComponentCategory.CONNECTORS,
        summary = "Passive PCB test pad displaying live node voltage when simulated.",
        fidelity = SimulationFidelity.PASSIVE_HELPER,
        widthUnits = 2f,
        heightUnits = 2f,
        pins = listOf(PinDefinition("tp", "TP", 0f, 1f)),
        params = listOf(),
        educationalInfo =
          EducationalInfo(
            purpose = "Provides a dedicated probe pad for inspecting circuit node voltage.",
            operatingPrinciple = "Zero-load pass-through node displaying live node potential.",
            characteristics = listOf("Non-intrusive voltage tag"),
            applications = listOf("Test & calibration points"),
            advantagesAndLimitations = "Requires GND reference in circuit.",
            equations = listOf(FormulaEntry("Node Readout", "V_TP = V_node", "Measured to GND.")),
            practicalExample = "Attach to the output of a voltage regulator.",
          ),
      ),
      ComponentDefinition(
        typeId = "custom_subcircuit_2pin",
        name = "Custom 2-Pin Block",
        defaultPrefix = "SUB",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "User-defined reusable 2-terminal electrical subcircuit module.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("p1", "IN", -2f, 0f),
            PinDefinition("p2", "OUT", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("behavior", "Behavior", ParamType.CHOICE, "RESISTIVE_LOAD", choices = listOf("RESISTIVE_LOAD", "VOLTAGE_SOURCE", "DIODE_DROP")),
            ParamDefinition("resistanceOhms", "Resistance", ParamType.DOUBLE, "1000", "Ω", 0.1, 1e8),
            ParamDefinition("voltageVolts", "Voltage", ParamType.DOUBLE, "5.0", "V", -100.0, 100.0),
            ParamDefinition("forwardDropVolts", "Forward Drop", ParamType.DOUBLE, "0.7", "V", 0.1, 10.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Encapsulates a custom user-defined two-terminal subcircuit behavior.",
            operatingPrinciple = "Solves according to its configured internal resistive, voltage-block, or clamping macromodel.",
            characteristics = listOf("Reusable across circuits", "Editable parameters"),
            applications = listOf("Custom sensors", "Equivalent loads", "Reusable blocks"),
            advantagesAndLimitations = "Create and customize in the Library → Custom Blocks tab.",
            equations = listOf(FormulaEntry("Block Model", "V = f(I, R, V_f)", "Parameterized behavioral block.")),
            practicalExample = "Define a custom 330 Ω LED-safe load module or a 3.3 V drop regulator.",
          ),
      ),
      ComponentDefinition(
        typeId = "custom_subcircuit_3pin",
        name = "Custom 3-Pin Module",
        defaultPrefix = "MOD",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "User-defined 3-terminal divider/attenuator subcircuit module.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("in", "IN", -2f, 0f),
            PinDefinition("out", "OUT", 2f, 0f),
            PinDefinition("gnd", "GND", 0f, 2f, isGround = true),
          ),
        params =
          listOf(
            ParamDefinition("behavior", "Behavior", ParamType.CHOICE, "POTENTIOMETER_DIVIDER", choices = listOf("POTENTIOMETER_DIVIDER")),
            ParamDefinition("resistanceOhms", "Total Resistance", ParamType.DOUBLE, "10000", "Ω", 10.0, 1e7),
            ParamDefinition("dividerRatio", "Output Ratio", ParamType.DOUBLE, "0.5", "", 0.05, 0.95),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Encapsulates a custom 3-terminal voltage scaling or attenuator network.",
            operatingPrinciple = "Scales IN relative to GND according to R_total and divider ratio.",
            characteristics = listOf("True loading impedance", "Reusable custom block"),
            applications = listOf("Sensor conditioning", "Custom attenuator pads"),
            advantagesAndLimitations = "Accounts for downstream load impedance automatically.",
            equations = listOf(FormulaEntry("Unloaded Output", "V_out = ratio · V_in", "Exact divider network.")),
            practicalExample = "Model a 10:1 oscilloscope probe attenuator or sensor bridge.",
          ),
      ),
      ComponentDefinition(
        typeId = "dip_switch_4",
        name = "4-Way DIP Switch",
        defaultPrefix = "DIP",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Four independent slide/rocker switches in an 8-pin DIP package for configuration bits.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("a1", "1A", -2f, -2f),
            PinDefinition("b1", "1B", 2f, -2f),
            PinDefinition("a2", "2A", -2f, -1f),
            PinDefinition("b2", "2B", 2f, -1f),
            PinDefinition("a3", "3A", -2f, 1f),
            PinDefinition("b3", "3B", 2f, 1f),
            PinDefinition("a4", "4A", -2f, 2f),
            PinDefinition("b4", "4B", 2f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("sw1", "Switch 1 Closed", ParamType.BOOLEAN, "true"),
            ParamDefinition("sw2", "Switch 2 Closed", ParamType.BOOLEAN, "false"),
            ParamDefinition("sw3", "Switch 3 Closed", ParamType.BOOLEAN, "false"),
            ParamDefinition("sw4", "Switch 4 Closed", ParamType.BOOLEAN, "false"),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Sets multi-bit hardware addresses, mode jumpers, or parallel digital inputs in compact PCB/breadboard space.",
            operatingPrinciple = "Each channel (1A-1B .. 4A-4B) bridges with ~10 mΩ when closed or opens to >100 MΩ.",
            characteristics = listOf("4 independent SPST channels", "Standard 0.3\" DIP breadboard spacing", "Independently toggleable switches"),
            applications = listOf("I²C / SPI address selection", "4-bit binary DAC / decoder inputs", "Resistor bank selection"),
            advantagesAndLimitations = "Compact hardware configuration; slower than solid-state multiplexers.",
            equations = listOf(FormulaEntry("Channel Conductance", "R_{\\text{on}} \\approx 10\\,\\text{m}\\Omega, \\quad R_{\\text{off}} \\approx 100\\,\\text{M}\\Omega", "Independent per switch 1..4.")),
            practicalExample = "Wire pins 1A..4A to +5 V and 1B..4B to pull-down resistors to enter a 4-bit binary nibble.",
          ),
      ),
      ComponentDefinition(
        typeId = "rotary_switch",
        name = "Rotary Selector (1P4T)",
        defaultPrefix = "ROT",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Single-pole 4-throw rotary switch routing Common (COM) to Position 1, 2, 3, or 4.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("com", "COM", -2f, 0f),
            PinDefinition("p1", "P1", 2f, -2f),
            PinDefinition("p2", "P2", 2f, -1f),
            PinDefinition("p3", "P3", 2f, 1f),
            PinDefinition("p4", "P4", 2f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("position", "Selector Position", ParamType.CHOICE, "1", choices = listOf("1", "2", "3", "4")),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Selects one of four distinct circuit branches, gain resistors, or supply taps with one dial.",
            operatingPrinciple = "Wiper connects COM exclusively to the chosen throw terminal (P1–P4) with ~10 mΩ contact resistance.",
            characteristics = listOf("Break-before-make 4-way selector", "Live position cycling in canvas quick toolbar"),
            applications = listOf("Oscilloscope/meter range selectors", "Multi-frequency tone selectors", "Switched gain attenuators"),
            advantagesAndLimitations = "Mutually exclusive single path; no accidental multi-throw shorts.",
            equations = listOf(FormulaEntry("Routing Rule", "\\text{COM} \\leftrightarrow P_k \\quad (k \\in \\{1,2,3,4\\})", "Unselected throws remain high-Z.")),
            practicalExample = "Connect 4 different capacitors to P1..P4 in an RC oscillator to step through 4 frequency ranges.",
          ),
      ),
      ComponentDefinition(
        typeId = "rgb_led",
        name = "RGB LED (Common Cathode)",
        defaultPrefix = "RGB",
        category = ComponentCategory.SEMICONDUCTORS,
        summary = "Tri-color Red/Green/Blue common-cathode LED mixing live R, G, and B channels in real time.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("r", "R+", -2f, -2f),
            PinDefinition("g", "G+", -2f, 0f),
            PinDefinition("b", "B+", -2f, 2f),
            PinDefinition("cathode", "K-", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("vfRed", "Red Vf", ParamType.DOUBLE, "2.0", "V", 1.4, 3.2),
            ParamDefinition("vfGreen", "Green Vf", ParamType.DOUBLE, "3.0", "V", 1.8, 4.2),
            ParamDefinition("vfBlue", "Blue Vf", ParamType.DOUBLE, "3.2", "V", 2.0, 4.5),
            ParamDefinition("ratedCurrent", "Channel If Max", ParamType.DOUBLE, "0.02", "A", 0.002, 0.1),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Blends independent Red, Green, and Blue emitters sharing one common cathode to display full-spectrum colors.",
            operatingPrinciple = "Three semiconductor LED dies share cathode K-; each color's intensity scales with its anode current.",
            characteristics = listOf("Real additive R+G+B color glow in Schematic, Realistic & Breadboard", "Distinct Vf for Red (~2.0 V) vs Green/Blue (~3.0–3.2 V)"),
            applications = listOf("PWM RGB mood lighting", "Status indicators", "Color mixing experiments"),
            advantagesAndLimitations = "Each anode needs its own series current-limiting resistor to prevent Red from clamping Green/Blue.",
            equations = listOf(FormulaEntry("Additive Mixing", "I_R,\\,I_G,\\,I_B = \\frac{V_s - V_{f,c}}{R_c}", "Use separate series resistors per anode.")),
            practicalExample = "Drive R+, G+, B+ through 330 Ω resistors from PWM or toggle switches with K- tied to GND.",
          ),
      ),
      ComponentDefinition(
        typeId = "ssr_relay",
        name = "Solid-State Relay (SSR)",
        defaultPrefix = "SSR",
        category = ComponentCategory.ELECTROMECHANICAL,
        summary = "Optically isolated zero-bounce Solid-State Relay switching AC or DC load terminals silently.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("in_p", "+CTRL", -2f, -1f),
            PinDefinition("in_n", "-CTRL", -2f, 1f),
            PinDefinition("out1", "LOAD1", 2f, -1f),
            PinDefinition("out2", "LOAD2", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("triggerVoltage", "Trigger Voltage", ParamType.DOUBLE, "3.0", "V", 1.2, 32.0),
            ParamDefinition("onResistance", "On Resistance", ParamType.DOUBLE, "0.2", "Ω", 0.01, 10.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Isolates low-voltage logic control from high-voltage or high-current loads without mechanical contacts or bounce.",
            operatingPrinciple = "When V(+CTRL) - V(-CTRL) reaches Vtrig, an internal optocoupler triggers bidirectional power switches between LOAD1 and LOAD2.",
            characteristics = listOf("Silent solid-state switching", "Galvanic control-to-load isolation", "Bidirectional load switch"),
            applications = listOf("AC heater & lamp switching", "PLC & microcontroller industrial outputs", "No-bounce power switching"),
            advantagesAndLimitations = "No contact arc or wear; slight on-state voltage drop / leakage compared to mechanical relays.",
            equations = listOf(FormulaEntry("Switch Threshold", "R_{\\text{load}} = R_{\\text{on}} \\quad (V_{\\text{ctrl}} \\ge V_{\\text{trig}})", "High impedance (>100 MΩ) when off.")),
            practicalExample = "Apply 5 V across +CTRL/-CTRL to close a 12 V lamp circuit connected across LOAD1 and LOAD2.",
          ),
      ),
      ComponentDefinition(
        typeId = "schmitt_inverter",
        name = "Schmitt Trigger Inverter (74HC14)",
        defaultPrefix = "INV",
        category = ComponentCategory.DIGITAL,
        summary = "Hysteretic logic inverter (74HC14 class) converting noisy or slow analog ramps into crisp digital edges.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("a", "A", -2f, 0f),
            PinDefinition("y", "Y", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("vHigh", "Supply Vdd", ParamType.DOUBLE, "5.0", "V", 1.8, 15.0),
            ParamDefinition("vtPos", "Rising Vt+", ParamType.DOUBLE, "3.0", "V", 0.5, 12.0),
            ParamDefinition("vtNeg", "Falling Vt-", ParamType.DOUBLE, "1.8", "V", 0.2, 10.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Debounces switches, squares slowly varying sensor signals, and builds single-R/C relaxation oscillators.",
            operatingPrinciple = "Output Y switches LOW only when input A rises above Vt+, and switches HIGH only after A falls below Vt-, creating noise-immune hysteresis (Vt+ - Vt-).",
            characteristics = listOf("Distinct positive & negative switching thresholds", "Clean hysteresis memory across simulation steps", "Builds a relaxation oscillator with just 1 R and 1 C"),
            applications = listOf("RC relaxation oscillators", "Pushbutton switch debouncing", "Analog sine-to-square wave shaping"),
            advantagesAndLimitations = "Immune to oscillation on noisy thresholds; hysteresis thresholds scale with Vdd.",
            equations = listOf(FormulaEntry("Hysteresis Window", "V_{\\text{hys}} = V_{T+} - V_{T-}", "Y = 0 V above Vt+, Y = Vdd below Vt-.")),
            practicalExample = "Wire 10 kΩ feedback from Y to A and 10 µF from A to GND to build a blinking square-wave oscillator.",
          ),
      ),
    )
}
