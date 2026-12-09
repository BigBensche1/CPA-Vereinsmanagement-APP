import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { signAccessToken } from "../src/auth/tokens.js";
import { memberRoles, members } from "../src/db/schema.js";
import { permissionsFor, type Role } from "../src/permissions.js";
import { createMember, TEST_JWT_SECRET, testApp } from "./helpers/app.js";
import { useTestDb } from "./helpers/db.js";

const db = useTestDb();

const COMBINATIONS: Role[][] = [[], ["KASSENWART"], ["VORSTAND"], ["KASSENWART", "VORSTAND"]];

describe("GET /api/v1/me", () => {
  for (const extra of COMBINATIONS) {
    const label = ["MITGLIED", ...extra].join(" + ");
    it(`returns profile, roles and permissions for ${label}`, async () => {
      const { member, auth } = await createMember(db, extra);
      const res = await testApp(db).request("/api/v1/me", { headers: auth });
      expect(res.status).toBe(200);
      const body = await res.json();
      expect(body).toMatchObject({
        id: member.id,
        email: member.email,
        displayName: member.displayName,
      });
      expect([...body.roles].sort()).toEqual(["MITGLIED", ...extra].sort());
      expect(body.permissions).toEqual(permissionsFor(["MITGLIED", ...extra]));
      expect(body.tokenBalance).toBe(0);
    });
  }

  it("reflects a role change on the very next request with the same token", async () => {
    const { member, auth } = await createMember(db);
    const app = testApp(db);
    expect(
      (await (await app.request("/api/v1/me", { headers: auth })).json()).permissions,
    ).not.toContain("finance.write");
    await db.insert(memberRoles).values({ memberId: member.id, role: "KASSENWART" });
    expect(
      (await (await app.request("/api/v1/me", { headers: auth })).json()).permissions,
    ).toContain("finance.write");
  });

  it("refuses a deactivated member even with a still-valid token", async () => {
    const { member, auth } = await createMember(db);
    await db.update(members).set({ status: "deactivated" }).where(eq(members.id, member.id));
    const res = await testApp(db).request("/api/v1/me", { headers: auth });
    expect(res.status).toBe(401);
    expect(await res.json()).toMatchObject({ error: { code: "UNAUTHENTICATED" } });
  });

  it("refuses missing, malformed, foreign-signed and expired tokens", async () => {
    const { member } = await createMember(db);
    const app = testApp(db);
    const expired = await signAccessToken(
      member.id,
      TEST_JWT_SECRET,
      new Date(Date.now() - 16 * 60 * 1000),
    );
    const foreign = await signAccessToken(
      member.id,
      "another-secret-another-secret-123",
      new Date(),
    );
    const cases: Record<string, string>[] = [
      {},
      { Authorization: "Bearer nonsense" },
      { Authorization: `Bearer ${foreign}` },
      { Authorization: `Bearer ${expired}` },
      { Authorization: "Basic abc" },
    ];
    for (const headers of cases) {
      expect((await app.request("/api/v1/me", { headers })).status).toBe(401);
    }
  });
});

describe("PATCH /api/v1/me", () => {
  const PASSWORD = "altes-passwort-1";

  async function withPassword() {
    const { hash } = await import("@node-rs/argon2");
    return createMember(db, [], { passwordHash: await hash(PASSWORD) });
  }

  function patch(auth: Record<string, string>, body: unknown) {
    return testApp(db).request("/api/v1/me", {
      method: "PATCH",
      headers: { ...auth, "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
  }

  it("changes the display name", async () => {
    const { member, auth } = await withPassword();
    const res = await patch(auth, { displayName: "  Neuer Name " });
    expect(await res.json()).toEqual({ displayName: "Neuer Name" });
    const [row] = await db.select().from(members).where(eq(members.id, member.id));
    expect(row?.displayName).toBe("Neuer Name");
  });

  it("changes the password with the right current password, ends other sessions, keeps this one", async () => {
    const { member, auth } = await withPassword();
    const { refreshTokens } = await import("../src/db/schema.js");
    const { hashToken } = await import("../src/auth/tokens.js");
    await db.insert(refreshTokens).values({
      memberId: member.id,
      tokenHash: hashToken("other-device"),
      expiresAt: new Date(Date.now() + 1e9),
    });

    const res = await patch(auth, { currentPassword: PASSWORD, newPassword: "neues-passwort-2" });
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.tokens.accessToken).toBeTypeOf("string");

    const app = testApp(db);
    const other = await app.request("/api/v1/auth/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken: "other-device" }),
    });
    expect(other.status).toBe(401);
    const mine = await app.request("/api/v1/auth/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken: body.tokens.refreshToken }),
    });
    expect(mine.status).toBe(200);

    const login = await app.request("/api/v1/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: member.email, password: "neues-passwort-2" }),
    });
    expect(login.status).toBe(200);
  });

  it("refuses a wrong current password, a missing one and a short new one", async () => {
    const { auth } = await withPassword();
    const wrong = await patch(auth, {
      currentPassword: "falsch-falsch",
      newPassword: "neues-passwort-2",
    });
    expect(wrong.status).toBe(400);
    expect(await wrong.json()).toMatchObject({ error: { code: "WRONG_PASSWORD" } });
    expect((await patch(auth, { newPassword: "neues-passwort-2" })).status).toBe(400);
    expect((await patch(auth, { currentPassword: PASSWORD, newPassword: "kurz" })).status).toBe(
      400,
    );
  });
});
