# Implementation Plan: time-tracking (Meine Stunden)

Spec: [docs/specs/SPEC-time-tracking.md](../docs/specs/SPEC-time-tracking.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: DRAFT, waiting for Benji's approval. Tracker: `tasks/todo-time-tracking.md`.
(`tasks/plan.md` still has identity-roles T1/T11 open, so this module gets its own files, like app-shell.)

## Overview

Adds hour logging: two new tables (activities, entries), a Vorstand-only permission `time.all.write`, the API for own
entries, the Vorstand overview and corrections, and the activity list; then the Android screens "Meine Stunden",
entry form, "Alle Mitglieder" with member detail, and "Tätigkeiten verwalten". Backend first (fully tested against
Postgres in CI), then the app screens in vertical slices.

## Architecture Decisions

- **Day logic in one place**: `backend/src/time/dates.ts` computes "today" in Europe/Vienna and the 2-month window start (`minusMonths(2)`, clamped to month end). The API returns `editable` per entry, so the app doesn't need its own clock rules beyond form hints.
- **Rules in `service.ts`**, routes stay thin: ownership (404 for others), window (`DATE_OUTSIDE_WINDOW`, `ENTRY_LOCKED`), activity active + note required, Vorstand bypass via `time.all.write`.
- **Activities are data** seeded by the migration (6 starting entries); entries reference them with `ON DELETE RESTRICT`, so "in use" is enforced by the database too.
- **Totals in SQL** (`SUM(minutes)` grouped by member / month), not in the app; the app formats minutes ("2 Std 15 Min").
- **Android**: one `TimeRepository` + Retrofit `TimeApi`; screens reuse `CpaScaffold`, `CpaListTile`, `TileGrid`, states and the token chip.
- **One PR per task**, merged on Benji's "merge"; stacked where a task needs the previous one.

## Dependency graph

```
T1 Schema + permission + dates ─┬─ T2 Activities API ─┐
                                └─ T3 Own entries API ─┴─ T4 Vorstand API
T3 ── T5 App: Meine Stunden list ── T6 App: entry form ─┬─ T7 App: Alle Mitglieder + corrections (needs T4)
                                                        └─ T8 App: Tätigkeiten verwalten (needs T2)
```

## Task List

### Phase 1: Backend

## Task 1: Schema, permission and day helpers
**Description:** Drizzle tables `time_activities` and `time_entries` (as in the spec, with checks and indexes), migration that also seeds the 6 starting activities (Sonstiges with note required). Add `time.all.write` to Vorstand. `dates.ts`: today in Europe/Vienna, window start = today minus 2 months (clamped), year/month ranges.
**Acceptance criteria:**
- [ ] Migration applies on a fresh DB and on the current schema; starting list present once
- [ ] Permission tests: only Vorstand has `time.all.write`
- [ ] Unit tests for `dates.ts`: 09.12.→09.10., 31.12.→31.10., 30.04.→28./29.02., 23:30 UTC on 31.12. is already 01.01. in Vienna
**Verification:** `pnpm lint && pnpm typecheck && pnpm test` · Vercel preview build runs the migration, health db up
**Dependencies:** None · **Files:** `db/schema.ts`, `db/migrations/*`, `permissions.ts`, `time/dates.ts`, tests
**Size:** S

## Task 2: Activities API
**Description:** `GET /time/activities` (active in order; `?all=true` with `time.all.write`), `POST`, `PATCH` (name, noteRequired, active, sortOrder), `DELETE` (409 `ACTIVITY_IN_USE` when used).
**Acceptance criteria:**
- [ ] Mitglied gets only active activities; `?all=true` without `time.all.write` → 403
- [ ] Duplicate name (case-insensitive) → 409; delete of a used activity → 409; deactivate works
- [ ] Matrix test covers all four endpoints
**Verification:** `pnpm test` (integration against Postgres in CI)
**Dependencies:** T1 · **Files:** `time/activities.ts`, `router.ts`, `tests/time/activities.test.ts`, `tests/matrix.test.ts`
**Size:** S

## Task 3: Own entries API
**Description:** `GET /time/entries?year`, `GET /time/summary`, `POST/PATCH/DELETE /time/entries` for the member's own entries with all validation and the 2-month window; `editable` flag on each entry.
**Acceptance criteria:**
- [ ] Create/edit/delete happy paths; future date, wrong minutes, inactive activity, missing required note → 400 with German message
- [ ] Older than 2 months → `DATE_OUTSIDE_WINDOW`; editing a locked entry → `ENTRY_LOCKED`; someone else's entry → 404
- [ ] Summary returns correct minutes for month/year/all, incl. entries on year boundaries
**Verification:** `pnpm test` · matrix test
**Dependencies:** T1 · **Files:** `time/entries.ts`, `time/service.ts`, `router.ts`, `tests/time/entries.test.ts`, `tests/matrix.test.ts`
**Size:** M

## Task 4: Vorstand API (overview + corrections)
**Description:** `GET /time/overview?year`, `GET /time/members/{id}/entries?year`; Vorstand may create (`memberId`), edit and delete any entry without the window; `created_by` / `updated_by` set and returned (with names) so members see "eingetragen von …".
**Acceptance criteria:**
- [ ] Overview: per-member year/month minutes sorted desc, club total, deactivated members included and marked
- [ ] Vorstand creates/edits/deletes for another member outside the window; Mitglied sending `memberId` → 403
- [ ] Matrix test covers the new endpoints
**Verification:** `pnpm test`
**Dependencies:** T2, T3 · **Files:** `time/overview.ts`, `time/service.ts`, `time/entries.ts`, tests
**Size:** M

### Checkpoint: Backend (after T1–T4)
- [ ] All backend tests pass in CI; preview deploy healthy, migration applied
- [ ] Quick check on the preview via Benji's browser: `GET /time/activities` returns the starting list

### Phase 2: App

## Task 5: "Meine Stunden" list and totals
**Description:** `TimeApi` + `TimeRepository`; `MyTimeScreen` with month/year totals tile, entries grouped by month (CpaListTile: date, duration, activity, note, "eingetragen von …", lock icon if not editable), empty/loading/error states. Home tile "Meine Stunden" enabled.
**Acceptance criteria:**
- [ ] Tile opens the screen for every role; totals and list show API data; empty state when no entries
- [ ] Unit tests: minutes formatting, grouping by month
**Verification:** gradle build/lint/ktlint/unit · UI test in CI · screenshot
**Dependencies:** T3 · **Files:** `feature/time/TimeApi.kt`, `TimeRepository.kt`, `MyTimeScreen.kt`, `MyTimeViewModel.kt`, `HomeTiles.kt`, `AppRoot.kt`, strings, tests
**Size:** M

## Task 6: Entry form (add, edit, delete)
**Description:** `TimeEntryForm` as a screen: date picker (limited to the window, not future), hours + minutes in 15-min steps, activity dropdown (active list), note (required hint when the activity needs it); save, delete with confirmation; locked entries open read-only.
**Acceptance criteria:**
- [ ] Add → back to the list with the new entry and updated totals; edit and delete work
- [ ] Form blocks invalid input before saving; server errors are shown in German
- [ ] Locked entry can't be edited or deleted
**Verification:** unit tests for form validation · UI tests in CI · screenshot of the form
**Dependencies:** T5 (and T2 for the dropdown data) · **Files:** `feature/time/TimeEntryForm.kt`, `TimeEntryViewModel.kt`, strings, tests
**Size:** M

### Checkpoint: Member flow (after T5–T6)
- [ ] CI green, screenshots reviewed by Benji; he logs a real entry on his phone

## Task 7: "Alle Mitglieder" + corrections (Vorstand)
**Description:** On "Meine Stunden", Vorstand sees a second tab/tile "Alle Mitglieder": year selector, club total, one tile per member (year + month); tapping opens `MemberTimeScreen` with that member's entries, where the Vorstand can add/edit/delete via the same form (no window).
**Acceptance criteria:**
- [ ] Mitglied doesn't see "Alle Mitglieder" (UI test); Vorstand does
- [ ] Vorstand adds an entry for a member and it shows in the member detail and the totals
**Verification:** UI tests in CI · screenshots
**Dependencies:** T4, T6 · **Files:** `feature/time/TimeOverviewScreen.kt`, `MemberTimeScreen.kt`, ViewModels, `TimeEntryForm.kt`, strings, tests
**Size:** M

## Task 8: "Tätigkeiten verwalten" (Vorstand)
**Description:** Screen for the activity list: add, rename, "Notiz Pflicht" switch, move up/down, deactivate/reactivate, delete (with the in-use message). Reached from "Meine Stunden" for the Vorstand.
**Acceptance criteria:**
- [ ] Changes show up in the form's dropdown; deactivated activities disappear from it
- [ ] Delete of a used activity shows "Wird verwendet – bitte deaktivieren"
- [ ] Mitglied has no entry point (UI test)
**Verification:** UI tests in CI · screenshot
**Dependencies:** T2, T6 · **Files:** `feature/time/ActivitiesScreen.kt`, `ActivitiesViewModel.kt`, strings, tests
**Size:** M

### Checkpoint: time-tracking complete
- [ ] All CI green; screenshots of all new screens
- [ ] Benji's phone check (log, edit, Vorstand view, activity list)
- [ ] Spec status → DONE; next: cpa-tokens (computes balance from total minutes)

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Day boundaries (UTC vs Vienna) put entries in the wrong month/window | Wrong totals, wrongly locked entries | All day logic in `dates.ts` with edge-case tests; dates stored as `date`, not timestamps |
| Migration on production Neon can't be run from this environment | Deploy fails | Migrations already run in the Vercel build (PR 12); verify on the preview first |
| Vorstand corrections change members' totals (and later tokens) unnoticed | Confusion | `created_by`/`updated_by` shown on the entry ("eingetragen von …") |
| 320 dp CI emulator too narrow for the form | Flaky UI tests | Keep forms single-column; test layouts at 300 dp as in app-shell |

## Open Questions
None (assumption in the spec: the 2-month window applies to members only).
