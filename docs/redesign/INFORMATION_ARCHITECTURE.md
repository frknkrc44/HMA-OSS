# HMA-OSS Manager — Information Architecture

Status: **Phase 5 deliverable — approved.** Describes Approach A from [REDESIGN_PROPOSAL](REDESIGN_PROPOSAL.md) with profiles (Approach B, schema option B1) as a feature inside it. Build order: [IMPLEMENTATION_PLAN](IMPLEMENTATION_PLAN.md).

---

## 1. Navigation pattern decision

| Pattern | Fit | Verdict |
|---|---|---|
| Bottom navigation (phones) / navigation rail (≥600 dp) | 4 peer destinations used in any order; standard M3 adaptive pattern | **Chosen** |
| Navigation drawer | Hides destinations; fits 6+ sections; poor discoverability | Rejected |
| Home-as-menu (current) | Every task starts with an extra hop; no persistent context | Rejected |
| Tabs inside one screen | Can't host independent back stacks | Rejected |

Each top-level destination keeps its **own back stack** (switching tabs preserves the open app/list/profile). Settings is reached from the top app bar on top-level screens.

Implementation: the existing Fragment `NavHostFragment` and navigation graph stay. `activity_main.xml` gains a Views `NavigationBarView` (< 600 dp) or `NavigationRailView` (≥ 600 dp), wired with `NavigationUI` multiple back stacks. Each destination is a Fragment hosting a `ComposeView` for its content.

## 2. Sitemap

```mermaid
flowchart TB
  root((App))
  root --> O[1 Overview]
  root --> A[2 Apps]
  root --> L[3 Library]
  root --> X[4 Activity]
  root -.top bar.-> S[Settings]

  O --> O1[Status detail / Fix issues]
  O --> O2[Quick setup sheet]
  O --> O3[Attention: create profile from identical setups]

  A --> A1[App detail]
  A1 --> A1p[Profile row: link / edit profile / customize]
  A1 --> A1a[Add lists sheet]
  A1 --> A1b[App picker: Also hide / Always show]
  A1 --> A1c[Preview: what it can't see]
  A1 --> A1n[Needs: apps this app depends on]
  A1 --> A1d[Advanced]
  A1d --> A1e[Setting overrides for this app]
  A1e --> A1f[Override editor sheet]
  A --> A2[Selection mode: Apply profile / Add lists / Copy setup / Remove → Review sheet]
  A2 --> A2b[Set up together: App detail for N apps → Review sheet]
  A --> A3[Defaults for new apps]

  L --> L0[Help: lists, smart lists and profiles]
  L --> P[Profile detail / editor]
  P --> P1[App picker: used by]
  L --> L1[List detail]
  L1 --> L1a[App picker: members]
  L1 --> L1b[App picker: used by]
  L --> L2[Smart list detail: search, sort, System chip, not installed]
  L --> L3[Never include in smart lists]
  L --> L4[Setting override set detail]
  L4 --> A1f
  L --> L5[Built-in override set detail]
  L --> L6[Compare lists]

  X --> X1[Statistics per app] --> A1
  X --> X2[Logs]

  S --> S1[Appearance]
  S --> S2[Language]
  S --> S3[Module & protection]
  S --> S4[Logging]
  S --> S5[Backup & restore]
  S --> S6[Maintenance]
  S --> S7[Updates]
  S --> S8[About]
```

Maximum depth for primary tasks: **2** (tab → detail). Power features: **4** (Apps → App → Advanced → Override editor).

## 3. Mapping from current destinations

| Current destination (`home_nav_graph.xml`) | New location | Change |
|---|---|---|
| `nav_home` HomeFragment | **Overview** | Status + summary + quick actions instead of tile menu |
| `nav_fix_issue` | Overview → Fix issues | Same content, reachable from status banner in all failing states |
| `nav_app_manage` | **Apps** tab | Persistent search, filter chips, status summaries, multi-select |
| `nav_app_settings` (single mode) | **App detail** | One page; spoofing & template config merged; advanced collapsed |
| `nav_app_settings` (default mode) | Apps → overflow → **Defaults for new apps** | Same editor, different title |
| `nav_app_settings` (bulk mode) + `nav_bulk_config_wizard` | **Selection mode** in Apps → Review sheet | Wizard removed |
| `nav_scope` ScopeFragment | **App picker** component | Titled by purpose; no hidden mode filtering |
| `nav_template_manage` | **Library** tab | Sections for profiles, lists, smart lists, overrides |
| *(new)* `JsonConfig.profiles` | Library → Profiles → Profile detail | Reusable setups; linked apps show a profile row in App detail |
| `nav_template_settings` | List detail | "Apps in this list" + "Used by" |
| `nav_setting_template_conf`, `nav_settings_template_inner_manage`, `nav_settings_templates_edit_setting` | Library → Setting override set → editor sheet | |
| `nav_presets`, `nav_preset_inner_manage`, `nav_settings_preset_inner_manage` | Library → Smart lists / Built-in override sets | |
| `nav_logs` (tabs) | **Activity** tab (Statistics / Logs segments) | Stats link to app detail |
| `nav_backup_restore` (×2 entries) | Settings → Backup & restore | One screen, restore preview |
| `nav_settings` | Settings (re-grouped) | Cosmetic vs. protection vs. maintenance separated |
| Long-press on Home status card (`reloadConfigFromFile`) | Settings → Maintenance → *Reload config from file* | Hidden gesture becomes an explicit action |
| `nav_about` | Settings → About | |

