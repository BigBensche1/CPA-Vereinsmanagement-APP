import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { inventoryItems } from "../../src/db/schema.js";
import { createMember } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import {
  categoryId,
  CATEGORIES,
  createItem,
  del,
  inventoryApp,
  type Item,
  ITEMS,
  patch,
  post,
} from "./helpers.js";

const db = useTestDb();
const app = () => inventoryApp(db);
const vorstand = async () => (await createMember(db, ["VORSTAND"])).auth;
const errorCode = async (res: Response) =>
  ((await res.json()) as { error: { code: string } }).error.code;
const list = async (auth: Record<string, string>, query = "") =>
  (await (await app().request(`${ITEMS}${query}`, { headers: auth })).json()) as Item[];

describe("inventory items", () => {
  it("creates an item that every member sees with value, price and quantities", async () => {
    const v = await vorstand();
    const created = await createItem(db, v, { quantity: 3, notes: "  Akku im Koffer " });
    expect(created).toMatchObject({
      itemNo: "G-01",
      joule: 1.14,
      valueCents: 25000,
      lendingPriceCents: 1500,
      notes: "Akku im Koffer",
      category: { name: "Waffen", isWeapon: true },
      quantities: { inStock: 3, internal: 0, reserved: 0, deducted: 0, total: 3 },
      archived: false,
    });
    const { auth } = await createMember(db, ["KASSENWART"]);
    expect(await list(auth)).toEqual([created]);
    const detail = await app().request(`${ITEMS}/${created.id}`, { headers: auth });
    expect(await detail.json()).toEqual(created);
  });

  it("orders by category, then name; filters by category and searches name and item no.", async () => {
    const v = await vorstand();
    const masks = await categoryId(db, v, "Schutzausrüstung");
    await createItem(db, v, { categoryId: masks, itemNo: "S-1", name: "Maske", joule: null });
    await createItem(db, v, { itemNo: "G-02", name: "AK Mietwaffe" });
    await createItem(db, v, { itemNo: "G-01", name: "M4 Mietwaffe" });
    expect((await list(v)).map((i) => i.itemNo)).toEqual(["G-02", "G-01", "S-1"]);
    expect((await list(v, `?category=${masks}`)).map((i) => i.itemNo)).toEqual(["S-1"]);
    expect((await list(v, "?q=mask")).map((i) => i.itemNo)).toEqual(["S-1"]);
    expect((await list(v, "?q=g-0")).map((i) => i.itemNo)).toEqual(["G-02", "G-01"]);
    expect(await list(v, "?q=%25")).toEqual([]);
  });

  it("rejects a duplicate item no. ignoring case", async () => {
    const v = await vorstand();
    await createItem(db, v);
    const res = await app().request(ITEMS, post(await body(v, { itemNo: "g-01" }), v));
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("ITEM_NO_EXISTS");
  });

  it("allows joule only in weapon categories and refuses inactive categories", async () => {
    const v = await vorstand();
    const masks = await categoryId(db, v, "Schutzausrüstung");
    const res = await app().request(ITEMS, post(await body(v, { categoryId: masks }), v));
    expect(res.status).toBe(400);
    expect(await errorCode(res)).toBe("JOULE_NOT_ALLOWED");
    const item = await createItem(db, v);
    const move = await app().request(`${ITEMS}/${item.id}`, patch({ categoryId: masks }, v));
    expect(await errorCode(move)).toBe("JOULE_NOT_ALLOWED");
    const ok = await app().request(
      `${ITEMS}/${item.id}`,
      patch({ categoryId: masks, joule: null }, v),
    );
    expect(await ok.json()).toMatchObject({ joule: null, category: { name: "Schutzausrüstung" } });
    await app().request(`${CATEGORIES}/${masks}`, patch({ active: false }, v));
    const inactive = await app().request(
      ITEMS,
      post(await body(v, { categoryId: masks, itemNo: "S-9", joule: null }), v),
    );
    expect(await errorCode(inactive)).toBe("CATEGORY_INACTIVE");
  });

  it("validates fields", async () => {
    const v = await vorstand();
    for (const bad of [
      { itemNo: "x".repeat(21) },
      { name: "" },
      { joule: 100 },
      { valueCents: -1 },
      { lendingPriceCents: 10_000_000 },
      { quantity: 0 },
      { notes: "x".repeat(1001) },
    ]) {
      const res = await app().request(ITEMS, post(await body(v, bad), v));
      expect(res.status, JSON.stringify(bad)).toBe(400);
    }
  });

  it("edits fields; empty notes clear them", async () => {
    const v = await vorstand();
    const item = await createItem(db, v, { notes: "alt" });
    const res = await app().request(
      `${ITEMS}/${item.id}`,
      patch({ name: "M4 neu", itemNo: "G-10", valueCents: 30000, notes: "" }, v),
    );
    expect(await res.json()).toMatchObject({
      name: "M4 neu",
      itemNo: "G-10",
      valueCents: 30000,
      notes: null,
    });
  });

  it("moves units between In Stock and Internal and never below 0", async () => {
    const v = await vorstand();
    const item = await createItem(db, v, { quantity: 3 });
    const moved = await app().request(
      `${ITEMS}/${item.id}/move`,
      post({ from: "in_stock", to: "internal", quantity: 2 }, v),
    );
    expect(((await moved.json()) as Item).quantities).toMatchObject({
      inStock: 1,
      internal: 2,
      total: 3,
    });
    const tooMany = await app().request(
      `${ITEMS}/${item.id}/move`,
      post({ from: "internal", to: "in_stock", quantity: 3 }, v),
    );
    expect(tooMany.status).toBe(409);
    expect(await errorCode(tooMany)).toBe("NOT_ENOUGH_STOCK");
    const same = await app().request(
      `${ITEMS}/${item.id}/move`,
      post({ from: "internal", to: "internal", quantity: 1 }, v),
    );
    expect(same.status).toBe(400);
  });

  it("lets only one of two parallel moves take the last unit", async () => {
    const v = await vorstand();
    const item = await createItem(db, v);
    const move = () =>
      app().request(
        `${ITEMS}/${item.id}/move`,
        post({ from: "in_stock", to: "internal", quantity: 1 }, v),
      );
    const statuses = (await Promise.all([move(), move()])).map((r) => r.status).sort();
    expect(statuses).toEqual([200, 409]);
    const [row] = await db.select().from(inventoryItems).where(eq(inventoryItems.id, item.id));
    expect(row).toMatchObject({ qtyInStock: 0, qtyInternal: 1 });
  });

  it("adds and writes off units; at least one unit stays", async () => {
    const v = await vorstand();
    const item = await createItem(db, v, { quantity: 2 });
    const added = await app().request(`${ITEMS}/${item.id}/adjust`, post({ inStockDelta: 3 }, v));
    expect(((await added.json()) as Item).quantities.total).toBe(5);
    const tooMany = await app().request(
      `${ITEMS}/${item.id}/adjust`,
      post({ inStockDelta: -6 }, v),
    );
    expect(await errorCode(tooMany)).toBe("NOT_ENOUGH_STOCK");
    const all = await app().request(`${ITEMS}/${item.id}/adjust`, post({ inStockDelta: -5 }, v));
    expect(await errorCode(all)).toBe("NOT_ENOUGH_STOCK");
    const zero = await app().request(`${ITEMS}/${item.id}/adjust`, post({ inStockDelta: 0 }, v));
    expect(zero.status).toBe(400);
  });

  it("archives items: hidden from members, listed for the Vorstand with ?archived=true", async () => {
    const v = await vorstand();
    const item = await createItem(db, v);
    const res = await app().request(`${ITEMS}/${item.id}`, patch({ archived: true }, v));
    expect(await res.json()).toMatchObject({ archived: true });
    const { auth } = await createMember(db);
    expect(await list(auth)).toEqual([]);
    expect((await app().request(`${ITEMS}/${item.id}`, { headers: auth })).status).toBe(404);
    expect((await app().request(`${ITEMS}?archived=true`, { headers: auth })).status).toBe(403);
    expect(await list(v)).toEqual([]);
    expect((await list(v, "?archived=true")).map((i) => i.archived)).toEqual([true]);
    const again = await app().request(`${ITEMS}/${item.id}`, patch({ archived: true }, v));
    expect(again.status).toBe(200);
    const back = await app().request(`${ITEMS}/${item.id}`, patch({ archived: false }, v));
    expect(await back.json()).toMatchObject({ archived: false });
  });

  it("deletes an unused item, but not one that was reserved or handed out", async () => {
    const v = await vorstand();
    const unused = await createItem(db, v);
    expect((await app().request(`${ITEMS}/${unused.id}`, del(v))).status).toBe(204);
    expect((await app().request(`${ITEMS}/${unused.id}`, del(v))).status).toBe(404);
    const used = await createItem(db, v, { itemNo: "G-02" });
    await db.update(inventoryItems).set({ qtyReserved: 1 }).where(eq(inventoryItems.id, used.id));
    const res = await app().request(`${ITEMS}/${used.id}`, del(v));
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("ITEM_IN_USE");
  });

  it("does not let members change items", async () => {
    const v = await vorstand();
    const item = await createItem(db, v);
    const { auth } = await createMember(db, ["KASSENWART"]);
    expect((await app().request(`${ITEMS}/${item.id}`, patch({ name: "x" }, auth))).status).toBe(
      403,
    );
    expect(
      (
        await app().request(
          `${ITEMS}/${item.id}/move`,
          post({ from: "in_stock", to: "internal", quantity: 1 }, auth),
        )
      ).status,
    ).toBe(403);
    expect((await app().request(`${ITEMS}/${item.id}`, del(auth))).status).toBe(403);
  });
});

async function body(auth: Record<string, string>, overrides: Record<string, unknown>) {
  return {
    categoryId: await categoryId(db, auth, "Waffen"),
    itemNo: "G-01",
    name: "M4 Mietwaffe",
    joule: 1.14,
    valueCents: 25000,
    quantity: 1,
    ...overrides,
  };
}
