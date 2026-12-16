import { and, asc, desc, eq, gte, lt, ne, sql, type SQL } from "drizzle-orm";
import type { Db } from "../db/client.js";
import {
  fields,
  gameDays,
  gameSignups,
  games,
  inventoryReservations,
  members,
} from "../db/schema.js";
import { gameDayClosed } from "../gameday/errors.js";
import { isClosed } from "../gameday/closed.js";
import { gameCancelled, gameFull, gameNotFound, notSignedUp, signupClosed } from "./errors.js";

/** Members + their guests signed up for the game in the surrounding query. */
const signedUpCount = sql<number>`(select coalesce(count(*) + sum(s."guests"), 0)::int from "game_signups" s where s."game_id" = "games"."id")`;

const mySignupGuests = (memberId: string) =>
  sql<
    number | null
  >`(select s."guests" from "game_signups" s where s."game_id" = "games"."id" and s."member_id" = ${memberId})`;

/** Manual close of the game day (SPEC-game-day-payments): when, and the closer's name. */
const closedAt = sql<
  Date | string | null
>`(select d."closed_at" from "game_days" d where d."game_id" = "games"."id")`;
const closedBy = sql<
  string | null
>`(select m."display_name" from "game_days" d join "members" m on m."id" = d."closed_by" where d."game_id" = "games"."id")`;
const reopenedAt = sql<
  Date | string | null
>`(select d."reopened_at" from "game_days" d where d."game_id" = "games"."id")`;

/** Last moment members may sign up, change or cancel: the deadline, or else the game's start. */
export function effectiveDeadline(game: { signupDeadline: Date | null; startsAt: Date }): Date {
  return game.signupDeadline ?? game.startsAt;
}

type GameRow = {
  id: string;
  startsAt: Date;
  endsAt: Date | null;
  priceCents: number | null;
  maxPlayers: number | null;
  signupDeadline: Date | null;
  notes: string | null;
  cancelledAt: Date | null;
  field: { id: string; name: string; address: string; notes: string | null };
  signedUpCount: number;
  myGuests: number | null;
  closedAt: Date | string | null;
  closedBy: string | null;
  reopenedAt: Date | string | null;
};

/** API shape of a game as every member sees it (no names, see SPEC-calendar decision 4). */
function toGame(row: GameRow, now: Date) {
  const { myGuests, cancelledAt, closedAt, closedBy, reopenedAt, ...rest } = row;
  const cancelled = cancelledAt !== null;
  const done = isClosed(
    row,
    {
      closedAt: closedAt === null ? null : new Date(closedAt),
      reopenedAt: reopenedAt === null ? null : new Date(reopenedAt),
    },
    now,
  );
  return {
    ...rest,
    cancelled,
    full: row.maxPlayers !== null && row.signedUpCount >= row.maxPlayers,
    signupOpen: !cancelled && !done && now < effectiveDeadline(row),
    mySignup: myGuests === null ? null : { guests: myGuests },
    /** Only when the game day was closed with the button; automatic closes have no marker. */
    gameDayClosed: closedAt === null ? null : { by: closedBy, at: new Date(closedAt) },
    /** Closed with the button or automatically (SPEC-gameday-lock): members can't change anything. */
    gameDayDone: done,
  };
}

function selectGames(db: Db, memberId: string) {
  return db
    .select({
      id: games.id,
      startsAt: games.startsAt,
      endsAt: games.endsAt,
      priceCents: games.priceCents,
      maxPlayers: games.maxPlayers,
      signupDeadline: games.signupDeadline,
      notes: games.notes,
      cancelledAt: games.cancelledAt,
      field: { id: fields.id, name: fields.name, address: fields.address, notes: fields.notes },
      signedUpCount,
      myGuests: mySignupGuests(memberId),
      closedAt,
      closedBy,
      reopenedAt,
    })
    .from(games)
    .innerJoin(fields, eq(games.fieldId, fields.id));
}

