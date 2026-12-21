package com.example.catalog

import com.example.model.ComponentCategory
import com.example.model.ComponentDefinition
import com.example.model.EducationalInfo
import com.example.model.FormulaEntry
import com.example.model.ParamDefinition
import com.example.model.ParamType
import com.example.model.PinDefinition
import com.example.model.SimulationFidelity

object IcAndSourceCatalog {
  private val twoPinsSource =
    listOf(
      PinDefinition("pos", "+", 0f, -2f, isPositivePower = true),
      PinDefinition("neg", "-", 0f, 2f),
    )

  val items: List<ComponentDefinition> =
    listOf(
      // --- INTEGRATED CIRCUITS ---
      ComponentDefinition(
        typeId = "opamp",
        name = "Operational Amplifier",
        defaultPrefix = "U",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "High-gain differential analog op-amp macromodel with rail saturation and feedback stability.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("in_p", "+", -2f, -1f),
            PinDefinition("in_n", "-", -2f, 1f),
            PinDefinition("out", "OUT", 2f, 0f),
            PinDefinition("vcc", "V+", 0f, -2f, isPositivePower = true),
            PinDefinition("vee", "V-", 0f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("gain", "Open-Loop Gain", ParamType.DOUBLE, "100000", "V/V", 100.0, 1e7),
            ParamDefinition("vSatPos", "Default V+ Rail", ParamType.DOUBLE, "12.0", "V", 1.5, 48.0),
            ParamDefinition("vSatNeg", "Default V- Rail", ParamType.DOUBLE, "-12.0", "V", -48.0, 0.0),
            ParamDefinition("rOut", "Output Resistance", ParamType.DOUBLE, "50.0", "Ω", 1.0, 1000.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Amplifies differential voltage; with negative feedback performs precision gain, summing, filtering, and integration.",
            operatingPrinciple = "Drives V_out = A_OL · (V+ - V-), clamped between supply rails V+ and V- (or default ±12 V if rails left open).",
            characteristics = listOf("High input impedance (10 MΩ)", "Low output impedance (50 Ω)", "Virtual short V+ ≈ V- under negative feedback"),
            applications = listOf("Inverting & non-inverting amplifiers", "Active filters", "Differential instrumentation", "Voltage followers"),
            advantagesAndLimitations = "Foundation of analog electronics; output saturates near power supply rails.",
            equations =
              listOf(
                FormulaEntry("Inverting Gain", "A_v = -R_f / R_in", "Feedback resistor Rf to '-', input Rin to '-'."),
                FormulaEntry("Non-Inverting Gain", "A_v = 1 + (R_f / R_g)", "Signal applied to '+' input."),
              ),
            practicalExample = "Connect Rf = 10 kΩ from OUT to '-' and Rin = 1 kΩ from +1 V to '-' for -10 V output.",
          ),
      ),
      ComponentDefinition(
        typeId = "comparator",
        name = "Comparator (LM393)",
        defaultPrefix = "CMP",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Open-collector analog voltage comparator that sinks OUT to GND when V+ < V- and needs a pull-up resistor for HIGH.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("in_p", "+", -2f, -1f),
            PinDefinition("in_n", "-", -2f, 1f),
            PinDefinition("out", "OUT", 2f, 0f),
            PinDefinition("vcc", "V+", 0f, -2f, isPositivePower = true),
            PinDefinition("gnd", "GND", 0f, 2f, isGround = true),
          ),
        params =
          listOf(
            ParamDefinition("vHigh", "Reference Pull-Up V", ParamType.DOUBLE, "5.0", "V", 1.5, 36.0),
            ParamDefinition("hysteresis", "Hysteresis", ParamType.DOUBLE, "0.02", "V", 0.0, 2.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Compares two analog voltages using an open-collector output transistor.",
            operatingPrinciple = "When V+ < V-, the internal NPN sinks OUT strongly to GND (0 V). When V+ > V-, OUT releases high-impedance (Hi-Z) so an external pull-up resistor pulls OUT HIGH.",
            characteristics = listOf("Open-collector output (requires external pull-up resistor)", "Optional hysteresis noise immunity"),
            applications = listOf("Zero-crossing detectors", "Thermostat/light thresholds", "Wired-OR window comparators"),
            advantagesAndLimitations = "Needs a pull-up resistor to output HIGH; allows wired-OR logic across multiple comparators.",
            equations = listOf(FormulaEntry("Decision Rule", "OUT = Hi-Z (pull-up) if V_+ > V_- else GND", "With hysteresis band.")),
            practicalExample = "Add a 1 kΩ pull-up resistor from +5 V to OUT and compare an LDR divider against 2.5 V.",
          ),
      ),
      ComponentDefinition(
        typeId = "timer_555",
        name = "555 Timer IC",
        defaultPrefix = "U",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Classic NE555 timer with real 1/3–2/3 Vcc comparators, RS latch, discharge transistor, and push-pull output.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("gnd", "GND", -2f, 2f, isGround = true),
            PinDefinition("trig", "TRIG", -2f, 0f),
            PinDefinition("out", "OUT", 2f, 0f),
            PinDefinition("reset", "RST", 0f, -2f),
            PinDefinition("ctrl", "CTRL", 2f, 2f),
            PinDefinition("thresh", "THRS", -2f, -1f),
            PinDefinition("disch", "DISC", 2f, -1f),
            PinDefinition("vcc", "VCC", 0f, -2f, isPositivePower = true),
          ).let {
            // Ensure distinct grid offsets for every pin
            listOf(
              PinDefinition("vcc", "VCC", -1f, -3f, isPositivePower = true),
              PinDefinition("reset", "RST", 1f, -3f),
              PinDefinition("thresh", "THRS", -2f, -1f),
              PinDefinition("trig", "TRIG", -2f, 1f),
              PinDefinition("disch", "DISC", 2f, -1f),
              PinDefinition("out", "OUT", 2f, 0f),
              PinDefinition("ctrl", "CTRL", 2f, 1f),
              PinDefinition("gnd", "GND", 0f, 3f, isGround = true),
            )
          },
        params =
          listOf(
            ParamDefinition("defaultVcc", "Fallback VCC", ParamType.DOUBLE, "5.0", "V", 3.0, 18.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Generates precision pulses (monostable), continuous square waves (astable), and PWM waveforms.",
            operatingPrinciple = "Three internal 5 kΩ resistors set thresholds at 1/3 Vcc (TRIG) and 2/3 Vcc (THRS), toggling an internal SR flip-flop that drives OUT and the open-collector DISCH pin. In simulation CTRL defaults internally to 2/3 Vcc (on hardware add a 10 nF bypass cap to GND).",
            characteristics = listOf("Operates from 4.5 V to 16 V", "Sources/sinks up to 200 mA on OUT"),
            applications = listOf("LED flashers & clock oscillators", "Tone/buzzer generators", "Monostable debounce timers"),
            advantagesAndLimitations = "Indestructible workhorse; output HIGH sits ~1.2 V below Vcc on bipolar NE555.",
            equations =
              listOf(
                FormulaEntry("Astable Frequency", "f = 1.44 / ((R₁ + 2·R₂) · C)", "Continuous oscillation frequency."),
                FormulaEntry("Duty Cycle", "D = (R₁ + R₂) / (R₁ + 2·R₂)", "Always > 50% in standard astable."),
                FormulaEntry("Monostable Pulse", "T = 1.1 · R · C", "Single-shot pulse width."),
              ),
            practicalExample = "With R1 = 1 kΩ, R2 = 10 kΩ, C = 10 µF: f ≈ 6.8 Hz LED flasher.",
          ),
      ),
      ComponentDefinition(
        typeId = "vreg_7805",
        name = "Voltage Regulator (7805)",
        defaultPrefix = "VR",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Fixed linear positive voltage regulator maintaining steady regulated DC output.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("vin", "IN", -2f, 0f, isPositivePower = true),
            PinDefinition("gnd", "GND", 0f, 2f, isGround = true),
            PinDefinition("vout", "OUT", 2f, 0f, isPositivePower = true),
          ),
        params =
          listOf(
            ParamDefinition("vOut", "Regulated Voltage", ParamType.DOUBLE, "5.0", "V", 1.2, 24.0),
            ParamDefinition("dropout", "Dropout Voltage", ParamType.DOUBLE, "1.8", "V", 0.1, 4.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Steps down higher unregulated DC voltages to a clean fixed rail (e.g., 5.0 V or 3.3 V).",
            operatingPrinciple = "Internal pass transistor adjusts its drop continuously via bandgap error amplifier.",
            characteristics = listOf("Low noise ripple rejection", "Requires Vin ≥ Vout + Vdropout"),
            applications = listOf("5 V logic rails", "Analog reference rails"),
            advantagesAndLimitations = "Clean and simple; dissipates P = (Vin - Vout)·Iload as heat.",
            equations = listOf(FormulaEntry("Heat Dissipation", "P = (V_in - V_out) · I_load", "Use heatsink for high current.")),
            practicalExample = "9 V battery on IN produces rock-solid 5.0 V on OUT.",
          ),
      ),
      ComponentDefinition(
        typeId = "vreg_lm317",
        name = "Adjustable Regulator (LM317)",
        defaultPrefix = "VR",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Adjustable linear regulator keeping 1.25 V reference between OUT and ADJ.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("vin", "IN", -2f, 0f, isPositivePower = true),
            PinDefinition("adj", "ADJ", 0f, 2f),
            PinDefinition("vout", "OUT", 2f, 0f, isPositivePower = true),
          ),
        params =
          listOf(
            ParamDefinition("vRef", "Reference Vref", ParamType.DOUBLE, "1.25", "V", 1.1, 1.4),
            ParamDefinition("dropout", "Dropout Voltage", ParamType.DOUBLE, "2.0", "V", 0.5, 4.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Sets any output voltage from 1.25 V to 37 V using two external feedback resistors.",
            operatingPrinciple = "Maintains V_OUT - V_ADJ = 1.25 V across resistor R1.",
            characteristics = listOf("1.25 V internal bandgap reference", "Up to 1.5 A output"),
            applications = listOf("Variable benchtop supplies", "Constant current LED drivers"),
            advantagesAndLimitations = "Versatile; linear dissipation requires cooling at large drops.",
            equations = listOf(FormulaEntry("Output Voltage", "V_out = 1.25 · (1 + R₂ / R₁)", "With R1 between OUT and ADJ.")),
            practicalExample = "R1 = 240 Ω and R2 = 720 Ω gives Vout = 1.25 × (1 + 3) = 5.0 V.",
          ),
      ),
      ComponentDefinition(
        typeId = "pwm_controller",
        name = "PWM Controller",
        defaultPrefix = "PWM",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Configurable Pulse-Width Modulation driver IC with adjustable frequency & duty cycle.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("vcc", "VCC", -2f, -1f, isPositivePower = true),
            PinDefinition("gnd", "GND", -2f, 1f, isGround = true),
            PinDefinition("out", "PWM", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("frequency", "PWM Frequency", ParamType.DOUBLE, "500", "Hz", 1.0, 100000.0),
            ParamDefinition("dutyCycle", "Duty Cycle", ParamType.DOUBLE, "50", "%", 1.0, 99.0),
            ParamDefinition("vHigh", "Output High", ParamType.DOUBLE, "5.0", "V", 1.8, 24.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Controls average power delivered to motors, LEDs, and converters by varying pulse width.",
            operatingPrinciple = "Switches output cleanly between 0 V and Vhigh at fixed frequency with duty cycle D = Ton / T.",
            characteristics = listOf("High efficiency switching control", "Average voltage Vavg = D · Vhigh"),
            applications = listOf("DC motor speed control", "LED dimming", "Servo signaling"),
            advantagesAndLimitations = "Minimal switching losses; requires LC or motor inertia for smoothing.",
            equations = listOf(FormulaEntry("Average Voltage", "V_avg = (Duty% / 100) · V_high", "Linear power scaling.")),
            practicalExample = "50% duty at 5 V produces 2.5 V average across a DC motor or filtered RC load.",
          ),
      ),
      ComponentDefinition(
        typeId = "hbridge_driver",
        name = "Motor Driver (L293D)",
        defaultPrefix = "DRV",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Dual-input H-Bridge motor driver allowing forward, reverse, brake, and coast control.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("in1", "IN1", -2f, -1f),
            PinDefinition("in2", "IN2", -2f, 1f),
            PinDefinition("vcc", "VM", 0f, -3f, isPositivePower = true),
            PinDefinition("gnd", "GND", 0f, 3f, isGround = true),
            PinDefinition("out1", "M1", 2f, -1f),
            PinDefinition("out2", "M2", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("vmDefault", "Motor Supply VM", ParamType.DOUBLE, "9.0", "V", 3.0, 36.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Drives bidirectional DC motors from low-power logic signals.",
            operatingPrinciple = "Four internal power switches form an H-bridge: IN1=1,IN2=0 drives forward; IN1=0,IN2=1 reverses.",
            characteristics = listOf("Bidirectional motor rotation", "Isolates MCU GPIO from high motor current"),
            applications = listOf("Robotics drive wheels", "Actuators", "Stepper coils"),
            advantagesAndLimitations = "Protects logic pins; bipolar L293D drops ~1.4 V compared to MOSFET drivers.",
            equations = listOf(FormulaEntry("Bridge Polarity", "V_M1-M2 = ±V_M when IN1 ≠ IN2", "0 V brake when IN1 == IN2.")),
            practicalExample = "Tie IN1 to +5 V and IN2 to GND to spin a DC motor forward at full VM voltage.",
          ),
      ),
      ComponentDefinition(
        typeId = "adc_ic",
        name = "8-Bit ADC",
        defaultPrefix = "ADC",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Analog-to-Digital Converter sampling Vin against Vref into live 8-bit digital code.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("vin", "AIN", -2f, -1f),
            PinDefinition("vref", "VREF", -2f, 1f),
            PinDefinition("gnd", "GND", 0f, 2f, isGround = true),
            PinDefinition("msb", "D7", 2f, -1f),
            PinDefinition("lsb", "D0", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("defaultVref", "Fallback Vref", ParamType.DOUBLE, "5.0", "V", 1.0, 12.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Quantizes a continuous analog voltage into an integer binary representation.",
            operatingPrinciple = "Successive approximation compares Vin against Vref/2^N steps to compute Code = round(255 · Vin / Vref).",
            characteristics = listOf("8-bit resolution (256 levels)", "Displays live hex & decimal reading"),
            applications = listOf("Sensor digitization", "Data acquisition"),
            advantagesAndLimitations = "Quantization step size LSB = Vref / 256.",
            equations = listOf(FormulaEntry("ADC Code", "Code = clamp(round(255 · V_in / V_ref), 0, 255)", "1 LSB = Vref / 256.")),
            practicalExample = "2.5 V input with 5.0 V Vref outputs code 128 (0x80).",
          ),
      ),
      ComponentDefinition(
        typeId = "dac_ic",
        name = "3-Bit Weighted DAC",
        defaultPrefix = "DAC",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "3-bit Digital-to-Analog Converter generating 8 analog voltage steps from 3 binary inputs.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("d3", "MSB", -2f, -1f),
            PinDefinition("d2", "B2", -2f, 0f),
            PinDefinition("d1", "B1", -2f, 1f),
            PinDefinition("vout", "AOUT", 2f, 0f),
            PinDefinition("gnd", "GND", 0f, 2f, isGround = true),
          ),
        params =
          listOf(
            ParamDefinition("vRef", "Reference Vref", ParamType.DOUBLE, "5.0", "V", 1.0, 15.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts 3-bit binary weighted logic inputs into an 8-step analog voltage (0 to 7/8 Vref).",
            operatingPrinciple = "Binary-weighted ladder sums 3 input bits: Vout = Vref · (4·B3 + 2·B2 + B1) / 8.",
            characteristics = listOf("3-bit resolution (8 discrete voltage steps)", "Linear binary-weighted output"),
            applications = listOf("Stepped waveform synthesis", "Programmable voltage references"),
            advantagesAndLimitations = "Stepped output requires low-pass reconstruction filter for smooth audio.",
            equations = listOf(FormulaEntry("Weighted Output", "V_out = V_ref · Code / 8", "Binary weighted ladder (Code 0..7).")),
            practicalExample = "Drive MSB=HIGH, B2=LOW, B1=LOW for Vout = 2.5 V.",
          ),
      ),
      ComponentDefinition(
        typeId = "counter_4bit",
        name = "4-Bit Binary Counter",
        defaultPrefix = "CNT",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Edge-triggered synchronous 4-bit binary counter (Q0–Q3) with reset pin.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("clk", "CLK", -2f, -1f),
            PinDefinition("rst", "RST", -2f, 1f),
            PinDefinition("q0", "Q0", 2f, -2f),
            PinDefinition("q1", "Q1", 2f, -1f),
            PinDefinition("q2", "Q2", 2f, 1f),
            PinDefinition("q3", "Q3", 2f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Counts rising clock edges from 0 to 15 in binary across Q0..Q3.",
            operatingPrinciple = "Each rising edge on CLK increments the 4-bit register mod 16; RST=HIGH resets to 0.",
            characteristics = listOf("4-bit binary outputs (divide-by-2/4/8/16)", "Synchronous rising-edge trigger"),
            applications = listOf("Frequency dividers", "Digital clocks", "LED chasers"),
            advantagesAndLimitations = "Directly drives LEDs via resistors or a 7-segment decoder.",
            equations = listOf(FormulaEntry("Frequency Division", "f_Qn = f_CLK / 2^(n+1)", "Q0 divides by 2, Q3 by 16.")),
            practicalExample = "Connect a 2 Hz clock generator to CLK and watch Q0–Q3 count 0..15 in binary.",
          ),
      ),
      ComponentDefinition(
        typeId = "shift_register",
        name = "4-Bit Shift Register (SIPO)",
        defaultPrefix = "SR",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "4-bit serial-in parallel-out shift register expanding 2 signal wires into 4 clocked parallel outputs.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("data", "DS", -2f, -1f),
            PinDefinition("clk", "SHCP", -2f, 1f),
            PinDefinition("q0", "Q0", 2f, -2f),
            PinDefinition("q1", "Q1", 2f, -1f),
            PinDefinition("q2", "Q2", 2f, 1f),
            PinDefinition("q3", "Q3", 2f, 2f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts a serial bit stream into 4 parallel output states on each rising clock edge.",
            operatingPrinciple = "On every CLK rising edge, Q3←Q2←Q1←Q0←DS (unlatched 4-bit SIPO register).",
            characteristics = listOf("4-bit serial-to-parallel expansion", "Reduces microcontroller pin count"),
            applications = listOf("LED chasers", "Relay expansion", "Serial-to-parallel data capture"),
            advantagesAndLimitations = "Outputs update immediately on each shift clock (no separate output storage latch).",
            equations = listOf(FormulaEntry("Shift Update", "Q[n] <= Q[n-1], Q[0] <= DS", "On rising edge of SHCP.")),
            practicalExample = "Feed a pulse train to DS and a clock to SHCP to watch patterns walk across Q0–Q3.",
          ),
      ),
      ComponentDefinition(
        typeId = "mux_2to1",
        name = "2-to-1 Multiplexer",
        defaultPrefix = "MUX",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Digital selector routing either input A (SEL=0) or B (SEL=1) to output Y.",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("a", "A", -2f, -1f),
            PinDefinition("b", "B", -2f, 1f),
            PinDefinition("sel", "SEL", 0f, 2f),
            PinDefinition("y", "Y", 2f, 0f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Selects one of multiple input signals onto a single output line.",
            operatingPrinciple = "Boolean expression Y = (¬SEL · A) + (SEL · B).",
            characteristics = listOf("Glitch-free logic routing", "Expandable to wider buses"),
            applications = listOf("Bus routing", "ALU operand selection", "Time-division multiplexing"),
            advantagesAndLimitations = "Unidirectional logic selector.",
            equations = listOf(FormulaEntry("Boolean Equation", "Y = (!SEL ∧ A) ∨ (SEL ∧ B)", "2:1 data selector.")),
            practicalExample = "Toggle SEL with a logic switch to alternate between two different clock frequencies on Y.",
          ),
      ),
      ComponentDefinition(
        typeId = "demux_1to2",
        name = "1-to-2 Demultiplexer",
        defaultPrefix = "DMX",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Routes data input D to Y0 (SEL=0) or Y1 (SEL=1).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("d", "D", -2f, 0f),
            PinDefinition("sel", "SEL", 0f, 2f),
            PinDefinition("y0", "Y0", 2f, -1f),
            PinDefinition("y1", "Y1", 2f, 1f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Distributes a single signal onto one of two destination lines.",
            operatingPrinciple = "Y0 = D · ¬SEL, Y1 = D · SEL.",
            characteristics = listOf("Dual exclusive outputs"),
            applications = listOf("Address decoding", "Peripheral chip select"),
            advantagesAndLimitations = "Idle channel stays LOW.",
            equations = listOf(FormulaEntry("Outputs", "Y0 = D·!SEL, Y1 = D·SEL", "Channel routing.")),
            practicalExample = "Route a PWM wave to one of two LEDs using a toggle switch on SEL.",
          ),
      ),
      ComponentDefinition(
        typeId = "decoder_2to4",
        name = "2-to-4 Line Decoder",
        defaultPrefix = "DEC",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Activates one of four outputs (Y0–Y3) matching binary address (A1, A0).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("a0", "A0", -2f, -1f),
            PinDefinition("a1", "A1", -2f, 1f),
            PinDefinition("y0", "Y0", 2f, -2f),
            PinDefinition("y1", "Y1", 2f, -1f),
            PinDefinition("y2", "Y2", 2f, 1f),
            PinDefinition("y3", "Y3", 2f, 2f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts an N-bit binary address into 2^N one-hot select lines.",
            operatingPrinciple = "Only Y[2·A1 + A0] outputs HIGH; all other outputs are LOW.",
            characteristics = listOf("One-hot output encoding"),
            applications = listOf("Memory chip selection", "7-segment & matrix scanning"),
            advantagesAndLimitations = "Active-HIGH one-hot decoding.",
            equations = listOf(FormulaEntry("One-Hot Rule", "Yi = 1 iff (2·A1 + A0) == i", "Exact address match.")),
            practicalExample = "Connect Q0/Q1 of a binary counter to A0/A1 to create a 4-LED sequential chaser.",
          ),
      ),
      ComponentDefinition(
        typeId = "encoder_4to2",
        name = "4-to-2 Priority Encoder",
        defaultPrefix = "ENC",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Encodes highest active input (D0–D3) into 2-bit binary output (A1, A0).",
        fidelity = SimulationFidelity.MIXED_SIGNAL,
        widthUnits = 4f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("d0", "D0", -2f, -2f),
            PinDefinition("d1", "D1", -2f, -1f),
            PinDefinition("d2", "D2", -2f, 1f),
            PinDefinition("d3", "D3", -2f, 2f),
            PinDefinition("a0", "A0", 2f, -1f),
            PinDefinition("a1", "A1", 2f, 1f),
          ),
        params = listOf(ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.8, 12.0)),
        educationalInfo =
          EducationalInfo(
            purpose = "Compresses 4 request lines into a 2-bit binary priority index.",
            operatingPrinciple = "Highest-indexed active input D3 > D2 > D1 > D0 determines (A1, A0).",
            characteristics = listOf("Deterministic priority resolution"),
            applications = listOf("Interrupt controllers", "Keypad scanning"),
            advantagesAndLimitations = "Priority prevents ambiguous simultaneous-key codes.",
            equations = listOf(FormulaEntry("Priority Output", "A1 = D3 ∨ D2, A0 = D3 ∨ (D1 ∧ ¬D2)", "Highest input wins.")),
            practicalExample = "Pressing D3 outputs (A1=1, A0=1) regardless of D0..D2.",
          ),
      ),

      // --- SOURCES & GENERATORS ---
      ComponentDefinition(
        typeId = "dc_voltage_source",
        name = "DC Voltage Source",
        defaultPrefix = "V",
        category = ComponentCategory.SOURCES,
        summary = "Ideal constant DC voltage source with configurable potential.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = twoPinsSource,
        params =
          listOf(
            ParamDefinition("voltage", "Voltage", ParamType.DOUBLE, "5.0", "V", -1000.0, 1000.0),
            ParamDefinition("seriesR", "Internal Resistance", ParamType.DOUBLE, "0.001", "Ω", 1e-5, 1000.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Supplies a fixed potential difference V between its positive (+) and negative (-) terminals.",
            operatingPrinciple = "Enforces V(+) - V(-) = V_set across connected nodes regardless of load current (minus small internal resistance).",
            characteristics = listOf("Constant DC potential", "Configurable internal series resistance (solver floor ≥ 10 µΩ)"),
            applications = listOf("Bench power rails", "Op-amp dual supplies", "Biasing references"),
            advantagesAndLimitations = "Idealized bench supply; avoid shorting + directly to -.",
            equations = listOf(FormulaEntry("KVL Branch", "V_+ - V_- = V_source - I · R_int", "With R_int ≥ 10 µΩ.")),
            practicalExample = "Set to 9 V across a 1 kΩ + 2 kΩ divider to verify 6 V and 3 V node potentials.",
          ),
      ),
      ComponentDefinition(
        typeId = "battery",
        name = "Battery (Cell / 9V)",
        defaultPrefix = "BAT",
        category = ComponentCategory.SOURCES,
        summary = "Realistic battery cell/pack with nominal EMF and internal ESR resistance.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = twoPinsSource,
        params =
          listOf(
            ParamDefinition("preset", "Battery Type", ParamType.CHOICE, "9V Alkaline", choices = listOf("1.5V AA", "3.7V LiPo", "9V Alkaline", "12V SLA")),
            ParamDefinition("voltage", "EMF Voltage", ParamType.DOUBLE, "9.0", "V", 0.5, 48.0),
            ParamDefinition("internalR", "Internal Resistance", ParamType.DOUBLE, "1.2", "Ω", 0.01, 50.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Portable electrochemical energy source powering standalone circuits.",
            operatingPrinciple = "Electrochemical cell maintains open-circuit EMF E, sagging under load according to V = E - I·R_int.",
            characteristics = listOf("Realistic internal ESR models voltage sag under heavy load", "Safe against ideal zero-ohm singularity"),
            applications = listOf("Portable electronics", "LED & microcontroller demos", "Battery pack loads"),
            advantagesAndLimitations = "Finite terminal voltage drop under high current draw.",
            equations = listOf(FormulaEntry("Terminal Voltage", "V_term = E - I · R_internal", "Sags as load current increases.")),
            practicalExample = "A 9 V battery with 1.5 Ω internal R delivers ~8.85 V at 100 mA load.",
          ),
      ),
      ComponentDefinition(
        typeId = "battery_pack",
        name = "Battery Pack (4x AA)",
        defaultPrefix = "BP",
        category = ComponentCategory.SOURCES,
        summary = "Multi-cell 6 V / 4.8 V battery holder for motors, relays, and microcontrollers.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins = twoPinsSource,
        params =
          listOf(
            ParamDefinition("voltage", "Pack Voltage", ParamType.DOUBLE, "6.0", "V", 1.2, 60.0),
            ParamDefinition("internalR", "Pack ESR", ParamType.DOUBLE, "0.6", "Ω", 0.02, 20.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Combines series cells to increase terminal voltage while summing internal resistances.",
            operatingPrinciple = "Four 1.5 V cells in series yield 6.0 V open-circuit voltage.",
            characteristics = listOf("Series cell stacking", "Models multi-cell ESR"),
            applications = listOf("DC motor power", "Arduino Vin supply"),
            advantagesAndLimitations = "Higher voltage than single cell; discharge mismatch reduces pack life.",
            equations = listOf(FormulaEntry("Series Pack", "V_pack = N · V_cell, R_pack = N · R_cell", "For N series cells.")),
            practicalExample = "Powers 5 V–6 V DC motors and servos directly.",
          ),
      ),
      ComponentDefinition(
        typeId = "ac_voltage_source",
        name = "AC Voltage Source",
        defaultPrefix = "VAC",
        category = ComponentCategory.SOURCES,
        summary = "Sinusoidal AC generator supporting both transient waveforms and AC frequency sweeps.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = twoPinsSource,
        params =
          listOf(
            ParamDefinition("amplitude", "Peak Amplitude", ParamType.DOUBLE, "5.0", "V", 0.01, 1000.0),
            ParamDefinition("frequency", "Frequency", ParamType.DOUBLE, "50.0", "Hz", 0.1, 1e7),
            ParamDefinition("offset", "DC Offset", ParamType.DOUBLE, "0.0", "V", -500.0, 500.0),
            ParamDefinition("phase", "Phase", ParamType.DOUBLE, "0.0", "deg", -360.0, 360.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Generates alternating sinusoidal voltage for rectifier, filter, amplifier, and AC frequency analysis.",
            operatingPrinciple = "Outputs v(t) = V_offset + V_peak · sin(2π·f·t + φ) in transient mode and serves as the 1∠0° AC excitation source in AC sweep.",
            characteristics = listOf("Vrms = Vpeak / √2", "Full frequency & phase control"),
            applications = listOf("Rectifier power supplies", "RC/RL/RLC filter Bode testing", "Audio preamps"),
            advantagesAndLimitations = "Pure sinusoidal harmonic source.",
            equations =
              listOf(
                FormulaEntry("Sinusoidal Voltage", "v(t) = V_dc + V_p · sin(2πft + φ)", "Instantaneous time waveform."),
                FormulaEntry("RMS Conversion", "V_rms = V_peak / √2 ≈ 0.707 · V_peak", "Equivalent DC heating power."),
              ),
            practicalExample = "Use 10 Vpk at 60 Hz into a bridge rectifier + capacitor to inspect ripple on the Oscilloscope.",
          ),
      ),
      ComponentDefinition(
        typeId = "dc_current_source",
        name = "DC Current Source",
        defaultPrefix = "I",
        category = ComponentCategory.SOURCES,
        summary = "Constant DC current source injecting fixed current regardless of load impedance.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("out", "+", 0f, -2f),
            PinDefinition("in", "-", 0f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("current", "Current", ParamType.DOUBLE, "0.01", "A", -100.0, 100.0, helperText = "Positive flows out of +"),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Forces a constant current I through its branch into the connected network.",
            operatingPrinciple = "Adjusts terminal voltage automatically as needed to maintain constant current I.",
            characteristics = listOf("Infinite Norton shunt impedance", "Avoid leaving open-circuited"),
            applications = listOf("Norton equivalent testing", "Constant-current LED driving", "Transistor biasing"),
            advantagesAndLimitations = "Open-circuited current sources produce extreme voltages—always provide a return path.",
            equations = listOf(FormulaEntry("Norton Branch", "I_branch = I_set", "Independent of branch voltage.")),
            practicalExample = "Inject 10 mA into a 1 kΩ resistor to observe a precise 10.0 V drop.",
          ),
      ),
      ComponentDefinition(
        typeId = "ac_current_source",
        name = "AC Current Source",
        defaultPrefix = "IAC",
        category = ComponentCategory.SOURCES,
        summary = "Sinusoidal alternating current source for Norton & AC network analysis.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("out", "+", 0f, -2f),
            PinDefinition("in", "-", 0f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("amplitude", "Peak Current", ParamType.DOUBLE, "0.01", "A", 1e-6, 100.0),
            ParamDefinition("frequency", "Frequency", ParamType.DOUBLE, "100.0", "Hz", 0.1, 1e7),
            ParamDefinition("offset", "DC Offset", ParamType.DOUBLE, "0.0", "A", -50.0, 50.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Injects sinusoidal current i(t) = I_dc + I_pk·sin(2πft) into a circuit.",
            operatingPrinciple = "Dual of the AC voltage source for Norton equivalent circuits.",
            characteristics = listOf("Phase-coherent AC excitation"),
            applications = listOf("Parallel RLC resonance", "Photodiode / sensor current modeling"),
            advantagesAndLimitations = "Must have a DC/AC current return path.",
            equations = listOf(FormulaEntry("AC Current", "i(t) = I_dc + I_p · sin(2πft)", "Time-varying current.")),
            practicalExample = "Drive a parallel RLC tank with 1 mA AC to observe impedance peaking at resonance.",
          ),
      ),
      ComponentDefinition(
        typeId = "function_generator",
        name = "Function Generator",
        defaultPrefix = "FG",
        category = ComponentCategory.SOURCES,
        summary = "Multi-waveform signal generator: Sine, Square, Triangle, Sawtooth, and Pulse.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins = twoPinsSource,
        params =
          listOf(
            ParamDefinition("waveform", "Waveform", ParamType.CHOICE, "Sine", choices = listOf("Sine", "Square", "Triangle", "Sawtooth", "Pulse", "DC")),
            ParamDefinition("amplitude", "Peak Amplitude", ParamType.DOUBLE, "5.0", "V", 0.01, 100.0),
            ParamDefinition("frequency", "Frequency", ParamType.DOUBLE, "50.0", "Hz", 0.1, 1e6),
            ParamDefinition("offset", "DC Offset", ParamType.DOUBLE, "0.0", "V", -100.0, 100.0),
            ParamDefinition("dutyCycle", "Pulse Duty %", ParamType.DOUBLE, "50.0", "%", 1.0, 99.0),
            ParamDefinition("phase", "Phase", ParamType.DOUBLE, "0.0", "deg", -360.0, 360.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Laboratory bench signal source for testing filters, amplifiers, logic, and transient response.",
            operatingPrinciple = "Synthesizes periodic mathematical waveforms with programmable amplitude, DC offset, frequency, phase, and duty cycle.",
            characteristics = listOf("5 waveform shapes", "Compatible with Transient & AC Sweep analysis"),
            applications = listOf("RC integrator/differentiator demos", "Audio & filter testing", "PWM/Clock excitation"),
            advantagesAndLimitations = "50 Ω output impedance selectable; ideal voltage source by default.",
            equations =
              listOf(
                FormulaEntry("Square Harmonics", "v(t) = (4·V_p/π) · Σ sin((2k-1)ωt)/(2k-1)", "Rich odd harmonic spectrum."),
              ),
            practicalExample = "Feed a 50 Hz Square wave into an RC low-pass filter to watch exponential charge/discharge curves.",
          ),
      ),
      ComponentDefinition(
        typeId = "clock_generator",
        name = "Clock Generator",
        defaultPrefix = "CLK",
        category = ComponentCategory.SOURCES,
        summary = "Digital square-wave clock reference oscillating cleanly between 0 V and Vhigh.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("out", "CLK", 2f, 0f),
            PinDefinition("gnd", "GND", -2f, 0f, isGround = true),
          ),
        params =
          listOf(
            ParamDefinition("frequency", "Clock Frequency", ParamType.DOUBLE, "10.0", "Hz", 0.2, 1e6),
            ParamDefinition("vHigh", "Logic High", ParamType.DOUBLE, "5.0", "V", 1.2, 24.0),
            ParamDefinition("dutyCycle", "Duty Cycle", ParamType.DOUBLE, "50.0", "%", 5.0, 95.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Drives flip-flops, counters, shift registers, and synchronous digital circuits.",
            operatingPrinciple = "Alternates between 0 V and Vhigh with configurable frequency and duty cycle.",
            characteristics = listOf("Sharp logic transitions", "Unipolar 0..Vhigh swing"),
            applications = listOf("Digital counters", "Shift registers", "PWM timing"),
            advantagesAndLimitations = "Referenced to GND terminal.",
            equations = listOf(FormulaEntry("Period", "T = 1 / f", "Clock cycle duration.")),
            practicalExample = "Drive a 4-bit counter at 5 Hz to step through binary states smoothly.",
          ),
      ),
      ComponentDefinition(
        typeId = "pulse_generator",
        name = "Pulse Generator",
        defaultPrefix = "PLS",
        category = ComponentCategory.SOURCES,
        summary = "Single/periodic rectangular pulse generator with configurable duty & voltage levels.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 3f,
        heightUnits = 4f,
        pins = twoPinsSource,
        params =
          listOf(
            ParamDefinition("vLow", "Low Level", ParamType.DOUBLE, "0.0", "V", -100.0, 100.0),
            ParamDefinition("vHigh", "High Level", ParamType.DOUBLE, "5.0", "V", -100.0, 100.0),
            ParamDefinition("frequency", "Repetition Freq", ParamType.DOUBLE, "20.0", "Hz", 0.1, 1e6),
            ParamDefinition("dutyCycle", "Pulse Width %", ParamType.DOUBLE, "25.0", "%", 1.0, 99.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Tests step response, trigger sensitivity, and duty-cycle averaging.",
            operatingPrinciple = "Outputs Vhigh for D% of each period T = 1/f and Vlow otherwise.",
            characteristics = listOf("Independent Low and High voltage rails", "Adjustable duty cycle"),
            applications = listOf("RLC step response", "555 trigger pulses", "Servo PWM pulses"),
            advantagesAndLimitations = "Periodic repetition.",
            equations = listOf(FormulaEntry("Pulse Width", "t_on = (Duty% / 100) / f", "High duration.")),
            practicalExample = "Set 50 Hz and 7.5% duty between 0 V and 5 V to center a Servo Motor at 90°.",
          ),
      ),
      ComponentDefinition(
        typeId = "vcvs",
        name = "VCVS (Voltage-Controlled V-Source)",
        defaultPrefix = "E",
        category = ComponentCategory.SOURCES,
        summary = "Four-terminal SPICE E-element voltage amplifier: Vout = gain · (V+IN - V-IN).",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("ctrl_p", "+IN", -2f, -1f),
            PinDefinition("ctrl_n", "-IN", -2f, 1f),
            PinDefinition("out_p", "+OUT", 2f, -1f),
            PinDefinition("out_n", "-OUT", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("gain", "Voltage Gain (E)", ParamType.DOUBLE, "2.0", "V/V", -1e4, 1e4),
            ParamDefinition("rOut", "Output Resistance", ParamType.DOUBLE, "0.01", "Ω", 0.0, 1e4),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Models ideal linear voltage amplification, isolation buffers, and transformer/op-amp macromodels.",
            operatingPrinciple = "Senses differential input voltage (V+IN - V-IN) with zero loading current and enforces V+OUT - V-OUT = gain · Vin.",
            characteristics = listOf("Exact MNA branch constraint in DC, AC & Transient", "Bidirectional SPICE 'E' element export/import"),
            applications = listOf("Ideal amplifier blocks", "Differential-to-single-ended conversion", "Linear control loops"),
            advantagesAndLimitations = "Unbounded output unless external supply/clamping is added.",
            equations = listOf(FormulaEntry("VCVS Transfer", "V_{\\text{out}} = A_v \\cdot (V_{+IN} - V_{-IN})", "Linear voltage-controlled voltage gain.")),
            practicalExample = "Apply 2 V between +IN and -IN with gain = 3 to produce 6 V across +OUT and -OUT.",
          ),
      ),
      ComponentDefinition(
        typeId = "vccs",
        name = "VCCS (Voltage-Controlled I-Source)",
        defaultPrefix = "G",
        category = ComponentCategory.SOURCES,
        summary = "Four-terminal SPICE G-element transconductance source: Iout = gm · (V+IN - V-IN).",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("ctrl_p", "+IN", -2f, -1f),
            PinDefinition("ctrl_n", "-IN", -2f, 1f),
            PinDefinition("out_p", "+OUT", 2f, -1f),
            PinDefinition("out_n", "-OUT", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("transconductance", "Transconductance (gm)", ParamType.DOUBLE, "0.01", "S", -100.0, 100.0),
            ParamDefinition("rOut", "Shunt Output R", ParamType.DOUBLE, "1e6", "Ω", 10.0, 1e9),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Models operational transconductance amplifiers (OTAs), gyrators, and small-signal transistor gain stages.",
            operatingPrinciple = "Injects current Iout = gm · (V+IN - V-IN) entering +OUT and returning via -OUT.",
            characteristics = listOf("Pure conductance MNA stamp in DC, AC & Transient", "Bidirectional SPICE 'G' element export/import"),
            applications = listOf("OTA active filters", "Voltage-to-current transmitters (4–20 mA)", "Small-signal FET/BJT models"),
            advantagesAndLimitations = "High output compliance; requires load path between +OUT and -OUT.",
            equations = listOf(FormulaEntry("Transconductance Law", "I_{\\text{out}} = g_m \\cdot (V_{+IN} - V_{-IN})", "Output current proportional to input voltage.")),
            practicalExample = "With gm = 10 mS and +2 V input across a 1 kΩ load, Vload = (0.01 × 2) × 1000 = 20 V.",
          ),
      ),
      ComponentDefinition(
        typeId = "ccvs",
        name = "CCVS (Current-Controlled V-Source)",
        defaultPrefix = "H",
        category = ComponentCategory.SOURCES,
        summary = "Four-terminal SPICE H-element transresistance source: Vout = Rm · Isense.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("ctrl_p", "+IS", -2f, -1f),
            PinDefinition("ctrl_n", "-IS", -2f, 1f),
            PinDefinition("out_p", "+OUT", 2f, -1f),
            PinDefinition("out_n", "-OUT", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("transresistance", "Transresistance (Rm)", ParamType.DOUBLE, "1000.0", "Ω", -1e6, 1e6),
            ParamDefinition("rSense", "Sense Resistance", ParamType.DOUBLE, "0.01", "Ω", 0.0, 100.0),
            ParamDefinition("rOut", "Output Resistance", ParamType.DOUBLE, "0.01", "Ω", 0.0, 1e4),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Converts a sensed input branch current into a proportional output voltage.",
            operatingPrinciple = "Measures current flowing from +IS to -IS and drives V+OUT - V-OUT = Rm · Isense.",
            characteristics = listOf("Exact current-sensing + voltage branch equations", "Bidirectional SPICE 'H' element export/import"),
            applications = listOf("Transimpedance amplifiers", "Current-sense isolated monitors", "H-parameter network models"),
            advantagesAndLimitations = "Input sense branch must carry closed loop current.",
            equations = listOf(FormulaEntry("Transresistance Law", "V_{\\text{out}} = R_m \\cdot I_{\\text{sense}}", "Rm has units of Volts per Amp (Ω).")),
            practicalExample = "Pass 5 mA through +IS→-IS with Rm = 1 kΩ to output 5.0 V across +OUT and -OUT.",
          ),
      ),
      ComponentDefinition(
        typeId = "cccs",
        name = "CCCS (Current-Controlled I-Source)",
        defaultPrefix = "F",
        category = ComponentCategory.SOURCES,
        summary = "Four-terminal SPICE F-element current amplifier: Iout = gain · Isense.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("ctrl_p", "+IS", -2f, -1f),
            PinDefinition("ctrl_n", "-IS", -2f, 1f),
            PinDefinition("out_p", "+OUT", 2f, -1f),
            PinDefinition("out_n", "-OUT", 2f, 1f),
          ),
        params =
          listOf(
            ParamDefinition("gain", "Current Gain (β)", ParamType.DOUBLE, "50.0", "A/A", -1e4, 1e4),
            ParamDefinition("rSense", "Sense Resistance", ParamType.DOUBLE, "0.01", "Ω", 0.0, 100.0),
            ParamDefinition("rOut", "Shunt Output R", ParamType.DOUBLE, "1e6", "Ω", 10.0, 1e9),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Models current mirrors, current conveyors, and linear bipolar current amplification.",
            operatingPrinciple = "Measures branch current Isense entering +IS and mirrors/amplifies gain · Isense across +OUT and -OUT.",
            characteristics = listOf("Low-impedance current-sense input", "Bidirectional SPICE 'F' element export/import"),
            applications = listOf("Current mirrors & multipliers", "Idealized BJT gain blocks", "Norton feedback networks"),
            advantagesAndLimitations = "Output load must provide a current return path.",
            equations = listOf(FormulaEntry("Current Transfer", "I_{\\text{out}} = \\beta \\cdot I_{\\text{sense}}", "Linear current gain.")),
            practicalExample = "Force 1 mA into +IS→-IS with β = 10 to drive 10 mA through an output load resistor.",
          ),
      ),
      ComponentDefinition(
        typeId = "vreg_7905",
        name = "Negative Regulator (7905)",
        defaultPrefix = "REG",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Fixed negative linear voltage regulator (LM79xx series) supplying a clean negative rail relative to GND.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 3f,
        pins =
          listOf(
            PinDefinition("vin", "IN (-)", -2f, 0f),
            PinDefinition("gnd", "GND", 0f, 2f, isGround = true),
            PinDefinition("vout", "OUT (-)", 2f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("vOut", "Regulated |-V|", ParamType.DOUBLE, "5.0", "V", 1.2, 24.0),
            ParamDefinition("dropout", "Dropout Voltage", ParamType.DOUBLE, "1.8", "V", 0.1, 4.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Produces a regulated negative voltage rail (-5 V, -12 V, -15 V) from a more negative unregulated input.",
            operatingPrinciple = "Regulates Vout - Vgnd = -|Vreg| whenever Vin is at least (|Vreg| + Vdropout) below GND.",
            characteristics = listOf("Complement to LM78xx for ± split rails", "Low output ripple & short-circuit protection"),
            applications = listOf("Bipolar ±5 V / ±12 V op-amp rails", "Audio preamplifiers", "Center-tapped bridge supplies"),
            advantagesAndLimitations = "Requires Vin ≤ -(Vout + Vdropout); note 7905 physical TO-220 pinout differs from 7805.",
            equations = listOf(FormulaEntry("Negative Output", "V_{\\text{out}} = -V_{\\text{reg}} \\quad (V_{\\text{in}} \\le -V_{\\text{reg}} - V_{\\text{do}})", "Linear dissipation P = (|Vin| - |Vout|)·I.")),
            practicalExample = "Apply -9 V to IN and 0 V to GND to regulate a steady -5.0 V output for inverting op-amps.",
          ),
      ),
      ComponentDefinition(
        typeId = "tl431",
        name = "TL431 Shunt Reference",
        defaultPrefix = "VR",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Programmable 2.5 V–36 V precision shunt voltage reference regulating REF at 2.495 V.",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 4f,
        heightUnits = 4f,
        pins =
          listOf(
            PinDefinition("ref", "REF", -2f, 0f),
            PinDefinition("cathode", "K", 1f, -2f),
            PinDefinition("anode", "A", 1f, 2f),
          ),
        params =
          listOf(
            ParamDefinition("vRef", "Reference Vref", ParamType.DOUBLE, "2.495", "V", 1.2, 5.0),
            ParamDefinition("rClamp", "Dynamic Impedance", ParamType.DOUBLE, "0.5", "Ω", 0.05, 20.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Precision adjustable Zener-style shunt reference used in SMPS feedback loops and Precision 2.5 V+ regulators.",
            operatingPrinciple = "Acts as an internal 2.495 V bandgap error amplifier driving an open-collector shunt between Cathode (K) and Anode (A).",
            characteristics = listOf("Sharp 2.495 V turn-on knee", "Zero-cross & resistor-divider programmable to 36 V", "1–100 mA shunt sink capacity"),
            applications = listOf("Precision shunt regulators", "Isolated optocoupler SMPS feedback", "Overvoltage crowbar monitors"),
            advantagesAndLimitations = "Much tighter temperature stability and sharper knee than Zener diodes; requires series bias resistor.",
            equations = listOf(FormulaEntry("Programmed Cathode Voltage", "V_{KA} \\approx V_{\\text{ref}} \\left(1 + \\frac{R_1}{R_2}\\right)", "Tie REF directly to K for 2.495 V.")),
            practicalExample = "Wire REF to K and pull up K to +9 V via 1 kΩ to regulate ~2.50 V across the shunt.",
          ),
      ),
      ComponentDefinition(
        typeId = "ina_amp",
        name = "Instrumentation Amp (INA128)",
        defaultPrefix = "INA",
        category = ComponentCategory.INTEGRATED_CIRCUITS,
        summary = "Three-op-amp precision differential instrumentation amplifier with single-resistor gain RG = 50 kΩ / (G - 1).",
        fidelity = SimulationFidelity.FULL_ELECTRICAL,
        widthUnits = 6f,
        heightUnits = 5f,
        pins =
          listOf(
            PinDefinition("in_p", "+IN", -3f, -1f),
            PinDefinition("in_n", "-IN", -3f, 1f),
            PinDefinition("rg1", "RG1", -2f, 2f),
            PinDefinition("rg2", "RG2", 2f, 2f),
            PinDefinition("vcc", "V+", 0f, -2f, isPositivePower = true),
            PinDefinition("vee", "V-", 0f, 2f),
            PinDefinition("ref", "REF", 2f, -2f),
            PinDefinition("out", "OUT", 3f, 0f),
          ),
        params =
          listOf(
            ParamDefinition("gain", "Fallback Gain (RG open)", ParamType.DOUBLE, "10.0", "V/V", 1.0, 10000.0),
            ParamDefinition("rGainScale", "Gain Scale Constant", ParamType.DOUBLE, "50000.0", "Ω", 1000.0, 200000.0),
            ParamDefinition("vSatPos", "Default V+ Rail", ParamType.DOUBLE, "12.0", "V", 2.0, 36.0),
            ParamDefinition("vSatNeg", "Default V- Rail", ParamType.DOUBLE, "-12.0", "V", -36.0, 0.0),
          ),
        educationalInfo =
          EducationalInfo(
            purpose = "Amplifies tiny millivolt differential signals (strain gauges, Wheatstone bridges, shunts) with huge CMRR.",
            operatingPrinciple = "Reads an external gain resistor between RG1 and RG2 to compute G = 1 + 50 kΩ/RG (or uses fallback Gain if RG left open), outputting Vout = Vref + G·(V+IN - V-IN).",
            characteristics = listOf("High differential input impedance (>1 GΩ)", "Single-resistor gain programming (1–10,000×)", "Level-shifted output around REF pin"),
            applications = listOf("Wheatstone bridge load cells", "High-side current shunt sensing", "ECG / biopotential front ends"),
            advantagesAndLimitations = "High common-mode rejection without matched external bridge resistors.",
            equations = listOf(FormulaEntry("Gain & Output", "G = 1 + \\frac{50\\,\\text{k}\\Omega}{R_G}, \\quad V_{\\text{out}} = V_{\\text{REF}} + G(V_{+IN} - V_{-IN})", "Unity gain when RG1/RG2 open with fallback disabled.")),
            practicalExample = "Wire 1 kΩ between RG1 and RG2 for G = 51×, REF to GND, and amplify a 20 mV bridge differential to 1.02 V.",
          ),
      ),
    )
}
