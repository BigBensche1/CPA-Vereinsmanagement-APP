import { describe, expect, it } from "vitest";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { book, logMinutes } from "./helpers.js";

const db = useTestDb();

type Auth = Record<string, string>;
const balanceOf = async (auth: Auth) =>
  (
    (await (await testApp(db).request("/api/v1/tokens", { headers: auth })).json()) as {
      balance: number;
    }
  ).balance;
const post = (path: string, auth: Auth, body?: unknown) =>
  testApp(db).request(
    `/api/v1/tokens${path}`,
    body === undefined ? { method: "POST", headers: auth } : json(body, auth),
  );

describe("POST /tokens/members/:id/bookings", () => {
  it("lets Vorstand and Kassenwart book a spend that lowers the balance", async () => {
    const { member, auth } = await createMember(db);
    await logMinutes(db, member.id, 900); // 5 tokens
    for (const role of ["VORSTAND", "KASSENWART"] as const) {
      const { auth: booker } = await createMember(db, [role]);
      const res = await post(`/members/${member.id}/bookings`, booker, {
        kind: "spend",
        amount: 2,
        reason: "Leihgebühr Spieltag",
      });
      expect(res.status).toBe(201);
    }
    expect(await balanceOf(auth)).toBe(1);
  });

  it("rejects a spend or negative correction larger than the balance", async () => {
    const { member } = await createMember(db);
    const { auth: vorstand } = await createMember(db, ["VORSTAND"]);
    await logMinutes(db, member.id, 360); // 2 tokens
    for (const body of [
      { kind: "spend", amount: 3, reason: "x" },
      { kind: "correction", amount: -3, reason: "x" },
    ]) {
      const res = await post(`/members/${member.id}/bookings`, vorstand, body);
      expect(res.status).toBe(409);
      expect(((await res.json()) as { error: { code: string } }).error.code).toBe(
        "INSUFFICIENT_TOKENS",
      );
    }
    expect(
      (
        await post(`/members/${member.id}/bookings`, vorstand, {
          kind: "spend",
          amount: 2,
          reason: "x",
        })
      ).status,
    ).toBe(201);
  });

  it("can't be overdrawn by two spends at the same time", async () => {
    const { member, auth } = await createMember(db);
    const { auth: vorstand } = await createMember(db, ["VORSTAND"]);
    await logMinutes(db, member.id, 540); // 3 tokens
    const spend = () =>
      post(`/members/${member.id}/bookings`, vorstand, { kind: "spend", amount: 2, reason: "x" });
    const statuses = (await Promise.all([spend(), spend()])).map((r) => r.status).sort();
    expect(statuses).toEqual([201, 409]);
    expect(await balanceOf(auth)).toBe(1);
  });

  it("allows bonus and corrections only for the Vorstand", async () => {
    const { member, auth } = await createMember(db);
    const { auth: kassenwart } = await createMember(db, ["KASSENWART"]);
    const { auth: vorstand } = await createMember(db, ["VORSTAND"]);
    const bonus = { kind: "bonus", amount: 4, reason: "Helfer des Jahres" };
    const correction = { kind: "correction", amount: -1, reason: "Tippfehler" };
    expect((await post(`/members/${member.id}/bookings`, kassenwart, bonus)).status).toBe(403);
    expect((await post(`/members/${member.id}/bookings`, kassenwart, correction)).status).toBe(403);
    expect((await post(`/members/${member.id}/bookings`, vorstand, bonus)).status).toBe(201);
    expect((await post(`/members/${member.id}/bookings`, vorstand, correction)).status).toBe(201);
    expect(await balanceOf(auth)).toBe(3);
  });

  it("validates amount and reason, and answers 404 for an unknown member", async () => {
    const { member } = await createMember(db);
    const { auth: vorstand } = await createMember(db, ["VORSTAND"]);
    for (const body of [
      { kind: "spend", amount: 0, reason: "x" },
      { kind: "spend", amount: -1, reason: "x" },
      { kind: "bonus", amount: 10_001, reason: "x" },
      { kind: "correction", amount: 0, reason: "x" },
      { kind: "bonus", amount: 1, reason: "  " },
      { kind: "gift", amount: 1, reason: "x" },
    ]) {
      expect((await post(`/members/${member.id}/bookings`, vorstand, body)).status).toBe(400);
    }
    const unknown = "00000000-0000-4000-8000-000000000000";
    expect(
      (
        await post(`/members/${unknown}/bookings`, vorstand, {
          kind: "bonus",
          amount: 1,
          reason: "x",
        })
      ).status,
    ).toBe(404);
  });
});

