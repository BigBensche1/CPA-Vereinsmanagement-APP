import { and, eq, isNull, sql } from "drizzle-orm";
import { gameCancelled } from "../calendar/errors.js";
import type { Db } from "../db/client.js";
import {
  gameDayGamePayments,
  gameDayItemPayments,
  gameDays,
  gameSignups,
  inventoryCategories,
  inventoryItems,
  inventoryLendings,
  inventoryReservations,
} from "../db/schema.js";
import { outstandingSql } from "../inventory/outstanding.js";
import { itemNotFound, itemNotReservable } from "../inventory/errors.js";
import {
  alreadyReturned,
  borrowerNotSignedUp,
  gameDayClosed,
  handoutsOpen,
  lendingNotFound,
  noGameDayAccess,
  notEnoughFree,
  notEnoughInStock,
  nothingToPay,
  returnSumMismatch,
} from "./errors.js";
import {
  type GameRow,
  hasAccess,
  isClosed,
  listBorrowers,
  loadGame,
  loadGameDay,
  type Tx,
} from "./service.js";

type Actor = { memberId: string; privileged: boolean; now: Date };

/**
 * Checks that the actor may record on this game day: the Vorstand always (also after the close),
 * others with an unlocked day PIN until the game day is closed.
 */
async function assertCanRecord(db: Db | Tx, game: GameRow, actor: Actor) {
  const gameDay = await loadGameDay(db, game.id);
  if (actor.privileged) return;
  if (isClosed(game, gameDay, actor.now)) throw gameDayClosed();
  if (!(await hasAccess(db, { game, gameDay, ...actor }))) throw noGameDayAccess();
}

/** Units of the item a member already got on this game day (returned or not). */
async function lentTo(tx: Tx, gameId: string, itemId: string, memberId: string) {
  const [row] = await tx
    .select({ n: sql<number>`coalesce(sum(${inventoryLendings.quantity}), 0)::int` })
    .from(inventoryLendings)
    .where(
      and(
        eq(inventoryLendings.gameId, gameId),
        eq(inventoryLendings.itemId, itemId),
        eq(inventoryLendings.memberId, memberId),
      ),
    );
  return row?.n ?? 0;
}

/**
 * Units of the item still reserved for the game and not handed out yet, over all members: each
 * reservation counts only with what its member hasn't got yet.
 */
export async function outstandingReserved(tx: Tx | Db, gameId: string, itemId: string) {
  const [row] = await tx
    .select({
      n: sql<number>`coalesce(sum(${outstandingSql()}), 0)::int`,
    })
    .from(inventoryReservations)
    .where(and(eq(inventoryReservations.gameId, gameId), eq(inventoryReservations.itemId, itemId)));
  return row?.n ?? 0;
}

/**
 * Hands out units of an item to a signed-up member (SPEC-game-day). Up to what they reserved and
 * haven't got yet; beyond that only units that are free for this game (In Stock minus what others
 * still have reserved). In Stock → Deducted, on the locked item row.
 */
export async function handOut(
  db: Db,
  args: Actor & { gameId: string; borrowerId: string; itemId: string; quantity: number },
) {
  const { gameId, borrowerId, itemId, quantity, now } = args;
  const game = await loadGame(db, gameId);
  await assertCanRecord(db, game, args);
  if (game.cancelledAt) throw gameCancelled();
  return db.transaction(async (tx: Tx) => {
    const [locked] = await tx
      .select({ item: inventoryItems, categoryActive: inventoryCategories.active })
      .from(inventoryItems)
      .innerJoin(inventoryCategories, eq(inventoryItems.categoryId, inventoryCategories.id))
      .where(eq(inventoryItems.id, itemId))
      .for("update", { of: inventoryItems });
    if (!locked) throw itemNotFound();
    const item = locked.item;

    const [signup] = await tx
      .select({ gameId: gameSignups.gameId })
      .from(gameSignups)
      .where(and(eq(gameSignups.gameId, gameId), eq(gameSignups.memberId, borrowerId)));
    if (!signup) throw borrowerNotSignedUp();

    const [reservation] = await tx
      .select()
      .from(inventoryReservations)
      .where(
        and(
          eq(inventoryReservations.gameId, gameId),
          eq(inventoryReservations.itemId, itemId),
          eq(inventoryReservations.memberId, borrowerId),
        ),
      );
    const reservedLeft = reservation
      ? Math.max(0, reservation.quantity - (await lentTo(tx, gameId, itemId, borrowerId)))
      : 0;
    const extra = Math.max(0, quantity - reservedLeft);
    if (quantity > item.qtyInStock) throw notEnoughInStock(item.qtyInStock);
    if (extra > 0) {
      if (item.archivedAt || !locked.categoryActive) throw itemNotReservable();
      const free = Math.max(0, item.qtyInStock - (await outstandingReserved(tx, gameId, itemId)));
      if (extra > free) throw notEnoughFree(free);
    }

    await tx
      .update(inventoryItems)
      .set({
        qtyInStock: item.qtyInStock - quantity,
        qtyDeducted: item.qtyDeducted + quantity,
        updatedAt: now,
      })
      .where(eq(inventoryItems.id, itemId));
    const [lending] = await tx
      .insert(inventoryLendings)
      .values({
        gameId,
        memberId: borrowerId,
        itemId,
        reservationId: reservation?.id ?? null,
        quantity,
        handedOutBy: args.memberId,
        handedOutAt: now,
      })
      .returning();
    return lending!;
  });
}

