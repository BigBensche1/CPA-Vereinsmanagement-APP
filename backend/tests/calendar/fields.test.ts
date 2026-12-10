import { describe, expect, it } from "vitest";
import { createMember, json } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { calendarApp, createField, createGame, del, FIELDS, type Field, patch } from "./helpers.js";

const db = useTestDb();
const app = () => calendarApp(db);
const vorstand = async () => (await createMember(db, ["VORSTAND"])).auth;

describe("calendar fields", () => {
  it("lets the Vorstand create a field that members can read", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    expect(f).toMatchObject({ name: "Waldgelände", active: true, notes: null });
    const { auth } = await createMember(db);
    const list = (await (await app().request(FIELDS, { headers: auth })).json()) as Field[];
    expect(list.map((x) => x.name)).toEqual(["Waldgelände"]);
    expect(list[0]).not.toHaveProperty("inUse");
  });

  it("rejects a duplicate name, ignoring case", async () => {
    const v = await vorstand();
    await createField(db, v);
    const res = await app().request(FIELDS, json({ name: "waldgelände", address: "x" }, v));
    expect(res.status).toBe(409);
    expect(await res.json()).toMatchObject({ error: { code: "FIELD_EXISTS" } });
  });

  it("hides inactive fields from members, shows them with inUse to the Vorstand", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    await createGame(db, v, f.id);
    expect((await app().request(`${FIELDS}/${f.id}`, patch({ active: false }, v))).status).toBe(
      200,
    );
    const { auth } = await createMember(db);
    expect(await (await app().request(FIELDS, { headers: auth })).json()).toEqual([]);
    expect((await app().request(`${FIELDS}?all=true`, { headers: auth })).status).toBe(403);
    const all = (await (
      await app().request(`${FIELDS}?all=true`, { headers: v })
    ).json()) as Field[];
    expect(all[0]).toMatchObject({ active: false, inUse: true });
  });

  it("edits name, address and notes; empty notes clear them", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const res = await app().request(
      `${FIELDS}/${f.id}`,
      patch({ name: "Halle", address: "Hallenweg 2", notes: "Parken hinten" }, v),
    );
    expect(await res.json()).toMatchObject({ name: "Halle", notes: "Parken hinten" });
    const cleared = await app().request(`${FIELDS}/${f.id}`, patch({ notes: "" }, v));
    expect(await cleared.json()).toMatchObject({ notes: null });
  });

  it("deletes an unused field but not one with games", async () => {
    const v = await vorstand();
    const unused = await createField(db, v, "Leer");
    expect((await app().request(`${FIELDS}/${unused.id}`, del(v))).status).toBe(204);
    const used = await createField(db, v);
    await createGame(db, v, used.id);
    const res = await app().request(`${FIELDS}/${used.id}`, del(v));
    expect(res.status).toBe(409);
    expect(await res.json()).toMatchObject({ error: { code: "FIELD_IN_USE" } });
  });

  it("answers 404 for an unknown field", async () => {
    const v = await vorstand();
    const id = "00000000-0000-4000-8000-000000000000";
    expect((await app().request(`${FIELDS}/${id}`, patch({ name: "x" }, v))).status).toBe(404);
    expect((await app().request(`${FIELDS}/${id}`, del(v))).status).toBe(404);
  });
});
