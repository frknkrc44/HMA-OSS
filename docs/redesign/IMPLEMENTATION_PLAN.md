# HMA-OSS Manager — Implementation Plan

Status: **Approved — review gate passed (§1).** Phases run in the order below; each leaves the app shippable.

Related: [REDESIGN_PROPOSAL](REDESIGN_PROPOSAL.md) · [INFORMATION_ARCHITECTURE](INFORMATION_ARCHITECTURE.md) · [DESIGN_SYSTEM](DESIGN_SYSTEM.md) · [UI_UX_AUDIT](UI_UX_AUDIT.md) · [USER_JOURNEYS](USER_JOURNEYS.md)

---

## 1. Review gate — resolved decisions

| # | Decision | Resolution |
|---|---|---|
| 1 | UI toolkit | **Compose, incremental**: new screens are Fragments hosting `ComposeView` inside the existing Navigation graph; app chrome is Views `NavigationBarView` / `NavigationRailView` with `NavigationUI` multiple back stacks |
| 2 | Overall model | **Approach A** (App-centric hub) + **profiles from B** as a feature inside A + C sentence summaries and quick setup |
| 3 | Vocabulary | Table in REDESIGN_PROPOSAL §1 plus *profile* and the **Library** tab; **new string keys** for renamed concepts (existing keys keep their old meaning so translations don't silently mismatch) |
| 4 | Bulk default | **Merge**; replace only on explicit choice; always undoable |
| 5 | Profiles | **Implemented** via schema option B1 (REDESIGN_PROPOSAL §3.4): `JsonConfig.profiles`, `AppConfig.profile`, materialized configs, `configVerCode` 95 → 96 |
| 6 | Bulk wizard & classic screens | **Removed** once the parity checklist passes; no "classic UI" toggle |
| 7 | Pre-redesign safety fixes | **First**, as a separate small change on the current UI (P0: bugs B1–B5) |
| 8 | Tests | **Add JVM unit tests** for the data layer and schema (P1–P3) |

## 2. Profiles — schema summary

Full design in REDESIGN_PROPOSAL §3.4. Changes outside `:app` are limited to `common/.../JsonConfig.kt`, `common/.../Utils.kt` (`cleanRemnantsFromConfig`) and `configVerCode` in the root `build.gradle.kts`. No change to hooks, `shouldHideInt`, settings-replacement logic, or AIDL.

- `JsonConfig.profiles: MutableMap<String, AppConfig> = mutableMapOf()`; `AppConfig.profile: String? = null`.
- Linked apps keep full materialized `AppConfig`s; the service ignores `profile`. Editing a profile rewrites every linked `scope` entry and `defaultConfig` (if linked) in one save. *Customize this app* = detach (clear `profile`, keep values).
- `cleanRemnantsFromConfig` also cleans `apply*` references inside profile bodies and nulls `profile` references to missing profiles in `scope` and `defaultConfig`; profile bodies are not removed when empty.
- New `PROFILE` backup category. Older apps restoring new backups lose only the links.
- Out-of-sync detection on load (linked app ≠ profile) → *Re-apply* / *Detach*.

## 3. Target layering (app module)

```text
Compose screens → ViewModels (StateFlow<UiState>)
  → ConfigRepository (intent ops + undo stack + profile sync) → ConfigManager → ServiceClient
  → AppsRepository (PackageHelper ⨝ config → AppRowUi)
  → StatusRepository (service state, config-version mismatch → read-only)
  → EffectiveVisibility (pure mirror of shouldHideInt, Preview only)
```

Rules: every mutation snapshots the config before writing; undo = `importConfig(snapshot)`; the undo stack is cleared when the config is reloaded from the service; lists and settings templates are never persisted empty (draft in the ViewModel until ≥ 1 member, because the service deletes empty ones).

## 4. Phases

Validation for every phase: `./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest`, plus `./gradlew :zygote:assembleDebug` when `:common` changes.

| Phase | Depends on |
|---|---|
| D Sync design docs | – |
| P0 Safety fixes on current UI | – |
| P1 Test harness | – |
| P2 Profiles schema | P1 |
| P3 Data layer | P1, P2 |
| P4 Compose foundation & design system | P1 |
| P5 App shell & global states | P3, P4 |
| P6 App picker | P3, P4 |
| P7 Apps tab + selection mode | P5, P6 |
| P8 App detail | P7 |
| P9 Library: lists & smart lists | P5, P6 |
| P10 Setting overrides | P9 |
| P11 Profiles UI | P2, P8, P9 |
| P12 Overview | P3, P5 (P11 for profile suggestions) |
| P13 Activity | P5 |
| P14 Settings, Backup & restore, About | P2, P5 |
| P15 Adaptive layouts | P7–P11 |
| P16 Accessibility & consistency review | P7–P15 |
| P17 Regression & parity | P16 |
| P18 Remove legacy | P17 |

### Status

| Phase | Status |
|---|---|
| D, P0–P16 | Done. Validation (`:app:assembleDebug :app:lintDebug :app:testDebugUnitTest :common:testDebugUnitTest`) passes. |
| P17 | Done: parity checklist (`PARITY_CHECKLIST.md`) and regression tests; open gaps are listed there. |
| P18 | Done. *Fix issues* rebuilt in Compose (`ui/redesign/overview/FixIssueFragment`, still `nav_fix_issue`; closes G4); *Classic tools* row, legacy nav destinations, fragments, adapters, views, view models, layouts, menus and XML preference screens deleted, together with the `androidx.preference`, `swiperefreshlayout` and `vbpd` dependencies. Unused legacy strings stay until the next Crowdin sync. |
| Follow-ups | G3 and G7–G11 resolved; G5 mostly done; app dependencies done. See [Follow-ups after P18](#follow-ups-after-p18). |

Deviations from this plan, recorded by the implementers:

- **Profiles — "Use for new apps"**: a switch on the profile screen links *Defaults for new apps* to that profile (the defaults take the profile's setup and follow its changes). Turning it off unlinks the defaults and keeps their current values; it doesn't clear them.
- **App picker**: *Done* (or the purpose-specific label such as *Create*) always confirms, even when nothing changed. Callers compare with the initial selection before writing, so an unchanged confirmation writes nothing. Incompatible apps are shown disabled with the reason, never hidden.
- **Backup & restore**: every category (apps, lists, setting overrides, profiles) has its own *Replace* / *Add* choice. *Add* keeps current items and takes the backup's item on a name clash. The legacy screen ignored "don't overwrite settings templates" when both other overwrite switches were on; the new screen applies each choice independently.
- **Settings**: the legacy home screen was reachable through a temporary *Classic tools* row in Settings until P18, which removed it.
- **Fix issues**: P18 rebuilt the legacy screen in Compose instead of sending its callers to the Overview conflict card. It keeps the same list (`Utils.conflictedModules` the service can see), the same migrate / uninstall-only dialog and result messages, adds an intro and an empty state, and reloads the list when the screen starts again (after the system uninstall dialog).
- **P16 review**: the read-only banner shown on every screen while the service can't save is now a single line with its action and an expand button; it opens expanded only the first time a state appears. Overview keeps the full status card. Concept icons come from one mapping (`HmaIcons`), smart lists use the `auto_awesome` icon from the design system, and app-icon loading is shared (`rememberAppIcon`).

### D — Sync design docs

- Update `docs/redesign/*` to the confirmed decisions: profiles as a schema change, "Lists" tab renamed "Library", Compose incremental with Views navigation bar/rail, P0 bug list including B5, this phase list (no schedule chart).
- Acceptance: docs consistent with this plan; no code touched.

### P0 — Safety fixes on the current UI

- Components: `BulkConfigWizardFragment` / `BulkConfigWizardViewModel`, `AppSettingsV2Fragment` (mode switch), `app_settings_v2.xml` + new string, `TemplateManageFragment` / `TemplateSettingsFragment`, `BackupRestoreFragment.kt:47`.
- Changes (bugs in [UI_UX_AUDIT §3.2](UI_UX_AUDIT.md#32-data-safety)): B1 disable Apply until a config is chosen and confirm overwriting existing configs; B2 confirmation listing removed templates and swapped lists on mode change; B3 correct `excludeVoldIsolation` label; B4 inline name validation; B5 read `switchOverwriteSettingsTemplates` for `overwriteSettingsTemplates`.
- Acceptance: each bug reproduced before and gone after (manual); build + lint green.
- Regression: bulk apply on configured and unconfigured apps; mode switch in both directions; restore with every overwrite-switch combination.

### P1 — Test harness

- Add JUnit (and kotlinx-coroutines-test) to the `:app` and `:common` test source sets via the version catalog; add a `testDebugUnitTest` step to `pull_request.yml`.
- Acceptance: a trivial test runs in CI.
- Risk: `cleanRemnantsFromConfig` uses `AppPresets.instance` / `SettingsPresets.instance` (may need Android). If so, extract a behavior-identical pure overload taking preset-name sets (reviewed in P2).

### P2 — Profiles schema

- Components: `common/.../JsonConfig.kt`, `common/.../Utils.kt`, root `build.gradle.kts` (`configVerCode`).
- Acceptance: golden tests — existing sample configs parse and serialize unchanged except the new defaulted fields; profile cleanup rules (§2); version-95 JSON parses; `:zygote:assembleDebug` green; `shouldHideInt` untouched (diff check).
- Regression: install app + module; existing config survives the upgrade (service rewrites the version); filtering unchanged on a test device.

### P3 — Data layer

- New `ConfigRepository` (restrict/unrestrict, `setMode` with explicit consequences, add/remove lists, set extra lists, `copySetup(merge|replace)`, create/rename/duplicate/delete list, set list members, set list users — creating scope entries from `defaultConfig` — profile CRUD/link/detach/sync, overrides CRUD, undo), `AppsRepository`, `StatusRepository` (capture the service JSON `configVersion` in `ConfigManager.init` before it is overwritten), `EffectiveVisibility`.
- Acceptance: unit test per operation (expected JSON diff); undo byte-identical; profile sync updates all linked apps and `defaultConfig`; `EffectiveVisibility` table tests for every precedence rule; no empty list ever persisted.

### P4 — Compose foundation & design system

- Add the Compose compiler plugin + BOM, material3, material3-adaptive, activity/lifecycle-compose, ui-tooling(-preview, debug only), coil3-compose to `libs.versions.toml` (versions verified at implementation time).
- Theme bridge: Compose `ColorScheme` from the active Views theme attributes (dynamic color, accent list, pure black, wallpaper alpha).
- Components ([DESIGN_SYSTEM §6](DESIGN_SYSTEM.md#6-components)): StatusBanner, AppRow, ListRow, ProfileRow, SummaryChip, FilterChipRow, SelectionTopBar, ReviewSheet, ConfirmSheet, UndoSnackbar host, SectionHeader, ExpandableSection, EmptyState, SkeletonRow, SettingRow — each with previews and accessibility semantics.
- Acceptance: preview gallery screen in debug builds; release APK size delta recorded in the PR; lint green.

### P5 — App shell & global states

- `activity_main.xml` navigation bar/rail; 4 top-level destinations (Overview · Apps · Library · Activity); multiple back stacks; Settings top-bar action; legacy Home reachable through a temporary "Classic tools" entry in Settings until P18.
- Global read-only mode + banner driven by `StatusRepository` (service off, hooks failed, config-version mismatch).
- Acceptance: tab switching preserves stacks; predictive back; read-only mode blocks every write with an explanation.

### P6 — App picker

- Shared full-screen picker: purpose title, search, chips (All · Selected n · System), select all visible, Done, discard confirmation, "will be restricted" hints; no hidden mode filtering (incompatible items shown disabled with a reason).

### P7 — Apps tab + selection mode

- List, chips/sort persisted (`PrefManager` sort/system keys reused), sentence summaries, risky-package banner, empty states, selection mode, review sheet (merge default), Undo. The bulk wizard entry is not part of the new UI.

### P8 — App detail

- Single-page editor per [INFORMATION_ARCHITECTURE §4.3](INFORMATION_ARCHITECTURE.md#43-app-detail): mode confirmation sheet, Preview, Advanced, launch / force-stop (multi-user chooser preserved), force-stop hint, Samsung isolation visibility rule preserved, **Defaults for new apps** (same editor, `defaultConfig`).

### P9 — Library: lists & smart lists

- Lists section, list detail (members / used by / duplicate / compare / delete with Undo), new-list flow requiring ≥ 1 member, smart lists (membership via `getPackagesForPreset`, refresh via `reloadPresetsFromScratch`, never-include list).

### P10 — Setting overrides

- Shared sets, built-in sets (read-only), per-app overrides from App detail → Advanced; editor bottom sheet with database chips and key autocomplete (`listAllSettings`).

### P11 — Profiles UI

- Library → Profiles section, profile editor (App detail editor in profile mode), Used by, App detail profile row (link / edit profile / customize = detach), out-of-sync banner, bulk *Apply profile…* (review sheet shows replaced setups + Undo), Defaults may link a profile, "create profile from identical setups" suggestion.

### P12 — Overview

- Status banner states, counts, quick actions, attention cards (uninstalled restricted apps, update, profile suggestion, migrate data); internet-consent and update dialogs preserved (as cards/sheets); Fix issues reachable from the banner.

### P13 — Activity

- Statistics (sorted, row → App detail, reset with confirmation) and Logs (level chips, reverse order, search, export via SAF, clear with confirmation); reuse `PrefManager.logFilter_*`.

### P14 — Settings, Backup & restore, About

- Regroup existing keys per [INFORMATION_ARCHITECTURE §4.9](INFORMATION_ARCHITECTURE.md#49-settings) (no key changes); explicit *Reload config from file* in Maintenance (replaces the hidden status-card long-press); single Backup & restore screen with categories including Profiles, restore preview (counts, missing apps), session Undo; About labels moved to string resources.

### P15 — Adaptive layouts

- Rail ≥ 600 dp; list-detail ≥ 840 dp for Apps and Library; landscape, foldable, tablet.

### P16 — Accessibility & consistency review

- See §6.

### P17 — Regression & parity

- See §5. Optional automated screenshots via mobile-mcp on an emulator.

### P18 — Remove legacy

- Delete superseded fragments/adapters/layouts/menus/XML preference screens/nav destinations (Home tiles, bulk wizard, template manage/settings, scope, presets, AppSettingsV2, settings-template screens, Fix/Logs fragments if replaced) and the temporary "Classic tools" entry.
- Keep string keys still referenced by other locales only until Crowdin sync removes them.

### Follow-ups after P18

Parity gaps and requests handled after the P18 cut-over. Paths are under `app/src/main/java/org/frknkrc44/hma_oss/`.

| Item | Status | What changed |
|---|---|---|
| Bulk setup (G3, bulk wizard equivalent) | Done | Apps selection ⋮ *Set up together…* opens App detail with a bulk target ("Set up N apps"). The draft is kept in `SavedStateHandle`; *Apply to N apps* → risky-package confirmation → `ui/redesign/appdetail/BulkApplyReviewSheet.kt` (merge by default, replace on choice) → `ConfigRepository.applySetup(setup, to, mode)` (review counts from `previewApplySetup`) → fragment result `bulk_setup` (`BulkSetupResult.kt`) → Undo snackbar in Apps. Apps ⋮ *How bulk setup works* opens `WikiUtils.bulkConfigWizardURL`. |
| Override editor for defaults and profiles (G7) | Done | `nav_override_set_detail` gained `editDefaults` and `profileName`; the per-app override editor handles app, defaults and profile owners, and the App detail *Setting overrides* row opens it for each of those targets. |
| Backup version check (G8) | Done | `BackupTransformer.compatibility()` → `Compatible` / `Newer` / `TooOld`. Backups older than `MIN_BACKUP_VERSION` (65) are refused with a dialog (the `-100` no-settings sentinel is exempt); newer backups restore with a warning. |
| Smart list filters (G9) | Done | Search, shared sort (`ui/compose/util/AppListSorting.kt`), *System* chip and a *Not installed* section. |
| Library help (G10) | Done | Help (?) on Library and list detail opens *Lists, smart lists and profiles*. |
| Crash banner (G11) | Done | Read-only banner *Protection crashed* with an *Open Settings* action. |
| Combinable app filters | Done | Apps tab and picker show two chip groups: *Status* (single choice; Apps: All · Restricted (n) · Not restricted; picker: All · Selected (n)) and *App type* (multi choice: User apps · System apps; at least one stays on; default User apps only). Shared model `AppTypes` in `ui/redesign/picker/AppTypeFilter.kt`. Preferences `appsTab_filter`, `appFilter_showSystem` and the new `appFilter_showUser`; the removed `SYSTEM` status migrates to All + System apps. Selected rows stay visible when their type is turned off. *Clear filters* resets search, status and type. |
| Selection helpers | Done | *Select all shown* / *Clear selection* button in the Apps top bar and a dismissible long-press selection tip. |
| Risky-package guard (G5) | Mostly done | Risky hints in restricting pickers and a shared confirmation on bulk and *Used by* paths; see `PARITY_CHECKLIST.md` G5 for what is left to verify. |
| App dependencies | Done | Data layer: manager-only detection in `data/AppDependencies.kt` and `data/AppDependencyRepository.kt` from public manifest data. Signals: `com.google.android.gms.version` meta-data or the C2DM `RECEIVE` permission → Google Play services and Google Services Framework; `BILLING` / `CHECK_LICENSE` → Play Store; used shared or static libraries → the declaring package. Limitations: only manifest declarations count (dynamic loading, reflection and intents are missed), and Firebase without the Play services meta-data is not detected. UI: App detail *Needs* section (`appdetail/AppDetailDependencies.kt`; first 3 rows + *Show all*, each with reasons and Visible / Hidden from this app, tap → that app) and "Used by N apps" dialog; warning "This app needs N hidden apps to work properly" with *Always show them* (`ConfigRepository.addToAlwaysShow`: adds them to *Always show*, removes them from *Also hide*, undoable, blocked when read-only); Preview line "Includes N apps this app needs"; Apps row hint "Needs N hidden apps". Visibility is the manager's prediction (`data/AppDependencyVisibility.kt` over `EffectiveVisibility`); smart lists count as empty when the service is down. No backend or AIDL change. |

## 5. Regression testing (P17, and per phase where relevant)

| Area | Method |
|---|---|
| Config semantics | Unit tests (P2, P3) + golden JSON round-trip on sample configs: single blacklist app, whitelist app with `excludeSystemApps=false`, extra/opposite lists, presets + ignored packages, settings templates/presets/extraSettings, `defaultConfig`, `disabledHooks`, profiles (linked, detached, dangling) |
| Old → new compatibility | Configure with the current release → upgrade → open every new screen and leave without edits → exported JSON identical except `configVersion` and defaulted profile fields |
| Backup/restore | Backups from the current release (with and without settings) restore identically; new backups with profiles; `minBackupVerCode` behavior unchanged |
| Service states | Manual matrix: module active, service off, no hooks, crashed, version-name mismatch, config-version mismatch |
| Backend scope | `git diff --stat master -- zygote/ stub/` empty; `common/` diff limited to `JsonConfig.kt` and `Utils.kt`; `./gradlew :zygote:assembleDebug` builds |
| Build/lint/tests | `./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest` in CI (`pull_request.yml`) |
| Devices | API 29, 31, 34, 36+ emulators; Samsung (data isolation category hidden), tablet, foldable |
| Locales | RTL (ar, fa, iw), long strings (de, ru), CJK |

Parity checklist (must all be reachable in the new UI before P18): every key in `app_settings_v2.xml`, `app_settings_spoofing_v2.xml`, `app_settings_template_config_v2.xml`, `settings.xml`, `settings_data_isolation.xml`, `settings_logging.xml`; every `ConfigManager` public mutator; every `ServiceClient` call used by current screens (launch/force stop, migrate data, reload presets, reload config from file, clear logs/stats, export logs).

## 6. Accessibility & consistency review (P16)

- Accessibility Scanner on each screen; zero critical issues.
- TalkBack walkthrough of J1, J2, J3, J6, J7 from USER_JOURNEYS.
- Font scale 200%, display size max, dark/light/pure black/wallpaper themes, dynamic color on/off.
- Consistency audit: one row component, one picker, one confirmation pattern, vocabulary table enforced (grep new strings for "template", "preset", "scope", "hook" outside Advanced/Settings).
- Tap counts for J1–J11 against the targets in USER_JOURNEYS §2.

## 7. Cross-cutting rules

- New strings only in `values/strings.xml`, **new keys** for renamed concepts, plurals for counts; land strings early (P4/P5) so Crowdin has time.
- `PrefManager` stays local-only; new keys only for UI state.
- No new concealment, spoofing, or detection-bypass capability; only re-presentation (profiles reuse existing fields).
- Small PRs per phase; app shippable at each step.

## 8. Risks & mitigations

| Risk | Mitigation |
|---|---|
| Schema bump requires app and module to update together | Already bundled (`manager.apk` inside the module zip); release notes |
| Profile sync drift (edits from an older app, restore) | Sync check on load; *Out of sync* with *Re-apply* / *Detach* |
| Compose adds APK size; the zip embeds the APK | Measure in P4; R8 shrinking in release; no icons-extended |
| Mixed Views chrome / Compose content theming | Single theme bridge (P4) |
| Undo overwriting an external reload (`reloadConfigFromFile`) | Clear the undo stack on reload |
| `setListUsers` creating scope entries changes behavior (the old picker hid those apps) | Picker labels "will be restricted"; review sheet summarizes |
| `EffectiveVisibility` drifts from backend logic | Table tests; code comment referencing `HMAService.shouldHideInt`; labelled "Preview" |
| Testing `:common` code that needs Android | Pure overload extraction (P1/P2) |
| Translation gap after new string keys | Land strings early; keep copy short |
| Merge conflicts with Crowdin bot commits | Shell-first, screen-by-screen PRs to master; legacy reachable until P18 |

## 9. Out of scope

- Changes to `:zygote` hooks, `HMAService.shouldHideInt` / settings-replacement logic, or AIDL.
- Any `JsonConfig` change beyond the approved profiles addition.
- New hiding, spoofing, or detection-bypass features.
- Migrating to Navigation Compose (possible follow-up after P18).
