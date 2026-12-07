# DroidSample Common UI Components Guide (`ui/common`)

> **Mandatory Standard for All Phase 1–4 Subagents:**
> All UI screens and tabs in `app-core/src/main/kotlin/com/example/droidsample/ui/<domain>/` **MUST** build on the shared Material 3 component library in `com.example.droidsample.ui.common` and design tokens in `com.example.droidsample.theme`.
> **Do NOT** re-implement custom `Scaffold`, `TabRow`, `SectionCard`, `InfoRow`/`MetricRow`, `SupportBadge`/`ApiBadge`, `LogConsole`, `CodeBlock`, `PermissionBanner`, or `formatBytes`/`formatTimestamp` helpers inside domain UI packages.

---

## 1. Design Tokens (`com.example.droidsample.theme`)

### `DroidSpacing` (`theme/Spacing.kt`)
| Token | Value | Usage |
|:---|:---|:---|
| `DroidSpacing.xs` | `4.dp` | Tight chip/row spacing |
| `DroidSpacing.sm` | `8.dp` | Button/metric grid spacing, banner padding |
| `DroidSpacing.md` | `12.dp` | Default vertical spacing between cards |
| `DroidSpacing.lg` | `16.dp` | Screen/tab gutter & card internal padding |
| `DroidSpacing.xl` | `24.dp` | Empty state padding |
| `DroidSpacing.xxl` | `32.dp` | Large section separation |
| `DroidSpacing.cardCorner` | `16.dp` | Outer `LabSectionCard` / `LabCollapsibleSection` / `LabEmptyState` |
| `DroidSpacing.tileCorner` | `12.dp` | Inner tiles, `LabBanner`, `LabTextField`, `LabCodeBlock` |
| `DroidSpacing.badgeCorner` | `8.dp` | `LabStatusBadge` pills |

### `MaterialTheme.droidColors` (`theme/Color.kt` → `DroidExtendedColors`)
Use `LabTone` in `ui/common` components wherever possible; when custom drawing/charts need raw semantic colors, read `MaterialTheme.droidColors`:
- Semantic: `success`, `onSuccess`, `successContainer`, `onSuccessContainer`, `warning`, `onWarning`, `warningContainer`, `onWarningContainer`, `info`, `onInfo`, `infoContainer`, `onInfoContainer`
- Terminal / Code: `terminalSurface`, `onTerminalSurface`, `terminalMuted`
- Overlays & Charts: `overlaySurface`, `onOverlaySurface`, `chartPalette: List<Color>`

---

## 2. Screen Shell & Navigation (`LabScaffold.kt`)

### `LabTab`
```kotlin
data class LabTab(
    val title: String,
    val icon: ImageVector? = null,
    val badge: String? = null,
)
```

### `DroidLabScaffold`
Top-level screen shell for every `*Screen.kt`. Automatically renders `TopAppBar` (with back button, title, optional subtitle, actions), `SnackbarHost`, optional `topBanner` (e.g., `LabPermissionBanner`), and `LabTabBar` (`PrimaryTabRow` for `<= 3` tabs, `PrimaryScrollableTabRow` for `4+` tabs).
```kotlin
DroidLabScaffold(
    title = "Platform 36 & Health",
    subtitle = "Android 15/16 • API ${Build.VERSION.SDK_INT}",
    onBack = onBack,
    tabs = tabs, // List<LabTab>
    selectedTabIndex = selectedTabIndex,
    onSelectTab = { selectedTabIndex = it },
    actions = { /* optional IconButtons */ },
    topBanner = {
        LabPermissionBanner(
            state = permissionState,
            title = "Permissions Required",
            description = "...",
        )
    },
) {
    when (selectedTabIndex) {
        0 -> TabOne(...)
        1 -> TabTwo(...)
    }
}
```
- Also available standalone: `LabTabBar(tabs, selectedTabIndex, onSelectTab, modifier)` for nested sub-tab strips.

---

## 3. Page & Card Containers (`LabContainers.kt`)

