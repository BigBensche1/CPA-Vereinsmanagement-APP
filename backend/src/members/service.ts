import { and, asc, eq, isNull } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { accessCodes, memberRoles, members, refreshTokens } from "../db/schema.js";
import { ApiError } from "../errors.js";
import type { Role } from "../permissions.js";
import { CODE_VALIDITY_MS, generateCode, hashCode } from "../auth/codes.js";

export class DuplicateEmailError extends ApiError {
  constructor(email: string) {
    super(409, "EMAIL_TAKEN", `Ein Mitglied mit der E-Mail ${email} existiert bereits.`);
  }
}

export interface InviteInput {
  email: string;
  displayName: string;
  /** Extra roles; MITGLIED is always added. `["GAST"]` invites a guest (no other role). */
  roles: readonly Role[];
  /** "Angeworben von" (SPEC-token-points); not for guests. */
  recruitedBy?: string | null;
  createdBy: string | null;
  now?: Date;
}

/** Creates an invited member and returns the one-time invite code (only ever shown once). */
export async function inviteMember(db: Db, input: InviteInput) {
  const email = input.email.trim();
  const now = input.now ?? new Date();
  const roles = fullRoles(input.roles);
  const code = generateCode();

  return db.transaction(async (tx) => {
    const existing = await tx
      .select({ id: members.id })
      .from(members)
      .where(eq(members.email, email));
    if (existing.length > 0) throw new DuplicateEmailError(email);
    const recruitedBy = input.recruitedBy ?? null;
    if (recruitedBy) await assertRecruiter(tx, roles, recruitedBy);

    const [member] = await tx
      .insert(members)
      .values({ email, displayName: input.displayName.trim(), status: "invited", recruitedBy })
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

    return {
      memberId: member.id,
      code,
      roles,
      expiresAt: new Date(now.getTime() + CODE_VALIDITY_MS),
    };
  });
}

const notFound = () => new ApiError(404, "NOT_FOUND", "Mitglied nicht gefunden.");
const lastVorstand = () =>
  new ApiError(
    409,
    "LAST_VORSTAND",
    "Der Verein braucht mindestens einen aktiven Vorstand. Ernenne zuerst einen weiteren Vorstand.",
  );

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

/**
 * Throws LAST_VORSTAND if `memberId` is the only active Vorstand. Locks the Vorstand rows so two
 * parallel changes can't both remove "the other" Vorstand.
 */
async function assertNotLastVorstand(tx: Tx, memberId: string) {
  const vorstaende = await tx
    .select({ id: members.id })
    .from(members)
    .innerJoin(memberRoles, eq(memberRoles.memberId, members.id))
    .where(and(eq(memberRoles.role, "VORSTAND"), eq(members.status, "active")))
    .for("update");
  const isVorstand = vorstaende.some((v) => v.id === memberId);
  if (isVorstand && vorstaende.length === 1) throw lastVorstand();
}

const badRecruiter = (message: string) => new ApiError(400, "INVALID_RECRUITER", message);

/** A guest can't be recruited, and only an existing non-guest member can recruit. */
async function assertRecruiter(tx: Tx, roles: readonly Role[], recruitedBy: string) {
  if (roles.includes("GAST")) throw badRecruiter("Gäste können nicht angeworben werden.");
  const rows = await tx
    .select({ role: memberRoles.role })
    .from(members)
    .leftJoin(memberRoles, eq(memberRoles.memberId, members.id))
    .where(eq(members.id, recruitedBy));
  if (rows.length === 0) throw badRecruiter("Das werbende Mitglied gibt es nicht.");
  if (rows.some((r) => r.role === "GAST")) {
    throw badRecruiter("Ein Gast kann keine Mitglieder anwerben.");
  }
}

/** Sets or clears "Angeworben von"; the recruiting points move with it. */
export async function setRecruiter(db: Db, memberId: string, recruitedBy: string | null) {
  await db.transaction(async (tx) => {
    const member = await tx
      .select({ role: memberRoles.role })
      .from(members)
      .leftJoin(memberRoles, eq(memberRoles.memberId, members.id))
      .where(eq(members.id, memberId));
    if (member.length === 0) throw notFound();
    if (recruitedBy) {
      if (recruitedBy === memberId) {
        throw badRecruiter("Ein Mitglied kann sich nicht selbst anwerben.");
      }
      await assertRecruiter(
        tx,
        member.flatMap((r) => (r.role ? [r.role] : [])),
        recruitedBy,
      );
    }
    await tx.update(members).set({ recruitedBy }).where(eq(members.id, memberId));
  });
  return recruitedBy;
}

