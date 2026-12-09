import { asc, sql } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { timeActivities, timeEntries } from "../../src/db/schema.js";
import { useTestDb } from "../helpers/db.js";
import { createMember } from "../helpers/app.js";

const db = useTestDb();

describe("time tracking tables", () => {
  it("are seeded with the starting activity list once, Sonstiges needing a note", async () => {
    const rows = await db.select().from(timeActivities).orderBy(asc(timeActivities.sortOrder));
    expect(rows.map((r) => r.name)).toEqual([
      "Platzpflege",
      "Aufbau/Abbau Spieltag",
      "Spieltag-Orga",
      "Material/Reparatur",
      "Verwaltung/Orga",
      "Sonstiges",
    ]);
    expect(rows.filter((r) => r.noteRequired).map((r) => r.name)).toEqual(["Sonstiges"]);
    expect(rows.every((r) => r.active)).toBe(true);
  });

  it("reject durations outside 15-minute steps between 15 minutes and 24 hours", async () => {
    const { member } = await createMember(db);
    const [activity] = await db.select().from(timeActivities).limit(1);
    const insert = (minutes: number) =>
      db.insert(timeEntries).values({
        memberId: member.id,
        workDate: "2026-12-01",
        minutes,
        activityId: activity!.id,
      });
    await expect(insert(0)).rejects.toThrow();
    await expect(insert(10)).rejects.toThrow();
    await expect(insert(1445)).rejects.toThrow();
    await insert(15);
    await insert(1440);
    const [row] = await db.select({ n: sql<number>`count(*)::int` }).from(timeEntries);
    expect(row?.n).toBe(2);
  });

  it("don't let a used activity be deleted", async () => {
    const { member } = await createMember(db);
    const [activity] = await db.select().from(timeActivities).limit(1);
    await db.insert(timeEntries).values({
      memberId: member.id,
      workDate: "2026-12-01",
      minutes: 60,
      activityId: activity!.id,
    });
    await expect(
      db.execute(sql`delete from time_activities where id = ${activity!.id}`),
    ).rejects.toThrow();
  });
});