## 4. Screen specifications

Each screen answers the five required questions: **Where am I? · What can I do? · What is configured? · What will happen? · How do I undo?**

### 4.1 Overview

```
┌──────────────────────────────────┐
│ HMA-OSS                     ⚙    │
│ ┌──────────────────────────────┐ │
│ │ ✓ Active                     │ │  status banner: icon + text + action
│ │ Protecting 6 apps · v1.2.3   │ │
│ └──────────────────────────────┘ │
│ Filtered since boot   1,284      │
│ Most active: Bank (312) ›        │
│                                  │
│ Quick actions                    │
│ [ Restrict an app ] [ New list ] │
│                                  │
│ Needs attention (0–3 cards)      │
│  • 2 restricted apps uninstalled │
│    [Clean up]                    │
│  • Update available  [View]      │
│  • 4 apps share a setup          │
│    [Create profile]              │
├──────────────────────────────────┤
│ Overview  Apps  Library Activity │
└──────────────────────────────────┘
```

| Question | Answer |
|---|---|
| Where | Title + selected nav item |
| Can do | Restrict an app, create list, resolve attention items (incl. *Create profile* from identical setups), open settings |
| Configured | Number of restricted apps, filter count |
| Will happen | Attention cards state their effect ("Removes settings for 2 uninstalled apps", "Creates profile 'Setup 1' and links 4 apps") |
| Undo | Clean-up shows Undo Snackbar |

States: *loading* (skeleton banner while waiting for service up to 10 s, as `waitForService` does today); *service off* (banner with "How to activate"); *version mismatch* (banner; edit screens become read-only only when the config version differs, see §7); *first run* (empty restricted count → large "Restrict your first app" call to action).

### 4.2 Apps

```
┌──────────────────────────────────┐
│ Apps                       ☑  ⋮  │  ☑ = Select all shown; ⋮ = Defaults, Refresh,
│ ( 🔍 Name or package           ) │      How bulk setup works, sort
│[All][Restr. 6][Not] | [User][Sys]│  Status (one choice) | App type (one or both)
│ (Tip: long-press to select…  ✕)  │  dismissible selection tip
│ ┌──────────────────────────────┐ │
│ │ 🟦 Bank                       │ │
│ │    com.example.bank          │ │
│ │    Hide · Banking profile    │ │  restriction summary
│ ├──────────────────────────────┤ │
│ │ 🟩 Game X                     │ │
│ │    Show only · 12 apps       │ │
│ ├──────────────────────────────┤ │
│ │ 🟨 Notes                      │ │  (no summary = not restricted)
│ └──────────────────────────────┘ │
├──────────────────────────────────┤
│ Overview  Apps  Library Activity │
└──────────────────────────────────┘
```

Filter chips (after P18): two groups, shown on one line with a divider when they fit and stacked otherwise; each group is announced with its label.

| Group | Choice | Chips | Stored in |
|---|---|---|---|
| Status | One | *All* · *Restricted (n)* · *Not restricted* (picker: *All* · *Selected (n)*) | `appsTab_filter` (Apps only) |
| App type | One or both, never none | *User apps* · *System apps*; default user apps only | `appFilter_showUser`, `appFilter_showSystem` (shared by Apps and the picker, model `AppTypes`) |

- The old *System* status value migrates to *All* + *System apps* on.
- Selected apps stay visible when their type is turned off, so a selection never vanishes.
- *Clear filters* resets search, status and type.

Selection mode (long-press, or *Select all shown*):

```
┌──────────────────────────────────┐
│ ✕  3 selected   ☑ Profile Lists ⋮│  ☑ = Select all shown / Clear selection
│                                  │  ⋮: Restrict…, Set up together…, Copy setup from…, Remove restriction
```