export async function listMembers(db: Db) {
  const rows = await db
    .select({
      id: members.id,
      email: members.email,
      displayName: members.displayName,
      status: members.status,
      createdAt: members.createdAt,
      recruitedBy: members.recruitedBy,
      role: memberRoles.role,
    })
    .from(members)
    .leftJoin(memberRoles, eq(memberRoles.memberId, members.id))
    .orderBy(asc(members.displayName));

  const byId = new Map<string, Omit<(typeof rows)[number], "role"> & { roles: Role[] }>();
  for (const { role, ...m } of rows) {
    const entry = byId.get(m.id) ?? { ...m, roles: [] };
    if (role) entry.roles.push(role);
    byId.set(m.id, entry);
  }
  return [...byId.values()];
}

/**
 * The roles a member gets from the requested extra roles: GAST alone (SPEC-guest-role: exclusive),
 * otherwise MITGLIED plus KASSENWART/VORSTAND.
 */
export function fullRoles(extraRoles: readonly Role[]): Role[] {
  if (extraRoles.includes("GAST")) {
    if (extraRoles.some((r) => r !== "GAST")) {
      throw new ApiError(
        400,
        "GUEST_EXCLUSIVE",
        "Gast kann nicht mit anderen Rollen kombiniert werden.",
      );
    }
    return ["GAST"];
  }
  return [...new Set<Role>(["MITGLIED", ...extraRoles])];
}

/**
 * Replaces the extra roles (KASSENWART, VORSTAND); MITGLIED always stays. `["GAST"]` makes the
 * member a guest; `[]` turns a guest into a Mitglied.
 */
export async function setRoles(db: Db, memberId: string, extraRoles: readonly Role[]) {
  const roles = fullRoles(extraRoles);
  await db.transaction(async (tx) => {
    const [member] = await tx.select().from(members).where(eq(members.id, memberId));
    if (!member) throw notFound();
    if (!roles.includes("VORSTAND")) await assertNotLastVorstand(tx, memberId);

    await tx.delete(memberRoles).where(eq(memberRoles.memberId, memberId));
    await tx.insert(memberRoles).values(roles.map((role) => ({ memberId, role })));
  });
  return roles;
}

/**
 * Deactivate: blocks login immediately and ends all sessions; data stays.
 * Activate: back to "active", or "invited" if the member never set a password.
 */
export async function setStatus(
  db: Db,
  memberId: string,
  status: "active" | "deactivated",
  now: Date,
) {
  return db.transaction(async (tx) => {
    const [member] = await tx.select().from(members).where(eq(members.id, memberId));
    if (!member) throw notFound();

    if (status === "deactivated") {
      await assertNotLastVorstand(tx, memberId);
      await tx.update(members).set({ status: "deactivated" }).where(eq(members.id, memberId));
      await tx
        .update(refreshTokens)
        .set({ revokedAt: now })
        .where(and(eq(refreshTokens.memberId, memberId), isNull(refreshTokens.revokedAt)));
      return "deactivated" as const;
    }

    const next = member.passwordHash ? ("active" as const) : ("invited" as const);
    await tx.update(members).set({ status: next }).where(eq(members.id, memberId));
    return next;
  });
}

/** New one-time reset code; earlier unused codes of the member stop working. */
export async function createResetCode(
  db: Db,
  memberId: string,
  createdBy: string | null,
  now: Date,
) {
  const code = generateCode();
  const expiresAt = new Date(now.getTime() + CODE_VALIDITY_MS);
  await db.transaction(async (tx) => {
    const [member] = await tx.select().from(members).where(eq(members.id, memberId));
    if (!member) throw notFound();
    if (member.status === "deactivated") {
      throw new ApiError(409, "MEMBER_DEACTIVATED", "Das Mitglied ist deaktiviert.");
    }
    await tx
      .update(accessCodes)
      .set({ usedAt: now })
      .where(and(eq(accessCodes.memberId, memberId), isNull(accessCodes.usedAt)));
    await tx.insert(accessCodes).values({
      memberId,
      kind: "reset",
      codeHash: hashCode(code),
      expiresAt,
      createdBy,
    });
  });
  return { code, expiresAt };
}
