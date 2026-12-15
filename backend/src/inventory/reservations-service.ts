import { and, asc, eq, gt, isNull, ne, sql } from "drizzle-orm";
import { effectiveDeadline } from "../calendar/service.js";
import type { Db } from "../db/client.js";
import {
  fields,
  gameDays,
  gameSignups,
  games,
  inventoryCategories,
  inventoryItems,
  inventoryReservations,
  members,
} from "../db/schema.js";
import { gameNotFound } from "../calendar/errors.js";
import {
  itemNotFound,
  itemNotReservable,
  notEnoughAvailable,
  notSignedUpForGame,
  reservationClosed,
  reservationNotFound,
} from "./errors.js";
import { ApiError } from "../errors.js";
import { outstandingSql } from "./outstanding.js";
import { isClosed } from "../gameday/closed.js";
import { gameDayClosed } from "../gameday/errors.js";

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];
type GameRow = typeof games.$inferSelect;
type GameDayRow = typeof gameDays.$inferSelect;

/**
 * Whether a reservation for this game may be created, changed or cancelled now. Members: until the
 * sign-up deadline (or the start), and never once the game day is closed (SPEC-gameday-lock).
 * `privileged` (inventory.write) skips the deadline and the closed game day but not the start; a
 * cancelled game takes no new reservations, but existing ones may still be cancelled.
 */
export function reservationOpen(
  game: GameRow,
  gameDay: GameDayRow | null,
  now: Date,
  privileged: boolean,
) {
  if (game.cancelledAt) return false;
  if (now >= game.startsAt) return false;
  if (privileged) return true;
  return !isClosed(game, gameDay, now) && now < effectiveDeadline(game);
}

function assertOpen(game: GameRow, gameDay: GameDayRow | null, now: Date, privileged: boolean) {
  if (game.cancelledAt) throw reservationClosed("Dieses Spiel wurde abgesagt.");
  if (now >= game.startsAt) throw reservationClosed("Dieses Spiel hat schon begonnen.");
  if (privileged) return;
  if (isClosed(game, gameDay, now)) throw gameDayClosed();
  if (now >= effectiveDeadline(game)) {
    throw reservationClosed("Die Anmeldefrist für dieses Spiel ist vorbei.");
  }
}

async function loadDay(tx: Tx | Db, gameId: string) {
  const [day] = await tx.select().from(gameDays).where(eq(gameDays.gameId, gameId));
  return day ?? null;
}

/** Units of the item reserved for the game, optionally without one member's own reservation. */
async function reservedFor(tx: Tx | Db, gameId: string, itemId: string, exceptMember?: string) {
  const [row] = await tx
    .select({ n: sql<number>`coalesce(sum(${outstandingSql()}), 0)::int` })
    .from(inventoryReservations)
    .where(
      and(
        eq(inventoryReservations.gameId, gameId),
        eq(inventoryReservations.itemId, itemId),
        exceptMember ? ne(inventoryReservations.memberId, exceptMember) : undefined,
      ),
    );
  return row?.n ?? 0;
}

type SaveArgs = {
  gameId: string;
  memberId: string;
  by: string;
  privileged: boolean;
  now: Date;
};

/** Checks the game is open for reservations and the member is signed up. */
async function assertCanReserve(tx: Tx, args: SaveArgs) {
  const [game] = await tx.select().from(games).where(eq(games.id, args.gameId));
  if (!game) throw gameNotFound();
  assertOpen(game, await loadDay(tx, args.gameId), args.now, args.privileged);
  const [signup] = await tx
    .select({ gameId: gameSignups.gameId })
    .from(gameSignups)
    .where(and(eq(gameSignups.gameId, args.gameId), eq(gameSignups.memberId, args.memberId)));
  if (!signup) throw notSignedUpForGame();
}

