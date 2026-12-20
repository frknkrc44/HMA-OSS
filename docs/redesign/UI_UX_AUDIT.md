# HMA-OSS Manager — UI/UX Audit

Status: **Phase 1–3 deliverable** (assessment, journey mapping input, problem identification). Describes the code before the redesign; bugs B1–B5 (§3.2) are scheduled for phase P0 in [IMPLEMENTATION_PLAN](IMPLEMENTATION_PLAN.md).

Related: [USER_JOURNEYS](USER_JOURNEYS.md) · [INFORMATION_ARCHITECTURE](INFORMATION_ARCHITECTURE.md) · [DESIGN_SYSTEM](DESIGN_SYSTEM.md) · [REDESIGN_PROPOSAL](REDESIGN_PROPOSAL.md) · [IMPLEMENTATION_PLAN](IMPLEMENTATION_PLAN.md)

---

## 1. Technical baseline

| Area | Current state | Evidence |
|---|---|---|
| UI toolkit | Android Views + Fragments, ViewBinding (vbpd delegate). No Compose. | `app/build.gradle.kts` (`viewBinding = true`), every fragment uses `by viewBinding(...)` |
| Components | Material Components 1.14 with **Material 3 themes** (`Theme.Material3.DynamicColors.*`), AppCompat, AndroidX Preference 1.2.1, SwipeRefreshLayout, ViewPager2, Coil 3 | `res/values/themes.xml:2,20`, `gradle/libs.versions.toml` |
| Navigation | Single activity, one flat graph (`home_nav_graph.xml`, 17 destinations), Safe Args, **no `<action>` elements**, every screen reached by `navigate(id, args)` | `home_nav_graph.xml`, `ui/util/Fragment.kt:40` |
| Inter-screen data | Fragment Result API with string keys (`app_select`, `app_opposite_select`, `template_settings`, `settings_template_conf`, `setting_select`, `bulk_app_settings`) registered just before navigating | `TemplateSettingsFragment.kt`, `AppSettingsV2Fragment.kt:520-575` |
| State | Small ViewModels holding mutable `Pack`/`StateFlow`s; no SavedStateHandle; `ConfigManager` is a global mutable singleton; package list in `PackageHelper` (global flows) | `AppSettingsViewModel.kt`, `BulkConfigWizardViewModel.kt`, `PackageHelper.kt` |
| Persistence from UI | `ConfigManager` setter → `saveConfig()` → `ServiceClient.config` → pipe FD to `system_server`. Fire-and-forget; **no success/error is returned to the UI** | `ConfigManager.kt`, `ServiceClient.kt` |
| Theming | Dynamic color when available, else selectable accent; light/dark/system; pure black; wallpaper-as-background with alpha | `MainActivity.kt:27-41`, `res/xml/settings.xml`, `ThemeUtils.kt` |
| Edge-to-edge | `enableEdgeToEdge()` + per-screen `applyPageWindowInsets` | `MainActivity.kt`, `Fragment.kt:107` |
| Large screens | No `layout-land`, `layout-sw600dp`, or adaptive layouts | `res/` listing |
| Accessibility | **Zero `contentDescription` attributes in all 32 layouts**; status conveyed by card color; programmatic home item backgrounds | `grep -c contentDescription res/layout/*.xml` |
| Localization | 26 locales via Crowdin; only `values/strings.xml` is source | `crowdin.yml` |

### Reusable assets worth keeping

- `ServiceClient` / `ConfigManager` / `PackageHelper` — the full data API the redesign needs already exists.
- `AppItemView` (icon, label, package, checkbox, "enabled" badge) — a good basis for a richer app row.
- `AppSelectAdapter` filtering (label + package search, system-app toggle, 4 sort orders + reverse) — logic is reusable; presentation is not.
- Theme options in `PrefManager` (accent, black theme, wallpaper) — user-visible features to preserve.
- `EdgeToEdgePreferenceFragment` and insets helpers.

---

## 2. Screen inventory

