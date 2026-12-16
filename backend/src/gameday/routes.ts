import { z } from "zod";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import {
  closeGameDay,
  handOut,
  markPaid,
  returnLending,
  undoHandOut,
  unmarkPaid,
} from "./handouts.js";
import { gameDayView, reopen, setPin, unlock } from "./service.js";

const IdParam = z.object({ id: z.uuid() });
const PaymentParam = z.object({ id: z.uuid(), memberId: z.uuid() });
const ItemPaymentParam = PaymentParam.extend({ itemId: z.uuid() });
const Qty = z.number().int().min(0).max(10_000);

type Vars = {
  member: { id: string };
  permissions: readonly string[];
  config: { now: () => Date };
};

/** Who records: the Vorstand (inventory.write) without PIN, everyone else with the day PIN. */
const actor = (v: Vars) => ({
  memberId: v.member.id,
  privileged: v.permissions.includes("inventory.write"),
  now: v.config.now(),
});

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
    requirePermission("calendar.help"),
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
  )
  .post(
    "/:id/handouts",
    requirePermission("calendar.help"),
    validate("param", IdParam),
    validate("json", z.object({ memberId: z.uuid(), itemId: z.uuid(), quantity: Qty.min(1) })),
    async (c) => {
      const body = c.req.valid("json");
      const lending = await handOut(c.var.db, {
        ...actor(c.var),
        gameId: c.req.valid("param").id,
        borrowerId: body.memberId,
        itemId: body.itemId,
        quantity: body.quantity,
      });
      return c.json(lending, 201);
    },
  )
  .put(
    "/:id/payments/:memberId",
    requirePermission("calendar.help"),
    validate("param", PaymentParam),
    async (c) => {
      const { id, memberId } = c.req.valid("param");
      return c.json(
        await markPaid(c.var.db, { ...actor(c.var), gameId: id, borrowerId: memberId }),
      );
    },
  )
  .delete(
    "/:id/payments/:memberId",
    requirePermission("calendar.help"),
    validate("param", PaymentParam),
    async (c) => {
      const { id, memberId } = c.req.valid("param");
      await unmarkPaid(c.var.db, { ...actor(c.var), gameId: id, borrowerId: memberId });
      return c.body(null, 204);
    },
  )
  .put(
    "/:id/payments/:memberId/items/:itemId",
    requirePermission("calendar.help"),
    validate("param", ItemPaymentParam),
    async (c) => {
      const { id, memberId, itemId } = c.req.valid("param");
      return c.json(
        await markPaid(c.var.db, { ...actor(c.var), gameId: id, borrowerId: memberId, itemId }),
      );
    },
  )
  .delete(
    "/:id/payments/:memberId/items/:itemId",
    requirePermission("calendar.help"),
    validate("param", ItemPaymentParam),
    async (c) => {
      const { id, memberId, itemId } = c.req.valid("param");
      await unmarkPaid(c.var.db, { ...actor(c.var), gameId: id, borrowerId: memberId, itemId });
      return c.body(null, 204);
    },
  )
  .put(
    "/:id/payments/:memberId/game",
    requirePermission("calendar.help"),
    validate("param", PaymentParam),
    async (c) => {
      const { id, memberId } = c.req.valid("param");
      return c.json(
        await markPaid(c.var.db, { ...actor(c.var), gameId: id, borrowerId: memberId, game: true }),
      );
    },
  )
  .delete(
    "/:id/payments/:memberId/game",
    requirePermission("calendar.help"),
    validate("param", PaymentParam),
    async (c) => {
      const { id, memberId } = c.req.valid("param");
      await unmarkPaid(c.var.db, { ...actor(c.var), gameId: id, borrowerId: memberId, game: true });
      return c.body(null, 204);
    },
  )
  .post("/:id/close", requirePermission("calendar.help"), validate("param", IdParam), async (c) => {
    await closeGameDay(c.var.db, { ...actor(c.var), gameId: c.req.valid("param").id });
    return c.body(null, 204);
  });

/** Single hand-outs: undo a mistake or take it back (SPEC-game-day), mounted at /gameday/lendings. */
export const lendingRoutes = securedRouter()
  .delete("/:id", requirePermission("calendar.help"), validate("param", IdParam), async (c) => {
    await undoHandOut(c.var.db, { ...actor(c.var), lendingId: c.req.valid("param").id });
    return c.body(null, 204);
  })
  .post(
    "/:id/return",
    requirePermission("calendar.help"),
    validate("param", IdParam),
    validate("json", z.object({ returned: Qty, repair: Qty, lost: Qty })),
    async (c) => {
      const body = c.req.valid("json");
      return c.json(
        await returnLending(c.var.db, {
          ...actor(c.var),
          lendingId: c.req.valid("param").id,
          ...body,
        }),
      );
    },
  );
