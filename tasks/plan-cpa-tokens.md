# Implementation Plan: cpa-tokens (CPA Tokens)

Spec: [docs/specs/SPEC-cpa-tokens.md](../docs/specs/SPEC-cpa-tokens.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: DRAFT, waiting for Benji's approval. Tracker: `tasks/todo-cpa-tokens.md`.

## Overview

Makes the token chip real. The backend computes earned tokens from each member's total hours (floor(minutes / 180), 1 token per 3 hours) and adds a ledger of bookings (spend, bonus, correction, with cancel). It exposes the member's own overview and the Vorstand/Kassenwart views. The app then replaces the placeholder token screen and adds the overview and booking screens for Vorstand and Kassenwart. Backend first, then the app in vertical slices.

## Architecture Decisions

- **Balance is never stored.** `tokens/service.ts` computes `earned` from `SUM(time_entries.minutes)` and `bookings` from `SUM(token_bookings.amount) WHERE cancelled_at IS NULL`, in one query per member or for all members. `/me` and `/tokens` use the same function, so the chip and the overview always agree.
- **Spend check in a transaction.** Booking a spend locks the member row (`SELECT … FOR UPDATE`) and computes the balance before inserting, so two quick spends can't overdraw.
- **Permissions:**
  - `tokens.all.read` and `tokens.spend.write` for Vorstand and Kassenwart.
  - `tokens.all.write` for the Vorstand only (bonus, correction, cancelling a non-spend).
  - The route checks the booking kind against the permission.
- **Packages later.** `token_bookings` gets no package column now; a later migration can add a nullable `package_id` without touching existing rows.
- **App chip refresh.** `SessionRepository.refreshMe()` runs when a screen resumes and after a booking, so the chip follows new hours and spends.
- **One PR per task**, stacked where needed, merged on Benji's "merge".

## Dependency graph

```
T1 Schema + permissions + balance service (+ real /me) ── T2 GET /tokens (own) ── T3 Overview + bookings API
T2 ── T4 App: my tokens screen + chip refresh ── T5 App: overview + member detail (needs T3) ── T6 App: book + cancel
```

## Task List

### Phase 1: Backend

## Task 1: Schema, permissions, balance service, real /me
**Description:** `token_bookings` table + enum (migration). Permissions `tokens.all.read`, `tokens.spend.write` (Vorstand, Kassenwart) and `tokens.all.write` (Vorstand). `tokens/service.ts` with `MINUTES_PER_TOKEN`, `earnedTokens`, `balanceOf(member)` and `balances()` for all members. `GET /me` returns the real `tokenBalance`.
**Acceptance criteria:**
- [ ] Migration applies; check constraints (amount ≠ 0, 1–10,000 absolute, sign matches kind; reason 1–200)
- [ ] `earnedTokens`: 0→0, 179→0, 180→1, 359→1, 360→2; 2 h + 1 h in two entries → 1 (on the total)
- [ ] `/me.tokenBalance` = earned + active bookings; follows a deleted entry; permission table test updated
**Verification:** `pnpm lint && pnpm typecheck && pnpm test`
**Dependencies:** None · **Files:** `db/schema.ts`, migration, `permissions.ts`, `tokens/service.ts`, `members/me.ts`, tests
**Size:** M

## Task 2: Own overview API
**Description:** `GET /tokens`: balance, earned, spent, bonus/correction sum, monthly hours history (Vienna months, newest first), minutes to the next token, my bookings (with booked-by name and cancelled state).
**Acceptance criteria:**
- [ ] Shape and numbers match `/me`; cancelled bookings listed but not counted
- [ ] Monthly history: minutes per month, months without hours omitted; `minutesToNextToken` = 180 − total % 180
- [ ] Matrix test: every role may call it
**Verification:** `pnpm test`
**Dependencies:** T1 · **Files:** `tokens/routes.ts`, `tokens/service.ts`, `create-app.ts`, tests
**Size:** S

## Task 3: Overview, member detail, bookings, cancel
**Description:**
- `GET /tokens/overview` and `GET /tokens/members/{id}` (`tokens.all.read`).
- `POST /tokens/members/{id}/bookings`: a spend needs `tokens.spend.write`; bonus and correction need `tokens.all.write`.
- `POST /tokens/bookings/{id}/cancel`, under the same kind rules.
- `INSUFFICIENT_TOKENS` and `BOOKING_CANCELLED` errors.
**Acceptance criteria:**
- [ ] Spend larger than the balance → 409; concurrent spends can't overdraw (test with two parallel requests)
- [ ] Kassenwart: spend + cancel spend OK, bonus/correction/cancel bonus → 403; Mitglied → 403 everywhere
- [ ] Overview sorted by balance, club totals, deactivated members marked; unknown member → 404
**Verification:** `pnpm test` · matrix test
**Dependencies:** T2 · **Files:** `tokens/routes.ts`, `tokens/service.ts`, tests
**Size:** M

### Checkpoint: Backend (after T1–T3)
- [ ] CI green; production `/me` still works after the migration (checked after merge)

### Phase 2: App

## Task 4: My tokens screen + live chip
**Description:**
- `TokensApi`, and the real `TokensScreen`: big poker chip with balance, "verdient / ausgegeben" tiles, and a history with month lines (hours) and bookings (cancelled ones struck through), "noch X Std bis zum nächsten Token".
- A short explanation line on how tokens are earned.
- `refreshMe` on resume, so the chip updates after logging hours.
**Acceptance criteria:**
- [ ] Chip and screen show the API balance; negative balance shown in red
- [ ] After adding an hour entry and going back, the chip shows the new balance (UI test with fake API)
- [ ] Empty state for a member without hours
- [ ] Placeholder text "5 Tokens pro Stunde" (`tokens_coming`) replaced by "1 Token pro 3 Stunden"
**Verification:** gradle build/lint/ktlint/unit · UI tests in CI · screenshot
**Dependencies:** T2 · **Files:** `core/network/TokensApi.kt`, `feature/tokens/*`, session repository, `AppRoot.kt`, strings, tests
**Size:** M

## Task 5: "Tokens – alle Mitglieder" + member detail
**Description:** For `tokens.all.read`, the tokens screen gets a tile "Alle Mitglieder". It opens a list of members with their balances (sorted) and the club totals. Tapping a member opens that member's token overview (same layout as mine).
**Acceptance criteria:**
- [ ] Mitglied has no entry point; Kassenwart and Vorstand do (UI tests)
- [ ] Member detail shows the member's history
**Verification:** UI tests in CI · screenshots
**Dependencies:** T3, T4 · **Files:** `feature/tokens/TokenOverviewScreen.kt`, `MemberTokensScreen.kt`, ViewModels, strings, tests
**Size:** M

## Task 6: Book and cancel
**Description:**
- In the member detail, a "Buchen" button opens a dialog with kind, amount and reason.
- Kassenwart sees only "Ausgabe"; Vorstand also sees "Bonus" and "Korrektur" (+/−).
- Each booking can be cancelled with a confirmation.
- Errors are shown in German.
**Acceptance criteria:**
- [ ] Spend reduces the balance immediately; spend > balance shows "Nicht genug Tokens"
- [ ] Cancel marks the booking and restores the balance
- [ ] Unit tests for the dialog validation (amount 1–10,000, reason required)
**Verification:** unit + UI tests in CI · screenshot of the dialog
**Dependencies:** T5 · **Files:** `feature/tokens/BookingDialog.kt`, ViewModel, strings, tests
**Size:** M

### Checkpoint: cpa-tokens complete
- [ ] All CI green, screenshots reviewed
- [ ] Benji's phone check: chip shows tokens for his logged hours; book and cancel a spend
- [ ] Spec status → DONE; follow-up noted: token packages (Vorstand/Kassenwart define name + price)

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Kassenwart learns members' hours from balances | Weakens "members see only their own hours" | Kassenwart sees token numbers only, never hours; accepted with decision 2 |
| Two spends at once overdraw | Negative balance | Row lock + balance check in one transaction, tested |
| Chip shows a stale balance | Confusion | `refreshMe` on resume and after bookings |
| With 1 token per 3 h, small amounts of hours show 0 tokens | Members think hours are lost | Show "noch X Std bis zum nächsten Token"; remainder carries over on the total |

## Open Questions
None.
