# Spec: calendar (Spielkalender)

Status: DRAFT, waiting for Benji's approval (open questions at the end)
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decisions 14, 18 and 20. Depends on identity-roles and app-shell (both done). Later used by inventory (reservations and hand-outs are always tied to a game, decisions 16/17) and by time-tracking (link an entry to a calendar date, time-tracking decision 5).

## Objective

Everyone in the Verein sees the upcoming Airsoft games and other club dates in one place, styled like the CPA event flyer, and signs up for games with one tap, bringing guests if they like. The Vorstand plans games on fields from a maintained list and always knows how many people are coming.

### User stories

1. As **any member**, I open the "Spielkalender" tile and see the **next games** in flyer style: the flyer background with an "AIRSOFT EVENT" style headline, then one tile per game with **field, date and time, price (only if entered) and number signed up**.
2. As **any member**, I switch to **"Alle Termine"** and see games and other club dates (e.g. Arbeitseinsatz, Jahreshauptversammlung) as a list grouped by month, with a month switcher. Past dates stay reachable by going back month by month.
3. As **any member**, I tap a game and see its details: field with address (tap opens the address in Google Maps), date, start and end time, price, notes from the Vorstand, number signed up, and the list of people signed up (names, plus "+2 Gäste").
4. As **any member**, I tap **"Anmelden"** on a game, optionally enter how many **guests** I bring (0–10), and my sign-up counts towards the total right away. I can change the guest number or **cancel** my sign-up until the game starts (assumption, see open question 2).
5. As **any member**, I see on each game tile whether I'm signed up.
6. As **Vorstand**, I create, edit and delete games: field (dropdown from the fields list), date, start time, end time (optional), price in € (optional), max. players (optional), sign-up deadline (optional), notes (optional).
7. As **Vorstand**, I create, edit and delete other **club dates** ("Vereinstermin"): title, date, start time (or "ganztägig"), end time, place (free text), notes. No sign-ups.
8. As **Vorstand**, I maintain the **fields list** ("Spielfelder verwalten"): name, address, optional notes (e.g. parking). Fields in use by a game can't be deleted, only deactivated.
9. As **Vorstand**, I can sign up or remove a member for a game on their behalf (e.g. someone called me).
10. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Games** have a field, a date, a start time and optional end time, price, max. players, sign-up deadline and notes. Times are local Europe/Vienna; stored as `timestamptz`.
- **Price**: optional, 0–999.99 €, shown as "15 €" or "12,50 €"; nothing shown if empty. The app does not collect money (finances is a later module).
- **Sign-up count** = number of signed-up members + all their guests.
- **Max. players** (optional): a sign-up or guest change that would exceed it is rejected with `GAME_FULL`. The tile shows "18 / 24".
- **Sign-up deadline** (optional, default = game start): after it, members can no longer sign up, change or cancel; the Vorstand still can.
- **Past games** (start time passed) are read-only for members.
- **Cancelled games**: the Vorstand can mark a game "abgesagt" instead of deleting it once people are signed up; it stays visible, struck through, with no sign-up. Deleting a game with sign-ups is not allowed (409 `GAME_HAS_SIGNUPS`).
- **Fields**: unique name; only active fields can be picked for new or changed games.
- **Privacy**: members see the names of other members signed up for a game (needed to organise lifts and teams); guests are shown only as a number. Nothing is public outside the app (the public web page is a later to-do, decision 14).
- **Push notifications** for new games come with the notifications module, not here.

## Tech Stack

