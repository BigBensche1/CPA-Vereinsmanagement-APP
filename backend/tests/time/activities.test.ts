import { describe, expect, it } from "vitest";
import { timeActivities, timeEntries } from "../../src/db/schema.js";
import { eq } from "drizzle-orm";
import { createMember, json, testApp } from "../helpers/app.js";
import { SEEDED_ACTIVITIES, useTestDb } from "../helpers/db.js";

const db = useTestDb();
const app = () => testApp(db);
const BASE = "/api/v1/time/activities";

type Activity = {
  id: string;
  name: string;
  noteRequired: boolean;
  active: boolean;
  sortOrder: number;
  inUse?: boolean;
};

const vorstand = async () => (await createMember(db, ["VORSTAND"])).auth;
const patch = (body: unknown, headers: Record<string, string>) => ({
  ...json(body, headers),
  method: "PATCH",
});

async function create(auth: Record<string, string>, name: string, noteRequired = false) {
  const res = await app().request(BASE, json({ name, noteRequired }, auth));
  expect(res.status).toBe(201);
  return (await res.json()) as Activity;
}

describe("GET /time/activities", () => {
  it("gives members the active activities in list order, without the inUse flag", async () => {
    const { auth } = await createMember(db);
    const res = await app().request(BASE, { headers: auth });
    expect(res.status).toBe(200);
    const list = (await res.json()) as Activity[];
    expect(list.map((a) => a.name)).toEqual(SEEDED_ACTIVITIES);
    expect(list[0]).not.toHaveProperty("inUse");
  });

  it("hides inactive activities from members", async () => {
    const v = await vorstand();
    const a = await create(v, "Grillen");
    await app().request(`${BASE}/${a.id}`, patch({ active: false }, v));
    const { auth } = await createMember(db);
    const list = (await (await app().request(BASE, { headers: auth })).json()) as Activity[];
    expect(list.map((x) => x.name)).not.toContain("Grillen");
  });

  it("lists inactive ones and inUse for the Vorstand with ?all=true", async () => {
    const v = await vorstand();
    const a = await create(v, "Grillen");
    await app().request(`${BASE}/${a.id}`, patch({ active: false }, v));
    const list = (await (
      await app().request(`${BASE}?all=true`, { headers: v })
    ).json()) as Activity[];
    const grillen = list.find((x) => x.name === "Grillen");
    expect(grillen).toMatchObject({ active: false, inUse: false });
  });

  it("refuses ?all=true without time.all.write", async () => {
    const { auth } = await createMember(db, ["KASSENWART"]);
    const res = await app().request(`${BASE}?all=true`, { headers: auth });
    expect(res.status).toBe(403);
  });
});

describe("POST /time/activities", () => {
  it("appends a new activity at the end", async () => {
    const v = await vorstand();
    const a = await create(v, "Grillen", true);
    expect(a).toMatchObject({ name: "Grillen", noteRequired: true, active: true, sortOrder: 7 });
  });

  it("rejects a duplicate name, case-insensitive", async () => {
    const v = await vorstand();
    const res = await app().request(BASE, json({ name: "platzpflege" }, v));
    expect(res.status).toBe(409);
    expect(await res.json()).toMatchObject({ error: { code: "ACTIVITY_EXISTS" } });
  });

  it("rejects an empty name", async () => {
    const v = await vorstand();
    const res = await app().request(BASE, json({ name: "  " }, v));
    expect(res.status).toBe(400);
  });
});

describe("PATCH /time/activities/:id", () => {
  it("renames, reorders and toggles noteRequired", async () => {
    const v = await vorstand();
    const a = await create(v, "Grillen");
    const res = await app().request(
      `${BASE}/${a.id}`,
      patch({ name: "Grillen & Feiern", sortOrder: 1, noteRequired: true }, v),
    );
    expect(res.status).toBe(200);
    expect(await res.json()).toMatchObject({
      name: "Grillen & Feiern",
      sortOrder: 1,
      noteRequired: true,
    });
  });

  it("rejects renaming to an existing name", async () => {
    const v = await vorstand();
    const a = await create(v, "Grillen");
    const res = await app().request(`${BASE}/${a.id}`, patch({ name: "Sonstiges" }, v));
    expect(res.status).toBe(409);
  });

  it("answers 404 for an unknown id and 400 for an empty change", async () => {
    const v = await vorstand();
    const unknown = "00000000-0000-4000-8000-000000000000";
    expect((await app().request(`${BASE}/${unknown}`, patch({ active: false }, v))).status).toBe(
      404,
    );
    const a = await create(v, "Grillen");
    expect((await app().request(`${BASE}/${a.id}`, patch({}, v))).status).toBe(400);
  });
});

describe("DELETE /time/activities/:id", () => {
  it("deletes an unused activity", async () => {
    const v = await vorstand();
    const a = await create(v, "Grillen");
    const res = await app().request(`${BASE}/${a.id}`, { method: "DELETE", headers: v });
    expect(res.status).toBe(204);
    expect(await db.select().from(timeActivities).where(eq(timeActivities.id, a.id))).toEqual([]);
  });

  it("refuses to delete a used activity; deactivating it keeps the entry", async () => {
    const v = await vorstand();
    const a = await create(v, "Grillen");
    const { member } = await createMember(db);
    await db
      .insert(timeEntries)
      .values({ memberId: member.id, workDate: "2026-12-01", minutes: 60, activityId: a.id });

    const res = await app().request(`${BASE}/${a.id}`, { method: "DELETE", headers: v });
    expect(res.status).toBe(409);
    expect(await res.json()).toMatchObject({ error: { code: "ACTIVITY_IN_USE" } });

    expect((await app().request(`${BASE}/${a.id}`, patch({ active: false }, v))).status).toBe(200);
    expect(await db.select().from(timeEntries)).toHaveLength(1);
  });
});
