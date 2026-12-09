import { z } from "zod";
import type { Context } from "hono";
import type { AppEnv } from "../create-app.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { isCalendarDate, todayInVienna, yearRange } from "./dates.js";
import {
  createEntry,
  deleteEntry,
  listEntries,
  summary,
  updateEntry,
  type Actor,
} from "./service.js";

const WorkDate = z
  .string()
  .refine(isCalendarDate, { message: "Datum im Format JJJJ-MM-TT erwartet." });
const Minutes = z
  .number()
  .int()
  .min(15, { message: "Mindestens 15 Minuten." })
  .max(1440, { message: "Höchstens 24 Stunden." })
  .multipleOf(15, { message: "Nur in 15-Minuten-Schritten." });
const Note = z.string().max(500).nullable();

export const EntrySchema = z.object({
  workDate: WorkDate,
  minutes: Minutes,
  activityId: z.uuid(),
  note: Note.optional(),
});
const EntryPatch = EntrySchema.partial().refine(
  (v) => Object.values(v).some((x) => x !== undefined),
  { message: "Nichts zu ändern." },
);
export const YearQuery = z.object({
  year: z.coerce.number().int().min(2000).max(2100).optional(),
});
const IdParam = z.object({ id: z.uuid() });

export function actorOf(c: Context<AppEnv>): Actor {
  return { id: c.var.member.id, canWriteAll: c.var.permissions.includes("time.all.write") };
}

export function yearOf(c: Context<AppEnv>, year: number | undefined) {
  return yearRange(year ?? Number(todayInVienna(c.var.config.now()).slice(0, 4)));
}

/** The member's own hours (SPEC-time-tracking). */
export const entryRoutes = securedRouter()
  .get("/", requirePermission("time.own.read"), validate("query", YearQuery), async (c) => {
    const range = yearOf(c, c.req.valid("query").year);
    return c.json(
      await listEntries(c.var.db, c.var.member.id, range, actorOf(c), c.var.config.now()),
    );
  })
  .post(
    "/",
    requirePermission("time.own.write"),
    validate("json", EntrySchema.extend({ memberId: z.uuid().optional() })),
    async (c) => {
      const { memberId, ...input } = c.req.valid("json");
      const actor = actorOf(c);
      if (memberId && memberId !== actor.id && !actor.canWriteAll) {
        throw new ApiError(403, "FORBIDDEN", "Keine Berechtigung.");
      }
      const id = await createEntry(
        c.var.db,
        actor,
        memberId ?? actor.id,
        input,
        c.var.config.now(),
      );
      return c.json({ id }, 201);
    },
  )
  .patch(
    "/:id",
    requirePermission("time.own.write"),
    validate("param", IdParam),
    validate("json", EntryPatch),
    async (c) => {
      const id = c.req.valid("param").id;
      await updateEntry(c.var.db, actorOf(c), id, c.req.valid("json"), c.var.config.now());
      return c.json({ id });
    },
  )
  .delete("/:id", requirePermission("time.own.write"), validate("param", IdParam), async (c) => {
    await deleteEntry(c.var.db, actorOf(c), c.req.valid("param").id, c.var.config.now());
    return c.body(null, 204);
  });

export const summaryRoutes = securedRouter().get(
  "/",
  requirePermission("time.own.read"),
  async (c) => c.json(await summary(c.var.db, c.var.member.id, c.var.config.now())),
);
