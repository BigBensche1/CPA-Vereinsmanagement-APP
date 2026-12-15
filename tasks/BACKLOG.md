# Backlog: open work across all modules

One overview of what is still open. Details live in the linked to-do files and specs. Updated 2026-12-14.

## Phone checks (built, not yet checked on a phone)
- Game day (SPEC-game-day), game-day payments (SPEC-game-day-payments), game roles (SPEC-game-roles).

## Open features
- Lock a closed game day for members: SPEC-gameday-lock (approved).
- Push notifications (capability map, planned for v1): no spec yet.
- Gast role: SPEC-guest-role (approved). AGBs/legal info: SPEC-legal (approved; texts come later). "Informationen" per role (to-do 24): no spec yet.
- New token earning logic and token packages: tasks/todo-cpa-tokens.md (rule still to be defined by Benji).
- Packing list for the Vorstand (several items for one member, story 7): SPEC-game-day-payments.
- Pictures for stock items (Vercel Blob): SPEC-inventory.
- Vereinskalender for club dates, share a game as image, public web page with sign-ups: SPEC-calendar / capability map.
- iOS compatibility check: capability map decision 22.

## Release and tech
- Release-signed APK and release check: tasks/todo.md T11 (today's APK is debug-signed).
- One shared Retrofit client in ApiModule; review pg.Pool max 5 on top of the Neon pooler.
