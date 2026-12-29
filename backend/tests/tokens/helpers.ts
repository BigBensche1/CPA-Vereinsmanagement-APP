import { max } from "drizzle-orm";
import { timeActivities, timeEntries, tokenBookings } from "../../src/db/schema.js";
import type { Db } from "../../src/db/client.js";

/** An activity with a point setup, created directly in the database. */
export async function pointsActivity(
  db: Db,
  pointsMode: "NONE" | "FLAT" | "PER_HOUR",
  pointsMilli: number,
  minMinutes: number | null = null,
) {
  const [last] = await db.select({ n: max(timeActivities.sortOrder) }).from(timeActivities);
  const [row] = await db
    .insert(timeActivities)
    .values({
      name: `Test ${pointsMode} ${pointsMilli} ${minMinutes ?? ""} ${Math.random()}`,
      pointsMode,
      pointsMilli,
      minMinutes,
      sortOrder: (last?.n ?? 0) + 1,
    })
    .returning();
  return row!;
}

/** Inserts time entries of the given lengths (minutes) for an activity, directly in the database. */
export async function logMinutes(
  db: Db,
  memberId: string,
  activityId: string,
  ...minutes: number[]
) {
  for (const m of minutes) {
    await db
      .insert(timeEntries)
      .values({ memberId, workDate: "2026-12-01", minutes: m, activityId });
  }
}

/** Earns `tokens` tokens: one 3-hour entry of a flat 10-point activity per token. */
export async function earnTokens(db: Db, memberId: string, tokens: number) {
  const activity = await pointsActivity(db, "FLAT", 10_000);
  await logMinutes(db, memberId, activity.id, ...Array<number>(tokens).fill(180));
}

export async function book(
  db: Db,
  memberId: string,
  kind: "spend" | "bonus" | "correction",
  amount: number,
  cancelled = false,
) {
  const [row] = await db
    .insert(tokenBookings)
    .values({
      memberId,
      kind,
      amount,
      reason: "Test",
      ...(cancelled ? { cancelledAt: new Date() } : {}),
    })
    .returning();
  return row!;
}
