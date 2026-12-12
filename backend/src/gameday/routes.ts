import { z } from "zod";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { gameDayView, reopen, setPin, unlock } from "./service.js";

const IdParam = z.object({ id: z.uuid() });

/** Game day with day PIN, hand-outs and returns (SPEC-game-day), mounted at /gameday/games. */
export const gameDayRoutes = securedRouter()
  .get("/:id", requirePermission("calendar.read"), validate("param", IdParam), async (c) => {
    const { db, config, member, permissions } = c.var;
    return c.json(
      await gameDayView(db, {
        gameId: c.req.valid("param").id,
        memberId: member.id,
        privileged: permissions.includes("inventory.write"),
        now: config.now(),
      }),
    );
  })
  .put(
    "/:id/pin",
    requirePermission("inventory.write"),
    validate("param", IdParam),
    validate(
      "json",
      z.object({ pin: z.string().regex(/^\d{4,6}$/, "Die PIN hat 4 bis 6 Ziffern.") }),
    ),
    async (c) => {
      const { db, config, member } = c.var;
      await setPin(db, {
        gameId: c.req.valid("param").id,
        pin: c.req.valid("json").pin,
        by: member.id,
        now: config.now(),
      });
      return c.body(null, 204);
    },
  )
  .post(
    "/:id/unlock",
    requirePermission("calendar.read"),
    validate("param", IdParam),
    validate("json", z.object({ pin: z.string().min(1).max(12) })),
    async (c) => {
      const { db, config, member } = c.var;
      await unlock(db, {
        gameId: c.req.valid("param").id,
        memberId: member.id,
        pin: c.req.valid("json").pin,
        now: config.now(),
      });
      return c.body(null, 204);
    },
  )
  .post(
    "/:id/reopen",
    requirePermission("inventory.write"),
    validate("param", IdParam),
    async (c) => {
      const { db, config } = c.var;
      await reopen(db, { gameId: c.req.valid("param").id, now: config.now() });
      return c.body(null, 204);
    },
  );
