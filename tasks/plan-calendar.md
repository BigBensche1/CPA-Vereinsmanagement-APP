# Implementation Plan: calendar (Spielkalender)

Spec: [docs/specs/SPEC-calendar.md](../docs/specs/SPEC-calendar.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: DRAFT, waiting for Benji's approval. Tracker: `tasks/todo-calendar.md`.

## Overview

Adds the Spielkalender: fields, games and sign-ups with guests. Backend first (fields and games, then sign-ups with capacity, deadline and privacy), then the app in vertical slices: the flyer game list and detail, signing up, and the Vorstand screens for games, fields and the name list.

## Architecture Decisions

- **Counts are never stored.** `signedUpCount` = `COUNT(*) + SUM(guests)` of `game_signups`, computed in the list query.
- **Capacity in a transaction.** Sign-up and guest changes lock the game row (`SELECT … FOR UPDATE`) and check max. players before writing, so two people can't take the last spot.
- **Deadline**: `effectiveDeadline = signup_deadline ?? starts_at`, computed in one place (`service.ts`); members are blocked after it, the Vorstand never.
- **Privacy in the serializer.** The game detail adds `signups` (names) only when the caller has `calendar.write`; a test asserts that no member name appears in any response to a Mitglied.
- **Times**: API takes and returns ISO timestamps with offset; the app shows and picks them in Europe/Vienna.
- **Flyer background**: one cropped WebP (< 200 KB) from `docs/design/flyer-airsoft-event.jpg` behind the game list, with a dark scrim so text stays readable.
- **One PR per task**, stacked where needed, merged on Benji's "merge".

## Dependency graph

```
T1 Fields + games API ── T2 Sign-ups API (capacity, deadline, privacy)
T1 ── T3 App: flyer game list + detail ── T4 App: sign up / change / cancel (needs T2)
T3 ── T5 App: Vorstand game form + fields list ── T6 App: Vorstand name list + sign members up/out (needs T2)
```

## Task List

### Phase 1: Backend

## Task 1: Fields and games API
**Description:** Migration `0004_calendar` with `fields`, `games`, `game_signups`. Routes for fields (list, create, edit, deactivate, delete unless used) and games (list upcoming/past, detail, create, edit, cancel, delete unless sign-ups). Counts are 0 until T2.
**Acceptance criteria:**
- [ ] Migration applies; constraints (price 0–99999 cents, max players > 0, guests 0–10, unique field name case-insensitive)
- [ ] Validation: end before start, deadline after start, inactive field → 400 with codes; delete used field → `FIELD_IN_USE`
- [ ] `?when=upcoming|past` splits around now (incl. Vienna DST test); matrix test: Mitglied/Kassenwart read only, Vorstand write
**Verification:** `pnpm lint && pnpm typecheck && pnpm test`
**Dependencies:** None · **Files:** `db/schema.ts`, migration, `calendar/fields.ts`, `calendar/games.ts`, `calendar/service.ts`, `create-app.ts`, tests
**Size:** M

## Task 2: Sign-ups with capacity, deadline and privacy
**Description:** `PUT/DELETE /calendar/games/{id}/signup` for myself, and with `memberId` for the Vorstand. Counts and `mySignup` in list and detail; `signups` (names) in detail for the Vorstand only.
**Acceptance criteria:**
- [ ] Sign up, change guests, cancel; count = members + guests; `GAME_FULL` incl. guests; two parallel requests for the last spot → one 200, one 409
- [ ] After the deadline or start: member → `SIGNUP_CLOSED`, Vorstand allowed; cancelled game → `GAME_CANCELLED`; game with sign-ups can't be deleted
- [ ] No response to a Mitglied or Kassenwart contains another member's name (test); `memberId` without `calendar.write` → 403
**Verification:** `pnpm test` · matrix test
**Dependencies:** T1 · **Files:** `calendar/signups.ts`, `calendar/service.ts`, `calendar/games.ts`, tests
**Size:** M

### Checkpoint: Backend (after T1–T2)
- [ ] CI green; production migration ran after merge

### Phase 2: App

## Task 3: Flyer game list and game detail
**Description:** `CalendarApi` + DTOs; the "Spielkalender" tile opens `GameCalendarScreen`: flyer background and headline, one tile per game with the date in the tile header, field, time, price (if set), "18 / 24" or "18 Anmeldungen", "Angemeldet (+2)" badge, "Abgesagt" struck through, "Ausgebucht"; toggle "Vergangene Spiele". `GameDetailScreen` with address (opens Maps), times, price, deadline, notes, count.
**Acceptance criteria:**
- [ ] German date/time/price formatting (unit tests: "SA 14.12.2026", "10:00 Uhr", "12,50 €")
- [ ] Empty state, loading and error states; fits the 320 dp emulator
- [ ] UI test: tile opens list, tap opens detail; screenshots of list and detail
**Verification:** CI build, unit and UI tests, screenshots
**Dependencies:** T1 · **Files:** `CalendarApi.kt`, `ApiModule.kt`, `feature/calendar/*`, `AppRoot.kt`, `HomeTiles.kt`, strings, drawable (flyer WebP), tests
**Size:** M

## Task 4: Sign up, change guests, cancel
**Description:** "Anmelden" on the detail opens `SignUpDialog` (guests 0–10 with +/−); signed-up members see "Gäste ändern" and "Abmelden" (with confirmation) until the deadline; closed, full and cancelled states hide the actions with a short reason. Server errors shown in German.
**Acceptance criteria:**
- [ ] Sign up with 2 guests → count and badge update; change and cancel work (UI test with fake API)
- [ ] After deadline / full / cancelled: no actions, reason shown
- [ ] `GAME_FULL` and `SIGNUP_CLOSED` from the server are shown as messages
**Verification:** CI unit and UI tests, screenshot of the dialog
**Dependencies:** T2, T3 · **Files:** `feature/calendar/*`, strings, tests
**Size:** M

## Task 5: Vorstand: game form and fields list
**Description:** FAB "Spiel anlegen" and "Bearbeiten" for `calendar.write`: `GameForm` with field dropdown (active fields), date and time pickers, end time, price, max. players, deadline, notes; "Spiel absagen" and "Löschen" (only without sign-ups). `FieldsScreen` ("Spielfelder verwalten"): add, edit, deactivate/reactivate, delete unused.
**Acceptance criteria:**
- [ ] Form validation mirrors the server (end after start, deadline before start, price format); server errors shown
- [ ] Mitglied sees no FAB, edit, cancel or fields entry (UI test)
- [ ] Vorstand creates a game with a field from the dropdown and it appears in the list (UI test); screenshots of form and fields list
**Verification:** CI unit and UI tests, screenshots
**Dependencies:** T3 · **Files:** `feature/calendar/*`, `AppRoot.kt`, strings, tests
**Size:** M

## Task 6: Vorstand: name list and signing members up or out
**Description:** On the game detail the Vorstand sees all sign-ups (name + guests, total) and can add a member (picker from active members) with guests, change guests, or remove a sign-up, also after the deadline.
**Acceptance criteria:**
- [ ] Names shown only for `calendar.write` (UI test: Mitglied sees only the count)
- [ ] Add, change and remove a member's sign-up update the list and count
- [ ] Screenshot of the Vorstand detail
**Verification:** CI unit and UI tests, screenshots
**Dependencies:** T2, T5 · **Files:** `feature/calendar/*`, strings, tests
**Size:** M

### Checkpoint: calendar complete
- [ ] All CI green, Benji's phone check, spec status DONE

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Time zones and DST shift game times | Wrong times shown | Store `timestamptz`, convert only in the app with `Europe/Vienna`; DST tests in backend and app |
| Flyer background makes text hard to read | Poor readability | Dark scrim over the image, tiles on solid surface colour; check screenshots |
| Names leak to members via a new endpoint | Privacy breach (decision 4) | Serializer-level rule plus a test that scans all member responses for names |
| Vercel previews still fail (Neon branch limit) | Red preview checks | Not code-related; GitHub Actions CI is the verifying check |

## Open Questions
None.
