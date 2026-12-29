import { notGuest } from "../members/queries.js";
import { aliasedTable, and, desc, eq, isNull, type SQL, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { members, timeEntries, tokenBookings, tokenSettings } from "../db/schema.js";
import { ApiError } from "../errors.js";

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

/** 10 points = 1 token, on the member's all-time total (SPEC-token-points). Points in thousandths. */
export const MILLI_PER_TOKEN = 10_000;

export const earnedTokens = (pointsMilli: number) => Math.floor(pointsMilli / MILLI_PER_TOKEN);

/** Points still needed for the next token, rounded up to one decimal (10 at an exact multiple). */
export const pointsToNextToken = (pointsMilli: number) =>
  Math.ceil((MILLI_PER_TOKEN - (pointsMilli % MILLI_PER_TOKEN)) / 100) / 10;

export const DEFAULT_RECRUIT_POINTS_MILLI = 5000;

/**
 * Milli-points of one time entry ("te") from its activity ("ta"): FLAT gives the points if the
 * entry reaches the minimum duration, PER_HOUR pro rata (rounded down), NONE nothing.
 */
const entryPoints = sql.raw(`case ta."points_mode"
  when 'FLAT' then case when ta."min_minutes" is null or te."minutes" >= ta."min_minutes" then ta."points_milli" else 0 end
  when 'PER_HOUR' then (ta."points_milli" * te."minutes") / 60
  else 0 end`);

const recruitPoints = sql.raw(
  `coalesce((select ts."recruit_points_milli" from "token_settings" ts), ${DEFAULT_RECRUIT_POINTS_MILLI})`,
);

/** Total milli-points of the member whose id is `memberId` (an SQL expression). */
const pointsOf = (memberId: SQL) => sql<number>`(
  coalesce((select sum(${entryPoints}) from "time_entries" te
    join "time_activities" ta on ta."id" = te."activity_id"
    where te."member_id" = ${memberId}), 0)
  + ${recruitPoints} * (select count(*) from "members" r
    where r."recruited_by" = ${memberId}
    and not exists (select 1 from "member_roles" mr where mr."member_id" = r."id" and mr."role" = 'GAST'))
)::int`;

export async function recruitPointsMilli(db: Db | Tx) {
  const [row] = await db.select().from(tokenSettings);
  return row?.recruitPointsMilli ?? DEFAULT_RECRUIT_POINTS_MILLI;
}

export async function setRecruitPointsMilli(db: Db, value: number) {
  await db
    .insert(tokenSettings)
    .values({ id: true, recruitPointsMilli: value })
    .onConflictDoUpdate({ target: tokenSettings.id, set: { recruitPointsMilli: value } });
}

export interface TokenTotals {
  totalMinutes: number;
  pointsMilli: number;
  earned: number;
  /** Sum of active spends, as a positive number. */
  spent: number;
  /** Sum of active bonus and correction bookings (signed). */
  adjustments: number;
  balance: number;
}

export function totalsFrom(
  totalMinutes: number,
  pointsMilli: number,
  spent: number,
  adjustments: number,
): TokenTotals {
  const earned = earnedTokens(pointsMilli);
  return {
    totalMinutes,
    pointsMilli,
    earned,
    spent,
    adjustments,
    balance: earned - spent + adjustments,
  };
}

/** Token totals of one member, computed from points (hours, recruits) and the active bookings. */
export async function tokenTotals(db: Db | Tx, memberId: string): Promise<TokenTotals> {
  const [earned] = await db
    .select({
      minutes: sql<number>`coalesce(sum(${timeEntries.minutes}), 0)::int`,
      points: pointsOf(sql`${memberId}::uuid`),
    })
    .from(timeEntries)
    .where(eq(timeEntries.memberId, memberId));
  const [bookings] = await db
    .select({
      spent: sql<number>`coalesce(-sum(${tokenBookings.amount}) filter (where ${tokenBookings.kind} = 'spend'), 0)::int`,
      adjustments: sql<number>`coalesce(sum(${tokenBookings.amount}) filter (where ${tokenBookings.kind} <> 'spend'), 0)::int`,
    })
    .from(tokenBookings)
    .where(and(eq(tokenBookings.memberId, memberId), isNull(tokenBookings.cancelledAt)));
  return totalsFrom(
    earned?.minutes ?? 0,
    earned?.points ?? 0,
    bookings?.spent ?? 0,
    bookings?.adjustments ?? 0,
  );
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
  // Points themselves stay hidden; members only see what's missing for the next token.
  const { pointsMilli, ...rest } = totals;
  return {
    ...rest,
    pointsToNextToken: pointsToNextToken(pointsMilli),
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
      pointsMilli: pointsOf(sql`"members"."id"`),
      spent: sql<number>`coalesce((select -sum(tb."amount") from "token_bookings" tb where tb."member_id" = "members"."id" and tb."cancelled_at" is null and tb."kind" = 'spend'), 0)::int`,
      adjustments: sql<number>`coalesce((select sum(tb."amount") from "token_bookings" tb where tb."member_id" = "members"."id" and tb."cancelled_at" is null and tb."kind" <> 'spend'), 0)::int`,
    })
    .from(members)
    .where(notGuest);
  const list = rows
    .map(({ pointsMilli, spent, adjustments, ...member }) => {
      const { earned, balance } = totalsFrom(0, pointsMilli, spent, adjustments);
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