- Selection actions: *Apply profile…* · *Add lists…* · *Restrict…* · *Copy setup from…* · *Remove restriction*. Each opens the review sheet (counts, merge vs replace, default merge; *Apply profile* lists the setups it replaces) and ends with an Undo Snackbar.
- *Set up together…* opens App detail for the selected apps ("Set up N apps", §4.3). The draft is saved only by *Apply to N apps* → review sheet; the result returns to Apps as an Undo Snackbar. ⋮ *How bulk setup works* opens the wiki page.
- Risky packages (`Constants.riskyPackages`) keep the existing warning, shown as an inline banner on the app detail instead of a blocking dialog on tap. Actions that restrict them ask first and let the user leave them out.
- App dependencies: restricted rows whose app hides some of the apps it needs show a warning hint "Needs N hidden apps" (appears once all apps have been scanned).
- Empty states: *no apps match search* (with "Clear filters"); *no packages visible* (permission explanation, existing `list_empty_no_apps` copy improved).

### 4.3 App detail

```
┌──────────────────────────────────┐
│ ←  Bank                       ⋮  │  ⋮: Launch, Force stop & launch, Copy setup to…
│ 🟦 com.example.bank              │
│    312 queries filtered          │
│ ┌──────────────────────────────┐ │
│ │ Restrict this app       [●]  │ │
│ └──────────────────────────────┘ │
│ Profile: Banking   [Edit profile] ⋮  ⋮: Customize this app, Change profile
│ Mode  [ Hide selected | Show only allowed ]
│                                  │
│ Hidden from this app             │
│ (Root & modding 12)(Xposed 4)    │  chips; tap = open list; ✕ = remove
│ (Banking blockers 7) [+ Add]     │
│ Also hide ……………………… 2 apps ›     │
│ Always show ……………………… 0 apps ›   │
│ Preview: 23 apps hidden ›        │
│                                  │
│ ▸ Advanced                       │
│   Installation source spoofing   │
│   Setting overrides (3)          │
│   Activity launch protection     │
│   Zygote permissions             │
│   Exclude from data isolation    │
└──────────────────────────────────┘
```

