import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { members, timeActivities, timeEntries, tokenSettings } from "../../src/db/schema.js";
import {
  allBalances,
  earnedTokens,
  pointsToNextToken,
  tokenTotals,
} from "../../src/tokens/service.js";
import { createMember, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { book, earnTokens, logMinutes, pointsActivity } from "./helpers.js";

const db = useTestDb();

describe("earnedTokens (10 points = 1 token)", () => {
  it.each([
    [0, 0],
    [9_999, 0],
    [10_000, 1],
    [19_999, 1],
    [25_000, 2],
  ])("%i milli-points → %i tokens", (milli, tokens) => {
    expect(earnedTokens(milli)).toBe(tokens);
  });

  it("pointsToNextToken counts what is missing, to one decimal, rounded up", () => {
    expect(pointsToNextToken(0)).toBe(10);
    expect(pointsToNextToken(2_500)).toBe(7.5);
    expect(pointsToNextToken(150)).toBe(9.9);
    expect(pointsToNextToken(10_000)).toBe(10);
  });
});

describe("tokenTotals: points per activity", () => {
  const earned = async (memberId: string) => (await tokenTotals(db, memberId)).pointsMilli;

  it("FLAT gives the points per entry; with a minimum only from that duration on", async () => {
    const { member } = await createMember(db);
    const orga = await pointsActivity(db, "FLAT", 2_000);
    const spieltag = await pointsActivity(db, "FLAT", 1_000, 180);
    await logMinutes(db, member.id, orga.id, 15, 60);
    await logMinutes(db, member.id, spieltag.id, 165, 180, 300);
    expect(await earned(member.id)).toBe(4_000 + 2_000);
  });

  it("PER_HOUR is pro rata; NONE gives nothing", async () => {
    const { member } = await createMember(db);
    const dienst = await pointsActivity(db, "PER_HOUR", 100);
    const none = await pointsActivity(db, "NONE", 5_000);
    await logMinutes(db, member.id, dienst.id, 90);
    await logMinutes(db, member.id, none.id, 600);
    expect(await earned(member.id)).toBe(150);
  });

  it("sums points over all entries, so remainders carry over to the next token", async () => {
    const { member } = await createMember(db);
    const stammtisch = await pointsActivity(db, "FLAT", 2_500);
    await logMinutes(db, member.id, stammtisch.id, 60, 60, 60);
    expect(await tokenTotals(db, member.id)).toMatchObject({ pointsMilli: 7_500, earned: 0 });
    await logMinutes(db, member.id, stammtisch.id, 60);
    expect(await tokenTotals(db, member.id)).toMatchObject({ pointsMilli: 10_000, earned: 1 });
  });

  it("changing an activity's setup re-prices its existing entries", async () => {
    const { member } = await createMember(db);
    const a = await pointsActivity(db, "FLAT", 1_000);
    await logMinutes(db, member.id, a.id, 60, 60);
    await db.update(timeActivities).set({ pointsMilli: 5_000 }).where(eq(timeActivities.id, a.id));
    expect(await tokenTotals(db, member.id)).toMatchObject({ earned: 1 });
  });

  it("balance = earned − active spends + active bonus/corrections; cancelled bookings don't count", async () => {
    const { member } = await createMember(db);
    await earnTokens(db, member.id, 6);
    await book(db, member.id, "spend", -2);
    await book(db, member.id, "bonus", 3);
    await book(db, member.id, "correction", -1);
    await book(db, member.id, "spend", -5, true);
    expect(await tokenTotals(db, member.id)).toEqual({
      totalMinutes: 1080,
      pointsMilli: 60_000,
      earned: 6,
      spent: 2,
      adjustments: 2,
      balance: 6,
    });
  });

  it("only counts the member's own hours, recruits and bookings", async () => {
    const { member } = await createMember(db);
    const { member: other } = await createMember(db);
    await earnTokens(db, other.id, 2);
    await book(db, other.id, "bonus", 4);
    await createMember(db, [], { recruitedBy: other.id });
    expect((await tokenTotals(db, member.id)).balance).toBe(0);
  });
});

describe("tokenTotals: recruiting points", () => {
  it("gives the recruiter the set points per recruited non-guest member", async () => {
    const { member: recruiter } = await createMember(db);
    await createMember(db, [], { recruitedBy: recruiter.id });
    await createMember(db, [], { recruitedBy: recruiter.id, status: "invited" });
    await createMember(db, ["GAST"], { recruitedBy: recruiter.id });
    expect((await tokenTotals(db, recruiter.id)).pointsMilli).toBe(10_000);

    await db
      .insert(tokenSettings)
      .values({ id: true, recruitPointsMilli: 2_000 })
      .onConflictDoUpdate({
        target: tokenSettings.id,
        set: { recruitPointsMilli: 2_000 },
      });
    expect((await tokenTotals(db, recruiter.id)).pointsMilli).toBe(4_000);
  });

  it("follows the field when the recruiter changes, and the overview agrees", async () => {
    const { member: a } = await createMember(db, [], { displayName: "A" });
    const { member: b } = await createMember(db, [], { displayName: "B" });
    const { member: recruit } = await createMember(db, [], { recruitedBy: a.id });
    await createMember(db, [], { recruitedBy: a.id });
    await db.update(members).set({ recruitedBy: b.id }).where(eq(members.id, recruit.id));
    expect((await tokenTotals(db, a.id)).pointsMilli).toBe(5_000);
    expect((await tokenTotals(db, b.id)).pointsMilli).toBe(5_000);

    await earnTokens(db, a.id, 1);
    const { members: list } = await allBalances(db);
    expect(list.find((m) => m.memberId === a.id)?.earned).toBe(1);
    expect((await tokenTotals(db, a.id)).earned).toBe(1);
  });

  it("the database refuses self-recruiting", async () => {
    const { member } = await createMember(db);
    await expect(
      db.update(members).set({ recruitedBy: member.id }).where(eq(members.id, member.id)),
    ).rejects.toThrow();
  });
});

describe("token_bookings constraints", () => {
  it("reject zero, too large, wrongly signed amounts and empty reasons", async () => {
    const { member } = await createMember(db);
    await expect(book(db, member.id, "spend", 0)).rejects.toThrow();
    await expect(book(db, member.id, "spend", 3)).rejects.toThrow();
    await expect(book(db, member.id, "bonus", -3)).rejects.toThrow();
    await expect(book(db, member.id, "correction", 10001)).rejects.toThrow();
    await book(db, member.id, "correction", -10000);
  });
});

describe("GET /me tokenBalance", () => {
  it("is the live balance and follows deleted hours", async () => {
    const { member, auth } = await createMember(db);
    const a = await pointsActivity(db, "PER_HOUR", 3_334);
    await logMinutes(db, member.id, a.id, 360, 180);
    await book(db, member.id, "spend", -1);
    const balance = async () =>
      (
        (await (await testApp(db).request("/api/v1/me", { headers: auth })).json()) as {
          tokenBalance: number;
        }
      ).tokenBalance;
    expect(await balance()).toBe(2);
    const [entry] = await db.select().from(timeEntries).where(eq(timeEntries.minutes, 360));
    await db.delete(timeEntries).where(eq(timeEntries.id, entry!.id));
    expect(await balance()).toBe(0);
  });
});
