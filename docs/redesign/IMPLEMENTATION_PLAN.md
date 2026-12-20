# HMA-OSS Manager — Implementation Plan

Status: **Phase 7–10 plan — not started.** Implementation begins only after the review gate in §1 is passed.

Related: [REDESIGN_PROPOSAL](REDESIGN_PROPOSAL.md) · [INFORMATION_ARCHITECTURE](INFORMATION_ARCHITECTURE.md) · [DESIGN_SYSTEM](DESIGN_SYSTEM.md) · [UI_UX_AUDIT](UI_UX_AUDIT.md)

---

## 1. Review gate — decisions required

| # | Decision | Recommendation | Alternatives |
|---|---|---|---|
| 1 | UI toolkit | Compose, incremental (Fragment-hosted `ComposeView` inside current Navigation graph) | Views + MDC M3 (same IA, ~1.5× effort per screen) |
| 2 | Overall model | Approach A (App-centric hub) + C summaries + B-lite reuse | B (profiles, schema change), C (rules) |
| 3 | Vocabulary | Adopt table in REDESIGN_PROPOSAL §1 using **new string keys** (existing keys keep old meaning so translations don't silently mismatch) | Reuse keys (faster, but 26 locales show stale wording) |
| 4 | Bulk default | Merge (additive); Replace is explicit | Replace (today's behavior) |
| 5 | Profiles | Deferred; separate proposal requiring a `JsonConfig` change | Implement B1 now |
| 6 | Bulk wizard & classic screens | Removed after parity | Keep "Classic UI" toggle for one release |
| 7 | Pre-redesign safety fixes (D1 bulk null config, D3 silent mode switch, V3 wrong label) | Ship as small independent PR before redesign | Fold into redesign |

## 2. Phase overview

```mermaid
gantt
  dateFormat  X
  axisFormat  %s
  section Foundation
  P0 Safety fixes (optional, approved separately) :p0, 0, 1
  P1 Data layer & test harness               :p1, 0, 2
  P2 Design system & app shell               :p2, after p1, 2
  section Screens
  P3 Apps + App detail + App picker          :p3, after p2, 3
  P4 Lists + list detail + overrides         :p4, after p3, 2
  P5 Overview + Activity                     :p5, after p3, 2
  P6 Settings, Backup & restore, About       :p6, after p4, 1
  section Hardening
  P7 Adaptive layouts                        :p7, after p6, 1
  P8 Regression, a11y & consistency review   :p8, after p7, 2
  P9 Remove legacy screens                   :p9, after p8, 1
```

Units are relative effort (≈ one focused week each for a single developer); not a commitment.

## 3. Phases

### P0 — Safety fixes (optional, independent PR)

- Bulk wizard: disable Apply until a config is chosen, confirm before overwriting existing configs.
- Mode switch: confirmation dialog describing removed lists/swapped entries.
- Fix `excludeVoldIsolation` title string.
- Empty template name: inline error instead of silent discard.

Acceptance: `./gradlew :app:assembleDebug :app:lintDebug` passes; manual check of each flow.

### P1 — Data layer & test harness

- `ConfigRepository` (wraps `ConfigManager`): `StateFlow<ConfigSnapshot>`, intent-level operations (`restrict`, `unrestrict`, `setMode`, `addLists(apps, lists, merge)`, `copySetup(from, to, merge)`, `createList`, `renameList`, `duplicateList`, `deleteList`, `setListMembers`, `setListUsers`, `restore(snapshot)`), each pushing a deep-copied snapshot to an in-memory **undo stack** (bounded, e.g. 20).
- `setListUsers` must handle apps without a `scope` entry (create with `defaultConfig` or `AppConfig()` and correct mode) — fixes audit N2 without schema change.
- `AppsRepository`: `Flow<List<AppRowUi>>` combining `PackageHelper` + config.
- `StatusRepository`: service state incl. config-version mismatch (captured in `ConfigManager.init` before overwrite).
- `EffectiveVisibility`: pure function mirroring `HMAService.shouldHideInt` precedence, for Preview only.
- Add JVM unit tests (`app/src/test`, JUnit) — the repository currently has none:
  - every repository operation produces the expected `JsonConfig` diff;
  - undo restores byte-identical JSON;
  - `EffectiveVisibility` table-driven tests for each precedence rule;
  - **round-trip golden test**: parse sample configs → no-op through repository → serialized JSON unchanged.

Acceptance: `./gradlew :app:testDebugUnitTest` green; no change to `:common` or `:zygote`.

### P2 — Design system & app shell

- Add Compose BOM, Material 3, `material3-adaptive-navigation-suite`, activity/lifecycle/navigation Compose deps to `gradle/libs.versions.toml` (decision #1).
- Theme bridge: `HmaTheme` reading `PrefManager` (dynamic color, theme color, dark mode, pure black, wallpaper alpha) once at activity level.
- Components from DESIGN_SYSTEM §6 with previews.
- New shell destination hosting `NavigationSuiteScaffold` with 4 destinations; legacy destinations remain reachable from it (temporary "More" entry) so the app is shippable at every step.
- Check R8 rules and APK size delta (the zygote zip embeds the APK); record in PR.

### P3 — Apps, App detail, App picker

- Apps list with search bar, chips, summaries, selection mode, review sheet.
- App detail (single page, mode confirm sheet, chips, extra lists, Preview, Advanced: spoofing, overrides link, activity launch protection, zygote permissions, isolation exclusion).
- App picker component replaces `ScopeFragment` for new screens.
- Defaults for new apps (reuses App detail in `APP_CONFIG_MODE_DEFAULT_CONFIG` semantics).
- Risky-package warning preserved (inline banner).
- Bulk wizard entry removed from the shell (still in legacy graph until P9).

### P4 — Lists

- Lists tab (user lists, smart lists, setting overrides sections), list detail (members / used by, duplicate, compare, delete w/ undo), smart list detail (read-only, refresh detection = `reloadPresetsFromScratch`, "Never include…"), setting-override set editor (bottom sheet, key autocomplete via `listAllSettings`).

### P5 — Overview & Activity

- Status banner states, counts, attention cards (uninstalled restricted apps → `clearUninstalledAppConfigs`, updates, migrate-data prompt currently in Home).
- Activity: statistics (from `detailedFilterStats`, row → app detail, reset) and logs (level chips, search, export, clear). Preserve existing `PrefManager` log filter keys.

### P6 — Settings, Backup & restore, About

- Regroup settings per INFORMATION_ARCHITECTURE §4.8 (existing keys unchanged).
- Single Backup & restore screen; restore preview (counts, missing apps) and session Undo; keep `CONFIG_VERSION_NO_SETTINGS` behavior.
- About unchanged in content; hard-coded labels moved to resources.

### P7 — Adaptive layouts

- Rail ≥ 600 dp, list-detail ≥ 840 dp for Apps and Lists; test on foldable and tablet emulators, landscape phone.

### P8 — Regression, accessibility & consistency review

See §4 and §5.

### P9 — Remove legacy

- Delete superseded fragments/adapters/layouts/menus/nav destinations (bulk wizard, template manage/settings, scope, preset screens, home tiles, app settings V2) once parity checklist passes.
- Keep string keys still referenced by other locales only until Crowdin sync removes them.

## 4. Regression testing

| Area | Method |
|---|---|
| Config semantics | Unit tests (P1) + golden JSON round-trip on sample configs: single blacklist app, whitelist app with `excludeSystemApps=false`, extra/opposite lists, presets + ignored packages, settings templates/presets/extraSettings, `defaultConfig`, `disabledHooks` |
| Old → new compatibility | Configure with current release → upgrade → open every new screen and leave without edits → exported JSON byte-identical |
| Backup/restore | Backups from current release (with and without settings) restore identically; `minBackupVerCode` behavior unchanged |
| Service states | Manual matrix: module active, service off, no hooks, crashed, version-name mismatch, config-version mismatch |
| Backend untouched | `git diff --stat master -- common/ zygote/ stub/` is empty; `./gradlew :zygote:assembleDebug` still builds |
| Build/lint | `./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest` in CI (add test step to `pull_request.yml`) |
| Devices | API 29, 31, 34, 36+ emulators; Samsung (data isolation category hidden), tablet, foldable |
| Locales | RTL (ar, fa, iw), long strings (de, ru), CJK |

Parity checklist (must all be reachable in the new UI before P9): every key in `app_settings_v2.xml`, `app_settings_spoofing_v2.xml`, `app_settings_template_config_v2.xml`, `settings.xml`, `settings_data_isolation.xml`, `settings_logging.xml`; every `ConfigManager` public mutator; every `ServiceClient` call used by current screens (launch/force stop, migrate data, reload presets, clear logs/stats, export logs).

## 5. Accessibility & consistency review (P8)

- Run Accessibility Scanner on each screen; zero critical issues.
- TalkBack walkthrough of J1, J2, J3, J6, J7 from USER_JOURNEYS.
- Font scale 200%, display size max, dark/light/pure black/wallpaper themes, dynamic color on/off.
- Consistency audit: one row component, one picker, one confirmation pattern, vocabulary table enforced (grep new strings for "template", "preset", "scope", "hook" outside Advanced/Settings).
- Measure tap counts for J1–J10 against targets in USER_JOURNEYS §2.

## 6. Risks & mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Compose adds APK size; zip embeds APK | Larger downloads | Release builds already minify/shrink with R8; measure in P2; fall back to Views if unacceptable (decision #1) |
| Undo restores whole snapshots; concurrent service-side reload (`reloadConfigFromFile`) could be overwritten | Lost external change | Invalidate undo stack when config is reloaded from service |
| `setListUsers` creating scope entries changes behavior vs today (picker previously hid those apps) | Users may restrict apps unintentionally | Picker labels "will be restricted"; review sheet summarizes |
| `EffectiveVisibility` drifts from backend logic | Misleading preview | Unit tests mirror precedence; label "Preview"; reference `HMAService.shouldHideInt` in code comment; re-verify on backend changes |
| Translation gap after new string keys | English fallback for new UI in other locales | Land strings early (P2) so Crowdin has time; keep copy short |
| Long-running migration branch | Merge conflicts with Crowdin bot commits | Shell-first, screen-by-screen PRs to master; legacy reachable until P9 |
| Maintainer familiarity with Compose | Slower reviews | Decision #1; small PRs; component previews |

## 7. Out of scope

- Any change to `:zygote` hooks, `HMAService` filtering, AIDL, or `JsonConfig` schema.
- New hiding/spoofing/detection-bypass features.
- Profiles (Approach B) — separate proposal after this ships.
