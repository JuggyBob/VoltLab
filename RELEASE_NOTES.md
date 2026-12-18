# VoltLab v2.1.0 Release Notes

**Changes since [`v2.0.0`](https://github.com/JuggyBob/VoltLab/releases/tag/v2.0.0)**

This release introduces **AI Custom Labs** (an exam-prep study guide + verified interactive fault lab + Socratic AI tutor), reorganizes the **Learn** hub with a dedicated **Guided Curriculum** screen, adds editable **Microsoft Word (`.docx`)** laboratory report export, consolidates Workbench imports into a single clean popup, and ships a comprehensive UI/UX, dark/AMOLED theme, bottom-sheet layout, and 8-language localization polish pass.

> **Baseline note:** The remote GitHub release page for `v2.0.0` was not directly accessible from this environment, so this comparison uses the repository's documented `v2.0.0` baseline in [`CHANGELOG.md`](CHANGELOG.md) alongside the current codebase state.

---

## Highlights

- **AI Custom Labs** — Describe an upcoming test or weak topic in natural language to generate a structured study phase, a simulation-verified faulted/repaired circuit lab, and a read-only Socratic AI tutor.
- **Redesigned Learn Hub & Dedicated Guided Curriculum** — Cleaner entry screen organized into **Personalized Practice**, **Learning Paths**, and **Reference & Calculators**, plus a searchable, filterable 5-level **Guided Curriculum** screen.
- **Editable Word (`.docx`) Lab Reports** — Pure-Kotlin OOXML exporter matching the multi-page PDF lab report generator with embedded high-DPI PNG diagrams, tables, formulas, and one-tap format switching.
- **Consolidated Workbench Import Menu** — Replaces separate import buttons with one compact import button beside **New Circuit** opening a clear 5-option picker.
- **Dark/AMOLED, Bottom Sheet & Localization Polish** — Fixes the bright card bug on the Learn page, removes blank top space in the Electronics Toolkit bottom sheet, streamlines the AI Custom Labs composer, and achieves 100% parity across all 8 languages (**1,703** UI keys each).

---

## Detailed Changes Since v2.0.0

### New Features

#### 1. AI Custom Labs — Study, Practice & Socratic Tutoring
- **Prompt-First Creation Screen (`CustomLabsHubScreen`)**:
  - Natural-language composer with sentence capitalization and autocorrection so students can describe upcoming tests, tricky concepts, or circuit exercises without technical setup.
  - Single-line horizontally scrollable example topic suggestion chips (`RC/RL transients`, `Voltage dividers`, `Op-amp gain`, `Low-pass filter`, `LED resistor`) that prefill detailed prompts.
  - Compact active configuration pill displaying the selected **Difficulty · Knowledge Level** right below the prompt (removing duplicate top-right settings controls).
  - Slim, non-intrusive AI setup warning banner shown only when the active provider has no configured API key (plus a confirmation dialog if Generate is tapped before setup).
  - Staged live progress indicator (`Preparing`, `Generating`, `Validating`, `Repairing`) with cancellation and retry support.
- **Separate Difficulty & Knowledge Level Personalization**:
  - **Challenge Difficulty**: `Beginner`, `Intermediate`, `Advanced`, and `Exam-Ready` (controls fault complexity, tolerances, and repair challenge).
  - **Knowledge Level**: `None`, `Basic`, `Intermediate`, and `Advanced` (shapes study guide depth, formulas, and worked examples independently of fault difficulty).
  - Both defaults are persisted via DataStore (`PreferencesRepository` / `EditorPreferences`).
- **Pre-Flight Validation & Auto-Repair Harness (`CustomLabValidator`, `CustomLabEvaluator`, `CustomLabGenerator`)**:
  - Validates AI-generated labs against VoltLab's real 114-component catalog, pin IDs, ground connectivity, and MNA solver before saving.
  - Runs actual simulations on both `repairedProject` and `faultedProject` to ensure the reference solution converges cleanly, the faulted circuit actually fails verification, and all target rules are testable.
  - Supports **12 typed `LabVerificationRule` checks**: `SimulationConverged`, `NoOverstressErrors`, `NodeVoltageRange`, `DifferentialVoltageRange`, `ComponentCurrentRange`, `ComponentVoltageDropRange`, `ComponentPowerRange`, `TransientFinalVoltageRange`, `TransientPeakVoltageRange`, `TransientVoltageSpanMin`, `AcMagnitudeAtFreqRange`, and `ComponentParamRange`.
  - Automatically retries and repairs invalid model responses with structured validation feedback.
- **Introductory Study Phase (`CustomLabStudyScreen`)**:
  - Structured pre-lab study guide with learning objectives, key terms, LaTeX display formulas, variable legends, worked examples, **Common Pitfall** notes, and **What to Measure in VoltLab** links.
  - Directional animated section transitions (respecting the animations toggle), stepper chips, progress bar, **Back / Next Section** controls, and **Skip to Lab**.
- **Interactive Repair Bench (`CustomLabBenchScreen`)**:
  - Full schematic and interactive breadboard editor for diagnosing and repairing the generated faulted circuit with Oscilloscope/Bode, Multimeter, Analysis Studio, live overlays, undo/redo, **Restudy**, **Reset**, and **Verify**.
  - Brief tab includes diagnosis quiz, progressive hints, rule-by-rule verification outcomes, and **Study Solution** mode (clearly bannered and non-destructive to completion status).
- **Dedicated Saved Custom Labs Screen (`SavedCustomLabsScreen`)**:
  - Searchable, filterable (`All`, `In Progress`, `Solved`) library of generated labs with **Study**, **Open Lab / Reopen**, delete confirmation, and empty-state CTA.
- **Read-Only Socratic AI Lab Tutor**:
  - Reuses `VoltLabAiSheet` in strictly read-only tutor mode with live circuit measurements, a persistent thread scoped per custom lab (`custom_lab_<id>`), contextual quick prompts, and a clear tutor banner.
- **Local Persistence & Database Migration**:
  - Added `CustomLabEntity` and `CustomLabRepository` with Room schema version `2` and non-destructive `MIGRATION_1_2` preserving all existing `circuit_projects`.

#### 2. Redesigned Learn Hub & Guided Curriculum Screen
- Reorganized **`LearnScreen`** into clear sections: **Continue / Next Up**, **Personalized Practice** (AI Custom Labs with clickable saved/solved stats pill), **Learning Paths** (Guided Learning + Troubleshooting Lab with compact progress counters and chevrons), and **Reference & Calculators** (Electronics Formula & Calculator Toolkit).
- Added dedicated **`GuidedCurriculumScreen`** hosting all **50 guided lessons across 5 levels** with live search, `All` / `To Do` / `L1–L5` filter chips, and collapsible/structured level cards.

#### 3. Microsoft Word (`.docx`) Laboratory Report Export
- Added pure-Kotlin OOXML generator **`LabReportDocxGenerator`** producing editable `.docx` lab reports with styled headings, bordered tables, formulas, headers/footers, and embedded high-DPI PNG circuit/waveform diagrams matching `LabReportPdfGenerator`.
- Updated **`LabReportSheet`** with a **PDF / Word (`.docx`)** segmented format switcher, A4 / US Letter page size selection, animated preview note for DOCX, and SAF save + share sheet integration.
- Updated prose inputs (Report Title, Course, Notes) to use sentence capitalization and autocorrection.

#### 4. Consolidated Workbench Import Popup
- Replaced multiple separate import buttons beside **New Circuit** in **`ProjectsScreen`** with a single compact import button opening a structured popup with 5 clearly explained choices:
  1. **VoltLab File (`.voltlab.json`)**
  2. **NI Multisim Project (`.ms14` / `.ewprj`)**
  3. **SPICE Netlist (`.cir` / `.sp`)**
  4. **Photo to Circuit (AI Vision)**
  5. **Share Link (`voltlab://`)**

---

### UI/UX Improvements & Bug Fixes

- **Dark & AMOLED Theme Fix on Learn Page**: Fixed the root cause behind the bright white/gray **AI Custom Labs** card in dark and AMOLED themes (previously `accentSoftFill.copy(alpha = 0.45f)` overrode the subtle `0.12f`/`0.14f` alpha on the default white accent). Replaced with `tokens.surfaceCard` and a theme-aware subtle primary border across Light, Dark, and AMOLED modes.
- **Electronics Formula & Calculator Toolkit Popup Spacing**: Replaced Material 3's tall default `BottomSheetDefaults.DragHandle` padding (`48.dp`) with a sleek compact drag handle (`20.dp`) and moved `statusBarsPadding()` onto `ModalBottomSheet` (with `navigationBars` + `ime` `contentWindowInsets`) inside `VoltLabBottomSheet`, eliminating the large blank space above the Toolkit title and improving sheet fit across all modal sheets.
- **AI Custom Labs Header & Layout Polish**:
  - Removed the duplicate top-right Lab Settings (`Tune`) button while keeping Saved Labs with its count badge.
  - Matched header icon, back button (`40.dp`), and title sizing across `CustomLabsHubScreen`, `SavedCustomLabsScreen`, and `GuidedCurriculumScreen` to align with `TroubleshootingScreen` and other VoltLab screens.
  - Toned down the prompt heading (`What do you want to study?`) so it sits cleanly beneath the page title.
  - Made the **Difficulty · Knowledge** active configuration pill, single-line scrollable topic suggestion chips, and **API key needed** setup banner noticeably sleeker while preserving accessible touch targets.
- **AI Chat & Component Reference Chips**: Kept component reference chips (`VoltLabComponentRefChips`) on a single horizontally scrollable row in both normal editor AI chat and the Custom Lab AI Tutor.
- **AI Markdown & LaTeX Arrow Parsing**: Updated `VoltLabLatexParser` and `VoltLabMarkdown` to render LaTeX/ASCII arrows cleanly in prose and formulas (`\longrightarrow`, `\to`, `-->`, `<-->`) while keeping inline code spans verbatim.
- **Canvas Notes (Annotations)**: Added live dragging with undo/redo commit support and upgraded `AnnotationEditDialog` with circular color tag swatches and sentence capitalization.
- **QR Share Dialog & AC Phasor Panel**: Streamlined `QrCodeAndShareDialog` to close via the top-right `×` button (removing the redundant bottom close button) and added frequency apply + collapsible analysis tables inside `AcPhasorPanel`.
- **Sentence Capitalization Across Prose Inputs**: Introduced shared `VoltLabSentenceKeyboardOptions` (`KeyboardCapitalization.Sentences` + `autoCorrectEnabled = true`) across AI chat composers, Custom Lab topic prompt, Lab Report fields, canvas annotation notes, and project description dialogs (leaving API keys, URLs, model IDs, SI values, hex colors, and search fields untouched).
- **Demos & Bottom Navigation Polish**: Refined Demos header layout across Light/Dark/AMOLED themes and polished navigation highlighting so `SavedCustomLabsRoute` and `CustomLabsHubRoute` keep the **Learn** tab selected.

---

### Localization

- Achieved **100% key and format-placeholder parity** across all 8 language bundles (`en`, `it`, `ru`, `fr`, `de`, `pt_br`, `ja`, `zh_cn`) at **1,703 UI keys per language**.
- Localized all new AI Custom Labs, Lab Settings, Saved Custom Labs, Guided Curriculum, Consolidated Import popup, and Word (`.docx`) report strings.
- Finished localizing all remaining hardcoded strings inside **Electronics Formula & Calculator Toolkit** (`ToolkitSheet`), including `Rload (opt)`, `Mul`/`Tol` band slots, all 12 resistor band color names, `Gain Av`, `Duty`, filter test-frequency summary, and Ohm's Law / LED validation errors.

---

### Architecture & Testing

- **New Packages & Files**:
  - `com.example.lab` (`CustomLabValidator`, `CustomLabEvaluator`)
  - `com.example.ai.lab` (`CustomLabGenerator`)
  - `com.example.model.CustomLabModels`
  - `com.example.data.CustomLabRepository`, `com.example.data.LabReportDocxGenerator`
  - `com.example.ui.screens`: `CustomLabsHubScreen`, `SavedCustomLabsScreen`, `CustomLabStudyScreen`, `CustomLabBenchScreen`, `GuidedCurriculumScreen`
- **Database**: `VoltLabDatabase` upgraded to **version 2** with `MIGRATION_1_2` adding `custom_labs` while preserving `circuit_projects`.
- **Tests Added / Updated** (157 `@Test` functions across 30 test files):
  - `CustomLabEngineTest` — validation, evaluation, auto-repair retry loop, Room `1 → 2` migration, and multi-lab isolation.
  - `CustomLabAndLearnRedesignRobolectricTest` — single-row chips, Learn Hub navigation, removed duplicate settings button, settings persistence, theme token contrast, sentence capitalization options, study phase transitions, Toolkit sheet smoke check, and persistent read-only AI Tutor thread.
  - `LabReportDocxGeneratorTest` — OOXML ZIP/XML well-formedness, embedded PNG figures, and optional section omission.
  - `UiPolishAndWorkflowRegressionTest` — Markdown/LaTeX arrow parsing, annotation drag/undo/redo, PDF/DOCX report switching, QR dialog close flow, circular swatch picker, AC phasor collapsible tables, consolidated import popup, and multi-theme rendering.