As before. No new dependencies: Compose Material 3 date and time pickers. The flyer background is `docs/design/flyer-airsoft-event.jpg`, cropped and compressed to a WebP background image in the app (the flyer's own text is not reused).

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/calendar/` – `fields.ts`, `games.ts`, `events.ts`, `signups.ts` (routes), `service.ts` (rules: capacity, deadline, ownership)
- `backend/src/db/schema.ts` + migration `0004_calendar.sql` – `fields`, `games`, `game_signups`, `club_events`
- `backend/tests/calendar/` – route tests; permission matrix extended
- `android/.../feature/calendar/` – `GameCalendarScreen` (flyer list), `AllDatesScreen` (month list), `GameDetailScreen`, `SignUpDialog`, `GameForm`, `EventForm`, `FieldsScreen`, ViewModels, `CalendarApi`
- Home tile "Spielkalender" gets its destination

### Permissions

No new permissions: `calendar.read` (all members) for viewing and signing **themselves** up; `calendar.write` (Vorstand) for games, club dates, fields and sign-ups of others.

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
club_events    id uuid PK, title text NOT NULL (≤ 100), starts_at timestamptz NOT NULL, ends_at timestamptz NULL,
               all_day bool NOT NULL default false, place text NULL, notes text NULL (≤ 1000),
               created_by FK members (set null), created_at, updated_at   INDEX (starts_at)
```

Capacity is checked inside a transaction that locks the game row (`FOR UPDATE`), the same way as token spends.

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /calendar/games/upcoming` | `calendar.read` | next games (not past), each with field, price, counts, `signedUp`, `myGuests` |
| `GET /calendar?month=2026-12` | `calendar.read` | games and club dates of one month, merged by start time |
| `GET /calendar/games/{id}` | `calendar.read` | game detail incl. sign-up list (names + guests) |
| `PUT /calendar/games/{id}/signup` | `calendar.read` | sign myself up or change guests `{guests}`; with `memberId` needs `calendar.write` |
| `DELETE /calendar/games/{id}/signup` | `calendar.read` | cancel my sign-up; `?memberId=` needs `calendar.write` |
| `POST/PATCH/DELETE /calendar/games[/{id}]` | `calendar.write` | manage games; PATCH `{cancelled:true}` cancels |
| `POST/PATCH/DELETE /calendar/events[/{id}]` | `calendar.write` | manage club dates |
| `GET /calendar/fields` | `calendar.read` | active fields; `?all=true` with `calendar.write` |
| `POST/PATCH/DELETE /calendar/fields[/{id}]` | `calendar.write` | manage fields; delete in use → 409 `FIELD_IN_USE` |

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
- **Backend integration**: game/event/field CRUD; end before start rejected; inactive field rejected; sign-up, change guests, cancel; capacity incl. guests and two concurrent sign-ups for the last spot (only one wins); deadline and past game → `SIGNUP_CLOSED` for members but allowed for Vorstand; cancelled game; delete with sign-ups → 409; month listing across month boundaries and Vienna DST change (last Sunday of March/October).
- **Android unit**: price and date/time formatting (German), form validation, counts "18 / 24".
- **Android UI**: Mitglied sees games and signs up with guests, count updates, cancels; no edit buttons for Mitglied; Vorstand creates a game with a field from the dropdown; full game disables "Anmelden"; flyer screen fits the 320 dp CI emulator.
- **Screenshots**: flyer game list, all dates, game detail with sign-ups, sign-up dialog, game form, fields list.

## Boundaries

- **Always:** check capacity and deadline on the server in a transaction; times in Europe/Vienna; German strings; reuse app-shell components; tile style with 8 dp gaps.
- **Ask first:** anything public outside the app; collecting money for games; changing the privacy rule for sign-up names.
- **Never:** let members edit games, fields or other members' sign-ups; delete a game that has sign-ups.

## Success Criteria

1. The "Spielkalender" tile opens the flyer-style list of upcoming games showing field, date/time, price (if set) and sign-up count.
2. Members sign up with 0–10 guests, change or cancel, and counts update immediately; limits (max. players, deadline, past or cancelled game) are enforced in the app and API.
3. "Alle Termine" shows games and club dates per month.
4. The Vorstand manages games, club dates and the fields list, and can sign members up or remove them.
5. Members can't change games, fields or others' sign-ups (matrix tests).
6. All tests pass in CI; screenshots show the new screens in the CPA look.

## Open Questions

1. **Max. players and sign-up deadline**: should both exist as optional fields per game (as drafted), or do you want neither for now?
2. **Cancelling**: can members cancel their own sign-up until the deadline (as drafted)?
3. **Sharing**: should the game list be shareable as an image (e.g. for WhatsApp)? Drafted as **not in v1**; it could be a small follow-up.
4. **Names**: may every member see who else is signed up (as drafted), or only the count, with names visible to the Vorstand only?
5. **Club dates**: are other club dates (Arbeitseinsatz, JHV, …) wanted in this module (as drafted), or games only?
