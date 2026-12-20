# Parity checklist: legacy UI → redesign (P17)

This checklist maps every legacy capability to where it lives in the redesigned UI, as required before P18 (legacy removal). It was built by reading the code (the legacy screens, `ConfigManager`, `ServiceClient` and the redesign under `ui/redesign/**` and `data/**`); nothing was inferred from the docs alone. The on-device checks (TalkBack, font scale, themes, service-state matrix, API levels, Samsung, locales) are done separately on the emulator.

Line numbers are for the working tree at the end of P17. They are a starting point for review and may drift by a line or two.

**Status values**

- **OK**: same effect is reachable. A strict superset, such as rename also updating profiles, still counts as OK.
- **DIFFERENT**: user-visible behaviour change. Intended changes are marked *(intended)* with the design reference.
- **MISSING**: no native redesign path.
- **FIXED**: was a gap at the start of P17 and is fixed by this phase (see [Gaps](#gaps)).

The temporary **Classic tools** row (Settings → Classic tools, which navigated to `nav_home`) didn't count as parity; P18 removed it.

## Summary

Counts after the follow-ups to P18 (see [Resolved after P18](#resolved-after-p18)):

| Part | Items | OK | DIFFERENT | MISSING | FIXED in P17 |
|---|---|---|---|---|---|
| A — Preference keys (6 XML files) | 50 | 47 | 1 | 0 | 2 |
| B — `ConfigManager` mutators | 26 | 20 | 6 | 0 | 0 |
| C — `ServiceClient` calls | 22 | 14 | 7 | 0 | 1 |
| D1 — Navigation destinations | 20 | 13 | 6 | 0 | 1 |
| D2 — Menu items | 26 | 20 | 6 | 0 | 0 |
| E — Dialogs and flows | 41 | 25 | 11 | 0 | 5 |
| **Total** | **185** | **139** | **37** | **0** | **9** |

At the end of P17 the totals were 134 OK, 39 DIFFERENT and 3 MISSING. The 3 MISSING items all belonged to the bulk config wizard (D1 `nav_app_settings` bulk, D2 `menu_bulk_config_wizard` → info, E15g); the G3 follow-up gave each a native path. The other changes: A18 (G7), D1 `nav_preset_inner_manage` (G9) and D2 `menu_template_manage` → info (G10) moved from DIFFERENT to OK.

**Open gaps:** G5 (Medium; mostly addressed, see its note). **Fixed in P17:** G1 (Critical), G2 (High), G6 (Low). **Resolved in P18:** G4 (Medium). **Resolved after P18:** G3 (Medium), G7–G10 (Low), G11 (Low).

**Abbreviations** (paths are under `app/src/main/java/`; `oss/` = `org/frknkrc44/hma_oss/`, `icu/` = `icu/nullptr/hidemyapplist/`, `R/` = `oss/ui/redesign/`):

| Abbr | File |
|---|---|
| ASV2 | `oss/ui/fragment/AppSettingsV2Fragment.kt` (legacy app settings) |
| SF | `icu/ui/fragment/SettingsFragment.kt` (legacy settings) |
| HF | `oss/ui/fragment/HomeFragment.kt` (legacy home) |
| BRF | `oss/ui/fragment/BackupRestoreFragment.kt` (legacy backup) |
| TMF / TSF | `icu/ui/fragment/TemplateManageFragment.kt` / `TemplateSettingsFragment.kt` |
| CM | `icu/service/ConfigManager.kt` |
| PM | `icu/service/PrefManager.kt` |
| CR / ACE / CS | `oss/data/ConfigRepository.kt` / `AppConfigEdits.kt` / `ConfigStore.kt` |
| StR | `oss/data/StatusRepository.kt` |
| ADS / ADVM / ADT / ADSrc / ADSh | `R/appdetail/AppDetailScreen.kt` / `AppDetailViewModel.kt` / `AppDetailTarget.kt` / `AppDetailSource.kt` / `AppDetailSheets.kt` |
| SS / SVM / DIP / BRS / BRVM / BT | `R/settings/SettingsScreen.kt` / `SettingsViewModel.kt` / `DataIsolationPage.kt` / `BackupRestoreScreen.kt` / `BackupRestoreViewModel.kt` / `BackupTransformer.kt` |
| LS / LVM / LDS / LDVM / SLS / SLVM | `R/library/LibraryScreen.kt` / `LibraryViewModel.kt` / `ListDetailScreen.kt` / `ListDetailViewModel.kt` / `SmartListDetailScreen.kt` / `SmartListDetailViewModel.kt` |
| OSS / OSVM / OES | `R/overrides/OverrideSetDetailScreen.kt` / `OverrideSetDetailViewModel.kt` / `OverrideEditorSheet.kt` |
| AS / AVM / AL / ASrc | `R/apps/AppsScreen.kt` / `AppsViewModel.kt` / `AppsLogic.kt` / `AppsSource.kt` |
| OVS / OVVM / OVSrc | `R/overview/OverviewScreen.kt` / `OverviewViewModel.kt` / `OverviewSource.kt` |
| ACS / ACVM / ACSrc | `R/activity/ActivityScreen.kt` / `ActivityViewModel.kt` / `ActivitySource.kt` |
| PICK | `R/picker/AppPickerDialog.kt` |

**How saving changed:** legacy app settings edited an in-memory `pack` and saved on pause or back (`ASV2:86-109`). The redesign writes every change immediately through `CR.mutate` → `ManagerConfigStore.write` → `CM.importConfig` (`CS:27`) and shows an Undo snackbar. Redesign Settings writes straight to `ConfigManager` / `PrefManager` (`SVM`), as legacy did.

---

## Part A — Preference keys

Sources: `res/xml/app_settings_v2.xml`, `app_settings_spoofing_v2.xml`, `app_settings_template_config_v2.xml`, `settings.xml`, `settings_data_isolation.xml`, `settings_logging.xml`.

| # | Key | Legacy | Controls | Redesign (screen → control → file:line → fn) | Status | Notes |
|---|---|---|---|---|---|---|
| A1 | `appInfo` | ASV2:229-268 | Launch or force-stop + launch; multi-user chooser | App detail → ⋮ Launch / Force stop & launch `ADS:398-415` → `ADVM.launch` :441 / `launchAs` :453 → `ADSrc.launch` :106 | OK | Fixes a legacy bug: the chooser passed the list index as the user id (`ASV2:256-259`). No users → snackbar. |
| A2 | `enableHide` | xml app_settings_v2:8; ASV2:161/174 | App in `scope`, or `defaultConfig` != null | App detail → Restrict switch `ADS:462` → `ADVM.setEnabled` :271 → `CR.restrict` / `unrestrict`; Defaults switch `ADS:469` → `CR.setDefaultConfig` | DIFFERENT *(intended)* | New configs start from *Defaults for new apps* (`CR` `newAppConfig`), not a blank `AppConfig()` (`ASV2:79`). Turning it off removes immediately, with Undo. The `dependency="enableHide"` is kept: the body is hidden while off. |
| A3 | `spoofing` (sub-page) | ASV2:270 | Navigation | App detail → Advanced → Spoofing sub-header `ADS:840` | OK | Inline. |
| A4 | `templateConfig` (sub-page) | ASV2:284 | Navigation | App detail → Mode `ADS:645`, Lists `ADS:684`, Also hide / Always show `ADS:737` | OK | Inline. |
| A5 | `invertActivityLaunchProtection` | ASV2:307 | `AppConfig.invertActivityLaunchProtection` | Advanced → switch `ADS:902` → `ADVM.setOption` :343 → `CR.editApp` | OK | Summary shows the global state (`ADSrc:78`). |
| A6 | `restrictZygotePermissions` | ASV2:314-333 | `AppConfig.restrictedZygotePermissions` | Advanced → row `ADS:920` → sheet `ADS:260-273` → `ADVM.setZygotePermissions` :388 → `CR.editApp` | OK | Same `GID_PAIRS`; force-stop hint in the snackbar. |
| A7 | `categoryVoldAppDataIsolation` (app) | ASV2:298-305 | Hidden on Samsung | Advanced → `if (!env.samsung)` `ADS:924` | OK | Samsung rule preserved (`ADSrc:76`). |
| A8 | `excludeVoldIsolation` | ASV2:302 | Enabled only with `altVoldAppDataIsolation` | Switch `ADS:930`, `enabled = env.altVoldIsolation` → `CR.editApp` | OK | |
| A9 | `hideInstallationSource` | spoofing:8; ASV2:343 | `AppConfig.hideInstallationSource` | Switch `ADS:845` → `ADVM.setOption` → `CR.editApp` | OK | |
| A10 | `hideSystemInstallationSource` | spoofing:13 | Depends on A9 | Switch `ADS:852`, enabled only with A9 | OK | |
| A11 | `excludeTargetInstallationSource` | spoofing:19 | Depends on A9 | Switch `ADS:858`, enabled only with A9 | OK | |
| A12 | `useWhiteList` | ASV2:410-466 | `AppConfig.useWhitelist` + confirmation | Mode buttons `ADS:658` → `ADVM.requestMode` :310 → confirm sheet → `CR.setMode` (`ACE.applyMode`) | OK | Same confirmation rule. Only incompatible or missing lists are dropped; legacy could only apply same-mode lists, so the result is the same. |
| A13 | `excludeSystemApps` | template:12 | Only in show-only mode | Switch `ADS:677`, shown only `if (body.useWhitelist)` → `CR.editApp` | OK | Hidden instead of disabled. |
| A14 | `applyTemplates` | ASV2:469-501 | `AppConfig.applyTemplates` | Lists → Add `ADS:693` → `ListsSheet` `ADSh:251` → `ADVM.setLists` :360 → `CR.addLists` / `editApp`; remove chip → `CR.removeList` | OK | Incompatible lists are shown disabled (`ADT:357-372`). |
| A15 | `applyPresets` | ASV2:503-531 | `AppConfig.applyPresets` | Same sheet (smart lists) → `CR.setPresets`; chip remove → `ADVM.removeSmartList` :355 | OK | |
| A16 | `applySettingsTemplates` | ASV2:533-561 | `AppConfig.applySettingTemplates` | Advanced → Shared overrides `ADS:882` → `ADVM.setSettingTemplates` :382 → `CR.setSettingTemplates` | OK | |
| A17 | `applySettingsPresets` | ASV2:564-591 | `AppConfig.applySettingsPresets` | Advanced → Built-in overrides `ADS:890` → `CR.setSettingsPresets` | OK | |
| A18 | `extraSettings` | ASV2:594-605 (single, bulk **and default config**) | `AppConfig.extraSettings` | Advanced → Setting overrides (n) `ADS:867-875` → `nav_override_set_detail(packageName / editDefaults / profileName)` → `OSVM.writeItems` :279 → `CR.setExtraSettings` | OK | Updated after P18: app, Defaults and profile targets all open the editor (G7). Bulk setup drafts show the count only, with a note to edit single apps after applying. |
| A19 | `extraAppList` | ASV2:607-620 (picker `hideMyself=false`) | Raw `extraAppList` | Also hide / Always show `ADS:747/755` (mapped by mode, `ACE:28-43`) → `ExtraListPicker` `ADS:767` → `CR.setExtraLists` | FIXED | The manager app couldn't be picked; it can now (`includeManagerApp = true`, `ADS:791-792`). A package in both lists is rejected (`ConflictingExtraLists`); the app itself is excluded. |
| A20 | `extraOppositeAppList` | ASV2:622-635 | Raw `extraOppositeAppList` | Same as A19 | FIXED | Same as A19. |
| A21 | `language` | SF:306-330 | `PM.locale` | Settings → Language `SS:242` → dialog → `SVM.setLanguage` :154 + `SettingsV2Fragment.applyLocale` | OK | |
| A22 | `translation` | SF:332 | Opens `TRANSLATE_URL` | `SS:248` `openUri` | OK | |
| A23 | `followSystemAccent` | SF:340 (only if DynamicColors is available) | `PM.followSystemAccent` | `SS:177-185` (`if (state.dynamicColorAvailable)`) → `SVM.setFollowSystemAccent` :164 | OK | |
| A24 | `themeColor` | SF:349 | `PM.themeColor` | `SS:190-195` (`enabled = !dynamic \|\| !follow`) → `SVM.setThemeColor` :169 | OK | |
| A25 | `darkTheme` | SF:358 | `PM.darkTheme` | `SS:175` → dialog → `SVM.setDarkTheme` :159 + `applyNightMode` | OK | |
| A26 | `systemWallpaper` | SF:367 (disabled with black theme) | `PM.systemWallpaper` | `SS:208-213` (`enabled = !blackDarkTheme`) → `SVM.setSystemWallpaper` :179 | OK | |
| A27 | `systemWallpaperAlpha` | settings:50 (0x11–0xCC); SF:376 | `PM.systemWallpaperAlpha` | `WallpaperAlphaRow` `SS:215-222` (same range) → `SVM.setSystemWallpaperAlpha` :184 | OK | |
| A28 | `blackDarkTheme` | SF:440 (disabled with wallpaper) | `PM.blackDarkTheme` | `SS:198-205` → `SVM.setBlackDarkTheme` :174 | OK | |
| A29 | `hideIcon` | SF:105/159 | `PM.hideIcon` (launcher components) | `SS:228` → `SVM.setHideIcon` :189 | OK | |
| A30 | `launcherIcon` | `AppIconPreference`; SF:400-406 | Launcher alias | `LauncherIconRow` `SS:230-234` (`enabled = !hideIcon`) → `SVM.setLauncherIcon` :195 | OK | |
| A31 | `defaultConfig` | SF:448-459 → ASV2 default mode → `CM.defaultConfig` | `JsonConfig.defaultConfig` | Apps → ⋮ Defaults for new apps `AS:510-514` (also `LDS:344`, `OSS:721`) → App detail (Defaults) → `CR.setDefaultConfig` | OK | Moved out of Settings (IA §4.9). Field limits: A18. |
| A32 | `bypassRiskyPackageWarning` | SF:106/160 | `PM.bypassRiskyPackageWarning` | `SS:354` → `SVM.setBypassRiskyPackageWarning` :208 | OK | |
| A33 | `disableActivityLaunchProtection` | SF:110/161 → CM:94 | Global flag | `SS:258` → `SVM.setDisableActivityLaunchProtection` :248 | OK | Writable after a hook crash since G1. |
| A34 | `disableHooks` | SF:464-485 | `JsonConfig.disabledHooks` | `SS:283` → dialog `SS:476` → `SVM.setDisabledHooks` :269 (reboot message) | OK | Writable after a hook crash since G1 (the recovery path). |
| A35 | `dataIsolation` (sub-page) | SF:272-297 (SDK ≥ R) | Navigation | `SS:261-267` (`enabled = supported`) → `DataIsolationPage` | OK | Refreshes on resume. |
| A36 | `logging` (sub-page) | SF:383 | Navigation | Inline Logging section `SS:287-305` | OK | |
| A37 | `clearUninstalledPackageConfigs` | SF:408-437 → CM:269 | Prune uninstalled | `SS:335` → confirm → `SVM.clearUninstalledAppConfigs` :301 → CM:269 | OK | Reports failure; legacy was silent. |
| A38 | `resetDefault` | SF:487-499 (only if `serviceVersion != 0`) | `CM.resetConfig` | `SS:342` → confirm → `SVM.resetToDefaults` :317 | OK | Same service check. |
| A39 | `forceCleanEnv` | SF:502-514 | `rm -rf /data/misc/hide_my_applist*` via root | `SS:348` → confirm → `SVM.forceCleanEnvironment` :330 | OK | Off the main thread. |
| A40 | `enableInternet` | SF:112/157 | `PM.setEnableInternet` | `SS:363` → `SVM.setEnableInternet` :213 | OK | |
| A41 | `disableUpdate` | settings:137 (depends on A40) | `PM.disableUpdate` | `SS:369`, `enabled = enableInternet` → `SVM.setDisableUpdate` :218 | OK | |
| A42 | `categoryOverwrite` | data_isolation:4 | Header | `DIP:36` | OK | |
| A43 | `appDataIsolation` | SF:204-218 | `CM.altAppDataIsolation` | `DIP:37-45` (`enabled = !appDataIsolationDefault`) → `SVM.setAppDataIsolation` :252 | OK | |
| A44 | `voldAppDataIsolation` | SF:220-255 (timed warning) | `CM.altVoldAppDataIsolation` | `DIP:46-55` → `TimedWarningDialog` `DIP:81-90` → `SVM.setVoldAppDataIsolation` :257 | OK | |
| A45 | `info` | data_isolation:17 | Static text | `DIP:56-59` | OK | |
| A46 | `categoryVoldAppDataIsolation` | SF:257-259 (hidden on Samsung) | Visibility | `if (state.showVoldCategory)` `DIP:61` (`SVM:136`) | OK | |
| A47 | `skipSystemAppDataIsolation` | data_isolation:28 | `CM.skipSystemAppDataIsolation` | `DIP:63-68` (`enabled = voldAppDataIsolation`) → `SVM.setSkipSystemAppDataIsolation` :261 | OK | |
| A48 | `forceMountData` | SF:111/156 | `CM.forceMountData` | `DIP:72-78` → `SVM.setForceMountData` :265 | OK | |
| A49 | `loggingLevel` | SF:124-130/175-179 | `detailLog` + `errorOnlyLog` + save | `SS:295` → dialog → `SVM.setLoggingLevel` :274 (same three calls) | OK | |
| A50 | `maxLogSize` | SF:123/174 | `JsonConfig.maxLogSize` | `SS:304` → dialog → `SVM.setMaxLogSize` :281 | OK | |

## Part B — `ConfigManager` public mutators (`icu/service/ConfigManager.kt`)

| # | Mutator | Legacy callers | Redesign path | Status | Notes |
|---|---|---|---|---|---|
| B1 | `init()` CM:51 | `MyApp.kt:31`, `ServiceClient.reloadConfigFromFile`, HF:369 | Settings → Reload config `SS:320-328` → `SVM.reloadConfigFromFile` :340 → `CR.reloadFromService` → `ServiceClient.reloadConfigFromFile`; status polling `StR.refresh` | OK | |
| B2 | `saveConfig()` CM:64 | SF:178 | `SVM.setLoggingLevel`; every repository write (`CM.importConfig`, `CS:27`) | OK | |
| B3 | `detailLog` CM:68 | SF:154/176 | A49 | OK | |
| B4 | `errorOnlyLog` CM:74 | SF:155/177 | A49 | OK | |
| B5 | `maxLogSize` CM:80 | SF:174 | A50 | OK | |
| B6 | `forceMountData` CM:87 | SF:156 | A48 | OK | |
| B7 | `disableActivityLaunchProtection` CM:94 | SF:161 | A33 | OK | |
| B8 | `altAppDataIsolation` CM:101 | SF:162 | A43 | OK | |
| B9 | `altVoldAppDataIsolation` CM:108 | SF:163 | A44 | OK | |
| B10 | `skipSystemAppDataIsolation` CM:115 | SF:164 | A47 | OK | |
| B11 | `defaultConfig` CM:122 | ASV2:103 | A31 → `CR.setDefaultConfig`; also `ADT`, `ProfileDetailViewModel` (link defaults to a profile) | DIFFERENT | Its `extraSettings` are editable again (A18, G7 resolved after P18). Defaults can now link a profile *(intended, IA §4.9)*. |
| B12 | `disabledHooks` CM:129 | SF:193 | A34 | OK | |
| B13 | `ignoredPackagesForPresets` CM:136 | `PresetManageFragment.kt:76` | Library → Never include `LS:152-158` → picker `LS:192-200` → `LVM.setNeverInclude` :125 → `CR.setIgnoredPackagesForPresets`; per-member toggle `SLS:125` → `SLVM.setIncluded` :110 | OK | Undo added. |
| B14 | `importConfig(json)` CM:143 | BRF:309/311 | Restore `BRVM:190-217` (`CM.importConfig`), Undo `BRVM:221-224`; every repository write | OK | See E11. |
| B15 | `deleteTemplate` CM:167 | TMF:83 | List detail → Delete `LDS:128-132` → `LDVM.delete` :216 → `CR.deleteList` | OK | Also cleans references in profiles and defaults. |
| B16 | `renameTemplate` CM:175 | TMF:86 | List detail → rename `LDS:266` → `LDVM.rename` :147 → `CR.renameList` | OK | Duplicate names are rejected (legacy overwrote after a warning). |
| B17 | `updateTemplate` CM:188 | TMF:79/87 | New list `LS:188` → `LVM.createList` :107 → `CR.createList`; members `LDS:354-364` → `LDVM.setMembers` :162 → `CR.setListMembers` | DIFFERENT *(intended)* | Empty lists are rejected (P3: "no empty list ever persisted"); zero members offers Delete. The manager app is pickable again since G6. |
| B18 | `updateTemplateAppliedApps` CM:194 | TMF:80/88 (only restricted same-mode apps) | List detail → Used by `LDS:389-394` → `LDVM.setUsers` :177 → `CR.setListUsers` | DIFFERENT *(intended)* | Unrestricted apps can be picked and are restricted from the defaults ("will be restricted" hint). Other-mode apps are disabled with a reason. |
| B19 | `deleteSettingTemplate` CM:217 | TMF:116 | Override set → Delete `OSS:136` → `OSVM.delete` :379 → `CR.deleteSettingsTemplate` | OK | |
| B20 | `renameSettingTemplate` CM:225 | TMF:119 | `OSS:357` → `OSVM.rename` :326 → `CR.renameSettingsTemplate` | OK | |
| B21 | `updateSettingTemplate` CM:238 | TMF:109/120 | New set `OSS:281` → `OSVM.create` :308; edit/remove item `OSS:186/193` → `OSVM.writeItems` :279 → `CR.setSettingsTemplateItems` | DIFFERENT *(intended)* | Each item saves immediately with Undo; empty sets rejected. |
| B22 | `updateSettingTemplateAppliedApps` CM:244 | TMF:113/124 (hide-mode restricted apps only) | Users picker `OSS:419-424` → `OSVM.setUsers` :342 → `CR.setSettingsTemplateUsers` | DIFFERENT *(intended)* | Any app can be picked; unrestricted ones get restricted. |
| B23 | `setAppConfig` CM:263 | ASV2:89; `BulkConfigWizardFragment.kt:149` | Single app: every field in A2–A20. Bulk: Apps selection → Restrict / Remove / Add lists / Apply profile / Copy setup `AS:253-328` → `AVM:218-256` | DIFFERENT | Updated after P18: Apps selection ⋮ *Set up together…* edits one draft in App detail and writes it to N apps with `CR.applySetup` (MERGE by default, REPLACE on choice, one Undo). See G3. |
| B24 | `clearUninstalledAppConfigs` CM:269 | SF:422; BRF:347 | A37; backup and restore trimming use `BT.trimUninstalled` :180 | OK | Also trims profile extra lists. |
| B25 | `getRawConfig(deepCopy=false)` CM:315 | BRF:281 (live reference for merging) | Not needed; the redesign works on deep copies (`CS:24`, `BRVM:128/204`) | OK | |
| B26 | `resetConfig` CM:321 | SF:493 | A38 | OK | |

## Part C — `ServiceClient` calls made by legacy screens

| # | Call | Legacy call sites | Redesign | Status | Notes |
|---|---|---|---|---|---|
| C1 | `serviceVersion` | HF:290,300; `icu/ui/fragment/LogsFragment.kt:63`; SF:488 | `StR:100` (`ServiceClientProbe`), polled by `StR.refresh` (100 × 100 ms); `ACSrc:78`; `SVM:318`; `R/library/SmartListSource.kt:48`; `ADSrc:93`; `OVSrc:114` | OK | |
| C2 | `managerWorkMode` | HF:291,305; `LogsFragment.kt:52` | `StR:101` → `resolve()`; log export header `ACSrc:87` | OK | Same precedence, plus the config-version check. |
| C3 | `serviceVersionName` | HF:320,362,364; `LogsFragment.kt:51` | `StR:102` → `VersionNameMismatch` / `Active`; `ACSrc:87` | OK | |
| C4 | `filterCount` | HF:379 | `StR:103` → Overview counts `OVS:275-284` | OK | |
| C5 | `config` get/set (via `CM.init` / `saveConfig`) | Every legacy write | `CS:24-27`; `CR.mutate`; direct setters in `SVM:248-283`, `BRVM:212/224`; load `StR` | FIXED | Every redesign edit used to fail while any list or override set was empty (G2). Writes are still refused while read-only (intended). |
| C6 | `reloadConfigFromFile` | HF:368-372 (hidden long-press) | Settings → Maintenance → Reload config `SS:319-329` → `SVM.reloadConfigFromFile` → `CR.reloadFromService` | DIFFERENT *(intended)* | Now a visible row (P14); clears the undo stack and re-polls status. |
| C7 | `logs` | `LogsFragment.kt:71` | Activity → Logs `ACSrc:79` → `ACVM.loadLogs` :266-281 | OK | |
| C8 | `logFileLocation` | `LogsFragment.kt:73` | `ACSrc:81` | OK | |
| C9 | `clearLogs` | `LogsFragment.kt:116` | Activity ⋮ Clear `ACS:300` → confirm `ACS:229-242` → `ACVM.clearLogs` :169 → `ACSrc:80` | DIFFERENT *(intended)* | Adds a confirmation (P13). |
| C10 | `detailedFilterStats` | `oss/ui/fragment/StatsFragment.kt:51` | `ACSrc:83`; `OVSrc:109`; `ADSrc:98` | OK | |
| C11 | `clearFilterStats` | `StatsFragment.kt:81` | Activity ⋮ Reset `ACS:296` → confirm `ACS:215-228` → `ACVM.resetStats` :158 → `ACSrc:84` | DIFFERENT *(intended)* | Adds a confirmation (P13). |
| C12 | `loadedHooks` | SF:465 | `SVM.reload` :105-112 → `SettingsLogic.hookEntries` | OK | |
| C13 | `forceStop(pkg, userId)` | ASV2:215 | A1 → `ADSrc.launch` :106-107 | DIFFERENT | Fixes the legacy user-id bug: the index was passed as the user id. |
| C14 | `startMainActivityAsUser` | ASV2:218 | `ADSrc:109` | DIFFERENT | Same user-id fix as C13. |
| C15 | `log(...)` | ASV2:221 | `ADSrc:112` | OK | |
| C16 | `listAllSettings` | `oss/ui/fragment/EditSettingFragment.kt:129` | Override editor name suggestions `R/overrides/OverrideSource.kt:32` ← `OSVM.settingNames` :261 | OK | |
| C17 | `getPackagesForPreset` | `oss/ui/adapter/AppPresetAdapter.kt:19` | `SmartListSource.kt:49`; `ADSrc:94` | OK | |
| C18 | `reloadPresetsFromScratch` | `oss/ui/fragment/PresetManageFragment.kt:49` | Library ⋮ Refresh `LS:145-151` → `LVM.refreshDetection` :86; `SLS:63-72` → `SLVM.refreshDetection` :94 | DIFFERENT *(intended)* | Only while the service is up; shows a "done" snackbar. |
| C19 | `getPackageInfo` (conflicting modules) | `FixIssueFragment.kt:34`; `FixIssueAdapter.kt:39` | `OVSrc.installedConflictingModules` :113-119 | OK | |
| C20 | `migrateData` | `FixIssueAdapter.kt:81` | Overview conflict card → `OVVM.migrate` :199-209 → `OVSrc:129` | DIFFERENT | See E2. |
| C21 | `forceStop(APPLICATION_ID)` | `MainActivity.kt:193` | Same activity hosts both UIs | OK | |
| C22 | `userProfiles` / `getPackageNames` / `getPackageInfo` (via `PackageHelper`) | `icu/ui/fragment/AppSelectFragment.kt:134-136` | `oss/data/AppsRepository.kt:61` → `PackageHelper.invalidateCache` | OK | Shared helper. |

`handlePackageEvent` is excluded because it is never called (commented out in `icu/receiver/AppChangeReceiver.kt:35`).

## Part D — Navigation and menus

### D1 — Legacy destinations (`res/navigation/home_nav_graph.xml`; the graph has no `<action>` elements)

| Destination | Legacy | Replacement | Status | Notes |
|---|---|---|---|---|
| `nav_home` | xml:140-143 | `nav_overview` (`OVS`) | DIFFERENT *(intended)* | Removed in P18 with the Classic tools row. |
| `nav_fix_issue` | xml:145-148 | `nav_fix_issue` → `R/overview/FixIssueFragment` (Compose); Overview conflict cards `OVS:447-453` | OK | Ported in P18 (G4): same list, dialogs and actions. Reached from `OVS:143` (status action "Fix issues") and `R/shell/HmaScreen.kt:225` (banner action). |
| `nav_logs` | xml:150-153 | `nav_activity` (Logs / Statistics) | OK | |
| `nav_settings` | xml:155-158 | `nav_settings_v2` (top-bar action) | FIXED | Service options were blocked after a hook crash (G1). |
| `nav_about` | xml:160-163 | Settings → About `SS:373-379` → `AboutPage` | OK | |
| `nav_template_manage` | xml:165-168 | `nav_library` (lists `LS:225`, override sets `LibraryOverridesSection.kt:31-63`, New list FAB `LS:295-315`) | OK | |
| `nav_template_settings` | xml:175-189 | `nav_list_detail` | DIFFERENT *(intended)* | See B16–B18; adds duplicate and compare. |
| `nav_presets` | xml:170-173 | `nav_library` (smart lists `LS:256`, built-in sets, Never include `LS:152-158`) | OK | |
| `nav_preset_inner_manage` | xml:224-236 | `nav_smart_list_detail` | OK | Updated after P18: search, sort, System chip and a *Not installed* section (G9). Adds per-app include toggles. |
| `nav_settings_preset_inner_manage` | xml:258-270 | `nav_override_set_detail(builtIn = true)` | OK | Read-only, as before. |
| `nav_setting_template_conf` | xml:207-217 | `nav_override_set_detail` | DIFFERENT *(intended)* | See B21/B22. |
| `nav_settings_template_inner_manage` | xml:272-280 | Items in `OSS`; per-app overrides via `nav_override_set_detail(packageName)` from `ADS:148-150` | OK | |
| `nav_settings_templates_edit_setting` | xml:238-256 | Editor sheet `OES` | OK | |
| `nav_app_manage` | xml:219-222 | `nav_apps` | OK | The manager app was listed although restricting it has no effect; it is now hidden unless already restricted (G6). |
| `nav_app_settings` (single app) | xml:282-314 | `nav_app_detail(packageName)` | OK | Field by field: Part A. |
| `nav_app_settings` (defaults) | SF:448-460 | Apps ⋮ Defaults → `nav_app_detail(editDefaults = true)` | OK | |
| `nav_app_settings` (bulk) | `BulkConfigWizardFragment.kt:59-73` | Apps selection ⋮ *Set up together…* → `nav_app_detail(bulkPackages)` | DIFFERENT *(intended)* | Updated after P18 (G3): draft kept until *Apply to N apps*, then risky-package confirmation, MERGE / REPLACE review and Undo. Was MISSING. |
| `nav_bulk_config_wizard` | xml:191-205 | Apps selection mode `AS:435-494` (incl. *Set up together…*) | DIFFERENT *(intended)* | Full equivalent since the G3 follow-up; adds review and Undo. |
| `nav_scope` | xml:316-344 | `PICK` (search, system chip, sort) | OK | The manager app could never be picked; fixed for member and extra-list pickers (G6). Restricting pickers still exclude it, as legacy did. |
| `nav_backup_restore` | xml:346-354 | `nav_backup_restore_v2` | DIFFERENT *(intended)* | E11. |

### D2 — Menu items (`res/menu/*.xml`)

| Menu → item | Legacy handler | Redesign | Status | Notes |
|---|---|---|---|---|
| menu_app_list → menu_search | `AppSelectFragment.kt:101-111` | Apps search `AS:409,563-588` → `AVM.setQueryText`; picker search | OK | |
| menu_app_list → menu_show_system | `AppSelectFragment.kt:58-61` | *App type* chips (User apps · System apps) in Apps and the picker (`R/picker/AppTypeFilter.kt`) → `PM.appFilter_showSystem` + `appFilter_showUser`; smart list System chip | OK | Same preference for system apps; user apps can now be turned off too (after P18). |
| menu_app_list → menu_sort_by_label | :62-65 | Apps ⋮ sort `AS:532-543` → `AL.order`; picker `PICK:364-372` | OK | |
| menu_app_list → menu_sort_by_package_name | :66-69 | same | OK | |
| menu_app_list → menu_sort_by_install_time | :70-73 | same | OK | Unknown times sort last. |
| menu_app_list → menu_sort_by_update_time | :74-77 | same | OK | |
| menu_app_list → menu_reverse_order | :78-81 | `AS:544-549`; picker `PICK:378` | OK | |
| menu_backup_restore → menu_save | BRF:360-367 | Back up `BRS:166` → `BRVM.export`; restore confirm → `BRVM.restore` | DIFFERENT *(intended)* | E11. |
| menu_bulk_config_wizard → menu_info | `BulkConfigWizardFragment.kt:162-169` | Apps ⋮ *How bulk setup works* → `WikiUtils.bulkConfigWizardURL` | OK | Updated after P18 (G3). Was MISSING. |
| menu_delete → menu_delete (list) | TSF:86-89 → :55-63 (always confirms) | List ⋮ Delete `LDS:128-132` (confirms only if used) → `CR.deleteList` | DIFFERENT *(intended)* | Unused list: Undo instead of a confirmation. |
| menu_delete → menu_delete (override set) | `SettingsTemplateConfFragment.kt:90-93` | `OSS:136` → `OSVM.delete` | DIFFERENT *(intended)* | Same as above. |
| menu_home → menu_info | HF:463-470 | Overview help → Open wiki `OVS:188-194` | OK | |
| menu_logs → menu_refresh | `LogsFragment.kt:110` | Activity refresh `ACS:159-171` | OK | |
| menu_logs → menu_save | `LogsFragment.kt:111-114` | ⋮ Export `ACS:299` → `ACVM.exportLogs` :188 | OK | Reports write failures (legacy always said "saved"). |
| menu_logs → menu_delete | `LogsFragment.kt:115-118` | ⋮ Clear (C9) | DIFFERENT *(intended)* | Adds a confirmation. |
| menu_logs → filter Debug | `LogsFragment.kt:119-138` | Level chips `ACS:639-650` → `PM.logFilter_level` | OK | |
| menu_logs → filter Info | same | same | OK | |
| menu_logs → filter Warn | same | same | OK | |
| menu_logs → filter Error | same | same | OK | |
| menu_logs → menu_reverse_order | `LogsFragment.kt:139-143` | Oldest first chip `ACS:654-657` → `PM.logFilter_reverseOrder` | OK | |
| menu_preset_manage → menu_refresh | `PresetManageFragment.kt:39-53` | C18 | DIFFERENT *(intended)* | |
| menu_settings_template → menu_add | `SettingsTemplateInnerFragment.kt:59-95` | Add `OES:323-375` (custom, random ANDROID_ID, default keyboard) | OK | |
| menu_stats → menu_info | `StatsFragment.kt:85-89` | ⋮ Help `ACS:295` → `WikiUtils.filterCategoriesURL` | OK | |
| menu_stats → menu_refresh | `StatsFragment.kt:79` | Refresh `ACS:162` | OK | |
| menu_stats → menu_delete | `StatsFragment.kt:80-84` | ⋮ Reset (C11) | DIFFERENT *(intended)* | |
| menu_template_manage → menu_info | TMF:34-45 | Library and list detail ? → *Lists, smart lists and profiles* dialog (`LibraryHelp.kt`); inline explanations kept | OK | Updated after P18 (G10). |

The `menu_main_nav` items belong to the redesign only and aren't counted.

## Part E — Legacy dialogs and flows

| # | Flow | Legacy | Redesign | Status | Notes |
|---|---|---|---|---|---|
| E1 | Risky package warning (GMS, GSF, Play Store) | `icu/ui/adapter/AppManageAdapter.kt:17-30` blocks opening; bypass SF:106 | Apps row → sheet `AS:158-164,219-231` (`AL.needsRiskyWarning`); non-blocking banner `ADS:435-445`; bypass `SS:351-355` | DIFFERENT | Same rule on the Apps path, which keeps the blocking sheet. The other restrict paths go through the shared risky confirmation (`R/shell/RiskyPackages.kt`, `RiskyConfirmSheet`): list, override-set and profile *Used by*, Apps selection *Restrict*, *Add lists*, *Apply profile*, *Copy setup from…*, App detail *Copy setup to…* and *Set up together…*. Opening App detail from Overview or Activity still shows only the non-blocking banner. See G5. |
| E2 | Migrate data from HMA / HMAL | HF:340-347 → `FixIssueFragment` → `FixIssueAdapter.kt:105-152` | Overview conflict card `OVS:447-453` → `MigrateConfirmDialog` → `OVVM.migrate` :199 → `OVSrc.migrateData` :129; uninstall intent | DIFFERENT | Same dialog and buttons. Shown whenever the service is up and a conflicting module is installed, not only in no-hooks mode. Runs off the main thread. |
| E3 | Internet consent | HF:408-428 (not cancelable) | `InternetConsentDialog` `OVS:209,528` → `OVVM.answerInternetConsent` :139 | OK | |
| E4 | Update dialog / check | HF:430-460 | `UpdateDialog` `OVS:210-218,541-550` → `OVVM.loadUpdate` / `maybeShowUpdateDialog` → `fetchLatestUpdate` | OK | Same gates; adds a card to reopen it. |
| E5 | Force stop & launch, multi-user chooser | ASV2:212-267 | A1; `UserChooserDialog` `ADSh:453-475` | DIFFERENT | User-id bug fixed (C13). Users sorted; no users → snackbar. |
| E6 | Restrict zygote permissions | ASV2:314-334 | A6 | OK | |
| E7 | Refresh presets | `PresetManageFragment.kt:39-53` | C18 | DIFFERENT *(intended)* | |
| E8 | Ignored apps for presets | `PresetManageFragment.kt:74-84` → scope picker | B13 | OK | Manager excluded in both. |
| E9a | Log export | `LogsFragment.kt:38-60` | D2 menu_logs → menu_save | OK | |
| E9b | Log clear | `LogsFragment.kt:115-118` | C9 | DIFFERENT *(intended)* | |
| E10 | Stats reset | `StatsFragment.kt:80-84` | C11 | DIFFERENT *(intended)* | |
| E11 | Backup / restore options | BRF:57-384; home entry HF:250-270 | Settings → Backup & restore `SS:314` → `BRS:86-282` / `BRVM` / `BT` | DIFFERENT *(intended)* | `BackupMatrixTest` checks that every overwrite / settings / trim / selection combination gives byte-identical results to a port of the legacy algorithm. The only exception is the documented B5-adjacent fix: legacy ignored "don't overwrite settings templates" when apps and templates were both overwritten. Adds a Profiles category, a preview, Undo and read-only gating. Since the G8 follow-up, backups older than `minBackupVerCode` are refused with a dialog and newer ones restore with a warning (`BT.compatibility`). |
| E12a | Reset config | SF:487-500 | A38 | FIXED | Was blocked after a hook crash (G1). Still blocked in no-hooks mode, where the service ignores writes, and on config-version mismatch. |
| E12b | Clear uninstalled app configs | SF:408-438 | A37 | FIXED | It could leave an empty list behind, which then blocked every edit (G2). |
| E12c | Force clean environment | SF:502-514 | A39 | OK | |
| E13a | Language | SF:306-330 | A21 | OK | |
| E13b | Theme (dark, accent, colour, pure black, wallpaper, alpha) | SF:340-382,440-446 | A23–A28 | OK | |
| E13c | Hide icon / launcher icon | SF:159,400-406; `AppIconPreference.kt:102-120` | A29, A30 | OK | |
| E14 | Reload config from file | HF:368-372 | C6 | DIFFERENT *(intended)* | |
| E15a | How to use | HF:188-203 | Overview help `OVS:181-187,233-243` | OK | |
| E15b | Wiki | HF:463-470 | `OVS:188-194`; status "How to activate" `OVS:142`; banner `HmaScreen.kt:226` | OK | |
| E15c | GitHub / Telegram | `AboutFragment.kt:77-78` | `R/settings/AboutPage.kt:68-69,200-205` | OK | |
| E15d | Sponsor / contributors | `AboutFragment.kt:126,164-190` | `AboutPage.kt:71-76,235-247` | OK | |
| E15e | Translate | SF:332-338 | A22 | OK | |
| E15f | Filter categories help | `StatsFragment.kt:85-89` | `ACS:177,295` | OK | |
| E15g | Bulk wizard help | `BulkConfigWizardFragment.kt:164-168` | Apps ⋮ *How bulk setup works* (`WikiUtils.bulkConfigWizardURL`) | OK | Updated after P18 (G3). Was MISSING. |
| E16 | Fix issue screen | `FixIssueFragment` + `FixIssueAdapter` | `R/overview/FixIssueScreen.kt` / `FixIssueViewModel.kt` (`nav_fix_issue`); Overview conflict cards (E2) | OK | Ported in P18 (G4). Adds an intro, an empty state and a reload when the screen starts again. |
| E17a | Bulk config wizard | `BulkConfigWizardFragment.kt:49-155` | Apps selection mode `AS:435-494` → `AVM:219-258`; *Set up together…* → App detail bulk target → `CR.applySetup` | DIFFERENT *(intended)* | G3 resolved after P18: merge by default, review, Undo. |
| E17b | List rename / duplicate | TMF:85-88 | `LDS:266,198` → `CR.renameList` / `duplicateList`; override sets `OSS:357,218` | OK | Adds duplicate and compare. |
| E17c | Empty lists / override sets | Allowed (TMF:77-80) | `CR.validate` | FIXED | Pre-existing empty entries no longer block other edits (G2). Creating new empty ones is still refused *(intended)*. |
| E17d | Applying a list to apps | TSF:107-118 (restricted same-mode apps) | B18 | DIFFERENT *(intended)* | |
| E17e | Manager app in pickers / Apps list | App list hid it; member and extra pickers allowed it (`hideMyself=false`) | Apps list hides it unless restricted (`ASrc:30-33`, `AL.withoutManagerApp` :81); member and extra pickers include it (`includeManagerApp = true` in `NewListForm.kt:140`, `LDS:362-363`, `ADS:791-792`) | FIXED (G6) | Restricting pickers (Used by, Copy to, profile users) still exclude it, like legacy (`filterOnlyEnabled`). |
| E17f | Uninstalled restricted apps | Settings → Clear only | Overview card `OVS:461-470` → `OVVM.cleanUpUninstalled` (undoable) + A37 | OK | |
| E17g | Data isolation detection | SF:199-261,271-300,517-520 | `SVM:128-137`; `DIP` | OK | |
| E17h | Search / system toggle | D2 | D2 | OK | |
| E17i | Force-stop hint | Toast ASV2:204-208 | Text `ADS:861` + snackbar `ADVM:348,394` | OK | |
| E17j | Settings writes after a hook crash | Settings stayed writable (HF:398-400) | Was blocked; `ServiceStatus.acceptsServiceOptions` (`StR`) now keeps Settings and Data isolation writable after a crash (`SS:126-129`, `SVM:227-228`; `StR:31-36,49-55`) | FIXED (G1) | |
| E17k | Defaults for new apps | SF:448-460 | A31 | OK | |
| E17l | Countdown easter egg | HF:74-101 | Status card long-press `OVS:162,331` | OK | |
| E17m | Mode-switch confirmation | ASV2:440-467 | `ModeConfirmSheet` `ADS:353` ← `CR.previewSetMode` | OK | |
| E17n | Multi-user launch index bug | ASV2:256-259 | C13 | DIFFERENT | Bug fix. |

---

## Gaps

Severity is about user impact once the legacy UI is removed in P18.

### Fixed in P17

**G1 — Critical — After a hook crash, the redesign blocked every Settings write, including "Disable hooks".**

- **Cause:** `ServiceStatus.HooksFailed(crashed = true).isReadOnly == true`, and `SettingsViewModel.writeConfig` refused while read-only.
- **Legacy:** Settings stayed reachable and writable (`HF:398-400` shows Settings when `isWorking`). The service accepts writes after a crash; `HMAService.ensureManagerWorkModeOK` refuses only `MANAGER_WORK_MODE_NO_HOOKS`.
- **Impact:** with the legacy UI gone, there was no way to disable a crashing hook from the app.
- **Fix:**
  - Added `ServiceStatus.acceptsServiceOptions`, true for `HooksFailed(crashed = true)`.
  - `SettingsViewModel` checks it instead of `isReadOnly`.
  - `SettingsRoute` provides `LocalReadOnly = !acceptsServiceOptions` to the Settings and Data isolation pages and hides the "can't be saved" banner there.
  - App, list and backup edits stay read-only after a crash, as the legacy home hid them (`isHooks`).
- **Tests:** `regression/ParityFixesTest`.

**G2 — High — One empty list or override set made every redesign edit fail with `EmptyMembers`.**

- **Cause:** `ConfigRepository.validate` checked the whole config, not only what the edit changed.
- **How empty entries appear:** the legacy screens (still reachable), *Clear uninstalled* (`CM.clearUninstalledAppConfigs` can empty a list), or a restore with trimming. The in-app `ConfigManager` copy keeps them until the next reload, even though the service drops them.
- **Fix:** `validate` now tolerates entries that were already empty before the edit. Edits still can't create or leave a new empty list or set.
- **Tests:** `regression/UndoRoundTripTest` (remnants cases) and `UpgradeIdentityTest` (`LEGACY_REMNANTS` fixture).

**G6 — Low — The manager app was handled the opposite way to legacy.**

- **Before:** it appeared in the Apps tab, where restricting it has no effect because `HMAService.shouldHide` returns false for the manager as caller. It could not be picked as a list member or in Also hide / Always show, which legacy allowed with `hideMyself = false`. Hiding HMA itself was possible only through the *Xposed modules* smart list.
- **Fix:**
  - The Apps tab hides the manager unless it is already restricted (`AppsLogic.withoutManagerApp`).
  - The member and extra-list pickers set `includeManagerApp = true`.
- **Tests:** `ParityFixesTest`.

### Open

**G5 — Medium — The risky-package warning only guarded the Apps-list tap.**

- At the end of P17, GMS, GSF and Play Store got no blocking warning when they were restricted through:
  - list or override-set *Used by*
  - *Apply profile*
  - *Add lists* on unrestricted apps
  - *Copy setup*
  - opening App detail from Overview or Activity (the detail shows a non-blocking banner)
- The legacy bulk wizard had no warning either, so this is not a regression of an existing guard. It does widen the number of unguarded paths.
- **Progress after P18:** restricting pickers now add a risky hint (`R/picker/RiskyPickerHint.kt`, `withRiskyHint()`), and a shared confirmation (`R/shell/RiskyPackages.kt`, `RiskyConfirmSheet`) lets the user exclude risky apps before the write. It guards list, override-set and profile *Used by*, the Apps selection actions (*Restrict*, *Add lists*, *Apply profile*, *Copy setup from…*), App detail *Copy setup to…* and *Set up together…*. Both respect `bypassRiskyPackageWarning`. Opening App detail from Overview or Activity still shows only the non-blocking banner. Verify every path on the emulator before closing.

### Resolved in P18

**G4 — Resolved in P18 — "Fix issues" navigated to the legacy `nav_fix_issue`.**

- Call sites: `OverviewScreen.kt:143` (status action) and `HmaScreen.kt:225` (read-only banner action).
- **Fix:** `nav_fix_issue` now opens the Compose port `ui/redesign/overview/FixIssueFragment` (`FixIssueScreen`, `FixIssueViewModel`), so both call sites keep working. It lists the installed conflicting modules and offers the legacy migrate / uninstall-only dialog.
- **Tests:** `ui/redesign/overview/FixIssueViewModelTest`.

### Resolved after P18

| Gap | Was | Resolution |
|---|---|---|
| **G3** (Medium) | The bulk config wizard had no native replacement; `WikiUtils.bulkConfigWizardURL` was unused. | Apps selection ⋮ *Set up together…* opens App detail with a bulk target ("Set up N apps", `nav_app_detail(bulkPackages)`). The draft is kept in the ViewModel (`SavedStateHandle`) and nothing is written until *Apply to N apps* → risky-package confirmation → `BulkApplyReviewSheet` (*Add to their setup* by default, or *Replace their setup*) → `ConfigRepository.applySetup(setup, to, mode)` (counts from `previewApplySetup`) → fragment result `bulk_setup` (`BulkSetupResult`) → Undo snackbar in Apps. Leaving with changes asks *Discard these changes?*. Apps ⋮ *How bulk setup works* opens `WikiUtils.bulkConfigWizardURL`. |
| **G7** (Low) | Per-app setting overrides of *Defaults for new apps* and of profiles could only be counted. | `nav_override_set_detail` gained `editDefaults` and `profileName` arguments; the per-app override editor supports app, defaults and profile owners. The App detail *Setting overrides* row opens it for app, defaults and profile targets. Bulk drafts show the count with a note to edit single apps after applying. |
| **G8** (Low) | `minBackupVerCode` was enforced by neither UI. | `BackupTransformer.compatibility()` returns `Compatible`, `Newer` or `TooOld`. Backups older than `MIN_BACKUP_VERSION` (65) are refused with a dialog; the no-settings sentinel (`CONFIG_VERSION_NO_SETTINGS = -100`) is exempt. Newer backups restore with a warning that unknown options are dropped. Pinned by `BackupMatrixTest` and `BackupTransformerTest`. |
| **G9** (Low) | The smart list detail had no search, sort or system filter. | Search field, the shared sort (`ui/compose/util/AppListSorting.kt`, same preference as the other app lists), a *System* chip (`appFilter_showSystem`) and a *Not installed (n)* section. |
| **G10** (Low) | The list-type help dialog was replaced by inline text only. | A help (?) action on Library and on list detail opens *Lists, smart lists and profiles* (`R/library/LibraryHelp.kt`), covering hide lists, allow lists, smart lists and profiles. |
| **G11** (Low) | After a hook crash, the read-only banner said changes can't be saved, while Settings was writable. | A crash-specific banner: *Protection crashed*, saying apps, lists and backups are locked but Settings still works (for example to turn off a failing hook), with an *Open Settings* action. |

### Intended deviations (no action)

These follow the documented design decisions in `IMPLEMENTATION_PLAN.md` "Deviations" and the IA:

- New configs start from *Defaults for new apps*.
- Immediate save with Undo instead of save-on-leave.
- Empty lists are refused.
- *Used by* pickers can restrict new apps.
- Confirmations for log clear and stats reset.
- Reload config is now a visible row.
- Backup categories are independent, including the B5-adjacent fix.
- Duplicate names are refused on rename.
- Multi-user launch passes the real user id.

---

## Automated regression coverage added in P17 (`app/src/test/java/org/frknkrc44/hma_oss/regression/`)

| Test | What it proves |
|---|---|
| `UpgradeIdentityTest` (7) | Four realistic configs (version 95) go through the full upgrade path: `ConfigManager.init` → `ConfigRepository` → every read query the screens make → store → full backup export. Nothing is written, the undo stack stays empty, and the JSON is byte-identical except `configVersion`, `profiles: {}` and `profile: null`. The fixtures cover blacklist and whitelist apps (`excludeSystemApps=false`), extra and opposite lists, presets with `ignoredPackagesForPresets`, settings templates / presets / `extraSettings` with `null` values, `defaultConfig`, `disabledHooks`, `restrictedZygotePermissions`, non-ASCII names, and legacy remnants (empty list, empty set, dangling reference). Remnants are never cleaned on read. |
| `UndoRoundTripTest` (5) | Each of the 37 `ConfigRepository` write functions (41 cases), followed by Undo, gives byte-identical JSON. This runs on an upgraded legacy config and on a config with profiles (linked, drifted, linked defaults). An 11-step chain unwinds step by step. Legacy remnants no longer block edits, and new empty lists are still refused. |
| `BackupMatrixTest` (4) | 128 restore combinations are compared with a line-by-line port of the legacy `BackupRestoreFragment` (+ `clearUninstalledAppConfigs`): 2 backup kinds (version 95 with settings, `CONFIG_VERSION_NO_SETTINGS`) × all/partial selection × trim × include settings × 3 overwrite switches. The only allowed difference is the documented settings-template append fix. The test also covers backup creation (8 combinations), checks that the profile overwrite choice doesn't matter for old backups, and (since the G8 follow-up) that backups older than `minBackupVerCode` are refused before the restore. |
| `EffectiveVisibilityServiceParityTest` (2) | A differential test of `EffectiveVisibility.classify(...).hidden` against a verbatim port of `HMAService.shouldHide` / `shouldHideInt` / `isAppInGMSIgnoredPackages` over 76,800 combinations: caller kinds (normal, risky ×2, manager, protected) × query kinds × mode × `excludeSystemApps` × extra / opposite × list layouts (missing, own-mode, other-mode, missing-then-match) × membership × presets (none, known, unknown) × ignored × system × GMS. Table cases cover the previously untested branches: other-mode lists, show-only allow list with GMS, smart list in show-only with GMS, unknown preset, extra vs GMS, and `excludeSystemApps`. |
| `ParityFixesTest` (3) | G1 (`acceptsServiceOptions` per state) and G6 (`AppsLogic.withoutManagerApp`). |