- **Profile row**: *None* (tap → choose a profile to link) or *Uses profile "Banking"*. While linked, mode/lists/advanced are shown read-only; actions *Edit profile* (opens the profile editor, which updates every linked app) and *Customize this app* (detach: clears the link, keeps the current values). No partial overrides.
- *Out of sync* (linked app differs from its profile, e.g. after restore or an edit from an older app): inline banner with *Re-apply profile* / *Detach*.
- Mode change → confirmation sheet listing lists that will be removed (allow lists ↔ hide lists) and the swap of manual entries (existing behavior made visible).
- *+ Add* opens a sheet with all compatible lists **and** incompatible ones disabled with reason ("Allow list — switch mode to use").
- Leaving with *Restrict* off → scope entry removed, Snackbar "Restriction removed · Undo".
- Service unavailable → page read-only with banner.
- **Setting overrides** opens the per-app override editor for an app, for *Defaults for new apps* and for a profile (`nav_override_set_detail` with `packageName`, `editDefaults` or `profileName`).
- **Bulk target** ("Set up N apps", from Apps → *Set up together…*): the same editor without the restrict switch and profile row. Changes edit a draft that survives rotation and process death; nothing is saved until the **Apply to N apps** button → risky-package check → review sheet (*Add to their setup* (default) / *Replace their setup*, with counts of new, already restricted and profile-linked apps). Back with unapplied changes asks *Discard these changes?*. Setting overrides show their count only; single apps are edited after applying.
- **Needs**: a section listing installed apps this app needs, each with its reason (Google Play services, Google Services Framework, Play Store billing or licensing, a shared library's provider) and "Used by N apps". If any of them are hidden from this app, a warning "This app needs N hidden apps" offers **Always show them**, which adds them to *Always show* and removes them from *Also hide* (Undo). Detection runs in the manager app from manifest declarations only (no backend or AIDL change), so it can miss needs — for example Firebase apps without the Play services meta-data.

```
│ Needs                            │
│ ⚠ This app needs 2 hidden apps   │
│   [Always show them]             │
│ Google Play services             │  Uses Google Play services · Used by 41 apps
│ Play Store                       │  Play billing · Used by 12 apps
```

### 4.4 Library

Sections: **Profiles** (subtitle "Hide · 3 lists · used by 4"), **Your lists** (icon distinguishes hide/allow; subtitle "7 apps · used by 3"), **Smart lists** (auto-detected; subtitle "12 apps detected"; overflow → *Refresh detection*, *Never include…*), **Setting overrides** (shared sets and built-in sets). FAB: *New profile* / *New list* (sheet asks name + type; empty names are rejected inline, never discarded). A new list is saved only after at least one app is chosen — the service deletes empty lists (`cleanRemnantsFromConfig`), so the draft stays in the screen state until then. A suggestion card appears when several apps share an identical setup: *Create profile* (opt-in, never automatic). A help (?) action in the top bar (also on list detail) opens *Lists, smart lists and profiles*: what hide lists, allow lists, smart lists and profiles do and which mode each works with.

### 4.5 Profile detail

Name (inline-editable) and an editor identical to App detail (restrict switch omitted; mode, lists, smart lists, Also hide / Always show, Advanced). Segment **Used by (n)** with *Edit* opening the App picker; linking an app replaces its setup (review sheet + Undo). Saving rewrites every linked app's materialized setup, and *Defaults for new apps* when linked. Overflow: Duplicate, Delete (linked apps keep their values and become unlinked; Undo). Empty profiles are allowed (the service does not remove profile bodies).

### 4.6 List detail

Top: name (inline-editable), type badge (fixed after creation, as today). Two segments: **Apps in this list (n)** · **Used by (m)**. Each has *Edit* opening the App picker. Overflow: Duplicate, Compare with…, Delete (confirmation if used by apps, then Undo).

### 4.7 App picker (shared component)

Full-screen (phone) / dialog-sized pane (tablet). Title states the purpose: *"Apps hidden by 'Banking blockers'"*, *"Apps that use 'Banking blockers'"*, *"Always show to Bank"*. Search, two chip groups like the Apps tab (*Selection*: *All* · *Selected (n)*; *App type*: *User apps* · *System apps*, shared with Apps), *Select all visible*, *Clear*. Apps that were selected stay visible whatever the type filter. Confirm with **Done**; back with unsaved changes asks *Discard?*. Rows for apps that will change state carry a hint ("will be restricted"); risky packages carry a warning hint in pickers that restrict apps.

### 4.8 Activity

Segmented: **Statistics** (per-app counts sorted desc, row → App detail, *Reset* with confirmation) and **Logs** (level filter chips, search, export, clear with Undo-less confirmation). Service-off state explains why empty.

### 4.9 Settings

| Group | Items (current keys) |
|---|---|
| Appearance | `darkTheme`, `followSystemAccent`, `themeColor`, `blackDarkTheme`, `systemWallpaper`, `systemWallpaperAlpha`, `hideIcon`, `launcherIcon` |
| Language | `language`, translation link |
| Module & protection | `disableActivityLaunchProtection`, data isolation screen (`appDataIsolation`, `voldAppDataIsolation`, `skipSystemAppDataIsolation`, `forceMountData`), `disableHooks` (labelled *Advanced — for troubleshooting*) |
| Logging | `loggingLevel` (→ `detailLog`/`errorOnlyLog`), `maxLogSize` |
| Backup & restore | export, import with preview; categories Apps · Lists · Setting overrides · Profiles; backups older than the oldest supported version are refused, newer ones restore with a warning |
| Maintenance | `clearUninstalledPackageConfigs`, `forceCleanEnv`, `resetDefault`, `bypassRiskyPackageWarning`, *Reload config from file* (`reloadConfigFromFile`, replaces the status-card long-press) |
| Updates | `enableInternet`, `disableUpdate` |
| About | credits, links |

`defaultConfig` moves to Apps → *Defaults for new apps* (may link a profile; the service copies `defaultConfig` including the link, so new apps arrive linked).

## 5. Back, state, and deep-link behavior

- System back from a top-level destination other than Overview returns to Overview; from Overview exits.
- Predictive back supported (single navigation system; no child-fragment back stacks).
- Search text, filter chips, sort, and selected tab persist across process death (SavedState) and filters persist across launches (`PrefManager`).
- Launcher shortcuts (optional, later): *Restrict an app*, *Activity*.

## 6. Adaptive layouts

| Width | Navigation | Apps / Library | App detail |
|---|---|---|---|
| < 600 dp | Bottom bar | Single pane | Full screen |
| 600–839 dp | Rail | Single pane, wider rows | Full screen |
| ≥ 840 dp | Rail | List-detail two panes | Right pane |

## 7. Global states

| State | Detection (existing API) | Behavior |
|---|---|---|
| Service loading | `ServiceClient.serviceVersion == 0` within 10 s | Skeletons, actions disabled |
| Service not running | still 0 after wait | Read-only, banner on all config screens |
| Hooks failed | `managerWorkMode` = NO_HOOKS / CRASHED | Banner + Fix issues. After a crash the banner reads *Protection crashed* with *Open Settings*: apps, lists and backups stay read-only, Settings stays writable |
| Version mismatch | `serviceVersionName != BuildConfig.VERSION_NAME` | Warning banner ("update module"); editing stays enabled |
| Config version mismatch | `configVersion` in the JSON read from the service ≠ `BuildConfig.CONFIG_VERSION` (must be captured in `ConfigManager.init` before it is overwritten) | Read-only — the service rejects writes with a different `configVersion` |
| Normal | otherwise | Full editing |
