# HMA-OSS Manager — User Journeys

Status: **Phase 2 deliverable**. Tap counts exclude typing and include the final confirm/back that persists the change. "N" = number of apps the user selects.

Related: [UI_UX_AUDIT](UI_UX_AUDIT.md) · [INFORMATION_ARCHITECTURE](INFORMATION_ARCHITECTURE.md) · [REDESIGN_PROPOSAL](REDESIGN_PROPOSAL.md)

---

## 1. Users

| Persona | Goal | Frequency | Knowledge |
|---|---|---|---|
| **Everyday protector** | "My banking/game app must not see my root/modding apps." Configures 1–5 apps once, rarely returns. | Low | Knows what root is; does not know what a whitelist template or a settings database is. |
| **Curator** | Maintains reusable lists across 10–50 apps, re-checks after installing new apps. | Medium | Understands lists and modes. |
| **Troubleshooter** | "Module installed but an app still detects something" / "module not active". Needs status, logs, per-app stats. | Bursty | Varies. |
| **Power user** | Settings overrides, spoofing, zygote permissions, hook disabling, isolation. | Low | Expert. |

Design priority follows frequency × population: protector > troubleshooter > curator > power user. Power features must remain reachable but must not shape the primary navigation.

## 2. Task frequency map

| Task | Persona | Current depth | Current taps | Target taps |
|---|---|---|---|---|
| J1 Restrict one app with recommended lists | Protector | 4 screens + dialog | ~11 | ≤6 |
| J2 Create a reusable list and use it in 3 apps | Curator | 9+ screens | ~30 + N | ~8 + N |
| J3 Apply the same setup to many apps | Curator | 5 screens | ~22 + N, **destructive default** | ~6 + N, undoable |
| J4 Understand what an app is blocked from / is it working | Troubleshooter | Not possible directly | – | 2 |
| J5 Module not active → fix | Troubleshooter | Home card | 1–2 | 1–2 (clearer copy) |
| J6 Change an app from "hide selected" to "show only allowed" | Curator | 4 screens | ~6, **silent data loss** | ~4, confirmed + undo |
| J7 Stop restricting an app | Protector | 3 screens | ~4, **config lost** | 2, undo |
| J8 Edit a settings override | Power | 6 screens | ~9 | ~5 |
| J9 Defaults for newly installed apps | Curator | Settings → Module | ~5 | ~3, discoverable in Apps |
| J10 Backup / restore | All | Home | 2 + SAF | 2 + SAF |

---

## 3. Journeys in detail

### J1 — Restrict one app with recommended lists

**Current**

```mermaid
flowchart LR
  H[Home] -->|1 Manage apps| A[App list]
  A -->|2 search icon| A
  A -->|3 tap app| S[App settings]
  S -->|4 Enable hide| S
  S -->|5 Template config| T[Template config]
  T -->|6 Presets row| D((Dialog))
  D -->|7,8 check Root, Xposed| D
  D -->|9 OK| T
  T -->|10 back| S
  S -->|11 back = save| A
```

Pain: master switch and lists on different pages (N1); "Presets" vocabulary (T4); no confirmation of what is now hidden (F2).

**Proposed (Approach A, see REDESIGN_PROPOSAL)**

1. Apps tab (persistent search bar visible) → type → tap app (**2**)
2. App detail shows a **"Restrict this app"** switch. Turning it on (**3**) opens a small sheet: *"Start with recommended lists?"* with pre-checked smart lists (Root & modding, Xposed modules) → **Apply** (**4**).
3. Detail now shows "Hidden from this app: Root & modding (12 apps), Xposed modules (4 apps)". Back (**5**) → Snackbar "Bank app restricted · Undo".

### J2 — Create a reusable list and use it in 3 apps

**Current** (≈30 + N taps, 9+ screens): Templates → New blacklist → name → Target apps → pick N → back → Applied apps → **empty** because apps are not yet enabled (N2) → back ×3 → Apps → app₁ → Enable → back … ×3 → Templates → template → Applied apps → pick 3 → back → back.

**Proposed**

1. Lists tab → **+ New list** (FAB) (**2**) → sheet: name, type *Hide these apps* / *Allow only these apps* (default Hide) (**3**) → **Choose apps** (**4**) → pick N → **Done** (**5**).
2. List detail → **Used by → Add apps** (**6**) → picker shows *all* apps; unrestricted apps are labelled "will be restricted" → pick 3 → **Add** (**7**).
3. If a picked app's mode is incompatible, an inline explanation offers *"Switch to Hide mode"* or *skip* — no silent filtering (fixes T3/N2).

