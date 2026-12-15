# Spec: AGBs and legal info

Status: DRAFT 2026-12-15
Capability map to-do 25 (Benji 2026-12-12). Needed by [SPEC-guest-role](SPEC-guest-role.md): guests accept the AGBs before they can sign up (Benji 2026-12-15).

## Objective

Everyone using the app can read the Verein's **AGBs**, **Datenschutzerklärung** and **Impressum**. Before taking part in a game, a person must have **accepted** the current AGBs and Datenschutzerklärung, and the app records who accepted which version and when. The Vorstand writes and updates the texts in the app; a new version has to be accepted again.

> I don't write the legal texts. The Vorstand pastes the Verein's own texts. Until a text is published, the app shows "Noch nicht verfügbar" and no acceptance is required.

### User stories

1. As **anyone logged in** (Gast included), I open Profil → **"Rechtliches"** and see three tiles: AGBs, Datenschutz, Impressum. Each opens the text with its version date.
2. On the **login screen**, a small "Impressum · Datenschutz" link opens those two texts without logging in.
3. As a **Gast or member** who hasn't accepted the current AGBs + Datenschutz, when I tap "Anmelden" for a game (or "Ausrüstung reservieren"), a pop-up shows both texts (scrollable, links) with a checkbox "Ich akzeptiere die AGBs und die Datenschutzerklärung" and "Akzeptieren". After accepting, the sign-up continues. Without accepting, I can't sign up.
4. As the **Vorstand**, under Profil → Rechtliches → ⋮ "Bearbeiten" I edit a text (plain text with simple formatting: headings, lists, bold, links) and **publish** it as a new version. For AGBs and Datenschutz, publishing means everyone has to accept again before their next sign-up; I see a warning before publishing.
5. As the Vorstand, for each document I see how many active people accepted the current version ("23 von 41") and, per member, under Mitglieder → member detail, when they accepted which version.

### Rules

- **Documents**: `AGB`, `DATENSCHUTZ`, `IMPRESSUM`. Each has versions (text, published at, published by). Only the latest published version counts. Old versions stay stored (proof of what someone accepted).
- **Acceptance** = one record (member, AGB version, Datenschutz version, accepted at). Needed: the latest published AGB and Datenschutz version. Impressum needs no acceptance.
- **Where enforced**: the server refuses a sign-up (own sign-up, `PUT /calendar/games/:id/signup` without `memberId`) and a new reservation with `409 TERMS_NOT_ACCEPTED` when the caller hasn't accepted the current versions. Sign-ups the Vorstand makes for others are not blocked.
- **Who must accept**: everyone who signs up themselves, members and guests alike (see open question 1).
- **Nothing published yet** → no acceptance needed, so the app works as today until the Vorstand publishes.
- **Who edits**: Vorstand only (new permission `legal.write`). Everyone can read (`legal.read`, all roles incl. Gast). Impressum and Datenschutz are also readable without login.
- Existing sign-ups and reservations stay valid when a new version is published; only new sign-ups need the acceptance.

## Tech Stack / Commands

Unchanged; no new dependencies (the app renders the simple formatting itself or with Compose's built-in `AnnotatedString` + link support). Backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests in CI.

## Project Structure

- Backend: `src/legal/` (routes + service): `GET /legal/{doc}` (public for IMPRESSUM/DATENSCHUTZ, `legal.read` for AGB), `PUT /legal/{doc}` (`legal.write`, publishes a new version), `POST /legal/accept` {agbVersionId, datenschutzVersionId}, `GET /legal/status` (my acceptance + current versions), `GET /legal/stats` (`legal.write`). Tables `legal_versions`, `legal_acceptances` (migration after the guest-role one). Check in `saveSignup` and reservation create.
- Android: `feature/legal/` (Rechtliches screen, text view, accept pop-up, edit screen for the Vorstand), link on the login screen, hook in the sign-up and reserve flows.

## Testing Strategy

- Backend: publish → read; versions kept; sign-up/reserve refused with 409 without acceptance, allowed after; new version → refused again; Vorstand signing up someone else not blocked; nothing published → not required; public read of Impressum/Datenschutz without login, AGB needs login; permission matrix for `legal.write`.
- Android: accept pop-up appears on sign-up when required and continues after accepting; Rechtliches screen; login-screen link. Screenshots of the text view, pop-up and edit screen.

## Boundaries

- Never: write or suggest legal wording ourselves; texts come from the Verein.
- Never: delete old versions or acceptance records (they are the proof).

## Success Criteria

- Nobody can sign up or reserve for themselves without having accepted the current AGBs and Datenschutz, once these are published.
- The Vorstand can publish a new version and see who accepted it.
- Impressum and Datenschutz are reachable from the login screen.

## Open Questions

1. Must **members** accept too, or only **guests**? (Proposal: everyone, since the AGBs cover game participation for all.)
2. Is the check at **sign-up** enough, or should the app ask right after **login** (blocking the whole app until accepted)? (Proposal: at sign-up, so the Kassenwart and Vorstand can work without it.)
3. Do you already have the texts (AGBs, Datenschutz, Impressum), e.g. from a website or the Vereinsstatuten?
