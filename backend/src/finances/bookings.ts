import { and, eq, isNull } from "drizzle-orm";
import { z } from "zod";
import { financeBookings, financeCategories } from "../db/schema.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { isCalendarDate, todayInVienna } from "../time/dates.js";
import { validate } from "../validation.js";
import {
  alreadyCancelled,
  bookingNotFound,
  categoryInactive,
  categoryNotFound,
  categoryWrongType,
  futureDate,
} from "./errors.js";
import { getBooking, listBookings, summary, type BookingFilter } from "./service.js";

const Account = z.enum(["VEREINSKONTO", "BARKASSE"]);
const Kind = z.enum(["INCOME", "EXPENSE", "TRANSFER", "OPENING"]);
const Day = z.string().refine(isCalendarDate, { message: "Datum im Format JJJJ-MM-TT erwartet." });
const Amount = z
  .number()
  .int()
  .min(1, { message: "Der Betrag muss größer als 0 sein." })
  .max(99_999_999, { message: "Höchstens 999 999,99 €." });
const Note = z.string().trim().max(500).nullish();

const base = { account: Account, amountCents: Amount, bookedOn: Day, note: Note };
const BookingSchema = z.discriminatedUnion("kind", [
  z.object({ kind: z.literal("INCOME"), categoryId: z.uuid(), ...base }),
  z.object({ kind: z.literal("EXPENSE"), categoryId: z.uuid(), ...base }),
  z
    .object({ kind: z.literal("TRANSFER"), toAccount: Account, ...base })
    .refine((v) => v.toAccount !== v.account, {
      message: "Umbuchung braucht zwei verschiedene Konten.",
      path: ["toAccount"],
    }),
  z.object({ kind: z.literal("OPENING"), ...base }),
]);

export const FilterQuery = z.object({
  account: Account.optional(),
  kind: Kind.optional(),
  categoryId: z.uuid().optional(),
  month: z
    .string()
    .regex(/^\d{4}-(0[1-9]|1[0-2])$/, { message: "Monat im Format JJJJ-MM erwartet." })
    .optional(),
});

const IdParam = z.object({ id: z.uuid() });

/** Bookings, Storno and balances (SPEC-finances): Kassenwart books, Vorstand reads. */
export const financeBookingRoutes = securedRouter()
  .get("/", requirePermission("finance.read"), validate("query", FilterQuery), async (c) =>
    c.json(await listBookings(c.var.db, c.req.valid("query") as BookingFilter)),
  )
  .post("/", requirePermission("finance.write"), validate("json", BookingSchema), async (c) => {
    const input = c.req.valid("json");
    const db = c.var.db;
    if (input.bookedOn > todayInVienna(c.var.config.now())) throw futureDate();
    const categoryId = "categoryId" in input ? input.categoryId : null;
    if (categoryId) {
      const [category] = await db
        .select({ type: financeCategories.type, active: financeCategories.active })
        .from(financeCategories)
        .where(eq(financeCategories.id, categoryId));
      if (!category) throw categoryNotFound();
      if (category.type !== input.kind) throw categoryWrongType();
      if (!category.active) throw categoryInactive();
    }
    const [created] = await db
      .insert(financeBookings)
      .values({
        kind: input.kind,
        account: input.account,
        toAccount: "toAccount" in input ? input.toAccount : null,
        amountCents: input.amountCents,
        bookedOn: input.bookedOn,
        categoryId,
        note: input.note || null,
        createdBy: c.var.member.id,
      })
      .returning({ id: financeBookings.id });
    return c.json(await getBooking(db, created!.id), 201);
  })
  .post(
    "/:id/cancel",
    requirePermission("finance.write"),
    validate("param", IdParam),
    async (c) => {
      const id = c.req.valid("param").id;
      const db = c.var.db;
      const [cancelled] = await db
        .update(financeBookings)
        .set({ cancelledAt: c.var.config.now(), cancelledBy: c.var.member.id })
        .where(and(eq(financeBookings.id, id), isNull(financeBookings.cancelledAt)))
        .returning({ id: financeBookings.id });
      if (!cancelled) {
        if (await getBooking(db, id)) throw alreadyCancelled();
        throw bookingNotFound();
      }
      return c.json(await getBooking(db, id));
    },
  );

/** GET /finances/summary: both balances plus income/expense sums for the filter. */
export const financeSummaryRoutes = securedRouter().get(
  "/",
  requirePermission("finance.read"),
  validate("query", FilterQuery),
  async (c) => c.json(await summary(c.var.db, c.req.valid("query") as BookingFilter)),
);
