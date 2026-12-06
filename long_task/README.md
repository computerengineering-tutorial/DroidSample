# DroidSample — 4-Phase × 5-Subagent Master Expansion Plan (`long_task`)

## Goal
Complete **all remaining Android SDK capabilities (`SDK_DISCOVERY`)**, **method/option depth (`API_GAPS`)**, **KDoc coverage (`docs --missing`)**, and **100% Jetpack Compose UI reachability (`UI_GAPS`)** across the entire DroidSample codebase (`minSdk = 24`, `compileSdk = 36`).

> **Already Completed Baseline (8 Domains):** `network`, `localnet`, `blepro`, `ranging`, `connectivity`, `telephony`, `telephonypro`, `calling` — all at **100.0% UI coverage** and **0 missing KDocs**.

---

## Phase Architecture (Ordered by Impact & Android 14–16 Priority)

| Phase | Focus Theme | Subagent 1 | Subagent 2 | Subagent 3 | Subagent 4 | Subagent 5 | Plan File |
|:---|:---|:---|:---|:---|:---|:---|:---|
| **Phase 1** | **Flagship Android 15/16, Security, Identity, Search & Docs** | `platform36` | `identity` | `security` | `appsearch` | `documents` | [PHASE_1_PLAN.md](PHASE_1_PLAN.md) |
| **Phase 2** | **System Services, Diagnostics, Storage, Surfaces & Enterprise** | `system` | `systempro` | `storage` + `storagepro` | `surfaces` + `display` | `enterprise` + `diagnostics` | [PHASE_2_PLAN.md](PHASE_2_PLAN.md) |
| **Phase 3** | **Camera, Graphics, Audio DSP, Media3 & Speech** | `camera` | `camerapro` + `graphics` | `audio` + `audiopro` | `media` + `media3lab` | `speech` | [PHASE_3_PLAN.md](PHASE_3_PLAN.md) |
| **Phase 4** | **Input/Haptics, Sensors, GNSS, NFC/SMS & Persistence** | `input` | `sensors` | `location` + `gnsspro` | `nfc` + `sms` | `persistence` | [PHASE_4_PLAN.md](PHASE_4_PLAN.md) |

---

## Mandatory Agentic Loop Protocol (For Every Subagent in Every Phase)

1. **Strict Disjoint Directory Boundary:**
   - Each subagent may **only** read/write inside its assigned `app-core/src/main/kotlin/com/example/droidsample/<domain>/` and `app-core/src/main/kotlin/com/example/droidsample/ui/<domain>/` folders.
   - Subagents **must never** edit `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, or any other domain.
2. **Pre-Flight Analysis (per `Analyzer/README.md`):**
   - `python3 Analyzer/ast_helper.py context <domain>`
   - `python3 Analyzer/ast_helper.py api-gaps --domain <domain> --no-write`
   - `python3 Analyzer/ast_helper.py ui-gaps --domain <domain>`
   - `python3 Analyzer/ast_helper.py sdk-discovery`
3. **Public SDK & API Guard Discipline:**
   - Guard all API 26–36 calls with `@RequiresApi(...)` and `Build.VERSION.SDK_INT >= ...`.
   - Never use `@hide` / `@SystemApi` methods absent from public `android-36/android.jar`.
   - Write complete KDoc docstrings on every new public class, enum, data class, property, and function.
4. **Full UI Wiring:**
   - Every new helper/engine method must be wired to an interactive Material 3 Compose tab/card in the domain's `*Screen.kt`.
5. **Self-Audit Loop (No Gradle builds inside subagents):**
   - Run `python3 Analyzer/ast_helper.py ui-gaps --domain <domain>` → must be **100.0% (0 unwired)**.
   - Run `python3 Analyzer/ast_helper.py docs --missing --domain <domain>` → must be **0 missing**.
   - Run `python3 Analyzer/ast_helper.py api-gaps --domain <domain> --no-write` → verify all actionable non-deprecated, non-boilerplate classes are covered; if anything remains, loop and close it.
6. **Coordinator Post-Phase Pass (After all 5 subagents in a phase finish):**
   - Apply any required `<uses-permission>` / `<service>` additions to `app-core/src/main/AndroidManifest.xml` and update `FeatureCatalog.kt` if needed.
   - Run `python3 Analyzer/ast_helper.py build --force`, `audit`, `catalog-verify`, `ui-gaps --summary`.
   - Run `./build.sh` to verify Kotlin compilation before moving to the next phase.
