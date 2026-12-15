# Spec: game day with hand-outs and returns (Spieltag / Ausgabe)

Status: BUILT (in production; phone check pending). APPROVED 2026-12-12 via Benji's answers (see "Decisions" at the end)
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), module `inventory`, decisions 15, 17 and 20. Builds on [SPEC-inventory](SPEC-inventory.md) (stock list), [SPEC-reservations](SPEC-reservations.md) (reservations per game) and [SPEC-calendar](SPEC-calendar.md) (games, sign-ups). All three are done.

## Objective

On the game day, the gear that members reserved is handed out at the field and taken back in the evening. The app records who has what, so nothing gets lost unnoticed: units that come back broken go to "Intern" for repair, lost units leave the stock. Any member the Vorstand trusts with the day PIN can do this at the counter, so the Vorstand doesn't have to stand there all day.

### User stories

1. As **Vorstand**, I set a **day PIN** (4 to 6 digits) for a game on its detail and tell it to the helpers at the field. The PIN works as soon as it's set, until the game day is closed. The app records **who set the PIN and when** and shows it on the game day ("PIN festgelegt von Benji, 12.12. 16:04"; Benji, 2026-12-12).
2. As **any member**, I see a **"Spieltag"** button on a game from the day of the game until it is closed. It opens the game-day screen with a **header**: field, date and time, price, number signed up (decision 20).
3. As a **helper** (any member), I tap **"Ausgabe verwalten"** and enter the day PIN once. From then on I see **one tile per borrower**: every signed-up member with reservations for this game, with what they reserved and what they already have.
4. As a helper, I tap a borrower's tile and **hand out** their gear: per reserved item, the quantity is pre-filled with the reserved quantity and I can lower it (e.g. one mask fewer). The lending fee for what was handed out is shown ("Leihgebühr 30 €"). I can also hand out gear the borrower **didn't reserve**, if units are free, and I can add any signed-up member as a borrower this way.
5. As a helper, I tick **"bezahlt"** on a borrower's tile when they paid the lending fee in cash. The tick is kept for the later finance tracking.
6. As a helper, I tap the tile again in the evening and record the **return** per handed-out item with three fields: **Zurück** (pre-filled with the lent quantity), **Reparatur** and **Verloren**. The three together must equal the lent quantity.
7. As a helper, I can **undo a hand-out** that was recorded by mistake, as long as it hasn't been returned.
8. As a helper, I press **"Spieltag abschließen"** once every hand-out has been returned. The day PIN stops working and the game day is read-only.
9. As **Vorstand**, I can do all of this without the PIN, also before or after the game day, and I can see a closed game day.
10. As **any member** without the PIN, I only see the header; I never see who borrowed what.

### Rules

- **Stock movements** (decision 17, data model of SPEC-inventory):
  - Hand-out: `qty_in_stock − n`, `qty_deducted + n` (the unit is "Ausgegeben").
  - Return: Zurück → `qty_in_stock`, Reparatur → `qty_internal`, Verloren → removed (`qty_deducted − n`, the total shrinks).
  - Undo hand-out: back to `qty_in_stock`.
  - Every movement runs in one transaction that locks the item row, like reservations.
