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
import { isClosed, loadGame, loadGameDay } from "../gameday/service.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { todayInVienna } from "../time/dates.js";
import { validate } from "../validation.js";
import { gameDayBooked, gameDayNotClosedYet, isUniqueViolation } from "./errors.js";

type SystemKey = "GAME_FEE" | "LENDING_FEE";

const gameFees = sql<number>`coalesce((select sum(p."amount_cents") from "game_day_game_payments" p where p."game_id" = "games"."id"), 0)::int`;
const lendingFees = sql<number>`coalesce((select sum(p."amount_cents") from "game_day_item_payments" p where p."game_id" = "games"."id"), 0)::int`;

/** Active game-day bookings per game, by the category's system key. */
async function bookedKeys(db: Db, gameId?: string) {
  const rows = await db
    .select({ gameId: financeBookings.gameId, key: financeCategories.systemKey })
    .from(financeBookings)
    .innerJoin(financeCategories, eq(financeCategories.id, financeBookings.categoryId))
    .where(
      and(
        isNull(financeBookings.cancelledAt),
        gameId ? eq(financeBookings.gameId, gameId) : isNotNull(financeBookings.gameId),
      ),
    );
  const map = new Map<string, Set<string>>();
  for (const r of rows) {
    if (!r.gameId || !r.key) continue;
    map.set(r.gameId, (map.get(r.gameId) ?? new Set()).add(r.key));
  }
  return map;
}

/** The sums still to book: a sum that is 0 or already booked (and not cancelled) is left out. */
function openAmounts(
  sums: { gameFeesCents: number; lendingFeesCents: number },
  booked: Set<string> | undefined,
) {
  return {
    gameFeesCents: booked?.has("GAME_FEE") ? 0 : sums.gameFeesCents,
    lendingFeesCents: booked?.has("LENDING_FEE") ? 0 : sums.lendingFeesCents,
  };
}

/**
 * Closed game days whose paid fees (the "bezahlt" ticks) are not booked yet, oldest first
 * (SPEC-finances story 6). Only games with any payment can have a suggestion.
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
  const booked = await bookedKeys(db);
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
async function paidSums(db: Db, gameId: string) {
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

const dayLabel = (d: Date) =>
  d.toLocaleDateString("de-AT", {
    timeZone: "Europe/Vienna",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  });

/**
 * Books the open game-day sums as Einnahmen to the Barkasse, dated on the game day. The partial
 * unique index on (game_id, category_id) refuses a second booking even when two taps race.
 */
export async function bookSuggestion(db: Db, gameId: string, by: string, now: Date) {
  const game = await loadGame(db, gameId);
  if (!isClosed(game, await loadGameDay(db, gameId), now)) throw gameDayNotClosedYet();
  const open = openAmounts(await paidSums(db, gameId), (await bookedKeys(db, gameId)).get(gameId));
  const lines: [SystemKey, number][] = (
    [
      ["GAME_FEE", open.gameFeesCents],
      ["LENDING_FEE", open.lendingFeesCents],
    ] as [SystemKey, number][]
  ).filter(([, amount]) => amount > 0);
  if (lines.length === 0) throw gameDayBooked();
  const categories = await db
    .select({ id: financeCategories.id, key: financeCategories.systemKey })
    .from(financeCategories)
    .where(isNotNull(financeCategories.systemKey));
  const categoryOf = (key: SystemKey) => categories.find((c) => c.key === key)!.id;
  try {
    await db.insert(financeBookings).values(
      lines.map(([key, amountCents]) => ({
        kind: "INCOME" as const,
        account: "BARKASSE" as const,
        amountCents,
        bookedOn: todayInVienna(game.startsAt),
        categoryId: categoryOf(key),
        note: `Spieltag ${dayLabel(game.startsAt)}`,
        gameId,
        createdBy: by,
      })),
    );
  } catch (err) {
    if (isUniqueViolation(err)) throw gameDayBooked();
    throw err;
  }
}

/** /finances/gameday-suggestions (SPEC-finances story 6). */
export const gameDaySuggestionRoutes = securedRouter()
  .get("/", requirePermission("finance.read"), async (c) =>
    c.json(await listSuggestions(c.var.db, c.var.config.now())),
  )
  .post(
    "/:gameId",
    requirePermission("finance.write"),
    validate("param", z.object({ gameId: z.uuid() })),
    async (c) => {
      const { gameId } = c.req.valid("param");
      await bookSuggestion(c.var.db, gameId, c.var.member.id, c.var.config.now());
      return c.body(null, 204);
    },
  );
