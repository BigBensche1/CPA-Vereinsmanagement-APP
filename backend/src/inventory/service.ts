import { and, asc, eq, ilike, isNull, or, type SQL } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { inventoryCategories, inventoryItems } from "../db/schema.js";
import { notEnoughStock } from "./errors.js";

/** Quantity buckets the Vorstand can move units between (reserved/deducted come with later specs). */
export const MOVABLE = ["in_stock", "internal"] as const;
export type Movable = (typeof MOVABLE)[number];

const COLUMN = { in_stock: "qtyInStock", internal: "qtyInternal" } as const;

type ItemRow = typeof inventoryItems.$inferSelect;
type CategoryRow = Pick<typeof inventoryCategories.$inferSelect, "id" | "name" | "isWeapon">;

/** API shape of an item (SPEC-inventory): every member sees all fields incl. value and counts. */
export function toItem(item: ItemRow, category: CategoryRow) {
  const inStock = item.qtyInStock;
  const internal = item.qtyInternal;
  const reserved = item.qtyReserved;
  const deducted = item.qtyDeducted;
  return {
    id: item.id,
    itemNo: item.itemNo,
    name: item.name,
    joule: item.joule === null ? null : Number(item.joule),
    valueCents: item.valueCents,
    lendingPriceCents: item.lendingPriceCents,
    notes: item.notes,
    category: { id: category.id, name: category.name, isWeapon: category.isWeapon },
    quantities: {
      inStock,
      internal,
      reserved,
      deducted,
      total: inStock + internal + reserved + deducted,
    },
    archived: item.archivedAt !== null,
  };
}

/** Escapes LIKE wildcards so a search for "50%" finds exactly that. */
const likePattern = (q: string) => `%${q.replace(/[\\%_]/g, (m) => `\\${m}`)}%`;

export type ItemFilter = { categoryId?: string; q?: string; includeArchived: boolean };

/** Items ordered like the category list, then by name and item number. */
export async function listItems(db: Db, filter: ItemFilter) {
  const where: (SQL | undefined)[] = [];
  if (!filter.includeArchived) where.push(isNull(inventoryItems.archivedAt));
  if (filter.categoryId) where.push(eq(inventoryItems.categoryId, filter.categoryId));
  if (filter.q) {
    const p = likePattern(filter.q);
    where.push(or(ilike(inventoryItems.name, p), ilike(inventoryItems.itemNo, p)));
  }
  const rows = await db
    .select({ item: inventoryItems, category: inventoryCategories })
    .from(inventoryItems)
    .innerJoin(inventoryCategories, eq(inventoryItems.categoryId, inventoryCategories.id))
    .where(and(...where))
    .orderBy(
      asc(inventoryCategories.sortOrder),
      asc(inventoryCategories.name),
      asc(inventoryItems.name),
      asc(inventoryItems.itemNo),
    );
  return rows.map((r) => toItem(r.item, r.category));
}

export async function findItem(db: Db, id: string) {
  const [row] = await db
    .select({ item: inventoryItems, category: inventoryCategories })
    .from(inventoryItems)
    .innerJoin(inventoryCategories, eq(inventoryItems.categoryId, inventoryCategories.id))
    .where(eq(inventoryItems.id, id));
  return row ? toItem(row.item, row.category) : undefined;
}

/** Runs a quantity change on the locked item row, so parallel changes can't overdraw a count. */
async function withLockedItem(
  db: Db,
  id: string,
  change: (item: ItemRow) => Partial<Pick<ItemRow, "qtyInStock" | "qtyInternal">>,
): Promise<boolean> {
  return db.transaction(async (tx) => {
    const [item] = await tx
      .select()
      .from(inventoryItems)
      .where(eq(inventoryItems.id, id))
      .for("update");
    if (!item) return false;
    await tx.update(inventoryItems).set(change(item)).where(eq(inventoryItems.id, id));
    return true;
  });
}

/** Moves units between In Stock and Internal; the total stays the same. */
export function moveUnits(db: Db, id: string, from: Movable, to: Movable, quantity: number) {
  return withLockedItem(db, id, (item) => {
    const available = item[COLUMN[from]];
    if (available < quantity) {
      throw notEnoughStock(`Es sind nur ${available} Stück verfügbar.`);
    }
    return {
      [COLUMN[from]]: available - quantity,
      [COLUMN[to]]: item[COLUMN[to]] + quantity,
    };
  });
}

/** Adds bought units to In Stock or writes units off from it; at least one unit must remain. */
export function adjustInStock(db: Db, id: string, delta: number) {
  return withLockedItem(db, id, (item) => {
    const inStock = item.qtyInStock + delta;
    if (inStock < 0) {
      throw notEnoughStock(`Es sind nur ${item.qtyInStock} Stück auf Lager.`);
    }
    const total = inStock + item.qtyInternal + item.qtyReserved + item.qtyDeducted;
    if (total < 1) {
      throw notEnoughStock("Mindestens ein Stück muss bleiben. Bitte archivieren oder löschen.");
    }
    if (inStock > 9999) throw notEnoughStock("Höchstens 9999 Stück auf Lager.");
    return { qtyInStock: inStock };
  });
}
