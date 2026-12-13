import { asc, eq, max, sql } from "drizzle-orm";
import { z } from "zod";
import { financeCategories } from "../db/schema.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import {
  categoryExists,
  categoryInUse,
  categoryNotFound,
  isUniqueViolation,
  systemCategory,
} from "./errors.js";

const IdParam = z.object({ id: z.uuid() });
const Name = z.string().trim().min(1).max(40);
const Type = z.enum(["INCOME", "EXPENSE"]);

/** True when any booking (cancelled too) uses the category; explicit table names, see time/activities.ts. */
const inUse = sql<boolean>`exists (select 1 from "finance_bookings" fb where fb."category_id" = "finance_categories"."id")`;

const columns = {
  id: financeCategories.id,
  type: financeCategories.type,
  name: financeCategories.name,
  sortOrder: financeCategories.sortOrder,
  active: financeCategories.active,
  systemKey: financeCategories.systemKey,
};

/**
 * Finance categories (SPEC-finances): Kassenwart and Vorstand read both lists, only the
 * Kassenwart maintains them. One list per type, sorted by sort order.
 */
export const financeCategoryRoutes = securedRouter()
  .get(
    "/",
    requirePermission("finance.read"),
    validate("query", z.object({ all: z.enum(["true", "false"]).optional() })),
    async (c) => {
      const all = c.req.valid("query").all === "true";
      const rows = await c.var.db
        .select({ ...columns, inUse })
        .from(financeCategories)
        .where(all ? undefined : eq(financeCategories.active, true))
        .orderBy(
          asc(financeCategories.type),
          asc(financeCategories.sortOrder),
          asc(financeCategories.name),
        );
      return c.json(rows);
    },
  )
  .post(
    "/",
    requirePermission("finance.write"),
    validate("json", z.object({ type: Type, name: Name })),
    async (c) => {
      const { type, name } = c.req.valid("json");
      try {
        const [created] = await c.var.db.transaction(async (tx) => {
          const [last] = await tx
            .select({ n: max(financeCategories.sortOrder) })
            .from(financeCategories)
            .where(eq(financeCategories.type, type));
          return tx
            .insert(financeCategories)
            .values({ type, name, sortOrder: (last?.n ?? 0) + 1 })
            .returning(columns);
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
    requirePermission("finance.write"),
    validate("param", IdParam),
    validate(
      "json",
      z
        .object({
          name: Name.optional(),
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
      if (changes.active === false) {
        const [row] = await db
          .select({ systemKey: financeCategories.systemKey })
          .from(financeCategories)
          .where(eq(financeCategories.id, id));
        if (!row) throw categoryNotFound();
        if (row.systemKey) throw systemCategory();
      }
      try {
        const [updated] = await db
          .update(financeCategories)
          .set(changes)
          .where(eq(financeCategories.id, id))
          .returning(columns);
        if (!updated) throw categoryNotFound();
        return c.json(updated);
      } catch (err) {
        if (isUniqueViolation(err)) throw categoryExists(changes.name ?? "");
        throw err;
      }
    },
  )
  .delete("/:id", requirePermission("finance.write"), validate("param", IdParam), async (c) => {
    const id = c.req.valid("param").id;
    const db = c.var.db;
    const [row] = await db
      .select({ systemKey: financeCategories.systemKey, inUse })
      .from(financeCategories)
      .where(eq(financeCategories.id, id));
    if (!row) throw categoryNotFound();
    if (row.systemKey) throw systemCategory();
    if (row.inUse) throw categoryInUse();
    await db.delete(financeCategories).where(eq(financeCategories.id, id));
    return c.body(null, 204);
  });
