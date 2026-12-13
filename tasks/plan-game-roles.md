# Implementation Plan: game roles Orga, Leitung, Aufbau

Spec: [docs/specs/SPEC-game-roles.md](../docs/specs/SPEC-game-roles.md)
Status: DRAFT 2026-12-13, awaiting Benji's approval. Tracker: `tasks/todo-game-roles.md`.

## Overview

One backend slice (table, read, edit, member list for the picker), then one app slice (Helfer tile + picker pop-up). Each is one stacked PR on top of the spec PR, merged on Benji's "merge". Migration `0011_game_roles` is the only schema change.

## Architecture Decisions

- **New table `game_roles`** (game, role, member) with `ON DELETE CASCADE` on the game, so deleting a game removes its roles. Role is a text column with a CHECK, matching how other enums are stored.
- **Lock** reuses `isClosed(game, gameDay, now)` from `src/gameday/service.ts`, so roles lock exactly when the game day closes (button or auto) and unlock after a reopen. No Vorstand exception.
- **Edit = replace the list** for one job (`PUT …/roles/{role}` with `memberIds`), in one transaction: delete the job's rows, insert the new ones. Simple for the app (the picker sends what is ticked) and idempotent.
- **Permission** `calendar.read` for read and edit, as every member may edit. No new permission.
- **Picker list** `GET /calendar/members` returns only id and display name of active members, nothing else (no email, no roles), so the names show only in that pop-up.
- **Game detail** gets `roles` and `rolesEditable` in the existing `GET /calendar/games/{id}` response; the list endpoint `GET /calendar/games` stays unchanged (roles only on the detail).
- **App**: `GameRolesUi.kt` holds the Helfer tile (three rows) and `RolePickerDialog` (checkbox list loaded on open). The game detail view model gets `saveRole(role, memberIds)` and reloads the game after save.

## Dependency graph

```
T1 Roles API (migration 0011) ── T2 App: Helfer tile + picker
```

## Task List

### Phase 1: Backend

## Task 1: Game roles API (M)

**Description:** Store, read and edit the three jobs per game, and list active members for the picker.

**Acceptance criteria:**
- [ ] `PUT /calendar/games/{id}/roles/aufbau {memberIds:[a,b]}` by a Mitglied stores both; `GET /calendar/games/{id}` returns them under `roles.aufbau` with names; empty list clears.
- [ ] Unknown or inactive member → 422; unknown role → 400; closed game day → 409 `GAME_DAY_CLOSED` for everyone incl. Vorstand; after reopen it works again.
- [ ] `GET /calendar/members` lists only active members (id, name), sorted; deleting a game removes its roles; matrix test covers the new routes.

**Verification:**
- [ ] `pnpm lint && pnpm typecheck && pnpm test` (local Postgres, migration 0011 applied)

**Dependencies:** spec PR
**Files likely touched:** `backend/src/db/schema.ts`, `backend/src/db/migrations/0011_game_roles.sql` (+ meta), `backend/src/calendar/roles.ts`, `backend/src/calendar/games.ts`, `backend/src/calendar/service.ts`, `backend/tests/calendar/roles.test.ts`
**Size:** M

### Checkpoint: Backend
- [ ] All backend tests pass; preview deploy healthy

### Phase 2: App

## Task 2: Helfer tile and picker pop-up (M)

**Description:** Show the three jobs on the game detail and let members edit them through a checkbox pop-up.

**Acceptance criteria:**
- [ ] Game detail shows a "Helfer" tile with rows Orga, Leitung, Aufbau; names comma-separated or "Noch offen".
- [ ] Tapping a row (only when `rolesEditable`) opens a pop-up with all active members and checkboxes, pre-ticked; Speichern saves and the tile updates; errors show in the pop-up.
- [ ] When the game day is closed the rows aren't tappable; the Spielkalender tile is unchanged.

**Verification:**
- [ ] CI: build, unit tests, UI tests (`GameRolesTest`), screenshots `46-helfer`, `47-helfer-auswahl`

**Dependencies:** T1
**Files likely touched:** `android/.../core/network/CalendarApi.kt`, `feature/calendar/GameRolesUi.kt`, `feature/calendar/GameDetailScreen.kt`, `feature/calendar/CalendarViewModels.kt`, `res/values/strings.xml`, tests
**Size:** M

### Checkpoint: Complete
- [ ] CI green on the whole stack; Benji's phone check

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Two members edit the same job at once | last save wins, one change lost | replace-list is per job; the pop-up reloads the list when opened; acceptable for a club |
| Long name lists on a 320 dp screen | row wraps | names wrap inside the tile; picker list scrolls |
| Duplicate string names break the Android build | CI red | check strings.xml for clashes before pushing |

## Open Questions

None.
