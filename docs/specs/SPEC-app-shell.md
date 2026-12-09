# Spec: app-shell (Kachel-Startseite, Design, CPA Token Badge)

Status: DRAFT, waiting for Benji's approval
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decisions 13, 18, 19. Depends on identity-roles (done).

## Objective

Turn the placeholder home screen into the CPA app's real start page: a tile grid in the CPA look (logo, smoky dark background, signal red), the CPA Token chip top right on every screen, and one shared set of tile/list components that every later module (calendar, time tracking, stock, …) plugs into.

### User stories

1. As **any member**, after login I see the start page: CPA logo and my name at the top, my CPA Token balance as a poker chip top right, and below a grid of tiles for the areas I may use.
2. As **any member**, I tap a tile and land in that area; the back button brings me back to the start page.
3. As a **Mitglied**, I don't see tiles for areas only the Kassenwart or Vorstand may use (Finanzen, Dashboard, Mitglieder).
4. As **any member**, I see the CPA Token chip with my balance top right on every screen, and tapping it opens my token overview (placeholder until the cpa-tokens module).
5. As **any member**, the login and code screens also show the CPA logo and use the dark CPA design.
6. As **any member**, the app icon on my phone is the CPA logo.

### Tiles (2 columns, order as listed)

Which tiles a member sees comes from the permissions in `GET /me` (no role logic in the app). Tiles of modules that are not built yet are shown dimmed with "Bald verfügbar" and can't be opened; each module enables its tile when it ships.

| Tile | Shown with permission | Module | In this module |
|---|---|---|---|
| Spielkalender | `calendar.read` | calendar | dimmed |
| Informationen | `announcements.read` | announcements | dimmed |
| Meine Stunden | `time.own.read` | time-tracking | dimmed |
| Hilfebox | `helpbox.submit` | help-box | dimmed |
| Bestand | `inventory.read` | inventory | dimmed |
| Finanzen | `finance.read` | finances | dimmed |
| Dashboard | `dashboard.view` | vorstand-dashboard | dimmed |
| Mitglieder | `members.manage` | identity-roles | **works** |
| Profil | `profile.own` | identity-roles | **works** |

Logout moves from the home screen into the Profil screen.

### Design rules (decisions 13, 18, 19)

- **Dark theme only**, independent of the phone's light/dark setting.
- Colours from the event flyer: background near-black `#0A0908`, surfaces/tiles charcoal `#211B18` with a subtle smoke gradient to `#41251E`, accent signal red `#F20611`, dark red `#8A090E` for pressed/secondary, text off-white `#F2EEEA` and muted `#AEA49D`.
- Headings condensed, bold, uppercase (flyer style); body text in the normal system font.
- **Everything is a tile**: rounded corners (12 dp), **8 dp gap** between tiles, **16 dp** screen padding. Each tile: icon, title, optional one-line subtitle; a thin red line accent like on the flyer.
- **CPA Token chip**: round poker chip in black with red/white edge marks and the CPA logo in the middle, the balance next to it, in the top app bar right on every logged-in screen.
- **Logo**: top left on the start page, large on login and code screens, and as app icon.

### Shared components (used by all later modules)

- `CpaScaffold`: top bar with title/back, CPA Token chip right, dark background.
- `TileGrid` + `Tile`: the start-page grid, reusable for sub-menus (e.g. game day hand-out tiles later).
- `CpaListTile`: a full-width tile for list rows (members, bookings, stock items).
- `EmptyState`, `ErrorState`, `LoadingState` in the CPA look.

### Token balance until cpa-tokens exists

`GET /me` gets a new field `tokenBalance` (whole number). Until time-tracking and cpa-tokens exist nobody has logged hours, so it is truthfully `0`; the cpa-tokens module later computes it (5 per hour). No new table in this module.

## Tech Stack

