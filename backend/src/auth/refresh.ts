import { and, eq, isNull } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { members, refreshTokens } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { hashToken, issueTokens, type TokenPair } from "./tokens.js";

const invalidSession = () =>
  new ApiError(401, "INVALID_SESSION", "Sitzung abgelaufen. Bitte erneut anmelden.");

export async function revokeAllSessions(db: Pick<Db, "update">, memberId: string, now: Date) {
  await db
    .update(refreshTokens)
    .set({ revokedAt: now })
    .where(and(eq(refreshTokens.memberId, memberId), isNull(refreshTokens.revokedAt)));
}

/**
 * Rotates a refresh token. Presenting a token that was already rotated means it was copied:
 * all sessions of that member are revoked.
 */
export async function refreshSession(
  db: Db,
  refreshToken: string,
  secret: string,
  now: Date,
): Promise<TokenPair> {
  const result = await db.transaction(async (tx) => {
    const [row] = await tx
      .select({ token: refreshTokens, status: members.status })
      .from(refreshTokens)
      .innerJoin(members, eq(refreshTokens.memberId, members.id))
      .where(eq(refreshTokens.tokenHash, hashToken(refreshToken)))
      .for("update");

    if (!row) return null;
    if (row.token.revokedAt) {
      // A rotated token showing up again was copied. Tokens ended by logout, deactivation or a
      // password change are just stale (e.g. another device) and must not end the new sessions.
      if (row.token.rotated) await revokeAllSessions(tx, row.token.memberId, now);
      return null;
    }
    if (row.token.expiresAt <= now || row.status !== "active") return null;

    await tx
      .update(refreshTokens)
      .set({ revokedAt: now, rotated: true })
      .where(eq(refreshTokens.id, row.token.id));
    return issueTokens(tx, row.token.memberId, secret, now);
  });

  if (!result) throw invalidSession();
  return result;
}

/** Ends the session of this refresh token. Idempotent; only the owner's tokens are touched. */
export async function logout(db: Db, memberId: string, refreshToken: string, now: Date) {
  await db
    .update(refreshTokens)
    .set({ revokedAt: now })
    .where(
      and(
        eq(refreshTokens.tokenHash, hashToken(refreshToken)),
        eq(refreshTokens.memberId, memberId),
        isNull(refreshTokens.revokedAt),
      ),
    );
}
