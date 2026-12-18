# VoltLab

**Native Android Electronics Laboratory, Circuit Simulator & Interactive Learning Studio**

![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Target SDK](https://img.shields.io/badge/Target%20SDK-36-02569B)
![Languages](https://img.shields.io/badge/Localization-8%20Languages-00B4D8)
![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)

VoltLab is a 100% offline-ready Android electronics simulator and structured learning laboratory built with **Kotlin** and **Jetpack Compose**. Design schematics on a touch CAD grid, import NI Multisim (`.ms14`–`.ms10`, `.ewprj`) projects and SPICE netlists, solve circuits with a native **Modified Nodal Analysis (MNA)** engine, trace step-by-step algebraic & AC phasor derivations, follow physical breadboard wiring guides, export multi-page PDF and editable Word (`.docx`) lab reports, generate personalized **AI Custom Labs** with a Socratic tutor, and sharpen fault-finding skills across 50 guided lessons and 24 troubleshooting labs.

---

## Screenshots


| Workbench & Navigation | Schematic Editor | Realistic Packages & Overlays |
| :---: | :---: | :---: |
| ![Workbench Home](docs/screenshots/01_workbench_home.png) | ![Circuit Editor Schematic](docs/screenshots/02_circuit_editor_schematic.png) | ![Circuit Editor Realistic](docs/screenshots/03_circuit_editor_realistic.png) |
| **Workbench Home** | **Schematic CAD Canvas** | **Realistic Packages & Flow** |

| Digital Oscilloscope | Analysis Studio & Bode Plots | Component Info & LaTeX Math |
| :---: | :---: | :---: |
| ![Oscilloscope Instrument](docs/screenshots/04_oscilloscope_instrument.png) | ![Analysis Studio Bode](docs/screenshots/05_analysis_studio_bode.png) | ![Component Library Math](docs/screenshots/06_component_library_math.png) |
| **Multi-Channel Oscilloscope** | **AC Sweep & Thevenin Studio** | **Native LaTeX Formula Cards** |

| Guided Learning Curriculum | Theory, Labs & Quizzes | Troubleshooting Repair Bench |
| :---: | :---: | :---: |
| ![Guided Learning Hub](docs/screenshots/07_guided_learning_curriculum.png) | ![Guided Lesson Lab](docs/screenshots/08_guided_lesson_theory_quiz.png) | ![Troubleshooting Lab](docs/screenshots/09_troubleshooting_lab.png) |
| **5-Level Learning Path** | **Interactive Sandboxes & Quizzes** | **Fault Diagnosis & Verification** |

| Interactive Demo Circuits | Themes & Localization | Typography & Support |
| :---: | :---: | :---: |
| ![Demo Circuits Gallery](docs/screenshots/10_demo_circuits_gallery.png) | ![Lab Settings & Themes](docs/screenshots/11_settings_hub_themes.png) | ![Typography & Support](docs/screenshots/12_typography_support.png) |
| **18 Prebuilt Lab Examples** | **Light, Dark, AMOLED & 8 Languages** | **21 Fonts & Support Links** |

| AI Custom Labs | Lab Reports (PDF & DOCX) |
| :---: | :---: |
| ![AI Custom Labs](docs/screenshots/13_ai_custom_labs.png) | ![Lab Report Export](docs/screenshots/14_lab_report_export.png) |
| **Study Guide, Fault Bench & AI Tutor** | **Multi-Page PDF & Word (.docx)** |

---

## Features

### Real-Time MNA & Statistical Simulation Engine
- **DC Operating Point (`DC_OP`)**: Steady-state node voltages, branch currents, component operating regions, and power dissipation.
- **Transient Time-Domain (`TRANSIENT`)**: Reactive Trapezoidal integration with Newton-Raphson solving for diodes, LEDs, Zeners, BJTs, MOSFETs, and op-amps.
- **AC Frequency Sweep & Phasor Analyzer**: Small-signal AC sweeps with Bode magnitude (dB) and phase (°) plots, -3 dB cutoff detection, plus an interactive **AC Phasor & Complex Impedance Studio** rendering polar vector diagrams (RMS/Peak), node & branch phasors, $R + jX$ reactances, power factor, real/reactive power ($P$, $Q$), and $LC$ resonance detection.
- **Step-by-Step Mathematical Circuit Solver**: Deterministic educational solver deriving Ohm's Law, series/parallel simplification, voltage dividers, KCL nodal matrices, KVL loops, Thevenin/Norton equivalents, and RC/RL filter cutoffs grounded directly in MNA telemetry with native LaTeX equations and canvas highlighting.
- **Monte Carlo & Tolerance Analysis**: Deterministic PRNG tolerance simulation across `10–200` trials with `UNIFORM` / `NORMAL` sampling, P5/P50/P95 percentiles, corner worst-case bounds, histograms, and waveform envelopes.
- **Power Dissipation & Overstress Detection**: Continuous rated-limit checks (`SAFE`, `APPROACHING`, `EXCEEDING`, `UNKNOWN`) for power, voltage, and peak/RMS current with canvas badges and dedicated Overstress diagnostics.
- **Parameter Sweeps & Equivalent Extraction**: Automated parameter sweeping across linear or logarithmic ranges plus **Thevenin / Norton** port extraction.
- **Live Canvas Overlays**: Switch instantaneously between Standard, Voltage Heatmap, Animated Current Flow, and Power Dissipation overlays.

### Virtual Benchtop Instruments
- **Digital Oscilloscope**: Multi-channel waveform viewer with per-channel voltage scale & offset, adjustable timebase, rising/falling edge trigger, pan/zoom, freeze/hold, interactive Δt / ΔV cursors, and automatic measurements (frequency, period, Vpp, RMS, average, duty cycle, rise/fall times).
- **Logic Analyzer**: Multi-channel digital timing diagram with configurable logic threshold ($V_{th}$).
- **FFT Spectrum Analyzer**: Fundamental frequency, peak level, estimated THD, and harmonic breakdown.
- **Frequency Counter**: Direct frequency, period, duty cycle, Vpp swing, and edge timing readouts.
- **Digital Multimeter (DMM)**: DC Voltage, AC Voltage (True RMS), DC/AC Current, Resistance, Continuity beep threshold, and Diode junction test.
- **Function Generator**: Live Sine, Square, Triangle, Sawtooth, Pulse, and DC waveform tuning.

### 114 Components, Breadboard Wiring Guide & Engineering Toolkit
- **Three Synchronized Visual Modes**: Toggle seamlessly between **Schematic CAD Symbols**, **Realistic Physical Packages**, and an **Interactive Solderless Breadboard** (`A–J` tie-strips, dual power rails, lead dragging, jumper wiring, and strip-short detection) sharing one underlying circuit topology.
- **Step-by-Step Physical Breadboard Wiring Guide**: Generates numbered, buildable solderless breadboard instructions highlighting each component insertion and jumper wire directly on the interactive breadboard canvas, complete with rail power tips, 555/op-amp pin-1 reminders, and completion tracking.
- **Electronics Formula & Calculator Toolkit**: Built-in interactive toolkit covering Ohm's Law, Voltage Dividers (loaded/unloaded), LED Limiting Resistors, RC/RL Filters, Inverting/Non-Inverting Op-Amps, 555 Astable/Monostable Timers, AC Reactance/Resonance, **4/5-band Resistor Color Code** decoder/encoder, **E12/E24 standard resistor quick-pick chips** in property inspectors, and one-tap **Insert into Schematic** circuit generators — fully localized across all 8 languages.
- **Hierarchical Subcircuits**: Encapsulate sub-circuits into reusable multi-port blocks (`HierarchicalSubcircuitDef`), drill in and out with breadcrumb navigation, choose between shared instance updates or unlinked copies, and expand per instance cleanly in MNA simulation.
- **Smart Auto-Arrange, Canvas Notes & Obstacle-Avoiding Routing**: Topological layer arrangement minimizing wire crossings and overlaps alongside orthogonal outward-stub CAD wire routing and draggable color-tagged schematic annotations with full undo/redo.
- **9 Component Categories & Native LaTeX Renderer**: Passives, Semiconductors, ICs (NE555, Op-Amps, Regulators), Sources, Electromechanical, Meters, Digital Logic, Microcontrollers, and Connectors with offline rendered engineering formulas.

### VoltLab AI Assistant, Custom Labs & Photo Reconstruction (Optional BYOK)
- **Context-Aware Circuit Analysis & Repair**: Inspects circuits, hierarchical blocks, and breadboards; runs MNA simulations, math solver derivations, AC phasor analyses, breadboard wiring guides, electronics toolkit calculations, Monte Carlo studies, overstress scans, and SPICE exports; and executes Undo-backed auto-layout and block refactoring when authorized (`Explain`, `Assist`, and `Build` modes). Features single-row horizontally scrollable component reference chips and LaTeX/ASCII arrow rendering in prose and math (preserving inline code spans).
- **AI Custom Labs (Exam-Prep Generator)**: Describe an upcoming test or weak concept in natural language to build a personalized study guide, worked formulas, misconception warnings, and a simulation-verified faulted/repaired lab. Separates **Challenge Difficulty** (`Beginner`–`Exam-Ready`) from **Knowledge Level** (`None`–`Advanced`) with persisted defaults, pre-flight MNA validation across 12 rule types, auto-repair retries, a searchable **Saved Custom Labs** library, and a read-only **Socratic AI Lab Tutor** with per-lab thread persistence.
- **Photo-to-Circuit Reconstruction**: Select breadboard or paper schematic photos via the zero-permission Android Photo Picker (`PickVisualMedia`) to reconstruct an editable circuit draft with confidence and ambiguity annotations using vision-capable AI models.
- **9 Supported Providers & Keystore Vault**: Configure Gemini, OpenAI, Anthropic, xAI, OpenRouter, MiniMax, Mistral, Alibaba Cloud, or custom OpenAI-compatible endpoints with Android Keystore encryption, live model discovery, and streaming Markdown + LaTeX replies.

### Redesigned Learn Hub, Guided Curriculum & Troubleshooting Coach
- **Organized Learn Hub**: Structured into **Continue / Next Up**, **Personalized Practice** (AI Custom Labs), **Learning Paths** (Guided Learning & Troubleshooting Lab), and **Reference & Calculators** (Toolkit) with consistent Light, Dark, and AMOLED card styling.
- **50 Guided Lessons across 5 Levels (`GuidedCurriculumScreen`)**: Dedicated searchable, filterable (`All`, `To Do`, `L1–L5`) curriculum progressing from Charge, Voltage, and Ohm's Law through KVL/KCL, RC/RL reactance, BJT/MOSFET amplification, 555 timers, and full systems — complete with theory, step-by-step live sandboxes, hints, and quizzes.
- **24 Troubleshooting Challenges & Read-Only Coach**: Practice diagnostics on broken schematics and invoke the strictly read-only **Troubleshooting Coach** separating **Confirmed Faults** from **Possible Causes** with canvas highlights and 5 progressive hint levels.
- **18 Interactive Demos & 6 Starter Templates**: Explore voltage dividers, rectifiers, filters, oscillators, H-bridges, and logic circuits immediately.

### Consolidated Import, Lab Reports (PDF & DOCX), SPICE I/O & Localization
- **Consolidated Workbench Import Popup**: One compact import button beside **New Circuit** opens a clean 5-option picker covering **VoltLab JSON (`.voltlab.json`)**, **NI Multisim (`.ms14`–`.ms10`, `.ewprj`)**, **SPICE Netlist (`.cir` / `.sp`)**, **Photo to Circuit (AI Vision)**, and **Share Link (`voltlab://`)**.
- **NI Multisim Project Import & Multisim SPICE**: Unpacks Multisim XML, ZIP, Zlib, and PKWare DCL (`MSMCompressedElectronicsWorkbenchXML`) containers, maps standard components with schematic coordinate preservation, displays a pre-import preview dialog with honest diagnostics, and exports **Parts & Net Tables** (CSV/Markdown) alongside bidirectional **NI Multisim SPICE dialect** netlists.
- **Laboratory Report PDF & Word (`.docx`) Generator**: Generates structured multi-page **A4 / US Letter** academic PDF lab reports (with in-app `PdfRenderer` preview) and genuinely editable pure-Kotlin OOXML **Microsoft Word (`.docx`)** documents containing schematic diagrams, bill of materials, node voltage/current MNA telemetry, step-by-step math derivations, AC/oscilloscope summaries, overstress diagnostics, and lab notes.
- **Adaptive Tablet & Foldable Side Dock**: Automatically docks Inspector, Analysis Studio, Oscilloscope, Multimeter, Troubleshooting Coach, and VoltLab AI in a resizable side panel on wide viewports (`>= 840.dp`).
- **Bidirectional SPICE Netlists (`.cir` / `.sp`)**: Import and export Standard and Multisim-profile SPICE netlists with passives, sources, semiconductors, `.PARAM`, `.MODEL`, `.SUBCKT`, and line-by-line compatibility diagnostics.
- **Shareable Circuit Links & QR Codes**: Generate compressed `voltlab://circuit?...` links and scannable QR codes (with capacity fallback notice for large schematics) plus one-tap deep-link import.
- **Themes, Typography & 8-Language Localization**: Light, Dark, and true-black AMOLED modes, 8 accent presets, custom HSL accent mixer, **21 Offline Bundled Typefaces**, and instant switching across **Italiano**, **English**, **Русский**, **Français**, **Deutsch**, **Português (Brasil)**, **日本語**, and **简体中文** (**1,703 UI keys** with 100% parity).
- **GitHub Releases Auto-Updater**: Checks [`JuggyBob/VoltLab`](https://github.com/JuggyBob/VoltLab/releases) cleanly in the background (or on demand in **Settings → About**), verifies downloaded APK package name, version, and signing certificate, and hands off to the Android installer.

---

## Architecture

VoltLab uses clean modular package organization under `app/src/main/java/com/example/`:

| Package | Responsibility |
|---|---|
| `model` | Core immutable circuit, simulation, tolerance, subcircuit, breadboard, **custom lab**, theme, font, localization, and preference models |
| `catalog` | 114-component specifications, ratings catalog, 50 guided lessons, 24 troubleshooting challenges, 18 demos, 6 templates, and geometry helpers |
| `simulation` | MNA solver (`DC_OP`, `TRANSIENT`, `AC_SWEEP`), **AC Phasor & Impedance solver**, Monte Carlo engine, Overstress analyzer, Subcircuit expander, Troubleshooting Coach |
| `lab` | **AI Custom Labs** pre-flight validation harness (`CustomLabValidator`) & 12-rule simulation evaluator (`CustomLabEvaluator`) |
| `math` | Step-by-step mathematical circuit derivation solver (`CircuitMathSolver`) grounded in MNA telemetry |
| `multisim` | NI Multisim container unpacker (`PkwareDclExploder`, `MultisimArchiveReader`), component mapper, and `.ms14`–`.ms10` / `.ewprj` importer |
| `breadboard` | Interactive tie-strip/power-rail breadboard layout sync, strip-short detection, and **step-by-step physical wiring guide** |
| `toolkit` | Electronics formulas, Ohm's law, divider, filter, op-amp, 555, AC impedance calculators, E12/E24 color bands & subcircuit generators |
| `spice` | Bidirectional SPICE netlist (`.cir` / `.sp`) parser with **NI Multisim dialect** profile, `.SUBCKT`/`.MODEL`/`.PARAM` resolver, and exporter |
| `layout` | Topological layer auto-arrangement & crossing minimization (`AutoLayoutEngine`) |
| `sharing` | Compressed `voltlab://circuit?...` link codec & pure-Kotlin QR matrix encoder (`QrCodeGenerator`) |
| `vision` | Capability-gated multimodal Photo-to-Circuit netlist draft extractor |
| `data` | Room database v2 (`ProjectRepository`, `CustomLabRepository`, `MIGRATION_1_2`), DataStore preferences (`PreferencesRepository`), JSON/SVG/CSV/Parts-Table, **PDF (`LabReportPdfGenerator`)** & **Word OOXML (`LabReportDocxGenerator`)** exporters |
| `editor` | Reactive `EditorViewModel` coordinating undo/redo stacks, subcircuit drill-down, annotations, wiring state, imports, custom lab verification, and simulation loops |
| `ai` | Optional BYOK VoltLab AI assistant, **Custom Lab generator (`ai/lab/CustomLabGenerator`)**, read-only Socratic Lab Tutor, multi-provider HTTP/SSE clients, Android Keystore vault, Markdown/LaTeX renderer, and circuit tool executor |
| `i18n` | Asset-backed 8-language bundle loader (**1,703 UI keys** each) and runtime `CompositionLocal` localization provider |
| `update` | GitHub Releases checker, `SemVer` comparator, verified APK downloader/installer, and update dialogs |
| `ui` | Jetpack Compose Material 3 screens (including `CustomLabsHubScreen`, `SavedCustomLabsScreen`, `CustomLabStudyScreen`, `CustomLabBenchScreen`, `GuidedCurriculumScreen`), adaptive navigation & tablet dock, schematic/realistic/breadboard renderers, phasor/math/PDF-DOCX/toolkit panels, math layout |

---

## Building from Source

### Prerequisites
- **Android Studio** (Meerkat / Ladybug or newer) or Android SDK CLI tools
- **JDK 11+** (recommended **JDK 17** for Gradle 9.3.1 toolchain compatibility)
- **Android SDK Platform 36** (`compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`)

### Setup & Commands

1. **Clone the repository**
   ```bash
   git clone https://github.com/JuggyBob/VoltLab.git
   cd VoltLab
   ```

2. **Prepare debug keystore (if not yet generated)**
   ```bash
   base64 -d debug.keystore.base64 > debug.keystore
   ```

3. **Run unit & Robolectric tests**
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

4. **Build Debug APK**
   ```bash
   ./gradlew :app:assembleDebug
   ```
   The output APK will be placed under `app/build/outputs/apk/debug/`.

---

## Contributing & Community

Contributions, bug reports, circuit ideas, and translation improvements are welcome!
- Read [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md) before opening a pull request.
- Report bugs or request features via GitHub Issues using the provided templates.
- Security concerns can be reported privately via [`SECURITY.md`](SECURITY.md).

### Support & Channels
- **Repository**: [github.com/JuggyBob/VoltLab](https://github.com/JuggyBob/VoltLab) (consider giving the repo a star!)
- **Developer GitHub**: [github.com/JuggyBob](https://github.com/JuggyBob/)
- **YouTube — JuggyBob**: [youtube.com/@JuggyBob](https://www.youtube.com/@JuggyBob)
- **YouTube — JuggyCode**: [youtube.com/@JuggyCode](https://www.youtube.com/@JuggyCode)

---

## License

VoltLab is licensed under the **Apache License 2.0** — see [`LICENSE`](LICENSE) for details.
