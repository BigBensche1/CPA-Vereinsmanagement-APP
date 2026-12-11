import { eq } from "drizzle-orm";
import type { Context } from "hono";
import { z } from "zod";
import { memberNotFound } from "../calendar/errors.js";
import type { AppEnv } from "../create-app.js";
import { members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { visibleItem } from "./items.js";
import {
  availability,
  myReservations,
  packingList,
  removeReservation,
  saveReservation,
} from "./reservations-service.js";

const IdParam = z.object({ id: z.uuid() });

/**
 * Whose reservation a request is about: the caller's own, or with `memberId` someone else's, which
 * needs inventory.write. Returns the member id and whether the caller may skip the deadline.
 */
async function target(c: Context<AppEnv>, memberId: string | undefined) {
  const privileged = c.var.permissions.includes("inventory.write");
  if (!memberId || memberId === c.var.member.id) return { memberId: c.var.member.id, privileged };
  if (!privileged) {
    throw new ApiError(
      403,
      "FORBIDDEN",
      "Nur der Vorstand darf für andere Mitglieder reservieren.",
    );
  }
  const [m] = await c.var.db
    .select({ id: members.id })
    .from(members)
    .where(eq(members.id, memberId));
  if (!m) throw memberNotFound();
  return { memberId, privileged };
}

/** Free units of an item per upcoming game (SPEC-reservations), mounted at /inventory/items. */
export const availabilityRoutes = securedRouter().get(
  "/:id/availability",
  requirePermission("inventory.read"),
  validate("param", IdParam),
  async (c) => {
    const { db, config, member, permissions } = c.var;
    const privileged = permissions.includes("inventory.write");
    const item = await visibleItem(db, c.req.valid("param").id, privileged);
    const games = await availability(db, item, member.id, privileged, config.now());
    return c.json({ itemId: item.id, inStock: item.quantities.inStock, games });
  },
);

/** Members reserve gear for a game (SPEC-reservations). */
export const reservationRoutes = securedRouter()
  .get("/mine", requirePermission("inventory.reserve"), async (c) => {
    const { db, config, member, permissions } = c.var;
    const privileged = permissions.includes("inventory.write");
    return c.json(await myReservations(db, member.id, privileged, config.now()));
  })
  .put(
    "/",
    requirePermission("inventory.reserve"),
    validate(
      "json",
      z.object({
        gameId: z.uuid(),
        itemId: z.uuid(),
        quantity: z.number().int().min(1).max(9999),
        memberId: z.uuid().optional(),
      }),
    ),
    async (c) => {
      const { db, config, member } = c.var;
      const { memberId, ...body } = c.req.valid("json");
      const who = await target(c, memberId);
      const saved = await saveReservation(db, {
        ...body,
        ...who,
        by: member.id,
        now: config.now(),
      });
      return c.json({
        id: saved.id,
        gameId: saved.gameId,
        itemId: saved.itemId,
        memberId: saved.memberId,
        quantity: saved.quantity,
      });
    },
  )
  .delete("/:id", requirePermission("inventory.reserve"), validate("param", IdParam), async (c) => {
    const { db, config, member, permissions } = c.var;
    await removeReservation(db, {
      id: c.req.valid("param").id,
      memberId: member.id,
      privileged: permissions.includes("inventory.write"),
      now: config.now(),
    });
    return c.body(null, 204);
  });

/** Packing list per game for the Vorstand (SPEC-reservations), mounted at /inventory/games. */
export const packingRoutes = securedRouter().get(
  "/:id/reservations",
  requirePermission("inventory.write"),
  validate("param", IdParam),
  async (c) => c.json(await packingList(c.var.db, c.req.valid("param").id)),
);
