# Spec: points for CPA Tokens (module `cpa-tokens`, new earning rule)

Status: DONE 2026-12-29. Merged (PRs 120–123), live, fresh start ran, checked on the phone by Benji.
This changes how tokens are earned in [SPEC-cpa-tokens](SPEC-cpa-tokens.md), which says "1 token per 3 hours on the total" (decision 4).
Hours are still logged as in [SPEC-time-tracking](SPEC-time-tracking.md). The to-do is in tasks/todo-cpa-tokens.md (Benji 2026-12-13).

## Objective

Not every hour should count the same. Organising an event is worth more than a regular duty, and recruiting a member is worth a lot.
Members therefore collect **points**, and **10 points = 1 token**. How many points an entry gives is set per **activity** (the "Tätigkeit" dropdown in Meine Stunden), so the Vorstand can change it without an app update.

### Benji's rule (2026-12-29)

| Activity | Points |
|---|---|
| Spieltag, at least 3 hours | 1 point |
| Stammtisch | 1 point |
| Orga (organising an event) | 2 points (flat) |
| Dienst (regular work) | set by the Vorstand, e.g. 0.1 points per hour (decision 1) |
| Recruiting a new member | 5 points, set by the Vorstand, booked automatically (decision 3) |

### User stories

1. As a **member**, I log my time as today: day, duration, activity.
   - Each entry earns points according to its activity.
   - I don't see points anywhere except one line in my token overview: **"noch X Punkte bis zum nächsten Token"**. It replaces today's "noch X Std bis zum nächsten Token".
2. As **Vorstand**, I set up each activity under "Tätigkeiten" with one of two point modes:
   - **Pauschal**: a fixed number of points per entry, for example Orga 2. It can have an optional **minimum duration**: for example, Spieltag gives 1 point only from 3 hours on, and shorter entries give 0.
   - **Pro Stunde**: points per hour, for example Dienst 0.1. The minutes count exactly: 90 minutes at 0.1 per hour is 0.15 points.
   - **Keine Punkte**: the entry is only logged, for hours that shouldn't earn anything.
3. As **any member or the Vorstand**, I see tokens as before: balance, earned, spent, bookings. "Earned" now comes from points.
4. When the Vorstand changes an activity's points, the change applies to all counted entries of that activity.
5. As **Vorstand**, when I invite a new Mitglied, I can pick **"Angeworben von"**, the member who recruited them. That member gets the recruiting points (5 by default, set by the Vorstand under Tätigkeiten).
   - The field is also shown and can be changed on the member under Mitglieder. If it changes, the points move to the new recruiter.
   - Guests (Gast) can't be "angeworben", and nobody can recruit themselves.
6. **Fresh start** (decision 4): when this goes live, **all logged hours and all token bookings are deleted** from the live database, for good. Everyone starts at 0 hours, 0 points and 0 tokens. Activities, members and everything else stay.

### Rules

- **Earned tokens** = floor(total points of the member / 10). Points add up over all entries, so 0.15 + 0.15 + … carries over, just like minutes do today.
- Points are stored exactly in thousandths, so 0.1 per hour stays exact to the minute. They are never shown with more than one decimal.
- Bookings (spend, bonus, correction, cancel) stay in tokens, exactly as today.
- Only the Vorstand (`time.all.write`) changes point settings. Members can't see the settings, only the "Punkte bis zum nächsten Token" line.

## Structure (sketch)

- **Backend:**
  - `time_activities` gets `points_mode` (NONE | FLAT | PER_HOUR, default NONE), `points_milli` (points × 1000) and `min_minutes` (nullable). Migration 0018.
  - Existing activities stay as they are (decision 2) and start with "Keine Punkte" until the Vorstand sets them up.
  - `members.recruited_by` (nullable FK, not self, not for GAST). A one-row `token_settings` table holds `recruit_points_milli` (default 5000).
  - Earned points = points from all my entries + recruiting points for each non-guest member who names me under "Angeworben von".
  - Migration 0018 also runs `DELETE FROM time_entries` and `DELETE FROM token_bookings` (decision 4). It runs once, on the first production deploy after the merge.
  - `tokens/service.ts`: earned = floor(sum of points per entry / 10 000 milli-points); `pointsToNext` replaces `minutesToNext`.
  - `GET /time/activities` returns the point settings to the Vorstand only.
- **App:**
  - The activity form (Vorstand) gets a mode chooser, a points field and a minimum duration.
  - The token overview shows "noch X Punkte bis zum nächsten Token".

## Testing strategy

- **Backend:**
  - each mode: flat, flat with minimum (2:59 → 0, 3:00 → 1), per hour (90 min at 0.1 → 0.15), none
  - totals carry over across entries
  - 10 points → 1 token
  - changing an activity's points changes the earned tokens
  - members don't get the settings
  - `/me` balance equals `/tokens` balance
- **App:**
  - unit tests for "Punkte bis zum nächsten Token" formatting
  - UI test for the activity form
  - one UI and screenshot run per stack

## Boundaries

- Ask first: anything that turns tokens into money, or changes the balance of a member without a booking. The one-time delete (decision 4) is approved and runs only through migration 0018.
- Never: show points per entry to members (Benji: points are hidden).

## Decisions (Benji, 2026-12-29)

1. Point amounts, including Dienst, are set up per activity by the Vorstand; nothing is fixed in code.
2. Activities stay as they are for now; the point setup is added to the Tätigkeiten list.
3. Recruiting points go to the member named in a new **"Angeworben von"** field on the Mitglied, set when the new member is added.
4. Fresh start: "Flush current postings and let's start fresh". On the decision card Benji chose **"Delete hours and bookings"**: all time entries and token bookings are deleted for good when this goes live.
5. Spieltag stays a regular time entry for now.
