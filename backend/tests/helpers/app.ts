import { createApp } from "../../src/create-app.js";
import type { Db } from "../../src/db/client.js";
import { memberRoles, members } from "../../src/db/schema.js";
import { signAccessToken } from "../../src/auth/tokens.js";
import type { Role } from "../../src/permissions.js";

export const TEST_JWT_SECRET = "test-secret-that-is-long-enough-for-hs256";

export function testApp(db: Db, now?: () => Date) {
  return createApp(db, { jwtSecret: TEST_JWT_SECRET, ...(now ? { now } : {}) });
}

let counter = 0;

/** Inserts an active member with the given extra roles and returns an access token for them. */
export async function createMember(
  db: Db,
  extraRoles: Role[] = [],
  overrides: Partial<typeof members.$inferInsert> = {},
) {
  counter += 1;
  const [member] = await db
    .insert(members)
    .values({
      email: `member${counter}@cpa.example`,
      displayName: `Mitglied ${counter}`,
      status: "active",
      ...overrides,
    })
    .returning();
  if (!member) throw new Error("no member");
  // GAST is held alone (SPEC-guest-role); everyone else is MITGLIED plus extras.
  const roles: Role[] = extraRoles.includes("GAST") ? ["GAST"] : ["MITGLIED", ...extraRoles];
  await db.insert(memberRoles).values(roles.map((role) => ({ memberId: member.id, role })));
  const token = await signAccessToken(member.id, TEST_JWT_SECRET, new Date());
  return { member, token, auth: { Authorization: `Bearer ${token}` } };
}

export function json(body: unknown, headers: Record<string, string> = {}) {
  return {
    method: "POST",
    headers: { "Content-Type": "application/json", ...headers },
    body: JSON.stringify(body),
  };
}
