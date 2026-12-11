import { z } from "zod";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { visibleItem } from "./items.js";
import {
  availability,
  myReservations,
  removeReservation,
  saveReservation,
} from "./reservations-service.js";

const IdParam = z.object({ id: z.uuid() });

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
      }),
    ),
    async (c) => {
      const { db, config, member, permissions } = c.var;
      const body = c.req.valid("json");
      const saved = await saveReservation(db, {
        ...body,
        memberId: member.id,
        by: member.id,
        privileged: permissions.includes("inventory.write"),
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
    const { db, config, member } = c.var;
    await removeReservation(db, {
      id: c.req.valid("param").id,
      memberId: member.id,
      privileged: false,
      now: config.now(),
    });
    return c.body(null, 204);
  });
