import { eq, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { memberRoles, members } from "../db/schema.js";
import type { Role } from "../permissions.js";

export async function findMemberWithRoles(db: Db, memberId: string) {
  const [member] = await db.select().from(members).where(eq(members.id, memberId));
  if (!member) return null;
  const roles = await db
    .select({ role: memberRoles.role })
    .from(memberRoles)
    .where(eq(memberRoles.memberId, memberId));
  return { ...member, roles: roles.map((r) => r.role as Role) };
}

/**
 * For queries over `members`: leaves out guests (SPEC-guest-role), e.g. in the hours and token
 * overviews and the game-role picker.
 */
export const notGuest = sql`not exists (select 1 from "member_roles" mr where mr."member_id" = "members"."id" and mr."role" = 'GAST')`;

/** True where the member in the surrounding query is a guest. */
export const isGuest = sql<boolean>`exists (select 1 from "member_roles" mr where mr."member_id" = "members"."id" and mr."role" = 'GAST')`;
