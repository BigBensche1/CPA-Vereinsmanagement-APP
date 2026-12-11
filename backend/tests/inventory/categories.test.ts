import { describe, expect, it } from "vitest";
import { inventoryItems } from "../../src/db/schema.js";
import { createMember, json } from "../helpers/app.js";
import { SEEDED_CATEGORIES, useTestDb } from "../helpers/db.js";
import { CATEGORIES, type Category, del, inventoryApp, listCategories, patch } from "./helpers.js";

const db = useTestDb();
const app = () => inventoryApp(db);
const vorstand = async () => (await createMember(db, ["VORSTAND"])).auth;

async function addItem(categoryId: string, joule: number | null = null) {
  await db.insert(inventoryItems).values({
    categoryId,
    itemNo: `X-${Math.random().toString(36).slice(2, 8)}`,
    name: "Testartikel",
    joule,
    valueCents: 1000,
    qtyInStock: 1,
  });
}

describe("inventory categories", () => {
  it("lists the seeded categories in order for every member, Waffen as weapon category", async () => {
    const { auth } = await createMember(db);
    const list = await listCategories(db, auth);
    expect(list.map((c) => [c.name, c.isWeapon])).toEqual(SEEDED_CATEGORIES);
    expect(list[0]).not.toHaveProperty("inUse");
  });

  it("lets the Vorstand add a category at the end; names are unique ignoring case", async () => {
    const v = await vorstand();
    const res = await app().request(CATEGORIES, json({ name: "Funk" }, v));
    expect(res.status).toBe(201);
    expect(await res.json()).toMatchObject({ name: "Funk", isWeapon: false, sortOrder: 6 });
    const dup = await app().request(CATEGORIES, json({ name: "waffen" }, v));
    expect(dup.status).toBe(409);
    expect(await dup.json()).toMatchObject({ error: { code: "CATEGORY_EXISTS" } });
  });

  it("renames, reorders and flags a category", async () => {
    const v = await vorstand();
    const [, schutz] = await listCategories(db, v);
    const res = await app().request(
      `${CATEGORIES}/${schutz!.id}`,
      patch({ name: "Schutz", sortOrder: 9, isWeapon: true }, v),
    );
    expect(await res.json()).toMatchObject({ name: "Schutz", sortOrder: 9, isWeapon: true });
    const list = await listCategories(db, v);
    expect(list.at(-1)?.name).toBe("Schutz");
  });

  it("hides inactive categories from members, shows them with inUse to the Vorstand", async () => {
    const v = await vorstand();
    const [waffen] = await listCategories(db, v);
    await addItem(waffen!.id);
    expect(
      (await app().request(`${CATEGORIES}/${waffen!.id}`, patch({ active: false }, v))).status,
    ).toBe(200);
    const { auth } = await createMember(db);
    expect((await listCategories(db, auth)).map((c) => c.name)).not.toContain("Waffen");
    expect((await app().request(`${CATEGORIES}?all=true`, { headers: auth })).status).toBe(403);
    const all = await listCategories(db, v, true);
    expect(all.find((c) => c.name === "Waffen")).toMatchObject({ active: false, inUse: true });
  });

  it("deletes an unused category but not one with items", async () => {
    const v = await vorstand();
    const [waffen, , , , sonstiges] = await listCategories(db, v);
    await addItem(waffen!.id);
    expect((await app().request(`${CATEGORIES}/${sonstiges!.id}`, del(v))).status).toBe(204);
    const used = await app().request(`${CATEGORIES}/${waffen!.id}`, del(v));
    expect(used.status).toBe(409);
    expect(await used.json()).toMatchObject({ error: { code: "CATEGORY_IN_USE" } });
    expect((await app().request(`${CATEGORIES}/${sonstiges!.id}`, del(v))).status).toBe(404);
  });

  it("refuses to drop the weapon flag while items have joule values", async () => {
    const v = await vorstand();
    const [waffen] = await listCategories(db, v);
    await addItem(waffen!.id, 1.14);
    const res = await app().request(`${CATEGORIES}/${waffen!.id}`, patch({ isWeapon: false }, v));
    expect(res.status).toBe(400);
    expect(await res.json()).toMatchObject({ error: { code: "JOULE_NOT_ALLOWED" } });
  });

  it("validates names and empty changes", async () => {
    const v = await vorstand();
    const [waffen] = await listCategories(db, v);
    expect((await app().request(CATEGORIES, json({ name: " " }, v))).status).toBe(400);
    expect((await app().request(CATEGORIES, json({ name: "x".repeat(41) }, v))).status).toBe(400);
    expect((await app().request(`${CATEGORIES}/${waffen!.id}`, patch({}, v))).status).toBe(400);
  });

  it("does not let members change categories", async () => {
    const { auth } = await createMember(db, ["KASSENWART"]);
    const [waffen] = (await listCategories(db, auth)) as Category[];
    expect((await app().request(CATEGORIES, json({ name: "Neu" }, auth))).status).toBe(403);
    expect((await app().request(`${CATEGORIES}/${waffen!.id}`, del(auth))).status).toBe(403);
  });
});
