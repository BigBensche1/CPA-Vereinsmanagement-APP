# Spec: Finanzen (Ausgaben, Einnahmen, Vereinskonto, Barkasse)

Status: DRAFT 2026-12-13, awaiting Benji's answers (see "Open Questions")
Module `finances` from the [capability map](CAPABILITY-MAP.md). Builds on [SPEC-game-day](SPEC-game-day.md) and [SPEC-game-day-payments](SPEC-game-day-payments.md) (the "bezahlt" ticks).

## Objective

The club keeps its money in two places: the **Vereinskonto** (official bank account) and the **Barkasse** (cash box). The Kassenwart records every **Ausgabe** (expense) and **Einnahme** (income) in the app, so the Vorstand always sees both balances and where the money went. The cash collected on a game day lands in the Barkasse without typing it in again.

### User stories

1. As **Kassenwart**, I open the "Finanzen" tile and see two balance tiles at the top, Vereinskonto and Barkasse, each with its current balance. Below is the list of bookings, newest first, as tiles.
2. As Kassenwart, I tap **"+ Buchung"** and enter: type (Ausgabe / Einnahme), account (Vereinskonto / Barkasse), amount, date, category (dropdown) and an optional note. Saving updates the balance straight away.
3. As Kassenwart, I book a **Umbuchung** (transfer) between the two accounts, e.g. cash from the Barkasse paid into the bank. It moves money but is neither income nor expense.
4. As Kassenwart, I correct a mistake by **cancelling** a booking (Storno). The booking stays in the list, struck through, with who cancelled it and when; the balance no longer counts it. Bookings are never deleted.
5. As Kassenwart, I filter the list by account, type, category and month, and see the sums for the filter.
6. As Kassenwart, after a game day is closed I see a suggestion **"Spieltag 14.12.: 245 € bar eingenommen"** (all "bezahlt" ticks of that day). One tap books it as Einnahme to the Barkasse with category "Spieltag", linked to the game. A game day can be booked only once.
7. As **Vorstand**, I see everything the Kassenwart sees (balances, list, filters, sums) but cannot book or cancel.
8. As **Mitglied**, I don't see the Finanzen tile.

### Rules

- **Amounts** in euro cents, positive; the type decides the sign. Max. 999 999,99 €.
- **Balance** per account = start balance + Einnahmen − Ausgaben ± Umbuchungen, cancelled bookings excluded. A balance may go negative (the bank account can be overdrawn); the tile then shows it in red.
- **Start balances**: the Kassenwart sets one start balance per account with a date, once, when starting to use the module (changeable later only by cancelling and re-entering).
- **Date**: the day the money moved; may be in the past, not in the future.
- **Categories**: one list per type, maintained by the Kassenwart (add, rename, deactivate), seeded with defaults:
  - Einnahmen: Mitgliedsbeitrag, Spieltag, Spende, Sonstiges
  - Ausgaben: Spielfeldmiete, Ausrüstung, Reparatur, Verpflegung, Gebühren, Sonstiges
- **Game-day income**: the sum of all "bezahlt" amounts (game fee and gear lines) of a closed game day. Suggested only after the day is closed. Booked once per game (a second booking is refused); cancelling that booking frees the game day again. If ticks change after a reopen, the suggestion shows the new sum.
- **Who**: Kassenwart books and cancels (`finance.write`); Kassenwart and Vorstand read (`finance.read`). Every booking stores who created it and when.

## Tech Stack

As before; no new dependencies (receipt photos are out of scope here, see Open Questions).

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- Backend: `src/finances/` (categories, bookings, balances, game-day suggestions), migration `0012_finances.sql`, tests in `tests/finances/`.
- Android: `feature/finances/` (overview with balance tiles and list, booking form, transfer form, categories, filters), API in `core/network/FinancesApi.kt`.

### Data model

```
finance_categories  id, type ('INCOME'|'EXPENSE'), name, active, sort, unique (type, lower(name))
finance_accounts    'VEREINSKONTO' | 'BARKASSE' (enum, no table); start balance stored as an opening booking
finance_bookings    id, kind ('INCOME'|'EXPENSE'|'TRANSFER'|'OPENING'), account, to_account (TRANSFER only),
                    amount_cents > 0, booked_on date, category_id (INCOME/EXPENSE only), note (≤ 500),
                    game_id FK games (unique where not cancelled; game-day income only),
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
| `POST`/`PATCH /finances/categories[/{id}]` | finance.write | add, rename, (de)activate |
| `GET /finances/gameday-suggestions` | finance.read | closed game days with paid sums not booked yet |
| `POST /finances/gameday-suggestions/{gameId}` | finance.write | book that sum as Einnahme to the Barkasse |

## Testing Strategy

- **Backend:** balances with start balance, income, expense, transfer, cancelled bookings; negative balance; future date refused; category of the wrong type refused; inactive category refused; game-day suggestion = sum of ticks, only after close, booked once, freed by Storno, new sum after reopen; Vorstand can read but gets 403 on writes; Mitglied 403 everywhere; matrix test.
- **Android UI:** balance tiles, booking form (type, account, amount, date, category), transfer, Storno with confirm, filter sums, game-day suggestion tile and booking; read-only for the Vorstand.
- **Screenshots:** overview, booking form, transfer, game-day suggestion, categories.

## Boundaries

- **Always:** server computes balances; amounts in cents; bookings are never deleted, only cancelled; German strings; tile style; fits the 320 dp emulator.
- **Ask first:** receipt photos (Vercel Blob needs a store and token set up by Benji); exports (CSV/PDF); anything that sends money.
- **Never:** show finances to plain members.

## Success Criteria

1. Kassenwart sets start balances, books one income, one expense and one transfer; both balance tiles show the right amounts.
2. A cancelled booking stays visible, struck through, and no longer counts.
3. After a game day with 245 € ticked "bezahlt" is closed, the suggestion appears; one tap books it to the Barkasse; a second try is refused.
4. The Vorstand sees everything but has no booking buttons; members don't see the tile.
5. All tests pass in CI; screenshots show the new screens.

## Open Questions

1. **Game-day cash:** OK that it's a suggestion the Kassenwart confirms with one tap (my assumption), rather than booked automatically when the game day closes?
2. **Who books:** only the Kassenwart (my assumption, as in the capability map), or the Vorstand too?
3. **Receipt photos** for Ausgaben: later, as with item pictures (my assumption), or now? Now needs you to set up a Vercel Blob store first.
4. **Categories:** are the default lists above right? Anything to add, e.g. Versicherung, Verbandsbeitrag?
5. **Start balances:** do you know the current Vereinskonto and Barkasse balances to enter at the start, or should we start at 0?
