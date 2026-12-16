import { eq } from "drizzle-orm";
import type { Context } from "hono";
import type { AppEnv } from "../create-app.js";
import { z } from "zod";
import { members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { assertTermsAccepted } from "../legal/service.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { memberNotFound } from "./errors.js";
import { findGame, removeSignup, saveSignup } from "./service.js";

const IdParam = z.object({ id: z.uuid() });
const forbidden = () =>
  new ApiError(403, "FORBIDDEN", "Nur der Vorstand darf andere Mitglieder an- oder abmelden.");

/**
 * Whose sign-up a request is about: the caller's own, or with `memberId` someone else's, which
 * needs calendar.write. Returns the member id and whether the caller may skip the deadline.
 */
async function target(c: Context<AppEnv>, memberId: string | undefined) {
  const privileged = c.var.permissions.includes("calendar.write");
  if (!memberId || memberId === c.var.member.id) return { memberId: c.var.member.id, privileged };
  if (!privileged) throw forbidden();
  const [m] = await c.var.db
    .select({ id: members.id })
    .from(members)
    .where(eq(members.id, memberId));
  if (!m) throw memberNotFound();
  return { memberId, privileged };
}

/** Sign-ups for games (SPEC-calendar): every member for themselves, the Vorstand for anyone. */
export const signupRoutes = securedRouter()
  .put(
    "/:id/signup",
    requirePermission("calendar.read"),
    validate("param", IdParam),
    validate(
      "json",
      z.object({
        guests: z.number().int().min(0).max(10).default(0),
        memberId: z.uuid().optional(),
      }),
    ),
    async (c) => {
      const { db, config, member } = c.var;
      const gameId = c.req.valid("param").id;
      const body = c.req.valid("json");
      const who = await target(c, body.memberId);
      // Own sign-ups need the current AGB + Datenschutz (SPEC-legal); the Vorstand's for others don't.
      if (who.memberId === member.id) await assertTermsAccepted(db, member.id);
      const now = config.now();
      await saveSignup(db, { gameId, ...who, guests: body.guests, by: member.id, now });
      return c.json(await findGame(db, gameId, member.id, now));
    },
  )
  .delete(
    "/:id/signup",
    requirePermission("calendar.read"),
    validate("param", IdParam),
    validate("query", z.object({ memberId: z.uuid().optional() })),
    async (c) => {
      const { db, config, member } = c.var;
      const gameId = c.req.valid("param").id;
      const who = await target(c, c.req.valid("query").memberId);
      const now = config.now();
      await removeSignup(db, { gameId, ...who, now });
      return c.json(await findGame(db, gameId, member.id, now));
    },
  );
