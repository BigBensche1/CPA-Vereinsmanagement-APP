import { and, eq, isNull, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { timeEntries, tokenBookings } from "../db/schema.js";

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
