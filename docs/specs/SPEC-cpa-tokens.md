# Spec: cpa-tokens (CPA Tokens)

Status: DRAFT, waiting for Benji's review (assumptions and open questions at the end)
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decisions 10 and 19. Depends on time-tracking and app-shell (both done).

## Objective

Members earn CPA Tokens for the hours they log (5 tokens per hour) and can spend them. Every member sees their balance as the poker chip top right on every screen and, on tapping it, an overview of what they earned and spent. The Vorstand books spends (and bonus or correction bookings) and sees every member's balance.

### User stories

1. As **any member**, I see my real token balance in the chip top right on every screen (today it always shows 0).
2. As **any member**, I tap the chip and see my token overview: balance big, below "verdient" (from hours) and "ausgegeben", and my history: one line per month with tokens earned from hours, plus every booking (spend, bonus, correction) with date, amount, reason and who booked it.
3. As **any member**, when I log, change or delete hours, my balance follows right away (it's computed from my total hours).
4. As **Vorstand**, I open "Tokens – alle Mitglieder": one tile per member with balance, earned and spent, sorted by balance, plus club totals.
5. As **Vorstand**, I open a member and book: **Ausgabe** (spend, e.g. "Leihgebühr Spieltag 14.12."), **Bonus** (extra tokens) or **Korrektur** (plus or minus). Each booking needs an amount and a reason.
6. As **Vorstand**, I can cancel (storno) a wrong booking; it stays visible as cancelled in the history.
7. As **Mitglied/Kassenwart**, I can't book anything and can't see other members' tokens.

### Rules

- **Earned** = floor(total logged minutes of the member, all time / 12), i.e. 5 per hour, whole tokens, rounded down on the **total** (time-tracking decision 4). Not stored; always computed from `time_entries`, so edits and deletes of hours are reflected at once.
- **Bookings** are stored in a ledger: positive (bonus, correction +) or negative (spend, correction −), whole tokens, 1 to 10,000 per booking, reason required (≤ 200 characters).
- **Balance** = earned + sum of active (not cancelled) bookings.
- **No negative balance through a spend**: a spend (or negative correction) larger than the current balance is rejected (`INSUFFICIENT_TOKENS`). If a balance later drops below 0 because hours were deleted, it is shown as negative (red) and nothing else happens.
- **Cancel instead of delete**: a booking is never deleted; cancelling marks it with who and when, and it no longer counts.
- **Monthly history** of earned tokens is shown per month as floor(minutes of that month / 12) for orientation; the balance itself uses the all-time total, so the months may add up to a few tokens less than "verdient". The screen explains this in one line.
- **No expiry** of tokens.
- **Deactivated members** keep their tokens and bookings; they appear marked in the Vorstand list.

## Tech Stack

As before. No new dependencies. One Drizzle migration for `token_bookings`.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/tokens/` – `service.ts` (earned, balance, bookings), `routes.ts`
- `backend/src/members/me.ts` – `tokenBalance` from the service instead of 0
- `backend/src/db/schema.ts` + migration – `token_bookings`
- `backend/src/permissions.ts` – new permissions `tokens.own.read` (all), `tokens.all.read` and `tokens.all.write` (Vorstand)
- `android/.../feature/tokens/` – real `TokensScreen` (my overview), `TokenOverviewScreen` + `MemberTokensScreen` (Vorstand), booking dialog, ViewModels
- Token chip refreshes its balance when a screen resumes (so it follows new hours)

### Data model

```
token_bookings  id uuid PK, member_id FK members (cascade), kind enum('spend','bonus','correction') NOT NULL,
                amount int NOT NULL (signed; spend < 0, bonus > 0, correction ≠ 0), reason text NOT NULL (≤ 200),
                created_by FK members (set null), created_at,
                cancelled_at timestamptz NULL, cancelled_by FK members (set null)
                INDEX (member_id)
```

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /me` | `profile.own` | `tokenBalance` now real |
| `GET /tokens` | `tokens.own.read` | my balance, earned, spent, bonus, monthly earned history, my bookings |
| `GET /tokens/overview` | `tokens.all.read` | per member: balance, earned, spent; club totals |
| `GET /tokens/members/{id}` | `tokens.all.read` | one member's overview (same shape as `GET /tokens`) |
| `POST /tokens/members/{id}/bookings` | `tokens.all.write` | book spend / bonus / correction (kind, amount, reason) |
| `POST /tokens/bookings/{id}/cancel` | `tokens.all.write` | cancel a booking |

New error codes: `INSUFFICIENT_TOKENS`, `BOOKING_CANCELLED` (already cancelled).

## Code Style

As before. Token maths in one place:

```ts
export const MINUTES_PER_TOKEN = 12; // 5 tokens per hour
export const earnedTokens = (totalMinutes: number) => Math.floor(totalMinutes / MINUTES_PER_TOKEN);
```

## Testing Strategy

- **Permission matrix**: all new endpoints × roles.
- **Backend**: earned from total (e.g. 11 min → 0, 12 → 1, 60 → 5, 3 × 10 min → 2); balance follows hour edits/deletes; spend > balance → 409; bonus/correction; cancel (twice → 409); cancelled bookings don't count; member can't read others (403 on overview / member route); `/me` balance equals `/tokens` balance; monthly history.
- **Android unit**: formatting, booking form validation (amount, reason, kind sign).
- **Android UI**: chip shows the API balance; tap opens my overview with history; Vorstand sees overview and books a spend, balance updates; Mitglied has no booking UI.
- **Screenshots**: my tokens, Vorstand overview, member detail with booking dialog.

## Boundaries

- **Always:** compute earned tokens on the server from the hours; check permissions on the server; German strings; reuse the app-shell components and the poker chip.
- **Ask first:** changing the rate (5/hour); any link from tokens to money (finances) or to inventory/game prices.
- **Never:** store a running balance that can drift from the hours; delete bookings; let members book tokens for themselves.

## Success Criteria

1. The chip on every screen shows the real balance, which changes right after logging, editing or deleting hours.
2. A member's token overview shows balance, earned, spent and a history of months and bookings.
3. The Vorstand sees all balances and can book spend, bonus and correction for a member, and cancel a booking; a spend can't exceed the balance.
4. No member can see or change another member's tokens (matrix tests).
5. All existing tests still pass; new tests pass in CI; screenshots show the new screens in the CPA look.

## Assumptions (correct me)

1. Only the **Vorstand** books spends, bonus and corrections; members can't spend tokens themselves in the app.
2. Spends are **free-text** ("reason") for now, not a fixed reward catalogue. Paying a game price or lending price with tokens can come later with calendar/inventory.
3. Tokens **never expire**.
4. The Vorstand **can** give bonus tokens.
5. A spend can't push the balance below 0; if hours are deleted later, the balance may show negative.

## Open Questions

1. What do members typically spend tokens on (examples help me name things in the app)? Should there be a fixed list of rewards with token prices that the Vorstand maintains, or is free text enough for now?
2. Should the **Kassenwart** also be allowed to book spends?
3. Do tokens expire (e.g. at year end), or are assumptions 3–5 right?