/** Upcoming games (not started yet) soonest first, or past games newest first. */
export async function listGames(db: Db, when: "upcoming" | "past", memberId: string, now: Date) {
  const where: SQL = when === "upcoming" ? gte(games.startsAt, now) : lt(games.startsAt, now);
  const order = when === "upcoming" ? asc(games.startsAt) : desc(games.startsAt);
  const rows = await selectGames(db, memberId).where(where).orderBy(order);
  return rows.map((r) => toGame(r, now));
}

export async function findGame(db: Db, id: string, memberId: string, now: Date) {
  const [row] = await selectGames(db, memberId).where(eq(games.id, id));
  return row ? toGame(row, now) : undefined;
}

/** Names of everyone signed up, for the Vorstand only (SPEC-calendar decision 4). */
export async function listSignups(db: Db, gameId: string) {
  const rows = await db
    .select({
      memberId: gameSignups.memberId,
      displayName: members.displayName,
      guests: gameSignups.guests,
    })
    .from(gameSignups)
    .innerJoin(members, eq(gameSignups.memberId, members.id))
    .where(eq(gameSignups.gameId, gameId));
  return rows.sort((a, b) => a.displayName.localeCompare(b.displayName, "de"));
}

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

/**
 * Signs a member up or changes their guests. The game row is locked so two people can't take the
 * last spot. `privileged` (calendar.write) skips the deadline and the closed game day (SPEC-gameday-lock);
 * capacity and cancellation apply to all.
 */
export async function saveSignup(
  db: Db,
  args: {
    gameId: string;
    memberId: string;
    guests: number;
    by: string;
    privileged: boolean;
    now: Date;
  },
) {
  await db.transaction(async (tx: Tx) => {
    const game = await lockGame(tx, args.gameId, args.privileged, args.now);
    const [others] = await tx
      .select({
        n: sql<number>`coalesce(count(*) + sum(${gameSignups.guests}), 0)::int`,
      })
      .from(gameSignups)
      .where(and(eq(gameSignups.gameId, args.gameId), ne(gameSignups.memberId, args.memberId)));
    if (game.maxPlayers !== null && (others?.n ?? 0) + 1 + args.guests > game.maxPlayers) {
      throw gameFull();
    }
    await tx
      .insert(gameSignups)
      .values({
        gameId: args.gameId,
        memberId: args.memberId,
        guests: args.guests,
        createdBy: args.by,
      })
      .onConflictDoUpdate({
        target: [gameSignups.gameId, gameSignups.memberId],
        set: { guests: args.guests },
      });
  });
}

/**
 * Removes a member's sign-up and their gear reservations for that game (SPEC-reservations); same
 * deadline rule as saveSignup. A cancelled game may still be left.
 */
export async function removeSignup(
  db: Db,
  args: { gameId: string; memberId: string; privileged: boolean; now: Date },
) {
  await db.transaction(async (tx: Tx) => {
    await lockGame(tx, args.gameId, args.privileged, args.now, { allowCancelled: true });
    const deleted = await tx
      .delete(gameSignups)
      .where(and(eq(gameSignups.gameId, args.gameId), eq(gameSignups.memberId, args.memberId)))
      .returning({ gameId: gameSignups.gameId });
    if (deleted.length === 0) throw notSignedUp();
    await tx
      .delete(inventoryReservations)
      .where(
        and(
          eq(inventoryReservations.gameId, args.gameId),
          eq(inventoryReservations.memberId, args.memberId),
        ),
      );
  });
}

async function lockGame(
  tx: Tx,
  gameId: string,
  privileged: boolean,
  now: Date,
  { allowCancelled = false } = {},
) {
  const [game] = await tx.select().from(games).where(eq(games.id, gameId)).for("update");
  if (!game) throw gameNotFound();
  if (game.cancelledAt && !allowCancelled) throw gameCancelled();
  if (!privileged) {
    // SPEC-gameday-lock: a closed game day is final for members, even before the deadline.
    const [day] = await tx.select().from(gameDays).where(eq(gameDays.gameId, gameId));
    if (isClosed(game, day ?? null, now)) throw gameDayClosed();
    if (now >= effectiveDeadline(game)) throw signupClosed();
  }
  return game;
}
