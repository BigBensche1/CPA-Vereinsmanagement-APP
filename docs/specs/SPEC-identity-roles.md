# Spec: identity-roles (Login, Mitglieder, Rollen)

Status: DONE (2026-12-12; in production since 2026-12-09). The release APK check (plan Task 11) is still open. APPROVED by Benji on 2026-12-07
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md). This is the first module; every other module depends on it.

## Objective

Give every Vereinsmitglied a personal login and make sure each person can only see and do what their roles allow.
The server is the authority on permissions; the app only hides what a role can't use.

### User stories

1. As **Vorstand**, I create an invite for a new member (email, display name, roles) and get a one-time **invite code** that I send to them myself (WhatsApp, Signal, in person).
2. As a **new member**, I enter the invite code in the app, set my password and land on the home screen, logged in.
3. As **any member**, I log in with email + password and stay logged in on my phone until I log out or 30 days pass without use.
4. As **Vorstand**, I see the member list, change a member's roles (Mitglied, Kassenwart, Vorstand; several at once) and deactivate or reactivate a member.
5. As **Vorstand**, I generate a **reset code** for a member who forgot their password; they use it like an invite code to set a new password.
6. As **any member**, I see my own profile (name, email, roles) and can change my display name and password.
7. As **the first Vorstand**, I am created once by a setup command, because nobody exists yet who could invite me.

### Roles and permissions

Every member always has `MITGLIED`. `KASSENWART` and `VORSTAND` are added on top. Rights are the union of all roles held. Exception (SPEC-guest-role): `GAST` is held alone, without `MITGLIED`.

| Permission | Mitglied | Kassenwart | Vorstand | Gast |
|---|:-:|:-:|:-:|:-:|
| `profile.own` (view/edit own profile) | ✓ | ✓ | ✓ | ✓ |
| `time.own.write` / `time.own.read` | ✓ | ✓ | ✓ | |
| `time.all.read` | | | ✓ | |
| `time.all.write` (manage activities, entries of others; added by SPEC-time-tracking) | | | ✓ | |
| `tokens.own.read` (own CPA Token balance) | ✓ | ✓ | ✓ | |
| `tokens.all.read`, `tokens.spend.write` (all balances, book spends; added by SPEC-cpa-tokens) | | ✓ | ✓ | |
| `tokens.all.write` (bonus, correction, cancel any booking; added by SPEC-cpa-tokens) | | | ✓ | |
| `calendar.read` | ✓ | ✓ | ✓ | ✓ |
| `announcements.read` | ✓ | ✓ | ✓ | ✓ (only posts for Gast, SPEC-announcements) |
| `calendar.help` (edit game roles, day-PIN hand-outs; added by SPEC-guest-role) | ✓ | ✓ | ✓ | |
| `calendar.write`, `announcements.write` | | | ✓ | |
| `helpbox.submit` (and read own requests) | ✓ | ✓ | ✓ | |
| `helpbox.review` | | | ✓ | |
| `finance.write` (add Ausgaben/Einnahmen) | | ✓ | | |
| `finance.read` | | ✓ | ✓ | |
| `inventory.read` (view stock incl. value; changed by app-shell decision 2, 2026-12-09) | ✓ | ✓ | ✓ | |
| `inventory.reserve` (own reservations; added by SPEC-reservations) | ✓ | ✓ | ✓ | ✓ |
| `inventory.write` | | | ✓ | |
| `members.manage` (invite, roles, deactivate, reset) | | | ✓ | |
| `dashboard.view` | | | ✓ | |
| `legal.read` (AGBs, Datenschutz, Impressum; accept them; added by SPEC-legal) | ✓ | ✓ | ✓ | ✓ |
| `legal.write` (publish texts, see who accepted; added by SPEC-legal) | | | ✓ | |
| `club.read` (Vereinskalender with club dates; added by SPEC-club-calendar) | ✓ | ✓ | ✓ | |

The mapping lives in one place in the backend (`permissions.ts`) and is returned to the app by `GET /me`, so the app never hard-codes role logic.

