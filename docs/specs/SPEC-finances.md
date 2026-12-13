# Spec: Finanzen (Ausgaben, Einnahmen, Vereinskonto, Barkasse)

Status: DONE 2026-12-13 (merged in PR 90, phone check OK). Follow-up: [SPEC-gameday-split](SPEC-gameday-split.md)
Module `finances` from the [capability map](CAPABILITY-MAP.md). Builds on [SPEC-game-day](SPEC-game-day.md) and [SPEC-game-day-payments](SPEC-game-day-payments.md) (the "bezahlt" ticks).

## Objective

The club keeps its money in two places: the **Vereinskonto** (official bank account) and the **Barkasse** (cash box). The Kassenwart records every **Ausgabe** (expense) and **Einnahme** (income) in the app, so the Vorstand always sees both balances and where the money went. The cash collected on a game day lands in the Barkasse without typing it in again.

### User stories

1. As **Kassenwart**, I open the "Finanzen" tile and see two balance tiles at the top, Vereinskonto and Barkasse, each with its current balance. Below is the list of bookings, newest first, as tiles.
2. As Kassenwart, I tap **"+ Buchung"** and enter: type (Ausgabe / Einnahme), account (Vereinskonto / Barkasse), amount, date, category (dropdown) and an optional note. Saving updates the balance straight away.
3. As Kassenwart, I book a **Umbuchung** (transfer) between the two accounts, e.g. cash from the Barkasse paid into the bank. It moves money but is neither income nor expense.
4. As Kassenwart, I correct a mistake by **cancelling** a booking (Storno). The booking stays in the list, struck through, with who cancelled it and when; the balance no longer counts it. Bookings are never deleted.
5. As Kassenwart, I filter the list by account, type, category and month, and see the sums for the filter.
6. As Kassenwart, after a game day is closed I see a suggestion tile **"Spieltag 14.12."** with two amounts from the "bezahlt" ticks of that day: **Spielgebühren 180 €** and **Leihgebühren 65 €**. One tap books them as two Einnahmen to the Barkasse (categories "Spielgebühr" and "Leihgebühr"), linked to the game. A game day can be booked only once.
7. As **Vorstand**, I see everything the Kassenwart sees (balances, list, filters, sums) but cannot book or cancel.
8. As **Mitglied**, I don't see the Finanzen tile.

### Rules

- **Amounts** in euro cents, positive; the type decides the sign. Max. 999 999,99 €.
- **Balance** per account = start balance + Einnahmen − Ausgaben ± Umbuchungen, cancelled bookings excluded. A balance may go negative (the bank account can be overdrawn); the tile then shows it in red.
- **Start balances**: both accounts start at 0 € (decision 5). The current real balances are entered later as one **Anfangsbestand** booking per account with a date (changeable only by cancelling and re-entering).
- **Date**: the day the money moved; may be in the past, not in the future.
- **Categories**: set up like the Bestand categories (decision 4): one list per type with its own screen, where the Kassenwart adds, renames, reorders, deactivates and deletes unused categories. Seeded defaults:
  - Einnahmen: Mitgliedsbeitrag, Spielgebühr, Leihgebühr, Spende, Sonstiges
  - Ausgaben: Spielfeldmiete, Ausrüstung, Reparatur, Verpflegung, Gebühren, Sonstiges
  "Spielgebühr" and "Leihgebühr" are used by the game-day booking and can be renamed but not deleted or deactivated.
- **Game-day income** (decision 1): two sums per closed game day, the paid **game fees** (`game_day_game_payments`) and the paid **lending fees** (`game_day_item_payments`). Suggested only after the day is closed; booked together as two Einnahmen (a sum of 0 is skipped). Booked once per game and category (a second booking is refused); cancelling a booking frees that part again, so the suggestion then shows only what is not booked. If ticks change after a reopen, the suggestion shows the new sums.
- **Who** (decision 2): only the Kassenwart books, cancels and maintains categories (`finance.write`); Kassenwart and Vorstand read (`finance.read`). Every booking stores who created it and when.

