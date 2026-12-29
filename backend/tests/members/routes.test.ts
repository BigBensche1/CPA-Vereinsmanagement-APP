import { and, eq, isNull } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { hashCode } from "../../src/auth/codes.js";
import { hashToken } from "../../src/auth/tokens.js";
import { accessCodes, members, refreshTokens } from "../../src/db/schema.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();

function call(method: string, path: string, auth: Record<string, string>, body?: unknown) {
  return testApp(db).request(`/api/v1/members${path}`, {
    method,
    headers: { ...auth, "Content-Type": "application/json" },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });
}

describe("member management (Vorstand)", () => {
  it("lists members with roles and status, sorted by name", async () => {
    const vorstand = await createMember(db, ["VORSTAND"], { displayName: "Zora" });
    await createMember(db, ["KASSENWART"], { displayName: "Anton" });
    const res = await call("GET", "", vorstand.auth);
    expect(res.status).toBe(200);
    const list = await res.json();
    expect(list.map((m: { displayName: string }) => m.displayName)).toEqual(["Anton", "Zora"]);
    expect(list[0]).toMatchObject({ status: "active" });
    expect([...list[0].roles].sort()).toEqual(["KASSENWART", "MITGLIED"]);
    expect(list[0]).not.toHaveProperty("passwordHash");
  });

  it("invites a member and returns the code once; the code works for redeem", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const res = await call("POST", "", vorstand.auth, {
      email: "neu@cpa.example",
      displayName: "Neu",
      roles: ["KASSENWART"],
    });
    expect(res.status).toBe(201);
    const { id, code, expiresAt } = await res.json();
    expect(code).toMatch(/^[A-Z2-9]{8}$/);
    expect(new Date(expiresAt).getTime()).toBeGreaterThan(Date.now());

    const [stored] = await db.select().from(accessCodes).where(eq(accessCodes.memberId, id));
    expect(stored?.createdBy).toBe(vorstand.member.id);

    const redeem = await testApp(db).request(
      "/api/v1/auth/redeem",
      json({ code, email: "neu@cpa.example", password: "langes-passwort" }),
    );
    expect(redeem.status).toBe(200);
  });

  it("refuses a duplicate email with 409", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const body = { email: vorstand.member.email.toUpperCase(), displayName: "X" };
    const res = await call("POST", "", vorstand.auth, body);
    expect(res.status).toBe(409);
    expect(await res.json()).toMatchObject({ error: { code: "EMAIL_TAKEN" } });
  });

  it("rejects MITGLIED or unknown roles in the input", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const res = await call("POST", "", vorstand.auth, {
      email: "a@cpa.example",
      displayName: "A",
      roles: ["ADMIN"],
    });
    expect(res.status).toBe(400);
  });

  it("replaces roles but always keeps MITGLIED", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const other = await createMember(db, ["KASSENWART"]);
    const res = await call("PUT", `/${other.member.id}/roles`, vorstand.auth, {
      roles: ["VORSTAND"],
    });
    expect(res.status).toBe(200);
    expect([...(await res.json()).roles].sort()).toEqual(["MITGLIED", "VORSTAND"]);
  });

  it("refuses to remove the role of the last active Vorstand (also themselves)", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const res = await call("PUT", `/${vorstand.member.id}/roles`, vorstand.auth, { roles: [] });
    expect(res.status).toBe(409);
    expect(await res.json()).toMatchObject({ error: { code: "LAST_VORSTAND" } });
  });

  it("allows it when another active Vorstand exists, but not a deactivated one", async () => {
    const a = await createMember(db, ["VORSTAND"]);
    const b = await createMember(db, ["VORSTAND"], { status: "deactivated" });
    expect((await call("PUT", `/${a.member.id}/roles`, a.auth, { roles: [] })).status).toBe(409);

    await db.update(members).set({ status: "active" }).where(eq(members.id, b.member.id));
    expect((await call("PUT", `/${a.member.id}/roles`, a.auth, { roles: [] })).status).toBe(200);
  });

  it("deactivates: login blocked at once, sessions revoked; refuses the last Vorstand", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const other = await createMember(db);
    await db.insert(refreshTokens).values({
      memberId: other.member.id,
      tokenHash: hashToken("session"),
      expiresAt: new Date(Date.now() + 1e9),
    });

    const res = await call("PUT", `/${other.member.id}/status`, vorstand.auth, {
      status: "deactivated",
    });
    expect(await res.json()).toEqual({ status: "deactivated" });
    expect((await testApp(db).request("/api/v1/me", { headers: other.auth })).status).toBe(401);
    const open = await db
      .select()
      .from(refreshTokens)
      .where(and(eq(refreshTokens.memberId, other.member.id), isNull(refreshTokens.revokedAt)));
    expect(open).toHaveLength(0);

    const self = await call("PUT", `/${vorstand.member.id}/status`, vorstand.auth, {
      status: "deactivated",
    });
    expect(self.status).toBe(409);
  });

  it("reactivates to active, or to invited when no password was ever set", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const withPw = await createMember(db, [], { status: "deactivated", passwordHash: "x" });
    const noPw = await createMember(db, [], { status: "deactivated" });
    const a = await call("PUT", `/${withPw.member.id}/status`, vorstand.auth, { status: "active" });
    const b = await call("PUT", `/${noPw.member.id}/status`, vorstand.auth, { status: "active" });
    expect(await a.json()).toEqual({ status: "active" });
    expect(await b.json()).toEqual({ status: "invited" });
  });

  it("creates a reset code that replaces earlier unused codes", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const other = await createMember(db);
    const first = await (
      await call("POST", `/${other.member.id}/reset-code`, vorstand.auth)
    ).json();
    const second = await call("POST", `/${other.member.id}/reset-code`, vorstand.auth);
    expect(second.status).toBe(201);
    const { code } = await second.json();

    const [old] = await db
      .select()
      .from(accessCodes)
      .where(eq(accessCodes.codeHash, hashCode(first.code)));
    expect(old?.usedAt).not.toBeNull();

    const redeem = await testApp(db).request(
      "/api/v1/auth/redeem",
      json({ code, email: other.member.email, password: "neues-passwort-9" }),
    );
    expect(redeem.status).toBe(200);
  });

  it("refuses a reset code for deactivated members", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const other = await createMember(db, [], { status: "deactivated" });
    const res = await call("POST", `/${other.member.id}/reset-code`, vorstand.auth);
    expect(res.status).toBe(409);
  });

  it("answers 404 for an unknown member and 400 for a malformed id", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const unknown = "00000000-0000-4000-8000-000000000000";
    expect((await call("PUT", `/${unknown}/roles`, vorstand.auth, { roles: [] })).status).toBe(404);
    expect((await call("PUT", "/nope/roles", vorstand.auth, { roles: [] })).status).toBe(400);
  });
});

