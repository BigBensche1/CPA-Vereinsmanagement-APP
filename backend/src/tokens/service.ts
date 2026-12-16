import { notGuest } from "../members/queries.js";
import { aliasedTable, and, desc, eq, isNull, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { members, timeEntries, tokenBookings } from "../db/schema.js";
import { ApiError } from "../errors.js";

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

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
export async function tokenTotals(db: Db | Tx, memberId: string): Promise<TokenTotals> {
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

/**
 * Token totals of every member (Vorstand/Kassenwart overview), highest balance first. Without
 * hours: the Kassenwart may see tokens but not other members' hours (SPEC-cpa-tokens).
 */
export async function allBalances(db: Db) {
  const rows = await db
    .select({
      memberId: members.id,
      displayName: members.displayName,
      status: members.status,
      totalMinutes: sql<number>`coalesce((select sum(te."minutes") from "time_entries" te where te."member_id" = "members"."id"), 0)::int`,
      spent: sql<number>`coalesce((select -sum(tb."amount") from "token_bookings" tb where tb."member_id" = "members"."id" and tb."cancelled_at" is null and tb."kind" = 'spend'), 0)::int`,
      adjustments: sql<number>`coalesce((select sum(tb."amount") from "token_bookings" tb where tb."member_id" = "members"."id" and tb."cancelled_at" is null and tb."kind" <> 'spend'), 0)::int`,
    })
    .from(members)
    .where(notGuest);
  const list = rows
    .map(({ totalMinutes, spent, adjustments, ...member }) => {
      const { earned, balance } = totalsFrom(totalMinutes, spent, adjustments);
      return { ...member, earned, spent, adjustments, balance };
    })
    .sort((a, b) => b.balance - a.balance || a.displayName.localeCompare(b.displayName, "de"));
  const sum = (key: "earned" | "spent" | "balance") => list.reduce((s, m) => s + m[key], 0);
  return {
    totals: { earned: sum("earned"), spent: sum("spent"), balance: sum("balance") },
    members: list,
  };
}

export type BookingKind = "spend" | "bonus" | "correction";

export interface BookingInput {
  kind: BookingKind;
  /** Positive for spend and bonus (the sign follows the kind); signed for corrections. */
  amount: number;
  reason: string;
}

const memberNotFound = () => new ApiError(404, "NOT_FOUND", "Mitglied nicht gefunden.");

/**
 * Books tokens for a member. Spends and negative corrections can't exceed the balance; the member
 * row is locked so two bookings at once can't both pass the check.
 */
export async function createBooking(
  db: Db,
  memberId: string,
  input: BookingInput,
  bookedBy: string,
) {
  const amount = input.kind === "spend" ? -input.amount : input.amount;
  return db.transaction(async (tx) => {
    const [member] = await tx
      .select({ id: members.id })
      .from(members)
      .where(eq(members.id, memberId))
      .for("update");
    if (!member) throw memberNotFound();
    if (amount < 0) {
      const { balance } = await tokenTotals(tx, memberId);
      if (balance + amount < 0) {
        throw new ApiError(
          409,
          "INSUFFICIENT_TOKENS",
          `Nicht genug Tokens: Kontostand ${balance}, gebucht werden sollen ${-amount}.`,
        );
      }
    }
    const [row] = await tx
      .insert(tokenBookings)
      .values({ memberId, kind: input.kind, amount, reason: input.reason, createdBy: bookedBy })
      .returning({ id: tokenBookings.id });
    return { id: row!.id };
  });
}

export async function findBooking(db: Db, id: string) {
  const [row] = await db.select().from(tokenBookings).where(eq(tokenBookings.id, id));
  return row;
}

/** Marks a booking as cancelled; it stays in the history but no longer counts. */
export async function cancelBooking(db: Db, id: string, cancelledBy: string, now: Date) {
  const [row] = await db
    .update(tokenBookings)
    .set({ cancelledAt: now, cancelledBy })
    .where(and(eq(tokenBookings.id, id), isNull(tokenBookings.cancelledAt)))
    .returning({ id: tokenBookings.id });
  if (!row) {
    throw new ApiError(409, "BOOKING_CANCELLED", "Die Buchung ist bereits storniert.");
  }
}

export { memberNotFound };
