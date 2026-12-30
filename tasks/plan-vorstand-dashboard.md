# Implementation Plan: Dashboard for the Vorstand

Spec: [SPEC-vorstand-dashboard](../docs/specs/SPEC-vorstand-dashboard.md) (APPROVED 2026-12-30)
Status: DRAFT, waiting for Benji's approval

## Overview

A read-only dashboard screen behind the Dashboard home tile. One backend endpoint delivers all sections. The app shows them as tiles, draws the bar chart with Canvas, and lets each Vorstand member hide sections on their phone.
There are 3 code PRs on top of the spec PR, with one UI-test run on the top branch.

## Architecture Decisions

- **One endpoint**: `GET /api/v1/dashboard?year=YYYY` (`dashboard.view`).
  - It returns `{ year, finances, open, nextGame, time, members }`.
  - It reuses the existing queries (finance summary/balances, game-day suggestions and lendings, time overview, token balances, agenda) instead of computing numbers a second way.
  - Each section is computed separately. A failing section comes back as `null` with the others intact, so the app can show "Konnte nicht geladen werden" for that tile only.
- **Year**: calendar year, default the current Vienna year. Balances and open items are always as of today.
- **Chart**: no library. Compose Canvas draws two bars per month, with a `contentDescription` per month for TalkBack.
- **Hidden sections**: a `Set<String>` of section ids in DataStore, held by `DashboardPrefs`. It stays on the device and is not synced.
- **No migration**, no new permission (`dashboard.view` is already Vorstand-only).

## Task List

### Phase 1: Backend
- [ ] **T1 Dashboard API** (M)
  - **Files**: `src/dashboard/service.ts`, `src/dashboard/routes.ts`, `create-app.ts`, tests, matrix.
  - **Acceptance**:
    - finances: balances, month sums, 12 months of income and expense, top 3 expense categories; cancelled bookings, transfers and Anfangsbestand are left out;
    - open items: unbooked game-day income, gear still out after closing, items in repair, unpaid game-day amounts;
    - next game with sign-ups/max and reserved units;
    - hours month/year, top 5 with names, tokens earned/spent/open;
    - member counts and new members this year;
    - the year filter works;
    - 403 for Mitglied, Kassenwart and Gast.
  - **Verify**: `pnpm -s lint && pnpm -s typecheck && pnpm -s test`

### Phase 2: App
- [ ] **T2 Dashboard screen and sections** (M)
  - **Files**: `core/network/DashboardApi.kt`, `feature/dashboard/` (ViewModel, Screen, section tiles), home tile route, AppRoot.
  - **Acceptance**:
    - all five sections in order;
    - "Offene Punkte" is hidden when empty;
    - a section error shows on that tile only;
    - tapping a section opens its screen;
    - year switch;
    - euro formatting.
- [ ] **T3 Chart and hiding sections** (S/M)
  - **Files**: `MonthBars.kt`, `DashboardPrefs.kt`, the ⋮ "Ausblenden" on each tile, top-bar ⋮ "Ausgeblendet" to show sections again, tests, screenshot 68-dashboard.

### Checkpoint: Complete
CI UI-test run on the top branch, then "merge", the prod deploy, and Benji's phone check.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Numbers differ from the detail screens | Loss of trust | Reuse module queries; tests compare with the module endpoints |
| Slow endpoint (many queries) | Slow screen | Sections run in parallel; all queries are aggregate SQL |
| Chart unreadable on 320 dp | Hard to read | Bars scale to the width; month labels as initials; values in the TalkBack text |
| CI minutes | Billing | 3 code PRs, batched pushes, one manual UI-test run |
