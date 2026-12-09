import { asc, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import { timeActivities, timeEntries } from "../../src/db/schema.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();
const NOW = new Date("2026-12-09T12:00:00Z"); // member window starts 09.10.2026
const app = () => testApp(db, () => NOW);

let platzpflege: string;
beforeEach(async () => {
  const [first] = await db.select().from(timeActivities).orderBy(asc(timeActivities.sortOrder));
  platzpflege = first!.id;
});

const patch = (body: unknown, headers: Record<string, string>) => ({
  ...json(body, headers),
  method: "PATCH",
});

async function insert(memberId: string, workDate: string, minutes: number) {
  const [row] = await db
    .insert(timeEntries)
    .values({ memberId, workDate, minutes, activityId: platzpflege, createdBy: memberId })
    .returning();
  return row!.id;
}

describe("GET /time/overview", () => {
  it("sums each member's year and current month, most hours first, with the club total", async () => {
    const { auth } = await createMember(db, ["VORSTAND"], { displayName: "Vorstand" });
    const { member: anna } = await createMember(db, [], { displayName: "Anna" });
    const { member: bert } = await createMember(db, [], {
      displayName: "Bert",
      status: "deactivated",
    });
    await insert(anna.id, "2026-12-02", 60);
    await insert(anna.id, "2026-03-01", 120);
    await insert(anna.id, "2025-12-31", 600);
    await insert(bert.id, "2026-11-30", 240);

    const res = await app().request("/api/v1/time/overview?year=2026", { headers: auth });
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual({
      year: 2026,
      totalMinutes: 420,
      members: [
        {
          memberId: bert.id,
          displayName: "Bert",
          status: "deactivated",
          yearMinutes: 240,
          monthMinutes: 0,
        },
        {
          memberId: anna.id,
          displayName: "Anna",
          status: "active",
          yearMinutes: 180,
          monthMinutes: 60,
        },
        expect.objectContaining({ displayName: "Vorstand", yearMinutes: 0 }),
      ],
    });
  });

  it("is forbidden for a Kassenwart", async () => {
    const { auth } = await createMember(db, ["KASSENWART"]);
    expect((await app().request("/api/v1/time/overview", { headers: auth })).status).toBe(403);
  });
});

describe("GET /time/members/:id/entries", () => {
  it("shows one member's entries, all editable for the Vorstand", async () => {
    const { auth } = await createMember(db, ["VORSTAND"]);
    const { member } = await createMember(db);
    await insert(member.id, "2026-01-10", 60);
    const res = await app().request(`/api/v1/time/members/${member.id}/entries?year=2026`, {
      headers: auth,
    });
    expect(await res.json()).toEqual([
      expect.objectContaining({ workDate: "2026-01-10", editable: true }),
    ]);
  });

  it("answers 404 for an unknown member", async () => {
    const { auth } = await createMember(db, ["VORSTAND"]);
    const res = await app().request(
      "/api/v1/time/members/00000000-0000-4000-8000-000000000000/entries",
      { headers: auth },
    );
    expect(res.status).toBe(404);
  });
});

describe("Vorstand corrections", () => {
  it("books for another member, also older than 2 months, and the member sees who did it", async () => {
    const { auth } = await createMember(db, ["VORSTAND"], { displayName: "Benji" });
    const { member, auth: memberAuth } = await createMember(db);
    const res = await app().request(
      "/api/v1/time/entries",
      json(
        { memberId: member.id, workDate: "2026-06-01", minutes: 180, activityId: platzpflege },
        auth,
      ),
    );
    expect(res.status).toBe(201);

    const mine = await (
      await app().request("/api/v1/time/entries", { headers: memberAuth })
    ).json();
    expect(mine).toEqual([
      expect.objectContaining({
        workDate: "2026-06-01",
        minutes: 180,
        createdByName: "Benji",
        updatedByName: "Benji",
        editable: false,
      }),
    ]);
  });

  it("still can't book in the future", async () => {
    const { auth } = await createMember(db, ["VORSTAND"]);
    const { member } = await createMember(db);
    const res = await app().request(
      "/api/v1/time/entries",
      json(
        { memberId: member.id, workDate: "2026-12-10", minutes: 60, activityId: platzpflege },
        auth,
      ),
    );
    expect(res.status).toBe(400);
  });

  it("edits and deletes another member's old entry and records who changed it", async () => {
    const { member: vorstand, auth } = await createMember(db, ["VORSTAND"]);
    const { member } = await createMember(db);
    const id = await insert(member.id, "2026-02-01", 60);

    const res = await app().request(`/api/v1/time/entries/${id}`, patch({ minutes: 75 }, auth));
    expect(res.status).toBe(200);
    const [row] = await db.select().from(timeEntries).where(eq(timeEntries.id, id));
    expect(row).toMatchObject({ minutes: 75, memberId: member.id, updatedBy: vorstand.id });

    const del = await app().request(`/api/v1/time/entries/${id}`, {
      method: "DELETE",
      headers: auth,
    });
    expect(del.status).toBe(204);
  });
});