```mermaid
flowchart TD
    Home[Home<br/>status card + 9 tiles + backup/restore]
    Home --> AppManage[Manage apps<br/>AppManageFragment]
    Home --> TplManage[Manage templates]
    Home --> Presets[Show presets]
    Home --> Bulk[Bulk config wizard]
    Home --> Logs[Logs ‹tabs: Logs / Filter logs›]
    Home --> Settings[Settings]
    Home --> About[About]
    Home --> Backup[Backup / Restore]
    Home -. sick mode .-> Fix[Fix issue]

    AppManage --> AppSettings[App settings V2]
    AppSettings --> Spoof[[Spoofing — child fragment]]
    AppSettings --> TplCfg[[Template config — child fragment]]
    TplCfg -->|dialog| PickTpl((template multi-choice))
    TplCfg -->|dialog| PickPreset((preset multi-choice))
    TplCfg --> Scope1[Select apps ‹extra invisible›]
    TplCfg --> Scope2[Select apps ‹extra visible›]
    TplCfg --> ExtraSettings[Settings template inner]
    ExtraSettings --> EditSetting[Edit setting]

    TplManage --> TplSettings[Template settings]
    TplSettings --> Scope3[Select apps ‹target›]
    TplSettings --> Scope4[Select apps ‹applied, filtered›]
    TplManage --> SetTplConf[Settings template conf]
    SetTplConf --> ExtraSettings

    Presets --> PresetInner[Preset app list]
    Presets --> SetPresetInner[Settings preset list]
    Presets --> Scope5[Select apps ‹ignored for presets›]

    Bulk --> Scope6[Select apps]
    Bulk --> AppSettings
    Settings --> AppSettings
```

Max depth from Home to a leaf: **5 levels** (Home → Apps → App settings → Template config → Select apps / Extra settings → Edit setting).

| # | Screen | Purpose | Notes |
|---|---|---|---|
| 1 | Home | Status + launcher for everything | 9 equal-weight tiles, status card color-coded, "How to use" dialog with 3 paragraphs |
| 2 | Manage apps | List installed apps; tap → app settings | Shows "enabled" badge only; no counts, no mode, no multi-select |
| 3 | App settings V2 | Per-app config; also used for bulk & default config | Preference screen with nested child fragments; auto-saves on pause |
| 4 | Spoofing (child) | Installation-source spoofing switches | Separate page for 3 switches |
| 5 | Template config (child) | Mode, templates, presets, settings templates/presets, extra lists | Core of the product hidden one level below a row labelled "Template config" |
| 6 | Manage templates | List app templates and settings templates, create (3 buttons), help dialog | Mixed list of two unrelated entity types |
| 7 | Template settings | Name, (read-only) mode, "target apps", "applied apps", delete | Saves via result on back |
| 8 | Settings template conf | Name, settings list, applied apps | |
| 9 | Settings template inner / Edit setting | Edit replacement items | Technical (database/name/value) |
| 10 | Show presets | Lists app presets, settings presets, "Ignored apps" pseudo-entry, refresh | "Show" implies read-only but contains an editable list |
| 11 | Preset app list / Settings preset list | Read-only membership | |
| 12 | Select apps (Scope) | Generic multi-select picker | Same title "Select apps" for 6 different meanings |
| 13 | Bulk config wizard | Pick apps + config → apply | Two rows + Apply button |
| 14 | Logs (tabbed) | Logs + filter stats | Log level filter, export, clear |
| 15 | Settings | Language, theme, module, service, update | Mixes cosmetic and dangerous options; contains "Default config" and "Disable hooks" |
| 16 | Backup / Restore | Category/item selection + SAF | Separate entries for backup and restore |
| 17 | Fix issue | Conflicting modules | Reached only from status card in one state |
| 18 | About | Credits, links | |

---

## 3. Usability problems

Severity: **S1** = causes data loss or wrong configuration, **S2** = blocks/slows a core task, **S3** = friction/inconsistency, **S4** = polish.

### 3.1 Mental model & terminology

| ID | Sev | Problem | Evidence |
|---|---|---|---|
| T1 | S2 | **"Target" means opposite things.** In template editor, *target apps* = apps to hide/show; in app settings the *target* is the app being configured (the observer). | `TemplateSettingsFragment.kt` (`targetApps` → template `appList`), `app_exclude_target_installation_source` |
| T2 | S2 | "Applied apps" vs "target apps" requires understanding the internal two-sided relation (observer ↔ observed). Users think "hide **X** from **Y**". | `template_applied_count`, `template_apps_*_count` |
| T3 | S2 | **Template type is a hidden filter.** A whitelist template never appears for a blacklist app and vice versa; the dialog shows an empty state titled "Manage templates" with no explanation. | `AppSettingsV2Fragment.kt:440-466` |
| T4 | S3 | "Show presets" / "Presets" / "Settings presets" / "Template config" / "Settings templates" — five similar nouns for two concepts (reusable app lists, setting overrides). | `strings.xml` |
| T5 | S3 | "Enable hide" is the master switch for *restricting what this app can see*, not hiding the app itself. Ambiguous. | `app_enable_hide` |
| T6 | S3 | Presets hide regardless of mode, templates depend on mode, extra lists flip meaning with mode — none of this precedence is visible. | `HMAService.shouldHideInt` |

