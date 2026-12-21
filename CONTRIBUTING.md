# Contributing to VoltLab

Thank you for your interest in contributing to VoltLab! Whether you are fixing a solver edge case, polishing Jetpack Compose UI, adding components or lessons, or refining translations across the 8 supported languages, we appreciate your help.

## Getting Started

1. Fork the repository and create a descriptive branch from `main`:
   ```bash
   git checkout -b fix/oscilloscope-trigger-hysteresis
   ```
2. Ensure you can build and run the local JVM test suite cleanly:
   ```bash
   base64 -d debug.keystore.base64 > debug.keystore
   ./gradlew :app:testDebugUnitTest
   ```
3. Run Android Lint before pushing:
   ```bash
   ./gradlew :app:lintDebug
   ```

## Coding & Architecture Guidelines

- **Kotlin & Jetpack Compose**: Write idiomatic Kotlin following Material 3 guidelines and `VoltLabThemeTokens` (avoid hardcoded hex colors inside composables).
- **Accessibility & Testing**: Include meaningful `contentDescription` values for icons/images and preserve/add `Modifier.testTag(...)` identifiers on primary interactive controls.
- **No Unsolicited Secrets**: Never commit `.env`, release `.jks` keystores, or API keys.
- **Localization Parity**: If you add or modify user-facing strings in `app/src/main/assets/i18n/ui_en.json` (currently **2,026** keys) or components in `components_en.json` (**136** entries), update all 8 `ui_*.json` / `components_*.json` bundles (`en`, `it`, `ru`, `fr`, `de`, `pt_br`, `ja`, `zh_cn`) so every language retains 100% key and format-specifier (`%s`, `%d`) parity.
- **Custom Labs, Database & Reports**: Validate any generated or edited custom lab against `CustomLabValidator` before saving; evolve `VoltLabDatabase` (currently v3 with `MIGRATION_1_2` and `MIGRATION_2_3`) via explicit Room migrations; and keep `LabReportPdfGenerator` and `LabReportDocxGenerator` aligned when adding report sections.
- **Motion & Haptics**: Reuse `VoltLabMotion` presets and `rememberVoltLabHaptic()` so all animations collapse cleanly when the user disables Animations.
- **LaTeX Equations**: Formula strings in `components_*.json` and `lessons_*.json` are rendered by the offline `VoltLabLatexParser` (`VoltLabMath.kt`). Keep expressions standard LaTeX (`\frac`, `\sqrt`, Greek macros, `_`, `^`) and test rendering.
- **Bottom Sheets & Headers**: Use the shared compact drag handle and header icon/back-button sizing (`40.dp` default) with `Modifier.minimumInteractiveComponentSize()` for accessible `48.dp` touch targets and `Modifier.statusBarsPadding()` on modal sheets.

## Pull Request Process

1. Keep PRs focused on a clear feature, bug fix, or improvement.
2. Add or update unit / Robolectric tests under `app/src/test/java/com/example/` (using `@Config(sdk = [36])` for Compose UI Robolectric tests) covering your changes.
3. Fill out the Pull Request template completely and verify that GitHub Actions CI passes.
