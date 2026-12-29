# Spec: Informationen per role (module `announcements`)

Status: DONE 2026-12-29 (merged 2026-12-26 in PRs 115–118; phone check OK). Approved 2026-12-22 via Benji's answers (see "Decisions").
Module `announcements` in [CAPABILITY-MAP.md](CAPABILITY-MAP.md), with to-do 24: the Vorstand chooses, per entry, which roles see it.
Builds on [SPEC-identity-roles](SPEC-identity-roles.md), [SPEC-app-shell](SPEC-app-shell.md) and [SPEC-guest-role](SPEC-guest-role.md).
This replaces the unused 2026-12 draft (/mnt/project-files/vereinsapp/SPEC-announcements-draft.md).

## Objective

The Vorstand needs one place in the app for news: rule changes, reminders, club evenings, info for guests. Today that happens in scattered chat messages.
The "Informationen" home tile (today "Bald verfügbar") opens a list of entries. Each entry is visible only to the roles the Vorstand picked when posting.

### User stories

1. As a **Mitglied, Kassenwart or Gast**, I open the "Informationen" tile.
   - I see the entries meant for my roles, newest first.
   - Each tile shows the title, date ("DI 22.12.2026"), author and the first lines of the text.
   - **Pinned** entries stay on top (decision 2).
2. Tapping an entry shows the full text, and web links in it can be tapped.
3. The home tile shows how many entries are **new since I last opened the list**, for example a red "2", and new entries are marked in the list (decision 3).
4. As **Vorstand**, I write an entry with these fields:
   - title
   - text
   - **who sees it**: one or more of Mitglied, Kassenwart, Vorstand, Gast (decision 1; default "Mitglied")
   - optionally pinned
   - **"anzeigen bis" date, required** (decision 4)
5. As **Vorstand**, I edit and delete every entry, also those of other Vorstand members (decision 5). An edited entry shows "bearbeitet".
6. As **Vorstand**, I always see all entries, each with a small label of its audience (for example "Mitglieder + Gast").

### Rules

- **Visibility**: a user sees an entry if they hold at least one of its roles. The Vorstand sees everything.
  - Every member holds the Mitglied role, so the "Mitglied" audience reaches all members, including Kassenwart and Vorstand.
  - "Kassenwart" alone reaches only Kassenwarte (plus the Vorstand).
- **Gast** gets the new permission `announcements.read`, so guests see the tile, but only entries that include Gast.
- **Limits**: title 1–100 characters, text 1–4000 characters, plain text with line breaks, at least one role, "anzeigen bis" required and in the future when saved. The server checks all of these.
- **Order**: pinned first (the newest pinned on top), then newest first. 20 entries per page.
- **New count**: the server stores when each user last opened the list. "New" means visible to me, created after that time, and not written by me. Opening the list resets the count.
- **Expiry**: every entry has an "anzeigen bis" date (a Vienna calendar day, visible through the end of that day). After it the entry is hidden from everyone except the Vorstand, who sees it greyed out under "Abgelaufen" and can extend it. Pinned entries expire too.
- **Next, right after this module** (decision 6): pictures (flyers), links to a game, push on a new entry. Not part of this spec.

## Tech stack and commands

Unchanged: Hono + Drizzle + Neon, Kotlin + Compose. No new dependencies.
- Backend: `pnpm lint && pnpm typecheck && pnpm test`
- Android: built and tested in CI, with one UI-test and screenshot run per stack.

## Structure

- Backend:
  - `backend/src/announcements/routes.ts`
  - migration `0017_announcements.sql`
  - add `announcements.read` to GAST in `permissions.ts`
  - tests in `backend/tests/announcements/`
- Android:
  - `feature/announcements/` with list, detail, form, ViewModels and `AnnouncementsApi`
  - the home tile gets a destination and the badge

### Data model

```
announcements      id uuid PK, title (1..100), body (1..4000), audience role[] NOT NULL (≥1, from MITGLIED/KASSENWART/VORSTAND/GAST),
                   pinned bool default false, visible_until date NOT NULL (Vienna day, inclusive), created_by FK members (set null),
                   created_at, updated_at, edited_at NULL
announcement_seen  member_id PK FK members (cascade), seen_at timestamptz
```

### API (`/api/v1`)

| Method and path | Permission | Purpose |
|---|---|---|
| `GET /announcements?page=` | announcements.read | Page of 20 entries visible to me, with author name, `isNew`, `expired`, and `nextPage` |
| `POST /announcements/seen` | announcements.read | Sets my `seen_at` (the app calls it after showing the list) |
| `GET /announcements/unread-count` | announcements.read | `{count}` for the badge |
| `GET /announcements/:id` | announcements.read | One entry; 404 if it isn't visible to me |
| `POST /announcements`, `PATCH`/`DELETE /announcements/:id` | announcements.write (Vorstand) | Write, edit (sets `edited_at`), delete |

## Testing strategy

- **Permission matrix**: every new endpoint for every role.
- **Backend integration tests**:
  - visibility per audience: a Gast sees only Gast entries; Kassenwart-only entries are hidden from a plain Mitglied
  - 404 for an entry that isn't visible
  - order and paging
  - new count before and after opening the list; my own entries never count
  - limits
  - expiry
- **Android unit tests**: audience label, date format, preview text.
- **Android UI tests**:
  - a Mitglied reads entries and sees no write controls
  - a Gast sees the tile
  - the Vorstand writes an entry with an audience
  - the badge shows the count
  - all of this fits the 320 dp emulator
- **Screenshots**: list, detail, form, and the home tile with the badge.

## Boundaries

- Always: German texts, tile style with 8 dp gaps, limits checked on the server.
- Ask first: pictures or attachments (Vercel Blob), comments or reactions from members.
- Never: let anyone other than the Vorstand write; leak an entry to a role that wasn't picked, including through the detail endpoint or the count.

## Success criteria

1. The tile works for every role and shows only the entries meant for that role. The matrix and visibility tests prove it.
2. The Vorstand writes, edits and deletes entries and picks the audience. No one else can.
3. The new-count badge is correct.
4. CI is green, and the screenshots show the screens in the CPA look.

## Decisions (Benji, 2026-12-22)

1. Audience: free pick of Mitglied, Kassenwart, Vorstand, Gast; a new entry defaults to "Mitglied".
2. The Vorstand may pin entries to the top.
3. The number of new entries shows on the Informationen tile on the home screen.
4. "Anzeigen bis" is required on every entry.
5. Every Vorstand member may edit and delete every entry.
6. Pictures, links to a game and push on a new entry come next, as follow-ups after this module.
