# Spec: game fee on the game day, borrower tile colours, closed marker, multi-item reservation

Status: BUILT (in production; phone check pending). APPROVED 2026-12-13 via Benji's answers (see "Decisions" at the end; his decisions from 2026-12-12 are built in)
Builds on [SPEC-game-day](SPEC-game-day.md) and [SPEC-reservations](SPEC-reservations.md). Follow-ups from `tasks/todo-game-day.md` and `tasks/todo-reservations.md`.

## Objective

Four improvements Benji asked for after testing the game day:

1. **Game fee on the hand-out page.** Everyone signed up for the game pays the game price at the field, so every signed-up member gets a tile, also without gear. The amount is game price × (1 + guests) plus the lending fees. "bezahlt" covers it.
2. **Smaller borrower tiles with a colour.** At least 3 tiles per row, each showing the state at a glance.
3. **Closed marker.** When a game day was closed with the button, show who closed it and when, on the game-day screen and on the game in the Spielkalender.
4. **Reserve several items at once.** The "Ausrüstung reservieren" pop-up lists the items with − / + buttons next to each one. Tapping an item shows its details in a small pop-up.

### User stories

1. As a **helper**, I see a tile for every signed-up member. A member without gear has a tile that shows only the game fee.
2. As a helper, I open a tile and see a **"Spielgebühr"** line at the top, e.g. "3× 15 € (1 + 2 Gäste) · 45 €", with its own "bezahlt" checkbox, then the gear lines. **"Alles bezahlt"** ticks the game fee and all gear lines.
3. As a helper, I see the tiles **3 per row** on a phone (320 dp and wider), each with the member's name, the total and a coloured status bar:
   - **red** "offen": something is unpaid, or everything is paid but reserved gear hasn't been handed out yet;
   - **orange** "ausgegeben": everything is paid and gear is out;
   - **green** "fertig": everything is paid and all gear is back, or the member reserved no gear.
   The colour always comes with the word, so it doesn't depend on colour alone.
4. As **any member**, I see "Abgeschlossen von Benji, 13.12. 18:30" on a game day that was closed with the button. In the Spielkalender, such a game has an "Abgeschlossen" marker. A game day that closed automatically at the end of the next day just shows "Abgeschlossen".
5. As a **member**, I tap "Ausrüstung reservieren", confirm the fee notice as today, and see all reservable items grouped by category (category chips stay). Each row has the item and **− quantity +** buttons (0 to what's free). My existing reservations are filled in. Below the list I see the total lending fee. **Speichern** saves all rows in one go. Setting a row to 0 cancels that reservation.
6. As a member, I tap an item's name in that list and a small pop-up shows its details: category, item no., joule (weapons), value, lending price and how many are free for this game.
7. As **Vorstand**, I use the same pop-up when I reserve for a member from the packing list. *(Later: the batch API already takes `memberId`, but the dialog needs the member's own reservations and free units, which the availability call only gives for the caller. Until then the packing list keeps its one-item dialog.)*

### Rules

- **Game fee line**: only when the game has a price (> 0). Persons = 1 + the member's guests at the time of viewing. Owed = persons × game price.
  - Ticking stores persons and amount (like gear lines). If guests change after the tick, the line opens again when the paid persons no longer cover the owed persons.
  - Signed-up members without gear and without a game price don't get a tile (nothing to pay, nothing to hand out).
- **"Alles bezahlt"** ticks the game fee line and every gear line.
- **Tile colour** uses the rules in story 3. Reserved but never picked up gear keeps a tile red. The Vorstand can remove such a reservation on the game day, then the tile follows the rest.
- **Closed marker**: only for `closed_at` set by the button (manual). After a reopen the marker disappears.
- **Multi-item save** is all-or-nothing: if one row fails (not enough free, deadline passed, not signed up), nothing is saved and the error names the item.
- Same limits as today: up to the free units per game, until the sign-up deadline (the Vorstand any time), sign-up required.

## Tech Stack

As before; no new dependencies.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- Backend: `src/gameday/` (game fee line, close info), `src/calendar/` (closed marker on games), `src/inventory/reservations*.ts` (batch save), migration `0010_game_fee_payments.sql`, tests next to the existing ones.
- Android: `feature/gameday/` (tile grid, status colours, game fee line), `feature/calendar/` (marker), `feature/inventory/ReserveUi.kt` split into the multi-item dialog and an item info pop-up.

### Data model

```
game_day_game_payments  game_id FK games (restrict), member_id FK members (restrict),
                        persons int NOT NULL CHECK (>= 1), amount_cents int NOT NULL CHECK (>= 0),
                        marked_by FK members (set null), marked_at, PK (game_id, member_id)
```

### API changes (prefix `/api/v1`)

| Method & path | Change |
|---|---|
| `GET /gameday/games/{gameId}` | borrowers include every signed-up member with something to pay; each borrower gets `gameFee` `{persons, priceCents, feeCents, paid}` (or null) and `status` (`open` / `out` / `done`); `feeCents` = game fee + gear; the header `game` carries `gameDayClosed` (below) |
| `PUT`/`DELETE /gameday/games/{gameId}/payments/{memberId}/game` | new: tick / untick the game fee line |
| `PUT`/`DELETE /gameday/games/{gameId}/payments/{memberId}` | "Alles bezahlt" now includes the game fee line |
| `GET /calendar/games`, `GET /calendar/games/{id}` | new field `gameDayClosed` `{by, at}` or null (manual close only) |
| `PUT /inventory/games/{gameId}/reservations` | new: `{lines: [{itemId, quantity}], memberId?}`; quantity 0 removes; one transaction; returns my reservations for the game |

## Testing Strategy

- **Backend**: game fee owed and paid with guests, guests changed after the tick reopens the line, member without gear gets a tile, no tile without price and gear; status open/out/done for each case in story 3; closed marker after manual close, gone after reopen, absent after auto close; batch save happy path, 0 removes, one failing row saves nothing, parallel batch for the last unit; matrix test for the new routes.
- **Android unit**: status colour and label per state, totals.
- **Android UI**: 3 tiles per row at 320 dp, colour label shown; game fee line tick and "Alles bezahlt"; marker on calendar tile and game-day header; multi-item dialog: set quantities in two rows with +, save sends both, row set to 0 sends 0, tap item opens info pop-up.
- **Screenshots**: tile grid, borrower dialog with game fee, reserve dialog, item info pop-up, calendar with marker.

## Boundaries

- **Always:** server decides fees and status; colour plus word; German strings; tile style; fits the 320 dp emulator.
- **Ask first:** collecting money in the app (the tick stays a record).
- **Never:** show borrowers or amounts to members without the PIN.

## Success Criteria

1. A signed-up member with 2 guests and no gear has a tile "45 €" (price 15 €), red until the game fee is ticked, then green.
2. A member with paid gear still out shows orange; after the return, green.
3. Tiles show 3 per row on the CI emulator.
4. After "Spieltag abschließen" by Benji, the game-day screen and the Spielkalender show the marker with his name and the time.
5. A member reserves two different items in one save; setting one to 0 later cancels it.
6. All tests pass in CI; screenshots show the new screens.

## Decisions (Benji, 2026-12-13)

1. Tapping an item in the reserve list opens a **small pop-up** with its details.
2. The quantity is set with **− / +** on each item row (no typing field).