| Component | Purpose | Key Parameters |
|:---|:---|:---|
| `LabTabPage` | Standard `LazyColumn` for tab content (`fillMaxSize`, `16.dp` padding, `12.dp` spacing). | `modifier`, `contentPadding`, `verticalSpacing`, `content: LazyListScope.() -> Unit` |
| `LabScrollPage` | Vertically-scrollable `Column` for non-lazy views. | `modifier`, `contentPadding`, `verticalSpacing`, `content: @Composable ColumnScope.() -> Unit` |
| `LabSectionCard` | Standardized Material 3 `Card` with header icon, title, subtitle, optional `badge`, optional `headerAction`. | `title`, `subtitle?`, `icon?`, `tone: LabTone = LabTone.PRIMARY`, `badge?`, `headerAction?`, `content` |
| `LabCollapsibleSection` | Expandable/collapsible `Card` (`rememberSaveable(title)`) for dense diagnostics, raw payloads, or secondary controls. | `title`, `subtitle?`, `icon?`, `initialExpanded = false`, `badge?`, `content` |
| `LabEmptyState` | Centered empty/unavailable state card with icon, title, subtitle, and optional action button. | `icon`, `title`, `subtitle`, `actionLabel?`, `onAction?` |

**Example:**
```kotlin
LabTabPage {
    item {
        LabSectionCard(
            title = "AppJankStats (API 36)",
            subtitle = "Frame histogram & jank counters",
            icon = Icons.Default.Speed,
            badge = { LabStatusBadge("API 36+", tone = LabTone.INFO) },
        ) {
            // controls & key-value rows
        }
    }
    item {
        LabCollapsibleSection(title = "Raw Diagnostics", initialExpanded = false) {
            LabCodeBlock(text = rawDump)
        }
    }
}
```

---

## 4. Data Display, Telemetry & Logs (`LabDataDisplay.kt`)

### Semantic Tones (`LabTone` & `resolveLabToneColors`)
- `LabTone.NEUTRAL` — muted surface (`onSurfaceVariant`)
- `LabTone.PRIMARY` — theme primary highlight
- `LabTone.INFO` — informational status (`droidColors.info`)
- `LabTone.SUCCESS` — supported / active / valid (`droidColors.success`)
- `LabTone.WARNING` — caution / degraded / API-gated (`droidColors.warning`)
- `LabTone.ERROR` — failure / missing permission (`colorScheme.error`)

### Components
| Component | Purpose | Key Parameters |
|:---|:---|:---|
| `LabStatusBadge` | Compact pill badge with optional icon. | `text`, `tone = LabTone.NEUTRAL`, `icon?` |
| `LabKeyValueRow` | Two-column `label` / `value` row (`0.46f` / `0.54f`), optional `monospace`, `tone`, `copyable` (clipboard + toast). | `label`, `value`, `monospace = false`, `tone?`, `copyable = false`, `maxLines = 2` |
| `LabKeyValueList` | Vertical list of `Pair<String, String>` as `LabKeyValueRow`s (vararg or `List`). | `vararg items` or `items: List<Pair<String, String>>`, `monospace`, `copyable` |
| `LabInfoSection` | One-call `LabSectionCard` + `LabKeyValueList`. | `title`, `vararg items`, `subtitle?`, `icon?`, `tone`, `monospace`, `copyable`, `badge?`, `headerAction?` |
| `LabBooleanRow` | Key-value row rendering a boolean as a `LabStatusBadge` (`SUCCESS` / `NEUTRAL`). | `label`, `enabled`, `trueLabel = "Supported"`, `falseLabel = "Unsupported"` |
| `LabBooleanList` | Vertical list of `Pair<String, Boolean>` as `LabBooleanRow`s. | `vararg items`, `trueLabel`, `falseLabel` |
| `LabMetric` & `LabMetricGrid` | Non-scrollable multi-column KPI grid safe inside `LazyColumn`. | `metrics: List<LabMetric>`, `columns = 2` |
| `LabMetricCard` | One-call `LabSectionCard` wrapping `LabMetricGrid`. | `title`, `metrics`, `columns = 2`, `subtitle?`, `icon?`, `badge?`, `headerAction?` |
| `LabLogConsole` | Monospace terminal log viewer with count badge, copy-all, and optional clear button. | `title`, `logs: List<String>`, `onClear?`, `maxHeight = 220.dp`, `emptyMessage` |
| `LabCodeBlock` | Scrollable monospace JSON/hex/payload viewer with copy button. | `text`, `title?`, `copyable = true`, `maxHeight = 200.dp` |

---

## 5. Interactive Controls & Banners (`LabControls.kt`)

