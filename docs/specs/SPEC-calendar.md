# Spec: calendar (Spielkalender)

Status: DONE (merged 2026-12-11, PRs 41–47; phone check by Benji 2026-12-11). Approved by Benji 2026-12-10 (his answers are in "Decisions" at the end)
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decisions 14, 18 and 20. Depends on identity-roles and app-shell (both done). Later used by inventory (reservations and hand-outs are always tied to a game, decisions 16/17), by the future **Vereinskalender** (decision 5 below) and by time-tracking (link an entry to a calendar date, time-tracking decision 5).

## Objective

Everyone in the Verein sees the upcoming Airsoft games, styled like the CPA event flyer, and signs up with one tap, bringing guests if they like. The Vorstand plans games on fields from a maintained list and always knows who is coming. This module covers **games only**; other club dates get their own "Vereinskalender" later (decision 5).

### User stories

1. As **any member**, I open the "Spielkalender" tile and see the **next games** in flyer style: the flyer background with an "AIRSOFT EVENT" style headline, then **one tile per game with the date in the tile header** (e.g. "SA 14.12.2026"), and below it the **field, start time, price (only if entered) and number of people signed up** ("18 / 24" when there is a max.).
2. As **any member**, I switch to **"Vergangene Spiele"** to see past games, newest first.
3. As **any member**, I tap a game and see its details: field with address (tap opens it in Google Maps), date, start and end time, price, notes from the Vorstand, sign-up deadline, and the **number** of people signed up. I don't see who else signed up (decision 4). Layout (Benji, 2026-12-12): field, address, field notes and the sign-up deadline are part of the top game tile, with "Karte" on its right; there are no separate field and deadline tiles.
4. As **any member**, I tap **"Anmelden"** on a game, optionally enter how many **guests** I bring (0–10), and the total updates right away. I can change the guest number or **cancel** my sign-up until the sign-up deadline (decision 2).
5. As **any member**, I see on each game tile whether I'm signed up (and with how many guests).
6. As **Vorstand**, I create, edit, cancel and delete games: field (dropdown from the fields list), date, start time, end time (optional), price in € (optional), **max. players** (optional), **sign-up deadline** (optional), notes (optional).
7. As **Vorstand**, I see the **list of names** signed up for a game, each with their guests, and can sign a member up or remove them (e.g. someone called me).
8. As **Vorstand**, I maintain the **fields list** ("Spielfelder verwalten"): name, address, optional notes (e.g. parking). Fields used by a game can't be deleted, only deactivated.
9. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Games** have a field, a date, a start time and optional end time, price, max. players, sign-up deadline and notes. Times are local Europe/Vienna, stored as `timestamptz`.
- **Price**: optional, 0–999.99 €, shown as "15 €" or "12,50 €"; nothing shown if empty. The app doesn't collect money (finances is a later module).
- **Sign-up count** = signed-up members + all their guests.
- **Max. players** (optional, counts guests): a sign-up or guest change that would exceed it is rejected with `GAME_FULL`; a full game shows "Ausgebucht" and no "Anmelden".
- **Sign-up deadline** (optional; if empty, the game's start time): after it, members can no longer sign up, change or cancel. The Vorstand still can.
- **Past games** (start time passed) are read-only for members.
- **Cancelled games**: the Vorstand marks a game "abgesagt" instead of deleting it once people are signed up; it stays visible, struck through, with no sign-up. Deleting a game with sign-ups is rejected (409 `GAME_HAS_SIGNUPS`).
- **Fields**: unique name; only active fields can be picked for new or changed games.
- **Privacy**: only the Vorstand sees who is signed up. Members see the total and their own sign-up. The API never sends other members' names to non-Vorstand callers. Nothing is public outside the app (the public web page is a later to-do, decision 14 in the map).
- **Push notifications** for new games come with the notifications module, not here.

## Tech Stack

As before. No new dependencies: Compose Material 3 date and time pickers. The flyer background is `docs/design/flyer-airsoft-event.jpg`, cropped and compressed to a WebP background in the app (the flyer's own text is not reused).

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/calendar/` – `fields.ts`, `games.ts`, `signups.ts` (routes), `service.ts` (rules: capacity, deadline, privacy)
- `backend/src/db/schema.ts` + migration `0004_calendar.sql` – `fields`, `games`, `game_signups`
- `backend/tests/calendar/` – route tests; permission matrix extended
- `android/.../feature/calendar/` – `GameCalendarScreen` (flyer list + past games), `GameDetailScreen`, `SignUpDialog`, `GameForm`, `FieldsScreen`, ViewModels, `CalendarApi`
- Home tile "Spielkalender" gets its destination

### Permissions

No new permissions: `calendar.read` (all members) for viewing and signing **themselves** up; `calendar.write` (Vorstand) for games, fields, the name list and sign-ups of others.

### Data model

```
fields         id uuid PK, name text NOT NULL unique (case-insensitive), address text NOT NULL,
               notes text NULL, active bool NOT NULL default true, created_at, updated_at
games          id uuid PK, field_id FK fields (restrict), starts_at timestamptz NOT NULL, ends_at timestamptz NULL,
               price_cents int NULL CHECK (0..99999), max_players int NULL CHECK (> 0),
               signup_deadline timestamptz NULL, notes text NULL (≤ 1000), cancelled_at timestamptz NULL,
               created_by FK members (set null), created_at, updated_at   INDEX (starts_at)
game_signups   game_id FK games (cascade), member_id FK members (cascade), guests int NOT NULL default 0 CHECK (0..10),
               created_by FK members (set null), created_at, updated_at   PK (game_id, member_id)
```

Capacity is checked in a transaction that locks the game row (`FOR UPDATE`), like token spends.

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /calendar/games?when=upcoming\|past` | `calendar.read` | games with field, price, `signedUpCount`, `maxPlayers`, `signupOpen`, `mySignup` |
| `GET /calendar/games/{id}` | `calendar.read` | game detail; `signups` (names + guests) only with `calendar.write` |
| `PUT /calendar/games/{id}/signup` | `calendar.read` | sign myself up or change guests `{guests}`; `{memberId}` needs `calendar.write` |
| `DELETE /calendar/games/{id}/signup` | `calendar.read` | cancel my sign-up; `?memberId=` needs `calendar.write` |
| `POST /calendar/games`, `PATCH/DELETE /calendar/games/{id}` | `calendar.write` | manage games; PATCH `{cancelled: true}` cancels |
| `GET /calendar/fields` | `calendar.read` | active fields; `?all=true` with `calendar.write` |
| `POST /calendar/fields`, `PATCH/DELETE /calendar/fields/{id}` | `calendar.write` | manage fields; delete in use → 409 `FIELD_IN_USE` |

New error codes: `GAME_FULL`, `SIGNUP_CLOSED` (deadline passed or game started), `GAME_CANCELLED`, `GAME_HAS_SIGNUPS`, `FIELD_IN_USE`, `FIELD_INACTIVE`.

## Code Style

As in earlier modules. One Zod schema per resource shared by create and update; database rules (capacity, deadline, field active) in `service.ts`:

```ts
const GameSchema = z.object({
  fieldId: z.uuid(),
  startsAt: z.iso.datetime({ offset: true }),
  endsAt: z.iso.datetime({ offset: true }).optional(),
  priceCents: z.number().int().min(0).max(99_999).optional(),
  maxPlayers: z.number().int().min(1).max(500).optional(),
  signupDeadline: z.iso.datetime({ offset: true }).optional(),
  notes: z.string().trim().max(1000).optional(),
});
```

## Testing Strategy

- **Permission matrix**: every new endpoint × role combination.
- **Backend integration**: game and field CRUD; end before start and deadline after start rejected; inactive field rejected; sign-up, change guests, cancel; capacity incl. guests and two concurrent sign-ups for the last spot (only one wins); deadline and past game → `SIGNUP_CLOSED` for members but allowed for Vorstand; cancelled game; delete with sign-ups → 409; members never receive other members' names; upcoming/past split around now and the Vienna DST change.
- **Android unit**: price and date/time formatting (German), form validation, counts "18 / 24".
- **Android UI**: Mitglied sees games, signs up with guests, count updates, cancels; Mitglied sees no names and no edit buttons; Vorstand creates a game with a field from the dropdown and sees the name list; full game shows "Ausgebucht"; flyer screen fits the 320 dp CI emulator.
- **Screenshots**: flyer game list, game detail (member and Vorstand), sign-up dialog, game form, fields list.

## Boundaries

- **Always:** check capacity, deadline and privacy on the server; times in Europe/Vienna; German strings; reuse app-shell components; tile style with 8 dp gaps.
- **Ask first:** anything public outside the app; collecting money for games; showing sign-up names to members.
- **Never:** let members edit games, fields or other members' sign-ups; send other members' names to non-Vorstand callers; delete a game that has sign-ups.

## Success Criteria

1. The "Spielkalender" tile opens the flyer-style list of upcoming games: one tile per game with the date in the header, field, time, price (if set) and sign-up count.
2. Members sign up with 0–10 guests, change or cancel until the deadline, and counts update immediately; max. players, deadline, past and cancelled games are enforced in the app and API.
3. Members see only counts; the Vorstand sees names and can sign members up or remove them.
4. The Vorstand manages games and the fields list.
5. Members can't change games, fields or others' sign-ups (matrix tests).
6. All tests pass in CI; screenshots show the new screens in the CPA look.

## Decisions (Benji, 2026-12-10)

1. **Max. players and sign-up deadline**: yes, both as optional fields per game.
2. **Cancelling**: members can cancel their own sign-up (until the deadline).
3. **Share as image**: later, not in v1 (to-do).
4. **Names**: only the Vorstand sees who signed up; everyone else sees only the number of people.
5. **Club dates**: not in this module. A separate **"Vereinskalender"** comes later (to-do) for other club dates; there, games are also shown, marked with the CPA symbol. In the Spielkalender, games are a list of tiles with the date in the tile header.

## Open Questions

None.
