# Spec: game-day income split (Barkasse / Vereinskonto)

Status: BUILT (merged; production deploy and phone check pending). APPROVED 2026-12-13 via Benji's answers (see "Decisions")
Builds on [SPEC-finances](SPEC-finances.md) story 6. Follow-up from `tasks/todo-finances.md` ("Game-day income: choose the account per booking").

## Objective

Today one tap on a game-day suggestion books the paid game fees and lending fees as two Einnahmen to the **Barkasse**. Some of that money goes to the **Vereinskonto** (for example when a member paid by bank transfer, or the cash is deposited). The Kassenwart decides, per part, how much goes to which account.

### User stories

1. As **Kassenwart**, I tap "Buchen" on the suggestion tile "Spieltag 14.12." and a dialog opens with two blocks: **Spielgebühren 180 €** and **Leihgebühren 65 €**.
2. In each block there are two amount fields, **Barkasse** and **Vereinskonto**. Barkasse starts with the full amount and Vereinskonto with 0 €. When I change one field, the other one updates so the two always add up to the block's total.
3. I tap "Buchen" and get one Einnahme per account and part that is above 0 €. For example, 180 € game fees as 120 € Barkasse + 60 € Vereinskonto, and 65 € lending fees all to the Barkasse, gives 3 bookings. Each booking is linked to the game, dated on the game day, and noted "Spieltag dd.mm.yyyy".
4. If I cancel (Storno) one of these bookings, the suggestion comes back with just that amount open. Example: I cancel the 60 € Vereinskonto booking, and the tile shows Spielgebühren 60 € open. I can then book that again, to either account.
5. As **Vorstand**, I see the bookings and the suggestion tile, but I can't book (no change: read-only).
6. As **Kassenwart or Vorstand**, I tap a game day in Finanzen (the suggestion tile, or a booking linked to a game) and a small pop-up **"Wer hat bezahlt?"** lists each member who paid, with their game fee (guests included) and lending fees, and the totals at the bottom. It is a short summary for checking the cash, read-only.

## Decisions (Benji, 2026-12-13)

- The split is set **separately for game fees and lending fees** (not once for the whole game day).
- Only the Kassenwart books (unchanged from SPEC-finances).
- Each part must be booked **completely** in one go (rule 2).
- **No warning** when more is booked than was paid (rule 3); a manual Storno is enough for now.
- Add the **payer summary** pop-up (story 6).

## Rules

1. **The open amount is now computed from money, not from flags:** open = paid ("bezahlt" ticks) minus the active (not cancelled) bookings of that game and part, and never below 0. This replaces the "booked once per game and category" rule. It makes story 4 work and also handles a reopen in which ticks were added: only the new difference is offered.
2. **A booking must use up the open amount of a part completely.** Barkasse + Vereinskonto = the open amount; leaving part of the money unbooked is not possible. The dialog enforces this, and the server refuses anything else (`400 SPLIT_MISMATCH`). This keeps the suggestion from lingering with odd leftovers.
3. If the ticks were *reduced* after a booking (reopen, a tick removed), then booked > paid, and the tile shows nothing for that part. Fixing it is a manual Storno by the Kassenwart. No warning is shown in v1.
4. **Two taps at the same time:** the server locks the game while booking, so the second tap gets `409 GAMEDAY_BOOKED` if nothing is left open. The old unique index (one booking per game and category) is dropped, because a split needs two bookings of the same category.

## API change

| Endpoint | Permission | Change |
|---|---|---|
| `GET /finances/gameday-suggestions` | finance.read | unchanged shape; amounts are now "paid minus booked" |
| `GET /finances/gameday-suggestions/{gameId}/payers` | finance.read | `[{ memberId, name, gameFeeCents, lendingFeeCents }]` from the "bezahlt" ticks, members with any payment, sorted by name (story 6) |
| `POST /finances/gameday-suggestions/{gameId}` | finance.write | body `{ gameFees: { barkasseCents, vereinskontoCents }, lendingFees: { … } }`; each pair must add up to that part's open amount; 204 |

An empty body is not accepted any more. The app is the only client, and it is updated in the same release.

## Data

- Migration `0013`: drop the partial unique index `finance_bookings_game_category_unique`. There are no new tables or columns.

## Project structure

- Backend: `src/finances/gameday.ts` (open amounts, split booking in a transaction with `pg_advisory_xact_lock`), `tests/finances/gameday.test.ts`.
- App: `feature/finances/` adds a new `GameDaySplitDialog.kt` and a new `GameDayPayersDialog.kt`, plus changes to `FinancesApi.kt` and `FinancesViewModel.kt`. The suggestion tile's button opens the split dialog; tapping the tile or a game-linked booking opens the payer pop-up.

## Testing strategy

- **Backend:** default all-Barkasse; split 120/60 gives 3 bookings with the right accounts; a pair that doesn't add up → 400; Storno of one split part re-offers exactly that amount, which can then be booked to the other account; added ticks after reopen offer only the difference; parallel taps → one wins, the other 409; Vorstand 403 on POST; payers list per member (game fee incl. guests, lending fees), Vorstand may read it, Mitglied 403; matrix test.
- **Android UI:** the dialog shows both parts; editing Barkasse updates Vereinskonto; amounts above the total are refused; a part with 0 € open is hidden; booking calls the API with the split; payer pop-up lists members and totals. Plus screenshots of both dialogs.
- CI: one UI-test run for the stack (manual run on the top branch), per the new CI rules.

## Boundaries

- Always: amounts in cents; the server checks the split, the app only helps.
- Ask first: anything beyond the two accounts, or splitting a single tick (member) across accounts.
- Never: delete bookings (Storno only).

## Success criteria

1. After a closed game day with 180 € game fees and 65 € lending fees, I can book 120 € + 60 € (Barkasse/Vereinskonto) game fees and 65 € Barkasse lending fees in one go. The balances then show +185 € Barkasse and +60 € Vereinskonto.
2. Cancelling the 60 € Vereinskonto booking brings back a suggestion of 60 € game fees, which I can book to the Barkasse.
3. A split that doesn't add up is refused, both in the app and by the server.
4. Tapping the game day shows who paid what, and the totals match the suggestion.

## Open questions

None.
