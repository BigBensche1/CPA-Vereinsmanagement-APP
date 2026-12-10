import { timeActivities, timeEntries, tokenBookings } from "../../src/db/schema.js";
import type { Db } from "../../src/db/client.js";

/** Inserts time entries of the given lengths (minutes) for a member, directly in the database. */
export async function logMinutes(db: Db, memberId: string, ...minutes: number[]) {
  const [activity] = await db.select().from(timeActivities).limit(1);
  for (const m of minutes) {
    await db
      .insert(timeEntries)
      .values({ memberId, workDate: "2026-12-01", minutes: m, activityId: activity!.id });
  }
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
