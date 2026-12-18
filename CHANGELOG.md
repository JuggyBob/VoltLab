# Changelog

All notable changes to VoltLab will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.1.0] - AI Custom Labs, Learn Hub Redesign, Word (.docx) Reports & UX Polish

### Added
- **AI Custom Labs (`CustomLabGenerator`, `CustomLabValidator`, `CustomLabEvaluator`, `CustomLabsHubScreen`, `CustomLabStudyScreen`, `CustomLabBenchScreen`)**: Natural-language exam-prep generator creating a structured introductory study phase (with LaTeX display formulas, worked examples, misconceptions, and measurement links), a simulation-verified faulted/repaired circuit lab supporting 12 typed `LabVerificationRule` checks with automatic retry/repair, independent persisted **Difficulty** (`Beginner`â€“`Exam-Ready`) and **Knowledge Level** (`None`â€“`Advanced`) settings, and a dedicated Repair Bench with diagnosis quiz, hints, and verification outcomes.
- **Dedicated Saved Custom Labs Library (`SavedCustomLabsScreen`)**: Searchable, filterable (`All`, `In Progress`, `Solved`) library with **Study**, **Open Lab / Reopen**, delete confirmation, and Room database `MIGRATION_1_2` persistence (`CustomLabEntity`, `CustomLabRepository`).
- **Read-Only Socratic AI Lab Tutor**: Reuses `VoltLabAiSheet` in strictly read-only tutor mode with live circuit telemetry, per-lab persisted conversation threads, and contextual quick prompts.
- **Redesigned Learn Hub & Dedicated Guided Curriculum (`LearnScreen`, `GuidedCurriculumScreen`)**: Reorganized Learn into **Personalized Practice**, **Learning Paths**, and **Reference & Calculators**, moving the 50-lesson 5-level curriculum into its own searchable, filterable screen.
- **Editable Word (`.docx`) Laboratory Reports (`LabReportDocxGenerator`)**: Pure-Kotlin OOXML exporter generating editable `.docx` reports with styled headings, tables, formulas, and embedded high-DPI PNG diagrams; added **PDF / Word (`.docx`)** switcher in `LabReportSheet`.
- **Consolidated Workbench Import Popup**: Replaced separate import buttons beside **New Circuit** with a single compact import button opening a 5-option picker (`VoltLab JSON`, `NI Multisim`, `SPICE`, `Photo to Circuit`, and `voltlab://` Share Link).

