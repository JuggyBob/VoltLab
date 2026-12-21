# VoltLab

**Native Android Electronics Laboratory, Circuit Simulator & Interactive Learning Studio**

![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Target SDK](https://img.shields.io/badge/Target%20SDK-36-02569B)
![Languages](https://img.shields.io/badge/Localization-8%20Languages-00B4D8)
![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)

VoltLab is a 100% offline-ready Android electronics simulator and structured learning laboratory built with **Kotlin** and **Jetpack Compose**. Design schematics on a touch CAD grid, simulate **136 electronic components**, import NI Multisim (`.ms14`–`.ms10`, `.ewprj`) projects and SPICE netlists, solve circuits with a native **Modified Nodal Analysis (MNA)** engine, trace step-by-step algebraic & AC phasor derivations, inspect component thermal/protection failure physics, follow physical breadboard wiring guides, export interactive BOM checklists, **KiCad (`.net`)** netlists, and multi-page PDF / editable Word (`.docx`) lab reports, capture real microphone audio or drive audio output signals, master first principles in the **100-lesson Physics of Electronics** curriculum (10 modules, 26 interactive labs, and a full-screen paged quiz), generate personalized **AI Custom Labs** with a Socratic tutor, take timed **Exam / Practical Mode** assessments, and reinforce recall with infinite procedural SM-2 **Spaced-Repetition Quick Drills** across 13 topics, 50 guided lessons, and 24 troubleshooting labs.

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

| AI Custom Labs | Lab Reports (PDF & DOCX) | BOM, KiCad & Checkpoints |
| :---: | :---: | :---: |
| ![AI Custom Labs](docs/screenshots/13_ai_custom_labs.png) | ![Lab Report Export](docs/screenshots/14_lab_report_export.png) | ![BOM & KiCad Export](docs/screenshots/15_bom_kicad_export.png) |
| **Study Guide, Fault Bench & AI Tutor** | **Multi-Page PDF & Word (.docx)** | **BOM Checklist & KiCad Netlist** |

| Live Audio Oscilloscope | Exam / Practical Mode | Quick Drills (SM-2) |
| :---: | :---: | :---: |
| ![Live Audio Oscilloscope](docs/screenshots/16_live_audio_oscilloscope.png) | ![Exam Practical Mode](docs/screenshots/17_exam_practical_mode.png) | ![Quick Drills](docs/screenshots/18_quick_drills.png) |
| **Mic Capture & Real-Time FFT** | **Timed Assessments & Scoring** | **Spaced-Repetition Cards** |

| Physics of Electronics Hub | Physics Interactive Lab | Full-Screen Paged Quiz |
| :---: | :---: | :---: |
| ![Physics Hub](docs/screenshots/19_physics_hub.png) | ![Physics Lesson Lab](docs/screenshots/20_physics_lesson_lab.png) | ![Physics Quiz Pager](docs/screenshots/21_physics_quiz_pager.png) |
| **10 Modules · 100 Lessons** | **Live Sims & Conceptual Models** | **One-Question-at-a-Time Quiz** |

---

## Features

### Real-Time MNA & Statistical Simulation Engine
- **DC Operating Point (`DC_OP`)**: Steady-state node voltages, branch currents, component operating regions, and power dissipation.
- **Transient Time-Domain (`TRANSIENT`)**: Reactive Trapezoidal integration with Newton-Raphson solving for diodes, LEDs, Zeners, BJTs, MOSFETs, and op-amps.
- **AC Frequency Sweep & Phasor Analyzer**: Small-signal AC sweeps with Bode magnitude (dB) and phase (°) plots, -3 dB cutoff detection, plus an interactive **AC Phasor & Complex Impedance Studio** rendering polar vector diagrams (RMS/Peak), node & branch phasors, $R + jX$ reactances, power factor, real/reactive power ($P$, $Q$), and $LC$ resonance detection.
- **Step-by-Step Mathematical Circuit Solver**: Deterministic educational solver deriving Ohm's Law, series/parallel simplification, voltage dividers, KCL nodal matrices, KVL loops, Thevenin/Norton equivalents, and RC/RL filter cutoffs grounded directly in MNA telemetry with native LaTeX equations and canvas highlighting.
- **Monte Carlo & Tolerance Analysis**: Deterministic PRNG tolerance simulation across `10–200` trials with `UNIFORM` / `NORMAL` sampling, P5/P50/P95 percentiles, corner worst-case bounds, histograms, and waveform envelopes.
- **Power Dissipation, Failure Physics & Thermal Estimates**: Continuous rated-limit checks (`SAFE`, `APPROACHING`, `EXCEEDING`, `UNKNOWN`) for power, voltage, and peak/RMS current; interactive **fuse & breaker physics** (`I²t` accumulation with passive exponential cooling `τ = 0.25 s` for `Slow-Blow` / `Thermal` protection, immediate trip for `Fast-Blow`, reset/replace actions in the Inspector); reverse-biased electrolytic `THERMAL_RUNAWAY_RISK` warnings; and steady-state junction temperature estimates ($T_j \approx T_a + P \cdot R_{\theta JA}$) for documented package classes (unrated parts honestly report `UNKNOWN`).
- **Project Checkpoints & A/B Circuit Comparison (`CheckpointCompareSheet`)**: Create, rename, and safely restore named project snapshots (with confirmation, Undo, aligned capture controls, and synchronous pre-capture solving). Compare any checkpoint against the current workspace via structural/parameter/wire/settings diffs (including unconnected component and duplicate-label tracking) and matched `DC_OP`, `AC_SWEEP`, and `TRANSIENT` re-simulation using deterministic `componentLabel.pinId` node matching with explicit unmatched-node warnings.
- **Parameter Sweeps & Equivalent Extraction**: Automated parameter sweeping across linear or logarithmic ranges plus **Thevenin / Norton** port extraction.
- **Live Canvas Overlays**: Switch instantaneously between Standard, Voltage Heatmap, Animated Current Flow, and Power Dissipation overlays.

### Virtual Benchtop Instruments & Real Audio Integration
- **Digital Oscilloscope & Live Audio Input**: Multi-channel simulated waveform viewer with per-channel voltage scale & offset, adjustable timebase, rising/falling edge trigger, pan/zoom, freeze/hold, interactive Δt / ΔV cursors, and automatic measurements — plus a **Live Audio** mode capturing real device microphone samples (`AudioRecord`, selectable `AudioDeviceInfo`, clipping detection, optional runtime `RECORD_AUDIO` permission) with real-time Waveform and FFT (`Hann`/`Hamming`/`Rect`, `512–4096` points) views.
- **Logic Analyzer**: Multi-channel digital timing diagram with configurable logic threshold ($V_{th}$).
- **FFT Spectrum Analyzer**: Fundamental frequency, peak level, estimated THD, and harmonic breakdown (available for both simulated and live audio signals).
- **Frequency Counter**: Direct frequency, period, duty cycle, Vpp swing, and edge timing readouts.
- **Digital Multimeter (DMM)**: DC Voltage, AC Voltage (True RMS), DC/AC Current, Resistance, Continuity beep threshold, and Diode junction test.
- **Redesigned Function Generator & Real Audio Output**: Compact benchtop interface with a live waveform preview (`108.dp`), paired numeric inputs and sliders, unit suffixes, IME-aware layout, Sine/Square/Triangle/Sawtooth/Pulse/DC tuning, and real `AudioTrack` signal synthesis (safe gain clamping, audio focus handling, lifecycle auto-stop; DC outputs `0.0` due to AC coupling).

### 136 Components, Subcircuit Library, Breadboard Wiring Guide & Toolkit
- **Three Synchronized Visual Modes**: Toggle seamlessly between **Schematic CAD Symbols**, **Realistic Physical Packages**, and an **Interactive Solderless Breadboard** (`A–J` tie-strips, dual power rails, compact control bars, lead dragging, jumper wiring, strip-short detection, and hardened viewport math preventing zoom/pan crashes on dense circuits) sharing one underlying circuit topology.
- **Expanded 136-Component Library**: Includes dependent sources (`VCVS`, `VCCS`, `CCVS`, `CCCS`), quartz crystal resonators, center-tapped transformers, circuit protection (`TVS` diodes, `MOV` varistors, resettable `PTC` polyfuses), `7905` negative regulators, `TL431` shunt references, `INA128` instrumentation amplifiers, `74HC14` Schmitt trigger inverters, varactor diodes, P-JFETs, NPN Darlingtons, phototransistors, solar cells, common-cathode RGB LEDs, 4-position DIP switches, multi-position rotary switches, and solid-state relays — all integrated with MNA/AC/SPICE/BOM/KiCad/Overstress/AI tools and Schematic/Realistic rendering.
- **Step-by-Step Physical Breadboard Wiring Guide**: Generates numbered, buildable solderless breadboard instructions highlighting each component insertion and jumper wire directly on the interactive breadboard canvas, complete with rail power tips, 555/op-amp pin-1 reminders, and completion tracking.
- **Electronics Formula & Calculator Toolkit**: Built-in interactive toolkit covering Ohm's Law, Voltage Dividers (loaded/unloaded), LED Limiting Resistors, RC/RL Filters, Inverting/Non-Inverting Op-Amps, 555 Astable/Monostable Timers, AC Reactance/Resonance, **4/5-band Resistor Color Code** decoder/encoder, **E12/E24 standard resistor quick-pick chips** in property inspectors, and one-tap **Insert into Schematic** circuit generators — fully localized across all 8 languages.
- **Hierarchical Subcircuits & Cross-Project Subcircuit Library**: Encapsulate sub-circuits into reusable multi-port blocks (`HierarchicalSubcircuitDef`), drill in and out with breadcrumb navigation, save reusable modules to a versioned Room-backed **Subcircuits** tab inside the Library (categories, tags, favorites, usage counts), and copy/paste across projects via collision-free cloning (`SubcircuitCloneHelper`).
- **Redesigned Value & Component Editors**: Upgraded `FunctionGeneratorSheet`, `QuickValueDialog`, `PropertyInspectorSheet`, and `CustomComponentBuilderDialog` with compact spacing, inline validation, quick presets, uniform toolbar proportions, `>= 48.dp` accessible touch targets, and tactile motion/haptics (`VoltLabMotion`).
- **Smart Auto-Arrange, Canvas Notes & Obstacle-Avoiding Routing**: Topological layer arrangement minimizing wire crossings and overlaps alongside orthogonal outward-stub CAD wire routing and draggable color-tagged schematic annotations with full undo/redo.
- **9 Component Categories & Native LaTeX Renderer**: Passives, Semiconductors, ICs (NE555, Op-Amps, INA, Regulators, References), Sources (Independent & Dependent), Electromechanical, Meters, Digital Logic, Microcontrollers, and Connectors with offline rendered engineering formulas.

### VoltLab AI Assistant, Custom Labs & Photo Reconstruction (Optional BYOK)
- **Context-Aware Circuit Analysis & Repair**: Inspects circuits, hierarchical blocks, and breadboards; runs MNA simulations, math solver derivations, AC phasor analyses, breadboard wiring guides, electronics toolkit calculations, Monte Carlo studies, overstress scans, and SPICE exports; and executes Undo-backed auto-layout and block refactoring when authorized (`Explain`, `Assist`, and `Build` modes). Shows the **active conversation title** directly in the chat header (tap to inspect full title & metadata), renders single-row horizontally scrollable component reference chips, and normalizes prose LaTeX/ASCII arrows while preserving inline code spans.
- **AI Custom Labs (Exam-Prep Generator)**: Describe an upcoming test or weak concept in natural language to build a personalized study guide, worked formulas, misconception warnings, and a simulation-verified faulted/repaired lab. Separates **Challenge Difficulty** (`Beginner`–`Exam-Ready`) from **Knowledge Level** (`None`–`Advanced`) with persisted defaults, pre-flight MNA validation across 12 rule types, auto-repair retries, a searchable **Saved Custom Labs** library, and a read-only **Socratic AI Lab Tutor** with per-lab thread persistence.
- **Photo-to-Circuit Reconstruction**: Select breadboard or paper schematic photos via the zero-permission Android Photo Picker (`PickVisualMedia`) to reconstruct an editable circuit draft with confidence and ambiguity annotations using vision-capable AI models.
- **9 Supported Providers & Keystore Vault**: Configure Gemini, OpenAI, Anthropic, xAI, OpenRouter, MiniMax, Mistral, Alibaba Cloud, or custom OpenAI-compatible endpoints with Android Keystore encryption, live model discovery, and streaming Markdown + LaTeX replies.

### Physics of Electronics, Learn Hub, Exam Mode, Quick Drills & Coach
- **Physics of Electronics — 100 Lessons across 10 Modules (`PhysicsHubScreen`, `PhysicsModuleScreen`, `PhysicsLessonScreen`)**: Offline first-principles curriculum spanning Fundamentals of Electricity, DC Networks, Capacitors, Magnetism & Inductors, Transients, AC & Phasors, Resonance/Filters & AC Power, Semiconductors & Diodes, Transistors & Op-Amps, and Advanced Circuit Physics. Every lesson includes objectives, physical explanations, assumptions/limitations, real-world examples, multiline LaTeX formulas & derivations, worked numerical examples, misconceptions, and takeaways — stored separately in `voltlab_physics_progress` DataStore.
- **26 Read-Only Interactive Physics Demos (`PhysicsDemoEngine`, `PhysicsDemoCard`)**: Clearly distinguishes **16 `LIVE_SIMULATOR`** demos (62 lessons solved through isolated `CircuitSimulator` / `AcPhasorSolver` projects) from **10 `CONCEPTUAL_MODEL`** demos (38 lessons for fields, carrier drift, flux, phasors, energy bands, PN junctions, MOSFETs, and transmission lines), with bounded sliders, live operating-point markers, bar labels, play/pause animation respecting `animationsEnabled`, and reset.
- **Full-Screen Paged Physics Quiz (`PhysicsQuizPager`, `PhysicsQuizEvaluator`)**: One-question-at-a-time quiz mode with smooth directional slide/fade animations, progress bar, tappable step chips, instant per-question **Check Answer** feedback, locale-friendly numeric parsing (comma/dot decimals, Unicode minus, units & tolerance across **300 questions**), anchored **Previous / Next / Finish Quiz** controls, and an animated **Quiz Results** summary page with review jumps and retry.
- **Organized Learn Hub**: Structured into **Continue / Next Up**, **Personalized Practice** (AI Custom Labs & **Quick Drills** with live due-count badge), **Learning Paths** (**Physics of Electronics**, Guided Learning & Troubleshooting Lab), and **Reference & Calculators** (Toolkit) with consistent Light, Dark, and AMOLED card styling.
- **Spaced-Repetition Quick Drills (`QuickDrillScreen`, `QuickDrillGenerator`)**: Room-backed SM-2 scheduler paired with an offline deterministic **procedural drill generator** across **13 concept topics** (`resistor_color_4`, `resistor_color_5`, Ohm's/Power law, dividers, series/parallel, RC/RL time constants, reactance, impedance, LED limiting, formulas, and MNA-grounded circuit analysis), 4/5-band precision resistor cards (down to `±0.1%` and `mΩ`), adaptive cards from troubleshooting/custom-lab/exam misses, and interactive concept mastery filtering.
- **Exam / Practical Mode (`ExamScoringEngine`)**: Launch timed assessments on Troubleshooting Challenges and AI Custom Labs with optional hint lock, live urgency timer pill, separate electrical pass/fail vs. exam policy scoring, abandonment confirmation preserving regular saved progress, and Markdown (`.md`) summary sharing.
- **50 Guided Lessons across 5 Levels (`GuidedCurriculumScreen`)**: Dedicated searchable, filterable (`All`, `To Do`, `L1–L5`) curriculum progressing from Charge, Voltage, and Ohm's Law through KVL/KCL, RC/RL reactance, BJT/MOSFET amplification, 555 timers, and full systems — complete with theory, step-by-step live sandboxes, hints, and quizzes.
- **24 Troubleshooting Challenges & Read-Only Coach**: Practice diagnostics on broken schematics and invoke the strictly read-only **Troubleshooting Coach** separating **Confirmed Faults** from **Possible Causes** with canvas highlights and 5 progressive hint levels.
- **18 Interactive Demos & 6 Starter Templates**: Explore voltage dividers, rectifiers, filters, oscillators, H-bridges, and logic circuits immediately.

### Consolidated Import, BOM & KiCad Export, Lab Reports & Localization
- **Interactive Bill of Materials (BOM) & KiCad Netlist Export (`BomSheet`)**: Real component grouping (excluding non-physical probes), persistent Room-backed shopping checklist with progress indicator, non-mutating E12/E24 nearest-value suggestions, formula-safe CSV/Markdown export, and **KiCad S-expression connectivity netlist (`.net`, version `"E"`)** export with live preview and diagnostics.
- **Consolidated Workbench Import Popup**: One compact import button beside **New Circuit** opens a clean 5-option picker covering **VoltLab JSON (`.voltlab.json`)**, **NI Multisim (`.ms14`–`.ms10`, `.ewprj`)**, **SPICE Netlist (`.cir` / `.sp`)**, **Photo to Circuit (AI Vision)**, and **Share Link (`voltlab://`)**.
- **NI Multisim Project Import & Multisim SPICE**: Unpacks Multisim XML, ZIP, Zlib, and PKWare DCL (`MSMCompressedElectronicsWorkbenchXML`) containers, maps standard components with schematic coordinate preservation, displays a pre-import preview dialog with honest diagnostics, and exports **Parts & Net Tables** (CSV/Markdown) alongside bidirectional **NI Multisim SPICE dialect** netlists.
- **Laboratory Report PDF & Word (`.docx`) Generator**: Generates structured multi-page **A4 / US Letter** academic PDF lab reports (with in-app `PdfRenderer` preview) and genuinely editable pure-Kotlin OOXML **Microsoft Word (`.docx`)** documents containing schematic diagrams, bill of materials, node voltage/current MNA telemetry, step-by-step math derivations, AC/oscilloscope summaries, overstress diagnostics, and lab notes.
- **Adaptive Tablet & Foldable Side Dock**: Automatically docks Inspector, Analysis Studio, Oscilloscope, Multimeter, Troubleshooting Coach, and VoltLab AI in a resizable side panel on wide viewports (`>= 840.dp`).
- **Bidirectional SPICE Netlists (`.cir` / `.sp`)**: Import and export Standard and Multisim-profile SPICE netlists with passives, sources, semiconductors, `.PARAM`, `.MODEL`, `.SUBCKT`, and line-by-line compatibility diagnostics.
- **Shareable Circuit Links & QR Codes**: Generate compressed `voltlab://circuit?...` links and ISO-18004 compliant scannable QR codes (Versions 1–40-L with Penalty Rule 3 evaluation, automatic UTF-8 ECI `#26` encoding, and capacity fallback notice for large schematics) plus one-tap deep-link import.
- **Themes, Typography, Motion & 8-Language Localization**: Light, Dark, and true-black AMOLED modes, 8 accent presets plus interactive custom color wheel with validated `#RGB`/`#RRGGBB`/`#AARRGGBB` HEX input, **21 Offline Bundled Typefaces**, centralized animations & haptics (`VoltLabMotion`, respecting the Animations toggle), and instant switching across **Italiano**, **English**, **Русский**, **Français**, **Deutsch**, **Português (Brasil)**, **日本語**, and **简体中文** (**2,077 UI keys** and **136 localized component bundles** with 100% parity; Physics UI, module metadata, lesson/demo titles, and slider labels localized across all 8 languages while detailed body prose & quiz text currently remain in English for non-English bundles).
- **GitHub Releases Auto-Updater**: Checks [`JuggyBob/VoltLab`](https://github.com/JuggyBob/VoltLab/releases) cleanly in the background (or on demand in **Settings → About**), verifies downloaded APK package name, version, and signing certificate, and hands off to the Android installer.

### Permissions & Known Scope Limitations
- **Permissions**: `INTERNET` (optional BYOK AI & update checks), `REQUEST_INSTALL_PACKAGES` (in-app verified updater), and optional runtime **`RECORD_AUDIO`** (requested only when launching Live Audio Oscilloscope/FFT; audio is processed entirely on-device and never uploaded).
- **KiCad Netlist Scope**: Exports connectivity netlists (`.net`, format version `"E"`) only — not graphical `.kicad_sch` or `.kicad_pcb` layouts.
- **Audio I/O Scope**: Phone microphone/speaker paths are AC-coupled acoustic audio, not calibrated voltage probes or precision DC generators (DC output resolves to `0.0`).
- **Thermal Estimates Scope**: Steady-state $T_j \approx T_a + P \cdot R_{\theta JA}$ estimates apply only to documented package classes; unrated parts return `UNKNOWN`.
- **Exam & Drill Scope**: Exam summaries share as Markdown (`.md`) rather than a custom PDF/DOCX template; spaced-repetition drills intentionally omit background reminder notifications.

---

## Architecture

VoltLab uses clean modular package organization under `app/src/main/java/com/example/`:

| Package | Responsibility |
|---|---|
| `model` | Core immutable circuit, simulation, tolerance, subcircuit, breadboard, **custom lab**, theme, font, localization, and preference models |
| `catalog` | 136-component specifications, ratings catalog, 50 guided lessons, 24 troubleshooting challenges, 18 demos, 6 templates, and geometry helpers |
| `bom` | Interactive **Bill of Materials** grouping, E12/E24 suggestions, formula-safe CSV/MD export (`BomEngine`), and **KiCad `.net` (version `"E"`)** exporter (`KiCadNetlistExporter`) |
| `audio` | Real-time microphone capture (`AudioRecord`), device selection, clipping detection, FFT processing, and safe `AudioTrack` waveform synthesis (`VoltLabAudioEngine`) |
| `exam` | **Exam / Practical Mode** session models (`ExamModels`) and electrical-vs-policy grading engine (`ExamScoringEngine`) |
| `subcircuit` | Cross-project subcircuit collision-free cloning and clipboard serialization (`SubcircuitCloneHelper`) |
| `learning` | Room-backed SM-2 **Spaced-Repetition Quick Drills** scheduler (`SpacedRepetitionEngine`) & 13-topic infinite procedural drill generator (`QuickDrillGenerator`) |
| `physics` | **Physics of Electronics** offline 100-lesson repository (`PhysicsRepository`), isolated DataStore progress (`PhysicsProgressRepository`), 26-evaluator demo engine (`PhysicsDemoEngine`), and locale-aware quiz evaluator (`PhysicsQuizEvaluator`) |
| `simulation` | MNA solver (`DC_OP`, `TRANSIENT`, `AC_SWEEP`), **AC Phasor & Impedance solver**, failure physics (`I²t` fuses/breakers & thermal estimates), Monte Carlo engine, Overstress analyzer, Subcircuit expander, Troubleshooting Coach |
| `lab` | **AI Custom Labs** pre-flight validation harness (`CustomLabValidator`) & 12-rule simulation evaluator (`CustomLabEvaluator`) |
| `math` | Step-by-step mathematical circuit derivation solver (`CircuitMathSolver`) grounded in MNA telemetry |
| `multisim` | NI Multisim container unpacker (`PkwareDclExploder`, `MultisimArchiveReader`), component mapper, and `.ms14`–`.ms10` / `.ewprj` importer |
| `breadboard` | Interactive tie-strip/power-rail breadboard layout sync, strip-short detection, and **step-by-step physical wiring guide** |
| `toolkit` | Electronics formulas, Ohm's law, divider, filter, op-amp, 555, AC impedance calculators, E12/E24 color bands & subcircuit generators |
| `spice` | Bidirectional SPICE netlist (`.cir` / `.sp`) parser with **NI Multisim dialect** profile, `.SUBCKT`/`.MODEL`/`.PARAM` resolver, and exporter |
| `layout` | Topological layer auto-arrangement & crossing minimization (`AutoLayoutEngine`) |
| `sharing` | Compressed `voltlab://circuit?...` link codec & pure-Kotlin QR matrix encoder (`QrCodeGenerator`) |
| `vision` | Capability-gated multimodal Photo-to-Circuit netlist draft extractor |
| `data` | Room database v3 (`MIGRATION_1_2`, `MIGRATION_2_3`, `ProjectRepository`, `CustomLabRepository`, `BomChecklistRepository`, `SubcircuitLibraryRepository`, `ReviewRepository`, `CheckpointComparisonEngine`), DataStore preferences (`PreferencesRepository`), JSON/SVG/CSV/Parts-Table, **PDF (`LabReportPdfGenerator`)** & **Word OOXML (`LabReportDocxGenerator`)** exporters |
| `editor` | Reactive `EditorViewModel` coordinating undo/redo stacks, subcircuit drill-down, annotations, wiring state, imports, custom lab verification, checkpoints, and simulation loops |
| `ai` | Optional BYOK VoltLab AI assistant, **Custom Lab generator (`ai/lab/CustomLabGenerator`)**, read-only Socratic Lab Tutor, active conversation title helper (`AiChatTitleHelper`), multi-provider HTTP/SSE clients, Android Keystore vault, Markdown/LaTeX renderer, and circuit tool executor |
| `i18n` | Asset-backed 8-language bundle loader (**2,077 UI keys**, **136 components**, **50 guided lessons**, and Physics index/module metadata) and runtime `CompositionLocal` localization provider |
| `update` | GitHub Releases checker, `SemVer` comparator, verified APK downloader/installer, and update dialogs |
| `ui` | Jetpack Compose Material 3 screens (`PhysicsHubScreen`, `PhysicsModuleScreen`, `PhysicsLessonScreen`, `PhysicsQuizPager`, `CustomLabsHubScreen`, `SavedCustomLabsScreen`, `CustomLabStudyScreen`, `CustomLabBenchScreen`, `GuidedCurriculumScreen`, `QuickDrillScreen`), sheets (`BomSheet`, `CheckpointCompareSheet`, `FunctionGeneratorSheet`, `OscilloscopeSheet`, `LiveAudioOscilloscopePanel`, `QuickValueDialog`, `VoltLabColorWheelDialog`, `ExamModeComponents`), shared motion/haptics (`VoltLabMotion`), adaptive navigation & tablet dock, schematic/realistic/breadboard renderers (`BreadboardViewportMath`), phasor/math/PDF-DOCX/toolkit panels, multiline LaTeX renderer |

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