### 3.2 Data safety

| ID | Sev | Problem | Evidence |
|---|---|---|---|
| D1 | **S1** | **Bulk wizard Apply with default state removes configuration.** `appConfig` starts as `null`; Apply calls `setAppConfig(pkg, null)` for every selected app, deleting existing configs. No confirmation, no undo. | `BulkConfigWizardViewModel.kt:17`, `BulkConfigWizardFragment.kt` apply loop |
| D2 | **S1** | Bulk Apply overwrites each app's full config (templates, extra lists, spoofing) with the shared one. No merge option, no preview of what will be replaced. | same |
| D3 | **S1** | **Switching work mode silently clears applied templates and swaps the two extra lists.** No warning, no undo. | `AppSettingsV2Fragment.kt:421-435` |
| D4 | S2 | Turning "Enable hide" off and leaving the screen deletes the entire app config (`setAppConfig(pkg, null)`), losing templates/lists. Re-enabling starts from defaults. | `AppSettingsV2Fragment.kt` `saveConfig()` |
| D5 | S2 | New template with empty name is silently discarded on back. | `TemplateManageFragment.kt:76` (`if (name.isNullOrEmpty()) return`) |
| D6 | S2 | Config writes are fire-and-forget; if the service is down or rejects the version, the UI shows nothing. | `ServiceClient` proxy returns defaults |
| D7 | S3 | Multi-choice dialogs (templates, presets, permissions) discard changes on outside-tap without notice. | `MaterialAlertDialogBuilder.setMultiChoiceItems` |
| D8 | **S1** | **Restore ignores the "overwrite settings templates" switch.** `overwriteSettingsTemplates` reads `binding.switchOverwriteTemplates` (the app-templates switch) instead of `binding.switchOverwriteSettingsTemplates` (`@+id/switch_overwrite_settings_templates`), so settings templates are overwritten or kept according to the wrong control. | `BackupRestoreFragment.kt:47` (used at `:295`), `fragment_backup_restore.xml:84,104` |
| D9 | S2 | The service deletes **empty** templates and settings templates on every load/write, then drops dangling references from `scope`. A list created without members disappears silently. Any new-list flow must require ≥ 1 member before saving. | `common/.../Utils.kt` `cleanRemnantsFromConfig` (STEP 1–2) |

#### Bugs to fix before the redesign (phase P0)

| Bug | Audit ID | Fix |
|---|---|---|
| B1 | D1 | Bulk Apply disabled until a config is chosen; confirm before overwriting existing configs |
| B2 | D3 | Confirmation listing templates that will be removed and extra lists that will swap |
| B3 | V3 | Correct `excludeVoldIsolation` title |
| B4 | D5 | Inline name validation instead of silent discard |
| B5 | D8 | Read `switchOverwriteSettingsTemplates` for `overwriteSettingsTemplates` |

### 3.3 Navigation & efficiency

| ID | Sev | Problem | Evidence |
|---|---|---|---|
| N1 | S2 | Core settings (mode, lists) live in a sub-page named "Template config" that is one extra tap below app settings. | `app_settings_v2.xml` `templateConfig` |
| N2 | S2 | **Cannot apply a template to an app that is not yet enabled** — "Applied apps" picker only lists already-enabled apps of the same mode. Forces Apps → enable → back → Templates → edit. | `ScopeFragment.kt:26`, `list_empty_no_enabled` |
| N3 | S2 | No multi-select in the main app list; bulk actions live in a separate "wizard" destination. | `AppManageAdapter.kt` |
| N4 | S3 | Home is a flat menu of 9 equal tiles + 2 buttons; status occupies the top but doesn't summarize configuration (how many apps restricted, etc.). | `HomeFragment.kt:184-247` |
| N5 | S3 | Backup and Restore are separate entries leading to the same screen. | `HomeFragment.kt:232-247` |
| N6 | S3 | App settings sub-pages use a child-fragment back stack inside a Navigation destination — two back-stack systems; predictive back animations inconsistent. | `AppSettingsV2Fragment.kt:115-120,253-280` |
| N7 | S3 | Search, sort, "show system" are buried in overflow menus; filter state isn't visible on screen. | `menu_app_list.xml` |
| N8 | S3 | Management screens are hidden entirely when hooks aren't working, with no explanation in place. | `HomeFragment.kt:312-325` |
| N9 | S3 | "Default config for new apps" is hidden in Settings, not near app management. | `settings.xml` `defaultConfig` |
| N10 | S3 | **Hidden feature:** long-pressing the status card calls `ServiceClient.reloadConfigFromFile()` and only shows a toast. Undiscoverable; must become an explicit, labelled action (Settings → Maintenance). | `HomeFragment.kt:368-369` |