### Rules and edge cases

- The Verein must always have at least one active Vorstand: removing the role from, or deactivating, the last active Vorstand is refused (HTTP 409).
- Invite and reset codes: 8 characters from an unambiguous alphabet (no 0/O/1/I), single use, valid 7 days, stored only as a hash.
- An email can belong to only one member; inviting an existing email is refused (409).
- Deactivated members cannot log in and their refresh tokens are revoked immediately; their data (hours, requests) stays.
- Role and status changes take effect on the member's next request (roles and status are read from the database per request, not baked into the token).
- Login: 5 failed attempts per email in 15 minutes → locked for 15 minutes (HTTP 429). Error messages don't reveal whether an email exists.
- Passwords: at least 10 characters; hashed with Argon2id.

## Tech Stack

Exact versions are pinned when the repo is created (latest stable at that time) in `package.json` lockfile and the Gradle version catalog.

**Backend** (`backend/`)
- TypeScript, Node.js LTS, **Hono** REST API deployed as **Vercel Functions**, region `fra1` (Frankfurt)
- **Postgres on Neon** (Vercel Marketplace, EU Frankfurt), **Drizzle ORM** + drizzle-kit migrations
- **Zod** for request validation, **Argon2id** (`@node-rs/argon2`) for password hashing
- Auth: short-lived **access token** (JWT, 15 min, signed with `JWT_SECRET`) + **refresh token** (random, 30 days sliding, stored hashed, rotated on every use)
- Later modules add Vercel Blob (receipt photos) and Firebase Cloud Messaging (push)

**Android** (`android/`)
- Kotlin, Jetpack Compose, Material 3, min SDK 26, target latest
- Hilt (DI), Retrofit + kotlinx.serialization + OkHttp (auth interceptor with automatic refresh), Jetpack Navigation Compose
- Tokens in DataStore encrypted with a key from the Android Keystore

## Commands

```
# Backend
cd backend
pnpm install
pnpm dev                     # local API on http://localhost:3000 (vercel dev)
pnpm test                    # Vitest, unit + integration (needs DATABASE_URL to a test DB)
pnpm lint && pnpm typecheck  # ESLint + tsc --noEmit
pnpm db:generate             # drizzle-kit generate (new migration from schema)
pnpm db:migrate              # apply migrations
pnpm seed:vorstand -- --email <email> --name "<name>"   # one-time first Vorstand, prints invite code

# Android
cd android
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lint ktlintCheck
./gradlew connectedDebugAndroidTest   # emulator/device needed
```

## Project Structure

```
backend/
  src/
    app.ts                 # Hono app, routes mounted here
    auth/                  # login, refresh, logout, invite + reset redemption, tokens
    members/               # member list, roles, status, profile
    permissions.ts         # role → permission mapping + requirePermission() middleware
    db/schema.ts           # Drizzle schema
    db/migrations/
  api/index.ts             # Vercel entry point
  tests/                   # *.test.ts, mirrors src/
android/
  app/src/main/java/de/cpa/verein/
    core/                  # network, auth session, DI
    feature/auth/          # login, redeem code screens
    feature/members/       # member management (Vorstand)
    feature/profile/
  app/src/test/            # unit tests
  app/src/androidTest/     # Compose UI tests
docs/                      # these specs + plan
```

### Data model

```
members        id uuid PK, email citext UNIQUE, display_name, password_hash NULL,
               status ('invited'|'active'|'deactivated'), created_at, updated_at
member_roles   member_id FK, role ('MITGLIED'|'KASSENWART'|'VORSTAND'), PK(member_id, role)
access_codes   id, member_id FK, kind ('invite'|'reset'), code_hash, expires_at, used_at NULL, created_by FK
refresh_tokens id, member_id FK, token_hash, expires_at, revoked_at NULL, created_at
login_attempts email, attempted_at, success bool
```

