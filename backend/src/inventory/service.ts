import { and, asc, desc, eq, gt, ilike, isNull, or, sql, type SQL } from "drizzle-orm";
import type { Db } from "../db/client.js";
import {
  games,
  inventoryCategories,
  inventoryItems,
  inventoryLendings,
  inventoryReservations,
} from "../db/schema.js";
import { outstandingSql } from "./outstanding.js";
import { itemReserved, notEnoughStock } from "./errors.js";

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

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

/** The upcoming game with the most units of this item reserved (SPEC-reservations), if any. */
async function peakReservation(tx: Tx, itemId: string, now: Date) {
  const total = sql<number>`sum(${outstandingSql()})::int`;
  const [peak] = await tx
    .select({ startsAt: games.startsAt, total })
    .from(inventoryReservations)
    .innerJoin(games, eq(inventoryReservations.gameId, games.id))
    .where(
      and(
        eq(inventoryReservations.itemId, itemId),
        gt(games.startsAt, now),
        isNull(games.cancelledAt),
      ),
    )
    .groupBy(games.id, games.startsAt)
    .orderBy(desc(total), asc(games.startsAt))
    .limit(1);
  return peak;
}

/**
 * Runs a quantity change on the locked item row, so parallel changes can't overdraw a count. In
 * Stock may not drop below what is reserved for any upcoming game (`ITEM_RESERVED`).
 */
async function withLockedItem(
  db: Db,
  id: string,
  now: Date,
  change: (item: ItemRow) => Partial<Pick<ItemRow, "qtyInStock" | "qtyInternal">>,
): Promise<boolean> {
  return db.transaction(async (tx: Tx) => {
    const [item] = await tx
      .select()
      .from(inventoryItems)
      .where(eq(inventoryItems.id, id))
      .for("update");
    if (!item) return false;
    const next = change(item);
    if (next.qtyInStock !== undefined && next.qtyInStock < item.qtyInStock) {
      const peak = await peakReservation(tx, id, now);
      if (peak && next.qtyInStock < peak.total) throw itemReserved(peak.startsAt, peak.total);
    }
    await tx.update(inventoryItems).set(next).where(eq(inventoryItems.id, id));
    return true;
  });
}

/** Moves units between In Stock and Internal; the total stays the same. */
export function moveUnits(
  db: Db,
  id: string,
  move: { from: Movable; to: Movable; quantity: number },
  now: Date,
) {
  const { from, to, quantity } = move;
  return withLockedItem(db, id, now, (item) => {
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
export function adjustInStock(db: Db, id: string, delta: number, now: Date) {
  return withLockedItem(db, id, now, (item) => {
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

/** Whether the item was ever reserved (also for past games): then it can only be archived. */
/** Whether the item was ever reserved or handed out on a game day (then it can only be archived). */
export async function hasReservations(db: Db, itemId: string) {
  const [row] = await db
    .select({ id: inventoryReservations.id })
    .from(inventoryReservations)
    .where(eq(inventoryReservations.itemId, itemId))
    .limit(1);
  if (row) return true;
  const [lent] = await db
    .select({ id: inventoryLendings.id })
    .from(inventoryLendings)
    .where(eq(inventoryLendings.itemId, itemId))
    .limit(1);
  return lent !== undefined;
}
