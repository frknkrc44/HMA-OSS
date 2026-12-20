# HMA-OSS Manager — Redesign Proposal

Status: **Phase 4 deliverable — for review. Nothing is implemented.**

Related: [UI_UX_AUDIT](UI_UX_AUDIT.md) · [USER_JOURNEYS](USER_JOURNEYS.md) · [INFORMATION_ARCHITECTURE](INFORMATION_ARCHITECTURE.md) · [DESIGN_SYSTEM](DESIGN_SYSTEM.md) · [IMPLEMENTATION_PLAN](IMPLEMENTATION_PLAN.md)

---

## 0. Problem statement

The manager exposes the configuration schema almost 1:1: a Home menu of entity managers (apps, templates, presets, bulk wizard), each opening preference screens and generic pickers. Users must learn the internal model — *scope entries*, *templates* with a hidden type, *presets*, *extra/opposite lists*, *target vs applied* — before they can perform the one task most of them came for: **"stop app Y from seeing apps X."** Several benign controls have silent destructive side-effects (audit D1–D4).

Design goals, in priority order:

1. A first-time user restricts an app correctly in ≤ 6 taps without reading help.
2. Every screen answers *where am I / what is configured / what will happen / how do I undo*.
3. No silent data loss; every destructive or bulk change has a preview or Undo.
4. Power features remain, grouped as *Advanced*, never removed.
5. Persisted `JsonConfig` and filtering semantics unchanged (unless a schema change is explicitly approved).

---

## 1. Vocabulary (applies to every approach)

The single highest-leverage change is renaming concepts so the UI speaks in the user's direction ("hide X from Y").

| Internal (`JsonConfig`) | Current UI | Proposed UI term | Notes |
|---|---|---|---|
| `scope[pkg]` exists | Enable hide | **Restricted app** / "Restrict this app" | The app whose view is filtered. |
| `useWhitelist = false` | Blacklist | **Hide selected apps** | Default. |
| `useWhitelist = true` | Whitelist | **Show only allowed apps** | |
| `templates[name]` (`isWhitelist=false`) | Blacklist template | **Hide list** | Reusable list of apps. |
| `templates[name]` (`isWhitelist=true`) | Whitelist template | **Allow list** | |
| `Template.appList` | "Target apps" | **Apps in this list** | |
| apps whose `applyTemplates` ∋ name | "Applied apps" | **Used by** | |
| `AppPresets` | Presets / Show presets | **Smart lists** (auto-updated) | Read-only membership, always hide. |
| `ignoredPackagesForPresets` | Ignored apps | **Never include in smart lists** | |
| `extraAppList` / `extraOppositeAppList` | Additional apps visible/invisible | **Also hide** / **Always show** (labels swap with mode, as today) | |
| `settingsTemplates`, `SettingsPresets`, `extraSettings` | Settings templates / presets / extra settings | **Setting overrides** (shared sets / built-in sets / app-specific) | Power feature. |
| `defaultConfig` | Default config | **Defaults for new apps** | |

---

## 2. Approach A — App-centric hub (bottom navigation)

**Idea:** organize around the two nouns users care about — *apps* and *lists* — plus status and activity. Every relation is editable from both ends.

### 2.1 Navigation structure

```mermaid
flowchart TB
  subgraph Bottom navigation / rail
    O[Overview]
    A[Apps]
    L[Lists]
    X[Activity]
  end
  O --> St[Status & fixes]
  O --> Q[Quick setup]
  A --> AD[App detail]
  AD --> ADV[Advanced: spoofing, overrides, permissions]
  AD --> PV[Preview: what it can't see]
  L --> LD[List detail]
  L --> SL[Smart list detail]
  L --> SO[Setting override sets]
  X --> LOG[Logs]
  X --> STAT[Per-app statistics] --> AD
  O -.top bar.-> SET[Settings] --> BR[Backup & restore]
  SET --> AB[About]
```

- **4 top-level destinations** (M3 bottom bar on phones, navigation rail on ≥600 dp, list-detail panes on ≥840 dp).
- Settings is a top-app-bar action on every top-level screen (not a tab — it is visited rarely).

### 2.2 Application selection workflow