- **Hand-out** (Vorstand or day PIN only, decision 2):
  - against a reservation: up to the reserved quantity;
  - without a reservation: any signed-up member, any reservable item (In Stock, not archived, active category), up to the units that are free for this game (`qty_in_stock` minus reservations for this game that aren't handed out yet);
  - never more than `qty_in_stock`.
- **Return sums**: Zurück + Reparatur + Verloren = lent quantity, each ≥ 0. A return can't be changed afterwards (the Vorstand fixes mistakes in Bestand with move/adjust).
- **Last unit lost**: if losses take an item's total to 0, the item is archived automatically (the total ≥ 1 rule of SPEC-inventory is relaxed for archived items).
- **Day PIN**:
  - Only the Vorstand sets or changes it. Stored as a hash, never shown again after saving.
  - Who set it (member name) and when is stored with every change and shown to the Vorstand and helpers with access.
  - Entering the right PIN unlocks the game day for that member until it is closed (no re-entry on every screen).
  - 5 wrong tries lock that member out of this game day for 15 minutes.
  - A PIN works from the moment it is set until the game day is **closed**: by "Spieltag abschließen", or **automatically at the end of the day after the game** (Vienna time, decision 3). After the automatic close, open hand-outs stay open and only the Vorstand can record their return.
- **Close** by button: only when no hand-out is open. Reservations that were never picked up don't block closing; they show as "nicht abgeholt". Closing ends the PIN (decision 17 assumption). Only the Vorstand can reopen a closed game day.
- **Privacy**: borrower names and lendings only go to the Vorstand and to members who unlocked the game day (as in the calendar, members don't see other names).
- **Fees**: per item line, quantity × lending price, where the quantity is the reservation, or more if more was handed out (changed 2026-12-12: reserved gear is owed even before it is handed out). Paid in cash at the field; a helper ticks **"bezahlt"** per item line, or all lines at once with **"Alles bezahlt"**, stored with quantity, amount, who ticked and when, for the later `finances` module (decision 4). A paid line opens again if more of it is handed out. A tick can be removed again until the game day is closed.
- **Borrowers** are signed-up members for now; guests (Gast role, capability map 23) become borrowers later (decision 1).

### Also in scope: reservation confirmation (Benji, 2026-12-12)

From the UI polish to-do: tapping **"Ausrüstung reservieren"** first shows a dialog. The member confirms that the reserved amount is paid on game day, and that the reservation must be cancelled before the sign-up deadline (date shown) if they no longer want it. Only "Bestätigen" opens the picker. App only.

## Tech Stack

As before; no new dependencies. PIN hashing uses the same password hashing the backend already has for accounts.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/gameday/` (routes, service), migration `0007_game_day.sql`, tests in `backend/tests/gameday/`
- `android/.../feature/gameday/`: `GameDayScreen` (header + borrower tiles), `PinDialog`, `HandOutDialog`, `ReturnDialog`, ViewModel, `GameDayApi`; "Spieltag" button and Vorstand "Tages-PIN" on the game detail; confirmation dialog in the reservation section

### Permissions

No new role permission. Access to borrower data and hand-outs = `inventory.write` (Vorstand) **or** an unlocked game day for that member. The header uses `calendar.read`.

### Data model

```
game_days         game_id PK FK games (cascade), pin_hash text NULL, pin_set_by FK members (set null),
                  pin_set_at timestamptz NULL, closed_at timestamptz NULL, closed_by FK members (set null),
                  reopened_at timestamptz NULL
game_day_access   game_id FK game_days (cascade), member_id FK members (cascade), granted_at,
                  failed_tries int NOT NULL default 0, locked_until timestamptz NULL, PK (game_id, member_id)
inventory_lendings id uuid PK, game_id FK games (restrict), member_id FK members (restrict),
                  item_id FK inventory_items (restrict), reservation_id FK inventory_reservations (set null),
                  quantity int NOT NULL CHECK (>= 1), handed_out_by FK members (set null), handed_out_at,
                  returned_qty int NULL, repair_qty int NULL, lost_qty int NULL,
                  returned_by FK members (set null), returned_at timestamptz NULL,
                  CHECK (returned_at IS NULL OR returned_qty + repair_qty + lost_qty = quantity)
game_day_payments game_id FK games (restrict), member_id FK members (restrict), amount_cents int NOT NULL,
                  marked_by FK members (set null), marked_at, PK (game_id, member_id)
```

A game day counts as closed when `closed_at` is set **or** the end of the day after the game (Vienna) has passed (after a reopen: the end of the day after the reopen); no scheduled job is needed.

`game_day_access` keeps both the unlock and the wrong-try counter (`granted_at` is NULL until the right PIN). The "used" check of SPEC-inventory (delete only items never used) also looks at `inventory_lendings`.

### API (prefix `/api/v1`)

| Method & path | Access | Purpose |
|---|---|---|
| `GET /gameday/games/{gameId}` | `calendar.read` | header, `isGameDay`, `closed`, `pinSet`, `pinSetBy` (name) and `pinSetAt` (with access), `unlocked`; with access also `borrowers` (member, reservations, lendings, fee) |
| `PUT /gameday/games/{gameId}/pin` | `inventory.write` | `{pin}` set or change the day PIN |
| `POST /gameday/games/{gameId}/unlock` | `calendar.read` | `{pin}` unlock for me; wrong → 403 `PIN_WRONG`, locked → 429 `PIN_LOCKED` |
| `POST /gameday/games/{gameId}/handouts` | game-day access | `{memberId, itemId, quantity}` hand out |
| `DELETE /gameday/lendings/{id}` | game-day access | undo a hand-out that isn't returned |
| `POST /gameday/lendings/{id}/return` | game-day access | `{returned, repair, lost}` |
| `PUT`/`DELETE /gameday/games/{gameId}/payments/{memberId}` | game-day access | tick / untick "bezahlt" for all of a borrower's lines ("Alles bezahlt") |
| `PUT`/`DELETE /gameday/games/{gameId}/payments/{memberId}/items/{itemId}` | game-day access | tick / untick "bezahlt" for one item line |
| `POST /gameday/games/{gameId}/close` | game-day access | close; open hand-outs → 409 `HANDOUTS_OPEN` |
| `POST /gameday/games/{gameId}/reopen` | `inventory.write` | reopen a closed game day |

Other new error codes: `NOT_GAME_DAY` (before the game's day, for members), `GAME_DAY_CLOSED`, `NOT_RESERVED` (more than reserved), `NOT_ENOUGH_IN_STOCK`, `RETURN_SUM_MISMATCH`, `ALREADY_RETURNED`.

## Testing Strategy

- **Permission matrix**: every endpoint × Mitglied / Mitglied with PIN / Kassenwart / Vorstand; members without PIN never get borrower names.
- **Backend integration**: PIN set/unlock/wrong tries/lock-out/after manual and automatic close; hand-out limited to reservation and stock; hand-out without reservation limited to free units; paid tick and untick; counters after hand-out, undo and return (Zurück/Reparatur/Verloren); return sum mismatch; last unit lost archives the item; close blocked by open hand-outs, allowed with "nicht abgeholt"; reopen; parallel hand-outs of the last unit.
- **Android unit**: fee totals, return field defaults and sum check.
- **Android UI**: Vorstand sets PIN; member enters PIN, hands out (reserved and extra gear), ticks "bezahlt", returns with a repair and a loss, closes; member without PIN sees only the header; reservation confirmation dialog (confirm opens the picker, cancel doesn't). Fits the 320 dp CI emulator.
- **Screenshots**: game-day header, borrower tiles, hand-out and return dialogs.

## Boundaries

- **Always:** stock movements on the server in one transaction; German strings; tile style; PIN only as a hash.
- **Ask first:** collecting fees in the app (beyond the tick); people registered on the web as borrowers.
- **Never:** let counters go negative; show borrowers to members without the PIN; store or log the PIN in plain text.

## Success Criteria

1. The Vorstand sets a day PIN; a member with the PIN hands out reserved gear and takes it back with Zurück / Reparatur / Verloren, and the stock counters match afterwards.
2. "Spieltag abschließen" only works when nothing is still out, and ends the PIN.
3. Members without the PIN only see the header.
4. Reserving gear first asks for the payment and cancellation confirmation.
5. All tests pass in CI; screenshots show the new screens.

## Decisions (Benji, 2026-12-12)

1. **Borrowers**: signed-up members for now; the Gast role gets this later.
2. **Gear without a reservation**: can be handed out, but only by the Vorstand or someone with the day PIN.
3. **PIN validity**: as long as the game day isn't closed, either by the button or automatically from the day after the game.
4. **Fees**: a "bezahlt" tick per borrower when they paid, kept for the later finance tracking.
5. **Reopen**: Vorstand only.

## Open Questions

None.
