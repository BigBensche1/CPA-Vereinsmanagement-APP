# Spec: points for CPA Tokens (module `cpa-tokens`, new earning rule)

Status: DRAFT 2026-12-29, waiting for Benji's answers (see "Open questions").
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
| Dienst (regular work) | 1 point, or 0.1 points per hour (question 1) |
| Recruiting a new member | 5 points |

### User stories

1. As a **member**, I log my time as today: day, duration, activity.
   - Each entry earns points according to its activity.
   - I don't see points anywhere except one line in my token overview: **"noch X Punkte bis zum nächsten Token"**. It replaces today's "noch X Std bis zum nächsten Token".
2. As **Vorstand**, I set up each activity under "Tätigkeiten" with one of two point modes:
   - **Pauschal**: a fixed number of points per entry, for example Orga 2. It can have an optional **minimum duration**: for example, Spieltag gives 1 point only from 3 hours on, and shorter entries give 0.
   - **Pro Stunde**: points per hour, for example Dienst 0.1. The minutes count exactly: 90 minutes at 0.1 per hour is 0.15 points.
   - **Keine Punkte**: the entry is only logged, for hours that shouldn't earn anything.
3. As **any member or the Vorstand**, I see tokens as before: balance, earned, spent, bookings. "Earned" now comes from points.
4. When the Vorstand changes an activity's points, the change applies to all entries of that activity, including old ones (question 4).

### Rules

- **Earned tokens** = floor(total points of the member / 10). Points add up over all entries, so 0.15 + 0.15 + … carries over, just like minutes do today.
- Points are stored exactly in thousandths, so 0.1 per hour stays exact to the minute. They are never shown with more than one decimal.
- Bookings (spend, bonus, correction, cancel) stay in tokens, exactly as today.
- Only the Vorstand (`time.all.write`) changes point settings. Members can't see the settings, only the "Punkte bis zum nächsten Token" line.

## Structure (sketch)

- **Backend:**
  - `time_activities` gets `points_mode` (NONE | FLAT | PER_HOUR), `points_milli` (points × 1000) and `min_minutes` (nullable). Migration 0018.
  - Seed the activities from the table above (question 2).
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

- Ask first: anything that turns tokens into money, or changes the balance of a member without a booking.
- Never: show points per entry to members (Benji: points are hidden).

## Open questions

1. **Dienst**: you wrote both "Dienst = 1 point" and "Regular work = 0.1 points per hour". Which is it, 1 point per entry, or 0.1 points per hour (so 10 hours = 1 point)?
2. **Activities**: today the list is Platzpflege, Aufbau/Abbau Spieltag, Spieltag-Orga, Material/Reparatur, Verwaltung/Orga, Sonstiges. Should I rename it to your list?
   - My suggestion: Spieltag (1 flat, from 3 h), Stammtisch (1 flat), Orga (2 flat), Dienst (question 1), Mitgliederwerbung (5 flat).
   - Which points should the existing ones give? Or should they move into these, for example Platzpflege and Material/Reparatur into Dienst?
3. **Recruiting**: who books the 5 points? Can a member log "Mitgliederwerbung" themselves, or does only the Vorstand book it for them, for example when the new member's invite is created?
4. **Past entries**: should the new rule recount everything already logged, which changes today's balances? Or should it start on 1 January 2027, with today's earned tokens kept as they are?
5. **Spieltag**: is a time entry with activity "Spieltag" OK? Or should the point come automatically from the game sign-up, or from being checked in on the game day?
