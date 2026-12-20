# Spec: Gast role

Status: DONE 2026-12-20 (built in PRs 103-108, phone check OK). Approved 2026-12-15 via Benji's answers (see "Decisions")
Builds on [SPEC-identity-roles](SPEC-identity-roles.md), [SPEC-calendar](SPEC-calendar.md) and [SPEC-reservations](SPEC-reservations.md). Capability map to-do 23 (Benji 2026-12-12). To-do 24 (Informationen per role) is **not** part of this spec. To-do 25 (AGBs/legal) is [SPEC-legal](SPEC-legal.md); a Gast must accept the AGBs before signing up (decision 3).

## Objective

People who play with CPA but aren't members get their own app account with the role **Gast**. They can see the games, sign up and reserve equipment, and nothing else. The Vorstand invites them either one by one (like members) or with a **guest code that several people can use**.

### User stories

1. As the **Vorstand**, under Mitglieder → "Einladen" I pick the role **Gast** instead of Mitglied. The invite works as today (name, email, one-time code valid 7 days). Gast can't be combined with other roles.
2. As the Vorstand, under Mitglieder → ⋮ → **"Gast-Codes"** I create a guest code: how many people may use it (1–100) and until when (date, max. 90 days). I see the code once to share it (e.g. in a WhatsApp group), and the list of codes with "3 von 20 benutzt, gültig bis 31.01." I can end a code early.
3. As a **new guest with a guest code**, I tap "Code einlösen" on the login screen, enter the code, my name, email and a password, and I'm logged in as Gast. One email can only have one account.
4. As a **Gast**, my home screen shows only the tiles **Spielkalender** and **Meine Ausrüstung** (and Profil). No CPA token badge, no hours, no Bestand, no Mitglieder, no Finanzen.
5. As a Gast, I open a game, sign up (with my own extra guests, like members) and reserve equipment for it, within the same deadline rules as members. I pay on game day like everyone else (game price + lending fees).
6. As a Gast, I see the game's Helfer (Orga/Leitung/Aufbau) but can't edit them, and I can't be picked for them. I can't unlock the hand-out page with the day PIN.
7. As the **Vorstand**, I see guests in the Mitglieder list with a "Gast" label and a filter chip "Gäste". I can deactivate them, give a reset code, or **turn a Gast into a Mitglied** (Rollen → Mitglied), which removes the Gast role.
8. On the game-day hand-out page, a signed-up Gast gets a tile like any member, marked "Gast".

### Rules

- **Role `GAST`**: exclusive. A member has either GAST or any mix of MITGLIED/KASSENWART/VORSTAND. Today's "every member is MITGLIED" rule stays for the others.
- **Gast permissions**: `profile.own`, `calendar.read`, `inventory.reserve`. A new permission `calendar.help` (game roles editing, day-PIN hand-outs) goes to MITGLIED, so guests don't get it. Tokens, hours, Bestand list, member lists: none.
- **Reservation picker**: a Gast reserves from the game's availability list (already `inventory.reserve`). The item info pop-up must work from that list, without `inventory.read`.
- **Guest codes** (multi-use): stored hashed like invite codes, with `maxUses`, `usedCount`, `expiresAt`, `revokedAt`, `createdBy`. Redeeming creates an **active** member with role GAST in one transaction; the count can't go over `maxUses` with parallel redeems. Same error for every failure (wrong, used up, expired, ended). Failed redeems count in `login_attempts` like failed logins (5 per email per 15 min); with 8-character codes (about 10^12 combinations) guessing a code is not practical.
- **Counts and lists that leave guests out**: Spielkalender sign-up names stay Vorstand-only (guests count in the total like members); hours overview, token overview and the game-role picker list only non-guests.
- **Guest-only data**: none. A Gast who becomes a Mitglied keeps their sign-ups and reservations.

## Tech Stack / Commands

Unchanged; no new dependencies. Backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests in CI.

## Project Structure

- Backend: `roleEnum` + `GAST` and table `guest_codes` (migration 0014); `src/permissions.ts` (GAST, `calendar.help`); `src/members/service.ts` (invite as Gast, exclusive role rule, guest-code CRUD under `/members/guest-codes`, `members.manage`); `src/auth/redeem.ts` (`POST /auth/guest-register`); member pickers/overviews filter out GAST.
- Android: `feature/auth` ("Code einlösen" with name for guest codes), `feature/members` (role Gast on invite, Gäste chip, Gast-Codes screen), `feature/home/HomeTiles.kt` (tiles by permission already; hide token badge without `tokens.own.read`), game-day tile label.

## Testing Strategy

- Backend: permission matrix for GAST (every route); invite as Gast; GAST + MITGLIED refused; guest code redeem: happy path, used up, expired, ended, duplicate email, 10 parallel redeems on a 3-use code → exactly 3 accounts; Gast can sign up and reserve, can't edit game roles or unlock with PIN; pickers/overviews exclude guests; Gast → Mitglied.
- Android: home shows only Gast tiles and no token badge; redeem guest code screen; Gast-Codes list; Gast label on member and game-day tiles. Screenshots of the new screens.

## Boundaries

- Ask first: anything about AGBs/consent (separate spec).
- Never: store or show guest codes in plain text after creation; let a guest code create anything but a GAST account.

## Success Criteria

- A person can register with a guest code and only reach games, sign-ups and their own reservations, verified by the permission matrix test.
- Guest codes stop working after `maxUses`, the end date or "Beenden".
- The Vorstand can invite, find, deactivate and promote guests.

## Decisions (Benji 2026-12-15)

1. A Gast does **not** see the Bestand; items only show when reserving for a game.
2. A Gast may bring their own extra guests when signing up, like members.
3. Guests must accept the AGBs before they can sign up: [SPEC-legal](SPEC-legal.md), built right after this spec's backend so the sign-up check is in place before guests go live.
4. Guest-code limits OK: max. 100 uses, max. 90 days.
