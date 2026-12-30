# Spec: Dashboard for the Vorstand (module `vorstand-dashboard`)

Status: APPROVED 2026-12-30 via Benji's answers (see "Decisions").
Module `vorstand-dashboard` from the [capability map](CAPABILITY-MAP.md): "expense/income charts, balance of Vereinskonto and Barkasse, open Hilfebox requests, hours summary".
It only reads data that other modules already keep: [Finanzen](SPEC-finances.md), [Stunden](SPEC-time-tracking.md), [Tokens](SPEC-token-points.md), [Spielkalender](SPEC-calendar.md), [Spieltag](SPEC-game-day.md), [Bestand](SPEC-inventory.md) and Mitglieder.

## Objective

Today the Vorstand has to open five tiles to know how the club is doing. The **Dashboard** tile (first on the home screen, "Bald verfügbar" until now) shows the important numbers on one screen, and each section leads to its detail screen.

### User stories

1. As **Vorstand**, I open "Dashboard" and see, from top to bottom, as tiles:
   1. **Finanzen**:
      - the balances of Vereinskonto, Barkasse and their total;
      - this month's Einnahmen and Ausgaben;
      - a bar chart with Einnahmen vs. Ausgaben per month for the chosen year;
      - the 3 biggest expense categories of the year.
   2. **Offene Punkte**, i.e. what needs someone:
      - game days whose income isn't booked yet, with the amount;
      - gear still handed out after a closed game day;
      - items in repair (status Intern);
      - unpaid amounts on game days.

      Each line opens the matching screen. The tile hides when nothing is open.
   3. **Nächstes Spiel**: date, field, sign-ups (e.g. "18 / 30") and reserved gear.
   4. **Stunden & Tokens**:
      - hours logged this month and this year;
      - the 5 members with the most hours this year;
      - tokens earned, spent and still open across the club.
   5. **Mitglieder**: active, invited and guests, plus new members this year.
2. As Vorstand, I switch the **year** (default: the current year) for the chart, the hours and the "this year" numbers. Balances and open items are always as of today.
3. As Vorstand, I tap a section to open its existing screen, for example Finanzen → the Finanzen list with that month as filter.
4. As Vorstand, I **hide** sections I don't need (decision 1). Each section tile has a **⋮** with **"Ausblenden"**.
   - The ⋮ at the top of the screen lists hidden sections under **"Ausgeblendet"**, and tapping one shows it again.
   - Hidden sections are saved on my phone, so each Vorstand member chooses their own.
5. As **Mitglied**, **Kassenwart** (without Vorstand) or **Gast**, I don't see the Dashboard tile (decision 3: `dashboard.view` stays Vorstand-only).

### Rules

- **Read-only.** The dashboard never changes data. Every number comes from the same rules as its module, e.g. cancelled bookings don't count, and tokens are computed from points.
- **Amounts** in euro, German format ("1.234,50 €"); negative balances in red, as in Finanzen.
- **Chart**: 12 bars per type (Einnahmen, Ausgaben), drawn with Compose Canvas (no chart library). Transfers and Anfangsbestand don't count as income or expense. Each month is also readable as text for TalkBack.
- **Hidden sections** are kept in the app's DataStore on the device, not on the server. The API still returns every section.
- **Top 5 hours** show member names with their hours (decision 4).
- **Hilfebox** (open requests) isn't built yet, so its section is left out. It's added when the Hilfebox module exists.
- **Loading**: one API call for the whole screen. A section with an error shows "Konnte nicht geladen werden" and the others still show.

## Tech stack and commands

- No new dependencies. Backend: Hono, Drizzle, vitest. App: Compose M3, Hilt, Retrofit.
- Backend: `pnpm lint && pnpm typecheck && pnpm test`.
- App: built and tested in CI. Run UI tests and screenshots once on the top branch.

## Structure

- **Backend**: `src/dashboard/routes.ts` + `service.ts`. `GET /api/v1/dashboard?year=2027` needs `dashboard.view` and returns `{ finances, open, nextGame, time, members }`.
  - The sections reuse the existing module queries (finance summary, game-day suggestions, time overview, token balances).
  - No migration.
- **App**: `feature/dashboard/` with DashboardApi, DashboardViewModel, DashboardScreen, a MonthBars chart component and DashboardPrefs (the hidden sections, in DataStore). The home tile gets a route instead of "Bald verfügbar".

## Testing strategy

- **Backend**: numbers per section with seeded data:
  - cancelled bookings, transfers and Anfangsbestand are left out;
  - the year filter works;
  - open items appear and disappear;
  - the endpoint returns 403 for Mitglied and Kassenwart;
  - matrix entry added.
- **App**:
  - unit tests for euro formatting and chart scaling;
  - UI tests for the sections, hiding "Offene Punkte" when empty, a section error, a tap opening its screen, and "Ausblenden" plus showing a section again;
  - screenshot "68-dashboard".

## Boundaries

- Always: reuse the existing module rules rather than computing numbers a second way.
- Ask first: new permissions (e.g. the Kassenwart seeing it), exports (PDF/Excel), push notifications for open items.
- Never: change data from the dashboard.

## Success criteria

- The Vorstand opens Dashboard and sees the sections above with the same numbers as the detail screens.
- The year switch changes the chart and the "this year" numbers.
- Others don't see the tile, and the API refuses them.
- It fits on the ~320 dp wide CI emulator; every section is a tile with 8 dp gaps.

## Decisions (Benji, 2026-12-30)

1. The five sections are right. Each section can be hidden with ⋮ → "Ausblenden".
2. The period is the calendar year, with a year switch.
3. Only the Vorstand sees the dashboard.
4. The top 5 hours show member names.
5. Nothing more goes into "Offene Punkte" for now.
