# Todo: game day with hand-outs and returns

Plan: [plan-game-day.md](plan-game-day.md)

- [x] T1 Reservation confirmation dialog (S)
- [x] T2 Day PIN and game-day read API (M)
- [x] T3 Hand-out, return, paid and close API (M)
- [x] Checkpoint: Backend
- [x] T4 App: game-day screen and day PIN (M)
- [x] T5 App: hand-out, paid tick, return and close (M)
- [ ] Checkpoint: Complete (phone check pending)

## Follow-ups
- [x] Game price on the hand-out page (Benji, 2026-12-12): every signed-up member gets a tile on the game day, and the amount to pay is the game's price plus the lending fees. A member without gear pays only the game. "bezahlt" covers the total. Guests pay too (Benji): game amount = price × (1 + number of guests). Done in PRs 77-84 (SPEC-game-day-payments).
- [x] Smaller borrower tiles (Benji, 2026-12-12): at least 3 tiles per row on the game-day screen, each with a colour indicator: red = not paid, or paid but reserved gear not handed out yet; orange = paid and gear handed out (still out); green = paid and everything returned, or paid with no gear reserved. Done in PRs 77-84.
- [x] Closed indicator (Benji, 2026-12-12): show when a game day was closed manually ("abgeschlossen von <Name>, <Zeit>"), on the game-day screen and as a marker on the game in the Spielkalender. Done in PRs 77-84.
- [ ] Lock a closed game day for members (Benji, 2026-12-13): once a game day is "Abgeschlossen", nothing can be changed any more. The "Anmelden"/"Abmelden" tile is hidden, and members can no longer cancel or change their equipment reservation (in the app and refused by the API).
