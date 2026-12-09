import { asc, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import { timeActivities, timeEntries } from "../../src/db/schema.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();
// Fixed clock: 09.12.2026 13:00 in Vienna → member window starts 09.10.2026.
const NOW = new Date("2026-12-09T12:00:00Z");
const app = () => testApp(db, () => NOW);
const BASE = "/api/v1/time/entries";

let platzpflege: string;
let sonstiges: string;

beforeEach(async () => {
  const rows = await db.select().from(timeActivities).orderBy(asc(timeActivities.sortOrder));
  platzpflege = rows.find((r) => r.name === "Platzpflege")!.id;
  sonstiges = rows.find((r) => r.name === "Sonstiges")!.id;
});

const patch = (body: unknown, headers: Record<string, string>) => ({
  ...json(body, headers),
  method: "PATCH",
});

async function post(auth: Record<string, string>, body: Record<string, unknown>) {
  return app().request(
    BASE,
    json({ workDate: "2026-12-01", minutes: 90, activityId: platzpflege, ...body }, auth),
  );
}

async function created(auth: Record<string, string>, body: Record<string, unknown> = {}) {
  const res = await post(auth, body);
  expect(res.status).toBe(201);
  return ((await res.json()) as { id: string }).id;
}

/** Puts an entry straight into the DB, e.g. one older than the window. */
async function insert(memberId: string, workDate: string, minutes = 60) {
  const [row] = await db
    .insert(timeEntries)
    .values({ memberId, workDate, minutes, activityId: platzpflege, createdBy: memberId })
    .returning();
  return row!.id;
}

async function errorCode(res: Response) {
  return ((await res.json()) as { error: { code: string } }).error.code;
}

describe("POST /time/entries", () => {
  it("creates an own entry that shows in the list with the activity name", async () => {
    const { auth } = await createMember(db);
    await created(auth, { note: "  Hecke geschnitten " });
    const res = await app().request(`${BASE}?year=2026`, { headers: auth });
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual([
      expect.objectContaining({
        workDate: "2026-12-01",
        minutes: 90,
        activityName: "Platzpflege",
        note: "Hecke geschnitten",
        editable: true,
        createdByName: null,
        updatedByName: null,
      }),
    ]);
  });

  it.each([
    [{ minutes: 0 }, "VALIDATION"],
    [{ minutes: 10 }, "VALIDATION"],
    [{ minutes: 1445 }, "VALIDATION"],
    [{ workDate: "2026-02-30" }, "VALIDATION"],
    [{ workDate: "2026-12-10" }, "DATE_IN_FUTURE"],
    [{ workDate: "2026-10-08" }, "DATE_OUTSIDE_WINDOW"],
    [{ activityId: "00000000-0000-4000-8000-000000000000" }, "ACTIVITY_INACTIVE"],
    [{ note: "x".repeat(501) }, "VALIDATION"],
  ])("rejects %o with %s", async (body, code) => {
    const { auth } = await createMember(db);
    const res = await post(auth, body);
    expect(res.status).toBe(400);
    expect(await errorCode(res)).toBe(code);
  });

  it("accepts the first day of the window and today", async () => {
    const { auth } = await createMember(db);
    await created(auth, { workDate: "2026-10-09" });
    await created(auth, { workDate: "2026-12-09", minutes: 1440 });
  });

  it("requires a note for Sonstiges", async () => {
    const { auth } = await createMember(db);
    const res = await post(auth, { activityId: sonstiges, note: "   " });
    expect(res.status).toBe(400);
    expect(await errorCode(res)).toBe("NOTE_REQUIRED");
    await created(auth, { activityId: sonstiges, note: "Vereinsheim geputzt" });
  });

  it("rejects an inactive activity", async () => {
    const { auth } = await createMember(db);
    await db
      .update(timeActivities)
      .set({ active: false })
      .where(eq(timeActivities.id, platzpflege));
    try {
      const res = await post(auth, {});
      expect(await errorCode(res)).toBe("ACTIVITY_INACTIVE");
    } finally {
      await db
        .update(timeActivities)
        .set({ active: true })
        .where(eq(timeActivities.id, platzpflege));
    }
  });

  it("refuses booking for someone else without time.all.write", async () => {
    const { auth } = await createMember(db, ["KASSENWART"]);
    const { member: other } = await createMember(db);
    const res = await post(auth, { memberId: other.id });
    expect(res.status).toBe(403);
  });
});

describe("GET /time/entries", () => {
  it("shows only my own entries of the requested year, newest first, old ones locked", async () => {
    const { member, auth } = await createMember(db);
    const { member: other } = await createMember(db);
    await insert(member.id, "2026-12-05");
    await insert(member.id, "2026-09-01");
    await insert(member.id, "2025-12-31");
    await insert(other.id, "2026-12-06");

    const list = (await (await app().request(BASE, { headers: auth })).json()) as {
      workDate: string;
      editable: boolean;
    }[];
    expect(list.map((e) => [e.workDate, e.editable])).toEqual([
      ["2026-12-05", true],
      ["2026-09-01", false],
    ]);

    const last = (await (await app().request(`${BASE}?year=2025`, { headers: auth })).json()) as {
      workDate: string;
    }[];
    expect(last.map((e) => e.workDate)).toEqual(["2025-12-31"]);
  });
});

describe("PATCH /time/entries/:id", () => {
  it("changes my entry inside the window", async () => {
    const { auth } = await createMember(db);
    const id = await created(auth);
    const res = await app().request(`${BASE}/${id}`, patch({ minutes: 120, note: "länger" }, auth));
    expect(res.status).toBe(200);
    const [row] = await db.select().from(timeEntries).where(eq(timeEntries.id, id));
    expect(row).toMatchObject({ minutes: 120, note: "länger" });
  });

  it("can't move an entry out of the window or into the future", async () => {
    const { auth } = await createMember(db);
    const id = await created(auth);
    expect(
      await errorCode(
        await app().request(`${BASE}/${id}`, patch({ workDate: "2026-10-01" }, auth)),
      ),
    ).toBe("DATE_OUTSIDE_WINDOW");
    expect(
      await errorCode(
        await app().request(`${BASE}/${id}`, patch({ workDate: "2026-12-24" }, auth)),
      ),
    ).toBe("DATE_IN_FUTURE");
  });

  it("locks entries older than 2 months", async () => {
    const { member, auth } = await createMember(db);
    const id = await insert(member.id, "2026-10-08");
    const res = await app().request(`${BASE}/${id}`, patch({ minutes: 30 }, auth));
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("ENTRY_LOCKED");
  });

  it("keeps an activity deactivated after saving, but can't switch to an inactive one", async () => {
    const { auth } = await createMember(db);
    const id = await created(auth);
    await db
      .update(timeActivities)
      .set({ active: false })
      .where(eq(timeActivities.id, platzpflege));
    try {
      expect((await app().request(`${BASE}/${id}`, patch({ minutes: 30 }, auth))).status).toBe(200);
      const other = await created(auth, { activityId: sonstiges, note: "x" });
      const res = await app().request(`${BASE}/${other}`, patch({ activityId: platzpflege }, auth));
      expect(await errorCode(res)).toBe("ACTIVITY_INACTIVE");
    } finally {
      await db
        .update(timeActivities)
        .set({ active: true })
        .where(eq(timeActivities.id, platzpflege));
    }
  });

  it("answers 404 for someone else's entry", async () => {
    const { auth } = await createMember(db, ["KASSENWART"]);
    const { member: other } = await createMember(db);
    const id = await insert(other.id, "2026-12-01");
    expect((await app().request(`${BASE}/${id}`, patch({ minutes: 30 }, auth))).status).toBe(404);
  });
});

describe("DELETE /time/entries/:id", () => {
  it("deletes my entry inside the window", async () => {
    const { auth } = await createMember(db);
    const id = await created(auth);
    expect((await app().request(`${BASE}/${id}`, { method: "DELETE", headers: auth })).status).toBe(
      204,
    );
    expect(await db.select().from(timeEntries)).toEqual([]);
  });

  it("refuses locked entries and someone else's entries", async () => {
    const { member, auth } = await createMember(db);
    const { member: other } = await createMember(db);
    const old = await insert(member.id, "2026-01-15");
    const foreign = await insert(other.id, "2026-12-01");
    expect(
      (await app().request(`${BASE}/${old}`, { method: "DELETE", headers: auth })).status,
    ).toBe(409);
    expect(
      (await app().request(`${BASE}/${foreign}`, { method: "DELETE", headers: auth })).status,
    ).toBe(404);
    expect(await db.select().from(timeEntries)).toHaveLength(2);
  });
});

describe("GET /time/summary", () => {
  it("sums my minutes for this month, this year and all time", async () => {
    const { member, auth } = await createMember(db);
    const { member: other } = await createMember(db);
    await insert(member.id, "2026-12-01", 90);
    await insert(member.id, "2026-12-09", 30);
    await insert(member.id, "2026-11-30", 60);
    await insert(member.id, "2025-12-31", 45);
    await insert(other.id, "2026-12-02", 600);
    const res = await app().request("/api/v1/time/summary", { headers: auth });
    expect(await res.json()).toEqual({ monthMinutes: 120, yearMinutes: 180, totalMinutes: 225 });
  });

  it("is all zero without entries", async () => {
    const { auth } = await createMember(db);
    const res = await app().request("/api/v1/time/summary", { headers: auth });
    expect(await res.json()).toEqual({ monthMinutes: 0, yearMinutes: 0, totalMinutes: 0 });
  });
});
