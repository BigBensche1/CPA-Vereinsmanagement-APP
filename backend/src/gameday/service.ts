import { hash, verify } from "@node-rs/argon2";
import { and, asc, eq, sql } from "drizzle-orm";
import { gameNotFound } from "../calendar/errors.js";
import { findGame } from "../calendar/service.js";
import type { Db } from "../db/client.js";
import {
  gameDayAccess,
  gameDayGamePayments,
  gameDayItemPayments,
  gameDays,
  games,
  gameSignups,
  inventoryItems,
  inventoryLendings,
  inventoryReservations,
  members,
} from "../db/schema.js";
import {
  gameDayClosed,
  gameDayNotClosed,
  notGameDay,
  pinLocked,
  pinNotSet,
  pinWrong,
} from "./errors.js";
import { viennaMidnightAfter } from "./time.js";

export type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];
export type GameRow = typeof games.$inferSelect;
export type GameDayRow = typeof gameDays.$inferSelect;

/** Wrong PIN tries before a member is locked out of the game day, and for how long. */
export const MAX_PIN_TRIES = 5;
export const PIN_LOCK_MINUTES = 15;

/**
 * When the game day closes by itself (SPEC-game-day decision 3): at the end of the day after the
 * game, or after the day of the last reopen if that is later.
 */
export function autoCloseAt(game: Pick<GameRow, "startsAt">, gameDay?: GameDayRow | null): Date {
  const reopened = gameDay?.reopenedAt;
  const base = reopened && reopened > game.startsAt ? reopened : game.startsAt;
  return viennaMidnightAfter(base, 2);
}

export function isClosed(game: Pick<GameRow, "startsAt">, gameDay: GameDayRow | null, now: Date) {
  return gameDay?.closedAt != null || now >= autoCloseAt(game, gameDay);
}

/** True from 00:00 (Vienna) on the day of the game. */
export function hasStarted(game: Pick<GameRow, "startsAt">, now: Date) {
  return now >= viennaMidnightAfter(game.startsAt, 0);
}

export async function loadGame(db: Db | Tx, gameId: string): Promise<GameRow> {
  const [game] = await db.select().from(games).where(eq(games.id, gameId));
  if (!game) throw gameNotFound();
  return game;
}

export async function loadGameDay(db: Db | Tx, gameId: string): Promise<GameDayRow | null> {
  const [row] = await db.select().from(gameDays).where(eq(gameDays.gameId, gameId));
  return row ?? null;
}

/**
 * Whether the member may see borrowers and record hand-outs: the Vorstand (`privileged`) always,
 * others after unlocking with the day PIN, until the game day is closed.
 */
export async function hasAccess(
  db: Db | Tx,
  args: {
    game: GameRow;
    gameDay: GameDayRow | null;
    memberId: string;
    privileged: boolean;
    now: Date;
  },
) {
  const { game, gameDay, memberId, privileged, now } = args;
  if (privileged) return true;
  if (!gameDay?.pinHash || isClosed(game, gameDay, now)) return false;
  const [row] = await db
    .select({ grantedAt: gameDayAccess.grantedAt })
    .from(gameDayAccess)
    .where(and(eq(gameDayAccess.gameId, game.id), eq(gameDayAccess.memberId, memberId)));
  return row?.grantedAt != null;
}

/** Sets or changes the day PIN (Vorstand). Earlier unlocks stop working with a new PIN. */
export async function setPin(db: Db, args: { gameId: string; pin: string; by: string; now: Date }) {
  const { gameId, pin, by, now } = args;
  const game = await loadGame(db, gameId);
  if (isClosed(game, await loadGameDay(db, gameId), now)) throw gameDayClosed();
  const pinHash = await hash(pin);
  await db.transaction(async (tx: Tx) => {
    await tx
      .insert(gameDays)
      .values({ gameId, pinHash, pinSetBy: by, pinSetAt: now })
      .onConflictDoUpdate({
        target: gameDays.gameId,
        set: { pinHash, pinSetBy: by, pinSetAt: now, updatedAt: now },
      });
    await tx.delete(gameDayAccess).where(eq(gameDayAccess.gameId, gameId));
  });
}

type UnlockResult = { kind: "ok" } | { kind: "locked" } | { kind: "wrong"; left: number };

/**
 * Unlocks the game day for a member with the day PIN. Wrong tries are counted on the member's
 * access row (locked, so parallel tries count too); the 5th wrong try locks them out for 15 min.
 */
