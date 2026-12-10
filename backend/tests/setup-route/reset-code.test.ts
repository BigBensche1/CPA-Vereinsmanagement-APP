import { describe, expect, it } from "vitest";
import { createMember, json, TEST_JWT_SECRET, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();
const URL = "/api/v1/setup/reset-code";
const secret = { "X-Setup-Secret": TEST_JWT_SECRET };

describe("POST /setup/reset-code", () => {
  it("returns a reset code that lets the member set a new password", async () => {
    const { member } = await createMember(db, ["VORSTAND"]);
    const res = await testApp(db).request(URL, json({ email: member.email }, secret));
    expect(res.status).toBe(201);
    const { code } = (await res.json()) as { code: string };

    const redeem = await testApp(db).request(
      "/api/v1/auth/redeem",
      json({ code, email: member.email, password: "ein-neues-passwort" }),
    );
    expect(redeem.status).toBe(200);
    const login = await testApp(db).request(
      "/api/v1/auth/login",
      json({ email: member.email, password: "ein-neues-passwort" }),
    );
    expect(login.status).toBe(200);
  });

  it("rejects a missing or wrong secret", async () => {
    const { member } = await createMember(db);
    for (const headers of [{}, { "X-Setup-Secret": "wrong" }] as Record<string, string>[]) {
      const res = await testApp(db).request(URL, json({ email: member.email }, headers));
      expect(res.status).toBe(403);
    }
  });

  it("answers 404 for an unknown email", async () => {
    const res = await testApp(db).request(URL, json({ email: "niemand@cpa.example" }, secret));
    expect(res.status).toBe(404);
  });
});
