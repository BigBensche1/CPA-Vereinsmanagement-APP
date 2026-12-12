# Implementation Plan: game day with hand-outs and returns

Spec: [docs/specs/SPEC-game-day.md](../docs/specs/SPEC-game-day.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: APPROVED by Benji 2026-12-12. Tracker: `tasks/todo-game-day.md`.

## Overview

The Vorstand sets a day PIN; helpers with the PIN (and the Vorstand) hand out reserved and extra gear, tick "bezahlt", take gear back as Zurück / Reparatur / Verloren and close the game day. Backend first in two slices (PIN and game-day access, then stock movements and close), then the app in three slices (reservation confirmation, game-day screen with PIN, hand-out/return/close). The small reservation confirmation dialog goes first because it is independent and quick to check on the phone.

## Architecture Decisions

- **New backend module `src/gameday/`** (routes + service), mounted in `create-app.ts`; migration `0007_game_day` with `game_days`, `game_day_access`, `inventory_lendings`, `game_day_payments`.
- **Access helper `requireGameDayAccess(game, actor)`**: `inventory.write` → always; otherwise an unlocked `game_day_access` row and the game day not closed. Used by every write route and by the borrower part of `GET`.
- **Closed is computed**: `closed_at IS NOT NULL OR now > end of (day after game, or after reopen)` in Europe/Vienna, one helper `isClosed(gameDay, game, now)`; no cron.
- **PIN hashing reuses `@node-rs/argon2`** (as for passwords). Wrong-try counter and 15-minute lock on `game_day_access`; the unlock check runs in a transaction that locks the member's access row.
- **Stock movements reuse `withLockedItem`** from `inventory/service.ts`, so hand-outs, returns, reservations and Vorstand moves all serialize on the item row. Lost units reduce `qty_deducted`; an item whose total reaches 0 is archived in the same transaction (migration relaxes the total ≥ 1 check for archived items).
- **Free units for extra gear** = `qty_in_stock − SUM(reservations for this game not yet handed out)`, computed in the locked transaction.
- **Fee** = SUM(lending quantity × lending price) per borrower; "bezahlt" stores the amount at tick time.
- **Item delete "used" check** also counts `inventory_lendings`.
- **App**: new `feature/gameday/` package (screen, dialogs, ViewModel, `GameDayApi` on the existing Retrofit setup); entry points on `GameDetailScreen`. Dialogs reuse `CpaButton`, `CpaListTile`, `CpaActionMenu`, snackbar messages.
- **One PR per task**, stacked, merged on Benji's "merge".

## Dependency graph

```
T1 Reservation confirmation (app only)
T2 PIN + game-day read API ── T3 Hand-out / return / paid / close API
T2 ── T4 App: game-day screen, PIN (Vorstand + helper)
T3 + T4 ── T5 App: hand-out, paid tick, return, close
```

## Task List

### Phase 1: Quick win

## Task 1: Reservation confirmation dialog
**Description:** "Ausrüstung reservieren" on the game detail first opens a dialog: the fee is paid on game day; cancel before the sign-up deadline (date shown, or "vor Spielbeginn" when there is none) if no longer wanted. "Bestätigen" opens the picker, "Abbrechen" closes. Ticks the follow-up in `todo-ui-polish.md`.
**Acceptance criteria:**
- [ ] Confirm opens the picker; cancel doesn't; the deadline date is shown
- [ ] Existing reservation tests still pass (they confirm first)
**Verification:** CI build + ui-tests (`ReservationTest`)
**Dependencies:** None · **Files:** `feature/inventory/GameReservationsSection.kt` (or where the button lives), `strings.xml`, `ReservationTest.kt`, `todo-ui-polish.md`
**Size:** S

### Phase 2: Backend

## Task 2: Day PIN and game-day read API
**Description:** Migration `0007_game_day` (all four tables, relaxed total check, delete "used" check). `PUT /gameday/games/{id}/pin` (Vorstand), `POST /gameday/games/{id}/unlock`, `GET /gameday/games/{id}` (header, `isGameDay`, `closed`, `pinSet`, `pinSetBy` name + `pinSetAt`, `unlocked`; borrowers with reservations, lendings, fee and paid state only with access), `POST …/reopen` (Vorstand). `isClosed` and `requireGameDayAccess` helpers.
**Acceptance criteria:**
- [ ] PIN stored only as a hash, with who set it and when (name returned to Vorstand and helpers); right PIN unlocks; 5 wrong → `PIN_LOCKED` for 15 min; before the game's day → `NOT_GAME_DAY`; after manual or automatic close → `GAME_DAY_CLOSED`
- [ ] Members without access get the header but no borrowers; Vorstand always gets borrowers; reopen works for Vorstand only
- [ ] Matrix test covers the new routes (Mitglied, Mitglied with PIN, Kassenwart, Vorstand)
**Verification:** `pnpm lint && pnpm typecheck && pnpm test`
**Dependencies:** None · **Files:** `db/schema.ts`, migration, `gameday/routes.ts`, `gameday/service.ts`, `create-app.ts`, `inventory/items.ts` (used check), tests
**Size:** M

## Task 3: Hand-out, return, paid and close API
**Description:** `POST …/handouts` (reserved or extra gear), `DELETE /gameday/lendings/{id}` (undo), `POST /gameday/lendings/{id}/return`, `PUT`/`DELETE …/payments/{memberId}`, `POST …/close`. All stock changes on the locked item row. Reservations count only with what is not handed out yet (also for availability and Vorstand stock moves).
**Acceptance criteria:**
- [x] Counters correct after hand-out, undo and return (Zurück → in stock, Reparatur → intern, Verloren → removed); last unit lost archives the item; `NOT_ENOUGH_IN_STOCK`, `RETURN_SUM_MISMATCH`, `ALREADY_RETURNED`
- [x] Extra gear limited to free units for the game, borrower must be signed up; parallel hand-outs of the last unit → one 200, one 409
- [x] Paid tick stores the current fee, untick works until closed; close with open hand-outs → `HANDOUTS_OPEN`, with only unpicked reservations → OK and the PIN stops working
**Verification:** `pnpm test` · matrix test
**Dependencies:** T2 · **Files:** `gameday/routes.ts`, `gameday/service.ts`, `inventory/service.ts`, tests
**Size:** M

### Checkpoint: Backend (after T2–T3)
- [ ] CI green; production migration 0007 runs after merge

### Phase 3: App

## Task 4: App: game-day screen and day PIN
**Description:** `GameDayApi` + ViewModel. On the game detail: "Spieltag" button from the game's day (Vorstand always), Vorstand "Tages-PIN festlegen" dialog. Game-day screen: header tile for everyone; "Ausgabe verwalten" opens the PIN dialog (wrong/locked messages); after unlock (or as Vorstand) one tile per borrower with reserved / handed-out items, fee and "bezahlt" state (read-only in this task).
**Acceptance criteria:**
- [ ] Member without PIN sees only the header; after the right PIN sees borrower tiles; wrong PIN shows the error
- [ ] Vorstand sets the PIN and sees borrowers without entering it; closed game day shows "abgeschlossen"; "PIN festgelegt von <Name>, <Zeit>" shown to Vorstand and helpers
- [ ] Fits the 320 dp CI emulator; screenshot of header + borrower tiles
**Verification:** CI build + ui-tests
**Dependencies:** T2 · **Files:** `feature/gameday/GameDayApi.kt`, `GameDayViewModel.kt`, `GameDayScreen.kt`, `PinDialog.kt`, `GameDetailScreen.kt`, navigation, `strings.xml`, tests
**Size:** M

## Task 5: App: hand-out, paid tick, return and close
**Description:** Tapping a borrower tile opens their sheet: hand out reserved items (quantity pre-filled, can lower), "Weitere Ausrüstung" picker for extra gear (also to add a signed-up member as borrower), undo via ⋮, "bezahlt" checkbox, return dialog with Zurück / Reparatur / Verloren (sum check), "Spieltag abschließen" with confirmation (disabled with a hint while gear is out).
**Acceptance criteria:**
- [ ] Hand-out (reserved and extra), paid tick, return with a repair and a loss update the tiles
- [ ] Return refuses a wrong sum before sending; close is blocked while gear is out and works after
- [ ] Screenshots of the hand-out and return dialogs
**Verification:** CI build + ui-tests
**Dependencies:** T3, T4 · **Files:** `feature/gameday/HandOutDialog.kt`, `ReturnDialog.kt`, `GameDayScreen.kt`, `GameDayViewModel.kt`, `strings.xml`, tests
**Size:** M

### Checkpoint: Complete (after T5)
- [ ] All CI green; Benji's phone check with a test game (set PIN, hand out, return, close); spec status DONE

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Counters drift (hand-out vs. Vorstand move at the same time) | Wrong stock | Every change through `withLockedItem`; integration tests check counters after each step |
| PIN guessing | Strangers see borrowers | argon2 hash, 5 tries then 15 min lock per member, PIN dies on close |
| Timezone edge for "day after the game" | PIN closes too early/late | One `isClosed` helper in Europe/Vienna, unit tests around midnight and DST |
| No-signal at the field | Hand-outs fail | Clear error snackbar and retry; offline mode is out of scope |
| Game-day sheet too big for the 320 dp emulator | Flaky UI tests | Scrollable sheet, tests scroll to nodes, keep files under ~250 lines |

## Open Questions

None.