- **Apps** tab: persistent M3 search bar; filter chips row *All · Restricted · Not restricted · System* and a sort menu; rows show icon, label, package, and status (`Hide · 3 lists` / `Allow only · 12 apps` / nothing).
- Tap → **App detail**. Long-press → **selection mode** with contextual top bar: *Restrict… · Add lists… · Copy setup from… · Remove restriction · Select all (filtered)*.
- The same **App picker** component (full-screen on phones, with search, chips, *Selected (n)* filter, *Select all visible*) is used everywhere a set of apps is chosen.

### 2.3 Configuration management workflow

- **App detail** (single scroll page, no sub-pages for primary content):
  1. Header: icon, label, package, *Launch / Force stop* menu, per-app filter count.
  2. **Restrict this app** switch + mode segmented button (*Hide selected* / *Show only allowed*).
  3. **Hidden from this app** (or **Visible to this app** in allow mode): chips for lists and smart lists with counts, *+ Add*; "Also hide / Always show" rows with counts.
  4. **Preview** row → read-only effective list grouped by reason.
  5. **Advanced** (collapsed): installation-source spoofing, setting overrides, activity launch protection, zygote permissions, data isolation exclusion.
- **Lists** tab: sections *Your lists* (hide/allow, with "Used by n apps"), *Smart lists* (auto-detected, member count, "Never include…"), *Setting overrides*. FAB **New list**. List detail edits members and **Used by** (adding an unrestricted app restricts it, with explicit label).
- Duplicate list, rename inline, delete with Undo; **Compare** two lists (side-by-side member diff) from list overflow.

### 2.4 Common operations

| Operation | Taps | Undo |
|---|---|---|
| Restrict app with recommended smart lists | 4–5 | Snackbar |
| Add a list to 10 apps | long-press + 9 + 2 | Snackbar |
| Create list and assign | ~8 + N | Delete with Undo |
| Switch mode | 2 + confirm | Snackbar |
| See why app still detects | Apps → app → Preview / stats | – |

### 2.5 Advantages / disadvantages

- ➕ Matches both mental directions ("what can't this app see?" / "who uses this list?").
- ➕ Bulk operations live where apps are, replacing the wizard and its data-loss path.
- ➕ No schema change; every screen maps cleanly to existing `ConfigManager` APIs.
- ➕ Scales to tablets via standard list-detail.
- ➖ Four tabs for an app that many users open rarely; Overview could feel thin when everything works (mitigated by quick setup and summaries).
- ➖ Two places to edit the same relation (app ↔ list) needs careful state sync (single repository flow).

**Implementation complexity:** Medium-high (all screens rebuilt; data layer reused).
**Migration/compatibility risk:** Low (no schema change; local prefs preserved).

---

## 3. Approach B — Profile-centric ("Protection profiles")

**Idea:** users don't configure apps one by one; they define a few **profiles** (e.g., *Banking*, *Games*, *Strict*) bundling mode + lists + smart lists + spoofing + overrides, and assign each app to exactly one profile.

### 3.1 Navigation structure

Bottom bar: **Profiles · Apps · Activity** (+ Settings in top bar). Profiles is the home.

### 3.2 Application selection workflow

Apps tab groups apps by assigned profile (*Banking (4)*, *Games (7)*, *Unassigned*). Drag-and-drop between groups on tablets; "Move to profile…" in selection mode on phones.

### 3.3 Configuration management workflow

Profile editor = today's per-app editor once. Lists exist as building blocks inside profiles. Per-app deviations make the app "Custom (based on Banking)".

### 3.4 Data model impact

`JsonConfig` has no profile concept; `scope` stores fully materialized `AppConfig`s. Two options:

| Option | How | Risk |
|---|---|---|
| B1 — schema change | Add `profiles: Map<String, AppConfig>` and `AppConfig.profile: String?` in `:common`; service ignores the reference (still reads materialized fields) | Requires `configVerCode` bump → app and module must update together; backups gain a field; needs approval. |
| B2 — UI-only | Store profiles in app-local storage; fan-out writes to each `scope` entry on edit; detect membership by structural equality | Profiles lost on backup/restore unless backup format extended; drift if config edited elsewhere (restore, older app); equality matching fragile. |

