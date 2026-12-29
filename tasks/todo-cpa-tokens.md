# Todo: cpa-tokens

Plan: [plan-cpa-tokens.md](plan-cpa-tokens.md)

- [x] T1 Schema, permissions, balance service, real /me (M)
- [x] T2 Own overview API GET /tokens (S)
- [x] T3 Overview, member detail, bookings, cancel (M)
- [x] Checkpoint: Backend
- [x] T4 App: my tokens screen + live chip (M)
- [x] T5 App: Tokens – alle Mitglieder + member detail (M)
- [x] T6 App: book and cancel (M)
- [x] Checkpoint: cpa-tokens complete

## Follow-up to-dos

- [x] New token earning logic (Benji 2026-12-13, now SPEC-token-points): replace today's rule (1 token per 3 hours on the member's total, floor(total minutes / 180)). The new logic is still to be defined by Benji; needs a short spec before building (open: does the change apply to past hours too, or only from a start date?).

## Points (SPEC-token-points, plan-token-points.md)
- [x] T1 Backend: point setup per activity, recruiting points, token settings, migration 0018 (deletes all hours and token bookings)
- [x] T2 App: point setup on Tätigkeiten, "noch X Punkte bis zum nächsten Token"
- [x] T3 App: "Angeworben von" on invite and member
- [ ] Checkpoint: Complete
