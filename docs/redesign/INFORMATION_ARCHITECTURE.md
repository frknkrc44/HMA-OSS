# HMA-OSS Manager — Information Architecture

Status: **Phase 5 deliverable** — describes the recommended Approach A from [REDESIGN_PROPOSAL](REDESIGN_PROPOSAL.md). For review.

---

## 1. Navigation pattern decision

| Pattern | Fit | Verdict |
|---|---|---|
| Bottom navigation (phones) / navigation rail (≥600 dp) | 4 peer destinations used in any order; standard M3 adaptive pattern | **Chosen** |
| Navigation drawer | Hides destinations; fits 6+ sections; poor discoverability | Rejected |
| Home-as-menu (current) | Every task starts with an extra hop; no persistent context | Rejected |
| Tabs inside one screen | Can't host independent back stacks | Rejected |

Each top-level destination keeps its **own back stack** (switching tabs preserves the open app/list). Settings is reached from the top app bar on top-level screens.

## 2. Sitemap

```mermaid
flowchart TB
  root((App))
  root --> O[1 Overview]
  root --> A[2 Apps]
  root --> L[3 Lists]
  root --> X[4 Activity]
  root -.top bar.-> S[Settings]

  O --> O1[Status detail / Fix issues]
  O --> O2[Quick setup sheet]

  A --> A1[App detail]
  A1 --> A1a[Add lists sheet]
  A1 --> A1b[App picker: Also hide / Always show]
  A1 --> A1c[Preview: what it can't see]
  A1 --> A1d[Advanced]
  A1d --> A1e[Setting overrides for this app]
  A1e --> A1f[Override editor sheet]
  A --> A2[Selection mode → Review sheet]
  A --> A3[Defaults for new apps]

  L --> L1[List detail]
  L1 --> L1a[App picker: members]
  L1 --> L1b[App picker: used by]
  L --> L2[Smart list detail]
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
| `nav_template_manage` | **Lists** tab | Sections for lists, smart lists, overrides |
| `nav_template_settings` | List detail | "Apps in this list" + "Used by" |
| `nav_setting_template_conf`, `nav_settings_template_inner_manage`, `nav_settings_templates_edit_setting` | Lists → Setting override set → editor sheet | |
| `nav_presets`, `nav_preset_inner_manage`, `nav_settings_preset_inner_manage` | Lists → Smart lists / Built-in override sets | |
| `nav_logs` (tabs) | **Activity** tab (Statistics / Logs segments) | Stats link to app detail |
| `nav_backup_restore` (×2 entries) | Settings → Backup & restore | One screen, restore preview |
| `nav_settings` | Settings (re-grouped) | Cosmetic vs. protection vs. maintenance separated |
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
├──────────────────────────────────┤
│ Overview  Apps  Lists  Activity  │
└──────────────────────────────────┘
```

| Question | Answer |
|---|---|
| Where | Title + selected nav item |
| Can do | Restrict an app, create list, resolve attention items, open settings |
| Configured | Number of restricted apps, filter count |
| Will happen | Attention cards state their effect ("Removes settings for 2 uninstalled apps") |
| Undo | Clean-up shows Undo Snackbar |

States: *loading* (skeleton banner while waiting for service up to 10 s, as `waitForService` does today); *service off* (banner with "How to activate"); *version mismatch* (banner; edit screens become read-only only when the config version differs, see §7); *first run* (empty restricted count → large "Restrict your first app" call to action).

### 4.2 Apps

```
┌──────────────────────────────────┐
│ ( 🔍 Search apps             ⋮ ) │  M3 SearchBar; ⋮ = sort, defaults
│ [All] [Restricted 6] [Not] [Sys] │  filter chips (persisted)
│ ┌──────────────────────────────┐ │
│ │ 🟦 Bank                       │ │
│ │    com.example.bank          │ │
│ │    Hide · Root & modding +2  │ │  restriction summary
│ ├──────────────────────────────┤ │
│ │ 🟩 Game X                     │ │
│ │    Show only 12 apps         │ │
│ ├──────────────────────────────┤ │
│ │ 🟨 Notes                      │ │  (no summary = not restricted)
│ └──────────────────────────────┘ │
├──────────────────────────────────┤
│ Overview  Apps  Lists  Activity  │
└──────────────────────────────────┘
```

Selection mode (long-press or row checkbox in large screens):

```
┌──────────────────────────────────┐
│ ✕  3 selected     ⊕Lists ⧉Copy ⋮ │  ⋮: Restrict, Remove restriction, Select all
```