As in identity-roles (Kotlin 2.4, Compose BOM 2026.12, Material 3, Hilt; Hono + Drizzle backend). New:
- A condensed display font bundled in the app (assumed **Oswald**, SIL Open Font License) for headings. *(new asset, needs approval)*
- Material Icons Extended for tile icons, or our own vector icons. *(new dependency, needs approval; alternative: a handful of own vector icons)*

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `android/app/src/main/java/de/cpa/verein/ui/theme/` – colours, type (font), shapes, `CpaVereinTheme` (dark only)
- `android/app/src/main/java/de/cpa/verein/ui/components/` – `CpaScaffold`, `TileGrid`, `Tile`, `CpaListTile`, `TokenChip`, states
- `android/app/src/main/java/de/cpa/verein/feature/home/` – start page (tiles from permissions)
- `android/app/src/main/java/de/cpa/verein/feature/tokens/` – placeholder token screen
- `android/app/src/main/res/` – logo, chip drawable, adaptive launcher icon, font
- `backend/src/members/me.ts` – `tokenBalance` field

## Code Style

As identity-roles. Tile list is data, not hard-coded composables:

```kotlin
val HOME_TILES = listOf(
    HomeTile("calendar", R.string.tile_calendar, Icons.Calendar, permission = "calendar.read", route = null),
    HomeTile("members", R.string.tile_members, Icons.Group, permission = "members.manage", route = Members),
    // route = null → shown dimmed "Bald verfügbar"
)
fun visibleTiles(permissions: Set<String>) = HOME_TILES.filter { it.permission in permissions }
```

## Testing Strategy

- **Unit**: `visibleTiles()` for all 4 role combinations (Mitglied, +Kassenwart, +Vorstand, all).
- **Compose UI tests**: Mitglied sees no Finanzen/Dashboard/Mitglieder tile; Vorstand sees all 9; dimmed tile does nothing on tap; token chip visible with balance on home and on a sub-screen; Mitglieder tile opens member list.
- **Backend**: `GET /me` returns `tokenBalance: 0`; matrix test unchanged.
- **Screenshots** (CI artifact) of login, start page for Mitglied and Vorstand, members, profile, so Benji can check the look.

## Boundaries

- **Always:** take visibility from permissions, not role names; keep colours/sizes in the theme, never inline hex values in screens; German strings in `strings.xml`.
- **Ask first:** new dependencies or fonts (see Tech Stack); changing the approved colour/spacing rules.
- **Never:** show a tile whose permission the member doesn't have; fake a token balance other than what the API returns.

## Success Criteria

1. After login the start page shows the logo, the member's name, the token chip (balance from the API) and the tiles for their permissions in a 2-column grid with 8 dp gaps.
2. Mitglied sees 5 tiles (Spielkalender, Informationen, Meine Stunden, Hilfebox, Profil; plus Bestand once members get `inventory.read`, see question 2), Kassenwart additionally Finanzen, Vorstand all 9.
3. Mitglieder and Profil tiles open the existing screens; not-yet-built tiles are dimmed and show "Bald verfügbar".
4. The token chip appears top right on every logged-in screen.
5. Login, code, start, members and profile screens use the dark CPA theme; screenshots in CI show it.
6. The installed app shows the CPA logo as icon.
7. All existing tests still pass; new unit/UI tests pass in CI.

## Open Questions

1. Tile set and order above OK? Anything missing (e.g. a separate "Spieltag" tile, or "Meine Tokens" as its own tile in addition to the chip)?
2. Members may view the stock list (decision 15), but the approved permission table gives `inventory.read` only to the Vorstand. OK to give `inventory.read` to every member now (view only; `inventory.write` stays Vorstand)?
3. Font: OK to bundle **Oswald** (free, condensed, close to the flyer look)? Or do you have the flyer's font name?
4. Higher-resolution logo (1024×1024 PNG or SVG) for the app icon and chip? Otherwise I upscale the 150 px version, which will look soft.
5. Tile icons: Material icons (one extra library) or a few simple own icons?
