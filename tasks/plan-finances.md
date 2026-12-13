# Implementation Plan: Finanzen

Spec: [docs/specs/SPEC-finances.md](../docs/specs/SPEC-finances.md)
Status: DRAFT 2026-12-13, awaiting Benji's approval. Tracker: `tasks/todo-finances.md`.

## Overview

Three backend slices (categories, bookings + balances, game-day suggestions), then three app slices in the same order. Each slice is one stacked PR on top of the spec PR, merged on Benji's "merge", strictly one at a time. Migration `0012_finances` is the only schema change (in T1, with all tables, so later slices need no migration).

## Architecture Decisions

- **One bookings table** with `kind` INCOME / EXPENSE / TRANSFER / OPENING. A transfer is one row with `account` and `to_account`, so it can never be half-booked. Balances are computed in SQL from non-cancelled rows; nothing is stored, so a Storno is just setting `cancelled_at/by`.
- **Accounts** are a Postgres enum (`VEREINSKONTO`, `BARKASSE`), not a table: there are exactly two and the app shows them as fixed tiles.
- **Categories** copy the Bestand pattern (`src/inventory/categories.ts` and `CategoriesScreen.kt`): list with sort order, add, rename, reorder, deactivate, delete only when unused. `system_key` marks "Spielgebühr" and "Leihgebühr" so the game-day booking finds them after a rename, and blocks deleting them.
- **Game-day suggestions** sum `game_day_game_payments.amount_cents` and `game_day_item_payments.amount_cents` per game whose day is closed (`isClosed` from `src/gameday/service.ts`) and that has no non-cancelled game-day booking. A partial unique index on `(game_id, category_id) WHERE cancelled_at IS NULL` stops double booking even with two taps at once.
- **Permissions** already exist: `finance.write` (Kassenwart only) and `finance.read` (Kassenwart, Vorstand). The home tile "Finanzen" already points to `finance.read`; it becomes live.
- **App**: `feature/finances/` with `FinancesScreen` (balance tiles + filter chips + list), `BookingFormScreen` (income/expense/transfer/opening), `FinanceCategoriesScreen`, and a suggestion tile on the overview. Amounts typed as euro text and parsed to cents with the existing money helpers.

## Dependency graph

```
T1 Categories + schema (0012) ── T2 Bookings + balances ── T3 Game-day suggestions
        │                                 │                         │
T6 App: categories screen      T4 App: overview (read)    T5 App: booking form, Storno, suggestion tile
```

Stack order: T1 → T2 → T3 → T4 → T5 → T6.

## Task List

### Phase 1: Backend

## Task 1: Schema and categories API (M)

**Description:** Migration 0012 with all finance tables and seeded categories; category endpoints like Bestand.

**Acceptance criteria:**
- [ ] Migration creates `finance_categories`, `finance_bookings`, the account enum and the partial unique index; seeds the 5 income and 6 expense categories with `system_key` on Spielgebühr/Leihgebühr.
- [ ] `GET /finances/categories` (finance.read, `all=true` incl. inactive), `POST`/`PATCH`/`DELETE` (finance.write): rename, reorder, deactivate, delete only unused and non-system; duplicate name per type → 409.
- [ ] Matrix test: Kassenwart writes, Vorstand reads only (403 on writes), Mitglied 403.

**Verification:** `pnpm lint && pnpm typecheck && pnpm test` (local Postgres, migration applied)
**Dependencies:** spec PR
**Files likely touched:** `backend/src/db/schema.ts`, `backend/src/db/migrations/0012_finances.sql`, `backend/src/finances/categories.ts`, `backend/src/create-app.ts`, `backend/tests/finances/categories.test.ts`, `backend/tests/matrix.test.ts`
**Size:** M

## Task 2: Bookings, Storno and balances API (M)

**Description:** Book income, expense, transfer and opening balance; cancel; list with filters; summary with both balances and filter sums.

**Acceptance criteria:**
- [ ] `POST /finances/bookings` validates kind-specific fields (category of the right type and active; transfer needs two different accounts; no future date; amount 1…99 999 999 cents).
- [ ] `POST /finances/bookings/{id}/cancel` sets who/when; cancelling twice → 409; cancelled rows stay in the list and don't count.
- [ ] `GET /finances/summary` returns both balances (may be negative) and income/expense sums for the given filter; `GET /finances/bookings` filters by account, kind, category and month, newest first.

