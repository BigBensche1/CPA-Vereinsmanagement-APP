# Spec: time-tracking (Meine Stunden)

Status: DRAFT, waiting for Benji's approval (see "Open Questions")
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decision 9. Depends on identity-roles and app-shell (both done). Feeds cpa-tokens and vorstand-dashboard.

## Objective

Members record the hours they work for the Verein (field maintenance, game-day set-up, repairs, organisation, …) in a few taps, see their own history and totals, and the Vorstand sees everyone's hours and totals. No approval step (decision 9). The hours are the basis for CPA Tokens (5 per hour), which the cpa-tokens module builds next.

### User stories

1. As **any member**, I open the "Meine Stunden" tile and see my totals for this month and this year at the top, and below my entries, newest first, grouped by month.
2. As **any member**, I tap "+" and log an entry: date (default today), duration (hours + minutes), activity (from a list) and an optional note. It appears in my list immediately.
3. As **any member**, I tap one of my entries to correct it, or delete it after a confirmation.
4. As **any member**, I can't see anyone else's hours (decision 9).
5. As **Vorstand**, I additionally see an "Alle Mitglieder" view: one tile per member with their total for the selected year (and this month), sorted by most hours, plus the club total.
6. As **Vorstand**, I tap a member in that view and see their entries for the year (read only).
7. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Duration**: hours and minutes in **15-minute steps**, at least 15 minutes, at most 24 hours per entry. Stored as whole minutes.
- **Date**: a calendar day (no clock times), not in the future, at most 1 year back. Days follow the club's time zone, Europe/Vienna.
- **Activity**: one of a fixed list (see Open Question 1): *Platzpflege, Aufbau/Abbau Spieltag, Spieltag-Orga, Material/Reparatur, Verwaltung/Orga, Sonstiges*. With *Sonstiges* the note is required.
- **Note**: optional, up to 500 characters.
- **Edit/delete**: a member can edit or delete only their own entries (see Open Question 2 for a time limit). Requests for someone else's entry answer **404**, so ids can't be probed.
- **Deactivated members**: their entries stay and still count in the Vorstand totals; they are marked "deaktiviert".
- **No approval** (decision 9): an entry counts as soon as it is saved.
- **Tokens**: this module doesn't compute tokens. Because entries are in 15-minute steps, cpa-tokens can use "5 per hour, 1 per 12 minutes, rounded down" on each member's total (see Open Question 4).

## Tech Stack

As identity-roles and app-shell. No new dependencies: Material 3 date picker from Compose, Drizzle migration for the new table.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI. Migrations run in the Vercel build (PR 12).

## Project Structure

- `backend/src/time/` – `routes.ts` (own entries), `admin-routes.ts` (Vorstand views), `service.ts`, `activities.ts`
- `backend/src/db/schema.ts` + new migration – `time_entries` table
- `backend/tests/time/` – route tests; `tests/matrix.test.ts` gets the new endpoints
- `android/.../feature/time/` – `TimeScreen` (my entries + totals), `TimeEntryForm`, `TimeOverviewScreen` (Vorstand), ViewModels, repository
- Home tile "Meine Stunden" gets its destination (no longer dimmed)

### Data model

