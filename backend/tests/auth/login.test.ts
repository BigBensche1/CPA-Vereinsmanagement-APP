import { hash } from "@node-rs/argon2";
import { describe, expect, it } from "vitest";
import { LOCKOUT_WINDOW_MS } from "../../src/auth/login.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();
const PASSWORD = "richtiges-passwort";

async function memberWithPassword(status: "active" | "invited" | "deactivated" = "active") {
  return createMember(db, [], { passwordHash: await hash(PASSWORD), status });
}

function login(body: unknown, now?: () => Date) {
  return testApp(db, now).request("/api/v1/auth/login", json(body));
}

describe("POST /api/v1/auth/login", () => {
  it("returns tokens for the right password, with the email in any case", async () => {
    const { member } = await memberWithPassword();
    const res = await login({ email: member.email.toUpperCase(), password: PASSWORD });
    expect(res.status).toBe(200);
    const body = await res.json();
    const me = await testApp(db).request("/api/v1/me", {
      headers: { Authorization: `Bearer ${body.accessToken}` },
    });
    expect(me.status).toBe(200);
  });

  it("gives the same error for a wrong password and an unknown email", async () => {
    const { member } = await memberWithPassword();
    const wrong = await login({ email: member.email, password: "falsch-falsch" });
    const unknown = await login({ email: "niemand@cpa.example", password: PASSWORD });
    expect(wrong.status).toBe(401);
    expect(unknown.status).toBe(401);
    expect(await wrong.json()).toEqual(await unknown.json());
  });

  it("refuses invited and deactivated members", async () => {
    for (const status of ["invited", "deactivated"] as const) {
      const { member } = await memberWithPassword(status);
      expect((await login({ email: member.email, password: PASSWORD })).status).toBe(401);
    }
  });

  it("locks the email after 5 failures in 15 minutes, even for the right password", async () => {
    const { member } = await memberWithPassword();
    for (let i = 0; i < 5; i++) {
      expect((await login({ email: member.email, password: "falsch-falsch" })).status).toBe(401);
    }
    const locked = await login({ email: member.email, password: PASSWORD });
    expect(locked.status).toBe(429);
    expect(await locked.json()).toMatchObject({ error: { code: "TOO_MANY_ATTEMPTS" } });

    const later = () => new Date(Date.now() + LOCKOUT_WINDOW_MS + 1000);
    expect((await login({ email: member.email, password: PASSWORD }, later)).status).toBe(200);
  });

  it("doesn't lock after 4 failures", async () => {
    const { member } = await memberWithPassword();
    for (let i = 0; i < 4; i++) await login({ email: member.email, password: "falsch-falsch" });
    expect((await login({ email: member.email, password: PASSWORD })).status).toBe(200);
  });
});
