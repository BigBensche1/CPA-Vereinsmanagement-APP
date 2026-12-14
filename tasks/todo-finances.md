# Todo: finances (Finanzen)

Plan: [plan-finances.md](plan-finances.md)

- [x] T1 Schema and categories API (M)
- [x] T2 Bookings, Storno and balances API (M)
- [x] T3 Game-day suggestions API (S)
- [x] Checkpoint: Backend
- [x] T4 App: Finanzen overview (M)
- [x] T5 App: booking form, Storno, game-day suggestion (M)
- [x] T6 App: finance categories screen (S)
- [x] Checkpoint: Complete (merged 2026-12-13, phone check open)

## Follow-ups

- [x] Game-day income: choose the account per booking (Benji, 2026-12-13). When the Kassenwart books a Done in PRs 99-101 (SPEC-gameday-split).
      game day's money from the suggestion tile, they choose whether it goes to the Barkasse or the
      Vereinskonto, and can split it: the Kassenwart enters how much of the amount goes to each account.
      Today the suggestion always books to the Barkasse. The split is set separately for each part
      (Benji, 2026-12-13): game fees (Spielgebühr) and lending fees (Leihgebühr) each get their own
      Barkasse/Vereinskonto amounts. Open: how a Storno of a split booking re-offers the amount.
