import { and, asc, eq, isNotNull, max, sql } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { inventoryCategories, inventoryItems } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import {
  categoryExists,
  categoryInUse,
  categoryNotFound,
  isUniqueViolation,
  jouleNotAllowed,
} from "./errors.js";

const IdParam = z.object({ id: z.uuid() });
const Name = z.string().trim().min(1).max(40);

/** True when any item (archived too) is in the category; explicit table names, see time/activities.ts. */
const inUse = sql<boolean>`exists (select 1 from "inventory_items" ii where ii."category_id" = "inventory_categories"."id")`;

export async function findCategory(db: Db, id: string) {
  const [row] = await db.select().from(inventoryCategories).where(eq(inventoryCategories.id, id));
  return row;
}

/** Stock categories (SPEC-inventory): everyone reads the active ones, the Vorstand maintains them. */
export const categoryRoutes = securedRouter()
  .get(
    "/",
    requirePermission("inventory.read"),
    validate("query", z.object({ all: z.enum(["true", "false"]).optional() })),
    async (c) => {
      const all = c.req.valid("query").all === "true";
      if (all && !c.var.permissions.includes("inventory.write")) {
        throw new ApiError(403, "FORBIDDEN", "Keine Berechtigung.");
      }
      const base = {
        id: inventoryCategories.id,
        name: inventoryCategories.name,
        isWeapon: inventoryCategories.isWeapon,
        sortOrder: inventoryCategories.sortOrder,
        active: inventoryCategories.active,
      };
      const rows = await c.var.db
        .select(all ? { ...base, inUse } : base)
        .from(inventoryCategories)
        .where(all ? undefined : eq(inventoryCategories.active, true))
        .orderBy(asc(inventoryCategories.sortOrder), asc(inventoryCategories.name));
      return c.json(rows);
    },
  )
  .post(
    "/",
    requirePermission("inventory.write"),
    validate("json", z.object({ name: Name, isWeapon: z.boolean().default(false) })),
    async (c) => {
      const { name, isWeapon } = c.req.valid("json");
      try {
        const [created] = await c.var.db.transaction(async (tx) => {
          const [last] = await tx
            .select({ n: max(inventoryCategories.sortOrder) })
            .from(inventoryCategories);
          return tx
            .insert(inventoryCategories)
            .values({ name, isWeapon, sortOrder: (last?.n ?? 0) + 1 })
            .returning();
        });
        return c.json(created, 201);
      } catch (err) {
        if (isUniqueViolation(err)) throw categoryExists(name);
        throw err;
      }
    },
  )
  .patch(
    "/:id",
    requirePermission("inventory.write"),
    validate("param", IdParam),
    validate(
      "json",
      z
        .object({
          name: Name.optional(),
          isWeapon: z.boolean().optional(),
          active: z.boolean().optional(),
          sortOrder: z.number().int().min(1).max(10_000).optional(),
        })
        .refine((v) => Object.values(v).some((x) => x !== undefined), {
          message: "Nichts zu ändern.",
        }),
    ),
    async (c) => {
      const changes = c.req.valid("json");
      const id = c.req.valid("param").id;
      const db = c.var.db;
      if (changes.isWeapon === false) {
        const [withJoule] = await db
          .select({ id: inventoryItems.id })
          .from(inventoryItems)
          .where(and(eq(inventoryItems.categoryId, id), isNotNull(inventoryItems.joule)))
          .limit(1);
        if (withJoule) {
          throw jouleNotAllowed(
            "Artikel dieser Kategorie haben Joule-Werte. Bitte zuerst dort entfernen.",
          );
        }
      }
      try {
        const [updated] = await db
          .update(inventoryCategories)
          .set(changes)
          .where(eq(inventoryCategories.id, id))
          .returning();
        if (!updated) throw categoryNotFound();
        return c.json(updated);
      } catch (err) {
        if (isUniqueViolation(err)) throw categoryExists(changes.name ?? "");
        throw err;
      }
    },
  )
  .delete("/:id", requirePermission("inventory.write"), validate("param", IdParam), async (c) => {
    const id = c.req.valid("param").id;
    const db = c.var.db;
    const [row] = await db
      .select({ id: inventoryCategories.id, inUse })
      .from(inventoryCategories)
      .where(eq(inventoryCategories.id, id));
    if (!row) throw categoryNotFound();
    if (row.inUse) throw categoryInUse();
    await db.delete(inventoryCategories).where(eq(inventoryCategories.id, id));
    return c.body(null, 204);
  });