describe("Angeworben von (SPEC-token-points)", () => {
  it("sets the recruiter on invite and lists it", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const { member: recruiter } = await createMember(db);
    const res = await call("POST", "", vorstand.auth, {
      email: "neu@cpa.example",
      displayName: "Neu",
      recruitedBy: recruiter.id,
    });
    expect(res.status).toBe(201);
    const { id } = (await res.json()) as { id: string };
    const list = (await (await call("GET", "", vorstand.auth)).json()) as {
      id: string;
      recruitedBy: string | null;
    }[];
    expect(list.find((m) => m.id === id)?.recruitedBy).toBe(recruiter.id);
    expect(list.find((m) => m.id === recruiter.id)?.recruitedBy).toBeNull();
  });

  it("refuses guests on either side, unknown and self recruiters", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const { member: guest } = await createMember(db, ["GAST"]);
    const { member: m } = await createMember(db);
    const invite = (body: object) =>
      call("POST", "", vorstand.auth, {
        email: `x${Math.random()}@cpa.example`,
        displayName: "X",
        ...body,
      });
    expect((await invite({ recruitedBy: guest.id })).status).toBe(400);
    expect((await invite({ recruitedBy: m.id, roles: ["GAST"] })).status).toBe(400);
    expect((await invite({ recruitedBy: "00000000-0000-4000-8000-000000000000" })).status).toBe(
      400,
    );
    const set = (id: string, recruitedBy: string | null) =>
      call("PUT", `/${id}/recruiter`, vorstand.auth, { recruitedBy });
    expect((await set(m.id, m.id)).status).toBe(400);
    expect((await set(guest.id, m.id)).status).toBe(400);
    expect((await set(m.id, guest.id)).status).toBe(400);
    expect((await set("00000000-0000-4000-8000-000000000000", null)).status).toBe(404);
  });

  it("changes and clears the recruiter; the points move with it", async () => {
    const vorstand = await createMember(db, ["VORSTAND"]);
    const { member: a, auth: authA } = await createMember(db);
    const { member: b } = await createMember(db);
    const { member: recruit } = await createMember(db, [], { recruitedBy: a.id });
    const nextFor = async (auth: Record<string, string>) =>
      (
        (await (await testApp(db).request("/api/v1/tokens", { headers: auth })).json()) as {
          pointsToNextToken: number;
        }
      ).pointsToNextToken;
    expect(await nextFor(authA)).toBe(5);

    const res = await call("PUT", `/${recruit.id}/recruiter`, vorstand.auth, { recruitedBy: b.id });
    expect(await res.json()).toEqual({ recruitedBy: b.id });
    expect(await nextFor(authA)).toBe(10);
    await call("PUT", `/${recruit.id}/recruiter`, vorstand.auth, { recruitedBy: null });
    const [row] = await db.select().from(members).where(eq(members.id, recruit.id));
    expect(row?.recruitedBy).toBeNull();

    // An empty body clears it too.
    await call("PUT", `/${recruit.id}/recruiter`, vorstand.auth, { recruitedBy: a.id });
    expect((await call("PUT", `/${recruit.id}/recruiter`, vorstand.auth, {})).status).toBe(200);
    const [cleared] = await db.select().from(members).where(eq(members.id, recruit.id));
    expect(cleared?.recruitedBy).toBeNull();
  });
});
