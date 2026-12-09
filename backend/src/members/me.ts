import { hash, verify } from "@node-rs/argon2";
import { eq } from "drizzle-orm";
import { z } from "zod";
import { revokeAllSessions } from "../auth/refresh.js";
import { issueTokens } from "../auth/tokens.js";
import { members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { PASSWORD_MIN_LENGTH, validate } from "../validation.js";

const PatchMeSchema = z
  .object({
    displayName: z.string().trim().min(1).max(100).optional(),
    currentPassword: z.string().min(1).max(200).optional(),
    newPassword: z.string().min(PASSWORD_MIN_LENGTH).max(200).optional(),
  })
  .refine((v) => !v.newPassword || v.currentPassword, {
    message: "currentPassword is required to change the password",
    path: ["currentPassword"],
  });

/** Own profile. */
export const meRoutes = securedRouter()
  .use(requirePermission("profile.own"))
  .get("/", (c) => {
    const m = c.var.member;
    return c.json({
      id: m.id,
      email: m.email,
      displayName: m.displayName,
      roles: m.roles,
      permissions: c.var.permissions,
      // CPA Tokens are earned from logged hours; until time-tracking and cpa-tokens exist nobody has any.
      tokenBalance: 0,
    });
  })
  /**
   * Change display name and/or password. A password change ends every session (all devices) and
   * returns a new token pair so this device stays logged in.
   */
  .patch("/", validate("json", PatchMeSchema), async (c) => {
    const { db, member, config } = c.var;
    const input = c.req.valid("json");
    const now = config.now();

    if (input.newPassword) {
      const ok = member.passwordHash && (await verify(member.passwordHash, input.currentPassword!));
      if (!ok) throw new ApiError(400, "WRONG_PASSWORD", "Das aktuelle Passwort ist falsch.");
    }

    const result = await db.transaction(async (tx) => {
      await tx
        .update(members)
        .set({
          ...(input.displayName ? { displayName: input.displayName } : {}),
          ...(input.newPassword ? { passwordHash: await hash(input.newPassword) } : {}),
        })
        .where(eq(members.id, member.id));
      if (!input.newPassword) return null;
      await revokeAllSessions(tx, member.id, now);
      return issueTokens(tx, member.id, config.jwtSecret, now);
    });

    return c.json({
      displayName: input.displayName ?? member.displayName,
      ...(result ? { tokens: result } : {}),
    });
  });
