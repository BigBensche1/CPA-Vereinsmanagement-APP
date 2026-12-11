# Spec: inventory (Bestand)

Status: DONE (merged 2026-12-11, PRs 48–53; phone check by Benji 2026-12-11). Approved by Benji 2026-12-11 (his answers are in "Decisions" at the end)
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decisions 15–20. Depends on identity-roles and app-shell (done). The calendar (done) is needed later for reservations and the game day.

## Scope

Decisions 15–17 and 20 describe three separate pieces of work. Each could ship on its own:

1. **Stock list** (decision 15): the items, quantities, status In Stock / Internal. **This spec.** Pictures follow as a later step in this module (decision 3 below).
2. **Equipment reservation** (decision 16): members reserve In-Stock items for a game. **A later spec**, built on this one and the calendar.
3. **Game day / hand-outs** (decisions 17 and 20): the day PIN, hand-out, return with Returned / Repair required / Losses, "Close event". **A later spec**, built on 1 and 2.

The statuses **Reserved** and **Deducted** are only set by 2 and 3. This spec prepares the data model for them (counts per status) but has no screens that set them.

## Objective

The Vorstand keeps one list of everything the Verein owns, from single numbered rental guns to boxes of BBs. Every member can look items up by category, with item number, value and lending price (pictures later). This list is the base for reservations and game-day hand-outs later.

### User stories

1. As **any member**, I open the "Inventar" tile and see the stock list as tiles, **grouped by category**. Each tile shows the item number, name, joule (weapons only), value, lending price and how many are **in stock** (e.g. "3 von 5 verfügbar").
2. As **any member**, I **search** by name or item number and **filter** by category.
3. As **any member**, I tap an item and see its details: all fields, a notes field and the quantities per status (In Stock, Internal, and later Reserved and Deducted).
4. As **Vorstand**, I **add** an item with category, item number, name, quantity, value, lending price, joule (only for weapon categories) and notes. The item number is typed by the Vorstand (decision 4).
5. As **Vorstand**, I **edit** an item. I **move units between In Stock and Internal** (e.g. a gun goes for repair), and **change the total quantity** (bought more, or written off).
6. As **Vorstand**, I **delete** an item that was never reserved or handed out. Otherwise I archive it, and it disappears from the list but stays in the history.
7. As **Vorstand**, I maintain the **categories** in the app: add, rename, reorder, mark as weapon category, deactivate, delete unused (decision 2).
8. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Quantity**: every item has a total quantity ≥ 1 (1 for a single numbered gun, e.g. 20 for masks or BB boxes). The total is split into **In Stock + Internal** (+ later **Reserved + Deducted**), and the parts always add up to the total.
- **Item number**: typed by the Vorstand (e.g. the label on the gun), unique, case-insensitive, up to 20 characters.
- **Joule**: only for items in a weapon category, 0.00–99.99 J, shown as "1,14 J".
- **Value and lending price**: in € with cents (0–99 999,99 €). Value = replacement value of one unit; lending price = price for **one unit and one game day**; a lending price of 0 is shown as "kostenlos" (decision 6). The app doesn't collect money; payments come with finances.
- **Pictures**: later (decision 3): one per item, stored in **Vercel Blob**, scaled down in the app before upload. Not part of the first implementation; that step adds a `picture_url` column.
- **Who sees what**: every member sees all non-archived items, including value and Internal counts (decision 15). Only the Vorstand creates, edits, moves, deletes and sees archived items.
- **Deleting**: only items with no reservations or hand-outs ever; otherwise 409 `ITEM_IN_USE` → archive instead.

## Tech Stack

As before; no new dependencies now. Pictures later need `@vercel/blob` in the backend, a Blob store in the Vercel project (Benji creates it once) and Coil in the app.

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/inventory/` – `categories.ts`, `items.ts` (routes), `service.ts` (quantity rules)
- `backend/src/db/schema.ts` + migration `0005_inventory.sql`
- `backend/tests/inventory/` – route tests; permission matrix extended
- `android/.../feature/inventory/` – `StockListScreen`, `ItemDetailScreen`, `ItemForm`, `CategoriesScreen`, ViewModels, `InventoryApi`
- Home tile "Inventar" gets its destination

### Permissions

No new permissions: `inventory.read` (all members) to view; `inventory.write` (Vorstand) for everything else.

### Data model

```
inventory_categories  id uuid PK, name text NOT NULL unique (case-insensitive), is_weapon bool NOT NULL default false,
                      sort_order int NOT NULL, active bool NOT NULL default true, created_at, updated_at