Existing users would need **inferred profiles** (group identical `AppConfig`s) on first launch.

### 3.5 Advantages / disadvantages

- ➕ Excellent for curators with many apps; bulk assignment and comparison are natural.
- ➕ Very small number of things to understand once profiles exist.
- ➖ Two levels of reuse (profiles contain lists) — more concepts for the protector who has 2 apps.
- ➖ Per-app tweaks break the abstraction ("Custom" state is confusing).
- ➖ Requires schema change (B1) or fragile local state (B2); violates "preserve semantics unless approved".

**Implementation complexity:** High. **Migration risk:** High.

---

## 4. Approach C — Rule-centric single surface ("Hide X from Y")

**Idea:** the home screen is a list of human-readable **rules**; creating one is a 3-step wizard. No bottom bar.

### 4.1 Navigation structure

Single home list of rule cards + FAB *New rule*; overflow/drawer for Lists, Activity, Settings.

```
┌───────────────────────────────┐
│ ● Active · 3 rules            │
│ ┌───────────────────────────┐ │
│ │ Bank, Wallet              │ │
│ │ can't see: Root & modding │ │
│ │ + 4 apps                  │ │
│ └───────────────────────────┘ │
│ ┌───────────────────────────┐ │
│ │ Game X can see only:      │ │
│ │ 12 allowed apps           │ │
│ └───────────────────────────┘ │
│                     [+ Rule]  │
└───────────────────────────────┘
```

### 4.2 Application selection workflow

Wizard: **1. Who** (apps to restrict) → **2. What** (lists, smart lists, individual apps; or "only allow…") → **3. Review** (sentence summary) → Save.

### 4.3 Configuration management workflow

A rule spanning several apps is materialized as N `scope` entries plus, when needed, an auto-created template. Editing one app inside a multi-app rule splits the rule.

### 4.4 Advantages / disadvantages

- ➕ Best first-run experience; reads like the user's intent.
- ➕ Sentence summaries answer "what is configured" at a glance.
- ➖ "Rules" are a fiction over per-app configs; mapping existing configs back to rules is ambiguous (which apps belong together?).
- ➖ Settings overrides, spoofing, and permissions don't fit sentence form → second, unrelated UI for them.
- ➖ Wizards are slow for repeated edits; curators suffer.
- ➖ Auto-created templates pollute the user's lists.

**Implementation complexity:** Medium. **Migration risk:** Medium (no schema change, but grouping heuristics and auto-templates).

---

## 5. Baseline D — Restyle existing structure

Keep Home-as-menu, rename strings, fix D1–D4, restyle with M3 components. Low cost, low risk, but leaves N1–N3 (depth, picker filtering, no multi-select) and the entity-centric mental model intact. Included only as a comparison point; it does not meet the project mission.

---

## 6. Comparison

| Criterion (weight) | A App hub | B Profiles | C Rules | D Restyle |
|---|---|---|---|---|
| First-run task success (3) | ●●○ | ●○○ | ●●● | ○○○ |
| Repeated/bulk efficiency (2) | ●●● | ●●● | ●○○ | ●○○ |
| Answers "what is configured" (2) | ●●● | ●●○ | ●●● | ●○○ |
| Covers power features coherently (1) | ●●● | ●●○ | ●○○ | ●●● |
| Preserves schema/semantics (3) | ●●● | ●○○ | ●●○ | ●●● |
| Maintenance complexity (2) | ●●○ | ●○○ | ●●○ | ●●● |
| Large-screen fit (1) | ●●● | ●●○ | ●○○ | ●○○ |
| **Weighted score** (max 42) | **37** | 22 | 29 | 23 |

Score = Σ(filled dots × weight). C wins first-run but loses on bulk efficiency and coherence; A is the only option strong on every high-weight criterion.

---

## 7. Recommendation

**Adopt Approach A (App-centric hub), enriched with the best ideas from B and C:**

- From **C**: sentence-style summaries on app rows and app detail ("Can't see: Root & modding + 4 apps"), and a **Quick setup** sheet when restricting an app for the first time (pre-checked smart lists).
- From **B**: reuse without a schema change — **Copy setup from…** (bulk action), **Save as defaults for new apps**, **Duplicate list**, and **Compare lists**. True profiles are deferred to a separate, approval-gated proposal (option B1) once A ships.

