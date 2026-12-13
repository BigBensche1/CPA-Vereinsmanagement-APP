import { describe, expect, it } from "vitest";
import { financeBookings } from "../../src/db/schema.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { SEEDED_FINANCE_CATEGORIES, useTestDb } from "../helpers/db.js";
import {
  FIN_CATEGORIES,
  del,
  financeCategoryId,
  kassenwart,
  listFinanceCategories,
  patch,
  vorstand,
} from "./helpers.js";

const db = useTestDb();
const app = () => testApp(db);

async function addBooking(categoryId: string) {
  await db.insert(financeBookings).values({
    kind: "INCOME",
    account: "BARKASSE",
    amountCents: 500,
    bookedOn: "2026-12-01",
    categoryId,
  });
}

describe("finance categories", () => {
  it("lists the seeded categories per type in order, for Kassenwart and Vorstand", async () => {
    for (const auth of [await kassenwart(db), await vorstand(db)]) {
      const list = await listFinanceCategories(db, auth);
      expect(list.map((c) => [c.type, c.name, c.systemKey])).toEqual(SEEDED_FINANCE_CATEGORIES);
      expect(list.every((c) => c.active && !c.inUse)).toBe(true);
    }
  });

  it("refuses plain members", async () => {
    const { auth } = await createMember(db);
    expect((await app().request(FIN_CATEGORIES, { headers: auth })).status).toBe(403);
  });

  it("adds a category at the end of its type; names are unique per type ignoring case", async () => {
    const k = await kassenwart(db);
    const res = await app().request(FIN_CATEGORIES, json({ type: "EXPENSE", name: "Strom" }, k));
    expect(res.status).toBe(201);
    expect(await res.json()).toMatchObject({ type: "EXPENSE", name: "Strom", sortOrder: 7 });
    const dup = await app().request(FIN_CATEGORIES, json({ type: "INCOME", name: "spende" }, k));
    expect(dup.status).toBe(409);
    expect(await dup.json()).toMatchObject({ error: { code: "CATEGORY_EXISTS" } });
    // The same name in the other list is fine ("Sonstiges" exists in both).
    const other = await app().request(FIN_CATEGORIES, json({ type: "INCOME", name: "Strom" }, k));
    expect(other.status).toBe(201);
  });

  it("validates type and name", async () => {
    const k = await kassenwart(db);
    for (const body of [{ type: "SPEND", name: "X" }, { type: "INCOME", name: " " }, {}]) {
      expect((await app().request(FIN_CATEGORIES, json(body, k))).status).toBe(400);
    }
  });

  it("renames and reorders; rename to an existing name → 409", async () => {
    const k = await kassenwart(db);
    const id = await financeCategoryId(db, k, "INCOME", "Spende");
    const res = await app().request(
      `${FIN_CATEGORIES}/${id}`,
      patch({ name: "Spenden", sortOrder: 9 }, k),
    );
    expect(await res.json()).toMatchObject({ name: "Spenden", sortOrder: 9 });
    const income = (await listFinanceCategories(db, k)).filter((c) => c.type === "INCOME");
    expect(income.at(-1)?.name).toBe("Spenden");
    const clash = await app().request(
      `${FIN_CATEGORIES}/${id}`,
      patch({ name: "Mitgliedsbeitrag" }, k),
    );
    expect(clash.status).toBe(409);
  });

  it("hides inactive categories unless all=true", async () => {
    const k = await kassenwart(db);
    const id = await financeCategoryId(db, k, "EXPENSE", "Verpflegung");
    expect(
      (await app().request(`${FIN_CATEGORIES}/${id}`, patch({ active: false }, k))).status,
    ).toBe(200);
    expect((await listFinanceCategories(db, k)).map((c) => c.name)).not.toContain("Verpflegung");
    const all = await listFinanceCategories(db, k, true);
    expect(all.find((c) => c.id === id)).toMatchObject({ active: false });
  });

  it("lets system categories be renamed but not deactivated or deleted", async () => {
    const k = await kassenwart(db);
    const id = await financeCategoryId(db, k, "INCOME", "Spielgebühr");
    const renamed = await app().request(
      `${FIN_CATEGORIES}/${id}`,
      patch({ name: "Spielbeitrag" }, k),
    );
    expect(await renamed.json()).toMatchObject({ name: "Spielbeitrag", systemKey: "GAME_FEE" });
    for (const res of [
      await app().request(`${FIN_CATEGORIES}/${id}`, patch({ active: false }, k)),
      await app().request(`${FIN_CATEGORIES}/${id}`, del(k)),
    ]) {
      expect(res.status).toBe(409);
      expect(await res.json()).toMatchObject({ error: { code: "SYSTEM_CATEGORY" } });
    }
  });

  it("deletes unused categories only; used ones show inUse", async () => {
    const k = await kassenwart(db);
    const used = await financeCategoryId(db, k, "INCOME", "Mitgliedsbeitrag");
    const unused = await financeCategoryId(db, k, "EXPENSE", "Gebühren");
    await addBooking(used);
    const all = await listFinanceCategories(db, k, true);
    expect(all.find((c) => c.id === used)?.inUse).toBe(true);
    const refused = await app().request(`${FIN_CATEGORIES}/${used}`, del(k));
    expect(refused.status).toBe(409);
    expect(await refused.json()).toMatchObject({ error: { code: "CATEGORY_IN_USE" } });
    expect((await app().request(`${FIN_CATEGORIES}/${unused}`, del(k))).status).toBe(204);
    expect((await app().request(`${FIN_CATEGORIES}/${unused}`, del(k))).status).toBe(404);
  });

  it("gives the Vorstand read access only", async () => {
    const v = await vorstand(db);
    const id = await financeCategoryId(db, v, "EXPENSE", "Reparatur");
    expect(
      (await app().request(FIN_CATEGORIES, json({ type: "INCOME", name: "X" }, v))).status,
    ).toBe(403);
    expect((await app().request(`${FIN_CATEGORIES}/${id}`, patch({ name: "Y" }, v))).status).toBe(
      403,
    );
    expect((await app().request(`${FIN_CATEGORIES}/${id}`, del(v))).status).toBe(403);
  });
});
