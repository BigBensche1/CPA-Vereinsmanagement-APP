import { verify } from "@node-rs/argon2";
import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { CODE_VALIDITY_MS, generateCode, hashCode } from "../../src/auth/codes.js";
import { hashToken } from "../../src/auth/tokens.js";
import { accessCodes, members, refreshTokens } from "../../src/db/schema.js";
import { inviteMember } from "../../src/members/service.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

const db = useTestDb();
const PASSWORD = "sehr-geheim-123";

async function invite(email = "neu@cpa.example") {
  return inviteMember(db, { email, displayName: "Neues Mitglied", roles: [], createdBy: null });
}

function redeem(body: unknown, now?: () => Date) {
  return testApp(db, now).request("/api/v1/auth/redeem", json(body));
}

describe("POST /api/v1/auth/redeem", () => {
  it("activates an invited member, stores an Argon2id hash and returns working tokens", async () => {
    const { memberId, code } = await invite();

    const res = await redeem({ code, email: "Neu@CPA.example", password: PASSWORD });
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body).toMatchObject({ expiresIn: 900 });

    const [member] = await db.select().from(members).where(eq(members.id, memberId));
    expect(member?.status).toBe("active");
    expect(member?.passwordHash).toMatch(/^\$argon2id\$/);
    expect(await verify(member!.passwordHash!, PASSWORD)).toBe(true);

    const [stored] = await db
      .select()
      .from(refreshTokens)
      .where(eq(refreshTokens.memberId, memberId));
    expect(stored?.tokenHash).toBe(hashToken(body.refreshToken));

    const me = await testApp(db).request("/api/v1/me", {
      headers: { Authorization: `Bearer ${body.accessToken}` },
    });
    expect(me.status).toBe(200);
  });

  it("accepts the code in lower case and with a dash", async () => {
    const { code } = await invite();
    const typed = `${code.slice(0, 4)}-${code.slice(4)}`.toLowerCase();
    expect(
      (await redeem({ code: typed, email: "neu@cpa.example", password: PASSWORD })).status,
    ).toBe(200);
  });

  it("rejects a code that was already used", async () => {
    const { code } = await invite();
    await redeem({ code, email: "neu@cpa.example", password: PASSWORD });
    const res = await redeem({ code, email: "neu@cpa.example", password: "anderes-passwort" });
    expect(res.status).toBe(400);
    expect(await res.json()).toMatchObject({ error: { code: "INVALID_CODE" } });
  });

  it("rejects an expired code", async () => {
    const { code } = await invite();
    const later = () => new Date(Date.now() + CODE_VALIDITY_MS + 1000);
    const res = await redeem({ code, email: "neu@cpa.example", password: PASSWORD }, later);
    expect(res.status).toBe(400);
    expect(await res.json()).toMatchObject({ error: { code: "INVALID_CODE" } });
  });

  it("rejects a valid code with someone else's email, with the same error", async () => {
    const { code } = await invite();
    const res = await redeem({ code, email: "andere@cpa.example", password: PASSWORD });
    expect(res.status).toBe(400);
    expect(await res.json()).toMatchObject({ error: { code: "INVALID_CODE" } });
  });

  it("rejects an unknown code", async () => {
    await invite();
    const res = await redeem({ code: "ZZZZZZZZ", email: "neu@cpa.example", password: PASSWORD });
    expect(res.status).toBe(400);
  });

  it("rejects codes of deactivated members", async () => {
    const { memberId, code } = await invite();
    await db.update(members).set({ status: "deactivated" }).where(eq(members.id, memberId));
    expect((await redeem({ code, email: "neu@cpa.example", password: PASSWORD })).status).toBe(400);
  });

  it("validates the password length and the email", async () => {
    const { code } = await invite();
    const short = await redeem({ code, email: "neu@cpa.example", password: "kurz" });
    expect(short.status).toBe(400);
    expect(await short.json()).toMatchObject({ error: { code: "VALIDATION" } });
    expect((await redeem({ code, email: "keine-mail", password: PASSWORD })).status).toBe(400);
  });

  it("lets only one of two parallel redemptions of the same code succeed", async () => {
    const { code } = await invite();
    const results = await Promise.all([
      redeem({ code, email: "neu@cpa.example", password: PASSWORD }),
      redeem({ code, email: "neu@cpa.example", password: PASSWORD }),
    ]);
    expect(results.map((r) => r.status).sort()).toEqual([200, 400]);
  });

  it("with a reset code: sets the new password and revokes the member's other sessions", async () => {
    const { member } = await createMember(db);
    const old = await db
      .insert(refreshTokens)
      .values({
        memberId: member.id,
        tokenHash: hashToken("old-session"),
        expiresAt: new Date(Date.now() + 1e9),
      })
      .returning();
    const code = generateCode();
    await db.insert(accessCodes).values({
      memberId: member.id,
      kind: "reset",
      codeHash: hashCode(code),
      expiresAt: new Date(Date.now() + CODE_VALIDITY_MS),
    });

    const res = await redeem({ code, email: member.email, password: "neues-passwort-1" });
    expect(res.status).toBe(200);

    const [oldRow] = await db.select().from(refreshTokens).where(eq(refreshTokens.id, old[0]!.id));
    expect(oldRow?.revokedAt).not.toBeNull();
    const [updated] = await db.select().from(members).where(eq(members.id, member.id));
    expect(await verify(updated!.passwordHash!, "neues-passwort-1")).toBe(true);
  });
});
