import { hash } from "@node-rs/argon2";
import { and, eq, gt, isNull } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { accessCodes, members, refreshTokens } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { hashCode } from "./codes.js";
import { issueTokens, type TokenPair } from "./tokens.js";

export interface RedeemInput {
  code: string;
  email: string;
  password: string;
}

const invalidCode = () =>
  new ApiError(400, "INVALID_CODE", "Der Code ist ungültig, abgelaufen oder bereits benutzt.");

/**
 * Redeems an invite code (activates the account) or a reset code (sets a new password and logs
 * out all other devices). Every failure gives the same error, so codes can't be probed.
 */
export async function redeemCode(
  db: Db,
  input: RedeemInput,
  secret: string,
  now: Date,
): Promise<TokenPair> {
  const [found] = await db
    .select({ codeId: accessCodes.id, kind: accessCodes.kind, member: members })
    .from(accessCodes)
    .innerJoin(members, eq(accessCodes.memberId, members.id))
    .where(
      and(
        eq(accessCodes.codeHash, hashCode(input.code)),
        isNull(accessCodes.usedAt),
        gt(accessCodes.expiresAt, now),
      ),
    );

  if (
    !found ||
    found.member.status === "deactivated" ||
    found.member.email.toLowerCase() !== input.email.trim().toLowerCase()
  ) {
    throw invalidCode();
  }

  const passwordHash = await hash(input.password);

  return db.transaction(async (tx) => {
    // Guard against two parallel redemptions of the same code.
    const claimed = await tx
      .update(accessCodes)
      .set({ usedAt: now })
      .where(and(eq(accessCodes.id, found.codeId), isNull(accessCodes.usedAt)))
      .returning({ id: accessCodes.id });
    if (claimed.length === 0) throw invalidCode();

    await tx
      .update(members)
      .set({ passwordHash, status: "active" })
      .where(eq(members.id, found.member.id));

    if (found.kind === "reset") {
      await tx
        .update(refreshTokens)
        .set({ revokedAt: now })
        .where(and(eq(refreshTokens.memberId, found.member.id), isNull(refreshTokens.revokedAt)));
    }

    return issueTokens(tx, found.member.id, secret, now);
  });
}