/** Locks the item row, so parallel reservations and stock changes of it wait for this one. */
async function lockItem(tx: Tx, itemId: string) {
  const [locked] = await tx
    .select({ item: inventoryItems, categoryActive: inventoryCategories.active })
    .from(inventoryItems)
    .innerJoin(inventoryCategories, eq(inventoryItems.categoryId, inventoryCategories.id))
    .where(eq(inventoryItems.id, itemId))
    .for("update", { of: inventoryItems });
  if (!locked) throw itemNotFound();
  return locked;
}

/** Sets the member's quantity of a locked item for the game; 0 removes the reservation. */
async function saveLine(
  tx: Tx,
  args: SaveArgs & { itemId: string; quantity: number },
  locked: Awaited<ReturnType<typeof lockItem>>,
) {
  const mine = and(
    eq(inventoryReservations.gameId, args.gameId),
    eq(inventoryReservations.itemId, args.itemId),
    eq(inventoryReservations.memberId, args.memberId),
  );
  if (args.quantity === 0) {
    await tx.delete(inventoryReservations).where(mine);
    return undefined;
  }
  if (locked.item.archivedAt || !locked.categoryActive) throw itemNotReservable();
  const others = await reservedFor(tx, args.gameId, args.itemId, args.memberId);
  const free = Math.max(0, locked.item.qtyInStock - others);
  if (args.quantity > free) throw notEnoughAvailable(free);
  const [saved] = await tx
    .insert(inventoryReservations)
    .values({
      gameId: args.gameId,
      itemId: args.itemId,
      memberId: args.memberId,
      quantity: args.quantity,
      createdBy: args.by,
    })
    .onConflictDoUpdate({
      target: [
        inventoryReservations.gameId,
        inventoryReservations.itemId,
        inventoryReservations.memberId,
      ],
      set: { quantity: args.quantity },
    })
    .returning();
  return saved!;
}

/**
 * Creates or changes a member's reservation of an item for a game. The item row is locked, so two
 * members can't both get the last unit and a parallel stock change waits for this one.
 */
export async function saveReservation(
  db: Db,
  args: SaveArgs & { itemId: string; quantity: number },
) {
  return db.transaction(async (tx: Tx) => {
    const locked = await lockItem(tx, args.itemId);
    if (locked.item.archivedAt || !locked.categoryActive) throw itemNotReservable();
    await assertCanReserve(tx, args);
    return (await saveLine(tx, args, locked))!;
  });
}

/**
 * Saves several of a member's reservations for one game at once (SPEC-game-day-payments story 5):
 * quantity 0 removes. All or nothing; an error names the item. Items are locked in id order, so two
 * parallel batches can't deadlock. Returns the member's reservations for the game afterwards.
 */
export async function saveReservations(
  db: Db,
  args: SaveArgs & { lines: { itemId: string; quantity: number }[] },
) {
  return db.transaction(async (tx: Tx) => {
    await assertCanReserve(tx, args);
    const lines = [...args.lines].sort((a, b) => a.itemId.localeCompare(b.itemId));
    for (const line of lines) {
      const locked = await lockItem(tx, line.itemId);
      try {
        await saveLine(tx, { ...args, ...line }, locked);
      } catch (e) {
        if (e instanceof ApiError)
          throw new ApiError(e.status, e.code, `${locked.item.name}: ${e.message}`);
        throw e;
      }
    }
    return tx
      .select({
        id: inventoryReservations.id,
        itemId: inventoryReservations.itemId,
        quantity: inventoryReservations.quantity,
      })
      .from(inventoryReservations)
      .where(
        and(
          eq(inventoryReservations.gameId, args.gameId),
          eq(inventoryReservations.memberId, args.memberId),
        ),
      );
  });
}

/**
 * Cancels a reservation. Members may cancel only their own (others look like 404) until the
 * deadline; reservations of a cancelled game can always be cleared.
 */