- Risky packages (`Constants.riskyPackages`) keep the existing warning, shown as an inline banner on the app detail instead of a blocking dialog on tap.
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

- Mode change → confirmation sheet listing lists that will be removed (allow lists ↔ hide lists) and the swap of manual entries (existing behavior made visible).
- *+ Add* opens a sheet with all compatible lists **and** incompatible ones disabled with reason ("Allow list — switch mode to use").
- Leaving with *Restrict* off → scope entry removed, Snackbar "Restriction removed · Undo".
- Service unavailable → page read-only with banner.

### 4.4 Lists

Sections: **Your lists** (icon distinguishes hide/allow; subtitle "7 apps · used by 3"), **Smart lists** (auto-detected; subtitle "12 apps detected"; overflow → *Refresh detection*, *Never include…*), **Setting overrides** (shared sets and built-in sets). FAB: *New list* (sheet asks name + type; empty names are rejected inline, never discarded).

### 4.5 List detail

Top: name (inline-editable), type badge (fixed after creation, as today). Two segments: **Apps in this list (n)** · **Used by (m)**. Each has *Edit* opening the App picker. Overflow: Duplicate, Compare with…, Delete (confirmation if used by apps, then Undo).

### 4.6 App picker (shared component)

Full-screen (phone) / dialog-sized pane (tablet). Title states the purpose: *"Apps hidden by 'Banking blockers'"*, *"Apps that use 'Banking blockers'"*, *"Always show to Bank"*. Search, chips (*All · Selected n · System*), *Select all visible*, *Clear*. Confirm with **Done**; back with unsaved changes asks *Discard?*. Rows for apps that will change state carry a hint ("will be restricted").

### 4.7 Activity

Segmented: **Statistics** (per-app counts sorted desc, row → App detail, *Reset* with confirmation) and **Logs** (level filter chips, search, export, clear with Undo-less confirmation). Service-off state explains why empty.

### 4.8 Settings

| Group | Items (current keys) |
|---|---|
| Appearance | `darkTheme`, `followSystemAccent`, `themeColor`, `blackDarkTheme`, `systemWallpaper`, `systemWallpaperAlpha`, `hideIcon`, `launcherIcon` |
| Language | `language`, translation link |
| Module & protection | `disableActivityLaunchProtection`, data isolation screen (`appDataIsolation`, `voldAppDataIsolation`, `skipSystemAppDataIsolation`, `forceMountData`), `disableHooks` (labelled *Advanced — for troubleshooting*) |
| Logging | `loggingLevel` (→ `detailLog`/`errorOnlyLog`), `maxLogSize` |
| Backup & restore | export, import with preview |
| Maintenance | `clearUninstalledPackageConfigs`, `forceCleanEnv`, `resetDefault`, `bypassRiskyPackageWarning` |
| Updates | `enableInternet`, `disableUpdate` |
| About | credits, links |

`defaultConfig` moves to Apps → *Defaults for new apps*.

## 5. Back, state, and deep-link behavior

- System back from a top-level destination other than Overview returns to Overview; from Overview exits.
- Predictive back supported (single navigation system; no child-fragment back stacks).
- Search text, filter chips, sort, and selected tab persist across process death (SavedState) and filters persist across launches (`PrefManager`).
- Launcher shortcuts (optional, later): *Restrict an app*, *Activity*.

## 6. Adaptive layouts

| Width | Navigation | Apps / Lists | App detail |
|---|---|---|---|
| < 600 dp | Bottom bar | Single pane | Full screen |
| 600–839 dp | Rail | Single pane, wider rows | Full screen |
| ≥ 840 dp | Rail | List-detail two panes | Right pane |

## 7. Global states

| State | Detection (existing API) | Behavior |
|---|---|---|
| Service loading | `ServiceClient.serviceVersion == 0` within 10 s | Skeletons, actions disabled |
| Service not running | still 0 after wait | Read-only, banner on all config screens |
| Hooks failed | `managerWorkMode` = NO_HOOKS / CRASHED | Banner + Fix issues |
| Version mismatch | `serviceVersionName != BuildConfig.VERSION_NAME` | Warning banner ("update module"); editing stays enabled |
| Config version mismatch | `configVersion` in the JSON read from the service ≠ `BuildConfig.CONFIG_VERSION` (must be captured in `ConfigManager.init` before it is overwritten) | Read-only — the service rejects writes with a different `configVersion` |
| Normal | otherwise | Full editing |