### 7.1 Interaction rules adopted

| Rule | Applies to |
|---|---|
| Edits auto-save on leave (as today) and show a Snackbar with **Undo** that restores the previous config snapshot | App detail, list detail |
| Bulk actions open a **review sheet** (counts, merge vs replace, default merge) | Selection mode |
| Mode switch and destructive actions use a **confirmation sheet describing consequences** | Mode change, delete list in use, restore, reset |
| Dialogs only for blocking confirmations; pickers and editors are **bottom sheets** or full-screen | All |
| Search and filter chips are **persistent and visible** (state survives navigation) | Apps, pickers, logs |
| Read-only mode with banner when the service is unavailable or the config version differs (writes would be rejected) | All config screens |
| Drag-and-drop only for reordering setting-override precedence lists (where order matters) | Advanced |

### 7.2 Things deliberately not changed

- Filtering/override precedence and all `JsonConfig` fields.
- Theme options (accent, black theme, wallpaper background) — kept under Settings → Appearance.
- Power controls (disable hooks, isolation, permissions) — moved under *Advanced*/*Module* sections, not removed.
- No new hiding, spoofing, or detection-bypass capabilities.

---

## 8. UI architecture proposal

### 8.1 Toolkit options

| Option | Description | Pros | Cons |
|---|---|---|---|
| **V** Views + MDC (M3) | Rebuild screens in XML with M3 components (`SearchBar`, `BottomNavigationView`/`NavigationRailView`, `SlidingPaneLayout`, `BottomSheetDialogFragment`, chips) | No new toolkit; smallest APK; matches current code | Selection mode, chips, sheets and adaptive panes need lots of glue; the redesign replaces almost every layout anyway |
| **CI** Compose, incremental | Each redesigned destination is a Fragment hosting `ComposeView` inside the existing Navigation graph; old screens keep working until replaced | Declarative state → selection/undo/sheets far simpler; M3 + adaptive (`ListDetailPaneScaffold`, `NavigationSuiteScaffold`) built in; screen-by-screen migration | Adds Compose deps (APK grows; the zygote zip embeds the APK); mixed toolkits during migration; maintainers must accept Compose |
| **CF** Compose full rewrite | New Compose app shell + Navigation Compose, swap at once | Cleanest end state | Big-bang risk; long-lived branch |

**Recommendation: CI**, ending in Compose-only (optionally Navigation Compose as a final step). If maintainers prefer to stay on Views, **V** can implement the same IA and design system; the plan's phases are identical, only effort per screen increases (~1.5×). **This is decision #1 for review.**

### 8.2 Layering (either toolkit)

```mermaid
flowchart LR
  subgraph UI
    S[Screens] --> VM[ViewModels<br/>StateFlow UiState]
  end
  VM --> CR[ConfigRepository]
  VM --> AR[AppsRepository]
  VM --> SR[StatusRepository]
  CR --> CM[ConfigManager]
  CR --> U[(Undo stack<br/>JsonConfig snapshots)]
  AR --> PH[PackageHelper]
  AR --> CM
  SR --> SC[ServiceClient]
  CM --> SC
```

- **ConfigRepository** (new, app-only): wraps `ConfigManager`; exposes `StateFlow<ConfigSnapshot>`; every mutation is a function (`restrict`, `setMode`, `addLists(apps, lists, merge)`, `copySetup(from, to)`, …) that first pushes a deep copy (`getRawConfig(deepCopy = true)`) to an in-memory undo stack, then calls existing `ConfigManager` setters. Undo = `importConfig(snapshot)`.
- **AppsRepository**: joins `PackageHelper` data with config to emit `AppRowUi(label, icon, pkg, isSystem, restriction summary)`.
- **StatusRepository**: service version/work mode/filter counts; drives read-only mode.
- **EffectiveVisibility** (pure Kotlin, app module): mirrors `HMAService.shouldHideInt` precedence for the Preview screen only; covered by unit tests. Backend code is not modified.
- `PrefManager` stays the local-preferences source; new keys only for UI state (last tab, chip filters).