inventory_items       id uuid PK, category_id FK inventory_categories (restrict), item_no text NOT NULL unique (ci),
                      name text NOT NULL (≤ 80), joule numeric(4,2) NULL, value_cents int NOT NULL CHECK (0..9999999),
                      lending_price_cents int NOT NULL default 0 CHECK (0..9999999), notes text NULL (≤ 1000),
                      qty_in_stock int NOT NULL CHECK (>= 0), qty_internal int NOT NULL default 0 CHECK (>= 0),
                      qty_reserved int NOT NULL default 0, qty_deducted int NOT NULL default 0,   -- set by later specs
                      archived_at timestamptz NULL,
                      created_by FK members (set null), created_at, updated_at
                      total quantity = qty_in_stock + qty_internal + qty_reserved + qty_deducted, CHECK (total >= 1)
```

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /inventory/items?category=&q=` | `inventory.read` | items with category and quantities; `?archived=true` with `inventory.write` |
| `GET /inventory/items/{id}` | `inventory.read` | item detail |
| `POST /inventory/items`, `PATCH /inventory/items/{id}` | `inventory.write` | create, change fields |
| `POST /inventory/items/{id}/move` | `inventory.write` | `{from: "in_stock"\|"internal", to, quantity}` |
| `POST /inventory/items/{id}/adjust` | `inventory.write` | `{inStockDelta}` to add bought units or write units off (never below 0) |
| `DELETE /inventory/items/{id}` | `inventory.write` | delete if never used, else 409 `ITEM_IN_USE`; `PATCH {archived: true}` archives |
| `GET /inventory/categories`, `POST`, `PATCH`/`DELETE /inventory/categories/{id}` | read / `inventory.write` | categories; delete in use → 409 `CATEGORY_IN_USE` |

New error codes: `ITEM_NO_EXISTS`, `CATEGORY_EXISTS`, `ITEM_IN_USE`, `CATEGORY_IN_USE`, `CATEGORY_INACTIVE`, `NOT_ENOUGH_STOCK` (move or write-off larger than the count), `JOULE_NOT_ALLOWED` (joule on a non-weapon item).

## Testing Strategy

- **Permission matrix**: every new endpoint × role combination; members can read but never write.
- **Backend integration**: CRUD; unique item number; joule only for weapon categories; quantities always add up; move and write-off can't go below 0, including two parallel moves (row lock); delete used item → 409; archived items hidden from members.
- **Android unit**: € and joule formatting ("1,14 J"), quantity text, form validation.
- **Android UI**: Mitglied browses, searches, filters and opens an item, and sees no edit controls; Vorstand creates an item, moves 1 unit to Internal, and edits. Fits the 320 dp CI emulator.
- **Screenshots**: stock list, item detail (member and Vorstand), item form, categories.

## Boundaries

- **Always:** quantity rules checked on the server in one transaction; German strings; tile style with 8 dp gaps.
- **Ask first:** storing pictures outside the EU; collecting lending fees; letting members change anything here.
- **Never:** let quantities go negative or stop adding up; delete an item that has a history.

## Success Criteria

1. The "Inventar" tile opens the stock list grouped by category, with search and filter; every member sees item no., name, joule, value, lending price and availability.
2. The Vorstand creates, edits, archives and deletes items, moves units between In Stock and Internal, and changes the total quantity; the parts always add up.
3. Members can't change anything (matrix tests).
4. All tests pass in CI; screenshots show the new screens in the CPA look.

## Decisions (Benji, 2026-12-11)

1. **Split**: yes. This spec is the stock list; equipment reservation (decision 16) and the game day / hand-outs (decisions 17, 20) get their own specs later.
2. **Categories**: maintained by the Vorstand in the app, seeded with "Waffen" (weapon category), "Schutzausrüstung", "BBs & Gas", "Zubehör", "Sonstiges".
3. **Pictures**: Vercel Blob, but **later** (kept for a follow-up step); the first implementation has no pictures.
4. **Item numbers**: typed in manually by the Vorstand.
5. **Internal items**: members see them too (with the status counts).
6. **Lending price**: per unit and per game day; 0 is shown as "kostenlos".

## Open Questions

None.
