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
