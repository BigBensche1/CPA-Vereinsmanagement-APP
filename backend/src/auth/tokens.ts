import { createHash, randomBytes } from "node:crypto";
import { sign, verify } from "hono/jwt";
import type { Db } from "../db/client.js";
import { refreshTokens } from "../db/schema.js";

export const ACCESS_TOKEN_TTL_S = 15 * 60;
export const REFRESH_TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000;

export interface TokenPair {
  accessToken: string;
  refreshToken: string;
  /** Seconds until the access token expires. */
  expiresIn: number;
}

export function hashToken(token: string): string {
  return createHash("sha256").update(token).digest("hex");
}

/** The JWT carries only the member id; roles and status are read from the DB on every request. */
export function signAccessToken(memberId: string, secret: string, now: Date): Promise<string> {
  const iat = Math.floor(now.getTime() / 1000);
  return sign({ sub: memberId, iat, exp: iat + ACCESS_TOKEN_TTL_S }, secret, "HS256");
}

export async function verifyAccessToken(token: string, secret: string): Promise<string | null> {
  try {
    const payload = await verify(token, secret, "HS256");
    return typeof payload.sub === "string" ? payload.sub : null;
  } catch {
    return null;
  }
}

/** Creates a new refresh token row and a fresh access token. `db` may be a transaction. */
export async function issueTokens(
  db: Pick<Db, "insert">,
  memberId: string,
  secret: string,
  now: Date,
): Promise<TokenPair> {
  const refreshToken = randomBytes(32).toString("base64url");
  await db.insert(refreshTokens).values({
    memberId,
    tokenHash: hashToken(refreshToken),
    expiresAt: new Date(now.getTime() + REFRESH_TOKEN_TTL_MS),
  });
  return {
    accessToken: await signAccessToken(memberId, secret, now),
    refreshToken,
    expiresIn: ACCESS_TOKEN_TTL_S,
  };
}
