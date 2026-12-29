# Implementation Plan: points for CPA Tokens

Spec: [SPEC-token-points](../docs/specs/SPEC-token-points.md) (APPROVED 2026-12-29)
Status: DONE 2026-12-29 (PRs 121–123 merged, Benji approved on the phone)

## Overview

Tokens come from points (10 points = 1 token). Points come from time entries, according to each activity's point setup, and from recruiting members ("Angeworben von").
When it goes live, all hours and token bookings are deleted (decision 4).
Three code PRs on top of the spec PR, with one UI-test run on the top branch.

## Architecture Decisions

- **Exact points:** points are stored as integer milli-points. Earned tokens = floor(total milli-points / 10 000).
  - Per entry: FLAT gives `points_milli` when `minutes >= min_minutes` (or there is no minimum), PER_HOUR gives `floor(points_milli × minutes / 60)`, NONE gives 0.
  - Computed in SQL from `time_entries` joined with `time_activities`, so changing a setting re-prices every entry at once, the same way hours work today.
- **Recruiting:** `members.recruited_by` (FK, set null on delete). The recruiter earns `recruit_points_milli` per recruited member who isn't a guest.
  - DB checks prevent self-recruiting. The API refuses a guest as recruiter or as the recruited member.
- **Settings:** a one-row `token_settings` table holds `recruit_points_milli`, default 5000.
- **Fresh start:** migration 0018 ends with `DELETE FROM time_entries; DELETE FROM token_bookings;`.
  - Vercel runs migrations at build, so this happens once, on the first prod deploy after the merge.
  - It never runs again, because drizzle records applied migrations.
- **API:**
  - `/tokens` and `/me` return `pointsToNext` (one decimal) instead of `minutesToNext`.
  - Activities return their point setup only with `time.all.write`.

## Task List

### Phase 1: Backend
- [ ] **T1 Points backend** (M)
  - **Files:**
    - `src/db/schema.ts`
    - migration 0018 (columns, `token_settings`, `recruited_by`, the delete)
    - `src/tokens/service.ts` (points instead of minutes)
    - `src/time/activities.ts` (point setup in create/patch/list for the Vorstand)
    - `GET`/`PUT /tokens/settings` (Vorstand)
    - `src/members/*`: `recruitedBy` on invite and on a member's PATCH, plus a picker list
    - tests, matrix
  - **Acceptance:**
    - flat, flat with a minimum (2:59 → 0, 3:00 → 1), per hour (90 min at 0.1 → 0.15) and none
    - totals carry over across entries; 10 points → 1 token
    - recruiting points follow the "Angeworben von" field, including when it changes
    - members don't see the point setup
    - `/me` balance equals `/tokens` balance
    - the migration empties hours and bookings on a test DB with data
  - **Verify:** `pnpm -s lint && pnpm -s typecheck && pnpm -s test`

### Phase 2: App
- [ ] **T2 Point setup and token overview** (M)
  - **Files:**
    - `feature/time/ActivitiesScreen.kt` and the activity dialog: mode chips Keine / Pauschal / Pro Stunde, a points field (one decimal) and the minimum duration for Pauschal; each row shows e.g. "2 Punkte" or "0,1 Punkte/Std"
    - a "Mitgliederwerbung: 5 Punkte" setting at the top of the Tätigkeiten list
    - `feature/tokens/TokensScreen.kt`: "noch X Punkte bis zum nächsten Token"
    - TokensApi/TimeApi DTOs, tests
- [ ] **T3 "Angeworben von" on Mitglieder** (S/M)
  - **Files:**
    - invite dialog and member edit in `feature/members/` (a member picker, optional, hidden for the Gast role)
    - the member tile shows "angeworben von X"
    - MembersApi DTOs, tests, screenshots

### Checkpoint: Complete (CI UI-test run on the top branch, then the merge: the delete runs on that deploy, then Benji's phone check)

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| The delete removes real data | Hours and bookings are gone for good | Benji chose it on the card; it runs only via migration 0018 on the deploy after his "merge"; I tell him once more before merging |
| Rounding errors with 0.1 per hour | Wrong token counts | Integer milli-points; tests at the edges |
| Tests and UI that assume minutes-based tokens | Broken tests | Update the token tests and screens in the same PRs |
| CI minutes | Billing | 3 code PRs, batched pushes, one manual UI-test run |
