# Spec: inventory (Bestand)

Status: DRAFT, waiting for Benji's answers to the open questions
Module map: [CAPABILITY-MAP.md](CAPABILITY-MAP.md), decisions 15–20. Depends on identity-roles and app-shell (done). The calendar (done) is needed later for reservations and the game day.

## Scope

Decisions 15–17 and 20 describe three separate pieces of work. Each could ship on its own:

1. **Stock list** (decision 15): the items, quantities, status In Stock / Internal, pictures. **This spec.**
2. **Equipment reservation** (decision 16): members reserve In-Stock items for a game. **A later spec**, built on this one and the calendar.
3. **Game day / hand-outs** (decisions 17 and 20): the day PIN, hand-out, return with Returned / Repair required / Losses, "Close event". **A later spec**, built on 1 and 2.

The statuses **Reserved** and **Deducted** are only set by 2 and 3. This spec prepares the data model for them (counts per status) but has no screens that set them.

## Objective

The Vorstand keeps one list of everything the Verein owns, from single numbered rental guns to boxes of BBs. Every member can look items up by category, with item number, picture, value and lending price. This list is the base for reservations and game-day hand-outs later.

### User stories

1. As **any member**, I open the "Inventar" tile and see the stock list as tiles, **grouped by category**. Each tile shows the picture, item number, name, joule (weapons only), value, lending price and how many are **in stock** (e.g. "3 von 5 verfügbar").
2. As **any member**, I **search** by name or item number and **filter** by category.
3. As **any member**, I tap an item and see its details: a large picture, all fields, a notes field and the quantities per status (In Stock, Internal, and later Reserved and Deducted).
4. As **Vorstand**, I **add** an item with category, item number, name, quantity, value, lending price, joule (only for weapon categories), notes and a **picture** (camera or gallery).
5. As **Vorstand**, I **edit** an item. I **move units between In Stock and Internal** (e.g. a gun goes for repair), and **change the total quantity** (bought more, or written off).
6. As **Vorstand**, I **delete** an item that was never reserved or handed out. Otherwise I archive it, and it disappears from the list but stays in the history.
7. As **Vorstand**, I maintain the **categories** (see open question 2).
8. As **Kassenwart**, I have the same rights as a Mitglied here.

### Rules

- **Quantity**: every item has a total quantity ≥ 1 (1 for a single numbered gun, e.g. 20 for masks or BB boxes). The total is split into **In Stock + Internal** (+ later **Reserved + Deducted**), and the parts always add up to the total.
- **Item number**: unique, case-insensitive (e.g. "G-001"); see open question 4.
- **Joule**: only for items in a weapon category, 0.00–99.99 J, shown as "1,14 J".
- **Value and lending price**: in € with cents (0–99 999,99 €). Value = replacement value of one unit; lending price = price for one unit and one game day (see open question 6). The app doesn't collect money; payments come with finances.
- **Pictures**: one per item, scaled down in the app to at most 1600 px and JPEG before upload (about 200–400 KB). See open question 3 for where they're stored.
- **Who sees what**: every member sees all non-archived items, including value and Internal counts (decision 15). Only the Vorstand creates, edits, moves, deletes and sees archived items.
- **Deleting**: only items with no reservations or hand-outs ever; otherwise 409 `ITEM_IN_USE` → archive instead.

## Tech Stack

As before. New: picture upload. With Vercel Blob (decision 2) this needs `@vercel/blob` in the backend and a Blob store in the Vercel project (Benji creates it once; `BLOB_READ_WRITE_TOKEN` is then set automatically). Android: `ActivityResultContracts.TakePicture` / `PickVisualMedia` and Coil for loading pictures (new dependency).

## Commands

Unchanged: backend `pnpm lint && pnpm typecheck && pnpm test`; Android `./gradlew assembleDebug assembleLive testDebugUnitTest lintDebug ktlintCheck`, UI tests and screenshots in CI.

## Project Structure

- `backend/src/inventory/` – `categories.ts`, `items.ts` (routes), `pictures.ts` (upload), `service.ts` (quantity rules)
- `backend/src/db/schema.ts` + migration `0005_inventory.sql`
- `backend/tests/inventory/` – route tests; permission matrix extended
- `android/.../feature/inventory/` – `StockListScreen`, `ItemDetailScreen`, `ItemForm` (with picture), `CategoriesScreen`, ViewModels, `InventoryApi`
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
                      picture_url text NULL, archived_at timestamptz NULL,
                      created_by FK members (set null), created_at, updated_at
                      total quantity = qty_in_stock + qty_internal + qty_reserved + qty_deducted, CHECK (total >= 1)
