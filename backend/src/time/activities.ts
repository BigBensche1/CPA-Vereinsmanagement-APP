import { asc, eq, max, sql } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { timeActivities } from "../db/schema.js";
import { recruitPointsMilli, setRecruitPointsMilli } from "../tokens/service.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";

const Name = z.string().trim().min(1).max(60);
const IdParam = z.object({ id: z.uuid() });
const PointsMode = z.enum(["NONE", "FLAT", "PER_HOUR"]);
/** Points in thousandths: 0.1 points = 100, max 1000 points. */
const PointsMilli = z.number().int().min(0).max(1_000_000);
const MinMinutes = z.number().int().min(15).max(1440).multipleOf(15).nullable();

/**
 * A point setup (`pointsMode` given) always replaces the minimum duration: kept only for FLAT and
 * cleared when left out, since the app doesn't send null fields. Other modes never keep one.
 */
function pointSetup<T extends { pointsMode?: string; minMinutes?: number | null }>(v: T): T {
  if (v.pointsMode === undefined) return v;
  return v.pointsMode === "FLAT"
    ? { ...v, minMinutes: v.minMinutes ?? null }
    : { ...v, minMinutes: null };
}

const notFound = () => new ApiError(404, "NOT_FOUND", "Tätigkeit nicht gefunden.");
const duplicate = (name: string) =>
  new ApiError(409, "ACTIVITY_EXISTS", `Die Tätigkeit „${name}“ gibt es bereits.`);

/** Postgres unique violation, also when wrapped by drizzle. */
function isUniqueViolation(err: unknown): boolean {
  const e = err as { code?: string; cause?: { code?: string } };
  return e?.code === "23505" || e?.cause?.code === "23505";
}

/**
 * True when any entry uses the activity. Written with explicit table names: drizzle leaves columns
 * unqualified in single-table selects, which would make "id" resolve to time_entries.id here.
 */
const inUse = sql<boolean>`exists (select 1 from "time_entries" te where te."activity_id" = "time_activities"."id")`;

export async function listActivities(db: Db, includeInactive: boolean) {
  const rows = await db
    .select({
      id: timeActivities.id,
      name: timeActivities.name,
      noteRequired: timeActivities.noteRequired,
      active: timeActivities.active,
      sortOrder: timeActivities.sortOrder,
      pointsMode: timeActivities.pointsMode,
      pointsMilli: timeActivities.pointsMilli,
      minMinutes: timeActivities.minMinutes,
      inUse,
    })
    .from(timeActivities)
    .where(includeInactive ? undefined : eq(timeActivities.active, true))
    .orderBy(asc(timeActivities.sortOrder), asc(timeActivities.name));
  if (includeInactive) return rows;
  return rows.map((r) => ({
    id: r.id,
    name: r.name,
    noteRequired: r.noteRequired,
    active: r.active,
    sortOrder: r.sortOrder,
  }));
}

/** Active activity by id, or undefined (used by entries to validate the choice). */
export async function findActivity(db: Db, id: string) {
  const [row] = await db.select().from(timeActivities).where(eq(timeActivities.id, id));
  return row;
}

/**
 * Activity list (SPEC-time-tracking): everyone reads the active ones, the Vorstand maintains it,
 * incl. the point setup (SPEC-token-points), which only the Vorstand sees (`?all=true`).
 */
export const activityRoutes = securedRouter()
  .get("/settings", requirePermission("time.all.write"), async (c) =>
    c.json({ recruitPointsMilli: await recruitPointsMilli(c.var.db) }),
  )
  .put(
    "/settings",
    requirePermission("time.all.write"),
    validate("json", z.object({ recruitPointsMilli: PointsMilli })),
    async (c) => {
      const { recruitPointsMilli: value } = c.req.valid("json");
      await setRecruitPointsMilli(c.var.db, value);
      return c.json({ recruitPointsMilli: value });
    },
  )
  .get(
    "/",
    requirePermission("time.own.read"),
    validate("query", z.object({ all: z.enum(["true", "false"]).optional() })),
    async (c) => {
      const all = c.req.valid("query").all === "true";
      if (all && !c.var.permissions.includes("time.all.write")) {
        throw new ApiError(403, "FORBIDDEN", "Keine Berechtigung.");
      }
      return c.json(await listActivities(c.var.db, all));
    },
  )
  .post(
    "/",
    requirePermission("time.all.write"),
    validate(
      "json",
      z.object({
        name: Name,
        noteRequired: z.boolean().default(false),
        pointsMode: PointsMode.default("NONE"),
        pointsMilli: PointsMilli.default(0),
        minMinutes: MinMinutes.default(null),
      }),
    ),
    async (c) => {
      const { name, ...rest } = pointSetup(c.req.valid("json"));
      const db = c.var.db;
      try {
        const [created] = await db.transaction(async (tx) => {
          const [last] = await tx.select({ n: max(timeActivities.sortOrder) }).from(timeActivities);
          return tx
            .insert(timeActivities)
            .values({ name, ...rest, sortOrder: (last?.n ?? 0) + 1 })
            .returning();
        });
        return c.json(created, 201);
      } catch (err) {
        if (isUniqueViolation(err)) throw duplicate(name);
        throw err;
      }
    },
  )
  .patch(
    "/:id",
    requirePermission("time.all.write"),
    validate("param", IdParam),
    validate(
      "json",
      z
        .object({
          name: Name.optional(),
          noteRequired: z.boolean().optional(),
          active: z.boolean().optional(),
          sortOrder: z.number().int().min(1).max(10_000).optional(),
          pointsMode: PointsMode.optional(),
          pointsMilli: PointsMilli.optional(),
          minMinutes: MinMinutes.optional(),
        })
        .refine((v) => Object.values(v).some((x) => x !== undefined), {
          message: "Nichts zu ändern.",
        }),
    ),
    async (c) => {
      const changes = pointSetup(c.req.valid("json"));
      try {
        const [updated] = await c.var.db
          .update(timeActivities)
          .set(changes)
          .where(eq(timeActivities.id, c.req.valid("param").id))
          .returning();
        if (!updated) throw notFound();
        return c.json(updated);
      } catch (err) {
        if (isUniqueViolation(err)) throw duplicate(changes.name ?? "");
        throw err;
      }
    },
  )
  .delete("/:id", requirePermission("time.all.write"), validate("param", IdParam), async (c) => {
    const id = c.req.valid("param").id;
    const db = c.var.db;
    const [row] = await db
      .select({ id: timeActivities.id, inUse })
      .from(timeActivities)
      .where(eq(timeActivities.id, id));
    if (!row) throw notFound();
    if (row.inUse) {
      throw new ApiError(
        409,
        "ACTIVITY_IN_USE",
        "Die Tätigkeit wird in Einträgen verwendet. Bitte deaktivieren statt löschen.",
      );
    }
    await db.delete(timeActivities).where(eq(timeActivities.id, id));
    return c.body(null, 204);
  });
