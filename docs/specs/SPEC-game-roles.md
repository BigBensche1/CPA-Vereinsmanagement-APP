# Spec: game roles Orga, Leitung, Aufbau

Status: BUILT (in production; phone check pending). APPROVED 2026-12-13 via Benji's answers (see "Decisions")
Builds on [SPEC-calendar](SPEC-calendar.md). Follow-up from `tasks/todo-calendar.md` ("Game roles").

## Objective

Each game gets three jobs: **Orga**, **Leitung** and **Aufbau**. Members fill in who takes over each job, so everyone knows who is responsible before game day.

### User stories

1. As **any member**, I open a game in the Spielkalender and see a "Helfer" tile with three rows: Orga, Leitung, Aufbau. Each row shows the names of the members who took that job, or "Keiner".
2. As any member, I tap a row and a pop-up lists all active members with a checkbox each. I tick one or more names, including other members, not only myself, and save. Unticking removes someone.
3. As any member, I see the change straight away on the game detail. The game tile in the Spielkalender stays as it is (the roles show only on the detail).
4. Once the game day is closed, nobody can change the roles any more, the Vorstand included. To fix something, the Vorstand reopens the game day first.

### Rules

- **Who can be picked:** active members only (Mitglied, Kassenwart, Vorstand). Guests (signed-up "Gäste" today, the later Gast role) can't be picked.
- **More than one per job:** yes, any number. The same member can hold several jobs.
- **Who can edit:** every member (permission `calendar.read`), for themselves and for others. No approval.
- **Until when:** everyone (Vorstand included) can edit while the game day is open: until it is closed with the button, or automatically at the end of the day after the game. A reopened game day can be edited again.
- **Signed up or not:** a role holder doesn't have to be signed up for the game (Aufbau helpers may not play).
- **Names are visible to all members** for these three jobs. The full list of active member names appears only in the picker pop-up, nowhere else for members. The sign-up list stays private as today (members see only the count).
- **Deactivated members** keep their entries and show with their name. They can't be newly picked.
- **Deleting a game** removes its roles.

## Tech Stack

As before; no new dependencies.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- Backend: `src/calendar/roles.ts` (routes + service), migration `0011_game_roles.sql`, tests in `tests/calendar/roles.test.ts`.
- Android: `feature/calendar/GameRolesUi.kt` (Helfer tile + picker pop-up), wired into `GameDetailScreen.kt`; API in `core/network/CalendarApi.kt`.

### Data model

```
game_roles  game_id FK games (cascade), role text CHECK (role IN ('ORGA','LEITUNG','AUFBAU')),
            member_id FK members (restrict), assigned_by FK members (set null), assigned_at,
            PK (game_id, role, member_id)
```

### API changes (prefix `/api/v1`)

| Method & path | Change |
|---|---|
| `GET /calendar/games/{id}` | new field `roles` `{orga: [{memberId, name}], leitung: [...], aufbau: [...]}`, plus `rolesEditable` (bool for the caller) |
| `PUT /calendar/games/{id}/roles/{role}` | new: `{memberIds: [...]}` replaces the list for that job (empty list clears it); `role` = `orga` / `leitung` / `aufbau`; 409 `GAME_DAY_CLOSED` after close (for everyone); 422 for unknown or inactive members |
| `GET /calendar/members` | new: active members `[{id, name}]` sorted by name, for the picker (`calendar.read`) |

## Testing Strategy

- **Backend:** member sets a job for themselves and for another member; several names per job; empty list clears; inactive or unknown member rejected; locked after close for everyone incl. Vorstand, editable again after reopen; deleting the game removes roles; `GET /calendar/members` lists only active members; matrix test for the new routes.
- **Android UI:** Helfer tile shows three rows with names or "Keiner"; picker ticks two names and saves both; unticking removes; locked state hides the edit action.
- **Screenshots:** game detail with the Helfer tile, picker pop-up.

## Boundaries

- **Always:** server checks who may edit and who can be picked; German strings; tile style; fits the 320 dp emulator.
- **Ask first:** notifications to role holders (push comes with the push module).
- **Never:** show the sign-up names to members through this feature.

## Success Criteria

1. A Mitglied sets "Aufbau: Benji, Max" on a game; every member sees both names on the game detail.
2. The game tile in the Spielkalender doesn't show roles.
3. After the game day is closed, nobody can change the roles; after a reopen they can again.
4. All tests pass in CI; screenshots show the Helfer tile and the picker.

## Decisions (Benji, 2026-12-13)

1. Members may see all active member names, **but only in the picker pop-up**.
2. **Everyone**, the Vorstand included, can edit the roles only while the game day is open.
