import { eq } from "drizzle-orm";
import { z } from "zod";
import { members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import {
  allBalances,
  cancelBooking,
  createBooking,
  findBooking,
  memberNotFound,
  tokenOverview,
} from "./service.js";

const IdParam = z.object({ id: z.uuid() });
const Amount = z.number().int().min(1).max(10_000);
const Reason = z.string().trim().min(1, { message: "Bitte einen Grund angeben." }).max(200);
const BookingSchema = z.discriminatedUnion("kind", [
  z.object({ kind: z.literal("spend"), amount: Amount, reason: Reason }),
  z.object({ kind: z.literal("bonus"), amount: Amount, reason: Reason }),
  z.object({
    kind: z.literal("correction"),
    amount: z
      .number()
      .int()
      .min(-10_000)
      .max(10_000)
      .refine((n) => n !== 0, { message: "Die Korrektur darf nicht 0 sein." }),
    reason: Reason,
  }),
]);

const forbidden = () =>
  new ApiError(403, "FORBIDDEN", "Bonus und Korrekturen darf nur der Vorstand buchen.");

/** CPA Tokens (SPEC-cpa-tokens). Permissions are checked per route. */
export const tokenRoutes = securedRouter()
  .get("/", requirePermission("tokens.own.read"), async (c) =>
    c.json(await tokenOverview(c.var.db, c.var.member.id)),
  )
  .get("/overview", requirePermission("tokens.all.read"), async (c) =>
    c.json(await allBalances(c.var.db)),
  )
  .get(
    "/members/:id",
    requirePermission("tokens.all.read"),
    validate("param", IdParam),
    async (c) => {
      const { db, permissions } = c.var;
      const id = c.req.valid("param").id;
      const [member] = await db
        .select({ id: members.id, displayName: members.displayName, status: members.status })
        .from(members)
        .where(eq(members.id, id));
      if (!member) throw memberNotFound();
      const { totalMinutes, minutesToNextToken, months, ...tokens } = await tokenOverview(db, id);
      // Hours only for those who may see everyone's hours (Vorstand), not for the Kassenwart.
      const hours = permissions.includes("time.all.read")
        ? { totalMinutes, minutesToNextToken, months }
        : {};
      return c.json({ member, ...tokens, ...hours });
    },
  )
  .post(
    "/members/:id/bookings",
    requirePermission("tokens.spend.write"),
    validate("param", IdParam),
    validate("json", BookingSchema),
    async (c) => {
      const input = c.req.valid("json");
      if (input.kind !== "spend" && !c.var.permissions.includes("tokens.all.write")) {
        throw forbidden();
      }
      const booking = await createBooking(
        c.var.db,
        c.req.valid("param").id,
        input,
        c.var.member.id,
      );
      return c.json(booking, 201);
    },
  )
  .post(
    "/bookings/:id/cancel",
    requirePermission("tokens.spend.write"),
    validate("param", IdParam),
    async (c) => {
      const { db, permissions, member, config } = c.var;
      const booking = await findBooking(db, c.req.valid("param").id);
      if (!booking) throw new ApiError(404, "NOT_FOUND", "Buchung nicht gefunden.");
      if (booking.kind !== "spend" && !permissions.includes("tokens.all.write")) throw forbidden();
      await cancelBooking(db, booking.id, member.id, config.now());
      return c.body(null, 204);
    },
  );
