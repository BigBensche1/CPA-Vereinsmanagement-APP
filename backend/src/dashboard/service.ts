import { and, asc, desc, eq, gte, isNull, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import {
  fields,
  financeBookings,
  financeCategories,
  gameDays,
  games,
  inventoryItems,
  inventoryLendings,
  members,
} from "../db/schema.js";
import { listSuggestions } from "../finances/gameday.js";
import { summary } from "../finances/service.js";
import { isClosed, listBorrowers } from "../gameday/service.js";
import { isGuest, notGuest } from "../members/queries.js";
import { todayInVienna, yearRange } from "../time/dates.js";
import { overview } from "../time/overview.js";
import { allBalances } from "../tokens/service.js";

/** Closed game days older than this are left out of "unpaid" (keeps the dashboard fast). */
export const UNPAID_LOOKBACK_DAYS = 120;

type Range = { from: string; to: string };

const cents = (expr: ReturnType<typeof sql>) =>
  sql<number>`coalesce(${expr}, 0)::bigint`.mapWith(Number);

/** Balances, this month, income/expense per month of the year and the top 3 expense categories. */
export async function financesSection(db: Db, year: Range, now: Date) {
  const today = todayInVienna(now);
  const month = today.slice(0, 7);
  const { balances, incomeCents, expenseCents } = await summary(db, { month });
  const b = financeBookings;
  const inYear = and(isNull(b.cancelledAt), sql`${b.bookedOn} between ${year.from} and ${year.to}`);
  const m = sql<number>`extract(month from ${b.bookedOn})::int`;
  const perMonth = await db
    .select({
      month: m,
      incomeCents: cents(sql`sum(${b.amountCents}) filter (where ${b.kind} = 'INCOME')`),
      expenseCents: cents(sql`sum(${b.amountCents}) filter (where ${b.kind} = 'EXPENSE')`),
    })
    .from(b)
    .where(inYear)
    .groupBy(m);
  const months = Array.from({ length: 12 }, (_, i) => {
    const row = perMonth.find((r) => r.month === i + 1);
    return {
      month: `${year.from.slice(0, 4)}-${String(i + 1).padStart(2, "0")}`,
      incomeCents: row?.incomeCents ?? 0,
      expenseCents: row?.expenseCents ?? 0,
    };
  });
  const total = cents(sql`sum(${b.amountCents})`);
  const topExpenses = await db
    .select({ categoryId: financeCategories.id, name: financeCategories.name, cents: total })
    .from(b)
    .innerJoin(financeCategories, eq(financeCategories.id, b.categoryId))
    .where(and(inYear, eq(b.kind, "EXPENSE")))
    .groupBy(financeCategories.id)
    .orderBy(desc(total), asc(financeCategories.name))
    .limit(3);
  return {
    balances: {
      vereinskontoCents: balances.VEREINSKONTO,
      barkasseCents: balances.BARKASSE,
      totalCents: balances.VEREINSKONTO + balances.BARKASSE,
    },
    currentMonth: { month, incomeCents, expenseCents },
    months,
    topExpenses,
  };
}

/** What needs someone, as of today (SPEC-vorstand-dashboard story 1.2). */
export async function openSection(db: Db, now: Date) {
  const unbooked = (await listSuggestions(db, now)).map((s) => ({
    gameId: s.gameId,
    startsAt: s.startsAt,
    fieldName: s.fieldName,
    openCents: s.gameFeesCents + s.lendingFeesCents,
  }));

  const recent = await db
    .select({ game: games, gameDay: gameDays, fieldName: fields.name })
    .from(games)
    .innerJoin(fields, eq(fields.id, games.fieldId))
    .leftJoin(gameDays, eq(gameDays.gameId, games.id))
    .where(
      and(
        isNull(games.cancelledAt),
        gte(games.startsAt, new Date(now.getTime() - UNPAID_LOOKBACK_DAYS * 86_400_000)),
      ),
    )
    .orderBy(asc(games.startsAt));
  const closed = recent.filter((r) => isClosed(r.game, r.gameDay, now));

  const gearOut = [];
  const unpaid = [];
  for (const r of closed) {
    const [out] = await db
      .select({ qty: sql<number>`coalesce(sum(${inventoryLendings.quantity}), 0)::int` })
      .from(inventoryLendings)
      .where(and(eq(inventoryLendings.gameId, r.game.id), isNull(inventoryLendings.returnedAt)));
    const base = {
      gameId: r.game.id,
      startsAt: r.game.startsAt.toISOString(),
      fieldName: r.fieldName,
    };
    if ((out?.qty ?? 0) > 0) gearOut.push({ ...base, quantity: out!.qty });
    const borrowers = await listBorrowers(db, r.game.id);
    const owed = borrowers.reduce((sum, bw) => {
      const game = bw.gameFee && !bw.gameFee.paid ? bw.gameFee.feeCents : 0;
      return sum + game + bw.items.reduce((s, l) => s + (l.paid ? 0 : l.feeCents), 0);
    }, 0);
    if (owed > 0) unpaid.push({ ...base, openCents: owed });
  }

  const [repair] = await db
    .select({
      items: sql<number>`count(*) filter (where ${inventoryItems.qtyInternal} > 0)::int`,
      quantity: sql<number>`coalesce(sum(${inventoryItems.qtyInternal}), 0)::int`,
    })
    .from(inventoryItems)
    .where(isNull(inventoryItems.archivedAt));

  return {
    unbookedGameDays: unbooked,
    gearOut,
    inRepair: { items: repair?.items ?? 0, quantity: repair?.quantity ?? 0 },
    unpaidGameDays: unpaid,
  };
}

/** The next game that isn't cancelled, with sign-ups (members + guests) and reserved units. */
export async function nextGameSection(db: Db, now: Date) {
  const [row] = await db
    .select({
      id: games.id,
      startsAt: games.startsAt,
      maxPlayers: games.maxPlayers,
      fieldName: fields.name,
      persons: sql<number>`coalesce((select sum(1 + s."guests") from "game_signups" s where s."game_id" = "games"."id"), 0)::int`,
      reserved: sql<number>`coalesce((select sum(r."quantity") from "inventory_reservations" r where r."game_id" = "games"."id"), 0)::int`,
    })
    .from(games)
    .innerJoin(fields, eq(fields.id, games.fieldId))
    .where(and(isNull(games.cancelledAt), gte(games.startsAt, now)))
    .orderBy(asc(games.startsAt))
    .limit(1);
  if (!row) return null;
  return { ...row, startsAt: row.startsAt.toISOString() };
}

/** Hours this month and in the year, the top 5 by hours, and the club's token totals. */
export async function timeSection(db: Db, year: Range, now: Date) {
  const hours = await overview(db, year, now);
  const tokens = await allBalances(db);
  return {
    monthMinutes: hours.members.reduce((s, m) => s + m.monthMinutes, 0),
    yearMinutes: hours.totalMinutes,
    top: hours.members
      .filter((m) => m.yearMinutes > 0)
      .slice(0, 5)
      .map((m) => ({ memberId: m.memberId, displayName: m.displayName, minutes: m.yearMinutes })),
    tokens: tokens.totals,
  };
}

/** Member counts: guests separately; "new" = non-guests created in the year. */
export async function membersSection(db: Db, year: Range) {
  const [row] = await db
    .select({
      active: sql<number>`count(*) filter (where ${members.status} = 'active' and ${notGuest})::int`,
      invited: sql<number>`count(*) filter (where ${members.status} = 'invited' and ${notGuest})::int`,
      deactivated: sql<number>`count(*) filter (where ${members.status} = 'deactivated' and ${notGuest})::int`,
      guests: sql<number>`count(*) filter (where ${members.status} <> 'deactivated' and ${isGuest})::int`,
      newThisYear: sql<number>`count(*) filter (where ${notGuest} and (${members.createdAt} at time zone 'Europe/Vienna')::date between ${year.from} and ${year.to})::int`,
    })
    .from(members);
  return row!;
}

/**
 * Runs one section; a failure is logged, comes back as null and is named in [failed], so the
 * others still show and the app can tell "failed" from "nothing" (no next game).
 */
async function section<T>(
  failed: string[],
  name: string,
  run: () => Promise<T>,
): Promise<T | null> {
  try {
    return await run();
  } catch (err) {
    console.error(`dashboard section ${name} failed`, err);
    failed.push(name);
    return null;
  }
}

/** Everything the dashboard shows (SPEC-vorstand-dashboard), one call. */
export async function dashboard(db: Db, yearNumber: number, now: Date) {
  const year = yearRange(yearNumber);
  const failed: string[] = [];
  const [finances, open, nextGame, time, memberCounts] = await Promise.all([
    section(failed, "finances", () => financesSection(db, year, now)),
    section(failed, "open", () => openSection(db, now)),
    section(failed, "nextGame", () => nextGameSection(db, now)),
    section(failed, "time", () => timeSection(db, year, now)),
    section(failed, "members", () => membersSection(db, year)),
  ]);
  return { year: yearNumber, finances, open, nextGame, time, members: memberCounts, failed };
}
