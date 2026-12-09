# VoltLab

**Native Android Electronics Laboratory, Circuit Simulator & Interactive Learning Studio**

![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Target SDK](https://img.shields.io/badge/Target%20SDK-36-02569B)
![Languages](https://img.shields.io/badge/Localization-8%20Languages-00B4D8)
![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)

VoltLab is a 100% offline-ready Android electronics simulator and structured learning laboratory built with **Kotlin** and **Jetpack Compose**. Design schematics on a touch CAD grid, solve circuits with a native **Modified Nodal Analysis (MNA)** engine, inspect signals with virtual benchtop instruments, study rendered mathematical formulas, and sharpen fault-finding skills across 50 guided lessons and 24 troubleshooting labs.

---

## Screenshots

> Add captured screenshots to [`docs/screenshots/`](docs/screenshots/README.md) using the filenames below.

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

---

## Features

### Real-Time MNA Simulation Engine
- **DC Operating Point (`DC_OP`)**: Steady-state node voltages, branch currents, component operating regions, and power dissipation.
- **Transient Time-Domain (`TRANSIENT`)**: Reactive Trapezoidal integration with Newton-Raphson solving for diodes, LEDs, Zeners, BJTs, MOSFETs, and op-amps.
- **AC Frequency Sweep (`AC_SWEEP`)**: Small-signal phasor analysis with Bode magnitude (dB) and phase (°) plots, peak gain, and -3 dB cutoff frequency detection.
- **Parameter Sweeps & Equivalent Extraction**: Automated parameter sweeping across linear or logarithmic ranges plus **Thevenin / Norton** port extraction.
- **Live Canvas Overlays**: Switch instantaneously between Standard, Voltage Heatmap, Animated Current Flow, and Power Dissipation overlays.

### Virtual Benchtop Instruments
- **Digital Oscilloscope**: Multi-channel waveform viewer with per-channel voltage scale & offset, adjustable timebase, rising/falling edge trigger, pan/zoom, freeze/hold, interactive Δt / ΔV cursors, and automatic measurements (frequency, period, Vpp, RMS, average, duty cycle, rise/fall times).
- **Logic Analyzer**: Multi-channel digital timing diagram with configurable logic threshold ($V_{th}$).
- **FFT Spectrum Analyzer**: Fundamental frequency, peak level, estimated THD, and harmonic breakdown.
- **Frequency Counter**: Direct frequency, period, duty cycle, Vpp swing, and edge timing readouts.
- **Digital Multimeter (DMM)**: DC Voltage, AC Voltage (True RMS), DC/AC Current, Resistance, Continuity beep threshold, and Diode junction test.
- **Function Generator**: Live Sine, Square, Triangle, Sawtooth, Pulse, and DC waveform tuning.

### 114 Components & Custom Subcircuits
- **Dual Visual Modes**: Toggle seamlessly between crisp IEC/IEEE **Schematic Symbols** and tactile **Realistic Packages** (color-banded resistors, ceramic/film/electrolytic capacitors, DO-41/DO-35 diodes, TO-92/TO-220 transistors, DIP ICs, and bench meters).
- **Obstacle-Avoiding CAD Wire Routing**: Orthogonal wire routing with outward pin exit stubs and padded component/label clearance.
- **9 Component Categories**: Passives, Semiconductors, Integrated Circuits (NE555, Op-Amps, Regulators), Sources & Generators, Electromechanical, Measurement Instruments, Digital Logic Gates/Flip-Flops, Microcontrollers, and Connectors.
- **Custom Subcircuits**: Create and reuse custom resistive, voltage, clamp, and divider blocks.
- **Native Offline LaTeX Math Renderer**: Built-in parser and Jetpack Compose axis-aligned renderer displaying clean engineering formulas, fractions, roots, Greek symbols, and subscripts completely offline.

### VoltLab AI Assistant (Optional BYOK)
- **Context-Aware Circuit Analysis**: Inspects the active schematic, runs MNA simulations and sweeps via tool calls, diagnoses errors, and performs Undo-backed circuit edits when authorized (`Explain`, `Assist`, and `Build` permission modes).
- **9 Supported Providers & Keystore Vault**: Configure Gemini, OpenAI, Anthropic, xAI, OpenRouter, MiniMax, Mistral, Alibaba Cloud, or custom OpenAI-compatible endpoints with Android Keystore encryption, live model discovery, and streaming Markdown + LaTeX replies.

### Guided Curriculum & Troubleshooting Lab
- **50 Guided Lessons across 5 Levels**: Progress from Charge, Voltage, and Ohm's Law through KVL/KCL, RC/RL reactance, BJT/MOSFET amplification, 555 timers, and full systems — complete with theory, step-by-step live sandboxes, hints, and quizzes.
- **24 Troubleshooting Challenges**: Practice real-world diagnostics on single-fault and multi-fault broken schematics using probes, meters, and automated repair verification.
- **18 Interactive Demos & 6 Starter Templates**: Explore voltage dividers, rectifiers, filters, oscillators, H-bridges, and logic circuits immediately.

### Personalization, Localization & Portability
- **Themes & Accent Mixing**: Light, Dark (neutral charcoal), and true-black AMOLED modes, 8 curated accent presets, and a custom HSL accent mixer.
- **21 Offline Bundled Typefaces**: Sans-serif, monospace, display, and serif typefaces including JetBrains Mono, Space Grotesk, Plus Jakarta Sans, IBM Plex Sans, and more.
- **8-Language Localization**: Instant in-app switching across **Italiano**, **English**, **Русский**, **Français**, **Deutsch**, **Português (Brasil)**, **日本語**, and **简体中文**.
- **Import, Export & Snapshots**: Share `.voltlab.json` schematics, export crisp SVG/PDF schematics and CSV data, and capture/compare operating-state snapshots.
- **GitHub Releases Auto-Updater**: Checks [`JuggyBob/VoltLab`](https://github.com/JuggyBob/VoltLab/releases) cleanly in the background (or on demand in **Settings → About**), verifies downloaded APK package name, version, and signing certificate, and hands off to the Android installer.

---

## Architecture

VoltLab uses clean modular package organization under `app/src/main/java/com/example/`:

| Package | Responsibility |
|---|---|
| `model` | Core immutable circuit, simulation, theme, font, localization, and preference data models |
| `catalog` | 114-component specifications, 50 guided lessons, 24 troubleshooting challenges, 18 demos, and geometry helpers |
| `simulation` | Modified Nodal Analysis solver (`DC_OP`, `TRANSIENT`, `AC_SWEEP`), Newton-Raphson stamps, Bode/FFT/Thevenin math |
| `data` | Room database (`ProjectRepository`), DataStore preferences (`PreferencesRepository`), JSON/SVG/PDF/CSV exporters |
| `editor` | Reactive `EditorViewModel` coordinating undo/redo stacks, wiring state, multi-selection, and simulation loop |
| `ai` | Optional BYOK VoltLab AI assistant, multi-provider HTTP/SSE clients, Android Keystore vault, and circuit tool executor |
| `i18n` | Asset-backed 8-language bundle loader and runtime `CompositionLocal` localization provider |
| `update` | GitHub Releases checker, `SemVer` comparator, verified APK downloader/installer, and update dialogs |
| `ui` | Jetpack Compose Material 3 screens, adaptive navigation (`NavigationBar` / `NavigationRail`), custom canvas & math layout |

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
