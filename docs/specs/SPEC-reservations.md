# Spec: equipment reservations (Reservierungen)

Status: DRAFT, waiting for Benji's answers to the open questions
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), module `inventory`, decision 16. Builds on [SPEC-inventory](SPEC-inventory.md) (stock list, done) and [SPEC-calendar](SPEC-calendar.md) (games, done). The game day with hand-outs and returns (decisions 17, 20) is the next, separate spec and builds on this one.

## Objective

Members who need gear for a game (e.g. a rental gun and a mask for themselves or a guest) reserve it in the app beforehand, instead of asking the Vorstand by phone. The Vorstand sees per game what has to be packed, and nobody reserves more units than the Verein has.

### User stories

1. As **any member**, on an item in the stock list I tap **"Reservieren"**, pick an upcoming **game** and a **quantity**, and see right away how many units are still free **for that game** (question 1).
2. As **any member**, I see **"Meine Reservierungen"** in Bestand: per game the items and quantities I reserved, and the lending price total ("Leihgebühr 30 €, zahlbar am Spieltag", question 3).
3. As **any member**, I change the quantity or **cancel** a reservation until the game's sign-up deadline (question 5).
4. As **any member**, I can reserve gear for my **guests** too; it's simply counted on my reservation (question 7).
5. As **Vorstand**, I open **"Reservierungen"** in Bestand, pick a game and see the **packing list**: all reserved items with total quantities, and who reserved what. I can add, change or cancel reservations for any member, also after the deadline.
6. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Always tied to a game** (decision 16): only games that haven't started, aren't cancelled, and whose sign-up deadline hasn't passed (members; the Vorstand can always).
- **Availability per game** (question 1, recommended): free for game G = `qty_in_stock − all reservations for G`. A reservation for a game next month doesn't block the item for this Saturday. The item counters (In Stock / Internal) don't change when reserving; the game-day spec moves units to Deducted at hand-out.
- **Only In-Stock units** can be reserved; Internal units, archived items and items in inactive categories can't.
- **No double-booking**: reserving locks the item row and checks the free quantity in one transaction; two members can't get the last unit.
- **One reservation per member, game and item**; reserving the same item again changes the quantity.
- **Sign-up** (question 4, recommended): reserving needs a sign-up for the game; if I'm not signed up yet, the app offers "Anmelden und reservieren" in one step. Cancelling my sign-up cancels my reservations for that game (after a confirmation).
- **When stock shrinks** (Vorstand moves units to Internal or writes them off) below what's reserved for a game, the server refuses the change with `ITEM_RESERVED` and says for which game, so the Vorstand cancels or shifts reservations first.
- **Lending price**: shown per reservation and as a total (quantity × lending price per game day). No payment in the app; that comes with `finances` (question 3).
- Members see only **their own** reservations and the free quantities, never other members' names (as in the calendar).

## Tech Stack

As before; no new dependencies.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/inventory/reservations.ts` (+ rules in `service.ts`), migration `0007_reservations.sql`, tests in `backend/tests/inventory/reservations.test.ts`
- `android/.../feature/inventory/` – `ReserveDialog`, `MyReservationsScreen`, `GameReservationsScreen` (Vorstand), ViewModels, `InventoryApi` additions

### Permissions

New: `inventory.reserve` (all members) for own reservations. The Vorstand uses the existing `inventory.write` for everyone's reservations and the packing list.

### Data model

```
inventory_reservations  id uuid PK, game_id FK games (cascade), item_id FK inventory_items (restrict),
                        member_id FK members (cascade), quantity int NOT NULL CHECK (1..9999),
                        created_by FK members (set null), created_at, updated_at,
                        UNIQUE (game_id, item_id, member_id)
```

Later the game-day spec adds hand-out and return data per reservation. The "used" check of SPEC-inventory (delete only items never reserved) then also looks at this table.

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /inventory/items/{id}/availability` | `inventory.read` | free quantity per upcoming game for this item |
| `GET /inventory/reservations/mine` | `inventory.reserve` | my reservations, grouped by game, with price totals |
| `PUT /inventory/reservations` | `inventory.reserve` | `{gameId, itemId, quantity, memberId?}`: create or change (memberId only with `inventory.write`) |
| `DELETE /inventory/reservations/{id}` | `inventory.reserve` | cancel my own (Vorstand: any) |
| `GET /inventory/games/{gameId}/reservations` | `inventory.write` | packing list: totals per item and per member |

New error codes: `NOT_ENOUGH_AVAILABLE` (more than free for that game), `RESERVATION_CLOSED` (deadline passed, game started or cancelled), `ITEM_NOT_RESERVABLE` (archived or inactive category), `NOT_SIGNED_UP`, `ITEM_RESERVED` (stock change below reserved quantity).

## Testing Strategy

- **Permission matrix**: every new endpoint × role combination.
- **Backend integration**: availability per game (reservation for game B doesn't reduce game A); last unit with two parallel requests → one 200, one 409; deadline, started and cancelled games; archived/inactive items; change quantity; cancel; cancelling the sign-up cancels reservations; Vorstand move/write-off blocked by `ITEM_RESERVED`; members never see other names.
- **Android unit**: price totals, grouping by game.
- **Android UI**: Mitglied reserves from item detail (game picker, quantity limited to free units), sees and cancels it under "Meine Reservierungen"; Vorstand sees the packing list. Fits the 320 dp CI emulator.
- **Screenshots**: reserve dialog, my reservations, packing list.

## Boundaries

- **Always:** availability checked on the server in one transaction; German strings; tile style.
- **Ask first:** collecting lending fees in the app; limits per member; showing reservations on the Spielkalender.
- **Never:** reserve Internal or archived units; let quantities go negative; show other members' names to members.

## Success Criteria

1. Members reserve In-Stock items for an upcoming game from the stock list, see the free quantity for that game, and change or cancel until the deadline.
2. The Vorstand sees a packing list per game and manages everyone's reservations.
3. No game is ever over-booked (parallel test); stock changes can't drop below what's reserved.
4. All tests pass in CI; screenshots show the new screens.

## Open Questions

1. **Availability per game or global?** Recommended: per game (a gun reserved for next month is still free this Saturday). The alternative, decision 15 taken literally, moves units to "Reserved" for all games until the game day.
2. **Approval**: reservations count immediately, with no approval by the Vorstand (the Vorstand can cancel any)? (I assume yes.)
3. **Lending fee**: only shown ("zahlbar am Spieltag") and collected outside the app for now, booked later via finances? (I assume yes.)
4. **Sign-up required**: must a member be signed up for the game to reserve gear, with "Anmelden und reservieren" in one step? (I assume yes.)
5. **Deadline**: reservations can be made, changed and cancelled until the game's sign-up deadline (or its start)? (I assume yes.)
6. **Limits**: any maximum per member (e.g. at most 2 guns)? (I assume none beyond what's free.)
7. **Guests**: members can reserve gear for their guests on their own reservation? (I assume yes.)
