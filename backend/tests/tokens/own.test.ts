import { describe, expect, it } from "vitest";
import { timeActivities, timeEntries, tokenBookings } from "../../src/db/schema.js";
import { createMember, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { book } from "./helpers.js";

const db = useTestDb();

interface Overview {
  balance: number;
  earned: number;
  spent: number;
  adjustments: number;
  totalMinutes: number;
  minutesToNextToken: number;
  months: { month: string; minutes: number }[];
  bookings: {
    kind: string;
    amount: number;
    createdByName: string | null;
    cancelledAt: string | null;
  }[];
}

async function overview(auth: Record<string, string>) {
  const res = await testApp(db).request("/api/v1/tokens", { headers: auth });
  expect(res.status).toBe(200);
  return (await res.json()) as Overview;
}

describe("GET /tokens", () => {
  it("is empty for a member without hours", async () => {
    const { auth } = await createMember(db);
    expect(await overview(auth)).toEqual({
      totalMinutes: 0,
      earned: 0,
      spent: 0,
      adjustments: 0,
      balance: 0,
      minutesToNextToken: 180,
      months: [],
      bookings: [],
    });
  });

  it("shows totals, hours per month and bookings incl. cancelled ones, matching /me", async () => {
    const { member, auth } = await createMember(db);
    const { member: vorstand } = await createMember(db, ["VORSTAND"]);
    const [activity] = await db.select().from(timeActivities).limit(1);
    for (const [workDate, minutes] of [
      ["2026-11-03", 240],
      ["2026-11-20", 60],
      ["2026-12-01", 120],
    ] as const) {
      await db
        .insert(timeEntries)
        .values({ memberId: member.id, workDate, minutes, activityId: activity!.id });
    }
    await book(db, member.id, "spend", -1);
    await book(db, member.id, "spend", -1, true);
    await db.update(tokenBookings).set({ createdBy: vorstand.id });

    const body = await overview(auth);
    expect(body).toMatchObject({
      totalMinutes: 420,
      earned: 2,
      spent: 1,
      balance: 1,
      minutesToNextToken: 120,
      months: [
        { month: "2026-12", minutes: 120 },
        { month: "2026-11", minutes: 300 },
      ],
    });
    expect(body.bookings).toHaveLength(2);
    expect(body.bookings.filter((b) => b.cancelledAt)).toHaveLength(1);
    expect(body.bookings[0]?.createdByName).toBe(vorstand.displayName);

    const me = (await (await testApp(db).request("/api/v1/me", { headers: auth })).json()) as {
      tokenBalance: number;
    };
    expect(me.tokenBalance).toBe(body.balance);
  });

  it("never includes another member's hours or bookings", async () => {
    const { auth } = await createMember(db);
    const { member: other } = await createMember(db);
    await book(db, other.id, "bonus", 5);
    expect((await overview(auth)).bookings).toEqual([]);
  });
});
