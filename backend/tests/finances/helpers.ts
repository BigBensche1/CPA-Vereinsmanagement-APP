import type { Db } from "../../src/db/client.js";
import { createMember, testApp } from "../helpers/app.js";

export const FIN_CATEGORIES = "/api/v1/finances/categories";

export type FinanceCategory = {
  id: string;
  type: "INCOME" | "EXPENSE";
  name: string;
  sortOrder: number;
  active: boolean;
  systemKey: string | null;
  inUse: boolean;
};

export const kassenwart = async (db: Db) => (await createMember(db, ["KASSENWART"])).auth;
export const vorstand = async (db: Db) => (await createMember(db, ["VORSTAND"])).auth;

export const patch = (body: unknown, headers: Record<string, string>) => ({
  method: "PATCH",
  headers: { ...headers, "Content-Type": "application/json" },
  body: JSON.stringify(body),
});
export const del = (headers: Record<string, string>) => ({ method: "DELETE", headers });

export async function listFinanceCategories(db: Db, auth: Record<string, string>, all = false) {
  const res = await testApp(db).request(`${FIN_CATEGORIES}${all ? "?all=true" : ""}`, {
    headers: auth,
  });
  return (await res.json()) as FinanceCategory[];
}

export async function financeCategoryId(
  db: Db,
  auth: Record<string, string>,
  type: "INCOME" | "EXPENSE",
  name: string,
) {
  const found = (await listFinanceCategories(db, auth, true)).find(
    (c) => c.type === type && c.name === name,
  );
  if (!found) throw new Error(`no finance category ${type} ${name}`);
  return found.id;
}

export const BOOKINGS = "/api/v1/finances/bookings";
export const SUMMARY = "/api/v1/finances/summary";

export type Booking = {
  id: string;
  kind: string;
  account: string;
  toAccount: string | null;
  amountCents: number;
  bookedOn: string;
  categoryId: string | null;
  categoryName: string | null;
  note: string | null;
  gameId: string | null;
  createdByName: string | null;
  cancelledAt: string | null;
  cancelledByName: string | null;
};

export type Summary = {
  balances: { VEREINSKONTO: number; BARKASSE: number };
  incomeCents: number;
  expenseCents: number;
};
