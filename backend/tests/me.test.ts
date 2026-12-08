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
