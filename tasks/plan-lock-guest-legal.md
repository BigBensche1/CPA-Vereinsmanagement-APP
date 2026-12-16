# Implementation Plan: game-day lock, Gast role, AGBs/legal

Specs: [SPEC-gameday-lock](../docs/specs/SPEC-gameday-lock.md), [SPEC-guest-role](../docs/specs/SPEC-guest-role.md), [SPEC-legal](../docs/specs/SPEC-legal.md) (all APPROVED 2026-12-15)
Status: APPROVED 2026-12-15 (Benji: "Start")

## Overview

Three small modules in one stack, in the order Benji asked: lock a closed game day for members, the Gast role with multi-use guest codes, then AGBs/Datenschutz/Impressum with acceptance at sign-up. To save CI minutes there are five code PRs; UI tests run once on the top branch via a manual run.

## Architecture Decisions

- **Lock**: no migration. One helper `gameDayClosedFor(game, gameDay, now)` (reuses `isClosed`) is checked in `saveSignup`/`removeSignup` and in reservation create/update/delete unless the caller is privileged (Vorstand). Game DTO gets `gameDayDone: boolean` for every close; the app hides the sign-up tile and reservation edit with it.
- **Gast**: `GAST` added to `roleEnum` (migration 0014, `ALTER TYPE ... ADD VALUE`). Exclusive role, checked in invite and `setRoles`. New permission `calendar.help` (MITGLIED) guards game-role edits and day-PIN unlock/hand-outs; guests have `profile.own`, `calendar.read`, `inventory.reserve`. Guest codes in a new table `guest_codes` (hash, max_uses, used_count, expires_at, revoked_at, created_by); redeem increments `used_count` with `UPDATE ... WHERE used_count < max_uses RETURNING`, so parallel redeems can't exceed it.
- **Legal**: tables `legal_versions` and `legal_acceptances` (migration 0015). The acceptance check sits next to the lock check in sign-up and reservation create, so both rules live in one place. Impressum/Datenschutz are readable without login through a public route outside `securedRouter`.

## Task List

### Phase 1: Lock
- [ ] **T1 Lock a closed game day** (S, backend + app). Files: `src/gameday/service.ts`, `src/gameday/errors.ts`, `src/calendar/service.ts`, `src/inventory/reservations-service.ts`, tests; app `CalendarApi.kt`, `GameDetailScreen.kt`/`SignupUi.kt`, `CalendarComponents.kt`, `MyReservationsScreen.kt`, strings, tests.
  - Acceptance: member/Kassenwart sign-up, sign-off, guests, reserve, change, cancel → 409 `GAME_DAY_CLOSED` after manual and automatic close; Vorstand still allowed; reopened day follows the deadline again; app hides the sign-up tile and reservation edit/cancel, badge also for automatic close.
  - Verify: backend `pnpm -s lint && pnpm -s typecheck && pnpm -s test`; CI build.
### Checkpoint: Lock (Benji's phone check can wait until the end)

### Phase 2: Gast role
- [ ] **T2 Gast backend** (M). Files: `src/db/schema.ts`, migration 0014, `src/permissions.ts`, `src/members/service.ts` + routes (invite as Gast, exclusive rule, `/members/guest-codes` CRUD), `src/auth/redeem.ts` + routes (`POST /auth/guest-register`), `src/calendar/roles.ts` + `src/gameday/routes.ts` (`calendar.help`), member pickers/overviews filter GAST, tests incl. permission matrix.
  - Acceptance: everything in SPEC-guest-role "Testing Strategy" (backend), incl. 10 parallel redeems on a 3-use code → 3 accounts.
- [ ] **T3 Gast app: Vorstand side** (M). Files: `feature/members` (role Gast on invite, Gäste chip, Gast label, Gast → Mitglied, Gast-Codes screen via ⋮), `core/network/MembersApi.kt`, strings, tests.
  - Acceptance: invite as Gast; create code shows it once, list shows "x von y benutzt, gültig bis", "Beenden" works.
- [ ] **T4 Gast app: guest side** (M). Files: `feature/auth` ("Code einlösen" with name for guest codes), `feature/home` (tiles by permission, no token badge without `tokens.own.read`), game-day tile "Gast" label, `calendar.help` hides helper editing and PIN unlock, tests, screenshots.
  - Acceptance: Gast home shows Spielkalender, Meine Ausrüstung, Profil only; can sign up with own guests and reserve; can't edit Helfer or unlock with PIN.
### Checkpoint: Gast

### Phase 3: AGBs and legal info
- [ ] **T5 Legal backend + app** (M/L). Files: `src/legal/` (routes, service), migration 0015, check in sign-up and reservation create, permissions `legal.read`/`legal.write`, tests; app `feature/legal/` (Rechtliches, text view, accept pop-up, Vorstand edit + stats), login-screen link, hook in sign-up and reserve flows, strings, tests, screenshots.
  - Acceptance: everything in SPEC-legal "Testing Strategy"; nothing published → app behaves as today.
### Checkpoint: Complete (CI UI-test run on the top branch, then Benji's phone check)

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Guest codes handed out before AGBs are published | Guests sign up without accepting AGBs | Until texts exist, don't share guest codes (or invite guests one by one); the Gast-Codes screen shows a hint while no AGB is published |
| `ALTER TYPE ... ADD VALUE` can't run inside a transaction with use of the new value | Migration fails on Neon | Put the enum change alone in 0014's first statement and don't use `GAST` in the same migration |
| Hiding Bestand from guests breaks the reserve item pop-up | Pop-up empty for guests | The pop-up already uses the availability list (no `inventory.read` call); a Gast UI test covers it |
| Many PRs → many CI minutes | Billing | 5 PRs, batched pushes, UI tests once via manual run on the top branch |

## Open Questions

None.
