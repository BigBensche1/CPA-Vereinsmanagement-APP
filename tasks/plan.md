# Implementation Plan: identity-roles (Login, Mitglieder, Rollen)

Spec: [docs/specs/SPEC-identity-roles.md](../docs/specs/SPEC-identity-roles.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: APPROVED by Benji on 2026-12-08. Tracker: `tasks/todo.md` (no external issue tracker).

## Overview

The repo is empty, so this plan also lays the foundation every later module uses: the backend on Vercel with
Neon Postgres, the Android project, the test setup and CI. It then delivers login, invites, roles and member
management as vertical slices, so after Task 5 the first Vorstand can already log in on a real phone.

## Architecture Decisions

- **One repo, two apps:** `backend/` (TypeScript, Hono on Vercel Functions `fra1`) and `android/` (Kotlin, Compose). Specs in `docs/specs/`, plans in `tasks/`.
- **Deploy early:** Task 1 already deploys a health endpoint to Vercel with Neon, because hosting is the least familiar piece and should fail fast.
- **Permissions in one table** (`permissions.ts`), checked as middleware on every route, and returned by `GET /me` so the app never hard-codes roles.
- **Roles and status read from the database on every request**, so role changes and deactivation take effect immediately. JWT carries only the member id.
- **Codes instead of email** for invites and password resets (approved).
- **Permission matrix test** grows with every endpoint and fails if an endpoint has no entry.
- **Test DB:** local Postgres in Docker for tests and CI; Neon branches only for preview deployments.

## Dependency graph

```
T1 Backend scaffold + deploy ──┬── T3 Schema, permissions, seed ── T4 Redeem + /me ── T5 Login/refresh/logout
                               │                                                         │
T2 Android scaffold ───────────┴──────────── T6 Android auth core ── T7 Login + redeem screens
                                                                                         │
                          T8 Member mgmt API ── T9 Android member mgmt ── T10 Profile ── T11 Release check
```

## Task List

### Phase 1: Foundation

## Task 1: Backend scaffold deployed to Vercel
**Description:** Create `backend/` with Hono, TypeScript strict, ESLint/Prettier, Vitest, Drizzle wired to Postgres, and `GET /api/v1/health` that also checks the DB connection. Deploy to Vercel (region `fra1`) with a Neon database from the Vercel Marketplace (Frankfurt). Add `docker-compose.yml` with Postgres for local tests.
**Acceptance criteria:**
- [ ] `GET /api/v1/health` returns `{ ok: true, db: "up" }` locally and on the Vercel URL
- [ ] `pnpm test` runs a health test against local Docker Postgres
**Verification:** `pnpm lint && pnpm typecheck && pnpm test` · `curl https://<vercel-url>/api/v1/health`
**Dependencies:** None · **Needs from Benji:** Vercel account linked to the repo + Neon added via Marketplace (I'll give step-by-step links)
**Files:** `backend/package.json`, `backend/src/app.ts`, `backend/api/index.ts`, `backend/vercel.json`, `backend/tests/health.test.ts`, `docker-compose.yml`
**Size:** M

## Task 2: Android scaffold talking to the API
**Description:** Create `android/` with Compose, Material 3, Hilt, Retrofit, Navigation, ktlint and a version catalog. A placeholder start screen calls `/health` and shows "Verbunden" or an error. API base URL per build type (debug → local/emulator, release → Vercel).
**Acceptance criteria:**
- [ ] `./gradlew assembleDebug testDebugUnitTest lint ktlintCheck` passes
- [ ] On an emulator the start screen shows "Verbunden" against the deployed API
**Verification:** gradle commands above · manual emulator check (screenshot)
**Dependencies:** T1 · **Files:** `android/settings.gradle.kts`, `android/gradle/libs.versions.toml`, `android/app/build.gradle.kts`, `MainActivity.kt`, `core/network/ApiModule.kt`
**Size:** M

## Task 3: Schema, permission table and first-Vorstand seed
**Description:** Drizzle schema and first migration for `members`, `member_roles`, `access_codes`, `refresh_tokens`, `login_attempts`. `permissions.ts` with the role → permission table from the spec and `requirePermission()` middleware. Code generator (8 chars, unambiguous alphabet, hashed). `pnpm seed:vorstand` creates the first Vorstand and prints an invite code.
**Acceptance criteria:**
- [ ] Unit tests cover every row of the permission table and the code alphabet
- [ ] `seed:vorstand` creates an `invited` member with roles MITGLIED + VORSTAND and prints a code; running it twice for the same email fails cleanly
**Verification:** `pnpm test -- permissions codes seed` · `pnpm db:migrate` on Neon
**Dependencies:** T1 · **Files:** `src/db/schema.ts`, `src/db/migrations/*`, `src/permissions.ts`, `src/auth/codes.ts`, `scripts/seed-vorstand.ts`
**Size:** M

### Checkpoint: Foundation (after T1–T3)
- [ ] Backend deployed, DB migrated, Android app connects
- [ ] All tests and lint pass
- [ ] Review with Benji

### Phase 2: Login end to end

## Task 4: Redeem code and `GET /me`
**Description:** `POST /auth/redeem` (code + email + password → activates or resets, returns access + refresh token), JWT auth middleware, `GET /me` returning profile, roles and permissions. Start the permission matrix test.
**Acceptance criteria:**
- [ ] Valid code activates the account and returns tokens; used, expired or wrong-email codes → 400 with error code
- [ ] `GET /me` returns the spec's permissions for each role combination
- [ ] Deactivated member's token → 401
**Verification:** `pnpm test -- auth/redeem me matrix`
**Dependencies:** T3 · **Files:** `src/auth/redeem.ts`, `src/auth/tokens.ts`, `src/auth/middleware.ts`, `src/members/me.ts`, `tests/matrix.test.ts`
**Size:** M

## Task 5: Login, refresh, logout, lockout
**Description:** `POST /auth/login` (Argon2id verify, lockout after 5 failures in 15 min), `POST /auth/refresh` (rotation, reuse of an old refresh token revokes the whole chain), `POST /auth/logout`.
**Acceptance criteria:**
- [ ] Correct login → tokens; wrong password and unknown email give the same error
- [ ] 6th failed attempt in 15 min → 429
- [ ] Refresh rotates; reusing an old refresh token → 401 and all tokens of that member revoked
**Verification:** `pnpm test -- auth/login auth/refresh auth/logout`
**Dependencies:** T4 · **Files:** `src/auth/login.ts`, `src/auth/refresh.ts`, `src/auth/logout.ts`, `tests/auth/*.test.ts`
**Size:** M

## Task 6: Android auth core
**Description:** Encrypted token store (DataStore + Keystore), `AuthRepository`, OkHttp interceptor that adds the access token and refreshes once on 401, session state (`LoggedIn(me)` / `LoggedOut`) as a `StateFlow`.
**Acceptance criteria:**
- [ ] Unit tests: refresh-on-401 happens once, failed refresh → LoggedOut, parallel 401s trigger a single refresh
- [ ] Tokens are not stored in plain text (checked by test on the store)
**Verification:** `./gradlew testDebugUnitTest`
**Dependencies:** T2, T5 · **Files:** `core/auth/TokenStore.kt`, `core/auth/AuthRepository.kt`, `core/network/AuthInterceptor.kt`, `core/auth/SessionManager.kt`
**Size:** M

## Task 7: Login and redeem screens
**Description:** "Anmelden" screen (email, password) and "Einladungscode einlösen" screen (code, email, password, repeat). German error messages per error code. After success, a placeholder home showing the member's name and roles.
**Acceptance criteria:**
- [ ] Compose UI tests: validation errors, wrong password, lockout message, successful login navigates to home
- [ ] App stays logged in after restart; "Abmelden" returns to login
- [ ] Manual: first Vorstand from `seed:vorstand` redeems and logs in on a real phone against Vercel
**Verification:** `./gradlew testDebugUnitTest connectedDebugAndroidTest` · manual phone check
**Dependencies:** T6 · **Files:** `feature/auth/LoginScreen.kt`, `LoginViewModel.kt`, `RedeemScreen.kt`, `RedeemViewModel.kt`, `res/values/strings.xml`
**Size:** M

### Checkpoint: Login (after T4–T7)
- [ ] First Vorstand logs in on a real device against production
- [ ] All tests pass, matrix test covers every endpoint so far
- [ ] Review with Benji

### Phase 3: Member management and profile

## Task 8: Member management API
**Description:** `GET /members`, `POST /members` (invite, returns code once), `PUT /members/{id}/roles`, `PUT /members/{id}/status`, `POST /members/{id}/reset-code`. Last-Vorstand rule. All endpoints in the matrix test.
**Acceptance criteria:**
- [ ] Only `members.manage` may call them (matrix test)
- [ ] Last active Vorstand cannot lose the role or be deactivated → 409 `LAST_VORSTAND`
- [ ] Duplicate email → 409; deactivation revokes refresh tokens immediately
**Verification:** `pnpm test -- members matrix`
**Dependencies:** T5 · **Files:** `src/members/routes.ts`, `src/members/service.ts`, `tests/members/*.test.ts`, `tests/matrix.test.ts`
**Size:** M

## Task 9: Android member management (Vorstand)
**Description:** "Mitglieder" screen for Vorstand: list with roles and status, invite dialog that shows the code once with a share button (Android share sheet), edit roles, (de)activate, create reset code. Entry visible only with `members.manage`.
**Acceptance criteria:**
- [ ] UI test: entry hidden for Mitglied and Kassenwart, visible for Vorstand
- [ ] Invite → share code → second device redeems it (manual)
- [ ] LAST_VORSTAND error shown as a clear German message
**Verification:** `./gradlew testDebugUnitTest connectedDebugAndroidTest` · manual two-device check
**Dependencies:** T7, T8 · **Files:** `feature/members/MembersScreen.kt`, `MembersViewModel.kt`, `InviteDialog.kt`, `EditRolesSheet.kt`
**Size:** M

## Task 10: Own profile
**Description:** `PATCH /me` (display name; password change needs current password) and an "Mein Profil" screen showing name, email, roles.
**Acceptance criteria:**
- [ ] Wrong current password → 400; new password < 10 chars → 400
- [ ] Changing the password revokes the member's other refresh tokens
- [ ] Screen shows and edits name, changes password
**Verification:** `pnpm test -- me` · `./gradlew testDebugUnitTest`
**Dependencies:** T7 · **Files:** `src/members/me.ts`, `tests/me.test.ts`, `feature/profile/ProfileScreen.kt`, `ProfileViewModel.kt`
**Size:** S

## Task 11: CI and release check
**Description:** GitHub Actions running backend lint/typecheck/tests (with Postgres service) and Android build/unit tests/lint on every PR. Walk through all success criteria of the spec on production.
**Acceptance criteria:**
- [ ] CI green on a PR
- [ ] Every success criterion in the spec checked off with evidence
**Verification:** CI run link · checklist in PR description
**Dependencies:** T8–T10 · **Files:** `.github/workflows/backend.yml`, `.github/workflows/android.yml`
**Size:** S

### Checkpoint: identity-roles complete
- [ ] All spec success criteria met
- [ ] Review with Benji, then move on to `app-shell` (tile home screen + CPA Token badge slot)

## Parallel work

- **Parallel:** T2 alongside T3–T5 (Android scaffold doesn't need auth); T10 alongside T8–T9.
- **Sequential:** T3 → T4 → T5 (schema and token chain); T6 → T7.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Vercel/Neon setup or cold starts slow the API | High | Deploy in T1; Neon serverless driver; measure `/health` latency |
| Argon2 native module fails on Vercel | Medium | Verify in T1/T3 with a deployed hash test; fallback `hash-wasm` Argon2id |
| Token refresh races on Android | Medium | Single-flight refresh with mutex, unit-tested in T6 |
| Hobby plan terms don't fit a Verein | Medium | Benji checks before go-live; nothing in the design depends on Pro |
| Lost last Vorstand access | High | LAST_VORSTAND rule + `seed:vorstand` can create a recovery invite |

## Resolved Questions (2026-12-08)

1. GitHub Actions CI in T11: approved.
2. Initial project skeleton may go straight to `main`; all later work goes through branches and PRs.

## Changes during implementation

- 2026-12-08: Backend CI (`.github/workflows/backend.yml`) added with T3 instead of T11, so every PR is checked from the start. Android CI comes with T2, because this build environment has no Android SDK and GitHub Actions builds the app.
- 2026-12-08: TypeScript pinned to 6.x (typescript-eslint doesn't support TS 7 yet). DB driver is `pg` (node-postgres) for both local Postgres and Neon's pooled connection string.
- 2026-12-08: Android compiles against API 37.2 (Compose 1.13 and AndroidX Hilt 1.4 require 37.1+) and uses Kotlin 2.4.21, because Hilt 2.61 can't read Kotlin 2.5 metadata yet. Revisit when Hilt supports 2.5.
- 2026-12-08: `refresh_tokens.rotated` added (migration 0001). Only a reused *rotated* token counts as theft; a token ended by logout, deactivation or a password change is just stale, so another device presenting it no longer ends the member's fresh sessions. Found while testing the password change.
- 2026-12-08: A password change (`PATCH /me`) ends all sessions and returns a new token pair for the current device.
