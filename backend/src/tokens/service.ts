import { aliasedTable, and, desc, eq, isNull, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { members, timeEntries, tokenBookings } from "../db/schema.js";

/** 1 token per 3 logged hours, on the member's all-time total (SPEC-cpa-tokens, decision 4). */
export const MINUTES_PER_TOKEN = 180;

export const earnedTokens = (totalMinutes: number) => Math.floor(totalMinutes / MINUTES_PER_TOKEN);

/** Minutes still needed for the next token (180 when the total is an exact multiple). */
export const minutesToNextToken = (totalMinutes: number) =>
  MINUTES_PER_TOKEN - (totalMinutes % MINUTES_PER_TOKEN);

export interface TokenTotals {
  totalMinutes: number;
  earned: number;
  /** Sum of active spends, as a positive number. */
  spent: number;
  /** Sum of active bonus and correction bookings (signed). */
  adjustments: number;
  balance: number;
}

export function totalsFrom(totalMinutes: number, spent: number, adjustments: number): TokenTotals {
  const earned = earnedTokens(totalMinutes);
  return { totalMinutes, earned, spent, adjustments, balance: earned - spent + adjustments };
}

/** Token totals of one member, computed from the hours and the active bookings. */
export async function tokenTotals(db: Db, memberId: string): Promise<TokenTotals> {
  const [minutes] = await db
    .select({ total: sql<number>`coalesce(sum(${timeEntries.minutes}), 0)::int` })
    .from(timeEntries)
    .where(eq(timeEntries.memberId, memberId));
  const [bookings] = await db
    .select({
      spent: sql<number>`coalesce(-sum(${tokenBookings.amount}) filter (where ${tokenBookings.kind} = 'spend'), 0)::int`,
      adjustments: sql<number>`coalesce(sum(${tokenBookings.amount}) filter (where ${tokenBookings.kind} <> 'spend'), 0)::int`,
    })
    .from(tokenBookings)
    .where(and(eq(tokenBookings.memberId, memberId), isNull(tokenBookings.cancelledAt)));
  return totalsFrom(minutes?.total ?? 0, bookings?.spent ?? 0, bookings?.adjustments ?? 0);
}

const booker = aliasedTable(members, "booker");
const canceller = aliasedTable(members, "canceller");

/** All bookings of a member, newest first, incl. cancelled ones, with names for display. */
export async function listBookings(db: Db, memberId: string) {
  const rows = await db
    .select({
      id: tokenBookings.id,
      kind: tokenBookings.kind,
      amount: tokenBookings.amount,
      reason: tokenBookings.reason,
      createdAt: tokenBookings.createdAt,
      createdByName: booker.displayName,
      cancelledAt: tokenBookings.cancelledAt,
      cancelledByName: canceller.displayName,
    })
    .from(tokenBookings)
    .leftJoin(booker, eq(booker.id, tokenBookings.createdBy))
    .leftJoin(canceller, eq(canceller.id, tokenBookings.cancelledBy))
    .where(eq(tokenBookings.memberId, memberId))
    .orderBy(desc(tokenBookings.createdAt), desc(tokenBookings.id));
  return rows.map((r) => ({
    ...r,
    createdAt: r.createdAt.toISOString(),
    cancelledAt: r.cancelledAt?.toISOString() ?? null,
  }));
}

/** Logged minutes per month ("YYYY-MM"), newest first; months without hours are left out. */
export async function minutesPerMonth(db: Db, memberId: string) {
  const month = sql<string>`to_char(${timeEntries.workDate}, 'YYYY-MM')`;
  return db
    .select({ month, minutes: sql<number>`sum(${timeEntries.minutes})::int` })
    .from(timeEntries)
    .where(eq(timeEntries.memberId, memberId))
    .groupBy(month)
    .orderBy(desc(month));
}

/** Everything the token screen shows for one member (GET /tokens, GET /tokens/members/:id). */
export async function tokenOverview(db: Db, memberId: string) {
  const [totals, months, bookings] = await Promise.all([
    tokenTotals(db, memberId),
    minutesPerMonth(db, memberId),
    listBookings(db, memberId),
  ]);
  return {
    ...totals,
    minutesToNextToken: minutesToNextToken(totals.totalMinutes),
    months,
    bookings,
  };
}
