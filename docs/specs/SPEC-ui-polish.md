# Spec: UI and code polish (UI-Feinschliff)

Status: DRAFT, waiting for Benji's approval
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md). This is not a new module: it is a cross-cutting pass over `app-shell` and the finished screens (time-tracking, cpa-tokens, calendar, inventory, reservations). It comes **before** the next module (game day / hand-outs). Source: the UI review of 2026-12-12, checked against the 30 CI screenshots that Benji posted.

## Objective

The app works, but on a 320dp phone several screens look broken or are hard to read: grey titles, red text with too little contrast, wrapping buttons, a tall Mitglieder tile, and FABs that cover the last entry. The game-day screens will reuse the same tiles and buttons, so we fix the foundation first. Members and the Vorstand should be able to read every screen outdoors on the field and reach every action without guessing.

### User stories

1. As **any member**, I can read every tile at a glance. The title is white and clearly above the grey subtitle. Red text is light enough to read on the dark tiles, and so are the date bars.
2. As **any member**, buttons never wrap to two lines or squeeze to nothing at 320dp width, and no FAB covers the last entry of a list.
3. As **any member**, the start page shows the tiles that work first. "Bald verfügbar" tiles come after them.
4. As **any member**, screen titles fit in the top bar, without "…".
5. As **Vorstand**, a member tile under Mitglieder shows name, roles, status and token chip compactly. Rare or dangerous actions (Rollen, Reset-Code, Deaktivieren) sit in a ⋮ menu, and "Deaktivieren" asks for confirmation first.
6. As **Vorstand**, list tiles with several actions (Tätigkeiten, Kategorien, Spielfelder, Reservierungen je Spiel, Meine Reservierungen) use the same pattern: the main action is a tap on the tile or line, and the rest goes in a ⋮ menu. Up/down arrows for sorting stay visible.
7. As **any member**, loading and errors look the same on every screen: placeholder tiles while loading, the error with "Erneut versuchen" in the list, and errors from actions in a snackbar.

### Detailed changes

**A. Theme and contrast** (all screens at once)
- Tile content colour: titles use `onSurface` (off-white), subtitles `onSurfaceVariant`. Root cause: `surfaceContainer` has the same value as `surfaceVariant`, so `contentColorFor` picks the muted colour. Fix: set the content colour explicitly in `CpaListTile`/`Tile`.
- Text red #FF6B70 (5.0–6.2:1 on the tiles) for red *text* and text buttons. #F20611 stays for filled areas: FAB, primary button, accent bars, badges.
- Date bar and badge background #C8050E with off-white text (5.2:1).
- Outlined buttons get a visible border (`outline` = muted, not smoke).

**B. Layout fixes**
- Members: the token chip goes next to the name, and the actions move into the ⋮ menu (story 5), so the tile is about 88dp high again.
- Buttons that wrap ("Gäste ändern", "Bestand ändern", time and date pills in the game form, Umbuchen/Archivieren/Löschen on the item): shorter labels or full-width stacked buttons.
- Every list with a FAB gets 88dp bottom padding. Affected: Tätigkeiten, Kategorien, Spielfelder, Reservierungen je Spiel, Mitglieder.
- Short top-bar titles: "Reservierungen" (packing list), "Kategorien", "Spielfelder", "Tätigkeiten", "Artikel bearbeiten", "Reservierungen" (mine) → "Meine Reservierungen" stays if it fits, otherwise "Reserviert".
- Home: working tiles first, "Bald verfügbar" tiles last, in the same order for every role.
- Meine Stunden: big sums use a smaller style or "10:15 h", so they don't wrap.
- Game detail: a map icon button (with the text "Karte" for screen readers) instead of plain red text. The sign-up tile title no longer repeats the badge.
- Reservation dialog: the category chips scroll with a visible selected state, and long names aren't cut off.
- Packing list: "3 Stück" sits on the title line, not floating in the middle.

