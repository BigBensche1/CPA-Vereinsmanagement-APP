# Implementation Plan: game-day income split

Spec: [SPEC-gameday-split](../docs/specs/SPEC-gameday-split.md) (APPROVED 2026-12-13)
Status: APPROVED 2026-12-13

## Overview

The game-day suggestion books paid game fees and lending fees per part, split between Barkasse and Vereinskonto. Open amounts become "paid minus active bookings". A read-only pop-up shows who paid what. To save CI minutes there are two code PRs (backend, app) instead of four.

## Architecture Decisions

- Open amount = max(0, paid − sum of active bookings of that game and system category). This replaces the unique index (migration 0013 drops it).
- Booking runs in one transaction with `pg_advisory_xact_lock(hashtext(gameId))`, so two taps can't book twice.
- POST body `{ gameFees: { barkasseCents, vereinskontoCents }, lendingFees: {…} }`; each pair must equal the open amount (`400 SPLIT_MISMATCH`), parts with 0 open must be 0/0.
- Payers: `GET /finances/gameday-suggestions/{gameId}/payers` (finance.read), summed from `game_day_game_payments` and `game_day_item_payments` per member.

## Task List

### Phase 1: Backend
- [ ] **T1 Split booking and payers API** (M). Files: `src/finances/gameday.ts`, `src/finances/errors.ts`, `src/db/schema.ts`, `drizzle/0013_*.sql`, `tests/finances/gameday.test.ts`, `tests/matrix.test.ts`.
  - Acceptance: split 120/60 + 65/0 gives 3 bookings; mismatch → 400; Storno of one part re-offers exactly that amount; added ticks after reopen offer only the difference; parallel taps → one 204, one 409; payers per member incl. guests in the game fee; Vorstand reads, 403 on POST; Mitglied 403.
  - Verify: `pnpm -s lint && pnpm -s typecheck && pnpm -s test` (local Postgres).
### Checkpoint: Backend
### Phase 2: App
- [ ] **T2 Split dialog and payer pop-up** (M). Files: `core/network/FinancesApi.kt`, `feature/finances/GameDaySplitDialog.kt`, `GameDayPayersDialog.kt`, `FinancesViewModel.kt`, `FinancesScreen.kt`, strings, tests, screenshots.
  - Acceptance: dialog shows both parts with Barkasse/Vereinskonto, editing one updates the other, over-total refused, 0-€ part hidden, booking sends the split; tapping the tile or a game-linked booking shows payers and totals; Vorstand sees payers but no "Buchen".
  - Verify: CI build job on the PR; UI tests once via a manual run of the Android workflow on the top branch (new CI rules).
### Checkpoint: Complete (phone check by Benji)

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Dropping the unique index allows double bookings | money booked twice | advisory lock + open-amount check in the same transaction; race test |
| Old app version sends an empty POST body | 400 | app and backend ship the same evening; only the Kassenwart books |

## Open Questions

None.
