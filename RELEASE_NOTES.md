# VoltLab v3.0.0 Release Notes

**Cumulative changes since [`v2.1.0`](https://github.com/JuggyBob/VoltLab/releases/tag/v2.1.0)**

This major release transforms VoltLab into both a full-featured circuit laboratory and a first-principles electronics textbook. Since `v2.1.0`, VoltLab adds the **100-lesson Physics of Electronics learning path** (with **26 interactive demos** and a **full-screen paged Quiz experience**), expands the simulator to **136 electronic components** (`+22` parts), introduces **infinite procedural spaced-repetition Quick Drills**, **BOM & KiCad netlist export**, **Live Audio Oscilloscope/FFT & Audio Output**, **Exam / Practical Mode**, **failure physics & thermal estimates**, **cross-project Subcircuit Library**, **Checkpoint A/B comparison**, fixes the **Settings manual HEX color picker**, upgrades **Room to v3** plus isolated **Physics DataStore**, and reaches **2,077 UI keys across 8 languages** with **208/208 automated tests passing**.

> **Version note (Why 3.0.0?):** Strictly speaking, the codebase contains no intentional breaking data migrations (Room migrates non-destructively `1 → 2 → 3` and Physics uses its own isolated DataStore). By **feature scope and product identity**, shipping a brand-new 100-lesson physics curriculum alongside 22 new components, audio I/O, BOM/KiCad, Exam Mode, and procedural drills clearly warrants a **v3.0.0** milestone release — though if you follow strict SemVer exclusively for breaking changes, `v2.2.0` would also be valid.

> **Baseline & verification note:** The remote GitHub release page for `v2.1.0` could not be fetched from this environment and the workspace contains no `.git` history, so this comparison is grounded in the repository's documented `v2.1.0` baseline in [`CHANGELOG.md`](CHANGELOG.md) and the current verified codebase state. Debug builds (`:app:assembleDebug`) and local JVM / Robolectric tests (**208 tests across 36 test suites, 0 failures**) passed in the cloud container; full Android Lint, release signing, and physical-device checks remain in the pre-release checklist below.

---

## Highlights Since v2.1.0

- **Physics of Electronics — 100 Lessons, 10 Modules & 26 Interactive Demos (NEW)** — Offline curated first-principles curriculum covering Fundamentals of Electricity through Transistors, Op-Amps, and Advanced Circuit Physics. Includes objectives, physical mechanisms, assumptions/limitations, real-world examples, formatted multiline LaTeX formulas & derivations, worked numerical examples, misconceptions, takeaways, read-only interactive labs (16 `LIVE_SIMULATOR` + 10 `CONCEPTUAL_MODEL` evaluators), and **300 quiz questions** (`MCQ`, `NUMERIC`, `FORMULA`, `PREDICT`).
- **Full-Screen Paged Physics Quiz (NEW)** — Dedicated one-question-at-a-time quiz layout with smooth directional slide/fade animations, animated progress bar, tappable question step chips, optional instant **Check Answer** feedback, anchored **Previous / Next / Finish Quiz** bar, keyboard-safe scrolling, and an animated **Quiz Results** summary page with review jumps and retry.
- **22 New Electronic Components (114 → 136 Total)** — Dependent sources (`VCVS`, `VCCS`, `CCVS`, `CCCS`), quartz crystal, center-tapped transformer, `TVS` diode, `MOV` varistor, resettable `PTC` polyfuse, `7905` negative regulator, `TL431` shunt reference, `INA128` instrumentation amp, `74HC14` Schmitt trigger inverter, varactor, P-JFET, NPN Darlington, phototransistor, solar cell, common-cathode RGB LED, 4-position DIP switch, rotary switch, and SSR relay — wired across MNA, AC sweeps, SPICE, Multisim, BOM, KiCad, Overstress, Schematic/Realistic art, AI tools, and 8-language component bundles.
- **Interactive BOM & KiCad Netlist Export** — Real component grouping, persistent Room shopping checklist, non-mutating E12/E24 suggestions, formula-safe CSV/MD export, and valid **KiCad S-expression netlists (`.net`, format version `"E"`)** with preview and diagnostics.
- **Live Audio Oscilloscope / FFT & Function Generator Audio Output** — Real-time microphone capture (`AudioRecord`, selectable mic device, clipping detection, `Hann`/`Hamming`/`Rect` FFT) and safe `AudioTrack` waveform synthesis (gain clamped, audio focus & lifecycle auto-stop).
- **Exam / Practical Mode** — Timed assessments on Troubleshooting Challenges and AI Custom Labs with optional hint lock, separate electrical vs. policy scoring, safe abandonment, and Markdown (`.md`) summary sharing.
- **Interactive Failure Physics & Thermal Estimates** — `I²t` fuse/breaker accumulation with passive cooling (`τ = 0.25 s`), instant fast-blow tripping, Inspector reset/replace actions, reverse-biased electrolytic runaway warnings, and steady-state $T_j \approx T_a + P \cdot R_{\theta JA}$ estimates for documented package classes.
- **Cross-Project Subcircuit Library & Checkpoint A/B Comparison** — Room-backed reusable **Subcircuits** tab with collision-free cloning, plus snapshot rename/restore with Undo, structural diffs, and matched `DC_OP` / `AC_SWEEP` / `TRANSIENT` re-simulation.
- **Infinite Procedural Spaced-Repetition Quick Drills & Active AI Chat Title** — Room-backed SM-2 flashcards with a 13-topic procedural drill generator (including 4/5-band precision resistors down to `±0.1%`), concept mastery tracking, and the active thread title in the AI chat header.
- **UI/UX Redesign, Motion, Accessibility & Settings HEX Fix** — Compact Function Generator (`108.dp` preview + audio output), refined Breadboard & `42.dp` editor toolbars, aligned Snapshot controls, `VoltLabMotion` haptics/animations, `>= 48.dp` touch targets, multiline LaTeX rendering, and a complete fix for manual **HEX color input** (`#RGB`, `#RRGGBB`, `#AARRGGBB`, validation, alpha preservation, narrow-width header fix).

---

## Detailed Changes Since v2.1.0

### Physics of Electronics (100-Lesson Learning Path)
- **Curriculum Structure (`PhysicsModels`, `PhysicsRepository`, `app/src/main/assets/physics/`)**: 88 offline JSON files (8 index + 80 module bundles) containing **100 distinct lessons** (`phys_m01_l01`–`phys_m10_l10`) across 10 modules, completely independent of AI or internet access.
- **Dedicated Screens (`PhysicsHubScreen`, `PhysicsModuleScreen`, `PhysicsLessonScreen`, `PhysicsQuizPager`)**: Concise entry card on `LearnScreen` opens the Hub (overall progress, recently visited strip, resume button, 10 module cards), Module list (mode badges, duration, best scores, prerequisites), and tabbed Lesson viewer (`Theory`, `Formulas`, `Lab`, `Summary`, `Quiz`).
- **Read-Only Interactive Labs (`PhysicsDemoEngine`, `PhysicsDemoCard`)**: 26 distinct evaluators — **16 `LIVE_SIMULATOR`** (62 lessons) solving isolated `CircuitProject` instances via `CircuitSimulator` / `AcPhasorSolver` and **10 `CONCEPTUAL_MODEL`** (38 lessons) for fields, drift, flux, phasors, bands, PN junctions, MOSFETs, and transmission lines. Includes live operating-point markers, bar-chart labels, symmetric wave bounds, slider reset per lesson, and dynamic `animationsEnabled` handling.
- **Full-Screen Paged Quiz (`PhysicsQuizPager`, `PhysicsQuizEvaluator`)**: Each question occupies the full viewport height inside the Quiz tab (hiding the lesson Prev/Next bar to avoid duplicate navigation), with directional slide/fade animations, tappable numbered step chips, instant per-question **Check Answer** feedback, locale-friendly numeric grading (comma/dot decimals, Unicode minus, trailing units, tolerance), and an animated **Quiz Results** summary page with review jumps, **Retry Quiz**, and **Next Lesson**.
- **Isolated Persistence (`PhysicsProgressRepository`)**: Uses its own DataStore (`voltlab_physics_progress`), leaving Guided Learning, Troubleshooting, Quick Drill, Room, and Workbench data untouched.

### Simulator, Engineering Tools & Learning Upgrades
- **22 New Electronic Components (114 → 136)**: Full integration across MNA/AC solvers, ratings/overstress, Schematic & Realistic renderers (`0°–270°`), BOM/KiCad, SPICE (`E`/`G`/`F`/`H`/`J`), Multisim, AI tooling, and 8 language component bundles.
- **BOM & KiCad Export (`BomEngine`, `KiCadNetlistExporter`, `BomSheet`)**: Grouped shopping checklist persisted in Room, E12/E24 suggestions, formula-safe CSV/MD exports, and KiCad `.net` (format version `"E"`) netlists.
- **Live Audio I/O (`VoltLabAudioEngine`, `LiveAudioOscilloscopePanel`, `FunctionGeneratorSheet`)**: Optional `RECORD_AUDIO` mic capture with FFT (`512–4096`, `Hann`/`Hamming`/`Rect`) and safe `AudioTrack` output.
- **Exam / Practical Mode (`ExamModels`, `ExamScoringEngine`, `ExamModeComponents`)**: Timed practical exams on Troubleshooting Challenges and AI Custom Labs with optional hint lock and Markdown export.
- **Failure Physics & Thermal Estimates**: `I²t` fuse/breaker trip + exponential cooling, electrolytic reverse-bias warnings, and steady-state $T_j$ estimates for documented packages.
- **Subcircuit Library & Checkpoint A/B Comparison**: Reusable cross-project subcircuits (`SubcircuitCloneHelper`) and matched snapshot comparison (`CheckpointComparisonEngine`).
- **Procedural Quick Drills (`QuickDrillGenerator`, `SpacedRepetitionEngine`)**: Room-backed SM-2 flashcards across 13 topics with concept mastery bars and adaptive missed-exercise cards.

### Bug Fixes & Hardening
- **Settings Manual HEX Color Input (`Color.kt`, `VoltLabColorWheelDialog`, `SettingsSubscreens`)**: Fixed signed input acceptance (`"-12345"`/`"+12345"`), removed `raw.take(7)` truncation so `#AARRGGBB` works, preserved exact RGB/alpha via `exactHexColor` + `toHexArgb()`, prevented narrow (`360dp`) header clipping of the HEX toggle, added `IME Done` dismissal, inline validation hint/error text, and disabled Confirm on invalid input.
- **Physics Engine, Assets & Layout Bug Hunt Fixes**:
  - Fixed 20 escaped `\t` (`\text` / `\tau`) LaTeX strings across `m01`, `m02`, `m05`, and `m09` (0 escape defects across all 88 JSON files).
  - Fixed missing `phaseRad` argument in `evalConductorDrift`, wrong `runTransientBatch` parameter (`durationSec`), `OscilloscopeSample.netVoltages` lookup, and symmetric negative bounds in `evalFaradayFlux`.
  - Added live resonance operating-point dot (`i_pct`), replaced fragile operating-point `?:` chaining with explicit demo-specific coordinate pairs, added bar-chart readout labels, keyed slider state per lesson `spec`, paused animated demos dynamically when `animationsEnabled` turns off, and enforced `>= 48.dp` touch height on recently visited chips.
  - Resolved `ShowChart` deprecation and redundant `.toFloat()` warnings.
- **Prior Stabilization Fixes (Retained Since v2.1.0)**: QR Code ISO-18004 Rule 3 & UTF-8 ECI compliance, synchronous pre-capture snapshot solving, Multisim null-coordinate guards, Breadboard zoom/pan viewport crash hardening, AI prose LaTeX sanitization, locale-independent plain decimal formatting, `MnaEngine` transient state guard, and `VoltLabMotion` animation scope fixes.

---

## Localization, Database & Testing

- **UI Localization**: **100% key and format-specifier parity** across all 8 languages (`en`, `it`, `ru`, `fr`, `de`, `pt_br`, `ja`, `zh_cn`) at **2,077 UI keys** (up from 1,703 in `v2.1.0` and 2,026 in `v2.2.0`), **136 localized component specs**, and **50 localized guided lessons**.
- **Physics Curriculum Localization**: All 10 module titles/subtitles/descriptions/prerequisites, all 100 lesson/demo titles, and all demo parameter labels are translated across all 8 languages. Detailed body prose, worked examples, misconceptions, takeaways, demo captions/notes, and quiz text in the 7 non-English bundles currently retain verified English source text.
- **Databases**: Room `VoltLabDatabase` upgraded non-destructively **v2 → v3** (`bom_checklist_items`, `saved_subcircuits`, `review_cards`); Physics progress stored separately in `voltlab_physics_progress` DataStore.
- **Permissions**: `INTERNET`, `REQUEST_INSTALL_PACKAGES`, and optional runtime `RECORD_AUDIO` (on-device audio only).
- **Automated Verification**: **`./gradlew :app:testDebugUnitTest`** — **208/208 tests passing across 36 test suites (0 failures, 0 errors, 0 skipped)**; **`./gradlew :app:assembleDebug`** and **`compile_applet`** succeeded.

---

## Known Limitations

- **Non-English Physics Body Prose**: In the 7 non-English bundles, Physics UI chrome, module metadata, lesson/demo titles, and slider labels are translated, while detailed body prose, worked examples, and quiz text currently remain in verified English.
- **Hybrid Trace Plotting on 4 Live Sims**: `sim_rl_transient`, `sim_rlc_transient`, `sim_half_wave_rectifier`, and `sim_bjt_common_emitter` confirm convergence through real `CircuitSimulator` solves while supplementing plotted waveforms with analytical expressions.
- **KiCad Export**: Outputs connectivity netlists (`.net`, format version `"E"`) only, not `.kicad_sch` or `.kicad_pcb` layouts.
- **Audio & Thermal Scope**: Phone mic/speaker audio is AC-coupled acoustic audio (not calibrated metering or DC output); steady-state $T_j$ estimates apply only to documented package classes.
- **Exam & Drill Scope**: Exam summaries export as Markdown (`.md`); spaced-repetition drills omit background reminder notifications.
- **Offline Static Curriculum**: All 100 Physics lessons are bundled offline with no AI generation or cloud sync.

---

## Pre-Release Checklist (Before Tagging Public Release)

- [ ] **Bump `versionCode` / `versionName` & verify `applicationId`** in `app/build.gradle.kts` (currently `versionCode = 2`, `versionName = "1.0.1"`, `applicationId = "com.aistudio.voltlab.kqzmxw"`). Update to `versionName = "3.0.0"` with a `versionCode` strictly higher than `v2.1.0`, and restore the upstream `applicationId` / signing keystore if upgrading existing `v2.1.0` installs in place.
- [ ] **Remove root audit & prompt artifacts** (`00-START-HERE-PROMPT.md` through `15-MASTER-VERIFY-PROMPT.md` and `FINDINGS.md`) before tagging.
- [ ] **Capture screenshot assets** in `docs/screenshots/` (21 PNGs referenced by `README.md`).
- [ ] **Review release shrinking/signing** (`isMinifyEnabled`, `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `SECURITY.md` certificate fingerprint continuity).
- [ ] **Physical device & CI verification**: Run `:app:lintDebug` (timed out in cloud container) and test live audio I/O, haptics, Physics paged quiz gestures/IME behavior, HEX color wheel entry, and Light/Dark/AMOLED rendering on real Android hardware.
