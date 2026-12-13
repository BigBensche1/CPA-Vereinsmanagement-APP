import { and, asc, eq, isNotNull, isNull, sql } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import {
  fields,
  financeBookings,
  financeCategories,
  gameDayGamePayments,
  gameDayItemPayments,
  gameDays,
  games,
} from "../db/schema.js";
import { type Tx, isClosed, loadGame, loadGameDay } from "../gameday/service.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { todayInVienna } from "../time/dates.js";
import { validate } from "../validation.js";
import { gameDayBooked, gameDayNotClosedYet, splitMismatch } from "./errors.js";

type SystemKey = "GAME_FEE" | "LENDING_FEE";
type Account = "BARKASSE" | "VEREINSKONTO";
type Sums = { gameFeesCents: number; lendingFeesCents: number };

const gameFees = sql<number>`coalesce((select sum(p."amount_cents") from "game_day_game_payments" p where p."game_id" = "games"."id"), 0)::int`;
const lendingFees = sql<number>`coalesce((select sum(p."amount_cents") from "game_day_item_payments" p where p."game_id" = "games"."id"), 0)::int`;

/** Sums of the active (not cancelled) game-day bookings per game, by the category's system key. */
async function bookedSums(db: Db | Tx, gameId?: string) {
  const rows = await db
    .select({
      gameId: financeBookings.gameId,
      key: financeCategories.systemKey,
      cents: sql<number>`sum(${financeBookings.amountCents})::int`,
    })
    .from(financeBookings)
    .innerJoin(financeCategories, eq(financeCategories.id, financeBookings.categoryId))
    .where(
      and(
        isNull(financeBookings.cancelledAt),
        isNotNull(financeCategories.systemKey),
        gameId ? eq(financeBookings.gameId, gameId) : isNotNull(financeBookings.gameId),
      ),
    )
    .groupBy(financeBookings.gameId, financeCategories.systemKey);
  const map = new Map<string, Sums>();
  for (const r of rows) {
    if (!r.gameId) continue;
    const sums = map.get(r.gameId) ?? { gameFeesCents: 0, lendingFeesCents: 0 };
    if (r.key === "GAME_FEE") sums.gameFeesCents += r.cents;
    if (r.key === "LENDING_FEE") sums.lendingFeesCents += r.cents;
    map.set(r.gameId, sums);
  }
  return map;
}

/** Paid minus booked per part, never below 0 (SPEC-gameday-split rules 1 and 3). */
function openAmounts(paid: Sums, booked: Sums | undefined): Sums {
  return {
    gameFeesCents: Math.max(0, paid.gameFeesCents - (booked?.gameFeesCents ?? 0)),
    lendingFeesCents: Math.max(0, paid.lendingFeesCents - (booked?.lendingFeesCents ?? 0)),
  };
}

/**
 * Closed game days with paid fees (the "bezahlt" ticks) that are not fully booked yet, oldest
 * first (SPEC-finances story 6). Only games with any payment can have a suggestion.
 */
export async function listSuggestions(db: Db, now: Date) {
  const rows = await db
    .select({
      game: games,
      gameDay: gameDays,
      fieldName: fields.name,
      gameFeesCents: gameFees,
      lendingFeesCents: lendingFees,
    })
    .from(games)
    .innerJoin(fields, eq(fields.id, games.fieldId))
    .leftJoin(gameDays, eq(gameDays.gameId, games.id))
    .where(
      sql`exists (select 1 from "game_day_game_payments" p where p."game_id" = "games"."id")
        or exists (select 1 from "game_day_item_payments" p where p."game_id" = "games"."id")`,
    )
    .orderBy(asc(games.startsAt));
  const booked = await bookedSums(db);
  return rows
    .filter((r) => isClosed(r.game, r.gameDay, now))
    .map((r) => ({
      gameId: r.game.id,
      startsAt: r.game.startsAt.toISOString(),
      fieldName: r.fieldName,
      ...openAmounts(r, booked.get(r.game.id)),
    }))
    .filter((s) => s.gameFeesCents > 0 || s.lendingFeesCents > 0);
}

/** Sums of the "bezahlt" ticks of one game. */
async function paidSums(db: Db | Tx, gameId: string): Promise<Sums> {
  const [game] = await db
    .select({ s: sql<number>`coalesce(sum(${gameDayGamePayments.amountCents}), 0)::int` })
    .from(gameDayGamePayments)
    .where(eq(gameDayGamePayments.gameId, gameId));
  const [items] = await db
    .select({ s: sql<number>`coalesce(sum(${gameDayItemPayments.amountCents}), 0)::int` })
    .from(gameDayItemPayments)
    .where(eq(gameDayItemPayments.gameId, gameId));
  return { gameFeesCents: game?.s ?? 0, lendingFeesCents: items?.s ?? 0 };
}

