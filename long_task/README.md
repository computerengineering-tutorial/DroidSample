# DroidSample — 4-Phase × 5-Subagent Master Expansion Plan (`long_task`)

## Goal
Complete **all remaining Android SDK capabilities (`SDK_DISCOVERY`: 93/203 explored, 110 remaining)**, **method/option depth (`API_GAPS`: 514 classes `<100%`)**, and **object attribute UI surfacing (`OBJECT_GAPS`: 173/586 classes, 428 unused attributes — 89.3% → 100%)**, while **preserving 100.0% Compose UI reachability (`UI_GAPS`: 2307/2307, 0 unwired)** and **100% KDoc coverage (`docs --missing`: 0)** across the entire DroidSample codebase (`minSdk = 24`, `compileSdk = 36`).

> **Already Completed Baseline:**
> - **UI Reachability (`UI_GAPS`):** **100.0% (2307/2307, 0 unwired)** across all 38 domains.
> - **KDoc Coverage (`docs --missing`):** **100% (0 missing)** across all domains.
> - **Shared UI Design System (`ui/common`):** Implemented in `app-core/src/main/kotlin/com/example/droidsample/ui/common/` (`DroidLabScaffold`, `LabContainers`, `LabControls`, `LabDataDisplay`, `LabFormatters`, `LabPermissions`) + `theme/Spacing.kt` + `theme/Color.kt`.
> - **8 Baseline Domains (`UI_GAPS` & `docs` complete):** `network`, `localnet`, `blepro`, `ranging`, `connectivity`, `telephony`, `telephonypro`, `calling`. *(Note: these 8 domains + `theme`/`common`/`home`/`native_cpp` still have `OBJECT_GAPS` listed in `Analyzer/memory/OBJECT_GAPS.md` for an optional Coordinator polish pass.)*

---

## Reference Guides & Phase Architecture

- **Mandatory UI Component Guide:** [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md) — **Every subagent MUST read and use `ui/common` components** instead of writing custom `Scaffold`, `TabRow`, `SectionCard`, `InfoRow`, `Badge`, `LogConsole`, `CodeBlock`, or `PermissionBanner` boilerplate.

| Phase | Focus Theme | Subagent 1 | Subagent 2 | Subagent 3 | Subagent 4 | Subagent 5 | Plan File |
|:---|:---|:---|:---|:---|:---|:---|:---|
| **Phase 1** | **Flagship Android 15/16, Identity, Security, AppSearch & Docs** | `platform36` | `identity` | `security` | `appsearch` | `documents` | [PHASE_1_PLAN.md](PHASE_1_PLAN.md) |
| **Phase 2** | **System Services, Diagnostics, Storage, Surfaces & Enterprise** | `system` | `systempro` | `storage` + `storagepro` | `surfaces` + `display` | `enterprise` + `diagnostics` | [PHASE_2_PLAN.md](PHASE_2_PLAN.md) |
| **Phase 3** | **Camera, Graphics, Audio DSP, Media3 & Speech** | `camera` | `camerapro` + `graphics` | `audio` + `audiopro` | `media` + `media3lab` | `speech` | [PHASE_3_PLAN.md](PHASE_3_PLAN.md) |
| **Phase 4** | **Input/Haptics, Sensors, GNSS, NFC/SMS & Persistence** | `input` | `sensors` | `location` + `gnsspro` | `nfc` + `sms` | `persistence` | [PHASE_4_PLAN.md](PHASE_4_PLAN.md) |

---

## Mandatory Agentic Loop Protocol (For Every Subagent in Every Phase)

1. **Strict Disjoint Directory Boundary:**
   - Each subagent may **only** read/write inside its assigned `app-core/src/main/kotlin/com/example/droidsample/<domain>/` and `app-core/src/main/kotlin/com/example/droidsample/ui/<domain>/` folders.
   - Subagents **must never** edit `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `ui/common/`, `theme/`, `Analyzer/`, or any other domain.
2. **Pre-Flight Analysis (per `Analyzer/README.md` & `COMMON_UI_GUIDE.md`):**
   - Read [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md).
   - `python3 Analyzer/ast_helper.py context <domain>`
   - `python3 Analyzer/ast_helper.py api-gaps --domain <domain> --no-write`
   - `python3 Analyzer/ast_helper.py object-gaps --domain <domain>` (or inspect `Analyzer/memory/OBJECT_GAPS.md`)
   - `python3 Analyzer/ast_helper.py sdk-discovery`
3. **Public SDK & API Guard Discipline:**
   - Guard all API 26–36 calls with `@RequiresApi(...)` and `Build.VERSION.SDK_INT >= ...`.
   - Never use `@hide` / `@SystemApi` methods absent from public `android-36/android.jar`.
   - Write complete KDoc docstrings on every new public class, enum, data class, property, and function (including `@Composable` functions).
4. **Full UI Wiring & `ui/common` + `OBJECT_GAPS` Discipline:**
   - Build all new/updated UI using `ui/common` components (`DroidLabScaffold`, `LabTabPage`, `LabSectionCard`, `LabCollapsibleSection`, `LabKeyValueRow`, `LabBooleanRow`, `LabMetricGrid`, `LabLogConsole`, `LabCodeBlock`, `LabActionRow`, `LabPermissionBanner`, `LabFormatters`).
   - Every new helper/engine method must be wired to an interactive Material 3 Compose tab/card in the domain's `*Screen.kt`.
   - Every property on domain models/snapshots returned to UI must be rendered (closing all `OBJECT_GAPS` in the domain).
5. **Self-Audit Loop (No Gradle builds inside subagents):**
   - `python3 Analyzer/ast_helper.py ui-gaps --domain <domain>` → must remain **100.0% (0 unwired)**.
   - `python3 Analyzer/ast_helper.py docs --missing --domain <domain>` → must remain **0 missing**.
   - `python3 Analyzer/ast_helper.py object-gaps --domain <domain>` → target **0 unused attributes**.
   - `python3 Analyzer/ast_helper.py api-gaps --domain <domain> --no-write` → verify all actionable non-deprecated, non-boilerplate classes are covered; if anything remains, loop and close it.
6. **Coordinator Post-Phase Pass (After all 5 subagents in a phase finish):**
   - Apply any required `<uses-permission>` / `<service>` additions to `app-core/src/main/AndroidManifest.xml` and update `FeatureCatalog.kt` if needed.
   - Run `python3 Analyzer/ast_helper.py build --force`, `audit`, `catalog-verify`, `ui-gaps --summary`, `object-gaps`.
   - Run `./build.sh` to verify Kotlin compilation before moving to the next phase.
