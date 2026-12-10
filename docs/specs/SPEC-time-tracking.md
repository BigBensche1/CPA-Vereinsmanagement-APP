# Spec: time-tracking (Meine Stunden)

Status: DONE (merged 2026-12-10, PRs 24–32). Approved by Benji 2026-12-09 (his answers to the open questions are in "Decisions" below)
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decision 9. Depends on identity-roles and app-shell (both done). Feeds cpa-tokens and vorstand-dashboard.

## Objective

Members record the hours they work for the Verein (field maintenance, game-day set-up, repairs, organisation, …) in a few taps, see their own history and totals, and the Vorstand sees everyone's hours, can correct them, and maintains the list of activities. No approval step (decision 9). The hours are the basis for CPA Tokens (1 per 3 hours, changed 2026-12-10), which the cpa-tokens module builds next.

### User stories

1. As **any member**, I open the "Meine Stunden" tile and see my totals for this month and this year at the top, and below my entries, newest first, grouped by month.
2. As **any member**, I tap "+" and log an entry: date (default today), duration (hours + minutes), activity (dropdown from the Vorstand's list) and an optional note. It appears in my list immediately.
3. As **any member**, I tap one of my entries from the last 2 months to correct it, or delete it after a confirmation. Older entries are shown locked.
4. As **any member**, I can't see anyone else's hours (decision 9). If the Vorstand entered or changed one of my entries, I see "eingetragen von …" on it.
5. As **Vorstand**, I additionally see an "Alle Mitglieder" view: one tile per member with their total for the selected year (and this month), sorted by most hours, plus the club total.
6. As **Vorstand**, I tap a member in that view, see their entries for the year, and can add, change or delete entries for them (e.g. someone forgot), without the 2-month limit.
7. As **Vorstand**, I maintain the activity list ("Tätigkeiten verwalten"): add, rename, reorder, mark "Notiz Pflicht", deactivate/reactivate. Activities that are in use can't be deleted, only deactivated (old entries keep their activity).
8. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Duration**: hours and minutes in **15-minute steps**, at least 15 minutes, at most 24 hours per entry. Stored as whole minutes.
- **Date**: a calendar day (no clock times), never in the future. Days follow the club's time zone, Europe/Vienna.
- **2-month window (members)**: a member can create entries only for dates from *today minus 2 calendar months* up to today, and can edit or delete an entry only while its date is inside that window (an edit can't move it outside). Example: on 09.12.2026 the window starts on 09.10.2026.
- **Vorstand**: may create, edit and delete entries for any member, with no 2-month limit (dates still not in the future). The entry records who created and who last changed it.
- **Activity**: chosen from the Vorstand-maintained list; only active activities can be picked for new or changed entries. If the activity has "Notiz Pflicht" (e.g. *Sonstiges*), the note is required.
- **Starting list** (seeded once, the Vorstand can change it afterwards): Platzpflege, Aufbau/Abbau Spieltag, Spieltag-Orga, Material/Reparatur, Verwaltung/Orga, Sonstiges (Notiz Pflicht).
- **Note**: optional, up to 500 characters.
- **Privacy**: requests from a member for someone else's entry answer **404**, so ids can't be probed.
- **Deactivated members**: their entries stay and still count in the Vorstand totals; they are marked "deaktiviert".
- **No approval** (decision 9): an entry counts as soon as it is saved.
- **Tokens**: this module doesn't compute tokens. cpa-tokens will compute them on each member's **total** minutes (decision 4 below).

## Tech Stack

As identity-roles and app-shell. No new dependencies: Material 3 date picker and dropdown from Compose, Drizzle migration for the new tables.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI. Migrations run in the Vercel build (PR 12).

## Project Structure

- `backend/src/time/` – `entries.ts` (routes for entries), `overview.ts` (Vorstand totals), `activities.ts` (activity list), `service.ts` (rules incl. 2-month window), `dates.ts` (Europe/Vienna day helpers)
- `backend/src/db/schema.ts` + new migration (incl. seed of the starting list) – `time_activities`, `time_entries`
- `backend/src/permissions.ts` – new permission `time.all.write` (Vorstand)
- `backend/tests/time/` – route tests; `tests/matrix.test.ts` gets the new endpoints
- `android/.../feature/time/` – `MyTimeScreen` (my entries + totals), `TimeEntryForm`, `TimeOverviewScreen` + `MemberTimeScreen` (Vorstand), `ActivitiesScreen` (Vorstand), ViewModels, repository
- Home tile "Meine Stunden" gets its destination (no longer dimmed)

### Permissions

New permission **`time.all.write`** for Vorstand only: manage the activity list and create/edit/delete entries of other members. This adds one row to the identity-roles permission table. `time.all.read` (Vorstand) stays for the overview.

### Data model

```
time_activities  id uuid PK, name text NOT NULL (unique, case-insensitive), note_required bool NOT NULL default false,
                 active bool NOT NULL default true, sort_order int NOT NULL, created_at, updated_at
time_entries     id uuid PK, member_id FK members (cascade), work_date date NOT NULL,
                 minutes int NOT NULL CHECK (minutes BETWEEN 15 AND 1440 AND minutes % 15 = 0),
                 activity_id FK time_activities (restrict), note text NULL (≤ 500),
                 created_by FK members (set null), updated_by FK members (set null), created_at, updated_at
                 INDEX (member_id, work_date)
```

A later calendar module may add an optional link from an entry to a calendar date (decision 5); nothing is prepared for it now beyond keeping the table easy to extend.

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /time/activities` | `time.own.read` | active activities in list order; with `?all=true` (needs `time.all.write`) also inactive ones |
| `POST /time/activities` | `time.all.write` | add (name, noteRequired); appended at the end |
| `PATCH /time/activities/{id}` | `time.all.write` | rename, noteRequired, active, sortOrder |
| `DELETE /time/activities/{id}` | `time.all.write` | only if never used, else 409 `ACTIVITY_IN_USE` |
| `GET /time/entries?year=2026` | `time.own.read` | my entries for a year, newest first, each with `editable` (inside the window) |
| `GET /time/summary` | `time.own.read` | my minutes this month, this year, all time |
| `POST /time/entries` | `time.own.write` | create my entry (date, minutes, activityId, note); with `memberId` for someone else: needs `time.all.write` |
| `PATCH /time/entries/{id}` | `time.own.write` | change: own entry inside the window, or any entry with `time.all.write`; someone else's without it → 404 |
| `DELETE /time/entries/{id}` | `time.own.write` | delete, same rules as PATCH |
| `GET /time/overview?year=2026` | `time.all.read` | per member: name, status, minutes this year and this month; plus club total |
| `GET /time/members/{memberId}/entries?year=2026` | `time.all.read` | one member's entries |

Errors use the existing shape. New codes: `DATE_OUTSIDE_WINDOW` (member, older than 2 months), `ENTRY_LOCKED` (member edits an entry outside the window), `ACTIVITY_INACTIVE`, `ACTIVITY_IN_USE`, `NOTE_REQUIRED`.

## Code Style

As before. Validation lives in one Zod schema shared by create and update; the rules that need the database (activity active, note required, window, ownership) live in `service.ts`:

```ts
const EntrySchema = z.object({
  workDate: z.iso.date(),
  minutes: z.number().int().min(15).max(1440).multipleOf(15),
  activityId: z.uuid(),
  note: z.string().trim().max(500).optional(),
});

export function memberWindowStart(today: LocalDate): LocalDate {
  return today.minusMonths(2); // 09.12.2026 → 09.10.2026, 31.12. → 31.10., 30.04. → 28./29.02.
}
```

The Android form mirrors the rules so most errors show before saving, but the server is the authority.

## Testing Strategy

- **Permission matrix**: every new endpoint × every role combination (members: own endpoints; Vorstand: overview, member entries, activities, entries of others).
- **Backend integration**: create/edit/delete happy paths; validation (future date, 0 / 10 / 1445 minutes, inactive activity, note-required activity without note); 2-month window for members incl. month-end edge cases (31.12. → 31.10.; 30.04. → 28./29.02.) and Vienna midnight; member edits someone else's entry → 404; Vorstand creates/edits/deletes for another member outside the window and `created_by`/`updated_by` are set; activity CRUD, reorder, delete-in-use → 409, deactivate keeps old entries; summary and overview totals across month/year boundaries; deactivated member still in overview.
- **Android unit**: duration formatting ("2 Std 15 Min"), form validation incl. window, ViewModel states (loading, empty, error, saved, locked).
- **Android UI**: add entry → appears in list and totals update; edit and delete with confirmation; old entry shows locked; Mitglied has no "Alle Mitglieder" or "Tätigkeiten verwalten", Vorstand has both; Vorstand adds an entry for a member; tile "Meine Stunden" opens the screen.
- **Screenshots** (CI artifact): my hours with entries, empty state, entry form, Vorstand overview, member detail, activity list.

## Boundaries

- **Always:** check ownership, window and permissions on the server; validate every input with Zod; dates as calendar days in Europe/Vienna; German strings in `strings.xml`; reuse the app-shell components (CpaScaffold, CpaListTile, TileGrid, states).
- **Ask first:** changing duration rules or the 2-month window; any export of hours (CSV/PDF).
- **Never:** show a member another member's hours; delete an activity that entries use; compute or show token amounts here (cpa-tokens does that).

## Success Criteria

1. The "Meine Stunden" tile is enabled for every member and opens their hours.
2. A member can add entries for the last 2 months and edit/delete their own entries inside that window; the list and the month/year totals update right away; older entries are locked.
3. Invalid input (future date, older than 2 months, wrong duration step, missing required note, inactive activity) is rejected with a German message, in the app and by the API.
4. No member can read or change another member's entries through the app or the API (matrix + 404 tests).
5. The Vorstand sees totals per member and the club total for a selected year, opens one member's entries, and can add, change and delete entries for them.
6. The Vorstand maintains the activity list; members only see active activities in the dropdown; used activities can only be deactivated.
7. All existing tests still pass; new backend, unit and UI tests pass in CI; screenshots show the new screens in the CPA look.

## Decisions (Benji, 2026-12-09)

1. **Activities**: the Vorstand maintains the dropdown list of valid activities in the app (setup screen). The six activities above are only the starting list.
2. **Time window**: members can create and edit entries up to **2 months** in the past.
3. **Vorstand corrections**: yes, the Vorstand can add, change and delete entries for other members.
4. **Tokens**: always computed on the member's **total** (for cpa-tokens).
5. **Link**: an entry should later link to a **date in the general calendar** (added with the calendar module), not to a game specifically.

## Open Questions

None. Assumption, correct me if wrong: the 2-month window applies to members only; the Vorstand can correct entries of any age.