| Component | Purpose | Key Parameters |
|:---|:---|:---|
| `LabActionStyle` | `FILLED`, `TONAL`, `OUTLINED`, `TEXT`, `DESTRUCTIVE` | — |
| `LabAction` & `LabActionRow` | Wrapping `FlowRow` of action buttons with unified sizing/icons. | `actions: List<LabAction>` |
| `LabQuickActions` | Compact vararg `Pair<String, () -> Unit>` button strip. | `vararg actions`, `style = LabActionStyle.TONAL`, `enabled = true` |
| `LabChipSelector` | Generic single-select `FilterChip` group (`FlowRow` or `scrollable = true`). | `options: List<T>`, `selected: T`, `onSelect`, `labelProvider`, `scrollable = false` |
| `LabMultiChipSelector` | Generic multi-select `FilterChip` group in a `FlowRow`. | `options: List<T>`, `selected: Set<T>`, `onToggle`, `labelProvider` |
| `LabDropdownSelector` | Outlined dropdown button + `DropdownMenu` for `List<T>`. | `label`, `options`, `selected`, `onSelect`, `labelProvider` |
| `LabLabeledSlider` | Label + `LabStatusBadge` readout + Material 3 `Slider`. | `label`, `value`, `onValueChange`, `valueText`, `valueRange = 0f..1f`, `steps = 0`, `enabled = true` |
| `LabSwitchRow` | Title + optional subtitle + Material 3 `Switch`. | `title`, `checked`, `onCheckedChange`, `subtitle?`, `enabled = true` |
| `LabSwitchList` | Compact vertical stack of `Triple<String, Boolean, (Boolean) -> Unit>` switches. | `vararg items` |
| `LabTextField` | Standardized `OutlinedTextField` (`tileCorner`, optional `monospace`). | `value`, `onValueChange`, `label`, `placeholder?`, `singleLine = true`, `monospace = false`, `keyboardType`, `enabled`, `trailingIcon?` |
| `LabCommandCard` | `LabSectionCard` + `LabTextField` + optional `extraContent` + full-width `Button`. | `title`, `value`, `onValueChange`, `fieldLabel`, `buttonLabel`, `onExecute`, `subtitle?`, `placeholder?`, `monospace`, `enabled`, `icon?`, `extraContent?` |
| `LabBanner` | Semantic status banner (`INFO`, `SUCCESS`, `WARNING`, `ERROR`) with optional action button. | `message`, `title?`, `tone = LabTone.INFO`, `icon?`, `actionLabel?`, `onAction?` |

---

## 6. Runtime Permissions & Formatters

### `LabPermissions.kt`
- `rememberLabPermissionState(permissions: List<String>, onResult: (Map<String, Boolean>) -> Unit = {}): LabPermissionState`
  - Properties: `missingPermissions: List<String>`, `allGranted: Boolean`
  - Methods: `refresh()`, `launchRequest()`
  - **Note on `OBJECT_GAPS`:** `LabPermissionState.missingPermissions` should also be surfaced in UI (e.g. inside `description` or a `LabStatusBadge`) where appropriate.
- `LabPermissionBanner(state, title, description, optional = false, actionLabel = "Grant")`
  - Automatically hides when `state.allGranted == true`. Pass into `DroidLabScaffold(topBanner = { ... })` or place at top of a tab.

### `LabFormatters.kt`
- `LabFormatters.formatTimestamp(timestampMs: Long, withDate: Boolean = false): String` (`HH:mm:ss.SSS` or `yyyy-MM-dd HH:mm:ss`, `"N/A"` if `<= 0`)
- `LabFormatters.formatBytes(bytes: Long): String` (`B`, `KB`, `MB`, `GB`)
- `LabFormatters.formatDurationMs(ms: Long): String` (`ms`, `s`, `m s`)
- `LabFormatters.parseFlexibleInt(raw: String): Int?` (decimal or `0x` hex)

---

## 7. Checklist for Every Subagent Writing UI

1. **Top-level `*Screen.kt`** uses `DroidLabScaffold` with `List<LabTab>` and `LabPermissionBanner` (if permissions apply).
2. **Each tab** uses `LabTabPage` (or `LabScrollPage`) and organizes sections with `LabSectionCard` / `LabCollapsibleSection`.
3. **All model properties** in your domain's data classes are rendered via `LabKeyValueRow` / `LabBooleanRow` / `LabMetricGrid` / `LabCodeBlock` so `Analyzer/memory/OBJECT_GAPS.md` reports **0 unused attributes** for your domain.
4. **All interactive controls** use `LabActionRow`, `LabQuickActions`, `LabChipSelector`, `LabDropdownSelector`, `LabLabeledSlider`, `LabSwitchRow`, `LabTextField`, or `LabCommandCard`.
5. **All new `@Composable` functions** (if any custom domain visual is needed) have KDoc comments.
