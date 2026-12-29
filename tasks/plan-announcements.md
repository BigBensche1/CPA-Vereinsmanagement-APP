# Implementation Plan: Informationen per role

Spec: [SPEC-announcements](../docs/specs/SPEC-announcements.md) (APPROVED 2026-12-22)
Status: DONE 2026-12-29 (all tasks merged 2026-12-26; phone check OK)

## Overview

The "Informationen" tile opens a list of posts. The Vorstand writes each post for chosen roles, with a required "anzeigen bis" date and optional pin. The home tile shows the number of new posts.
There are three code PRs on top of the spec PR. To save CI minutes, UI tests run once, by a manual run on the top branch.

## Architecture Decisions

- **Tables:**
  - `announcements`, with `audience` as a Postgres array of the existing role enum (at least one entry) and `visible_until` NOT NULL.
  - `announcement_seen`: one row per member.
  - Migration 0017.
- **Visibility is filtered in SQL:**
  - The filter is `audience && my_roles AND visible_until > now()`. The Vorstand skips both parts.
  - The list, the detail and the unread count share one helper, so no endpoint can leak a post.
- **Guests:** GAST gets `announcements.read`. The home tile already appears by permission, so guests get it automatically.
- **"Anzeigen bis":** the app sends a date. The server stores the end of that day in Europe/Vienna, the same way all-day club dates work.
- **Badge:** the home view model loads `GET /announcements/unread-count` together with the home data. Opening the list resets the count on the server.

## Task List

### Phase 1: Backend
- [ ] **T1 Announcements backend** (M)
  - **Files:**
    - `src/db/schema.ts`
    - migration 0017
    - `src/permissions.ts`: GAST gets `announcements.read`; update the tests table and the SPEC-identity-roles row
    - `src/announcements/routes.ts`, mounted in `create-app.ts`
    - `tests/announcements/announcements.test.ts`
    - matrix entries
  - **Acceptance:**
    - Create, edit and delete work, with validation: title, text, audience of at least one role, date not in the past.
    - Visibility per role is correct for the list, the detail (404 when not visible) and the count.
    - Expired posts are hidden, except for the Vorstand.
    - Order: pinned first, then newest. Paging works.
    - The unread count resets when the list is opened, and my own posts never count.
  - **Verify:** `pnpm -s lint && pnpm -s typecheck && pnpm -s test`

### Phase 2: App
- [ ] **T2 List, detail, home badge** (M)
  - **Files:**
    - `core/network/AnnouncementsApi.kt` (+ ApiModule)
    - `feature/announcements/AnnouncementsScreen.kt`, `AnnouncementDetailScreen.kt` and view models
    - home tile destination and badge (`HomeTiles.kt`, `HomeScreen.kt`)
    - `AppRoot.kt` routes, strings
    - unit and UI tests
  - **Acceptance:**
    - The tile opens the list, with pinned posts on top and new posts marked.
    - The detail shows the full text with tappable links, and "bearbeitet" when edited.
    - The badge shows the count and is gone after opening the list.
    - A Gast sees the tile.
    - The Vorstand sees an audience label on each post and an "Abgelaufen" section.
- [ ] **T3 Vorstand form** (S/M)
  - **Files:**
    - `feature/announcements/AnnouncementFormScreen.kt`: title, text, audience chips with "Mitglied" preselected, pin switch, required date picker
    - edit and delete (via ⋮, with a confirmation) on the detail; extend an expired post
    - strings, tests, screenshots
  - **Acceptance:**
    - Create, edit and delete work.
    - Missing fields or a past date show an error.
    - A new post appears right away in the list for the chosen roles.

### Checkpoint: Complete (CI UI-test run on the top branch, then Benji's phone check)

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| A post leaks to the wrong role | Guests read internal news | One shared SQL filter; matrix and visibility tests for every role, including detail and count |
| Role-array query on the enum | Migration or Drizzle trouble | Test locally against Postgres before pushing |
| CI minutes | Billing | 3 code PRs, batched pushes, one manual UI-test run |

## Follow-ups (next, decision 6)
- Pictures (flyers) on posts (Vercel Blob)
- Link a post to a game
- Push on a new post (with the notifications module)
