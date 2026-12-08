import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { hashCode } from "../src/auth/codes.js";
import { accessCodes, memberRoles, members } from "../src/db/schema.js";
import { DuplicateEmailError, inviteMember } from "../src/members/service.js";
import { useTestDb } from "./helpers/db.js";

const db = useTestDb();

describe("inviteMember (used by seed:vorstand)", () => {
  it("creates an invited member with MITGLIED plus the given roles and a hashed 7-day code", async () => {
    const now = new Date("2026-12-08T10:00:00Z");
    const { memberId, code } = await inviteMember(db, {
      email: " vorstand@cpa.example ",
      displayName: "Erste Vorständin",
      roles: ["VORSTAND"],
      createdBy: null,
      now,
    });

    const [member] = await db.select().from(members).where(eq(members.id, memberId));
    expect(member).toMatchObject({
      email: "vorstand@cpa.example",
      status: "invited",
      passwordHash: null,
    });

    const roles = await db.select().from(memberRoles).where(eq(memberRoles.memberId, memberId));
    expect(roles.map((r) => r.role).sort()).toEqual(["MITGLIED", "VORSTAND"]);

    const [stored] = await db.select().from(accessCodes).where(eq(accessCodes.memberId, memberId));
    expect(stored?.codeHash).toBe(hashCode(code));
    expect(stored?.codeHash).not.toContain(code);
    expect(stored?.kind).toBe("invite");
    expect(stored?.expiresAt.toISOString()).toBe("2026-12-15T10:00:00.000Z");
  });

  it("refuses a second member with the same email, ignoring case", async () => {
    await inviteMember(db, {
      email: "a@cpa.example",
      displayName: "A",
      roles: [],
      createdBy: null,
    });
    await expect(
      inviteMember(db, { email: "A@CPA.example", displayName: "B", roles: [], createdBy: null }),
    ).rejects.toBeInstanceOf(DuplicateEmailError);
    expect(await db.select().from(members)).toHaveLength(1);
  });
});
