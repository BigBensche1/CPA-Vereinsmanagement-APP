# Implementation Plan: inventory (stock list)

Spec: [docs/specs/SPEC-inventory.md](../docs/specs/SPEC-inventory.md) · Module map: [docs/specs/CAPABILITY-MAP.md](../docs/specs/CAPABILITY-MAP.md)
Status: DRAFT, waiting for Benji's approval. Tracker: `tasks/todo-inventory.md`.

## Overview

Adds the stock list ("Inventar"): categories and items with quantities per status. Backend first (categories, then items with the quantity rules), then the app in vertical slices: the stock list and detail for every member, the Vorstand item form with move/adjust/archive/delete, and the categories screen. Pictures, reservations and the game day are later steps.

## Architecture Decisions

- **Quantities are stored per status** (`qty_in_stock`, `qty_internal`, `qty_reserved`, `qty_deducted`); the total is computed, never stored. A DB CHECK keeps every part ≥ 0 and the total ≥ 1.
- **One place for quantity rules.** `inventory/service.ts` does move and adjust inside a transaction with `SELECT … FOR UPDATE` on the item row, so two parallel changes can't overdraw a count.
- **"Used" = has reservations or hand-outs.** Until the reservation spec exists, an item counts as used when `qty_reserved + qty_deducted > 0`; the later spec extends the check to its own tables. Delete otherwise works, archive always works.
- **Case-insensitive uniqueness** for item number and category name via unique indexes on `lower(...)`; the API maps the violation to `ITEM_NO_EXISTS` / `CATEGORY_EXISTS`.
- **Money in cents, joule as `numeric(4,2)`** sent as a number with two decimals; the app formats "12,50 €", "kostenlos" and "1,14 J".
- **Archived items** are only returned with `?archived=true` and `inventory.write`; members get 404 for an archived item's detail.
- **No new permissions**: `inventory.read` (all roles) and `inventory.write` (Vorstand) already exist.
- **One PR per task**, stacked where needed, merged on Benji's "merge".

## Dependency graph

```
T1 Categories API + migration ── T2 Items API (CRUD, move/adjust, archive/delete, filters)
T2 ── T3 App: stock list + detail ── T4 App: Vorstand item form, move/adjust, archive/delete
T1 + T3 ── T5 App: Vorstand categories screen
```

## Task List

### Phase 1: Backend

## Task 1: Categories API and migration
**Description:** Migration `0005_inventory` with `inventory_categories` and `inventory_items` (all quantity columns and checks) and the five seeded categories ("Waffen" as weapon category, "Schutzausrüstung", "BBs & Gas", "Zubehör", "Sonstiges"). Routes for categories: list (ordered by `sort_order`), create, edit (name, weapon flag, order, active), delete unless used.
**Acceptance criteria:**
- [ ] Migration applies and seeds the five categories; name unique case-insensitive (`CATEGORY_EXISTS`)
- [ ] Delete a category with items → 409 `CATEGORY_IN_USE`; deactivate works
- [ ] Matrix test: all roles read, only Vorstand writes
**Verification:** `pnpm lint && pnpm typecheck && pnpm test`
**Dependencies:** None · **Files:** `db/schema.ts`, migration, `inventory/categories.ts`, `create-app.ts`, tests
**Size:** S

## Task 2: Items API with quantity rules
**Description:** Item list (`?category=&q=`, archived only for the Vorstand), detail, create, edit, archive/unarchive, delete, `move` and `adjust` with row locks.
**Acceptance criteria:**
- [ ] Create/edit validate item no. (≤ 20, unique ci → `ITEM_NO_EXISTS`), name ≤ 80, money range, joule only for weapon categories (`JOULE_NOT_ALLOWED`), inactive category → `CATEGORY_INACTIVE`
- [ ] Move and adjust keep the parts adding up; going below 0 or total 0 → `NOT_ENOUGH_STOCK`; two parallel moves of the last unit → one 200, one 409
- [ ] Used item delete → 409 `ITEM_IN_USE`; archived items hidden from members (list and detail); search matches name and item no.
**Verification:** `pnpm test` · matrix test
**Dependencies:** T1 · **Files:** `inventory/items.ts`, `inventory/service.ts`, `create-app.ts`, tests
**Size:** M

### Checkpoint: Backend (after T1–T2)
- [ ] CI green; production migration ran after merge

### Phase 2: App

## Task 3: Stock list and item detail
**Description:** `InventoryApi` + DTOs; the "Inventar" tile opens `StockListScreen`: search field, category filter chips, items as tiles grouped by category headers (item no., name, joule for weapons, value, lending price or "kostenlos", "3 von 5 verfügbar"). `ItemDetailScreen` with all fields, notes and quantities per status.
**Acceptance criteria:**
- [ ] Formatting unit tests ("12,50 €", "kostenlos", "1,14 J", "3 von 5 verfügbar")
- [ ] Empty, loading and error states; search and filter work; fits the 320 dp emulator
- [ ] UI test: Mitglied opens tile, searches, filters, opens an item, sees no edit controls; screenshots of list and detail
**Verification:** CI build, unit and UI tests, screenshots
**Dependencies:** T2 · **Files:** `InventoryApi.kt`, `ApiModule.kt`, `feature/inventory/*`, `AppRoot.kt`, `HomeTiles.kt`, strings, tests
**Size:** M

## Task 4: Vorstand: item form, move/adjust, archive/delete
**Description:** For `inventory.write`: FAB "Artikel anlegen" and "Bearbeiten" open `ItemFormScreen` (category dropdown of active categories, item no., name, quantity on create, value, lending price, joule only for weapon categories, notes). On the detail: "Umbuchen" (In Stock ↔ Internal with quantity), "Bestand ändern" (+/− units), "Archivieren", "Löschen" (with confirmation; `ITEM_IN_USE` → offer archive). Toggle "Archivierte anzeigen" in the list.
**Acceptance criteria:**
- [ ] Form validation mirrors the server; server errors shown in German
- [ ] Vorstand creates an item, moves 1 unit to Internal and edits it (UI test with fake API); Mitglied sees no FAB or actions
- [ ] Screenshots of form and Vorstand detail
**Verification:** CI unit and UI tests, screenshots
**Dependencies:** T3 · **Files:** `feature/inventory/*`, `AppRoot.kt`, strings, tests
**Size:** M

## Task 5: Vorstand: categories screen
**Description:** "Kategorien verwalten" from the stock list (Vorstand only): add, rename, weapon flag, move up/down, deactivate/reactivate, delete unused (`CATEGORY_IN_USE` shown).
**Acceptance criteria:**
- [ ] Add, rename, reorder and deactivate work (UI test); inactive categories are not offered in the item form
- [ ] Mitglied has no entry to the screen
- [ ] Screenshot of the categories screen
**Verification:** CI unit and UI tests, screenshots
**Dependencies:** T1, T3 · **Files:** `feature/inventory/*`, `AppRoot.kt`, strings, tests
**Size:** S

### Checkpoint: inventory complete
- [ ] All CI green, Benji's phone check, spec status DONE

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Quantities stop adding up after parallel changes | Wrong stock | Row lock + DB CHECKs; parallel-move test |
| "Used" check is too weak until reservations exist | Item with history deleted later | Check reserved/deducted counts now; reservation spec extends the check before it ships |
| Long lists are slow on the phone | Laggy scrolling | LazyColumn with stable keys; server-side search |
| Vercel previews still fail (Neon branch limit) | Red preview checks | Not code-related; GitHub Actions CI is the verifying check |

## Open Questions
None.