export async function unlock(
  db: Db,
  args: { gameId: string; memberId: string; pin: string; now: Date },
) {
  const { gameId, memberId, pin, now } = args;
  const game = await loadGame(db, gameId);
  const gameDay = await loadGameDay(db, gameId);
  if (!gameDay?.pinHash) throw pinNotSet();
  if (isClosed(game, gameDay, now)) throw gameDayClosed();
  if (!hasStarted(game, now)) throw notGameDay();
  const pinHash = gameDay.pinHash;
  const result = await db.transaction(async (tx: Tx): Promise<UnlockResult> => {
    await tx.insert(gameDayAccess).values({ gameId, memberId }).onConflictDoNothing();
    const where = and(eq(gameDayAccess.gameId, gameId), eq(gameDayAccess.memberId, memberId));
    const [row] = await tx.select().from(gameDayAccess).where(where).for("update");
    if (!row) return { kind: "wrong", left: MAX_PIN_TRIES };
    if (row.lockedUntil && row.lockedUntil > now) return { kind: "locked" };
    if (await verify(pinHash, pin)) {
      await tx
        .update(gameDayAccess)
        .set({ grantedAt: row.grantedAt ?? now, failedTries: 0, lockedUntil: null, updatedAt: now })
        .where(where);
      return { kind: "ok" };
    }
    const tries = row.failedTries + 1;
    if (tries >= MAX_PIN_TRIES) {
      const lockedUntil = new Date(now.getTime() + PIN_LOCK_MINUTES * 60_000);
      await tx
        .update(gameDayAccess)
        .set({ failedTries: 0, lockedUntil, updatedAt: now })
        .where(where);
      return { kind: "locked" };
    }
    await tx.update(gameDayAccess).set({ failedTries: tries, updatedAt: now }).where(where);
    return { kind: "wrong", left: MAX_PIN_TRIES - tries };
  });
  // Thrown after the transaction, so the counted try is kept.
  if (result.kind === "locked") throw pinLocked();
  if (result.kind === "wrong") throw pinWrong(result.left);
}

/** Reopens a closed game day (Vorstand only); it then stays open until the end of the next day. */
export async function reopen(db: Db, args: { gameId: string; now: Date }) {
  const { gameId, now } = args;
  const game = await loadGame(db, gameId);
  if (!isClosed(game, await loadGameDay(db, gameId), now)) throw gameDayNotClosed();
  await db
    .insert(gameDays)
    .values({ gameId, reopenedAt: now })
    .onConflictDoUpdate({
      target: gameDays.gameId,
      set: { closedAt: null, closedBy: null, reopenedAt: now, updatedAt: now },
    });
}

type BorrowerItem = {
  itemId: string;
  itemNo: string;
  name: string;
  lendingPriceCents: number;
  reservationId: string | null;
  reserved: number;
  /** What this line costs: the reservation, or more if more was handed out. */
  owed: number;
  feeCents: number;
  /** "bezahlt" for this line; only while the paid quantity covers what is owed. */
  paid: Paid | null;
  lendings: {
    id: string;
    quantity: number;
    handedOutAt: Date;
    returned: { returned: number; repair: number; lost: number; at: Date } | null;
  }[];
};

type Paid = { amountCents: number; markedBy: string | null; markedAt: Date };

type ItemInfo = Pick<BorrowerItem, "itemId" | "itemNo" | "name" | "lendingPriceCents">;

/** The game price for a signed-up member and their guests (SPEC-game-day-payments). */
type GameFee = {
  persons: number;
  priceCents: number;
  feeCents: number;
  /** Only while the paid persons cover the current persons. */
  paid: Paid | null;
};

/** open = something unpaid or reserved gear not handed out; out = paid, gear out; done = all set. */
export type BorrowerStatus = "open" | "out" | "done";

type Borrower = {
  memberId: string;
  displayName: string;
  gameFee: GameFee | null;
  items: BorrowerItem[];
  /** Game fee plus gear. */
  feeCents: number;
  /** Set once the game fee and every item line are paid (the sum, and the latest tick). */
  paid: Paid | null;
  status: BorrowerStatus;
};

/**
 * Everyone with something to pay on the game day: every signed-up member when the game has a
 * price, and everyone with reservations or hand-outs. With game fee, items, total, "bezahlt" and
 * status; open tiles first.
 */
