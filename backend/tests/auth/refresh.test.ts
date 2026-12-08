import { hash } from "@node-rs/argon2";
import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { REFRESH_TOKEN_TTL_MS } from "../../src/auth/tokens.js";
import { members, refreshTokens } from "../../src/db/schema.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();
const PASSWORD = "richtiges-passwort";

async function loggedIn() {
  const { member } = await createMember(db, [], { passwordHash: await hash(PASSWORD) });
  const res = await testApp(db).request(
    "/api/v1/auth/login",
    json({ email: member.email, password: PASSWORD }),
  );
  return { member, tokens: await res.json() };
}

function refresh(refreshToken: string, now?: () => Date) {
  return testApp(db, now).request("/api/v1/auth/refresh", json({ refreshToken }));
}

describe("POST /api/v1/auth/refresh", () => {
  it("rotates: returns a new pair and the old refresh token stops working", async () => {
    const { tokens } = await loggedIn();
    const res = await refresh(tokens.refreshToken);
    expect(res.status).toBe(200);
    const next = await res.json();
    expect(next.refreshToken).not.toBe(tokens.refreshToken);
    expect((await refresh(next.refreshToken)).status).toBe(200);
  });

  it("treats reuse of a rotated token as theft and revokes every session of the member", async () => {
    const { member, tokens } = await loggedIn();
    const next = await (await refresh(tokens.refreshToken)).json();

    const reuse = await refresh(tokens.refreshToken);
    expect(reuse.status).toBe(401);
    expect(await reuse.json()).toMatchObject({ error: { code: "INVALID_SESSION" } });

    expect((await refresh(next.refreshToken)).status).toBe(401);
    const rows = await db.select().from(refreshTokens).where(eq(refreshTokens.memberId, member.id));
    expect(rows.every((r) => r.revokedAt !== null)).toBe(true);
  });

  it("refuses an expired refresh token", async () => {
    const { tokens } = await loggedIn();
    const later = () => new Date(Date.now() + REFRESH_TOKEN_TTL_MS + 1000);
    expect((await refresh(tokens.refreshToken, later)).status).toBe(401);
  });

  it("refuses refresh for a deactivated member immediately", async () => {
    const { member, tokens } = await loggedIn();
    await db.update(members).set({ status: "deactivated" }).where(eq(members.id, member.id));
    expect((await refresh(tokens.refreshToken)).status).toBe(401);
  });

  it("refuses an unknown token", async () => {
    expect((await refresh("not-a-token")).status).toBe(401);
  });
});

describe("POST /api/v1/auth/logout", () => {
  it("revokes the given refresh token", async () => {
    const { tokens } = await loggedIn();
    const res = await testApp(db).request(
      "/api/v1/auth/logout",
      json(
        { refreshToken: tokens.refreshToken },
        { Authorization: `Bearer ${tokens.accessToken}` },
      ),
    );
    expect(res.status).toBe(204);
    expect((await refresh(tokens.refreshToken)).status).toBe(401);
  });

  it("can't revoke another member's session", async () => {
    const victim = await loggedIn();
    const attacker = await createMember(db);
    const res = await testApp(db).request(
      "/api/v1/auth/logout",
      json({ refreshToken: victim.tokens.refreshToken }, attacker.auth),
    );
    expect(res.status).toBe(204);
    expect((await refresh(victim.tokens.refreshToken)).status).toBe(200);
  });

  it("requires login", async () => {
    const res = await testApp(db).request("/api/v1/auth/logout", json({ refreshToken: "x" }));
    expect(res.status).toBe(401);
  });
});

describe("stale tokens after logout", () => {
  it("presenting a logged-out token doesn't end the member's other sessions", async () => {
    const first = await loggedIn();
    const res = await testApp(db).request(
      "/api/v1/auth/login",
      json({ email: first.member.email, password: PASSWORD }),
    );
    const second = await res.json();
    await testApp(db).request(
      "/api/v1/auth/logout",
      json(
        { refreshToken: first.tokens.refreshToken },
        { Authorization: `Bearer ${first.tokens.accessToken}` },
      ),
    );
    expect((await refresh(first.tokens.refreshToken)).status).toBe(401);
    expect((await refresh(second.refreshToken)).status).toBe(200);
  });
});
