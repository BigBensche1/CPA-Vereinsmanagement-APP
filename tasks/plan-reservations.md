# Implementation Plan: inventory reservations

Spec: [docs/specs/SPEC-reservations.md](../docs/specs/SPEC-reservations.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: APPROVED by Benji 2026-12-11. Tracker: `tasks/todo-reservations.md`.

## Overview

Members reserve In-Stock gear for an upcoming game (for themselves and their guests), see the free quantity for that game, and change or cancel until the sign-up deadline. The Vorstand sees a packing list per game and manages everyone's reservations. Backend first (member reservations, then Vorstand and stock guards), then the app in two vertical slices: the member flow and the Vorstand packing list.

## Architecture Decisions

- **Availability is computed, never stored**: free for game G = `qty_in_stock − SUM(reservations for G)`. Item counters (`qty_reserved` etc.) are not touched by reserving; the game-day spec moves units at hand-out.
- **One transaction with a row lock** (`SELECT … FOR UPDATE` on the item, reusing `withLockedItem` from `inventory/service.ts`) for every reservation write and for move/adjust, so reservations and stock changes can't race each other.
- **Upsert on `(game_id, item_id, member_id)`**: `PUT /inventory/reservations` creates or changes; quantity 0 is not allowed (cancel uses DELETE).
- **Game rules live in one helper** (`assertReservable(game, actor)`): game exists, not cancelled, not started, deadline not passed; the Vorstand (`inventory.write`) skips the deadline/started check.
- **Sign-up check reuses the calendar service**; "Anmelden und reservieren" is two calls in the app (sign-up, then reserve), so the server stays simple. Cancelling a sign-up deletes that member's reservations for the game in the same transaction.
- **New permission `inventory.reserve`** for all roles in `permissions.ts`; packing list and other members' reservations use `inventory.write`.
- **Migration `0006_reservations`**; the item delete "used" check also counts reservations.
- **One PR per task**, stacked, merged on Benji's "merge".

## Dependency graph

```
T1 Member reservations API ── T2 Vorstand API + stock guards + sign-up cascade
T1 ── T3 App: reserve dialog + Meine Reservierungen
T2 + T3 ── T4 App: Vorstand packing list
```

## Task List

### Phase 1: Backend

## Task 1: Member reservations API and migration
**Description:** Migration `0006_reservations` with `inventory_reservations`; permission `inventory.reserve` for all roles. Routes `GET /inventory/games/{id}/availability` (all items for one game; replaces the per-item route, 2026-12-11), `GET /inventory/reservations/mine`, `PUT /inventory/reservations`, `DELETE /inventory/reservations/{id}` (own only).
**Acceptance criteria:**
- [ ] Availability per upcoming game; a reservation for game B doesn't reduce game A; over-reserving → `NOT_ENOUGH_AVAILABLE`; two parallel requests for the last unit → one 200, one 409
- [ ] `RESERVATION_CLOSED` (deadline, started, cancelled), `ITEM_NOT_RESERVABLE` (archived, inactive category), `NOT_SIGNED_UP`; reserving again changes the quantity
- [ ] "mine" groups by game with lending totals; members never see other members; matrix test covers all new routes
**Verification:** `pnpm lint && pnpm typecheck && pnpm test`
**Dependencies:** None · **Files:** `db/schema.ts`, migration, `permissions.ts`, `inventory/reservations.ts`, `inventory/service.ts`, `create-app.ts`, tests
**Size:** M

## Task 2: Vorstand reservations, packing list and stock guards
**Description:** `memberId` on PUT and deleting any reservation for `inventory.write` (also after the deadline); `GET /inventory/games/{gameId}/reservations` (totals per item and per member); move/adjust refuse to drop In Stock below the highest per-game reservation (`ITEM_RESERVED` with the game); item delete counts reservations as "used"; cancelling a sign-up deletes that member's reservations for the game.
**Acceptance criteria:**
- [ ] Vorstand reserves for a member after the deadline; Mitglied gets 403 with `memberId` of someone else
- [ ] Packing list sums per item and lists members; move/write-off below reserved → 409 `ITEM_RESERVED`; reserved item delete → `ITEM_IN_USE`
- [ ] Sign-up cancel removes that game's reservations, others stay
**Verification:** `pnpm test` · matrix test
**Dependencies:** T1 · **Files:** `inventory/reservations.ts`, `inventory/items.ts`, `inventory/service.ts`, `calendar/signups.ts`, tests
**Size:** M

### Checkpoint: Backend (after T1–T2)
- [ ] CI green; production migration runs after merge

### Phase 2: App

## Task 3: App: reserve dialog and "Meine Reservierungen"
**Description:** `InventoryApi` additions. On the game detail (once signed up), a "Ausrüstung" tile lists my reservations for the game and "Ausrüstung reservieren" opens a dialog: item picker with free units for that game, quantity stepper limited to free units, lending total (changed 2026-12-11: reserving starts from the game, not the item). "Meine Reservierungen" from the stock list: tiles per game with items, quantities and "Leihgebühr 30 €, zahlbar am Spieltag"; change quantity and cancel until the deadline.
**Acceptance criteria:**
- [ ] Unit tests for price totals and grouping; server errors in German
- [ ] UI test: Mitglied reserves from item detail, sees it under "Meine Reservierungen", changes and cancels it; fits the 320 dp emulator
- [ ] Screenshots of the dialog and "Meine Reservierungen"
**Verification:** CI build, unit and UI tests, screenshots
**Dependencies:** T1 · **Files:** `InventoryApi.kt`, `feature/inventory/*` (ReserveDialog, MyReservations*), `AppRoot.kt`, strings, tests
**Size:** M

## Task 4: App: Vorstand packing list
**Description:** For `inventory.write`: "Reservierungen" in the stock list opens a game picker, then the packing list per game (totals per item, expandable names) with add (member + item + quantity), change and cancel for any member.
**Acceptance criteria:**
- [ ] UI test with fake API: Vorstand opens a game's packing list, adds a reservation for a member and cancels one; Mitglied has no entry
- [ ] Sign-up cancel dialog in the calendar warns that reservations are cancelled too
- [ ] Screenshot of the packing list
**Verification:** CI unit and UI tests, screenshots
**Dependencies:** T2, T3 · **Files:** `feature/inventory/*` (GameReservations*), `feature/calendar/*` (cancel dialog text), `AppRoot.kt`, strings, tests
**Size:** M

### Checkpoint: reservations complete
- [ ] All CI green, Benji's phone check, spec status DONE

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Two members get the last unit | Over-booked game | Row lock on the item + parallel test |
| Vorstand shrinks stock below reservations | Promised gear missing | `ITEM_RESERVED` guard in move/adjust, same lock |
| Deadline checked with wrong time zone | Reservations close too early/late | Compare timestamps in UTC on the server, reuse the calendar's deadline logic |
| Vercel previews still fail (Neon branch limit) | Red preview checks | Not code-related; GitHub Actions CI is the verifying check |

## Open Questions
None.