/** Locks a lending row and checks the actor may record on its game day. */
async function lockLending(tx: Tx, id: string, actor: Actor) {
  const [lending] = await tx
    .select()
    .from(inventoryLendings)
    .where(eq(inventoryLendings.id, id))
    .for("update");
  if (!lending) throw lendingNotFound();
  await assertCanRecord(tx, await loadGame(tx, lending.gameId), actor);
  if (lending.returnedAt) throw alreadyReturned();
  return lending;
}

async function lockItem(tx: Tx, id: string) {
  const [item] = await tx
    .select()
    .from(inventoryItems)
    .where(eq(inventoryItems.id, id))
    .for("update");
  if (!item) throw itemNotFound();
  return item;
}

/** Undoes a hand-out recorded by mistake (not returned yet): the units go back to In Stock. */
export async function undoHandOut(db: Db, args: Actor & { lendingId: string }) {
  await db.transaction(async (tx: Tx) => {
    const lending = await lockLending(tx, args.lendingId, args);
    const item = await lockItem(tx, lending.itemId);
    await tx
      .update(inventoryItems)
      .set({
        qtyInStock: item.qtyInStock + lending.quantity,
        qtyDeducted: item.qtyDeducted - lending.quantity,
        updatedAt: args.now,
      })
      .where(eq(inventoryItems.id, item.id));
    await tx.delete(inventoryLendings).where(eq(inventoryLendings.id, lending.id));
  });
}

/**
 * Takes a hand-out back: Zurück → In Stock, Reparatur → Internal, Verloren leaves the stock. The
 * three must add up to the lent quantity. An item whose last unit is lost is archived.
 */
export async function returnLending(
  db: Db,
  args: Actor & { lendingId: string; returned: number; repair: number; lost: number },
) {
  const { returned, repair, lost, now } = args;
  return db.transaction(async (tx: Tx) => {
    const lending = await lockLending(tx, args.lendingId, args);
    if (returned + repair + lost !== lending.quantity) throw returnSumMismatch(lending.quantity);
    const item = await lockItem(tx, lending.itemId);
    const next = {
      qtyInStock: item.qtyInStock + returned,
      qtyInternal: item.qtyInternal + repair,
      qtyDeducted: item.qtyDeducted - lending.quantity,
    };
    const total = next.qtyInStock + next.qtyInternal + next.qtyDeducted + item.qtyReserved;
    await tx
      .update(inventoryItems)
      .set({
        ...next,
        ...(total === 0 && !item.archivedAt ? { archivedAt: now } : {}),
        updatedAt: now,
      })
      .where(eq(inventoryItems.id, item.id));
    const [saved] = await tx
      .update(inventoryLendings)
      .set({
        returnedQty: returned,
        repairQty: repair,
        lostQty: lost,
        returnedBy: args.memberId,
        returnedAt: now,
        updatedAt: now,
      })
      .where(eq(inventoryLendings.id, lending.id))
      .returning();
    return { lending: saved!, itemArchived: total === 0 };
  });
}

