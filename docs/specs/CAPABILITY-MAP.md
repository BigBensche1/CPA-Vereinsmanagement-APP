# Capability Map: CPA Vereinsmanagement App (Android)

Status: APPROVED by Benji on 2026-12-07 (answers below folded in)

The request bundles several capabilities that each have their own data and could ship separately,
so the app is split into modules first. Each module later gets its own `SPEC-<module-id>.md`.

## Roles

| Role | Rights |
|---|---|
| Mitglied (Member) | Log and see own volunteer hours, view calendar and announcements, submit requests to the Hilfebox |
| Kassenwart | Everything a Mitglied can, plus record expenses (Ausgaben) and income (Einnahmen) |
| Vorstand | Everything a Mitglied can, plus: see all data incl. finances, post announcements, maintain calendar, manage inventory, review Hilfebox requests, manage members and roles, Vorstand dashboard |

Assumption: one person can hold several roles (e.g. Vorstand + Kassenwart); rights are the union.

## Modules

| Module id | Responsibility | Depends on |
|---|---|---|
| `identity-roles` | Login, member accounts (invite-only), role assignment, permission checks on app and backend | — |
| `app-shell` | Tile home screen, role-dependent tiles, navigation, theming, shared table/list components | identity-roles |
| `announcements` | Informationen: Vorstand posts, everyone reads, newest first | identity-roles, app-shell |
| `calendar` | **Spielkalender**: planned Airsoft games (field from a Vorstand-maintained list, price, max. players, deadline, sign-ups with guests) in a flyer-style tile list; only the Vorstand sees names (decisions 14, 21) | identity-roles, app-shell |
| `time-tracking` | Zeitbuchungen: members log hours (date, duration, activity) and see only their own; Vorstand sees all + totals; no approval step | identity-roles, app-shell |
| `help-box` | Hilfebox: members submit requests; Vorstand reviews, sets status, replies | identity-roles, app-shell |
| `inventory` | Inventar / stock list: Vorstand maintains items (category, item no., name, joule for weapons, value, lending price, picture; see decision 15). Members may view it. Stock status, reservation for games and hand-out tracking are to-dos (decisions 15–17) | identity-roles, app-shell |
| `finances` | Ausgaben + Einnahmen, each booked to the official account (Vereinskonto) or the unofficial cash box (Barkasse); optional receipt photo on expenses; Kassenwart records, Vorstand views all | identity-roles, app-shell |
| `vorstand-dashboard` | Vorstand-only overview: expense/income charts, balance of Vereinskonto and Barkasse, open Hilfebox requests, hours summary | finances, time-tracking, help-box |
| `cpa-tokens` | CPA Tokens: points earned from logged hours at **1 token per 3 hours** (changed 2026-12-10; was 5 per hour; whole tokens, rounded down on the total) and spent (details open); balance = earned minus spent, shown top right on every screen; recalculated when hours are edited or deleted | time-tracking, app-shell |
| `club-calendar` | **Vereinskalender** (to-do, later): other club dates (Arbeitseinsatz, JHV, …); games shown too, marked with the CPA symbol (decision 21) | calendar |
| `notifications` | Push notifications via Firebase Cloud Messaging (new announcement, new calendar event, new Hilfebox request, request answered) | identity-roles; hooked into announcements, calendar, help-box |

## Build order

identity-roles → app-shell → (announcements, calendar, time-tracking, help-box, inventory in parallel) → cpa-tokens (right after time-tracking) → finances → vorstand-dashboard; notifications after help-box

## Decisions (2026-12-07)

