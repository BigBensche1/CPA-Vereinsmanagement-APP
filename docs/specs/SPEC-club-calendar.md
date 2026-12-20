# Spec: Vereinskalender (club dates)

Status: DRAFT 2026-12-20, waiting for Benji's answers (see "Open Questions")
Module `club-calendar` in [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decision 21. Builds on [SPEC-calendar](SPEC-calendar.md) (decision 5: club dates get their own calendar, games are shown there marked with the CPA symbol).

## Objective

Besides the Airsoft games, the Verein has other dates: Arbeitseinsatz, Jahreshauptversammlung (JHV), Vorstandssitzung, Feier, Training. Members should see all of them in one place, together with the games, so nobody misses a date. The Vorstand enters and maintains them in the app.

### User stories

1. As a **member**, I open the new home tile **"Vereinskalender"** and see all upcoming dates in time order as tiles (date in the tile header, like the Spielkalender): club dates and games together. Games carry the **CPA symbol**; tapping a game opens the existing game detail.
2. Tapping a club date opens its detail: title, kind, date and time (or "ganztägig"), place with "Karte", description.
3. As the **Vorstand**, I add, edit and delete club dates (+ button, ⋮ on the detail), choosing a **kind** from a fixed list: Arbeitseinsatz, Versammlung, Sitzung, Feier, Training, Sonstiges.
4. A date can be marked **"nur Vorstand"** (e.g. Vorstandssitzung); then only the Vorstand sees it.
5. Past dates: a "Vergangene" switch shows the last 12 months, like the Spielkalender.

### Rules

- Club date = title (1–100 chars), kind, start (date + time, or all-day date), optional end (after start), optional place/address (≤200), optional description (≤2000), `vorstandOnly` flag, created by / updated by.
- Visible to everyone with `calendar.read` except dates marked `vorstandOnly` (only `calendar.write`).
- Only the Vorstand (`calendar.write`) creates, edits and deletes. Deleting is a real delete (no history needed, unlike bookings).
- The combined list merges club dates and games by start time; the Spielkalender itself stays games only.
- Times are shown in Europe/Vienna like all other dates.
- **Not in this spec** (assumed, see questions): sign-up / "ich komme" for club dates, push reminders, linking an Arbeitseinsatz to logged hours.

## Tech Stack / Commands

Unchanged, no new dependencies. Backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests in CI. Migration 0016 (table `club_events`, enum `club_event_kind`).

## Project Structure

- Backend `src/calendar/events.ts` (routes + service): `GET /calendar/events?from&to` (club dates the caller may see), `GET /calendar/events/:id`, `POST`/`PATCH`/`DELETE /calendar/events/:id` (`calendar.write`). `GET /calendar/agenda?past=bool` returns the merged list `[{type:"EVENT"|"GAME", ...}]` so the app needs one call.
- Android `feature/calendar/ClubCalendarScreen.kt` (agenda list), `ClubEventDetailScreen.kt`, `ClubEventFormScreen.kt`, `ClubEventsViewModels.kt`; home tile "Vereinskalender" (`calendar.read`), placed after "Spielkalender".

## Code Style

As in the calendar module: zod schemas in the route file, `ApiError` codes, Compose `CpaScaffold` + `CpaListTile`, view models extending `LoadViewModel`.

## Testing Strategy

- Backend: CRUD + validation (end before start, empty title); `vorstandOnly` hidden from members and guests (list and detail 404); agenda merges games and events in order and respects `past`; permission matrix entries.
- Android: view-model unit tests for the form validation; UI tests for the agenda (CPA symbol on games, event tile opens detail), Vorstand form, "nur Vorstand" badge. Screenshots of agenda, detail and form.

## Boundaries

- Always: keep the Spielkalender and game sign-up untouched.
- Ask first: anything that touches game data or sign-ups.
- Never: show `vorstandOnly` dates to anyone without `calendar.write`.

## Success Criteria

- Members see club dates and games together in one list; games are marked and open the game detail.
- The Vorstand can manage club dates in the app; Vorstand-only dates stay hidden from others.

## Open Questions

1. **Sign-up:** should members be able to say "ich komme" for club dates (e.g. count for an Arbeitseinsatz), or is it just information for now?
2. **Guests:** should Gäste see the Vereinskalender (non-Vorstand dates), or only the Spielkalender as today?
3. **Kinds:** is the list Arbeitseinsatz, Versammlung, Sitzung, Feier, Training, Sonstiges right?
4. **Home tile:** new separate tile "Vereinskalender", or a switch "Spiele | Verein" inside the existing calendar tile?