/** Lending fee of everything handed out to the member on this game day. */
/** Which lines: one item, the game fee, or (neither) everything ("Alles bezahlt"). */
type PaymentTarget = Actor & {
  gameId: string;
  borrowerId: string;
  itemId?: string;
  game?: boolean;
};

const everything = (t: PaymentTarget) => t.itemId === undefined && !t.game;

/**
 * Ticks "bezahlt" (SPEC-game-day decision 4, SPEC-game-day-payments) for one item line, the game
 * fee, or everything. A gear line costs its reservation even before it is handed out, or more if
 * more was handed out; the game fee is price × (1 + guests). Quantity/persons and amount are
 * stored at tick time.
 */
export async function markPaid(db: Db, args: PaymentTarget) {
  const { gameId, borrowerId, itemId, now } = args;
  await assertCanRecord(db, await loadGame(db, gameId), args);
  const borrower = (await listBorrowers(db, gameId)).find((b) => b.memberId === borrowerId);
  const all = everything(args);
  const lines = (borrower?.items ?? []).filter(
    (l) => l.owed > 0 && (all || (itemId !== undefined && l.itemId === itemId)),
  );
  const gameFee = (all || args.game) && borrower?.gameFee ? borrower.gameFee : null;
  if (lines.length === 0 && gameFee === null) throw nothingToPay();
  const marked = { markedBy: args.memberId, markedAt: now };
  await db.transaction(async (tx) => {
    for (const l of lines) {
      const values = { quantity: l.owed, amountCents: l.feeCents, ...marked };
      await tx
        .insert(gameDayItemPayments)
        .values({ gameId, memberId: borrowerId, itemId: l.itemId, ...values })
        .onConflictDoUpdate({
          target: [
            gameDayItemPayments.gameId,
            gameDayItemPayments.memberId,
            gameDayItemPayments.itemId,
          ],
          set: { ...values, updatedAt: now },
        });
    }
    if (gameFee) {
      const values = { persons: gameFee.persons, amountCents: gameFee.feeCents, ...marked };
      await tx
        .insert(gameDayGamePayments)
        .values({ gameId, memberId: borrowerId, ...values })
        .onConflictDoUpdate({
          target: [gameDayGamePayments.gameId, gameDayGamePayments.memberId],
          set: { ...values, updatedAt: now },
        });
    }
  });
  return {
    amountCents: lines.reduce((n, l) => n + l.feeCents, 0) + (gameFee?.feeCents ?? 0),
  };
}

/** Takes "bezahlt" back for one item line, the game fee, or everything. */
export async function unmarkPaid(db: Db, args: PaymentTarget) {
  await assertCanRecord(db, await loadGame(db, args.gameId), args);
  const all = everything(args);
  await db.transaction(async (tx) => {
    if (all || args.itemId !== undefined) {
      await tx
        .delete(gameDayItemPayments)
        .where(
          and(
            eq(gameDayItemPayments.gameId, args.gameId),
            eq(gameDayItemPayments.memberId, args.borrowerId),
            args.itemId === undefined ? undefined : eq(gameDayItemPayments.itemId, args.itemId),
          ),
        );
    }
    if (all || args.game) {
      await tx
        .delete(gameDayGamePayments)
        .where(
          and(
            eq(gameDayGamePayments.gameId, args.gameId),
            eq(gameDayGamePayments.memberId, args.borrowerId),
          ),
        );
    }
  });
}

/**
 * "Spieltag abschließen": only when every hand-out is back. Reservations that were never picked up
 * don't block it. The day PIN stops working.
 */
export async function closeGameDay(db: Db, args: Actor & { gameId: string }) {
  const { gameId, now } = args;
  const game = await loadGame(db, gameId);
  if (isClosed(game, await loadGameDay(db, gameId), now)) throw gameDayClosed();
  await assertCanRecord(db, game, args);
  const [open] = await db
    .select({ n: sql<number>`count(*)::int` })
    .from(inventoryLendings)
    .where(and(eq(inventoryLendings.gameId, gameId), isNull(inventoryLendings.returnedAt)));
  if ((open?.n ?? 0) > 0) throw handoutsOpen(open!.n);
  await db
    .insert(gameDays)
    .values({ gameId, closedAt: now, closedBy: args.memberId })
    .onConflictDoUpdate({
      target: gameDays.gameId,
      set: { closedAt: now, closedBy: args.memberId, updatedAt: now },
    });
}
