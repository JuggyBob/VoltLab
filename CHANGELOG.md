# Changelog

All notable changes to VoltLab will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
