import type { Db } from "../../src/db/client.js";
import { testApp } from "../helpers/app.js";

export const CATEGORIES = "/api/v1/inventory/categories";
export const ITEMS = "/api/v1/inventory/items";

export type Category = {
  id: string;
  name: string;
  isWeapon: boolean;
  sortOrder: number;
  active: boolean;
  inUse?: boolean;
};

export const inventoryApp = (db: Db) => testApp(db);

export const patch = (body: unknown, headers: Record<string, string>) => ({
  method: "PATCH",
  headers: { ...headers, "Content-Type": "application/json" },
  body: JSON.stringify(body),
});
export const del = (headers: Record<string, string>) => ({ method: "DELETE", headers });

export async function listCategories(db: Db, auth: Record<string, string>, all = false) {
  const res = await inventoryApp(db).request(`${CATEGORIES}${all ? "?all=true" : ""}`, {
    headers: auth,
  });
  return (await res.json()) as Category[];
}

export type Item = {
  id: string;
  itemNo: string;
  name: string;
  joule: number | null;
  valueCents: number;
  lendingPriceCents: number;
  notes: string | null;
  category: { id: string; name: string; isWeapon: boolean };
  quantities: {
    inStock: number;
    internal: number;
    reserved: number;
    deducted: number;
    total: number;
  };
  archived: boolean;
};

/** Seeded category id by name. */
export async function categoryId(db: Db, auth: Record<string, string>, name: string) {
  const found = (await listCategories(db, auth)).find((c) => c.name === name);
  if (!found) throw new Error(`no category ${name}`);
  return found.id;
}

export async function createItem(
  db: Db,
  auth: Record<string, string>,
  body: Record<string, unknown> = {},
) {
  const res = await inventoryApp(db).request(ITEMS, {
    method: "POST",
    headers: { ...auth, "Content-Type": "application/json" },
    body: JSON.stringify({
      categoryId: await categoryId(db, auth, "Waffen"),
      itemNo: "G-01",
      name: "M4 Mietwaffe",
      joule: 1.14,
      valueCents: 25000,
      lendingPriceCents: 1500,
      quantity: 1,
      ...body,
    }),
  });
  if (res.status !== 201) throw new Error(`createItem ${res.status}: ${await res.text()}`);
  return (await res.json()) as Item;
}

export const post = (body: unknown, headers: Record<string, string>) => ({
  method: "POST",
  headers: { ...headers, "Content-Type": "application/json" },
  body: JSON.stringify(body),
});
