import { asc, eq, sql } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { fields } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { fieldExists, fieldInUse, fieldNotFound, isUniqueViolation } from "./errors.js";

const IdParam = z.object({ id: z.uuid() });
const Name = z.string().trim().min(1).max(60);
const Address = z.string().trim().min(1).max(200);
const Notes = z.string().trim().max(500);

/** True when any game uses the field (explicit table names, see time/activities.ts). */
const inUse = sql<boolean>`exists (select 1 from "games" g where g."field_id" = "fields"."id")`;

export async function findField(db: Db, id: string) {
  const [row] = await db.select().from(fields).where(eq(fields.id, id));
  return row;
}

/** Playing fields (SPEC-calendar): everyone reads the active ones, the Vorstand maintains them. */
export const fieldRoutes = securedRouter()
  .get(
    "/",
    requirePermission("calendar.read"),
    validate("query", z.object({ all: z.enum(["true", "false"]).optional() })),
    async (c) => {
      const all = c.req.valid("query").all === "true";
      if (all && !c.var.permissions.includes("calendar.write")) {
        throw new ApiError(403, "FORBIDDEN", "Keine Berechtigung.");
      }
      const base = {
        id: fields.id,
        name: fields.name,
        address: fields.address,
        notes: fields.notes,
        active: fields.active,
      };
      const rows = await c.var.db
        .select(all ? { ...base, inUse } : base)
        .from(fields)
        .where(all ? undefined : eq(fields.active, true))
        .orderBy(asc(fields.name));
      return c.json(rows);
    },
  )
  .post(
    "/",
    requirePermission("calendar.write"),
    validate("json", z.object({ name: Name, address: Address, notes: Notes.optional() })),
    async (c) => {
      const body = c.req.valid("json");
      try {
        const [created] = await c.var.db
          .insert(fields)
          .values({ ...body, notes: body.notes || null })
          .returning();
        return c.json(created, 201);
      } catch (err) {
        if (isUniqueViolation(err)) throw fieldExists(body.name);
        throw err;
      }
    },
  )
  .patch(
    "/:id",
    requirePermission("calendar.write"),
    validate("param", IdParam),
    validate(
      "json",
      z
        .object({
          name: Name.optional(),
          address: Address.optional(),
          notes: Notes.nullable().optional(),
          active: z.boolean().optional(),
        })
        .refine((v) => Object.values(v).some((x) => x !== undefined), {
          message: "Nichts zu ändern.",
        }),
    ),
    async (c) => {
      const changes = c.req.valid("json");
      if (changes.notes === "") changes.notes = null;
      try {
        const [updated] = await c.var.db
          .update(fields)
          .set(changes)
          .where(eq(fields.id, c.req.valid("param").id))
          .returning();
        if (!updated) throw fieldNotFound();
        return c.json(updated);
      } catch (err) {
        if (isUniqueViolation(err)) throw fieldExists(changes.name ?? "");
        throw err;
      }
    },
  )
  .delete("/:id", requirePermission("calendar.write"), validate("param", IdParam), async (c) => {
    const id = c.req.valid("param").id;
    const db = c.var.db;
    const [row] = await db.select({ id: fields.id, inUse }).from(fields).where(eq(fields.id, id));
    if (!row) throw fieldNotFound();
    if (row.inUse) throw fieldInUse();
    await db.delete(fields).where(eq(fields.id, id));
    return c.body(null, 204);
  });