export async function listBorrowers(db: Db | Tx, gameId: string): Promise<Borrower[]> {
  const item = {
    itemId: inventoryItems.id,
    itemNo: inventoryItems.itemNo,
    name: inventoryItems.name,
    lendingPriceCents: inventoryItems.lendingPriceCents,
  };
  const reservations = await db
    .select({
      ...item,
      id: inventoryReservations.id,
      quantity: inventoryReservations.quantity,
      memberId: members.id,
      displayName: members.displayName,
    })
    .from(inventoryReservations)
    .innerJoin(inventoryItems, eq(inventoryReservations.itemId, inventoryItems.id))
    .innerJoin(members, eq(inventoryReservations.memberId, members.id))
    .where(eq(inventoryReservations.gameId, gameId));
  const lendings = await db
    .select({
      ...item,
      lending: inventoryLendings,
      displayName: members.displayName,
    })
    .from(inventoryLendings)
    .innerJoin(inventoryItems, eq(inventoryLendings.itemId, inventoryItems.id))
    .innerJoin(members, eq(inventoryLendings.memberId, members.id))
    .where(eq(inventoryLendings.gameId, gameId))
    .orderBy(asc(inventoryLendings.handedOutAt));
  const marker = sql<
    string | null
  >`(select m."display_name" from "members" m where m."id" = ${gameDayItemPayments.markedBy})`;
  const payments = await db
    .select({
      memberId: gameDayItemPayments.memberId,
      itemId: gameDayItemPayments.itemId,
      quantity: gameDayItemPayments.quantity,
      amountCents: gameDayItemPayments.amountCents,
      markedAt: gameDayItemPayments.markedAt,
      markedBy: marker,
    })
    .from(gameDayItemPayments)
    .where(eq(gameDayItemPayments.gameId, gameId));

  const [game] = await db
    .select({ priceCents: games.priceCents })
    .from(games)
    .where(eq(games.id, gameId));
  const price = game?.priceCents ?? 0;
  const signups = await db
    .select({
      memberId: gameSignups.memberId,
      guests: gameSignups.guests,
      displayName: members.displayName,
    })
    .from(gameSignups)
    .innerJoin(members, eq(gameSignups.memberId, members.id))
    .where(eq(gameSignups.gameId, gameId));
  const gameMarker = sql<
    string | null
  >`(select m."display_name" from "members" m where m."id" = ${gameDayGamePayments.markedBy})`;
  const gamePayments = await db
    .select({
      memberId: gameDayGamePayments.memberId,
      persons: gameDayGamePayments.persons,
      amountCents: gameDayGamePayments.amountCents,
      markedAt: gameDayGamePayments.markedAt,
      markedBy: gameMarker,
    })
    .from(gameDayGamePayments)
    .where(eq(gameDayGamePayments.gameId, gameId));

  type Draft = Omit<Borrower, "status"> & { byItem: Map<string, BorrowerItem> };
  const borrowers = new Map<string, Draft>();
  const borrower = (memberId: string, displayName: string) => {
    let b = borrowers.get(memberId);
    if (!b) {
      b = {
        memberId,
        displayName,
        gameFee: null,
        items: [],
        feeCents: 0,
        paid: null,
        byItem: new Map(),
      };
      borrowers.set(memberId, b);
    }
    return b;
  };
  if (price > 0) {
    const paidGame = new Map(gamePayments.map((p) => [p.memberId, p]));
    for (const s of signups) {
      const persons = 1 + s.guests;
      const p = paidGame.get(s.memberId);
      borrower(s.memberId, s.displayName).gameFee = {
        persons,
        priceCents: price,
        feeCents: persons * price,
        paid:
          p && p.persons >= persons
            ? { amountCents: p.amountCents, markedBy: p.markedBy, markedAt: p.markedAt }
            : null,
      };
    }
  }
  const line = (b: ReturnType<typeof borrower>, i: ItemInfo) => {
    let l = b.byItem.get(i.itemId);
    if (!l) {
      l = {
        itemId: i.itemId,
        itemNo: i.itemNo,
        name: i.name,
        lendingPriceCents: i.lendingPriceCents,
        reservationId: null,
        reserved: 0,
        owed: 0,
        feeCents: 0,
        paid: null,
        lendings: [],
      };
      b.byItem.set(i.itemId, l);
      b.items.push(l);
    }
    return l;
  };
  for (const r of reservations) {
    const l = line(borrower(r.memberId, r.displayName), r);
    l.reservationId = r.id;
    l.reserved = r.quantity;
  }
  for (const r of lendings) {
    const b = borrower(r.lending.memberId, r.displayName);
    const l = line(b, r);
    const x = r.lending;
    l.lendings.push({
      id: x.id,
      quantity: x.quantity,
      handedOutAt: x.handedOutAt,
      returned:
        x.returnedAt === null
          ? null
          : {
              returned: x.returnedQty ?? 0,
              repair: x.repairQty ?? 0,
              lost: x.lostQty ?? 0,
              at: x.returnedAt,
            },
    });
  }
  const paidLines = new Map(payments.map((p) => [`${p.memberId}/${p.itemId}`, p]));
  for (const b of borrowers.values()) {
    for (const l of b.items) {
      const lent = l.lendings.reduce((n, x) => n + x.quantity, 0);
      l.owed = Math.max(l.reserved, lent);
      l.feeCents = l.owed * l.lendingPriceCents;
      b.feeCents += l.feeCents;
      const p = paidLines.get(`${b.memberId}/${l.itemId}`);
      if (p && p.quantity >= l.owed) {
        l.paid = { amountCents: p.amountCents, markedBy: p.markedBy, markedAt: p.markedAt };
      }
    }
    b.feeCents += b.gameFee?.feeCents ?? 0;
    b.paid = allPaid(b);
  }
  const order: Record<BorrowerStatus, number> = { open: 0, out: 1, done: 2 };
  return [...borrowers.values()]
    .map((b): Borrower => ({
      memberId: b.memberId,
      displayName: b.displayName,
      gameFee: b.gameFee,
      items: b.items.sort((a, c) => a.name.localeCompare(c.name, "de")),
      feeCents: b.feeCents,
      paid: b.paid,
      status: borrowerStatus(b),
    }))
    .sort(
      (a, c) =>
        order[a.status] - order[c.status] || a.displayName.localeCompare(c.displayName, "de"),
    );
}

