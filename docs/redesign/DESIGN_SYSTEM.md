# HMA-OSS Manager — Design System

Status: **Phase 6 deliverable — approved.** Implemented in Jetpack Compose (Material 3) for screen content, inside Views chrome (`NavigationBarView` / `NavigationRailView`). Based on Material Design 3; the app already uses `Theme.Material3.DynamicColors.*`, so this formalizes and extends what exists rather than introducing a new visual language.

---

## 1. Principles

1. **Content over chrome** — app icons and names are the primary visual; avoid decorative cards around every row.
2. **State is always textual** — color reinforces, never carries meaning alone.
3. **One component per job** — a single app row, a single picker, a single confirmation sheet.
4. **Quiet by default, explicit when risky** — destructive actions use error color and a consequence sentence.
5. **Theme-driven** — no programmatic colors/radii in screens (replaces `HomeFragment` drawable construction).

## 2. Color

| Role | Source | Usage |
|---|---|---|
| `primary` / `onPrimary` | Dynamic color (Android 12+) or `themeColor` preference | Primary buttons, selected nav item, active switches |
| `secondaryContainer` | theme | Filter chips (selected), selection-mode bar |
| `tertiaryContainer` | theme | Smart-list chips (auto-detected) to distinguish from user lists |
| `surfaceContainerLow…Highest` | theme | Sheets, search bar, grouped sections |
| `error` / `errorContainer` | theme | Destructive actions, failed state banner |
| Status "warning" | custom role `warningContainer` (derived from existing amber `md_theme_material_amber_*`) | No-hooks / version mismatch banners |

Preserved preferences: follow system accent, fixed theme color list, light/dark/system, **pure black** (`surface*` → `#000` variants), **wallpaper background** (surfaces at configured alpha). These become theme overlays applied in `MainActivity` — screens never read `PrefManager` for colors. A single **theme bridge** builds the Compose `ColorScheme` from the active Views theme attributes (covers dynamic color, accent list, pure black and wallpaper alpha), so Views chrome and Compose content always match.

Contrast: all text ≥ 4.5:1, large text/icons ≥ 3:1, verified on pure-black and wallpaper modes (wallpaper mode enforces a minimum surface alpha).

## 3. Typography (M3 type scale)

| Token | Use |
|---|---|
| `headlineSmall` | Top-level screen titles (large top app bar collapsed state uses `titleLarge`) |
| `titleMedium` | Section headers ("Hidden from this app"), app name on detail |
| `bodyLarge` | Row primary text (app label, list name) |
| `bodyMedium` | Row secondary text (summary) |
| `bodySmall` + monospace family | Package names, setting keys (single line, middle ellipsis, long-press to copy) |
| `labelLarge` | Buttons, chips, segmented buttons |
| `labelSmall` | Counters/badges |

Respect user font scale up to 200%; rows grow vertically, never clip.

## 4. Spacing, shape, elevation

- 4 dp base grid; screen horizontal padding **16 dp** (24 dp ≥ 600 dp).
- Row height: min **56 dp** (one line), **72 dp** (two lines), **88 dp** (three lines).
- Shapes: `small` 8 dp (chips), `medium` 12 dp (cards/banners), `large` 16 dp (sheets top corners 28 dp per M3), `full` (FAB, search bar).
- Grouped list sections use M3 "segmented" surfaces (first/last item rounded) via a `ItemDecoration`/Compose modifier — the current Home's hand-built radii become a reusable component.
- Elevation via tonal surfaces only; no shadows except FAB and sheets.

## 5. Iconography

- Material Symbols Outlined, 24 dp; filled variant for selected states (nav items, active list type).
- Semantic icon set (one icon per concept everywhere):

| Concept | Icon |
|---|---|
| Restricted app | `shield` |
| Hide list | `visibility_off` |
| Allow list | `checklist` |
| Smart list | `auto_awesome` |
| Profile | `layers` |
| Library (tab) | `collections_bookmark` |
| Setting override | `tune` |
| Activity / stats | `monitoring` |
| Advanced | `build` |
| Preview | `preview` |