### 3.4 Feedback & states

| ID | Sev | Problem | Evidence |
|---|---|---|---|
| F1 | S2 | Bulk Apply with no apps selected silently does nothing. | `BulkConfigWizardFragment.kt` |
| F2 | S3 | App list rows show only an "enabled" mark — no mode, no count of hidden apps, no warning for conflicting/empty configs. | `AppManageAdapter.bind` |
| F3 | S3 | Empty-state copy for picker uses one generic string per class, and the template-picker empty state reuses a screen title as message. | `AppSelectFragment.EmptyDataObserver`, `AppSettingsV2Fragment.kt:458` |
| F4 | S3 | No "saved" feedback; force-stop warning appears as Snackbar only for some changes. | `showForceStopWarning` |
| F5 | S4 | Status uses color alone (primary/amber/error/grey) for state. | `HomeFragment.loadEnabledIndicator` |

### 3.5 Visual & consistency

| ID | Sev | Problem | Evidence |
|---|---|---|---|
| V1 | S3 | Home items styled programmatically (corner radii, colors) — bypasses theme, hard to keep consistent. | `HomeFragment.kt:107-185` |
| V2 | S3 | Three list idioms: Preference rows, custom `ListItemView`, `AppItemView`; differing paddings and touch targets. | layouts |
| V3 | S3 | Vold isolation switch reuses wrong label (`app_exclude_target_installation_source`). | `app_settings_v2.xml` `excludeVoldIsolation` |
| V4 | S4 | Hard-coded "GitHub"/"Telegram" labels. | `fragment_about_header.xml:107-114` |
| V5 | S4 | No large-screen layouts; app list and detail can't be side by side. | `res/` |

### 3.6 Accessibility

| ID | Sev | Problem |
|---|---|---|
| A1 | S2 | No content descriptions on any icon/image in layouts; icon-only menu items rely on titles only. |
| A2 | S3 | Status conveyed by color; insufficient for color-blind users. |
| A3 | S3 | Checkbox state in pickers is on a child view; row semantics (`role=checkbox`, state description) not exposed. |
| A4 | S3 | Long technical strings (package names, setting keys) without truncation strategy or copy affordance. |

### 3.7 Technical exposure

Ordinary users see: hook class/method lists (`disableHooks`), zygote GID permission names, Settings database names (`global`/`secure`/`system`), app-data isolation variants, "force clean env". These are valid power-user controls but are mixed with cosmetic settings at the same level.

---

## 4. Strengths to keep

- Fast, offline, no account; small APK.
- Rich per-app power: mode, lists, presets, extra lists, settings overrides, spoofing.
- Auto-detected presets (root apps, Xposed modules, detectors…) are a great "smart default".
- Logs + per-app filter statistics already exist — a foundation for "what is being hidden" feedback.
- Dynamic color and theme options already present.
- Selective backup/restore by category.

## 5. Constraints for any redesign

1. Persisted `JsonConfig` shape, field names, defaults and `configVersion` semantics must not change without explicit approval (shared with `system_server` module; version mismatch → writes rejected). The only approved change is the profiles addition (`JsonConfig.profiles`, `AppConfig.profile`, `configVerCode` 95 → 96) described in [REDESIGN_PROPOSAL §3.4](REDESIGN_PROPOSAL.md#34-data-model-impact).
2. The service removes empty templates/settings templates and dangling references (`cleanRemnantsFromConfig`); the UI must never rely on persisting an empty list.
3. Filtering precedence (extra lists → templates → presets → system-app exclusion → mode default) and settings-override precedence must be preserved.
4. `PrefManager` (local) vs `JsonConfig` (service) separation must be respected.
5. Must work when the service is absent (read-only/limited mode).
6. minSdk 29, targetSdk 37; 26 locales via Crowdin — new strings only in `values/strings.xml`.
7. No new concealment/detection-bypass capabilities; the redesign only re-presents existing ones.
