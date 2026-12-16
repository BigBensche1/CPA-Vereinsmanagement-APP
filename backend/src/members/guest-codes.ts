import { hash } from "@node-rs/argon2";
import { and, count, desc, eq, gt, isNull, lt, sql } from "drizzle-orm";
import { z } from "zod";
import { generateCode, hashCode } from "../auth/codes.js";
import { LOCKOUT_WINDOW_MS, MAX_FAILED_ATTEMPTS } from "../auth/login.js";
import { issueTokens, type TokenPair } from "../auth/tokens.js";
import type { Db } from "../db/client.js";
import { guestCodes, loginAttempts, memberRoles, members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { PASSWORD_MIN_LENGTH, validate } from "../validation.js";
import { DuplicateEmailError } from "./service.js";

/** Limits for multi-use guest codes (SPEC-guest-role decision 4). */
export const GUEST_CODE_MAX_USES = 100;
export const GUEST_CODE_MAX_DAYS = 90;

const DAY_MS = 24 * 60 * 60 * 1000;

const codeNotFound = () => new ApiError(404, "NOT_FOUND", "Gast-Code nicht gefunden.");
const invalidCode = () =>
  new ApiError(400, "INVALID_CODE", "Der Code ist ungültig, abgelaufen oder bereits benutzt.");

type GuestCodeRow = typeof guestCodes.$inferSelect;

function toView(row: GuestCodeRow, now: Date) {
  return {
    id: row.id,
    maxUses: row.maxUses,
    usedCount: row.usedCount,
    expiresAt: row.expiresAt,
    revokedAt: row.revokedAt,
    createdAt: row.createdAt,
    active: row.revokedAt === null && row.expiresAt > now && row.usedCount < row.maxUses,
  };
}

/** New guest code; the plain code is returned only here, once. */
export async function createGuestCode(
  db: Db,
  input: { maxUses: number; expiresAt: Date; createdBy: string; now: Date },
) {
  if (input.expiresAt <= input.now) {
    throw new ApiError(400, "VALIDATION_ERROR", "Das Ablaufdatum muss in der Zukunft liegen.");
  }
  if (input.expiresAt.getTime() - input.now.getTime() > GUEST_CODE_MAX_DAYS * DAY_MS) {
    throw new ApiError(
      400,
      "VALIDATION_ERROR",
      `Ein Gast-Code gilt höchstens ${GUEST_CODE_MAX_DAYS} Tage.`,
    );
  }
  const code = generateCode();
  const [row] = await db
    .insert(guestCodes)
    .values({
      codeHash: hashCode(code),
      maxUses: input.maxUses,
      expiresAt: input.expiresAt,
      createdBy: input.createdBy,
    })
    .returning();
  return { ...toView(row!, input.now), code };
}

export async function listGuestCodes(db: Db, now: Date) {
  const rows = await db.select().from(guestCodes).orderBy(desc(guestCodes.createdAt));
  return rows.map((r) => toView(r, now));
}

/** Ends a code early; accounts created with it stay. */
export async function revokeGuestCode(db: Db, id: string, now: Date) {
  const [row] = await db
    .update(guestCodes)
    .set({ revokedAt: sql`coalesce(${guestCodes.revokedAt}, ${now})` })
    .where(eq(guestCodes.id, id))
    .returning();
  if (!row) throw codeNotFound();
  return toView(row, now);
}

/**
 * Registers a new guest with a guest code: creates an active member with role GAST and logs them
 * in. The code's use count is raised with a conditional update, so parallel redeems can't exceed
 * `maxUses`. Failures count like failed logins (5 per email per 15 min) and all look the same.
 */
export async function registerGuest(
  db: Db,
  input: { code: string; displayName: string; email: string; password: string },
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

  const passwordHash = await hash(input.password);
  try {
    return await db.transaction(async (tx) => {
      const [claimed] = await tx
        .update(guestCodes)
        .set({ usedCount: sql`${guestCodes.usedCount} + 1` })
        .where(
          and(
            eq(guestCodes.codeHash, hashCode(input.code)),
            isNull(guestCodes.revokedAt),
            gt(guestCodes.expiresAt, now),
            lt(guestCodes.usedCount, guestCodes.maxUses),
          ),
        )
        .returning({ id: guestCodes.id });
      if (!claimed) throw invalidCode();

      const [existing] = await tx
        .select({ id: members.id })
        .from(members)
        .where(eq(members.email, email));
      if (existing) throw new DuplicateEmailError(email);

      const [member] = await tx
        .insert(members)
        .values({
          email,
          displayName: input.displayName.trim(),
          passwordHash,
          status: "active",
        })
        .returning({ id: members.id });
      await tx.insert(memberRoles).values({ memberId: member!.id, role: "GAST" });
      return issueTokens(tx, member!.id, secret, now);
    });
  } catch (e) {
    if (e instanceof ApiError && e.code === "INVALID_CODE") {
      await db.insert(loginAttempts).values({ email, success: false, attemptedAt: now });
    }
    throw e;
  }
}

export const GuestRegisterSchema = z.object({
  code: z.string().trim().min(1).max(32),
  displayName: z.string().trim().min(1).max(100),
  email: z.email(),
  password: z.string().min(PASSWORD_MIN_LENGTH).max(200),
});

const IdParam = z.object({ id: z.uuid() });

/** Guest codes for the Vorstand (`members.manage`), mounted at /members/guest-codes. */
export const guestCodeRoutes = securedRouter()
  .use(requirePermission("members.manage"))
  .get("/", async (c) => c.json(await listGuestCodes(c.var.db, c.var.config.now())))
  .post(
    "/",
    validate(
      "json",
      z.object({
        maxUses: z.number().int().min(1).max(GUEST_CODE_MAX_USES),
        expiresAt: z.coerce.date(),
      }),
    ),
    async (c) => {
      const body = c.req.valid("json");
      const created = await createGuestCode(c.var.db, {
        ...body,
        createdBy: c.var.member.id,
        now: c.var.config.now(),
      });
      return c.json(created, 201);
    },
  )
  .post("/:id/revoke", validate("param", IdParam), async (c) =>
    c.json(await revokeGuestCode(c.var.db, c.req.valid("param").id, c.var.config.now())),
  );