/** Every owed line paid: the game fee (if any) and each item line with something owed. */
function allPaid(b: Pick<Borrower, "gameFee" | "items">): Paid | null {
  const lines: { paid: Paid | null }[] = b.items.filter((l) => l.owed > 0);
  if (b.gameFee) lines.push(b.gameFee);
  if (lines.length === 0 || lines.some((l) => l.paid === null)) return null;
  const paid = lines.map((l) => l.paid!);
  const latest = paid.reduce((a, p) => (p.markedAt > a.markedAt ? p : a));
  return {
    amountCents: paid.reduce((n, p) => n + p.amountCents, 0),
    markedBy: latest.markedBy,
    markedAt: latest.markedAt,
  };
}

/** Tile colour (SPEC-game-day-payments story 3). */
export function borrowerStatus(b: Pick<Borrower, "paid" | "items">): BorrowerStatus {
  if (b.paid === null) return "open";
  const lent = (l: BorrowerItem) => l.lendings.reduce((n, x) => n + x.quantity, 0);
  if (b.items.some((l) => lent(l) < l.reserved)) return "open";
  if (b.items.some((l) => l.lendings.some((x) => x.returned === null))) return "out";
  return "done";
}

/** The game-day screen: header for everyone; PIN info and borrowers only with access. */
export async function gameDayView(
  db: Db,
  args: { gameId: string; memberId: string; privileged: boolean; now: Date },
) {
  const { gameId, memberId, privileged, now } = args;
  const header = await findGame(db, gameId, memberId, now);
  if (!header) throw gameNotFound();
  const game = await loadGame(db, gameId);
  const gameDay = await loadGameDay(db, gameId);
  const access = await hasAccess(db, { game, gameDay, memberId, privileged, now });
  const base = {
    game: header,
    isGameDay: hasStarted(game, now),
    closed: isClosed(game, gameDay, now),
    closesAt: gameDay?.closedAt ?? autoCloseAt(game, gameDay),
    pinSet: gameDay?.pinHash != null,
    unlocked: access,
  };
  if (!access) return base;
  let pinSetBy: string | null = null;
  if (gameDay?.pinSetBy) {
    const [m] = await db
      .select({ name: members.displayName })
      .from(members)
      .where(eq(members.id, gameDay.pinSetBy));
    pinSetBy = m?.name ?? null;
  }
  const signedUp = await db
    .select({ memberId: members.id, displayName: members.displayName })
    .from(gameSignups)
    .innerJoin(members, eq(gameSignups.memberId, members.id))
    .where(eq(gameSignups.gameId, gameId))
    .orderBy(asc(members.displayName));
  return {
    ...base,
    pinSetBy,
    pinSetAt: gameDay?.pinSetAt ?? null,
    borrowers: await listBorrowers(db, gameId),
    /** Everyone signed up, so hand-outs can go to members without a reservation too. */
    signedUp,
  };
}