### Changed & Improved
- **AI Custom Labs UI Refinement**: Prompt-first composer with single-line horizontally scrollable topic suggestion chips, sleek **Difficulty Â· Knowledge** active config pill (removing the duplicate top-right settings button), slimmer AI setup warning banner, and consistent `VoltLabPageHeader` icon/title/back-button sizing across Learn sub-screens.
- **VoltLabBottomSheet & Toolkit Fit**: Compact custom drag handle and `statusBarsPadding()` + `navigationBars`/`ime` `contentWindowInsets` eliminate the blank top gap above the **Electronics Formula & Calculator Toolkit** title and improve fit across all modal sheets.
- **Sentence Capitalization (`VoltLabSentenceKeyboardOptions`)**: Applied sentence capitalization and autocorrection across AI chat, Custom Lab prompt, Lab Report fields, annotation notes, and project description inputs while keeping technical inputs raw.
- **Workflow & Editor Polish**: Single-row AI component reference chips, live annotation dragging with undo/redo, circular annotation color swatches, streamlined QR share dialog (top-right `Ã—`), collapsible AC phasor tables, and LaTeX/ASCII arrow conversion in AI Markdown/math while preserving inline code spans.
- **8-Language Localization Parity (1,703 Keys)**: Synchronized all new Custom Labs, Guided Curriculum, Import popup, DOCX report, and remaining Toolkit strings (resistor band colors, slot labels, `Rload`, `Gain Av`, `Duty`, filter summary, and Ohm's Law/LED validation errors) across `en`, `it`, `ru`, `fr`, `de`, `pt_br`, `ja`, and `zh_cn`.

### Fixed
- **Learn Page Dark & AMOLED Card Contrast**: Fixed `accentSoftFill.copy(alpha = 0.45f)` overriding subtle accent transparency (which produced a bright white/gray AI Custom Labs card on dark/AMOLED themes) by using `tokens.surfaceCard` and a theme-aware subtle primary border.

## [2.0.0] - Major Engineering, Audit Hardening & Workbench Expansion

### Added
- **Monte Carlo & Component Tolerance Analysis**: Configurable `10–200` trial sweeps with deterministic seeds, per-component percentage tolerances (`UNIFORM` / `NORMAL`), distribution histogram, transient envelope charts, P5/P50/P95 percentiles, and corner worst-case bounds in **Analysis Studio**.
- **Component Power Dissipation & Overstress Detection**: Real-time electrical stress evaluator checking rated power, voltage, and peak/RMS current (`SAFE`, `APPROACHING` >= 80%, `EXCEEDING`, or `UNKNOWN`), with canvas alert rings, Inspector breakdown, and an **Overstress** studio tab.
- **Bidirectional SPICE Netlist Import & Export (`.cir` / `.sp`)**: Parser and exporter supporting passives (`R`/`C`/`L`), sources (`DC`/`AC`/`SIN`/`PULSE`), semiconductors (`D`/`Q`/`M`), `.PARAM`, `.MODEL`, `.SUBCKT`/`.ENDS`, and analysis directives with line-by-line `SUPPORTED` / `LOSSY` / `UNSUPPORTED` diagnostics.
- **Hierarchical Subcircuits & Reusable Circuit Blocks**: Package selected components into reusable multi-port `HierarchicalSubcircuitDef` blocks, flatten per instance with isolated internal nodes during MNA solving, and drill in/out with breadcrumb navigation and shared vs. unlinked copy save options.
- **Interactive Breadboard View (`VisualizationMode.BREADBOARD`)**: Full solderless breadboard mode synchronized bidirectionally with schematic nets (`A–E` / `F–J` tie strips, dual power rails, interactive lead relocation, jumper wiring, and strip-short detection).
- **Photo-to-Circuit Reconstruction**: Zero-permission Android Photo Picker (`PickVisualMedia`) + capability-gated multimodal AI vision workflow converting schematic or breadboard photos into editable draft projects with confidence and ambiguity review.
- **Smart Automatic Circuit Arrangement**: Topological layer & crossing-minimization auto-layout engine (`AutoLayoutEngine`) with a non-destructive before/after metrics preview dialog.
- **Interactive Troubleshooting Coach**: Strictly read-only diagnostic engine distinguishing **Confirmed Faults** from **Possible Causes**, highlighting suspect parts on canvas, and revealing 5 progressive hint levels.
- **Shareable Circuit Links & QR Codes**: Zlib-compressed `voltlab://circuit?...` / `voltlab.app/circuit?...` link codec, deep-link Android intent handling, QR matrix generator with payload-capacity fallback, and in-app share link import.
- **Adaptive Tablet & Foldable Workspace**: `BoxWithConstraints` wide-viewport (`>= 840.dp`) layout docking Inspector, Analysis Studio, Oscilloscope, Multimeter, Coach, and VoltLab AI in a resizable side panel beside the live canvas.
- **VoltLab AI Tool Expansion**: Added `analyze_overstress`, `run_monte_carlo`, `diagnose_troubleshooting_coach`, `export_spice_netlist`, `inspect_subcircuit`, `inspect_breadboard`, `auto_arrange_circuit`, and `create_hierarchical_subcircuit` tools, fully localized across all 8 languages.

### Fixed
- **AI Key Vault Hardening**: Removed the deterministic software fallback key from production code — the vault is now fail-closed when AndroidKeyStore is unavailable (the random ephemeral AES-GCM backend is test-only). Vault writes are atomic (unique temp file, fsync, rename-or-fail with cleanup), corrupt vaults fail closed instead of silently returning empty, and key-invalidation recovery is deferred outside the read lock.
- **Sharing, Export & Import Hardening**: Strict share-link scheme/host/version parsing with import caps (500 components / 1500 wires), rejection of unknown component types and wires referencing missing components, sanitized export filenames, spreadsheet-formula neutralization in CSV exports, and workspace backup encode/decode with schema-version validation.
- **Solver & Instrument Diagnostics**: Capacitor overvoltage and reverse-polarity warnings, Newton-Raphson non-convergence warnings, corrected DMM open-path threshold (> 1 GΩ) with probe-disconnected and unpowered-diode states, Monte Carlo auto probe-target selection (voltage probe, oscilloscope CH1, labeled/highest net) with true AC −3 dB/midband metrics, and an oscilloscope SINGLE trigger arm/trigger/hold state machine.
- **Editor & Model Fixes**: Undo snapshots now also capture simulation settings, snapshots, and preferred visualization mode (a duplicate push also clears redo); locale-aware SI number parsing that distinguishes thousands separators from decimal commas and rejects ambiguous/non-finite tokens; dB values are no longer SI-scaled; integer parameters clamp to catalog min/max; shared-subcircuit edits prompt to update all instances or fork a copy for the edited instance; duplicate project saves are de-duplicated; troubleshooting study mode verifies without awarding completion credit.
- **SPICE & Photo Reconstruction**: Each unconnected pin now exports to a distinct `NC_…` net, refdes handling is case-insensitive with an export report listing omitted parts, and resistor models were added for potentiometers/trimmer (incl. log taper), thermistors, LDRs, fuses/breakers, and SPST/SPDT/DPST/DPDT switches. Photo-to-circuit now applies stricter vision-model capability gating and balanced-brace JSON extraction, with zero-part results failing visibly instead of producing empty drafts.
- **Updater Hardening**: APK downloads now require HTTPS redirects, validate downloaded length against the advertised size and a maximum APK size, and propagate cancellation instead of reporting it as a network error.
- **Robustness**: Deeply nested LaTeX formulas are bounded without crashing, function-generator pulse previews render correct high/low levels and duty cycle, the QuickValue dialog redirects parameter-less components to the full inspector exactly once, and very small oscilloscope captures / 0 Hz Bode points are handled safely.

## [1.0.2] - Post-Release Usability & Reliability Fixes

### Fixed & Improved
- **Gemini AI Tool Calling**: Fixed `GeminiClient` conversation serialization so function responses use `"role": "user"` instead of invalid `"role": "function"`, preserving `id` and `thoughtSignature` metadata across multi-turn, parallel, and error tool calls in both streaming and non-streaming modes.
- **AI Chat Keyboard, Input & Quick Settings Popup**: Enabled `adjustResize` with edge-to-edge IME inset handling so the chat header remains pinned while messages resize above the keyboard, enabled sentence capitalization and autocorrection in the composer, added smooth overlay open/close animations, and introduced an anchored contextual AI Tools quick-settings popup right inside the chat.
- **Wire Selection, Crossing Bridges & Manual Bend Editing**: Matched wire tap hit-testing to routed polylines with zoom-adaptive hit targets and overlapping-wire cycling; added corner and segment midpoint drag editing, double-tap corner removal, and Reset Route undo/redo; separated overlapping parallel return paths (including the Voltage Divider return bus) and rendered CAD crossing bridge hops.
- **Add Part Popup Gesture Stability**: Prevented list scrolling or accidental small downward drags from dismissing the Add Part bottom sheet while preserving search queries and category selections.
- **Workbench, Page Headers, Canvas Toolbars & Option Selectors**: Removed the redundant "Recent workspaces" section from Workbench, unified page header styling across all primary tabs and settings subpages, mathematically centered icons and labels inside canvas toolbar buttons and pills with tactile press animations, and converted wrapping multi-row option selectors into single-row horizontally scrollable chip strips.

## [1.0.1] - Release Polish & Fixes

### Changed
- **AI Tools & Provider Catalogs**: Updated default and curated model catalogs across Gemini, OpenAI, Anthropic, xAI, OpenRouter, MiniMax, Mistral, Alibaba Cloud, and Custom endpoints; filtered non-chat models during live discovery; separated Recommended vs Discovered model chips; aligned Model ID reset and refresh buttons flush with the input field.
- **Realistic & Schematic Component Artwork**: Upgraded distinct realistic package drawings (ceramic, film, electrolytic, and variable capacitors; DO-41/DO-35 diodes; TO-92/TO-220 transistors; switches; fuses; meters; DIP/SOIC ICs; power rail and ground lugs) and crisp schematic arrow/meter symbols with clipped thumbnail bounds.
- **Guided Learning & Troubleshooting Canvas**: Added viewport-aware bounding-box auto-fit and strict canvas bounds clipping, made the Guided Learning instruction panel smoothly collapsible, standardized step navigation buttons onto a single aligned row, and removed the misplaced telemetry pill under `GND` in Lesson 1.
- **Editor Toolbars & Wire Routing**: Harmonized top workbench bar and bottom dock button heights/proportions and upgraded orthogonal CAD wire routing with outward pin exit stubs, body/label clearance padding, and half-unit A* routing.

## [1.0] - Initial Public Release Baseline

### Added
- **Modified Nodal Analysis (MNA) Simulation Engine**: DC Operating Point (`DC_OP`), Transient (`TRANSIENT`) reactive integration, AC Frequency Sweep (`AC_SWEEP`), Newton-Raphson non-linear semiconductor solving, Parameter Sweeps, and Thevenin/Norton equivalent circuit extraction.
- **Interactive Schematic & Realistic Editor**: Touch CAD grid canvas with snap alignment, orthogonal and direct wire routing, tap-to-connect terminal wiring, box selection, annotations, undo/redo, and live Voltage, Current, and Power overlays.
- **Virtual Benchtop Instruments**: Multi-channel Oscilloscope (edge triggering, cursors, zoom/pan, automatic measurements), Logic Analyzer, FFT Spectrum Analyzer, Frequency Counter, Bench Multimeter, and Function Generator.
- **114-Component Library & Custom Subcircuits**: Passive elements, semiconductors, integrated circuits, sources, electromechanical parts, meters, digital logic, microcontrollers, and user-defined subcircuit blocks with native offline LaTeX formula rendering.
- **Educational Curriculum**: 50 guided interactive lessons across 5 progression levels, 24 fault-finding Troubleshooting Lab challenges, 18 interactive demo circuits, and 6 starter templates.
- **Themes, Typography & 8-Language Localization**: Light, Dark, and AMOLED themes, 8 accent presets plus custom HSL mixer, 21 offline bundled fonts, consolidated Settings with Support links, and full localization in Italian, English, Russian, French, German, Portuguese (Brazil), Japanese, and Chinese (Simplified).
- **GitHub Releases Self-Updater**: Non-blocking startup and manual release checking against `JuggyBob/VoltLab`, version suppression, and verified APK download/install flow.