export async function removeReservation(
  db: Db,
  args: { id: string; memberId: string; privileged: boolean; now: Date },
) {
  await db.transaction(async (tx: Tx) => {
    const [row] = await tx
      .select({ reservation: inventoryReservations, game: games })
      .from(inventoryReservations)
      .innerJoin(games, eq(inventoryReservations.gameId, games.id))
      .where(eq(inventoryReservations.id, args.id))
      .for("update", { of: inventoryReservations });
    if (!row) throw reservationNotFound();
    if (!args.privileged && row.reservation.memberId !== args.memberId) {
      throw reservationNotFound();
    }
    if (!row.game.cancelledAt) {
      assertOpen(row.game, await loadDay(tx, row.game.id), args.now, args.privileged);
    }
    await tx.delete(inventoryReservations).where(eq(inventoryReservations.id, args.id));
  });
}

/**
 * Every reservable item (not archived, active category) with its free units for one game and the
 * member's own reservation, ordered like the stock list (SPEC-reservations: starts from the game).
 */
export async function gameAvailability(
  db: Db,
  gameId: string,
  memberId: string,
  privileged: boolean,
  now: Date,
) {
  const [row] = await db
    .select({ game: games, fieldName: fields.name })
    .from(games)
    .innerJoin(fields, eq(games.fieldId, fields.id))
    .where(eq(games.id, gameId));
  if (!row) throw gameNotFound();
  const [signup] = await db
    .select({ gameId: gameSignups.gameId })
    .from(gameSignups)
    .where(and(eq(gameSignups.gameId, gameId), eq(gameSignups.memberId, memberId)));

  const reservedTotal = sql<number>`(select coalesce(sum(${outstandingSql("r")}), 0)::int from "inventory_reservations" r where r."game_id" = ${gameId} and r."item_id" = "inventory_items"."id")`;
  const mine = sql<
    string | null
  >`(select r."id" from "inventory_reservations" r where r."game_id" = ${gameId} and r."item_id" = "inventory_items"."id" and r."member_id" = ${memberId})`;
  const myQuantity = sql<
    number | null
  >`(select r."quantity" from "inventory_reservations" r where r."game_id" = ${gameId} and r."item_id" = "inventory_items"."id" and r."member_id" = ${memberId})`;
  const items = await db
    .select({
      item: inventoryItems,
      categoryName: inventoryCategories.name,
      reservedTotal,
      myReservationId: mine,
      myQuantity,
    })
    .from(inventoryItems)
    .innerJoin(inventoryCategories, eq(inventoryItems.categoryId, inventoryCategories.id))
    .where(and(isNull(inventoryItems.archivedAt), eq(inventoryCategories.active, true)))
    .orderBy(
      asc(inventoryCategories.sortOrder),
      asc(inventoryCategories.name),
      asc(inventoryItems.name),
      asc(inventoryItems.itemNo),
    );

  return {
    game: {
      id: row.game.id,
      startsAt: row.game.startsAt,
      fieldName: row.fieldName,
      reservationOpen: reservationOpen(row.game, await loadDay(db, gameId), now, privileged),
      signedUp: signup !== undefined,
    },
    items: items.map((r) => ({
      id: r.item.id,
      itemNo: r.item.itemNo,
      name: r.item.name,
      categoryName: r.categoryName,
      lendingPriceCents: r.item.lendingPriceCents,
      valueCents: r.item.valueCents,
      joule: r.item.joule,
      inStock: r.item.qtyInStock,
      free: Math.max(0, r.item.qtyInStock - r.reservedTotal),
      myReservation:
        r.myReservationId === null ? null : { id: r.myReservationId, quantity: r.myQuantity ?? 0 },
    })),
  };
}

