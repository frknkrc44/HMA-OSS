# Copilot instructions for HMA-OSS

HMA-OSS (Hide My Applist, open-source fork) is an Android Zygisk module plus a manager app. The module runs inside `system_server` and filters which installed apps (and which Settings values) a configured app can observe; the manager app edits the configuration.

## Build, lint, test

Prerequisites (mirrors `.github/workflows/*.yml`):

- JDK 21, Android SDK (`sdk.dir` in `local.properties`).
- `git submodule update --init --recursive` — `external/AndroidVMTools` is required (version catalog `androidvmtools` and extra sources for `:zygote`).
- `local.properties` must exist (root `build.gradle.kts` loads it unconditionally; `touch local.properties` is enough).
- Full git history with an `origin/master` ref — version code/name are derived from `git rev-list refs/remotes/origin/master --count`, so shallow clones or missing remotes break configuration.

Commands:

```sh
./gradlew prebuild              # resolves to :app/:common/:stub/:zygote:preBuild (CI runs this first)
./gradlew :app:assembleDebug    # manager APK -> app/build/outputs/apk/debug/
./gradlew :zygote:assembleDebug # Magisk/Zygisk zip -> zygote/build/outputs/magisk/debug/ (also builds :app and embeds it)
./gradlew :app:lintDebug        # Android Lint for the manager app
```

There are no unit or instrumented tests in the repository; validate with `:app:assembleDebug`, `:app:lintDebug`, and (for backend changes) `:zygote:assembleDebug`.

## Architecture

Gradle modules (`settings.gradle.kts`):

- `:common` (library) — shared by app and module. `JsonConfig.kt` is the persisted configuration schema (kotlinx.serialization, `encodeDefaults = true`, `ignoreUnknownKeys = true`). Also holds `IHMAService.aidl`, app presets (`app_presets/`, auto-detected package groups like root apps/Xposed modules) and settings presets (`settings_presets/`).
- `:zygote` (application packaged as a Zygisk zip via the ZygoteLoader plugin) — injected into `system_server`. `ZygoteEntry` → `service/HMAService` (Binder service, owns config on disk, computes filtering in `shouldHideInt`) and `hook/*` (framework hooks, selected per API level, e.g. `PmsHookTarget29/30/31/33/34`).
- `:stub` — `compileOnly` stubs of hidden Android framework APIs used by `:common`/`:zygote`.
- `:app` — the manager UI (package/namespace `org.frknkrc44.hma_oss`).

App ↔ service communication:

- The service pushes its Binder to the app through `ServiceProvider` (a ContentProvider that only accepts calls from `android`), stored in `ServiceClient`. `ServiceClient` wraps every AIDL call in a proxy that swallows failures and returns defaults (`"{}"`, `0`, `null`), so UI code must treat "service not running" as a normal state.
- `ConfigManager` (app) holds the in-memory `JsonConfig`; most setters call `saveConfig()`, which sends JSON to the service over a pipe FD (`writeFD`). The service rejects configs whose `configVersion` differs from its own build. Exceptions: `detailLog`/`errorOnlyLog` setters do not save — callers must call `saveConfig()`.
- `PrefManager` is a separate, app-local SharedPreferences store (theme, locale, list sort/filter, update prefs). Never move these into `JsonConfig` or vice versa without a migration.

The `:zygote` build copies the app APK into the module as `manager.apk` and generates `Magic.java` from the signing certificate; the service verifies the manager's signature against it, so app and module must be built and signed together.

## Configuration semantics (preserve these)

- `scope: Map<packageName, AppConfig>` — presence of an entry means "hiding enabled" for that app.
- Effective visibility (`HMAService.shouldHideInt`): `extraAppList` → `extraOppositeAppList` → applied `templates` → applied app presets (hide regardless of mode, unless package is in `ignoredPackagesForPresets`) → whitelist `excludeSystemApps` → default `useWhitelist`.
- `Template.isWhitelist` does not change filtering; it only controls which templates the UI offers to an app (`AppSettingsV2Fragment` filters by `isWhiteList == useWhitelist`).
- Settings replacement precedence: per-app `extraSettings` → applied settings templates → applied settings presets.
- Changing `JsonConfig`: add fields with defaults, keep JSON names stable, and bump `configVerCode` in the root `build.gradle.kts` (app and module must ship the same value). Backups without settings use the sentinel `CONFIG_VERSION_NO_SETTINGS = -100`.

## UI conventions

- Views + Fragments with ViewBinding (`by viewBinding(...)` from vbpd), Material 3 themes from Material Components, AndroidX Preference for settings-style screens. No Compose.
- Single activity (`MainActivity`) with one Navigation graph `res/navigation/home_nav_graph.xml` and Safe Args. Destinations are reached via `navigate(R.id.nav_x, XFragmentArgs(...).toBundle())`; the graph has no `<action>`s.
- Inter-screen results use Fragment Result API with fixed keys: `app_select` / `app_opposite_select` (from the generic multi-select picker `ScopeFragment`), `template_settings`, `settings_template_conf`, `setting_select`, `bulk_app_settings`. Listeners are registered right before navigating and cleared in the callback.
- `AppSettingsV2Fragment` is reused in three modes (`AppConstants.APP_CONFIG_MODE_SINGLE`, `_BULK_CONFIG`, `_DEFAULT_CONFIG`) and auto-saves in `onPause`; its sub-pages are child fragments with their own back stack inside `settings_container`.
- Use shared helpers in `icu/nullptr/hidemyapplist/ui/util/`: `setupToolbar`, `registerOnBackCallback`, `applyPageWindowInsets` (edge-to-edge), `showToast`, `navigate`, `navController`.
- Two package roots coexist: `icu.nullptr.hidemyapplist.*` (inherited from upstream HMA) and `org.frknkrc44.hma_oss.*` (fork additions). Both import `org.frknkrc44.hma_oss.R`.

## Strings and translations

- Only edit `app/src/main/res/values/strings.xml`. All `values-*/strings.xml` are synced from Crowdin (`crowdin.yml`) by bot commits prefixed `[skip ci] New Crowdin updates` — do not hand-edit them.
- `BuildConfig.SUPPORTED_LOCALES` is generated from the existing `values-*` directories.

## UI/UX redesign

A full manager UI redesign is planned in `docs/redesign/` (audit, journeys, IA, design system, proposal, implementation plan). Read those before changing screens. The redesign must not alter backend behavior, `JsonConfig` semantics, or add new concealment/detection-bypass capabilities.
