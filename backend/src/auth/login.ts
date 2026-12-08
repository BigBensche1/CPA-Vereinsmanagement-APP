import { hash, verify } from "@node-rs/argon2";
import { and, count, eq, gt } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { loginAttempts, members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { issueTokens, type TokenPair } from "./tokens.js";

export const MAX_FAILED_ATTEMPTS = 5;
export const LOCKOUT_WINDOW_MS = 15 * 60 * 1000;

// Verified against when the email is unknown, so the response time doesn't reveal which emails exist.
const dummyHash = hash("dummy-password-for-timing");

export async function login(
  db: Db,
  input: { email: string; password: string },
  secret: string,
  now: Date,
): Promise<TokenPair> {
  const email = input.email.trim();

  const [failed] = await db
    .select({ n: count() })
    .from(loginAttempts)
    .where(
      and(
        eq(loginAttempts.email, email),
        eq(loginAttempts.success, false),
        gt(loginAttempts.attemptedAt, new Date(now.getTime() - LOCKOUT_WINDOW_MS)),
      ),
    );
  if ((failed?.n ?? 0) >= MAX_FAILED_ATTEMPTS) {
    throw new ApiError(
      429,
      "TOO_MANY_ATTEMPTS",
      "Zu viele Fehlversuche. Bitte in 15 Minuten erneut versuchen.",
    );
  }

  const [member] = await db.select().from(members).where(eq(members.email, email));
  const ok =
    member?.status === "active" && member.passwordHash
      ? await verify(member.passwordHash, input.password)
      : (await verify(await dummyHash, input.password), false);

  await db.insert(loginAttempts).values({ email, success: ok, attemptedAt: now });
  if (!ok || !member) {
    throw new ApiError(401, "INVALID_CREDENTIALS", "E-Mail oder Passwort ist falsch.");
  }

  return issueTokens(db, member.id, secret, now);
}
