# Implementation Plan: Vereinskalender

Spec: [SPEC-club-calendar](../docs/specs/SPEC-club-calendar.md) (APPROVED 2026-12-20)
Status: DONE 2026-12-22 (all tasks merged 2026-12-20; phone check OK)

## Overview

Club dates managed by the Vorstand, shown to Mitglieder together with the games: a double-width month tile at the top of the home screen and a full list. Three code PRs on top of the spec PR; UI tests run once on the top branch via a manual run to save CI minutes.

## Architecture Decisions

- New table `club_events` (title, kind, color, starts_at, ends_at?, all_day, place?, description?, vorstand_only, created_by, updated_by, timestamps) with enums `club_event_kind` and `club_event_color` (8 fixed keys; the app maps keys to colours, so the palette can change without a migration). Migration 0016.
- New permission `club.read` (MITGLIED) instead of reusing `calendar.read`, because guests have `calendar.read` but must not see club dates.
- One read endpoint `GET /calendar/agenda?from&to` merges games and club dates server-side, so the month tile and the list each need one call; `vorstandOnly` filtering happens there too.
- Month grid in plain Compose: 7 columns starting Monday, Europe/Vienna dates; the grid logic is a pure function (unit-tested), the tile only draws it.

## Task List

### Phase 1: Backend
- [ ] **T1 Club dates backend** (M). Files: `src/db/schema.ts`, migration 0016, `src/permissions.ts` (+ tests table, SPEC-identity-roles row), `src/calendar/events.ts` (routes + service), mount in `create-app.ts`, `tests/calendar/events.test.ts`, matrix entries.
  - Acceptance: CRUD with validation (title, end after start, colour/kind enums); Vorstand-only dates hidden from members (list and detail 404); guests get 403 on agenda; agenda merges games and events in time order for a range.
  - Verify: `pnpm -s lint && pnpm -s typecheck && pnpm -s test`.

### Phase 2: App
- [ ] **T2 Month tile, list, detail** (M). Files: `core/network/ClubCalendarApi.kt` (+ ApiModule), `feature/calendar/MonthGrid.kt` (pure grid maths), `feature/home/MonthCalendarTile.kt` + `HomeScreen.kt` (tile at the top, `club.read`), `feature/calendar/ClubCalendarScreen.kt`, `ClubEventDetailScreen.kt`, view models, `AppRoot.kt` routes, strings, unit + UI tests.
  - Acceptance: tile shows the month with coloured dots and CPA marker on game days, ‹ › switch months, day tap lists that day's dates; "Alle Termine" opens the list; game entries open game detail; Gast home has no tile.
- [ ] **T3 Vorstand form** (S/M). Files: `feature/calendar/ClubEventFormScreen.kt` (kind, colour palette, all-day switch, date/time pickers like the game form, place, description, "nur Vorstand"), delete via ⋮ with confirm, strings, tests, screenshots.
  - Acceptance: create/edit/delete works; invalid input shows errors; colour shows on the tile and list immediately after saving.

### Checkpoint: Complete (CI UI-test run on the top branch, then Benji's phone check)

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Double-width tile pushes other tiles below the fold on small phones | Home feels crowded | Compact grid (about 220 dp high); test on the ~320 dp CI emulator |
| Time zone edge cases (all-day dates, DST) | Dates on the wrong day | Store all-day dates as a date at Vienna midnight; unit tests around DST change |
| CI minutes | Billing | 3 code PRs, batched pushes, one manual UI-test run |

## Open Questions

None.