**C. Action pattern** (stories 5 and 6)
- New shared component `CpaActionMenu` (⋮ icon button, labelled for screen readers) with menu items. Destructive items (Deaktivieren, Löschen, Stornieren) are red and always confirm.
- Line items with Ändern/Stornieren (Meine Reservierungen, packing list): tap the line to change it. Stornieren moves into the ⋮ menu.

**D. Loading and errors** (story 7)
- `LoadingState` shows 3 placeholder tiles instead of a spinner. List screens use the shared `ErrorState`. Action errors (save, cancel) appear in a snackbar via `CpaScaffold`, not as red text above the list.

**E. Code health** (no visible change)
- Split `PackingListScreen` (510 lines) and `GameFormScreen` (417 lines) into files under about 250 lines each.
- The Spielkalender flyer image no longer has a fixed 200×380dp size, so it can't clip at large font sizes.
- Housekeeping: set SPEC-identity-roles and SPEC-app-shell to DONE.

### Not in scope
- New features, backend or API changes, light theme, tablet layouts.
- The release-signed APK (identity-roles task 11). That's a separate small task, because it needs a keystore secret from Benji.

## Tech Stack
As before (Kotlin, Compose, Material 3). No new dependencies; the placeholder tiles are plain Compose.

## Commands
Unchanged: Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`. UI tests and screenshots run in CI (320dp emulator). Locally `ktlint -F` and then `ktlint`.

## Project Structure
- `android/.../ui/theme/` (Color, Theme): text red, bar red, outline.
- `android/.../ui/components/`: `CpaListTile`, `Tile`, `States` (placeholders, error), `CpaScaffold` (snackbar), new `CpaActionMenu`.
- Screens in `feature/members`, `feature/time`, `feature/calendar`, `feature/inventory`, `feature/home`.

## Code Style
As before: content composables take state plus callbacks, colours only from `MaterialTheme.colorScheme`, and spacing from `CpaDimens` (add `FabClearance = 88.dp` instead of repeating 88.dp).

## Testing Strategy
- **Unit:** a contrast test on the colour scheme. It computes the WCAG ratio for the text/background pairs that are used and fails below 4.5:1 (title, subtitle, text red on tile, white on bar red). This also guards future colour changes.
- **UI (CI emulator, 320dp):**
  - Mitglieder tile height stays below 120dp.
  - "Deaktivieren" opens a confirmation.
  - The ⋮ menu actions call the same callbacks as before.
  - The last list entry is visible above the FAB.
  - Home order puts working tiles first.
- Existing UI tests are adjusted where buttons move into menus. No test is deleted without a replacement.
- **Screenshots:** all 30 are regenerated so Benji can compare before and after.

## Boundaries
- **Always:** keep behaviour and permissions unchanged, use theme colours only, add or keep tests for every moved action.
- **Ask first:** changing any flow beyond the ⋮ pattern described here, renaming home tiles, new dependencies.
- **Never:** remove an action entirely, or change backend behaviour.

## Success Criteria
- All text/background pairs used by tiles and bars reach at least 4.5:1, verified by the contrast unit test.
- No button label wraps or is cut off, and no top-bar title ends in "…" in the 30 screenshots at 320dp.
- No list entry is hidden behind a FAB.
- Mitglieder tiles are compact again, and Deaktivieren needs a confirmation.
- Same loading, error and snackbar pattern on all list screens.
- No source file in `feature/` is over 400 lines.
- CI green, and Benji's phone check is OK.

## Open Questions
1. **⋮ menus (section C):** OK to move rare actions (Rollen, Reset-Code, Deaktivieren, Löschen, Stornieren) into a ⋮ menu on each tile? Recommendation: yes. It's the main fix for crowded tiles and gives the game-day screens a clean pattern.
2. **Home:** should "Bald verfügbar" tiles move to the end (recommended) or be hidden completely until the module exists?
3. **Red tones:** OK with #FF6B70 for red text and #C8050E for the date bars? Both keep the flyer look. I'll show a before/after screenshot in the first PR.
4. **Hours format:** "10 Std 15 Min" in a smaller size (recommended, keeps the wording), or the shorter "10:15 h"?