/** Who paid what on one game day (SPEC-gameday-split story 6), sorted by name. */
export async function listPayers(db: Db, gameId: string) {
  await loadGame(db, gameId);
  const rows = await db.execute<{
    memberId: string;
    name: string;
    gameFeeCents: number;
    lendingFeeCents: number;
  }>(sql`
    select m."id" as "memberId", m."display_name" as "name",
      coalesce(sum(p."game"), 0)::int as "gameFeeCents",
      coalesce(sum(p."items"), 0)::int as "lendingFeeCents"
    from (
      select "member_id", "amount_cents" as "game", 0 as "items"
        from "game_day_game_payments" where "game_id" = ${gameId}
      union all
      select "member_id", 0, "amount_cents"
        from "game_day_item_payments" where "game_id" = ${gameId}
    ) p
    join "members" m on m."id" = p."member_id"
    group by m."id", m."display_name"
    order by m."display_name"`);
  return rows.rows;
}

const dayLabel = (d: Date) =>
  d.toLocaleDateString("de-AT", {
    timeZone: "Europe/Vienna",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  });

const PartSplit = z.object({
  barkasseCents: z.int().min(0).max(99999999),
  vereinskontoCents: z.int().min(0).max(99999999),
});
export const SplitSchema = z.object({ gameFees: PartSplit, lendingFees: PartSplit });
export type Split = z.infer<typeof SplitSchema>;

/**
 * Books the open game-day sums as Einnahmen, dated on the game day, split per part between
 * Barkasse and Vereinskonto (SPEC-gameday-split). Each part must be booked completely. An
 * advisory lock on the game serialises two taps, so the second one finds nothing open.
 */
export async function bookSuggestion(db: Db, gameId: string, split: Split, by: string, now: Date) {
  await db.transaction(async (tx: Tx) => {
    await tx.execute(sql`select pg_advisory_xact_lock(hashtext(${`gameday-booking:${gameId}`}))`);
    const game = await loadGame(tx, gameId);
    if (!isClosed(game, await loadGameDay(tx, gameId), now)) throw gameDayNotClosedYet();
    const open = openAmounts(
      await paidSums(tx, gameId),
      (await bookedSums(tx, gameId)).get(gameId),
    );
    if (open.gameFeesCents === 0 && open.lendingFeesCents === 0) throw gameDayBooked();
    const parts: [SystemKey, number, z.infer<typeof PartSplit>][] = [
      ["GAME_FEE", open.gameFeesCents, split.gameFees],
      ["LENDING_FEE", open.lendingFeesCents, split.lendingFees],
    ];
    for (const [, openCents, part] of parts) {
      if (part.barkasseCents + part.vereinskontoCents !== openCents) throw splitMismatch();
    }
    const categories = await tx
      .select({ id: financeCategories.id, key: financeCategories.systemKey })
      .from(financeCategories)
      .where(isNotNull(financeCategories.systemKey));
    const categoryOf = (key: SystemKey) => categories.find((c) => c.key === key)!.id;
    const lines = parts.flatMap(([key, , part]) =>
      (
        [
          ["BARKASSE", part.barkasseCents],
          ["VEREINSKONTO", part.vereinskontoCents],
        ] as [Account, number][]
      )
        .filter(([, cents]) => cents > 0)
        .map(([account, amountCents]) => ({
          kind: "INCOME" as const,
          account,
          amountCents,
          bookedOn: todayInVienna(game.startsAt),
          categoryId: categoryOf(key),
          note: `Spieltag ${dayLabel(game.startsAt)}`,
          gameId,
          createdBy: by,
        })),
    );
    await tx.insert(financeBookings).values(lines);
  });
}

/** /finances/gameday-suggestions (SPEC-finances story 6, SPEC-gameday-split). */
export const gameDaySuggestionRoutes = securedRouter()
  .get("/", requirePermission("finance.read"), async (c) =>
    c.json(await listSuggestions(c.var.db, c.var.config.now())),
  )
  .get(
    "/:gameId/payers",
    requirePermission("finance.read"),
    validate("param", z.object({ gameId: z.uuid() })),
    async (c) => c.json(await listPayers(c.var.db, c.req.valid("param").gameId)),
  )
  .post(
    "/:gameId",
    requirePermission("finance.write"),
    validate("param", z.object({ gameId: z.uuid() })),
    validate("json", SplitSchema),
    async (c) => {
      const { gameId } = c.req.valid("param");
      await bookSuggestion(
        c.var.db,
        gameId,
        c.req.valid("json"),
        c.var.member.id,
        c.var.config.now(),
      );
      return c.body(null, 204);
    },
  );
