import { createHash, timingSafeEqual } from "node:crypto";
import { count, eq } from "drizzle-orm";
import { Hono } from "hono";
import { z } from "zod";
import type { AppEnv } from "../create-app.js";
import { members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { createResetCode, inviteMember } from "../members/service.js";
import { validate } from "../validation.js";

const FirstVorstandSchema = z.object({
  email: z.email(),
  name: z.string().trim().min(1).max(100),
});

const ResetCodeSchema = z.object({ email: z.email() });

const digest = (value: string) => createHash("sha256").update(value).digest();

/** Constant-time comparison of the X-Setup-Secret header with JWT_SECRET. */
function secretMatches(given: string | undefined, expected: string) {
  return given !== undefined && timingSafeEqual(digest(given), digest(expected));
}

/**
 * One-time bootstrap without shell access to the database: creates the first Vorstand and returns
 * its invite code. Needs the server's JWT_SECRET in X-Setup-Secret and only works while the
 * members table is empty, so it is dead as soon as the first member exists.
 */
export const setupRoutes = new Hono<AppEnv>()
  .post("/first-vorstand", validate("json", FirstVorstandSchema), async (c) => {
    const { db, config } = c.var;
    if (!secretMatches(c.req.header("X-Setup-Secret"), config.jwtSecret)) {
      throw new ApiError(403, "FORBIDDEN", "Falsches Setup-Geheimnis.");
    }
    const [row] = await db.select({ n: count() }).from(members);
    if ((row?.n ?? 0) > 0) {
      throw new ApiError(409, "ALREADY_SET_UP", "Es gibt bereits Mitglieder.");
    }
    const { email, name } = c.req.valid("json");
    const invite = await inviteMember(db, {
      email,
      displayName: name,
      roles: ["VORSTAND"],
      createdBy: null,
      now: config.now(),
    });
    return c.json({ code: invite.code, expiresAt: invite.expiresAt.toISOString() }, 201);
  })
  /**
   * Emergency recovery when no Vorstand can log in any more: a one-time reset code for the member
   * with this email. Same guard as above (the server's JWT_SECRET in X-Setup-Secret).
   */
  .post("/reset-code", validate("json", ResetCodeSchema), async (c) => {
    const { db, config } = c.var;
    if (!secretMatches(c.req.header("X-Setup-Secret"), config.jwtSecret)) {
      throw new ApiError(403, "FORBIDDEN", "Falsches Setup-Geheimnis.");
    }
    const { email } = c.req.valid("json");
    const [member] = await db
      .select({ id: members.id })
      .from(members)
      .where(eq(members.email, email));
    if (!member) throw new ApiError(404, "NOT_FOUND", "Kein Mitglied mit dieser E-Mail.");
    const reset = await createResetCode(db, member.id, null, config.now());
    return c.json({ code: reset.code, expiresAt: reset.expiresAt.toISOString() }, 201);
  });