```
time_entries  id uuid PK, member_id FK members (cascade), work_date date NOT NULL,
              minutes int NOT NULL CHECK (minutes BETWEEN 15 AND 1440 AND minutes % 15 = 0),
              activity text NOT NULL (one of the fixed list, checked in the API),
              note text NULL (≤ 500), created_at, updated_at
              INDEX (member_id, work_date)
```

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /time/activities` | `time.own.read` | the activity list (so the app has no hard-coded copy) |
| `GET /time/entries?year=2026` | `time.own.read` | my entries for a year, newest first |
| `GET /time/summary` | `time.own.read` | my minutes this month, this year, all time |
| `POST /time/entries` | `time.own.write` | create (date, minutes, activity, note) |
| `PATCH /time/entries/{id}` | `time.own.write` | change my own entry; someone else's → 404 |
| `DELETE /time/entries/{id}` | `time.own.write` | delete my own entry; someone else's → 404 |
| `GET /time/overview?year=2026` | `time.all.read` | per member: name, status, minutes this year and this month; plus club total |
| `GET /time/members/{memberId}/entries?year=2026` | `time.all.read` | one member's entries (read only) |

Errors use the existing shape, e.g. `{ "error": { "code": "VALIDATION", "message": "Datum liegt in der Zukunft." } }`.

## Code Style

As before. Validation lives in one Zod schema shared by create and update:

```ts
const EntrySchema = z.object({
  workDate: z.iso.date(),
  minutes: z.number().int().min(15).max(1440).multipleOf(15),
  activity: z.enum(ACTIVITIES),
  note: z.string().trim().max(500).optional(),
}).refine((e) => e.activity !== "SONSTIGES" || !!e.note, { path: ["note"], message: "Bitte kurz beschreiben." });
```

The Android form mirrors the rules so most errors show before saving, but the server is the authority.

## Testing Strategy

- **Permission matrix**: every new endpoint × every role combination (Mitglied may use own endpoints, only Vorstand overview/member entries).
- **Backend integration**: create/edit/delete happy paths; validation (future date, > 1 year back, 0 / 10 / 1445 minutes, Sonstiges without note); editing someone else's entry → 404; summary and overview totals across month/year boundaries in Europe/Vienna; deactivated member still in overview.
- **Android unit**: duration formatting ("2 Std 15 Min"), form validation, ViewModel state (loading, empty, error, saved).
- **Android UI**: add entry → appears in list and totals update; edit and delete with confirmation; Mitglied has no "Alle Mitglieder" view, Vorstand has; tile "Meine Stunden" opens the screen.
- **Screenshots** (CI artifact): my hours with entries, empty state, entry form, Vorstand overview.

## Boundaries

- **Always:** check ownership on the server; validate every input with Zod; dates as calendar days in Europe/Vienna; German strings in `strings.xml`; reuse the app-shell components (CpaScaffold, CpaListTile, TileGrid, states).
- **Ask first:** changing the activity list or duration rules after release; any export of hours (CSV/PDF); letting the Vorstand change other members' entries.
- **Never:** show a member another member's hours; compute or show token amounts here (cpa-tokens does that).

## Success Criteria

1. The "Meine Stunden" tile is enabled for every member and opens their hours.
2. A member can add, edit and delete their own entries; the list and the month/year totals update right away.
3. Invalid input (future date, wrong duration step, missing note for Sonstiges) is rejected with a German message, in the app and by the API.
4. No member can read or change another member's entries through the app or the API (matrix + 404 tests).
5. The Vorstand sees totals per member and the club total for a selected year, and can open one member's entries read-only.
6. All existing tests still pass; new backend, unit and UI tests pass in CI; screenshots show the new screens in the CPA look.

## Open Questions

1. **Activities**: is the fixed list above right (Platzpflege, Aufbau/Abbau Spieltag, Spieltag-Orga, Material/Reparatur, Verwaltung/Orga, Sonstiges)? Or should the Vorstand maintain the list in the app (more work, its own screen)? *My suggestion: fixed list for v1, change it in code when needed.*
2. **Editing old entries**: may members edit/delete their entries forever, or only for e.g. 30 days (so totals and tokens don't change later)? *My suggestion: 30 days; older entries are locked for members.*
3. **Vorstand corrections**: should the Vorstand be able to add, change or delete entries **for** other members (e.g. someone forgot)? *My suggestion: not in v1, the member does it themselves.*
4. **Tokens on totals**: cpa-tokens counts 5 tokens per hour. With 15-minute steps, should tokens be calculated per entry (15 min = 1 token, rest lost) or on the member's total (1 per 12 min of the sum)? *My suggestion: on the total, so nothing gets lost. Only noted here, decided in cpa-tokens.*
5. **Link to games**: should an entry optionally reference a game from the Spielkalender (e.g. "Aufbau for game on 14.03.")? *My suggestion: not now; calendar isn't built yet. Can be added later without breaking anything.*
