import { describe, expect, it } from "vitest";
import {
  financeBookings,
  inventoryItems,
  inventoryLendings,
  timeActivities,
  timeEntries,
} from "../../src/db/schema.js";
import { eq } from "drizzle-orm";
import { addSignup, createField, createGame } from "../calendar/helpers.js";
import { financeCategoryId } from "../finances/helpers.js";
import { AUTO_CLOSED, BEFORE_DAY, gameDaySetup } from "../gameday/helpers.js";
import { createMember, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { earnTokens } from "../tokens/helpers.js";

const db = useTestDb();

type Dashboard = {
  year: number;
  finances: {
    balances: { vereinskontoCents: number; barkasseCents: number; totalCents: number };
    currentMonth: { month: string; incomeCents: number; expenseCents: number };
    months: { month: string; incomeCents: number; expenseCents: number }[];
    topExpenses: { name: string; cents: number }[];
  } | null;
  open: {
    unbookedGameDays: { gameId: string; openCents: number }[];
    gearOut: { gameId: string; quantity: number }[];
    inRepair: { items: number; quantity: number };
    unpaidGameDays: { gameId: string; openCents: number }[];
  } | null;
  nextGame: { id: string; persons: number; maxPlayers: number | null; reserved: number } | null;
  time: {
    monthMinutes: number;
    yearMinutes: number;
    top: { displayName: string; minutes: number }[];
    tokens: { earned: number; spent: number; balance: number };
  } | null;
  members: {
    active: number;
    invited: number;
    deactivated: number;
    guests: number;
    newThisYear: number;
  } | null;
  failed: string[];
};

async function get(auth: Record<string, string>, now: Date, query = "") {
  const res = await testApp(db, () => now).request(`/api/v1/dashboard${query}`, { headers: auth });
  return { status: res.status, body: (await res.json()) as Dashboard };
}

const DEC_20 = new Date("2026-12-20T10:00:00Z");

describe("GET /dashboard", () => {
  it("is only for the Vorstand", async () => {
    for (const roles of [[], ["KASSENWART"], ["GAST"]] as const) {
      const { auth } = await createMember(db, [...roles]);
      expect((await get(auth, DEC_20)).status).toBe(403);
    }
  });

  it("finances: balances, this month, months of the year and top expenses; no cancelled, transfers or Anfangsbestand", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const income = await financeCategoryId(db, v.auth, "INCOME", "Spende");
    const rent = await financeCategoryId(db, v.auth, "EXPENSE", "Spielfeldmiete");
    const repair = await financeCategoryId(db, v.auth, "EXPENSE", "Reparatur");
    const book = (values: Partial<typeof financeBookings.$inferInsert>) =>
      db.insert(financeBookings).values({
        kind: "INCOME",
        account: "VEREINSKONTO",
        amountCents: 1000,
        bookedOn: "2026-12-05",
        ...values,
      } as typeof financeBookings.$inferInsert);
    await book({ kind: "OPENING", amountCents: 50_000 });
    await book({ kind: "INCOME", amountCents: 10_000, categoryId: income });
    await book({
      kind: "INCOME",
      amountCents: 2_000,
      categoryId: income,
      bookedOn: "2026-03-10",
      account: "BARKASSE",
    });
    await book({ kind: "EXPENSE", amountCents: 30_000, categoryId: rent, bookedOn: "2026-06-01" });
    await book({ kind: "EXPENSE", amountCents: 4_000, categoryId: repair });
    await book({
      kind: "EXPENSE",
      amountCents: 99_000,
      categoryId: repair,
      cancelledAt: new Date(),
    });
    await book({
      kind: "TRANSFER",
      amountCents: 1_500,
      account: "BARKASSE",
      toAccount: "VEREINSKONTO",
    });
    await book({ kind: "EXPENSE", amountCents: 7_000, categoryId: rent, bookedOn: "2025-12-01" });

    const { status, body } = await get(v.auth, DEC_20);
    expect(status).toBe(200);
    expect(body.failed).toEqual([]);
    const f = body.finances!;
    expect(f.balances).toEqual({
      vereinskontoCents: 50_000 + 10_000 - 30_000 - 4_000 + 1_500 - 7_000,
      barkasseCents: 2_000 - 1_500,
      totalCents: 50_000 + 10_000 + 2_000 - 30_000 - 4_000 - 7_000,
    });
    expect(f.currentMonth).toEqual({ month: "2026-12", incomeCents: 10_000, expenseCents: 4_000 });
    expect(f.months).toHaveLength(12);
    expect(f.months[2]).toEqual({ month: "2026-03", incomeCents: 2_000, expenseCents: 0 });
    expect(f.months[5]).toEqual({ month: "2026-06", incomeCents: 0, expenseCents: 30_000 });
    expect(f.months[11]).toEqual({ month: "2026-12", incomeCents: 10_000, expenseCents: 4_000 });
    expect(f.topExpenses.map((t) => [t.name, t.cents])).toEqual([
      ["Spielfeldmiete", 30_000],
      ["Reparatur", 4_000],
    ]);

    const last = (await get(v.auth, DEC_20, "?year=2025")).body.finances!;
    expect(last.months[11]).toEqual({ month: "2025-12", incomeCents: 0, expenseCents: 7_000 });
    expect(last.topExpenses.map((t) => t.name)).toEqual(["Spielfeldmiete"]);
  });

  it("open items: unbooked and unpaid game days, gear still out, items in repair", async () => {
    const { v, game, item, borrower } = await gameDaySetup(db);
    // Nothing is closed before the day.
    let open = (await get(v.auth, BEFORE_DAY)).body.open!;
    expect(open.gearOut).toEqual([]);
    expect(open.unpaidGameDays).toEqual([]);

    await db.insert(inventoryLendings).values({
      gameId: game.id,
      itemId: item.id,
      memberId: borrower.member.id,
      quantity: 2,
      handedOutAt: new Date("2026-12-14T09:00:00Z"),
    } as typeof inventoryLendings.$inferInsert);
    await db
      .update(inventoryItems)
      .set({ qtyInternal: 1, qtyInStock: 0 })
      .where(eq(inventoryItems.id, item.id));

    open = (await get(v.auth, AUTO_CLOSED)).body.open!;
    expect(open.gearOut).toEqual([expect.objectContaining({ gameId: game.id, quantity: 2 })]);
    // 2 reserved units at 15 € each, nothing ticked as paid.
    expect(open.unpaidGameDays).toEqual([
      expect.objectContaining({ gameId: game.id, openCents: 3000 }),
    ]);
    expect(open.inRepair).toEqual({ items: 1, quantity: 1 });
    expect(open.unbookedGameDays).toEqual([]);
  });

  it("next game: the first one not cancelled from now, with persons and reserved units", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const field = await createField(db, v.auth);
    await createGame(db, v.auth, field.id, { startsAt: "2026-12-01T10:00:00+01:00" });
    const next = await createGame(db, v.auth, field.id, {
      startsAt: "2027-01-16T09:00:00+01:00",
      maxPlayers: 30,
    });
    await createGame(db, v.auth, field.id, { startsAt: "2027-02-20T09:00:00+01:00" });
    const { member } = await createMember(db);
    await addSignup(db, next.id, member.id, 2);
    const body = (await get(v.auth, DEC_20)).body;
    expect((await get(v.auth, new Date("2027-03-01T10:00:00Z"))).body).toMatchObject({
      nextGame: null,
      failed: [],
    });
    expect(body.nextGame).toMatchObject({ id: next.id, persons: 3, maxPlayers: 30, reserved: 0 });
  });

  it("time: hours this month and year, top 5 by name, club token totals", async () => {
    const v = await createMember(db, ["VORSTAND"], { displayName: "Vera" });
    const anna = await createMember(db, [], { displayName: "Anna" });
    const [activity] = await db.select().from(timeActivities).limit(1);
    const log = (memberId: string, workDate: string, minutes: number) =>
      db.insert(timeEntries).values({ memberId, workDate, minutes, activityId: activity!.id });
    await log(anna.member.id, "2026-12-03", 120);
    await log(anna.member.id, "2026-05-03", 60);
    await log(v.member.id, "2026-12-04", 30);
    await log(v.member.id, "2025-12-04", 600);
    await earnTokens(db, anna.member.id, 1);
    const t = (await get(v.auth, DEC_20)).body.time!;
    expect(t.monthMinutes).toBe(120 + 30 + 180);
    expect(t.yearMinutes).toBe(120 + 60 + 30 + 180);
    expect(t.top.map((x) => [x.displayName, x.minutes])).toEqual([
      ["Anna", 360],
      ["Vera", 30],
    ]);
    expect(t.tokens).toEqual({ earned: 1, spent: 0, balance: 1 });
  });

  it("members: counts by status, guests separately, new this year", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    await createMember(db, [], { status: "invited" });
    await createMember(db, [], { status: "deactivated" });
    await createMember(db, ["GAST"]);
    await createMember(db, [], { createdAt: new Date("2025-06-01T10:00:00Z") });
    const m = (await get(v.auth, DEC_20)).body.members!;
    expect(m).toEqual({ active: 2, invited: 1, deactivated: 1, guests: 1, newThisYear: 3 });
  });
});
