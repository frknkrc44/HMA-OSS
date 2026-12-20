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
- `Template.isWhitelist` does not change filtering; it only controls which lists the UI offers to an app (Hide lists for "Hide selected apps", Allow lists for "Show only allowed apps").
- Settings replacement precedence: per-app `extraSettings` → applied settings templates → applied settings presets.
- Changing `JsonConfig`: add fields with defaults, keep JSON names stable, and bump `configVerCode` in the root `build.gradle.kts` (app and module must ship the same value). Backups without settings use the sentinel `CONFIG_VERSION_NO_SETTINGS = -100`.

## UI conventions

- Screens are Jetpack Compose hosted in Fragments: `onCreateView = composeView { Screen(viewModel, ...) }` (`ui/compose/util/ComposeFragment.kt`, wraps `HmaTheme`). One sub-package per feature under `org.frknkrc44.hma_oss.ui.redesign` (`shell`, `overview`, `apps`, `appdetail`, `library`, `overrides`, `profiles`, `picker`, `activity`, `settings`), each with Fragment + ViewModel + Composables. No Navigation Compose.
- Wrap every screen in `HmaScreen` (`ui/redesign/shell`): top-level screens get the collapsing top bar and Settings action, detail screens pass `onBack`; pass its `PaddingValues` as `contentPadding`. It shows the read-only banner and provides `LocalReadOnly` (disable editing controls when true). Use `HmaTheme` colors (`MaterialTheme.hmaColors` for extra roles) and the shared components in `ui/compose/components/` instead of ad-hoc UI; components take strings as parameters. The debug-only `DesignSystemGallery` lives in `app/src/debug`.
- Single activity (`MainActivity`) with one Navigation graph `res/navigation/home_nav_graph.xml` and Safe Args (no `<action>`s). The top-level destinations (`nav_overview`, `nav_apps`, `nav_library`, `nav_activity`, ids equal to `menu_main_nav` items) are shown with a NavigationBar below 600 dp and a NavigationRail from 600 dp (`TopLevelDestinations`); detail destinations hide both. Navigate with `rememberHmaNavigator()` → `navigate(R.id.nav_x, XFragmentArgs(...).toBundle())`, `navigateUp()`, `openUri(...)`.
- Data access goes through `org.frknkrc44.hma_oss.data`: `ConfigRepository` (config `StateFlow` of deep copies; every write is blocking IPC — call from `Dispatchers.IO` — and returns `EditResult`), `AppsRepository`, `StatusRepository` (service status, read-only states). ViewModels take a small source interface so they can be tested with fakes on the JVM.
- Every successful config change shows a snackbar with Undo via `rememberEditFeedback(snackbarHostState)` → `EditFeedback.show(result, message, onUndo)`; errors use `showError` / `ConfigError.message()`, never swallowed. Editing an app linked to a profile detaches it — mention it in the message.
- Pick apps with the full-screen `AppPickerDialog` (`ui/redesign/picker`); use `disabledReason` instead of silently hiding incompatible apps.
- Wide windows: `HmaScreen` centers content up to a max width; Apps and Library use list-detail panes (`AdaptiveLayout`).
- Two package roots coexist: `icu.nullptr.hidemyapplist.*` (inherited from upstream HMA: `MyApp`, `service/`, `util/`, `ui/util/ThemeUtils`) and `org.frknkrc44.hma_oss.*` (fork additions). Both import `org.frknkrc44.hma_oss.R`.

## Strings and translations

- Only edit `app/src/main/res/values/strings.xml`. Screen strings live in per-feature marker blocks (`<!-- Redesign: <feature> -->` … `<!-- /Redesign: <feature> -->`); use `<plurals>` for counts and the user vocabulary from `docs/redesign/REDESIGN_PROPOSAL.md` (no "template/preset/scope/hook" in primary UI text). All `values-*/strings.xml` are synced from Crowdin (`crowdin.yml`) by bot commits prefixed `[skip ci] New Crowdin updates` — do not hand-edit them.
- `BuildConfig.SUPPORTED_LOCALES` is generated from the existing `values-*` directories.

## UI/UX redesign

The manager UI redesign is documented in `docs/redesign/` (audit, journeys, IA, design system, proposal, implementation plan, parity checklist). Read those before changing screens. The redesign must not alter backend behavior, `JsonConfig` semantics, or add new concealment/detection-bypass capabilities.