### API (all JSON, prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `POST /auth/login` | public | email + password → access + refresh token |
| `POST /auth/redeem` | public | code + email + password → activates account / sets new password, returns tokens |
| `POST /auth/refresh` | refresh token | rotate tokens |
| `POST /auth/logout` | logged in | revoke current refresh token |
| `GET /me` | logged in | profile, roles, permissions |
| `PATCH /me` | `profile.own` | change display name / password (needs current password) |
| `GET /members` | `members.manage` | list with roles and status |
| `POST /members` | `members.manage` | invite: email, name, roles → returns invite code once |
| `PUT /members/{id}/roles` | `members.manage` | replace extra roles |
| `PUT /members/{id}/status` | `members.manage` | activate / deactivate |
| `POST /members/{id}/reset-code` | `members.manage` | returns reset code once |

Errors use one shape: `{ "error": { "code": "LAST_VORSTAND", "message": "..." } }`.

## Code Style

Backend: strict TypeScript, Prettier defaults, kebab-case files, one route module per feature, validation at the edge, permissions as middleware:

```ts
members.put(
  "/:id/roles",
  requirePermission("members.manage"),
  zValidator("json", z.object({ roles: z.array(RoleSchema) })),
  async (c) => {
    const { roles } = c.req.valid("json");
    await setRoles(c.var.db, c.req.param("id"), roles); // throws LastVorstandError → 409
    return c.json({ ok: true });
  },
);
```

Android: official Kotlin style (ktlint), one ViewModel per screen exposing `StateFlow<UiState>`, no business logic in composables. UI strings in German in `strings.xml`, never hard-coded.

## Testing Strategy

- **Permission matrix test** (backend, most important): for every endpoint × every role combination, assert allowed → 2xx and forbidden → 403. A new endpoint without a matrix entry fails the test.
- **Backend integration tests** (Vitest) against a real Postgres (local Docker or a Neon test branch), one file per route module: happy path, validation errors, last-Vorstand rule, code expiry and reuse, lockout, token rotation and revoked-token reuse.
- **Backend unit tests**: permission mapping, code generation alphabet, token helpers.
- **Android unit tests**: ViewModels for login, redeem, member list (fake repository); auth interceptor refresh-on-401 logic.
- **Android UI tests** (Compose): login error states, redeem flow, role-dependent visibility of the member-management entry.
- Coverage goal: ≥ 80 % lines in `backend/src/auth`, `backend/src/members`, `permissions.ts`.

## Boundaries

- **Always:** check permissions on the server for every endpoint; validate every input with Zod; run lint + tests before each commit; keep secrets in Vercel environment variables.
- **Ask first:** schema changes after the first migration is deployed; new dependencies beyond the stack above; changes to token lifetimes or password rules; CI config.
- **Never:** commit secrets or `.env` files; store passwords, codes or refresh tokens in plain text; log tokens or passwords; trust role information sent by the app.

## Success Criteria

1. `pnpm seed:vorstand` creates the first Vorstand and prints an invite code; redeeming it in the app logs that person in.
2. A Vorstand can invite a member; the member redeems the code and logs in on a second device.
3. `GET /me` returns the roles and permissions from the table above for each role combination.
4. The permission matrix test passes and covers 100 % of `/api/v1` endpoints.
5. Removing the last Vorstand role or deactivating the last Vorstand returns 409 `LAST_VORSTAND`.
6. A deactivated member's next API call is refused (401), even with a still-valid access token, and refresh is refused.
7. Used or expired codes are rejected; 6 wrong passwords in 15 minutes return 429.
8. The app stays logged in after restart and logs out cleanly; tokens are not readable in plain text on the device.
9. API deployed on Vercel in `fra1`, database in Neon Frankfurt.

## Resolved Questions (2026-12-07)

1. Invites and password resets use one-time codes passed on by the Vorstand; no email service.
2. The Kassenwart can read all bookings.
3. Repo: https://github.com/BigBensche1/CPA-Vereinsmanagement-APP
4. Still open, assumed until told otherwise: member list is Vorstand-only; Vercel plan (Hobby vs. Pro) to check before go-live.