1. Native Android: Kotlin + Jetpack Compose + Material 3, min SDK 26 (Android 8).
2. Hosting on **Vercel** (Benji's choice). Vercel only hosts code, so the backend is: a TypeScript REST API (Hono) on Vercel Functions in region `fra1`, **Postgres from Neon** via the Vercel Marketplace (Frankfurt), and **Vercel Blob** for receipt photos. Roles are enforced in the API, not only in the UI.
3. Push notifications in v1 via Firebase Cloud Messaging (needed for Android push; only FCM is used from Firebase, no Firebase database).
4. One Verein (CPA) only, no multi-club support. UI language German.
5. Members join by invite from the Vorstand; no open sign-up.
6. Online first; read cache on the device, no full offline editing.
7. DSGVO: data stays in EU regions; members can see their own data.
8. "Receipts" = **Einnahmen** (income). "Official / unofficial resources" = **Vereinskonto vs. Barkasse**.
9. Members see only their own hours. Inventory is Vorstand-only (except: members may view the stock list, decision 15). Logged hours need no approval.

10. CPA Tokens added 2026-12-07: 5 tokens per logged hour, visible top right of the app. Tokens **can be spent** (confirmed 2026-12-08). Open points for the cpa-tokens spec: what tokens are spent on (rewards catalogue? who manages it?), who books a spend (member self-service or Vorstand), can the balance go negative, do tokens expire yearly, can the Vorstand grant bonus tokens?
11. Invites and password resets use one-time codes (no email service). Kassenwart can read all bookings.
12. Repo: https://github.com/BigBensche1/CPA-Vereinsmanagement-APP (one repo: `backend/`, `android/`, `docs/`, `tasks/`).
13. Design (2026-12-09): the Verein is CPA "Covert Phantoms Airsoft". Logo `docs/design/cpa-logo.jpg`; colour scheme from the event flyer `docs/design/flyer-airsoft-event.jpg`: smoky near-black/charcoal background (#0A0908 to #211B18, brown-grey smoke #41251E/#5B483E), signal red accent (~#F20611, dark red #8A090E), off-white text (#AEA49D to white), condensed bold uppercase headings. Dark theme only. Used from app-shell on (theme, login, app icon). A higher-resolution logo was requested from Benji.
14. To do for the `calendar` spec (2026-12-09): **Game calendar** ("Spielkalender") for planned Airsoft games, styled like the event flyer (flyer background and "AIRSOFT EVENT" headline), but listing the next games instead of one event's text. Benji's requirements:
    - Each game shows **field, date and time, price (only if entered), number of people signed up**.
    - **Fields** are a separate table maintained by the Vorstand (name, address, …); on the game form the field is picked from a dropdown.
    - **Only the Vorstand** creates and edits games and fields.
    - **Members sign up** themselves and can add **additional people** (guests, counted in the total).
    - Open for the spec: sign-up deadline / max. players; can members cancel; can the list be shared as an image.
    - **Future add-on (to do, not v1):** public web page showing the games and the number/names of people registered (external visibility, needs a privacy decision).
15. To do (2026-12-09): **Stock list** ("Bestand"): a table of everything the Verein has available, each item with **category, item no., name, joule (weapons only), value, lending price, picture** and a **stock status**:
    - **In Stock** – can be reserved for games
    - **Internal** – cannot be reserved for games
    - **Reserved** – reserved for a game
    - **Deducted** – taken out of stock (handed out for a game)
    Belongs to `inventory`; maintained by the Vorstand. **Members may view the stock list including value** (decided 2026-12-09; this replaces "inventory is Vorstand-only" for viewing, editing stays Vorstand-only).
16. To do (2026-12-09): **Equipment reservation**: members reserve equipment (e.g. rental guns) for a game by looking it up in the stock list, browsing by category and seeing item no. and picture. Only items with status In Stock can be picked; reserving sets them to Reserved. **A reservation is always tied to a game.** Not shown on the game calendar. Open: who approves, and is the lending price paid via `finances`?
17. To do (2026-12-09): **Hand-out tracking** ("Ausgabe"): a page to track which items were handed out at the start of a game day and until they are returned. Hand-out sets the status to Deducted, return sets it back to In Stock.
    - Opened from the game day via a **"Manage Hand-Outs"** button.
    - **Any member** can record hand-outs and returns, but needs the **day PIN** that the Vorstand sets for that game day. The **Vorstand needs no PIN**.
    - **Return** has three quantity fields per handed-out item: **Returned** (pre-filled with the lent quantity, back to In Stock), **Repair required** (that quantity goes to Internal) and **Losses** (that quantity is removed from stock completely). The three together must equal the lent quantity, never more.
    - This means stock items carry a **quantity** (e.g. BBs, masks), not only single numbered guns.
    - The game day is ended with a **"Close event"** button, which only works once **every lending has been returned** (Returned + Repair required + Losses recorded for all hand-outs). Assumed: closing also ends the day PIN.
    - **Anyone with the day PIN** (and the Vorstand) may press "Close event".

18. Style (2026-12-09): **everything in tile style.** Gap between tiles **8 dp** (Material 8 dp grid; chosen from Benji's 2/6/8 options), 16 dp screen padding, tiles with rounded corners on the dark flyer background.
19. CPA Token look (2026-12-09): tokens are shown as **poker chips in black and red/white with the CPA logo** on them (badge top right and in the cpa-tokens screens).
20. Game day screen (2026-12-09), part of decision 17:
    - **Everyone** sees only a **header**: general information about the event (field, date/time, price, number signed up; exact fields in the calendar spec).
    - **People with the day PIN and the Vorstand** additionally see **one tile per person who borrowed something** (members now, people registered on the web later), and on each tile what that person borrowed.
    - Tapping a person's tile opens the **return** for their lendings (Returned / Repair required / Losses, see 17).

21. Calendar (2026-12-10): the `calendar` module is the **Spielkalender** only (games as tiles with the date in the tile header; optional max. players and sign-up deadline; members can cancel until the deadline; only the Vorstand sees names, members see the number). Other club dates go into a separate **Vereinskalender** later, where games are marked with the CPA symbol. Sharing the game list as an image: later.
22. To do (2026-12-10, Benji): **check iOS compatibility** of the app. Today the app is native Android (decision 1: Kotlin + Compose); the backend API is platform-neutral. To check later: Compose Multiplatform / Kotlin Multiplatform vs. a separate iOS app, effort, Apple developer account and push via APNs.

23. To do (2026-12-12, Benji): **"Gast" role** for people who play with the Verein but aren't members.
    - The Vorstand can pick "Gast" as the role when sending out an invite to a new person.
    - Invite codes for guests may be **usable multiple times**; how often (or until when) is set on the invite. Member invite codes stay one-time.
    - A Gast only sees: the **game days** (Spielkalender, sign up), **Informationen** for their role (see 24), **their own equipment reservations** on game days, and the **AGBs and legal info** (see 25). Nothing else (no hours, tokens, Bestand, members).
    - Belongs to `identity-roles` (role, multi-use codes) and touches app-shell, calendar, announcements and inventory. Guests with their own account would also count as borrowers on the game day (SPEC-game-day open question 1).
24. To do (2026-12-12, Benji): **Informationen limited per role**: when posting, the Vorstand picks which roles see an entry (e.g. everyone incl. Gast, or members only). Part of the `announcements` spec.
25. To do (2026-12-12, Benji, separate topic): **AGBs and legal info** (terms, privacy notice, imprint) readable in the app for every role incl. Gast. Open: who provides the texts, and do users have to accept the AGBs (e.g. on first login or before reserving)?

## Answered questions

1. Receipts: income. 2. Konto vs. Barkasse: yes. 3. Own hours only. 4. Hilfebox: sender + Vorstand (assumed, not objected). 5. Inventory: Vorstand only (viewing the stock list opened to members on 2026-12-09, see 15). 6. Backend: Vercel. 7. Push: yes. 8. Hour approval: no.
