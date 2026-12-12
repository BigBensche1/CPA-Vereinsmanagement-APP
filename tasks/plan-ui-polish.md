# Implementation Plan: UI and code polish

Spec: [docs/specs/SPEC-ui-polish.md](../docs/specs/SPEC-ui-polish.md)
Status: DRAFT, waiting for Benji's approval. Tracker: `tasks/todo-ui-polish.md`.

## Overview

App-only polish before the game-day module, with no backend changes and unchanged behaviour. The order is foundation first: theme and contrast, then shared components. After that the screens move to the new pattern, grouped by area so each PR stays reviewable and has its own before/after screenshots. The broken Mitglieder tile comes right after the foundation, because PR 60 made it worse.

## Architecture Decisions

- **Colours stay in the theme.** New internal colours `CpaTextRed` (#FF6B70) and `CpaBarRed` (#C8050E) live in `Color.kt`. Red text and text buttons use the theme's `primary`, set to text red. Filled areas (FAB, primary button, accent bar) use `primaryContainer`/a `CpaColors.bar` extension, so no screen hard-codes hex values. The exact token mapping is settled in T1 and covered by the contrast test.
- **Content colour is set explicitly** in `CpaListTile` and `Tile` (`LocalContentColor provides onSurface`) instead of relying on `contentColorFor`, which picks `onSurfaceVariant` because `surfaceContainer == surfaceVariant`.
- **One action component.** `CpaActionMenu(items: List<CpaAction>)`, where `CpaAction(label, onClick, destructive, confirm?)`. Confirmation dialogs are built in, so every destructive action confirms the same way. Test tags stay the same as the old buttons (for example `packing_cancel_r1` becomes a menu item tag), which keeps the existing tests readable.
- **States.** `LoadingState` shows 3 placeholder tiles. `CpaScaffold` gets an optional `snackbarMessage` and `onSnackbarShown`, so ViewModels keep their `action.error` and only the display changes.
- **`CpaDimens.FabClearance = 88.dp`** replaces the five literal 88.dp values and goes into every list that has a FAB.
- **Splitting files** moves code without changing behaviour. Each split is its own commit, so the diff is reviewable.
- **One PR per task, stacked**, merged on Benji's "merge". Every PR regenerates the screenshots.

## Dependency graph

```
T1 Theme + contrast test ── T2 Shared components (menu, states, snackbar, FabClearance)
T2 ── T3 Mitglieder
T2 ── T4 Admin lists (Tätigkeiten, Kategorien, Spielfelder)
T2 ── T5 Reservations (Meine Reservierungen, packing list split, dialog chips)
T2 ── T6 Games (detail, sign-up tile, form split, calendar image)
T2 ── T7 Home, titles, hours, item detail, specs DONE
```
T3 to T7 only depend on T2 and could be built in any order. I'll stack them in this order.

## Task List

### Phase 1: Foundation

#### Task 1: Theme colours and contrast test (S)
**Description:** Fix grey tile titles, the red text contrast, the date bar and badge red, and the faint outlines in one place, guarded by a unit test.
**Acceptance criteria:**
- [ ] Tile titles are off-white and subtitles muted, in `CpaListTile` and `Tile`.
- [ ] Red text and text buttons reach at least 4.5:1 on tiles; date bars and badges use #C8050E with off-white text; outlined buttons have a visible border.
- [ ] `ContrastTest` (unit) checks every text/background pair used and fails below 4.5:1.
**Verification:** `./gradlew testDebugUnitTest` (ContrastTest); CI screenshots: titles white, red readable.
**Files:** `ui/theme/Color.kt`, `Theme.kt`, `ui/components/CpaListTile.kt`, `Tile.kt`, `CalendarComponents.kt` (bar), new `test/.../ui/theme/ContrastTest.kt`

#### Task 2: Shared components: action menu, placeholders, snackbar (M)
**Description:** Build the pieces that T3 to T7 use, without moving any screen to them yet except as a demo in the component test.
**Acceptance criteria:**
- [ ] `CpaActionMenu` with a ⋮ button labelled "Aktionen". Destructive items are red and open a confirmation; non-destructive items act directly.
- [ ] `LoadingState` shows 3 placeholder tiles with an accessible "wird geladen" description. `CpaScaffold` can show a snackbar message once.
- [ ] `CpaDimens.FabClearance` replaces all literal 88.dp values.
**Verification:** `ComponentsTest` UI tests for the menu (confirm/cancel), placeholders and snackbar; ktlint.
**Files:** `ui/components/CpaActionMenu.kt` (new), `States.kt`, `CpaScaffold.kt`, `ui/theme/CpaDimens.kt`, `androidTest/.../ComponentsTest.kt`

### Checkpoint: Foundation
- [ ] CI green, screenshots show white titles and readable red
- [ ] Benji glances at the before/after screenshots

### Phase 2: Screens

#### Task 3: Mitglieder tile (S)
**Description:** Make the member tile compact again: name with the token chip on the right, roles and status below, and Rollen, Reset-Code and Deaktivieren/Aktivieren in the ⋮ menu. Deaktivieren confirms.
**Acceptance criteria:**
- [ ] Tile height is at most 120dp at 320dp width (UI test).
- [ ] Deaktivieren asks for confirmation before calling `onSetActive(false)`. The other actions behave as before.
- [ ] List has FAB clearance, and action errors show in the snackbar.
**Verification:** `MembersScreensTest`; screenshots 04 and 05.
**Files:** `feature/members/MembersScreen.kt`, `MembersScreensTest.kt`, `ScreenshotTest.kt`

#### Task 4: Admin lists: Tätigkeiten, Kategorien, Spielfelder (M)
**Description:** Move to the same pattern on all three lists: tap the tile to edit, Deaktivieren/Aktivieren/Löschen in the ⋮ menu, sort arrows stay visible, FAB clearance.
**Acceptance criteria:**
- [ ] Tapping a tile opens the edit dialog. The ⋮ menu holds the rest, and Löschen and Deaktivieren confirm.
- [ ] The last entry is visible above the FAB (UI test on each list).
- [ ] No button wraps at 320dp.
**Verification:** `ActivitiesScreenTest`, `CategoriesTest`, `GameAdminTest` (fields); screenshots 13, 19, 25.
**Files:** `feature/time/ActivitiesScreen.kt`, `feature/inventory/CategoriesScreen.kt`, `feature/calendar/FieldsScreen.kt`, their tests

#### Task 5: Reservations screens (M)
**Description:** Clean up the reservation screens, and split the 510-line packing list file.
**Acceptance criteria:**
- [ ] Meine Reservierungen and the packing list: tapping a line opens "Ändern", and Stornieren is in a ⋮ menu per line (it confirms). "N Stück" sits on the title line.
- [ ] Reservation dialog: the category chips show a clear selected state, and long names aren't cut off.
- [ ] `PackingListScreen.kt` is split into list, tiles and dialog files, each under about 250 lines, with behaviour unchanged.
**Verification:** `ReservationTest`, `PackingListTest`; screenshots 26 to 30.
**Files:** `feature/inventory/MyReservationsScreen.kt`, `PackingListScreen.kt` (+ new `PackingTiles.kt`, `PackingEditDialog.kt`), `ReserveUi.kt`, tests

### Checkpoint: Screens part 1
- [ ] CI green; Benji checks Mitglieder and reservations on his phone

#### Task 6: Game screens (M)
**Description:** Polish the game detail and form, split the 417-line form, and remove the fixed image size.
**Acceptance criteria:**
- [ ] Game detail: map icon button (content description "Karte") next to the field name. The sign-up tile title no longer repeats the badge, and "Gäste ändern"/"Abmelden" don't wrap.
- [ ] Game form: date and time pills don't wrap at 320dp, and `GameFormScreen.kt` is split into files under 250 lines.
- [ ] The Spielkalender flyer image has no fixed 200×380dp size.
**Verification:** `GameCalendarTest`, `SignupTest`, `GameAdminTest`; screenshots 16 to 20.
**Files:** `feature/calendar/CalendarComponents.kt`, `GameDetailScreen.kt`, `SignupUi.kt`, `GameFormScreen.kt` (+ new `GameFormFields.kt`)

#### Task 7: Home, titles, hours and item detail (M)
**Description:** The remaining layout items and housekeeping.
**Acceptance criteria:**
- [ ] Home lists working tiles first and "Bald verfügbar" tiles last, for every role (unit test on the tile order).
- [ ] Short top-bar titles: none ends in "…" in the screenshots. Meine Stunden sums use a smaller style and don't wrap.
- [ ] Item detail: Umbuchen, Bestand ändern and Archivieren as full-width buttons, and Löschen in the ⋮ menu with confirmation. SPEC-identity-roles and SPEC-app-shell are set to DONE.
**Verification:** `HomeScreenTest`, `HomeTilesTest`, `ItemAdminTest`, `MyTimeScreenTest`; all 30 screenshots.
**Files:** `feature/home/HomeTiles.kt`, `res/values/strings.xml`, `feature/time/MyTimeScreen.kt`, `feature/inventory/ItemAdminUi.kt`, two spec files

### Checkpoint: Complete
- [ ] CI green, no `feature/` file over 400 lines, all success criteria of the spec met
- [ ] Benji's phone check, then set SPEC-ui-polish to DONE

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Moving buttons into menus breaks many UI tests | CI red, slow | Keep the old test tags on the menu items; adjust tests in the same task |
| Changing `primary` affects filled buttons and FABs too | Unexpected colours | T1 maps fills explicitly, and screenshots are compared before/after |
| Placeholder tiles change timing in UI tests | Flaky waits | Tests wait on content tags, not on spinner nodes |
| 320dp emulator vs real phones | Layout differences | Test at 320dp (worst case); Benji checks on his phone at each checkpoint |

## Open Questions
None. The spec decisions cover it.