App icons: 40 dp in rows, 56 dp in detail header, loaded with existing Coil/`PackageHelper`.

## 6. Components

| Component | Description | Replaces |
|---|---|---|
| **StatusBanner** | Icon + title + one-line body + optional action; variants success/warning/error/info | Color-only status card |
| **AppRow** | Icon, label, package (mono), summary line, trailing: chevron / checkbox (selection) / switch (optional) | `AppItemView`, `ListItemView` |
| **ListRow** | Type icon, name, "n apps · used by m" | `TemplateAdapter` rows |
| **ProfileRow** | Profile icon, name, sentence summary ("Hide · 3 lists"), "used by n"; in App detail: linked state with *Edit profile* / *Customize this app*, or *Out of sync* warning | – |
| **SummaryChip** | Assist chip with count; removable in edit context; tertiary color for smart lists | Count-only preference titles |
| **FilterChipRow** | Horizontally scrolling filter chips; persisted state | Overflow menu toggles |
| **AppPicker** | Full-screen picker with purpose title, search, chips, select-all, sticky Done | `ScopeFragment` |
| **SelectionTopBar** | Count, contextual actions, close | – |
| **ReviewSheet** | Bottom sheet summarizing a bulk/destructive change, merge/replace choice, primary action | Bulk wizard + silent apply |
| **ConfirmSheet** | Consequence sentence + destructive button (error color) | Generic `AlertDialog`s |
| **UndoSnackbar** | "<What happened> · Undo", 6 s, announced to accessibility | – |
| **SectionHeader** | `titleSmall`, optional action | `PreferenceCategory` |
| **ExpandableSection** | For *Advanced* | Separate child-fragment pages |
| **EmptyState** | Illustration-free: icon 48 dp, title, body, optional action | `layout_list_empty.xml` |
| **SkeletonRow** | Loading placeholder | Indeterminate dialogs (`dialog_loading.xml`) where possible |
| **SettingRow** | Title, summary, trailing control | AndroidX Preference rows |

## 7. Motion

- Container transform: row → detail (phones); shared-axis X between top-level tabs avoided (use fade-through per M3 for nav switches).
- Sheets: standard M3 enter/exit.
- Chips add/remove: 150 ms fade+scale.
- Respect "Remove animations" (`ANIMATOR_DURATION_SCALE = 0`) — all custom motion gated.
- Predictive back animations on detail screens.

## 8. Content & tone

- Sentence case; verbs on buttons ("Restrict", "Add lists", "Remove restriction").
- Explain consequences in one sentence before destructive actions.
- Avoid internal terms in primary UI: no "scope", "template", "preset", "hook", "zygote", "database" outside *Advanced* and *Settings → Module*. User-facing nouns: *restricted app*, *list*, *smart list*, *profile*, *setting override*, *Library*.
- Numbers with units: "12 apps", "312 queries filtered".
- All new strings in `values/strings.xml` only (Crowdin syncs the rest); use plurals resources for counts (current strings use `%d apps` without plurals).

## 9. Accessibility checklist (per component)

- Content descriptions on every non-text icon; decorative icons marked `importantForAccessibility=no` / `contentDescription = null`.
- AppRow in selection mode exposes `role=Checkbox` and state description; in normal mode `role=Button` with "Open settings for <label>".
- Touch targets ≥ 48 dp; chip close buttons enlarged via touch delegate.
- Status changes and Undo snackbars announced (`liveRegion = polite`).
- Focus order: search → chips → list; after closing a sheet, focus returns to its invoker.
- TalkBack custom actions on AppRow: *Select*, *Restrict/Unrestrict*, *Add lists*, *Apply profile*.
- Tested with font scale 200%, display size largest, TalkBack, Switch Access, and keyboard navigation on large screens.
