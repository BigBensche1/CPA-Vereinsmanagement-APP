import { asc, desc, eq, gte, lt, sql, type SQL } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { fields, games } from "../db/schema.js";

/** Members + their guests signed up for the game in the surrounding query. */
const signedUpCount = sql<number>`(select coalesce(count(*) + sum(s."guests"), 0)::int from "game_signups" s where s."game_id" = "games"."id")`;

const mySignupGuests = (memberId: string) =>
  sql<
    number | null
  >`(select s."guests" from "game_signups" s where s."game_id" = "games"."id" and s."member_id" = ${memberId})`;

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
};

/** API shape of a game as every member sees it (no names, see SPEC-calendar decision 4). */
function toGame(row: GameRow, now: Date) {
  const { myGuests, cancelledAt, ...rest } = row;
  const cancelled = cancelledAt !== null;
  return {
    ...rest,
    cancelled,
    full: row.maxPlayers !== null && row.signedUpCount >= row.maxPlayers,
    signupOpen: !cancelled && now < effectiveDeadline(row),
    mySignup: myGuests === null ? null : { guests: myGuests },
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
