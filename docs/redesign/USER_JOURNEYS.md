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
| J11 Give several apps the same reusable setup and change it later in one place | Curator | Not possible (bulk wizard copies once, no link) | – | ~5 + N to create, ~3 to edit |
| J12 Find apps by restriction status and type | All | App list ⋮ show system (one toggle) | 2–3 | ≤ 3, combinable |
| J13 Check what an app needs before hiding it | Protector | Not possible | – | 2 to see, 3 to fix |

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

1. Library tab → **+ New list** (FAB) (**2**) → sheet: name, type *Hide these apps* / *Allow only these apps* (default Hide) (**3**) → **Choose apps** (**4**) → pick N → **Done** (**5**). The list is saved only now: the service deletes empty lists, so it never exists without members.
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
  U->>B: "Apply profile…" / "Add lists…" / "Copy setup from…" / "Remove restriction"
  B->>S: open review
  S-->>U: "10 apps: 7 new, 3 already restricted.<br/>Existing setup: [Merge ◉] [Replace ○]"
  U->>S: Apply
  S-->>L: Snackbar "Updated 10 apps · Undo"
```

Bulk actions are additive by default (merge), destructive only on explicit choice, always undoable for the session. *Apply profile…* replaces each app's setup by design; the review sheet lists what is replaced before applying.

For a one-off setup that should not become a profile, ⋮ **Set up together…** opens the app editor for all selected apps at once ("Set up N apps"). Nothing is saved while editing; **Apply to N apps** shows the risky-package check and the same merge / replace review, then returns to Apps with an Undo snackbar. This replaces the legacy bulk wizard (see §6).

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

**Proposed**: Settings → **Backup & restore** (single screen, two primary buttons). Restore shows a diff summary ("12 apps, 3 lists, 1 settings rule, 2 profiles; 2 apps not installed") before importing, and offers Undo (keeps previous `JsonConfig` in memory for the session).

### J11 — Reusable setup with a profile

**Current**: no shared setup; the bulk wizard copies one config once, so later changes must be repeated per app.

**Proposed**

1. Library → **New profile** → name → editor (mode, lists, smart lists, Advanced) → back saves (**~4**).
2. Apps → long-press → select N → **Apply profile…** → review sheet ("4 setups will be replaced") → Apply (**~3**) → Snackbar with Undo.
3. Later: open any linked app → *Edit profile* → change → back: every linked app (and *Defaults for new apps*, if linked) is updated in one save.
4. One app needs something different: App detail → *Customize this app* (detach; values kept, link removed).
5. Existing users: Overview suggests "4 apps share the same setup — create a profile?" (opt-in).

### J12 — Find apps by restriction status and type

**Current**: the app list has one ⋮ *Show system apps* toggle; restricted and unrestricted apps can't be filtered.

**Proposed**: two chip groups under the search field, combinable with each other and with search:

- **Status** (one choice): *All* · *Restricted (n)* · *Not restricted*. In the app picker: *All* · *Selected (n)*.
- **App type** (one or both): *User apps* · *System apps*. At least one stays on; the default is user apps only.

*Clear filters* in the empty state resets search, status and type at once. Apps that are selected stay in the list even when their type is turned off, so a selection never disappears mid-task.

### J13 — Check what an app needs before hiding it

**Current**: nothing tells the user that hiding Google Play services or a shared-library provider can break the app they are protecting.

**Implemented** (see §6): App detail shows a **Needs** section listing installed apps this app declares it needs, with the reason ("Google Play services", "Play Store billing", "library *name*"), and each needed app shows "Used by N apps". When some of them are hidden from this app, a warning says "This app needs N hidden apps" with **Always show them**, which adds them to *Always show* (and removes them from *Also hide*) with Undo. The Apps row carries a short hint. Detection reads only manifest declarations in the manager app, so it can miss needs and is shown as advice, not as a rule.

---

## 4. Cross-journey observations

1. Users think in **"hide X from Y"**; the app is organized around **entities** (apps, templates, presets). Both directions must be navigable: from an app ("what can't it see?") and from a list ("who uses it?").
2. Most destructive operations today are **silent side-effects** of benign-looking controls. Every one must get a preview or an undo.
3. Status, statistics, and configuration live on different screens; connecting them (per-app stats on the app page, app link from stats) removes the troubleshooting dead-end.
4. Power features are fine where they are *conceptually* (per app), but should be grouped under *Advanced* instead of sharing visual weight with primary controls.

---

## 5. Measured in implementation (P16)

Counted from the redesigned code, starting on Overview, with the same rules as §2: typing is not counted, picking an app in a list is one tap, and every change is saved when it is confirmed. "N" is the number of apps the user picks. Every count below includes the tap that opens the Apps or Library tab.

| Journey | Path in the app | Taps | Target | Result |
|---|---|---|---|---|
| J1 Restrict one app with recommended lists | Apps → search field → app → *Restrict this app* switch → quick-setup sheet (smart lists pre-checked) → *Apply* | 5 | ≤ 6 | Met. The setup is saved at *Apply*; going back is not needed. The Overview quick action *Restrict an app* opens the same Apps tab. |
| J2 Create a list and use it in 3 apps | Library → *New* → *New list* → (name; *Hide* is the default type) → *Choose apps* → pick N → *Create* (opens the list) → *Used by* → *Edit* → pick 3 → *Done* | 8 + N + 3 | ≈ 8 + N | Met when the 3 apps are counted as part of N. The list is only stored once it has members. |
| J3 Same setup for many apps | Apps → long-press first app → tap N − 1 more → *Apply profile* → pick profile → *Apply* in the review sheet | 4 + N | ≈ 6 + N | Met. *Add lists*: 3 + N + lists ticked + *Add*. *Copy setup from…*: overflow → *Copy setup from…* → source app → *Merge*/*Replace* review → *Apply* = 5 + N. Every bulk change shows *Undo*. |
| J4 Is it working for this app? | Apps → app (header shows the filtered-query count) → *Preview* row | 2 (count), 3 (preview) | 2 | Met for the status; the grouped preview is one more tap. |
| J6 Switch to *Show only allowed apps* | Apps → app → *Show only allowed apps* segment → *Switch* in the confirmation sheet | 4 | ≈ 4 | Met. The sheet is skipped (3 taps) when no list or manually added app is affected. Snackbar offers *Undo*. |
| J7 Stop restricting an app | Apps → app → *Restrict this app* switch off | 3 | 2 | One tap more than the target only because the count starts on Overview; from the Apps tab it is 2. The removal is saved at once and the snackbar *Undo* restores the whole previous setup. Bulk: long-press → overflow → *Remove restriction* → confirm. |
| J8 Edit a setting override | Apps → app → *Advanced* → *Setting overrides* → override → edit → *Save* | 6 | ≈ 5 | One over the target because *Advanced* is collapsed by design. |
| J9 Defaults for new apps | Apps → overflow → *Defaults for new apps* | 3 | ≈ 3 | Met. |

Notes:

- The app picker always asks for confirmation through its *Done*/*Create* button, even when the selection did not change; screens compare the result with the previous selection before writing, so an unchanged *Done* writes nothing.
- TalkBack users reach the same paths: app rows expose *Select* through the long-press action label, and chips with a remove button expose *Remove* as a custom action.

---

## 6. Follow-ups after P18

Same counting rules as §5 (start on Overview, typing not counted). Counts marked *est.* were derived from the code, not measured on a device; J13 describes UI that is still being built.

| Journey | Path in the app | Taps | Target | Notes |
|---|---|---|---|---|
| J3 Same setup for many apps, without a profile | Apps → long-press first app → tap N − 1 more → ⋮ → *Set up together…* → edit the draft (k taps) → *Apply to N apps* → *Apply* in the review sheet | 5 + N + k (est.) | ≈ 6 + N | Met when the draft needs at most one edit; each change to the draft adds taps, as it would for one app. If a selected app is Play services, Play Store or the services framework, the risky-package sheet adds one tap. The review defaults to *Add to their setup*; *Replace their setup* is one more tap. Undo is in the Apps snackbar. Leaving the draft unapplied asks *Discard these changes?*. Selection can also start with the *Select all shown* button in the Apps top bar (1 tap instead of N); a tip explains long-press until dismissed. |
| J12 Show only system apps that aren't restricted | Apps → *Not restricted* → *System apps* on → *User apps* off | 4 (est.) | ≤ 3 | One tap over the target because the default shows user apps only and both type chips can be on; showing user and system apps together is 3. The choice is remembered (`appsTab_filter`, `appFilter_showUser`, `appFilter_showSystem`); the picker uses the same type chips. |
| J13 See what an app needs | Apps → app → *Needs* section | 2 (est.) | 2 | Not measured on a device (the emulator can't list apps without the module). |
| J13 Fix "This app needs N hidden apps" | … → *Always show them* | 3 (est.) | 3 | Not measured on a device. Adds the needed apps to *Always show*; the snackbar offers Undo. |

Other journey changes after P18:

- **J8 / J9**: *Setting overrides* of *Defaults for new apps* and of profiles are editable from their App detail editor, with the same path as for an app (G7).
- **J10**: restoring a backup older than the oldest supported version stops with an explanation; a backup from a newer version restores with a warning (G8).
- **J5**: after a crash, the banner on every screen reads *Protection crashed* and offers *Open Settings*, where a failing hook can be turned off (G11).
- **J2**: Library and list detail have a help (?) action explaining hide lists, allow lists, smart lists and profiles (G10).
