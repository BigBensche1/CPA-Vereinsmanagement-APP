import { describe, expect, it } from "vitest";
import { json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import {
  BOOKINGS,
  type Booking,
  SUMMARY,
  type Summary,
  financeCategoryId,
  kassenwart,
  patch,
  vorstand,
} from "./helpers.js";

const db = useTestDb();
// 13.12.2026, 20:00 Vienna
const NOW = new Date("2026-12-13T19:00:00Z");
const app = () => testApp(db, () => NOW);

async function book(auth: Record<string, string>, body: Record<string, unknown>) {
  const res = await app().request(BOOKINGS, json({ bookedOn: "2026-12-01", ...body }, auth));
  return { status: res.status, body: (await res.json()) as Booking & { error?: { code: string } } };
}
async function getSummary(auth: Record<string, string>, query = "") {
  return (await (await app().request(`${SUMMARY}${query}`, { headers: auth })).json()) as Summary;
}
async function list(auth: Record<string, string>, query = "") {
  return (await (
    await app().request(`${BOOKINGS}${query}`, { headers: auth })
  ).json()) as Booking[];
}
const cancel = (id: string, auth: Record<string, string>) =>
  app().request(`${BOOKINGS}/${id}/cancel`, { method: "POST", headers: auth });

describe("finance bookings", () => {
  it("starts both accounts at 0 €", async () => {
    expect(await getSummary(await kassenwart(db))).toEqual({
      balances: { VEREINSKONTO: 0, BARKASSE: 0 },
      incomeCents: 0,
      expenseCents: 0,
    });
  });

  it("computes balances from opening, income, expense and transfer", async () => {
    const k = await kassenwart(db);
    const spende = await financeCategoryId(db, k, "INCOME", "Spende");
    const miete = await financeCategoryId(db, k, "EXPENSE", "Spielfeldmiete");
    expect(
      (await book(k, { kind: "OPENING", account: "VEREINSKONTO", amountCents: 100_000 })).status,
    ).toBe(201);
    await book(k, { kind: "OPENING", account: "BARKASSE", amountCents: 5_000 });
    await book(k, { kind: "INCOME", account: "BARKASSE", amountCents: 2_500, categoryId: spende });
    await book(k, {
      kind: "EXPENSE",
      account: "VEREINSKONTO",
      amountCents: 30_000,
      categoryId: miete,
    });
    const transfer = await book(k, {
      kind: "TRANSFER",
      account: "BARKASSE",
      toAccount: "VEREINSKONTO",
      amountCents: 4_000,
    });
    expect(transfer.body).toMatchObject({
      kind: "TRANSFER",
      toAccount: "VEREINSKONTO",
      categoryId: null,
    });
    const s = await getSummary(k);
    expect(s.balances).toEqual({ VEREINSKONTO: 74_000, BARKASSE: 3_500 });
    // Transfers and opening balances are neither income nor expense.
    expect(s).toMatchObject({ incomeCents: 2_500, expenseCents: 30_000 });
  });

  it("allows a negative balance", async () => {
    const k = await kassenwart(db);
    const miete = await financeCategoryId(db, k, "EXPENSE", "Spielfeldmiete");
    await book(k, {
      kind: "EXPENSE",
      account: "VEREINSKONTO",
      amountCents: 1_234,
      categoryId: miete,
    });
    expect((await getSummary(k)).balances.VEREINSKONTO).toBe(-1_234);
  });

  it("returns the booking with category and booker name", async () => {
    const k = await kassenwart(db);
    const spende = await financeCategoryId(db, k, "INCOME", "Spende");
    const { status, body } = await book(k, {
      kind: "INCOME",
      account: "BARKASSE",
      amountCents: 1_000,
      categoryId: spende,
      note: "  Danke Max  ",
    });
    expect(status).toBe(201);
    expect(body).toMatchObject({
      categoryName: "Spende",
      note: "Danke Max",
      bookedOn: "2026-12-01",
      createdByName: expect.any(String),
      cancelledAt: null,
    });
  });

  it("refuses future dates but allows today in Vienna", async () => {
    const k = await kassenwart(db);
    const future = await book(k, {
      kind: "OPENING",
      account: "BARKASSE",
      amountCents: 1,
      bookedOn: "2026-12-14",
    });
    expect(future.status).toBe(400);
    expect(future.body.error?.code).toBe("FUTURE_DATE");
    expect(
      (
        await book(k, {
          kind: "OPENING",
          account: "BARKASSE",
          amountCents: 1,
          bookedOn: "2026-12-13",
        })
      ).status,
    ).toBe(201);
  });

  it("validates kind-specific fields and amounts", async () => {
    const k = await kassenwart(db);
    const spende = await financeCategoryId(db, k, "INCOME", "Spende");
    for (const body of [
      { kind: "INCOME", account: "BARKASSE", amountCents: 100 }, // no category
      { kind: "TRANSFER", account: "BARKASSE", amountCents: 100 }, // no target
      { kind: "TRANSFER", account: "BARKASSE", toAccount: "BARKASSE", amountCents: 100 },
      { kind: "OPENING", account: "SPARBUCH", amountCents: 100 },
      { kind: "INCOME", account: "BARKASSE", amountCents: 0, categoryId: spende },
      { kind: "INCOME", account: "BARKASSE", amountCents: 100_000_000, categoryId: spende },
      { kind: "INCOME", account: "BARKASSE", amountCents: 1.5, categoryId: spende },
      { kind: "OPENING", account: "BARKASSE", amountCents: 100, bookedOn: "2026-02-30" },
      { kind: "OPENING", account: "BARKASSE", amountCents: 100, note: "x".repeat(501) },
    ]) {
      expect((await book(k, body)).status, JSON.stringify(body)).toBe(400);
    }
  });

  it("refuses a category of the wrong type or an inactive one", async () => {
    const k = await kassenwart(db);
    const miete = await financeCategoryId(db, k, "EXPENSE", "Spielfeldmiete");
    const spende = await financeCategoryId(db, k, "INCOME", "Spende");
    const wrong = await book(k, {
      kind: "INCOME",
      account: "BARKASSE",
      amountCents: 100,
      categoryId: miete,
    });
    expect(wrong.body.error?.code).toBe("CATEGORY_WRONG_TYPE");
    await app().request(`/api/v1/finances/categories/${spende}`, patch({ active: false }, k));
    const inactive = await book(k, {
      kind: "INCOME",
      account: "BARKASSE",
      amountCents: 100,
      categoryId: spende,
    });
    expect(inactive.body.error?.code).toBe("CATEGORY_INACTIVE");
    const missing = await book(k, {
      kind: "INCOME",
      account: "BARKASSE",
      amountCents: 100,
      categoryId: "00000000-0000-4000-8000-000000000000",
    });
    expect(missing.status).toBe(404);
  });

  it("cancels a booking: it stays listed with who/when and stops counting", async () => {
    const k = await kassenwart(db);
    const { body } = await book(k, { kind: "OPENING", account: "BARKASSE", amountCents: 7_000 });
    const res = await cancel(body.id, k);
    expect(res.status).toBe(200);
    expect(await res.json()).toMatchObject({
      cancelledAt: NOW.toISOString(),
      cancelledByName: expect.any(String),
    });
    expect((await getSummary(k)).balances.BARKASSE).toBe(0);
    expect((await list(k)).map((b) => b.id)).toEqual([body.id]);
    const again = await cancel(body.id, k);
    expect(again.status).toBe(409);
    expect(((await again.json()) as { error: { code: string } }).error.code).toBe(
      "ALREADY_CANCELLED",
    );
    expect((await cancel("00000000-0000-4000-8000-000000000000", k)).status).toBe(404);
  });

  it("lists newest first and filters by account, kind, category and month with sums", async () => {
    const k = await kassenwart(db);
    const spende = await financeCategoryId(db, k, "INCOME", "Spende");
    const beitrag = await financeCategoryId(db, k, "INCOME", "Mitgliedsbeitrag");
    const miete = await financeCategoryId(db, k, "EXPENSE", "Spielfeldmiete");
    const a = await book(k, {
      kind: "INCOME",
      account: "BARKASSE",
      amountCents: 100,
      categoryId: spende,
      bookedOn: "2026-11-20",
    });
    const b = await book(k, {
      kind: "INCOME",
      account: "VEREINSKONTO",
      amountCents: 200,
      categoryId: beitrag,
      bookedOn: "2026-12-02",
    });
    const c = await book(k, {
      kind: "EXPENSE",
      account: "BARKASSE",
      amountCents: 50,
      categoryId: miete,
      bookedOn: "2026-12-05",
    });
    const t = await book(k, {
      kind: "TRANSFER",
      account: "VEREINSKONTO",
      toAccount: "BARKASSE",
      amountCents: 70,
      bookedOn: "2026-12-03",
    });
    expect((await list(k)).map((x) => x.id)).toEqual([c.body.id, t.body.id, b.body.id, a.body.id]);
    // Account filter matches both sides of a transfer.
    expect((await list(k, "?account=BARKASSE")).map((x) => x.id)).toEqual([
      c.body.id,
      t.body.id,
      a.body.id,
    ]);
    expect((await list(k, "?kind=INCOME&month=2026-12")).map((x) => x.id)).toEqual([b.body.id]);
    expect((await list(k, `?categoryId=${spende}`)).map((x) => x.id)).toEqual([a.body.id]);
    expect(await getSummary(k, "?month=2026-12")).toMatchObject({
      incomeCents: 200,
      expenseCents: 50,
    });
    expect(await getSummary(k, "?account=BARKASSE")).toMatchObject({
      incomeCents: 100,
      expenseCents: 50,
    });
    // Balances ignore the filter.
    expect((await getSummary(k, "?month=2026-11")).balances).toEqual({
      VEREINSKONTO: 130,
      BARKASSE: 120,
    });
    expect((await app().request(`${BOOKINGS}?month=2026-13`, { headers: k })).status).toBe(400);
  });

  it("lets the Vorstand read but not book or cancel", async () => {
    const k = await kassenwart(db);
    const v = await vorstand(db);
    const { body } = await book(k, { kind: "OPENING", account: "BARKASSE", amountCents: 1_000 });
    expect((await list(v)).length).toBe(1);
    expect((await getSummary(v)).balances.BARKASSE).toBe(1_000);
    expect((await book(v, { kind: "OPENING", account: "BARKASSE", amountCents: 1 })).status).toBe(
      403,
    );
    expect((await cancel(body.id, v)).status).toBe(403);
  });
});
