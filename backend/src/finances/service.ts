import { aliasedTable, and, desc, eq, isNull, or, sql, type SQL } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { financeBookings, financeCategories, members } from "../db/schema.js";
import { monthRange } from "../time/dates.js";

export type Account = "VEREINSKONTO" | "BARKASSE";
export type BookingKind = "INCOME" | "EXPENSE" | "TRANSFER" | "OPENING";
export const ACCOUNTS: Account[] = ["VEREINSKONTO", "BARKASSE"];

export interface BookingFilter {
  account?: Account;
  kind?: BookingKind;
  categoryId?: string;
  /** "YYYY-MM" */
  month?: string;
}

/** WHERE clause for a list filter; the account filter matches both sides of a transfer. */
function filterWhere(f: BookingFilter): SQL | undefined {
  const parts: (SQL | undefined)[] = [
    f.account
      ? or(eq(financeBookings.account, f.account), eq(financeBookings.toAccount, f.account))
      : undefined,
    f.kind ? eq(financeBookings.kind, f.kind) : undefined,
    f.categoryId ? eq(financeBookings.categoryId, f.categoryId) : undefined,
  ];
  if (f.month) {
    const { from, to } = monthRange(`${f.month}-01`);
    parts.push(sql`${financeBookings.bookedOn} between ${from} and ${to}`);
  }
  return and(...parts);
}

const booker = aliasedTable(members, "booker");
const canceller = aliasedTable(members, "canceller");

/** Bookings for the filter, newest first, incl. cancelled ones, with names for display. */
export async function listBookings(db: Db, filter: BookingFilter, id?: string) {
  const rows = await db
    .select({
      id: financeBookings.id,
      kind: financeBookings.kind,
      account: financeBookings.account,
      toAccount: financeBookings.toAccount,
      amountCents: financeBookings.amountCents,
      bookedOn: financeBookings.bookedOn,
      categoryId: financeBookings.categoryId,
      categoryName: financeCategories.name,
      note: financeBookings.note,
      gameId: financeBookings.gameId,
      createdAt: financeBookings.createdAt,
      createdByName: booker.displayName,
      cancelledAt: financeBookings.cancelledAt,
      cancelledByName: canceller.displayName,
    })
    .from(financeBookings)
    .leftJoin(financeCategories, eq(financeCategories.id, financeBookings.categoryId))
    .leftJoin(booker, eq(booker.id, financeBookings.createdBy))
    .leftJoin(canceller, eq(canceller.id, financeBookings.cancelledBy))
    .where(id ? eq(financeBookings.id, id) : filterWhere(filter))
    .orderBy(
      desc(financeBookings.bookedOn),
      desc(financeBookings.createdAt),
      desc(financeBookings.id),
    );
  return rows.map((r) => ({
    ...r,
    createdAt: r.createdAt.toISOString(),
    cancelledAt: r.cancelledAt?.toISOString() ?? null,
  }));
}

export async function getBooking(db: Db, id: string) {
  const [row] = await listBookings(db, {}, id);
  return row;
}

const cents = (expr: SQL) => sql<number>`coalesce(${expr}, 0)::bigint`.mapWith(Number);

/**
 * Both balances (all active bookings) and the income/expense sums for the filter. Balance =
 * Anfangsbestand + Einnahmen − Ausgaben − Umbuchungen weg + Umbuchungen her; may be negative.
 */
export async function summary(db: Db, filter: BookingFilter) {
  const b = financeBookings;
  const balances = Object.fromEntries(
    await Promise.all(
      ACCOUNTS.map(async (account) => {
        const [row] = await db
          .select({
            balance: cents(sql`sum(case
              when ${b.kind} in ('INCOME', 'OPENING') and ${b.account} = ${account} then ${b.amountCents}
              when ${b.kind} in ('EXPENSE', 'TRANSFER') and ${b.account} = ${account} then -${b.amountCents}
              when ${b.kind} = 'TRANSFER' and ${b.toAccount} = ${account} then ${b.amountCents}
              else 0 end)`),
          })
          .from(b)
          .where(isNull(b.cancelledAt));
        return [account, row?.balance ?? 0] as const;
      }),
    ),
  ) as Record<Account, number>;
  const [sums] = await db
    .select({
      incomeCents: cents(sql`sum(${b.amountCents}) filter (where ${b.kind} = 'INCOME')`),
      expenseCents: cents(sql`sum(${b.amountCents}) filter (where ${b.kind} = 'EXPENSE')`),
    })
    .from(b)
    .where(and(isNull(b.cancelledAt), filterWhere(filter)));
  return {
    balances,
    incomeCents: sums?.incomeCents ?? 0,
    expenseCents: sums?.expenseCents ?? 0,
  };
}