describe("POST /tokens/bookings/:id/cancel", () => {
  it("cancels a booking once; it no longer counts but stays in the history", async () => {
    const { member, auth } = await createMember(db);
    const { auth: kassenwart } = await createMember(db, ["KASSENWART"]);
    await logMinutes(db, member.id, 360);
    const spend = await book(db, member.id, "spend", -2);
    expect(await balanceOf(auth)).toBe(0);
    expect((await post(`/bookings/${spend.id}/cancel`, kassenwart)).status).toBe(204);
    expect(await balanceOf(auth)).toBe(2);
    const again = await post(`/bookings/${spend.id}/cancel`, kassenwart);
    expect(again.status).toBe(409);
    const own = (await (await testApp(db).request("/api/v1/tokens", { headers: auth })).json()) as {
      bookings: { cancelledAt: string | null; cancelledByName: string | null }[];
    };
    expect(own.bookings[0]?.cancelledAt).not.toBeNull();
    expect(own.bookings[0]?.cancelledByName).toBeTruthy();
  });

  it("lets only the Vorstand cancel a bonus; unknown booking → 404", async () => {
    const { member } = await createMember(db);
    const { auth: kassenwart } = await createMember(db, ["KASSENWART"]);
    const { auth: vorstand } = await createMember(db, ["VORSTAND"]);
    const bonus = await book(db, member.id, "bonus", 3);
    expect((await post(`/bookings/${bonus.id}/cancel`, kassenwart)).status).toBe(403);
    expect((await post(`/bookings/${bonus.id}/cancel`, vorstand)).status).toBe(204);
    const unknown = "00000000-0000-4000-8000-000000000000";
    expect((await post(`/bookings/${unknown}/cancel`, vorstand)).status).toBe(404);
  });
});

describe("GET /tokens/overview and /tokens/members/:id", () => {
  it("lists every member by balance with club totals, deactivated members included", async () => {
    const { member: a } = await createMember(db, [], { displayName: "Anna" });
    const { member: b } = await createMember(db, [], {
      displayName: "Bert",
      status: "deactivated",
    });
    const { auth: kassenwart } = await createMember(db, ["KASSENWART"], { displayName: "Kasse" });
    await logMinutes(db, a.id, 180);
    await logMinutes(db, b.id, 540);
    await book(db, b.id, "spend", -1);
    const res = await testApp(db).request("/api/v1/tokens/overview", { headers: kassenwart });
    expect(res.status).toBe(200);
    const body = (await res.json()) as {
      totals: { earned: number; spent: number; balance: number };
      members: { displayName: string; status: string; balance: number; earned: number }[];
    };
    expect(body.members.map((m) => [m.displayName, m.status, m.balance])).toEqual([
      ["Bert", "deactivated", 2],
      ["Anna", "active", 1],
      ["Kasse", "active", 0],
    ]);
    expect(body.totals).toEqual({ earned: 4, spent: 1, balance: 3 });
    expect(JSON.stringify(body)).not.toContain("Minutes");
  });

  it("shows a member's tokens; hours only for the Vorstand; unknown member → 404", async () => {
    const { member } = await createMember(db);
    const { auth: kassenwart } = await createMember(db, ["KASSENWART"]);
    const { auth: vorstand } = await createMember(db, ["VORSTAND"]);
    await logMinutes(db, member.id, 360);
    await book(db, member.id, "bonus", 1);
    const get = (auth: Auth, id = member.id) =>
      testApp(db).request(`/api/v1/tokens/members/${id}`, { headers: auth });

    const forKasse = (await (await get(kassenwart)).json()) as Record<string, unknown>;
    expect(forKasse).toMatchObject({ balance: 3, earned: 2, member: { id: member.id } });
    expect(forKasse).not.toHaveProperty("months");
    expect(forKasse).not.toHaveProperty("totalMinutes");

    const forVorstand = (await (await get(vorstand)).json()) as Record<string, unknown>;
    expect(forVorstand).toMatchObject({ balance: 3, totalMinutes: 360 });
    expect((forVorstand.bookings as unknown[]).length).toBe(1);

    expect((await get(vorstand, "00000000-0000-4000-8000-000000000000")).status).toBe(404);
  });
});
