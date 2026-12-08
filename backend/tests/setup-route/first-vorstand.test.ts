import { describe, expect, it } from "vitest";
import { createMember, json, TEST_JWT_SECRET, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();
const URL = "/api/v1/setup/first-vorstand";
const body = { email: "vorstand@cpa.example", name: "Erster Vorstand" };

describe("POST /setup/first-vorstand", () => {
  it("creates the first Vorstand and returns a code that can be redeemed", async () => {
    const res = await testApp(db).request(URL, json(body, { "X-Setup-Secret": TEST_JWT_SECRET }));
    expect(res.status).toBe(201);
    const { code } = (await res.json()) as { code: string };

    const redeem = await testApp(db).request(
      "/api/v1/auth/redeem",
      json({ code, email: body.email, password: "ein-sicheres-passwort" }),
    );
    expect(redeem.status).toBe(200);
    const me = await testApp(db).request("/api/v1/me", {
      headers: {
        Authorization: `Bearer ${((await redeem.json()) as { accessToken: string }).accessToken}`,
      },
    });
    expect(((await me.json()) as { roles: string[] }).roles).toContain("VORSTAND");
  });

  it("rejects a missing or wrong secret", async () => {
    for (const headers of [{}, { "X-Setup-Secret": "wrong" }] as Record<string, string>[]) {
      const res = await testApp(db).request(URL, json(body, headers));
      expect(res.status).toBe(403);
    }
  });

  it("refuses once any member exists", async () => {
    await createMember(db);
    const res = await testApp(db).request(URL, json(body, { "X-Setup-Secret": TEST_JWT_SECRET }));
    expect(res.status).toBe(409);
    expect(((await res.json()) as { error: { code: string } }).error.code).toBe("ALREADY_SET_UP");
  });
});