/** A member's reservations for games that haven't started yet, grouped by game, soonest first. */
export async function myReservations(db: Db, memberId: string, privileged: boolean, now: Date) {
  const rows = await db
    .select({
      reservation: inventoryReservations,
      game: games,
      fieldName: fields.name,
      gameDay: gameDays,
      item: {
        id: inventoryItems.id,
        itemNo: inventoryItems.itemNo,
        name: inventoryItems.name,
        lendingPriceCents: inventoryItems.lendingPriceCents,
      },
    })
    .from(inventoryReservations)
    .innerJoin(games, eq(inventoryReservations.gameId, games.id))
    .innerJoin(fields, eq(games.fieldId, fields.id))
    .leftJoin(gameDays, eq(gameDays.gameId, games.id))
    .innerJoin(inventoryItems, eq(inventoryReservations.itemId, inventoryItems.id))
    .where(and(eq(inventoryReservations.memberId, memberId), gt(games.startsAt, now)))
    .orderBy(asc(games.startsAt), asc(inventoryItems.name), asc(inventoryItems.itemNo));

  const groups = new Map<string, ReturnType<typeof newGroup>>();
  function newGroup(r: (typeof rows)[number]) {
    return {
      game: {
        id: r.game.id,
        startsAt: r.game.startsAt,
        fieldName: r.fieldName,
        cancelled: r.game.cancelledAt !== null,
        reservationOpen: reservationOpen(r.game, r.gameDay, now, privileged),
      },
      reservations: [] as {
        id: string;
        item: { id: string; itemNo: string; name: string; lendingPriceCents: number };
        quantity: number;
        lendingCents: number;
      }[],
      lendingTotalCents: 0,
    };
  }
  for (const r of rows) {
    const group = groups.get(r.game.id) ?? newGroup(r);
    groups.set(r.game.id, group);
    const lendingCents = r.reservation.quantity * r.item.lendingPriceCents;
    group.reservations.push({
      id: r.reservation.id,
      item: r.item,
      quantity: r.reservation.quantity,
      lendingCents,
    });
    group.lendingTotalCents += lendingCents;
  }
  return [...groups.values()];
}

/** Packing list for the Vorstand: every reservation of a game, per item with member names. */
export async function packingList(db: Db, gameId: string) {
  const [game] = await db
    .select({ game: games, fieldName: fields.name })
    .from(games)
    .innerJoin(fields, eq(games.fieldId, fields.id))
    .where(eq(games.id, gameId));
  if (!game) throw gameNotFound();
  const rows = await db
    .select({
      reservation: inventoryReservations,
      displayName: members.displayName,
      item: {
        id: inventoryItems.id,
        itemNo: inventoryItems.itemNo,
        name: inventoryItems.name,
        lendingPriceCents: inventoryItems.lendingPriceCents,
      },
    })
    .from(inventoryReservations)
    .innerJoin(members, eq(inventoryReservations.memberId, members.id))
    .innerJoin(inventoryItems, eq(inventoryReservations.itemId, inventoryItems.id))
    .where(eq(inventoryReservations.gameId, gameId))
    .orderBy(asc(inventoryItems.name), asc(inventoryItems.itemNo), asc(members.displayName));

  type Line = {
    item: (typeof rows)[number]["item"];
    total: number;
    members: { reservationId: string; memberId: string; displayName: string; quantity: number }[];
  };
  const lines = new Map<string, Line>();
  let lendingTotalCents = 0;
  for (const r of rows) {
    const line = lines.get(r.item.id) ?? { item: r.item, total: 0, members: [] };
    lines.set(r.item.id, line);
    line.total += r.reservation.quantity;
    line.members.push({
      reservationId: r.reservation.id,
      memberId: r.reservation.memberId,
      displayName: r.displayName,
      quantity: r.reservation.quantity,
    });
    lendingTotalCents += r.reservation.quantity * r.item.lendingPriceCents;
  }
  return {
    game: {
      id: game.game.id,
      startsAt: game.game.startsAt,
      fieldName: game.fieldName,
      cancelled: game.game.cancelledAt !== null,
    },
    items: [...lines.values()],
    lendingTotalCents,
  };
}