## Tech Stack

As before; no new dependencies. Receipt photos come later (decision 3).

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- Backend: `src/finances/` (categories, bookings, balances, game-day suggestions), migration `0012_finances.sql`, tests in `tests/finances/`.
- Android: `feature/finances/` (overview with balance tiles and list, booking form, transfer form, categories, filters), API in `core/network/FinancesApi.kt`.

### Data model

```
finance_categories  id, type ('INCOME'|'EXPENSE'), name, active, sort_order, system_key ('GAME_FEE'|'LENDING_FEE'|null),
                    unique (type, lower(name))
finance_accounts    'VEREINSKONTO' | 'BARKASSE' (enum, no table); start balance stored as an opening booking
finance_bookings    id, kind ('INCOME'|'EXPENSE'|'TRANSFER'|'OPENING'), account, to_account (TRANSFER only),
                    amount_cents > 0, booked_on date, category_id (INCOME/EXPENSE only), note (≤ 500),
                    game_id FK games (game-day income only; unique per (game_id, category) where not cancelled),
                    created_by, created_at, cancelled_by, cancelled_at
```

### API (prefix `/api/v1`)

| Method & path | Access | Purpose |
|---|---|---|
| `GET /finances/summary` | finance.read | both balances, plus sums for an optional filter |
| `GET /finances/bookings?account&kind&categoryId&month` | finance.read | list, newest first, incl. cancelled |
| `POST /finances/bookings` | finance.write | income, expense, transfer or opening balance |
| `POST /finances/bookings/{id}/cancel` | finance.write | Storno |
| `GET /finances/categories` | finance.read | both lists (with `all=true` also inactive) |
| `POST`/`PATCH`/`DELETE /finances/categories[/{id}]` | finance.write | add, rename, reorder, (de)activate, delete unused |
| `GET /finances/gameday-suggestions` | finance.read | closed game days not booked yet, with game-fee and lending-fee sums |
| `POST /finances/gameday-suggestions/{gameId}` | finance.write | book both sums as two Einnahmen to the Barkasse |

## Testing Strategy

- **Backend:** balances with start balance, income, expense, transfer, cancelled bookings; negative balance; future date refused; category of the wrong type refused; inactive category refused; game-day suggestion = game-fee and lending-fee sums of the ticks, only after close, two bookings (0 skipped), booked once, freed by Storno, new sums after reopen; system categories can't be deleted; Vorstand can read but gets 403 on writes; Mitglied 403 everywhere; matrix test.
- **Android UI:** balance tiles, booking form (type, account, amount, date, category), transfer, Storno with confirm, filter sums, game-day suggestion tile and booking; read-only for the Vorstand.
- **Screenshots:** overview, booking form, transfer, game-day suggestion, categories.

## Boundaries

- **Always:** server computes balances; amounts in cents; bookings are never deleted, only cancelled; German strings; tile style; fits the 320 dp emulator.
- **Ask first:** receipt photos (Vercel Blob needs a store and token set up by Benji); exports (CSV/PDF); anything that sends money.
- **Never:** show finances to plain members.

## Success Criteria

1. Kassenwart sets start balances, books one income, one expense and one transfer; both balance tiles show the right amounts.
2. A cancelled booking stays visible, struck through, and no longer counts.
3. After a game day with 180 € game fees and 65 € lending fees ticked "bezahlt" is closed, the suggestion shows both; one tap books two Einnahmen to the Barkasse; a second try is refused.
4. The Vorstand sees everything but has no booking buttons; members don't see the tile.
5. All tests pass in CI; screenshots show the new screens.

## Decisions (Benji, 2026-12-13)

1. Game-day revenue is split into **game fees** and **lending fees** (two bookings, own categories).
2. **Only the Kassenwart** books.
3. **Receipt photos later.**
4. **Categories set up like in Bestand** (own screen, maintained in the app).
5. **Start at 0 €**; the real balances are entered later.
