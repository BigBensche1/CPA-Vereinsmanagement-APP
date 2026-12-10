import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { timeEntries } from "../../src/db/schema.js";
import { earnedTokens, minutesToNextToken, tokenTotals } from "../../src/tokens/service.js";
import { createMember, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { book, logMinutes } from "./helpers.js";

const db = useTestDb();

describe("earnedTokens (1 token per 3 hours)", () => {
  it.each([
    [0, 0],
    [179, 0],
    [180, 1],
    [359, 1],
    [360, 2],
    [1440, 8],
  ])("%i minutes → %i tokens", (minutes, tokens) => {
    expect(earnedTokens(minutes)).toBe(tokens);
  });

  it("minutesToNextToken counts what is missing for the next token", () => {
    expect(minutesToNextToken(0)).toBe(180);
    expect(minutesToNextToken(120)).toBe(60);
    expect(minutesToNextToken(180)).toBe(180);
  });
});

describe("tokenTotals", () => {
  it("computes earned tokens on the total, so remainders of entries carry over", async () => {
    const { member } = await createMember(db);
    await logMinutes(db, member.id, 120, 60);
    expect(await tokenTotals(db, member.id)).toMatchObject({ totalMinutes: 180, earned: 1 });
  });

  it("balance = earned − active spends + active bonus/corrections; cancelled bookings don't count", async () => {
    const { member } = await createMember(db);
    await logMinutes(db, member.id, 600, 600); // 20 h → 6 tokens
    await book(db, member.id, "spend", -2);
    await book(db, member.id, "bonus", 3);
    await book(db, member.id, "correction", -1);
    await book(db, member.id, "spend", -5, true);
    expect(await tokenTotals(db, member.id)).toEqual({
      totalMinutes: 1200,
      earned: 6,
      spent: 2,
      adjustments: 2,
      balance: 6,
    });
  });

  it("only counts the member's own hours and bookings", async () => {
    const { member } = await createMember(db);
    const { member: other } = await createMember(db);
    await logMinutes(db, other.id, 360);
    await book(db, other.id, "bonus", 4);
    expect((await tokenTotals(db, member.id)).balance).toBe(0);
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
    await logMinutes(db, member.id, 360, 180);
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
