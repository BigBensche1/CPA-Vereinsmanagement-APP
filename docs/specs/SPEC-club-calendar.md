# Spec: Vereinskalender (club dates)

Status: DONE 2026-12-22 (merged 2026-12-20 in PRs 109–112; phone check OK). Approved 2026-12-20 via Benji's answers (see "Decisions")
Module `club-calendar` in [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decision 21. Builds on [SPEC-calendar](SPEC-calendar.md) (decision 5: club dates get their own calendar, games are shown there marked with the CPA symbol).

## Objective

Besides the Airsoft games, the Verein has other dates: Jahreshauptversammlung (JHV), Vorstandssitzung, Feier, Training. Members should see all of them in one place, together with the games, so nobody misses a date. The Vorstand enters and maintains them in the app. Club dates are information only; a sign-up for them is a later to-do (decision 1).

### User stories

1. As a **Mitglied** (not Gast, decision 2), the home screen starts with a **double-width calendar tile** (full row, decision 4) showing the current month as a grid. Days with a club date get a dot in that date's colour; game days get the CPA symbol / red dot. ‹ › switch months. Tapping a day lists that day's dates under the grid; tapping one opens it.
1b. Tapping "Alle Termine" on the tile opens the **Vereinskalender** list: all upcoming dates in time order as tiles (date in the tile header, like the Spielkalender), club dates and games together. Games carry the **CPA symbol**; tapping a game opens the existing game detail.
2. Tapping a club date opens its detail: title, kind, date and time (or "ganztägig"), place with "Karte", description.
3. As the **Vorstand**, I add, edit and delete club dates (+ button, ⋮ on the detail), choosing a **kind** from a fixed list (Versammlung, Sitzung, Feier, Training, Sonstiges; decision 3) and a **colour** for its marking in the calendar from a fixed palette of 8 colours that read well on the dark theme (default per kind).
4. A date can be marked **"nur Vorstand"** (e.g. Vorstandssitzung); then only the Vorstand sees it.
5. Past dates: a "Vergangene" switch shows the last 12 months, like the Spielkalender.

### Rules

- Club date = title (1–100 chars), kind, colour (one of the 8 palette keys), start (date + time, or all-day date), optional end (after start), optional place/address (≤200), optional description (≤2000), `vorstandOnly` flag, created by / updated by.
- Visible to Mitglieder only: new permission `club.read` (MITGLIED, so also Kassenwart/Vorstand; not GAST). Dates marked `vorstandOnly` only with `calendar.write`. Guests see neither the calendar tile nor club dates.
- Only the Vorstand (`calendar.write`) creates, edits and deletes. Deleting is a real delete (no history needed, unlike bookings).
- The combined list merges club dates and games by start time; the Spielkalender itself stays games only.
- Times are shown in Europe/Vienna like all other dates.
- **Not in this spec**: sign-up / "ich komme" for club dates (to-do in `tasks/todo-club-calendar.md`, decision 1), push reminders.

## Tech Stack / Commands

Unchanged, no new dependencies. Backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests in CI. Migration 0016 (table `club_events`, enums `club_event_kind`, `club_event_color`). The month grid is drawn with plain Compose (no calendar library).

## Project Structure

- Backend `src/calendar/events.ts` (routes + service): `GET /calendar/events/:id`, `POST`/`PATCH`/`DELETE /calendar/events/:id` (`calendar.write`). `GET /calendar/agenda?from&to` (`club.read`) returns the merged list `[{type:"EVENT"|"GAME", ...}]` for a time range, used by the month tile (one month) and the list (upcoming / past 12 months), so the app needs one call.
- Android `feature/calendar/ClubCalendarScreen.kt` (agenda list), `ClubEventDetailScreen.kt`, `ClubEventFormScreen.kt`, `ClubEventsViewModels.kt`; `feature/home/MonthCalendarTile.kt` (double-width tile at the top of the home grid, `club.read`).

## Code Style

As in the calendar module: zod schemas in the route file, `ApiError` codes, Compose `CpaScaffold` + `CpaListTile`, view models extending `LoadViewModel`.

## Testing Strategy

- Backend: CRUD + validation (end before start, empty title); `vorstandOnly` hidden from members and guests (list and detail 404); agenda merges games and events in order and respects `past`; permission matrix entries.
- Android: unit tests for the month-grid maths (first weekday Monday, 28–31 days, markers per day) and form validation; UI tests for the month tile (markers, day tap lists dates, month switch), the agenda (CPA symbol on games, event tile opens detail), Vorstand form with colour picker, "nur Vorstand" badge, Gast home without the tile. Screenshots of home with the tile, agenda, detail and form.

## Boundaries

- Always: keep the Spielkalender and game sign-up untouched.
- Ask first: anything that touches game data or sign-ups.
- Never: show `vorstandOnly` dates to anyone without `calendar.write`.

## Success Criteria

- Members see club dates and games together in one list; games are marked and open the game detail.
- The Vorstand can manage club dates in the app; Vorstand-only dates stay hidden from others.

## Decisions (Benji 2026-12-20)

1. Club dates are **information only** for now; a sign-up ("ich komme") goes on the to-do list.
2. **Only Mitglieder** see the Vereinskalender, not Gäste.
3. Kind "Arbeitseinsatz" removed; the Vorstand **chooses a colour** for each date's marking in the calendar.
4. A new **double-width tile at the top** of the home screen shows a month calendar.
