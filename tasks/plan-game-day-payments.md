# Implementation Plan: game fee, tile colours, closed marker, multi-item reservation

Spec: [docs/specs/SPEC-game-day-payments.md](../docs/specs/SPEC-game-day-payments.md)
Status: APPROVED by Benji 2026-12-13. Tracker: `tasks/todo-game-day-payments.md`.

## Overview

Backend first in three small slices (game fee + status, closed marker, batch reservation), then the app in three slices that follow the same split. Each slice is one stacked PR, merged on Benji's "merge". Migration `0010_game_fee_payments` is the only schema change.

## Architecture Decisions

- **Game fee line** lives next to the gear lines in `listBorrowers` (`src/gameday/service.ts`): signed-up members are loaded with their guests; a borrower is created for everyone signed up when the game has a price, or who has gear. `gameFee = {persons, priceCents, feeCents, paid}`; `paid` only while the paid persons cover the owed persons (same idea as gear lines).
- **New table `game_day_game_payments`** (one row per game and member) instead of a fake item line, because `game_day_item_payments.item_id` is a real foreign key.
- **Status** is computed on the server in one function `borrowerStatus(borrower)` → `open` / `out` / `done`, so app and later finance views agree. The app only maps it to colour and word.
- **"Alles bezahlt"** (`markPaid` without item) also upserts the game fee row in the same transaction; `unmarkPaid` without item deletes it too.
- **Closed marker**: `gameDayView` returns `closedBy` (name) and `closedAt` when `game_days.closed_at` is set; the calendar's `selectGames` left-joins `game_days` + `members` for `gameDayClosed {by, at}`. Auto-close stays computed and gets no marker.
- **Batch reservation**: `PUT /inventory/games/:id/reservations` runs every line through the existing `saveReservation` / `removeReservation` logic inside **one transaction** (they already lock the item row). A failing line rolls back everything; the error message names the item.
- **App tile grid**: `LazyVerticalGrid(GridCells.Adaptive(88.dp))` with 8 dp gaps gives 3 columns at 320 dp. Status colours come from theme tokens (red #C8050E, orange, green) with off-white text, checked by the existing `ContrastTest`.
- **Reserve dialog**: one draft map `itemId → quantity` (pre-filled from my reservations), each row with `QuantityStepper` (0…free), tapping the row text opens `ItemInfoDialog`. Save sends only changed lines. `ReserveUi.kt` is split so no file passes ~250 lines.

## Dependency graph

```
T1 Game fee + status API (migration 0010) ── T4 App: tile grid, colours, game fee line
T2 Closed marker API                      ── T5 App: closed marker (game day + Spielkalender)
T3 Batch reservation API                  ── T6 App: multi-item reserve dialog + item pop-up
```

T1–T3 are independent; T4–T6 each need their backend slice. Stack order: T1 → T2 → T3 → T4 → T5 → T6.

## Task List

### Phase 1: Backend

## Task 1: Game fee line and borrower status (M)

**Description:** Every signed-up member becomes a borrower when the game has a price; each borrower gets a game fee line (persons = 1 + guests) with its own "bezahlt", a total that includes it, and a status. "Alles bezahlt" covers it.

**Acceptance criteria:**
- [ ] Member with 2 guests, price 15 €, no gear → borrower with `gameFee.feeCents` 4500, `feeCents` 4500, `status` `open`; after `PUT …/payments/{memberId}/game` → `done`
- [ ] Guests raised after the tick → game fee line open again; no price and no gear → no borrower
- [ ] Status per spec story 3 (unpaid → open; paid but reserved not handed out → open; paid and out → out; paid and returned or no gear → done); "Alles bezahlt" ticks game fee and gear, untick clears both

**Verification:** `pnpm lint && pnpm typecheck && pnpm test` (new tests in `tests/gameday/`), matrix test covers the new routes.
**Dependencies:** None
**Files likely touched:** `src/db/schema.ts`, `src/db/migrations/0010_*`, `src/gameday/service.ts`, `src/gameday/handouts.ts`, `src/gameday/routes.ts`, `tests/gameday/*`, `tests/matrix.test.ts`

## Task 2: Closed marker in the API (S)

**Description:** The game-day view and the calendar games say who closed a game day by hand and when.

**Acceptance criteria:**
- [ ] After `POST …/close`, `GET /gameday/games/{id}` has `closedBy` and `closedAt`; `GET /calendar/games` and `/calendar/games/{id}` have `gameDayClosed {by, at}`
- [ ] After reopen and after an automatic close: no marker (`null`)

**Verification:** backend tests as above.
**Dependencies:** None
**Files likely touched:** `src/gameday/service.ts`, `src/calendar/service.ts`, `tests/gameday/*`, `tests/calendar/*`

## Task 3: Save several reservations at once (S)

**Description:** `PUT /inventory/games/{id}/reservations {lines, memberId?}` saves all lines in one transaction; quantity 0 removes.

**Acceptance criteria:**
- [ ] Two items saved in one call; a later call with one at 0 removes it; the response lists my reservations for the game
- [ ] One line over the free units → 409 naming the item and nothing saved; deadline, not signed up and `memberId` rules as for single reservations
- [ ] Two parallel batches for the last unit → one succeeds, one 409; matrix test covers the route

**Verification:** backend tests as above.
**Dependencies:** None
**Files likely touched:** `src/inventory/reservations.ts`, `src/inventory/reservations-service.ts`, `tests/inventory/*`, `tests/matrix.test.ts`

### Checkpoint: Backend
- [ ] All backend tests pass; preview deploy runs migration 0010

### Phase 2: App

## Task 4: Tile grid with colours and the game fee line (M)

**Description:** Borrower tiles 3 per row with name, total and a coloured status bar plus word; the borrower dialog shows the "Spielgebühr" line with its checkbox at the top, and "Alles bezahlt" includes it.

**Acceptance criteria:**
- [ ] 3 tiles per row on the 320 dp emulator (UI test on bounds); each tile shows "offen" / "ausgegeben" / "fertig" with the matching colour
- [ ] Game fee line "3× 15 € (1 + 2 Gäste)" with checkbox sends the game tick; members without gear show only that line
- [ ] Contrast test covers the three status colours

**Verification:** CI (build, unit, UI tests), screenshots of the grid and the dialog.
**Dependencies:** T1
**Files likely touched:** `core/network/GameDayApi.kt`, `feature/gameday/GameDayTiles.kt`, `GameDayScreen.kt`, `BorrowerDialog.kt`, `GameDayViewModel.kt`, `ui/theme/*`, tests

## Task 5: Closed marker in the app (S)

**Description:** "Abgeschlossen von <Name>, <Zeit>" in the game-day header; "Abgeschlossen" marker on the Spielkalender tile and game detail.

**Acceptance criteria:**
- [ ] Header shows name and time after a manual close; just "Abgeschlossen" after an automatic one
- [ ] Calendar tile and detail show the marker only when `gameDayClosed` is set (UI test)

**Verification:** CI, screenshot of the calendar with marker.
**Dependencies:** T2
**Files likely touched:** `core/network/CalendarApi.kt`, `feature/calendar/CalendarComponents.kt`, `GameDetailScreen.kt`, `feature/gameday/GameDayTiles.kt`, tests

## Task 6: Multi-item reserve dialog and item pop-up (M)

**Description:** "Ausrüstung reservieren" lists all reservable items (grouped, category chips) with − / + per row, pre-filled with my reservations, total fee at the bottom, one "Speichern"; tapping an item opens a small details pop-up. Used for members and for the Vorstand's packing list.

**Acceptance criteria:**
- [ ] + on two rows and Speichern sends one batch with both; − to 0 on an existing reservation sends 0
- [ ] + stops at the free units; total fee updates; server error is shown with the item name
- [ ] Tapping an item opens the pop-up with category, item no., joule (weapons), value, lending price, free units

**Verification:** CI, screenshots of the dialog and the pop-up.
**Dependencies:** T3
**Files likely touched:** `core/network/InventoryApi.kt`, `feature/inventory/ReserveUi.kt` (split), new `ItemInfoDialog.kt`, `ReservationViewModels.kt`, packing list entry, tests

### Checkpoint: Complete
- [ ] All CI green; screenshots reviewed
- [ ] Benji's phone check with a test game (game fee, colours, close marker, reserve two items)
- [ ] Spec status DONE; to-dos in `todo-game-day.md` and `todo-reservations.md` ticked

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Borrower list grows to all signed-up members | Long screen on big games | 3-per-row grid; tiles sorted by status (open first), then name |
| Guests change after paying | Wrong amount shown as paid | Line reopens when paid persons < owed persons (tested) |
| Batch reservation partly fails | Confusing half-saved state | One transaction, all-or-nothing, error names the item |
| Status colours too dark on charcoal | Hard to read | Colour plus word; contrast test |

## Open Questions

None.