**Verification:** `pnpm lint && pnpm typecheck && pnpm test`
**Dependencies:** T1
**Files likely touched:** `backend/src/finances/bookings.ts`, `backend/src/finances/service.ts`, `backend/tests/finances/bookings.test.ts`, matrix
**Size:** M

## Task 3: Game-day suggestions API (S)

**Description:** List closed game days with game-fee and lending-fee sums not booked yet; book both in one go.

**Acceptance criteria:**
- [ ] Suggestion appears only after the day is closed, with both sums from the "bezahlt" ticks; disappears once booked; returns after both bookings are cancelled; sums follow ticks after a reopen.
- [ ] `POST /finances/gameday-suggestions/{gameId}` books two Einnahmen to the Barkasse (0 skipped); a second call → 409 even in parallel.

**Verification:** `pnpm lint && pnpm typecheck && pnpm test`
**Dependencies:** T2
**Files likely touched:** `backend/src/finances/gameday.ts`, `backend/tests/finances/gameday.test.ts`, matrix
**Size:** S

### Checkpoint: Backend
- [ ] All backend tests pass; preview deploy healthy (migration 0012 applied)

### Phase 2: App

## Task 4: Finanzen overview (M)

**Description:** Home tile opens the overview: Vereinskonto and Barkasse tiles, filter chips, booking tiles (cancelled struck through), sums for the filter. Read-only for the Vorstand.

**Acceptance criteria:**
- [ ] Balance tiles with euro amounts, negative in red; list newest first; filter by account, type, category, month with sums.
- [ ] Vorstand sees no "+ Buchung" and no Storno; Mitglied has no tile.

**Verification:** CI build, UI tests `FinancesTest`, screenshot `48-finanzen`
**Dependencies:** T2
**Files likely touched:** `core/network/FinancesApi.kt`, `feature/finances/FinancesScreen.kt`, `FinancesViewModel.kt`, navigation, strings, tests
**Size:** M

## Task 5: Booking form, Storno and game-day suggestion (M)

**Description:** "+ Buchung" form for income, expense, transfer and Anfangsbestand; Storno with confirm; suggestion tile with one-tap booking.

**Acceptance criteria:**
- [ ] Form switches fields by type (category only for income/expense; second account for transfer); amount and date validated before sending; server errors shown.
- [ ] Storno asks for confirmation; the tile then shows "Storniert von …".
- [ ] Suggestion tile shows Spielgebühren and Leihgebühren for the game day and books both with one tap.

**Verification:** CI build, UI tests, screenshots `49-buchung`, `50-spieltag-einnahmen`
**Dependencies:** T3, T4
**Files likely touched:** `feature/finances/BookingFormScreen.kt`, `BookingFormViewModel.kt`, `GameDaySuggestionTile.kt`, strings, tests
**Size:** M

## Task 6: Finance categories screen (S)

**Description:** Category screen like Bestand, with two tabs (Einnahmen, Ausgaben): add, rename, reorder, deactivate, delete unused; system categories can't be deleted.

**Acceptance criteria:**
- [ ] Kassenwart reaches it via ⋮ on the overview; Vorstand doesn't see it.
- [ ] Delete hidden for system and used categories; errors shown.

**Verification:** CI build, UI tests, screenshot `51-finanz-kategorien`
**Dependencies:** T1, T4
**Files likely touched:** `feature/finances/FinanceCategoriesScreen.kt`, `FinanceCategoriesViewModel.kt`, strings, tests
**Size:** S

### Checkpoint: Complete
- [ ] CI green on the whole stack; Benji's phone check (book, transfer, Storno, game-day suggestion)

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Double booking of a game day by two taps | income counted twice | partial unique index + 409; test with parallel calls |
| Balances drift if computed in two places | wrong numbers | only the server computes; app shows what it gets |
| Out-of-order stacked merges (happened with PR 84) | code missing on main | merge one PR at a time top-down, verify each before the next |
| Duplicate string names break the Android build | CI red | check strings.xml before pushing |

## Open Questions

None.