```

### API (prefix `/api/v1`)

| Method & path | Permission | Purpose |
|---|---|---|
| `GET /inventory/items?category=&q=` | `inventory.read` | items with category, quantities, picture URL; `?archived=true` with `inventory.write` |
| `GET /inventory/items/{id}` | `inventory.read` | item detail |
| `POST /inventory/items`, `PATCH /inventory/items/{id}` | `inventory.write` | create, change fields |
| `POST /inventory/items/{id}/move` | `inventory.write` | `{from: "in_stock"\|"internal", to, quantity}` |
| `POST /inventory/items/{id}/adjust` | `inventory.write` | `{inStockDelta}` to add bought units or write units off (never below 0) |
| `PUT /inventory/items/{id}/picture` | `inventory.write` | upload JPEG (≤ 2 MB), replaces the old picture; `DELETE` removes it |
| `DELETE /inventory/items/{id}` | `inventory.write` | delete if never used, else 409 `ITEM_IN_USE`; `PATCH {archived: true}` archives |
| `GET /inventory/categories`, `POST`, `PATCH`/`DELETE /inventory/categories/{id}` | read / `inventory.write` | categories; delete in use → 409 `CATEGORY_IN_USE` |

New error codes: `ITEM_NO_EXISTS`, `ITEM_IN_USE`, `CATEGORY_IN_USE`, `CATEGORY_INACTIVE`, `NOT_ENOUGH_STOCK` (move or write-off larger than the count), `JOULE_NOT_ALLOWED` (joule on a non-weapon item).

## Testing Strategy

- **Permission matrix**: every new endpoint × role combination; members can read but never write.
- **Backend integration**: CRUD; unique item number; joule only for weapon categories; quantities always add up; move and write-off can't go below 0, including two parallel moves (row lock); delete used item → 409; archived items hidden from members; picture upload (type and size checks, storage mocked in tests).
- **Android unit**: € and joule formatting ("1,14 J"), quantity text, form validation.
- **Android UI**: Mitglied browses, searches, filters and opens an item, and sees no edit controls; Vorstand creates an item with a picture (fake camera result), moves 1 unit to Internal, and edits. Fits the 320 dp CI emulator.
- **Screenshots**: stock list, item detail (member and Vorstand), item form, categories.

## Boundaries

- **Always:** quantity rules checked on the server in one transaction; German strings; tile style with 8 dp gaps; pictures scaled down before upload.
- **Ask first:** storing pictures outside the EU; collecting lending fees; letting members change anything here.
- **Never:** let quantities go negative or stop adding up; delete an item that has a history.

## Success Criteria

1. The "Inventar" tile opens the stock list grouped by category, with search and filter; every member sees picture, item no., name, joule, value, lending price and availability.
2. The Vorstand creates, edits, archives and deletes items, moves units between In Stock and Internal, and changes the total quantity; the parts always add up.
3. Pictures can be taken or picked, are uploaded and shown in the list and detail.
4. Members can't change anything (matrix tests).
5. All tests pass in CI; screenshots show the new screens in the CPA look.

## Open Questions

1. **Split**: is it OK that this spec covers only the stock list, with reservations (decision 16) and the game day / hand-outs (decisions 17, 20) as two later specs? *My recommendation: yes, each is a full module on its own.*
2. **Categories**: a list the Vorstand maintains in the app (like fields and activities), seeded with "Waffen" (weapon), "Schutzausrüstung", "BBs & Gas", "Zubehör", "Sonstiges"? Or a fixed list?
3. **Pictures**: Vercel Blob as planned in decision 2 (you create a Blob store in the Vercel project once, region Frankfurt), or store them in the Neon database (no setup, but the database grows)? *My recommendation: Vercel Blob.*
4. **Item numbers**: does the Vorstand type them (e.g. existing labels on the guns), or should the app suggest the next one per category (e.g. "W-007")?
5. **Members and Internal**: should members also see items that are completely Internal (e.g. a gun under repair), or only items with at least one unit In Stock?
6. **Lending price**: per unit and **per game day**? And should a lending price of 0 be shown as "kostenlos"?
