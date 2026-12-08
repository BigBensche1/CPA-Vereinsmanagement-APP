import { eq } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { accessCodes, memberRoles, members } from "../db/schema.js";
import type { Role } from "../permissions.js";
import { CODE_VALIDITY_MS, generateCode, hashCode } from "../auth/codes.js";

export class DuplicateEmailError extends Error {
  readonly code = "EMAIL_TAKEN";
  constructor(email: string) {
    super(`Ein Mitglied mit der E-Mail ${email} existiert bereits.`);
  }
}

export interface InviteInput {
  email: string;
  displayName: string;
  /** Extra roles; MITGLIED is always added. */
  roles: readonly Role[];
  createdBy: string | null;
  now?: Date;
}

/** Creates an invited member and returns the one-time invite code (only ever shown once). */
export async function inviteMember(db: Db, input: InviteInput) {
  const email = input.email.trim();
  const now = input.now ?? new Date();
  const roles = [...new Set<Role>(["MITGLIED", ...input.roles])];
  const code = generateCode();

  return db.transaction(async (tx) => {
    const existing = await tx
      .select({ id: members.id })
      .from(members)
      .where(eq(members.email, email));
    if (existing.length > 0) throw new DuplicateEmailError(email);

    const [member] = await tx
      .insert(members)
      .values({ email, displayName: input.displayName.trim(), status: "invited" })
      .returning({ id: members.id });
    if (!member) throw new Error("Insert returned no row");

    await tx.insert(memberRoles).values(roles.map((role) => ({ memberId: member.id, role })));
    await tx.insert(accessCodes).values({
      memberId: member.id,
      kind: "invite",
      codeHash: hashCode(code),
      expiresAt: new Date(now.getTime() + CODE_VALIDITY_MS),
      createdBy: input.createdBy,
    });

    return { memberId: member.id, code, roles };
  });
}
