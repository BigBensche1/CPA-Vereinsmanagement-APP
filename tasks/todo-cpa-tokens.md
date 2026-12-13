# Todo: cpa-tokens

Plan: [plan-cpa-tokens.md](plan-cpa-tokens.md)

- [x] T1 Schema, permissions, balance service, real /me (M)
- [x] T2 Own overview API GET /tokens (S)
- [x] T3 Overview, member detail, bookings, cancel (M)
- [ ] Checkpoint: Backend
- [x] T4 App: my tokens screen + live chip (M)
- [x] T5 App: Tokens – alle Mitglieder + member detail (M)
- [x] T6 App: book and cancel (M)
- [ ] Checkpoint: cpa-tokens complete

## Follow-up to-dos

- [ ] New token earning logic (Benji 2026-12-13): replace today's rule (1 token per 3 hours on the member's total, floor(total minutes / 180)). The new logic is still to be defined by Benji; needs a short spec before building (open: does the change apply to past hours too, or only from a start date?).
