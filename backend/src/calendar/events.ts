import { and, asc, eq, gte, lt, or, sql } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { clubEventColorEnum, clubEventKindEnum, clubEvents, fields, games } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";

/** Vereinskalender (SPEC-club-calendar): club dates by the Vorstand, shown with games to Mitglieder. */
const eventNotFound = () => new ApiError(404, "NOT_FOUND", "Termin nicht gefunden.");
const endBeforeStart = () =>
  new ApiError(400, "VALIDATION", "Das Ende darf nicht vor dem Beginn liegen.");

/** Longest range one agenda call may cover (a list of 12 past months plus a bit). */
const MAX_RANGE_DAYS = 400;
const DAY_MS = 86_400_000;

type EventRow = typeof clubEvents.$inferSelect;
const toEvent = (e: EventRow) => ({
  id: e.id,
  title: e.title,
  kind: e.kind,
  color: e.color,
  startsAt: e.startsAt,
  endsAt: e.endsAt,
  allDay: e.allDay,
  place: e.place,
  description: e.description,
  vorstandOnly: e.vorstandOnly,
});

/** Vorstand-only dates are hidden unless the caller may edit the calendar. */
const visible = (canWrite: boolean) => (canWrite ? undefined : eq(clubEvents.vorstandOnly, false));

export async function findEvent(db: Db, id: string, canWrite: boolean) {
  const [row] = await db
    .select()
    .from(clubEvents)
    .where(and(eq(clubEvents.id, id), visible(canWrite)));
  if (!row) throw eventNotFound();
  return toEvent(row);
}

/**
 * Club dates and games that overlap [from, to), soonest first. Games carry the field name and
 * whether they are cancelled; the app opens the game detail for them.
 */
export async function agenda(db: Db, from: Date, to: Date, canWrite: boolean) {
  const events = await db
    .select()
    .from(clubEvents)
    .where(
      and(
        visible(canWrite),
        lt(clubEvents.startsAt, to),
        or(
          gte(clubEvents.startsAt, from),
          gte(sql`coalesce(${clubEvents.endsAt}, ${clubEvents.startsAt})`, from),
        ),
      ),
    )
    .orderBy(asc(clubEvents.startsAt));
  const gameRows = await db
    .select({
      id: games.id,
      startsAt: games.startsAt,
      endsAt: games.endsAt,
      cancelledAt: games.cancelledAt,
      fieldName: fields.name,
    })
    .from(games)
    .innerJoin(fields, eq(games.fieldId, fields.id))
    .where(
      and(
        lt(games.startsAt, to),
        or(
          gte(games.startsAt, from),
          and(sql`${games.endsAt} is not null`, gte(games.endsAt, from)),
        ),
      ),
    )
    .orderBy(asc(games.startsAt));
  const items = [
    ...events.map((e) => ({ type: "EVENT" as const, ...toEvent(e) })),
    ...gameRows.map((g) => ({
      type: "GAME" as const,
      id: g.id,
      startsAt: g.startsAt,
      endsAt: g.endsAt,
      fieldName: g.fieldName,
      cancelled: g.cancelledAt !== null,
    })),
  ];
  return items.sort((a, b) => a.startsAt.getTime() - b.startsAt.getTime());
}

const EventBody = z.object({
  title: z.string().trim().min(1).max(100),
  kind: z.enum(clubEventKindEnum.enumValues),
  color: z.enum(clubEventColorEnum.enumValues),
  startsAt: z.coerce.date(),
  endsAt: z.coerce.date().nullable().optional(),
  allDay: z.boolean().default(false),
  place: z.string().trim().max(200).nullable().optional(),
  description: z.string().trim().max(2000).nullable().optional(),
  vorstandOnly: z.boolean().default(false),
});

/** Empty optional texts are stored as null. */
const orNull = (v: string | null | undefined) => (v ? v : null);

function checkRange(startsAt: Date, endsAt: Date | null | undefined) {
  if (endsAt && endsAt < startsAt) throw endBeforeStart();
}

const IdParam = z.object({ id: z.uuid() });

/** Mounted at /calendar/events. */
export const clubEventRoutes = securedRouter()
  .get("/:id", requirePermission("club.read"), validate("param", IdParam), async (c) =>
    c.json(
      await findEvent(
        c.var.db,
        c.req.valid("param").id,
        c.var.permissions.includes("calendar.write"),
      ),
    ),
  )
  .post("/", requirePermission("calendar.write"), validate("json", EventBody), async (c) => {
    const body = c.req.valid("json");
    checkRange(body.startsAt, body.endsAt);
    const [row] = await c.var.db
      .insert(clubEvents)
      .values({
        ...body,
        endsAt: body.endsAt ?? null,
        place: orNull(body.place),
        description: orNull(body.description),
        createdBy: c.var.member.id,
        updatedBy: c.var.member.id,
      })
      .returning();
    return c.json(toEvent(row!), 201);
  })
  .patch(
    "/:id",
    requirePermission("calendar.write"),
    validate("param", IdParam),
    validate(
      "json",
      EventBody.partial().refine((b) => Object.keys(b).length > 0, { message: "Keine Änderung." }),
    ),
    async (c) => {
      const { db, member } = c.var;
      const id = c.req.valid("param").id;
      const body = c.req.valid("json");
      const old = await findEvent(db, id, true);
      checkRange(
        body.startsAt ?? old.startsAt,
        body.endsAt === undefined ? old.endsAt : body.endsAt,
      );
      const [row] = await db
        .update(clubEvents)
        .set({
          ...body,
          ...(body.place !== undefined ? { place: orNull(body.place) } : {}),
          ...(body.description !== undefined ? { description: orNull(body.description) } : {}),
          updatedBy: member.id,
        })
        .where(eq(clubEvents.id, id))
        .returning();
      return c.json(toEvent(row!));
    },
  )
  .delete("/:id", requirePermission("calendar.write"), validate("param", IdParam), async (c) => {
    const [row] = await c.var.db
      .delete(clubEvents)
      .where(eq(clubEvents.id, c.req.valid("param").id))
      .returning({ id: clubEvents.id });
    if (!row) throw eventNotFound();
    return c.body(null, 204);
  });

/** Mounted at /calendar/agenda: club dates + games for a range (month tile, list). */
export const agendaRoutes = securedRouter().get(
  "/",
  requirePermission("club.read"),
  validate(
    "query",
    z
      .object({ from: z.coerce.date(), to: z.coerce.date() })
      .refine(
        (q) => q.to > q.from && q.to.getTime() - q.from.getTime() <= MAX_RANGE_DAYS * DAY_MS,
        {
          message: `Zeitraum muss positiv und höchstens ${MAX_RANGE_DAYS} Tage lang sein.`,
        },
      ),
  ),
  async (c) => {
    const { from, to } = c.req.valid("query");
    return c.json(await agenda(c.var.db, from, to, c.var.permissions.includes("calendar.write")));
  },
);
