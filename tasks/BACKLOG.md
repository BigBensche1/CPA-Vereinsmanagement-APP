# Backlog: open work across all modules

One overview of what is still open. Details live in the linked to-do files and specs. Updated 2026-12-22.

## Phone checks (built, not yet checked on a phone)
- Game day (SPEC-game-day), game-day payments (SPEC-game-day-payments), game roles (SPEC-game-roles).

## Open features
- Push notifications (capability map, planned for v1): no spec yet.
- "Informationen" per role (to-do 24): SPEC-announcements, plan-announcements.md; next after it: pictures, game links, push for posts. (Gast role, AGBs/legal and the game-day lock are done; the Vorstand still has to publish the AGB texts.)
- New token earning logic and token packages: tasks/todo-cpa-tokens.md (rule still to be defined by Benji).
- Packing list for the Vorstand (several items for one member, story 7): SPEC-game-day-payments.
- Pictures for stock items (Vercel Blob): SPEC-inventory.
- Sign-up for Vereinskalender dates: tasks/todo-club-calendar.md. Share a game as image, public web page with sign-ups: SPEC-calendar / capability map.
- Android home screen widget for the app (Benji 2026-12-22): no spec yet; what it shows is still open (e.g. next game, token balance, next club date).
- iOS version: PARKED, see SPEC-ios (option A Compose Multiplatform chosen; Apple account, Mac and distribution still open).

## Release and tech
- Release-signed APK and release check: tasks/todo.md T11 (today's APK is debug-signed).
- One shared Retrofit client in ApiModule; review pg.Pool max 5 on top of the Neon pooler.
