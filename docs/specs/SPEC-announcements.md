# Spec: announcements (Informationen)

Status: DRAFT, waiting for Benji's answers to the open questions
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), module `announcements`. Depends on identity-roles and app-shell (done). Later used by `notifications` (push on a new announcement) and the `vorstand-dashboard`.

## Objective

The Vorstand has one place to tell every member what's going on (training changes, club evenings, rules, reminders), instead of scattered chat messages. Every member opens the "Informationen" tile and sees the news, newest first, and can tell at a glance what's new since they last looked.

### User stories

1. As **any member**, I open the "Informationen" tile and see the announcements as tiles, **newest first**: title, date ("DO 10.12.2026"), author and the first lines of the text. **Pinned** announcements stay on top (question 1).
2. As **any member**, I tap an announcement and read the full text. Links in the text can be tapped.
3. As **any member**, I see on the home tile how many announcements are **new since I last opened the list** (e.g. a red "2"), and new ones are marked in the list (question 2).
4. As **Vorstand**, I **write** an announcement: title, text, optionally pinned (and expiry date, question 4). It appears for everyone right away.
5. As **Vorstand**, I **edit** or **delete** any announcement (question 5). An edited one shows "bearbeitet".
6. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Title** 1–100 characters, **text** 1–4000 characters, plain text with line breaks; web links are made tappable in the app.
- **Order**: pinned first (newest pinned on top), then the rest newest first. The list loads 20 at a time.
- **New since last visit**: the server stores, per member, when they last opened the list; "new" = created after that and not written by me. Opening the list resets the count.
- **Edit and delete**: only the Vorstand; deleting is permanent after a confirmation.
- **Push notifications** for new announcements come with the later `notifications` module, not here.

## Tech Stack

As before (Hono + Drizzle + Neon; Kotlin + Compose). No new dependencies.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/announcements/routes.ts` (+ `service.ts`), migration `0006_announcements.sql`, tests in `backend/tests/announcements/`
- `android/.../feature/announcements/` – `AnnouncementsScreen`, `AnnouncementDetailScreen`, `AnnouncementForm`, ViewModels, `AnnouncementsApi`
- Home tile "Informationen" gets its destination and the new-count badge

### Permissions

Existing: `announcements.read` (all members), `announcements.write` (Vorstand). No new permissions.

### Data model

```
announcements        id uuid PK, title text NOT NULL (1..100), body text NOT NULL (1..4000), pinned bool NOT NULL default false,
                     expires_at timestamptz NULL (question 4), created_by FK members (set null), created_at, updated_at, edited_at NULL
announcement_seen    member_id FK members PK (cascade), seen_at timestamptz NOT NULL
```

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /announcements?cursor=` | `announcements.read` | page of 20 (pinned first), each with author name and `isNew`; also sets my `seen_at` |
| `GET /announcements/unread-count` | `announcements.read` | `{count}` for the home tile badge |
| `GET /announcements/{id}` | `announcements.read` | one announcement |
| `POST /announcements`, `PATCH`/`DELETE /announcements/{id}` | `announcements.write` | write, edit (sets `edited_at`), delete |

## Testing Strategy

- **Permission matrix**: every new endpoint × role combination.
- **Backend integration**: order (pinned, newest), paging, `isNew` and unread count before and after opening the list, own posts never count as new, edit sets `edited_at`, validation limits, expired ones hidden (if question 4 = yes).
- **Android unit**: date formatting, preview text cut, link detection.
- **Android UI**: Mitglied reads list and detail, sees no write controls, badge shows the count; Vorstand writes, edits and deletes. Fits the 320 dp CI emulator.
- **Screenshots**: list, detail, form, home tile with badge.

## Boundaries

- **Always:** limits checked on the server; German strings; tile style with 8 dp gaps.
- **Ask first:** pictures or attachments (need Vercel Blob); comments or reactions from members.
- **Never:** let members write or change announcements; show member data beyond the author's display name.

## Success Criteria

1. The "Informationen" tile opens the list (pinned first, newest first) and shows the count of new announcements; every member can read them.
2. The Vorstand writes, edits and deletes announcements; members can't (matrix tests).
3. All tests pass in CI; screenshots show the new screens in the CPA look.

## Open Questions

1. **Pinning**: may the Vorstand pin important announcements to the top? (I assume yes.)
2. **"New" badge**: show the number of new announcements on the home tile and mark them in the list? (I assume yes.)
3. **Pictures**: one picture per announcement (e.g. a flyer), stored in Vercel Blob? I suggest later, together with the inventory pictures.
4. **Expiry**: optional "anzeigen bis" date after which an announcement disappears (e.g. for a one-off event)? (I assume yes, optional.)
5. **Editing**: may every Vorstand member edit and delete every announcement, or only their own? (I assume every Vorstand member.)
6. **Link to a game**: should an announcement be able to link to a game in the Spielkalender? I suggest later.
