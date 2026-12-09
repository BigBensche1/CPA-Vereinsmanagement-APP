# Implementation Plan: app-shell (Kachel-Startseite, Design, CPA Token Chip)

Spec: [docs/specs/SPEC-app-shell.md](../docs/specs/SPEC-app-shell.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: DRAFT, waiting for Benji's approval. Tracker: `tasks/todo-app-shell.md`.
(The identity-roles plan in `tasks/plan.md` still has T1 and T11 open, so this module gets its own files instead of overwriting it.)

## Overview

Turns the placeholder home screen into the CPA start page: dark CPA theme with Oswald headings, logo on login and as
app icon, a set of shared tile components every later module reuses, a permission-driven 2-column tile grid
(Dashboard first) and the CPA Token chip top right on every logged-in screen. The backend change is small:
`inventory.read` for every member and `tokenBalance` in `GET /me`.

## Architecture Decisions

- **Theme first, then components, then screens**: colours, type and shapes live only in `ui/theme`; screens never use hex values.
- **Tiles are data** (`HOME_TILES` + `visibleTiles(permissions)`), a pure function that is unit tested; `route = null` means "Bald verfügbar".
- **Token balance comes from `GET /me`** (already loaded after login) and is held in one shared `SessionState`, so every `CpaScaffold` shows the same number without extra calls.
- **Icons**: standard Material Symbols copied as vector drawables (no new library). **Font**: Oswald TTFs bundled under `res/font` (OFL licence file added).
- **Logo**: the 150×150 JPG, made into an adaptive launcher icon (logo on black background) and a drawable for login and chip; to be replaced by a sharper file later.
- **One PR per task** on its own branch, merged on Benji's "merge".

## Dependency graph

```
T1 Backend: inventory.read + tokenBalance ──────────────────────────────┐
T2 CPA theme + font ── T3 Logo + launcher icon ── T4 Shared components ──┴── T5 Tile start page ── T6 Token chip everywhere ── T7 Screens on new components + screenshots
```

## Task List

### Phase 1: Foundation

## Task 1: Backend – `inventory.read` for all members, `tokenBalance` in `GET /me`
**Description:** Add `inventory.read` to the MITGLIED permission list (`inventory.write` stays Vorstand). `GET /me` returns `tokenBalance: 0` (integer) until cpa-tokens computes it.
**Acceptance criteria:**
- [ ] Permission tests: every role has `inventory.read`; only Vorstand has `inventory.write`
- [ ] `GET /me` returns `tokenBalance: 0` for each role combination
**Verification:** `pnpm lint && pnpm typecheck && pnpm test` · after deploy: `GET /api/v1/me` on production shows the field (checked via Benji's browser)
**Dependencies:** None · **Files:** `backend/src/permissions.ts`, `backend/src/members/me.ts`, `backend/tests/permissions.test.ts`, `backend/tests/me.test.ts`
**Size:** S

## Task 2: CPA theme and Oswald font
**Description:** Replace the current theme with the dark-only CPA theme: colour scheme from the spec, Oswald for display/headline/title styles (uppercase via a helper), shapes with 12 dp corners, spacing constants (8 dp gap, 16 dp padding). Window and status bar dark. Existing screens pick it up automatically.
**Acceptance criteria:**
- [ ] `CpaVereinTheme` ignores the system light/dark setting and always uses the CPA dark scheme
- [ ] Oswald is used for headings; body stays system font
- [ ] Login, code, home, members and profile render with the new theme (screenshot artifact)
**Verification:** `./gradlew assembleDebug testDebugUnitTest lintDebug ktlintCheck` · CI screenshots
**Dependencies:** None · **Files:** `ui/theme/Theme.kt`, `ui/theme/Color.kt`, `ui/theme/Type.kt`, `ui/theme/Dimens.kt`, `res/font/*`, `res/values/themes.xml`
**Size:** M

## Task 3: Logo, launcher icon and branded login
**Description:** Add the CPA logo as drawable and as adaptive launcher icon (all densities, black background). Show the logo large on the login and code screens.
**Acceptance criteria:**
- [ ] Installed app shows the CPA logo as icon (round and square launchers)
- [ ] Login and code screens show the logo above the form
**Verification:** gradle build + lint · CI screenshots · Benji's phone check of the icon
**Dependencies:** T2 · **Files:** `res/mipmap-*/*`, `res/drawable/cpa_logo.*`, `AndroidManifest.xml`, `LoginScreen.kt`, `RedeemScreen.kt`
**Size:** S

## Task 4: Shared components
**Description:** Build `CpaScaffold` (top bar with title/back and a slot for the token chip), `TileGrid` + `Tile` (icon, title, optional subtitle, red line accent, dimmed state with "Bald verfügbar"), `CpaListTile`, `TokenChip` (poker chip with logo + balance) and `LoadingState`/`EmptyState`/`ErrorState`.
**Acceptance criteria:**
- [ ] Compose UI tests: dimmed tile shows "Bald verfügbar" and does not call its click handler; enabled tile does
- [ ] `TokenChip` shows the given balance and has a content description ("CPA Tokens: 0")
- [ ] Grid uses 8 dp gaps and 16 dp padding from theme constants
**Verification:** gradle build/lint/ktlint · UI tests in CI · component screenshots
**Dependencies:** T2, T3 · **Files:** `ui/components/CpaScaffold.kt`, `Tile.kt`, `CpaListTile.kt`, `TokenChip.kt`, `States.kt`, `androidTest/.../ComponentsTest.kt`
**Size:** M

### Checkpoint: Look and components (after T1–T4)
- [ ] All tests and lint pass in CI
- [ ] Benji reviews the screenshots (colours, font, logo, tiles, chip)

### Phase 2: Start page

## Task 5: Tile start page from permissions
**Description:** `HOME_TILES` in spec order (Dashboard, Spielkalender, Informationen, Meine Stunden, Hilfebox, Bestand, Finanzen, Mitglieder, Profil) with Material Symbols icons and German strings; `visibleTiles(permissions)`; home shows logo, member name and the grid. Mitglieder and Profil navigate to the existing screens; the rest are dimmed. Logout moves into Profil.
**Acceptance criteria:**
- [ ] Unit test `visibleTiles()`: Mitglied 6 tiles, Mitglied+Kassenwart 7, Vorstand 9 with Dashboard first
- [ ] UI tests: Mitglied sees no Dashboard/Finanzen/Mitglieder; Mitglieder tile opens the member list; Profil has the logout button
**Verification:** `./gradlew testDebugUnitTest` · UI tests in CI · screenshots for Mitglied and Vorstand
**Dependencies:** T1, T4 · **Files:** `feature/home/HomeTiles.kt`, `HomeScreen.kt`, `AppRoot.kt`, `feature/profile/ProfileScreen.kt`, `res/drawable/ic_*.xml`, `res/values/strings.xml`, tests
**Size:** M

## Task 6: Token chip on every screen + placeholder token screen
**Description:** Parse `tokenBalance` from `GET /me` into the shared session state; every logged-in screen uses `CpaScaffold` with the chip; tapping it opens a placeholder "Meine CPA Tokens" screen (balance + "Kommt mit der Stundenerfassung").
**Acceptance criteria:**
- [ ] Chip shows the API balance on home and on members/profile
- [ ] Tapping the chip opens the token screen; back returns
- [ ] Unit test: `/me` without `tokenBalance` (old backend) falls back to 0 without crashing
**Verification:** unit + UI tests · screenshots
**Dependencies:** T5 · **Files:** `core/network/AuthApi.kt`, `core/auth/SessionManager.kt`, `feature/tokens/TokensScreen.kt`, `AppRoot.kt`, tests
**Size:** S/M

## Task 7: Existing screens on the new components, screenshot update
**Description:** Move members list, member detail and profile to `CpaScaffold`/`CpaListTile`/states. Update `ScreenshotTest` to cover login, home (Mitglied and Vorstand), members, profile and token screen.
**Acceptance criteria:**
- [ ] No screen uses its own top bar or inline colours any more
- [ ] Existing members/profile UI tests still pass
- [ ] Screenshot artifact contains all listed screens
**Verification:** full Android CI run · Benji checks screenshots and the live APK on his phone
**Dependencies:** T6 · **Files:** `feature/members/MembersScreen.kt`, `feature/profile/ProfileScreen.kt`, `screenshots/ScreenshotTest.kt`
**Size:** M

### Checkpoint: app-shell complete
- [ ] All spec success criteria met, CI green
- [ ] Benji's phone check with the live APK (icon, start page, chip)
- [ ] Spec status updated; next module chosen from the map

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| 150 px logo looks soft as launcher icon and chip | Medium (looks) | Use it with padding on black; swap file later without code changes |
| No Android SDK in the cloud env | Builds only verifiable in CI | Keep PRs small; ktlint locally; screenshots from CI |
| Production backend lags behind app | Chip/tile mismatch | T1 merges and deploys first; app falls back to 0 tokens |

## Open Questions
None.
