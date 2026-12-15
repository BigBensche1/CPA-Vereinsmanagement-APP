# Spec: lock a closed game day

Status: DRAFT 2026-12-15
Builds on [SPEC-game-day](SPEC-game-day.md), [SPEC-calendar](SPEC-calendar.md) and [SPEC-reservations](SPEC-reservations.md). Follow-up from `tasks/todo-game-day.md` ("Lock a closed game day for members", Benji 2026-12-13).

## Objective

Once a game day is **Abgeschlossen**, the game is history: payments are ticked and may already be booked in Finanzen. Nothing about the sign-ups or reservations of that game may change any more, so the numbers stay as they were on the day.

### What already happens today

- Members can't sign up, change or cancel after the sign-up deadline (or the game's start), and the same goes for reservations. A game day is always closed after the game starts, so for normal members the API already refuses changes.
- But the app still shows the sign-up tile with "Anmeldung geschlossen", and the Vorstand (who may skip the deadline) can still sign people up or off and change reservations after the close.
- The "Abgeschlossen" marker only shows when the day was closed with the button, not when it closed automatically.

### User stories

1. As a **member**, I open a game whose game day is closed. The sign-up tile ("Anmelden"/"Abmelden", "Deine Anmeldung") is **not shown at all**. The top tile shows an "Abgeschlossen" badge.
2. As a member, my reservations for that game show under "Meine Ausrüstung" as read-only: no edit, no cancel.
3. As the **Vorstand**, I can't change sign-ups or reservations of a closed game either (same rule as the game roles). If something must be fixed, I reopen the game day first (⋮ → "Wieder öffnen", exists today), fix it, and close it again.
4. The "Abgeschlossen" badge also shows on the game tile in the Spielkalender, for manual **and** automatic closes. Only a manual close names who closed it and when.

### Rules

- **Closed** = the game day's existing `isClosed` (closed with the button, or automatically at the end of the day after the game) and not reopened.
- While closed, the API refuses for **everyone**: sign up, change guests, sign off (own or others'), reserve, change or cancel a reservation. Error `409 GAME_DAY_CLOSED` "Der Spieltag ist abgeschlossen."
- Hand-outs, returns and "bezahlt" are already blocked after close (SPEC-game-day); unchanged.
- A **cancelled** game has no game day to close; its rules stay as they are (reservations of a cancelled game can still be cleared).
- Games without any game day row (never opened) close automatically too; they count as closed after the end of the day after the game.

## Tech Stack / Commands

Unchanged. Backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests in CI. No migration.

## Project Structure

- Backend: one helper `gameDayClosed(db, gameId, now)` next to `isClosed` in `src/gameday/service.ts`, called from `saveSignup`/`removeSignup` (`src/calendar/service.ts`) and the reservation service (`src/inventory/reservations-service.ts`). Game DTO gets `gameDayClosedFlag: boolean` (any close) next to today's `gameDayClosed` (manual close info). Error in `src/gameday/errors.ts`.
- Android: `feature/calendar/GameDetailScreen.kt` / `SignupUi.kt` hide the sign-up item when closed; `CalendarComponents.kt` badge uses the new flag; `feature/inventory/MyReservationsScreen.kt` read-only when closed.

## Testing Strategy

- Backend (vitest, real Postgres): sign up / sign off / guests / reserve / change / cancel each refused with 409 after a manual close and after the automatic close, **for the Vorstand too**; allowed again after reopen. Cancelled game: clearing reservations still works.
- Android unit/UI: closed game hides `signup_section`, shows `badge_gameday_closed` for an automatic close, reservation row has no edit/cancel.

## Boundaries

- Always: the server decides; the app only hides what the server would refuse.
- Never: change payments or finance bookings here.

## Success Criteria

- No API call can change sign-ups or reservations of a closed, not reopened game day, whoever calls it.
- Members and Vorstand see no sign-up tile and no reservation edit/cancel on a closed game.
- The badge shows for every closed game day.

## Open Questions

1. Lock the **Vorstand** too (my proposal, same as game roles: reopen first), or may the Vorstand still change sign-ups and reservations after the close?
