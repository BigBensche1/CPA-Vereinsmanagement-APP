# Spec: cpa-tokens (CPA Tokens)

Status: DONE (merged 2026-12-10, PRs 34–40; phone check by Benji 2026-12-10). Approved by Benji 2026-12-10 (his answers are in "Decisions" at the end)
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decisions 10 and 19. Depends on time-tracking and app-shell (both done).

## Objective

Members earn CPA Tokens for the hours they log (**1 token per 3 hours**, decision 4) and can spend them. Every member sees their balance as the poker chip top right on every screen and, on tapping it, an overview of what they earned and spent. The Vorstand and the Kassenwart book spends and see every member's balance; the Vorstand also books bonus and correction bookings.

### User stories

1. As **any member**, I see my real token balance in the chip top right on every screen (today it always shows 0).
2. As **any member**, I tap the chip and see my token overview: balance big, below "verdient" (from hours) and "ausgegeben", and my history: one line per month with tokens earned from hours, plus every booking (spend, bonus, correction) with date, amount, reason and who booked it.
3. As **any member**, when I log, change or delete hours, my balance follows right away (it's computed from my total hours).
4. As **Vorstand or Kassenwart**, I open "Tokens – alle Mitglieder": one tile per member with balance, earned and spent, sorted by balance, plus club totals. Changed by Benji 2026-12-12: the Vorstand no longer has this entry on "Meine CPA Tokens". Instead, each member tile under "Mitglieder" shows the balance as a token chip, and tapping it opens that member's tokens and bookings. The Kassenwart has no member list, so they keep "Tokens – alle Mitglieder".
5. As **Vorstand or Kassenwart**, I open a member and book an **Ausgabe** (spend, free text reason, e.g. "Leihgebühr Spieltag 14.12."). As **Vorstand** I can also book a **Bonus** (extra tokens) or a **Korrektur** (plus or minus). Each booking needs an amount and a reason.
6. As **Vorstand**, I can cancel (storno) any wrong booking; as **Kassenwart**, spends only. A cancelled booking stays visible as cancelled in the history.
7. As **Mitglied**, I can't book anything and can't see other members' tokens.

### Rules

- **Earned** = floor(total logged minutes of the member, all time / 180), i.e. 1 token per 3 hours, whole tokens, rounded down on the **total**; the remainder carries over (2 h now + 1 h later = 1 token) (time-tracking decision 4). Not stored; always computed from `time_entries`, so edits and deletes of hours are reflected at once.
- **Bookings** are stored in a ledger: positive (bonus, correction +) or negative (spend, correction −), whole tokens, 1 to 10,000 per booking, reason required (≤ 200 characters).
- **Balance** = earned + sum of active (not cancelled) bookings.
- **No negative balance through a spend**: a spend (or negative correction) larger than the current balance is rejected (`INSUFFICIENT_TOKENS`). If a balance later drops below 0 because hours were deleted, it is shown as negative (red) and nothing else happens.
- **Cancel instead of delete**: a booking is never deleted; cancelling marks it with who and when, and it no longer counts.
- **Monthly history** shows the **hours** logged per month (not tokens, since most months would round to 0), plus "noch X Std bis zum nächsten Token" under the balance. Earned tokens are only computed on the all-time total.
- **No expiry** of tokens (decision 3).
- **Spends are free text** for now (decision 1). Later, the Vorstand or Kassenwart can define fixed **packages** (name + token price) to pick from; the ledger is built so a booking can later reference a package without changing existing rows.
- **Deactivated members** keep their tokens and bookings; they appear marked in the Vorstand list.

## Tech Stack

As before. No new dependencies. One Drizzle migration for `token_bookings`.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/tokens/` – `service.ts` (earned, balance, bookings), `routes.ts`
- `backend/src/members/me.ts` – `tokenBalance` from the service instead of 0
- `backend/src/db/schema.ts` + migration – `token_bookings`
- `backend/src/permissions.ts` – `tokens.own.read` (all, exists); new `tokens.all.read` and `tokens.spend.write` (Vorstand + Kassenwart), `tokens.all.write` (Vorstand: bonus, correction, cancel any booking)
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
| `POST /tokens/members/{id}/bookings` | `tokens.spend.write` | book a spend; bonus / correction need `tokens.all.write` (kind, amount, reason) |
| `POST /tokens/bookings/{id}/cancel` | `tokens.spend.write` | cancel a spend; other kinds need `tokens.all.write` |

New error codes: `INSUFFICIENT_TOKENS`, `BOOKING_CANCELLED` (already cancelled).

## Code Style

As before. Token maths in one place:

```ts
export const MINUTES_PER_TOKEN = 180; // 1 token per 3 hours (decision 4)
export const earnedTokens = (totalMinutes: number) => Math.floor(totalMinutes / MINUTES_PER_TOKEN);
```

## Testing Strategy

- **Permission matrix**: all new endpoints × roles.
- **Backend**: earned from total (e.g. 179 min → 0, 180 → 1, 359 → 1, 360 → 2, 2 h + 1 h in two entries → 1); "minutes to next token"; balance follows hour edits/deletes; spend > balance → 409; bonus/correction; cancel (twice → 409); cancelled bookings don't count; member can't read others (403 on overview / member route); `/me` balance equals `/tokens` balance; monthly history.
- **Android unit**: formatting, booking form validation (amount, reason, kind sign).
- **Android UI**: chip shows the API balance; tap opens my overview with history; Vorstand sees overview and books a spend, balance updates; Mitglied has no booking UI.
- **Screenshots**: my tokens, Vorstand overview, member detail with booking dialog.

## Boundaries

- **Always:** compute earned tokens on the server from the hours; check permissions on the server; German strings; reuse the app-shell components and the poker chip.
- **Ask first:** changing the rate (1 per 3 hours); any link from tokens to money (finances) or to inventory/game prices.
- **Never:** store a running balance that can drift from the hours; delete bookings; let members book tokens for themselves; show hours of other members to the Kassenwart (only token numbers).

## Success Criteria

1. The chip on every screen shows the real balance, which changes right after logging, editing or deleting hours.
2. A member's token overview shows balance, earned, spent and a history of months and bookings.
3. Vorstand and Kassenwart see all balances and can book spends; the Vorstand can also book bonus and correction and cancel any booking; a spend can't exceed the balance.
4. No member can see or change another member's tokens (matrix tests).
5. All existing tests still pass; new tests pass in CI; screenshots show the new screens in the CPA look.

## Decisions (Benji, 2026-12-10)

1. **What tokens are spent on**: free text for now. Later, fixed **packages** that the Vorstand or Kassenwart define (follow-up, not in this module).
2. **Kassenwart**: yes, may book spends (and therefore sees all balances).
3. **Expiry**: no, tokens never expire.
4. **Rate** (changed 2026-12-10): **3 hours = 1 token** (was 5 per hour in the capability map).

Kept from the draft (not objected): only Vorstand books bonus and corrections; a spend can't push the balance below 0, deleted hours may make it negative.

## Open Questions

None.