### J3 — Apply the same setup to many apps

**Current**: Bulk wizard → Applied apps → pick N → back → Target app settings → Enable → Template config → … → back ×2 → Apply. If the user skips the settings step, **Apply deletes the configuration of all selected apps** (D1). Existing configs are overwritten without preview (D2).

**Proposed** (selection mode in Apps tab)

```mermaid
sequenceDiagram
  actor U as User
  participant L as Apps list
  participant B as Action bar
  participant S as Review sheet
  U->>L: long-press app₁ (enter selection)
  U->>L: tap app₂…appN  (or "Select all in filter")
  U->>B: "Add lists…" / "Copy setup from…" / "Remove restriction"
  B->>S: open review
  S-->>U: "10 apps: 7 new, 3 already restricted.<br/>Existing setup: [Merge ◉] [Replace ○]"
  U->>S: Apply
  S-->>L: Snackbar "Updated 10 apps · Undo"
```

Bulk actions are additive by default (merge), destructive only on explicit choice, always undoable for the session.

### J4 — "Is it working for this app? What can it not see?"

**Current**: impossible from one place. Logs → Filter logs tab gives counts per app but no link to its setup; app settings show counts of templates but not the resulting hidden set.

**Proposed**: App detail header shows *"312 queries filtered since boot"* (from `getDetailedFilterStats`) and a **"Preview: what this app can't see"** row that computes the effective set client-side using the same precedence as `HMAService.shouldHideInt` (display only). Tap → read-only list grouped by reason (*from list "Banking blockers"*, *smart list "Root & modding"*, *added manually*).

### J5 — Module not active

**Current**: colored status card with text; "Fix" button only for the no-hooks state; management tiles disappear (N8).

**Proposed**: Overview shows a status banner with icon **and** text, one primary action per state:

| State | Message | Action |
|---|---|---|
| Service not running | "HMA-OSS isn't active. Your settings are saved but not applied." | *How to activate* (wiki) |
| No hooks / crashed | "The module started but couldn't attach." | *Fix issues* (FixIssue screen) |
| Version mismatch | "App and module versions differ. Update the module so they match." (If the config version also differs, the service rejects changes and editing becomes read-only.) | *Update module* |
| Working | "Active · protecting 6 apps" | – |

Management screens stay visible but read-only with an inline banner when the service is down (config cannot be written anyway).

### J6 — Change work mode

**Current**: list preference; changing it silently clears applied templates and swaps extra lists (D3).

**Proposed**: segmented button *Hide selected* | *Show only allowed*. On change, a confirmation sheet: *"Switching mode removes 2 lists that only work in the other mode (Banking blockers, Games). Apps you added manually will swap sides."* → **Switch** / Cancel. Snackbar with Undo.

### J7 — Stop restricting an app

**Current**: toggle Enable hide off → back → entire config deleted (D4).

**Proposed**: In app detail, the switch turns off and the sections collapse but remain in memory; leaving the screen removes the scope entry and shows *"Restriction removed · Undo"* (restores the full previous `AppConfig`). Swipe-to-remove is **not** used (too easy to trigger on a list that is also navigational).

### J8 — Edit a settings override (power)

**Current**: Apps → app → Template config → Extra settings → Edit setting → database/name/value → back ×4.

**Proposed**: App detail → *Advanced* section → **Setting overrides** (shows count) → list → tap item → bottom sheet editor (database, key with autocomplete from `listAllSettings`, value) → Save. Settings presets/templates are chosen on the same page.

### J9 — Defaults for new apps

**Current**: Settings → Module → Default config (opens App settings in default mode).

**Proposed**: Apps tab overflow → **Defaults for new apps**, and a hint in the empty "Restricted" filter. Same editor as an app, titled "New app defaults".

### J10 — Backup / restore

**Proposed**: More → **Backup & restore** (single screen, two primary buttons). Restore shows a diff summary ("12 apps, 3 lists, 1 settings rule; 2 apps not installed") before importing, and offers Undo (keeps previous `JsonConfig` in memory for the session).

---

## 4. Cross-journey observations

1. Users think in **"hide X from Y"**; the app is organized around **entities** (apps, templates, presets). Both directions must be navigable: from an app ("what can't it see?") and from a list ("who uses it?").
2. Most destructive operations today are **silent side-effects** of benign-looking controls. Every one must get a preview or an undo.
3. Status, statistics, and configuration live on different screens; connecting them (per-app stats on the app page, app link from stats) removes the troubleshooting dead-end.
4. Power features are fine where they are *conceptually* (per app), but should be grouped under *Advanced* instead of sharing visual weight with primary controls.
