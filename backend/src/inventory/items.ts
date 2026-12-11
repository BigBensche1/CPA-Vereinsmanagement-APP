import { eq } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { inventoryItems } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { findCategory } from "./categories.js";
import {
  categoryInactive,
  categoryNotFound,
  isUniqueViolation,
  itemInUse,
  itemNoExists,
  itemNotFound,
  jouleNotAllowed,
} from "./errors.js";
import {
  adjustInStock,
  findItem,
  hasReservations,
  listItems,
  MOVABLE,
  moveUnits,
} from "./service.js";

const IdParam = z.object({ id: z.uuid() });
const ItemNo = z.string().trim().min(1).max(20);
const Name = z.string().trim().min(1).max(80);
const Joule = z
  .number()
  .min(0)
  .max(99.99)
  .transform((j) => Math.round(j * 100) / 100);
const Cents = z.number().int().min(0).max(9_999_999);
const Notes = z.string().trim().max(1000);
const Quantity = z.number().int().min(1).max(9999);

const ItemSchema = z.object({
  categoryId: z.uuid(),
  itemNo: ItemNo,
  name: Name,
  joule: Joule.nullable().optional(),
  valueCents: Cents,
  lendingPriceCents: Cents.default(0),
  notes: Notes.optional(),
  quantity: Quantity,
});

const ItemPatchSchema = z
  .object({
    categoryId: z.uuid().optional(),
    itemNo: ItemNo.optional(),
    name: Name.optional(),
    joule: Joule.nullable().optional(),
    valueCents: Cents.optional(),
    lendingPriceCents: Cents.optional(),
    notes: Notes.nullable().optional(),
    archived: z.boolean().optional(),
  })
  .refine((v) => Object.values(v).some((x) => x !== undefined), { message: "Nichts zu ändern." });

const MoveSchema = z
  .object({ from: z.enum(MOVABLE), to: z.enum(MOVABLE), quantity: Quantity })
  .refine((v) => v.from !== v.to, { message: "Von und nach müssen verschieden sein." });

const AdjustSchema = z.object({
  inStockDelta: z
    .number()
    .int()
    .min(-9999)
    .max(9999)
    .refine((d) => d !== 0, { message: "Die Änderung darf nicht 0 sein." }),
});

/** The category for a new or changed item: must exist and be active; joule only for weapons. */
async function checkCategory(db: Db, categoryId: string, joule: number | null | undefined) {
  const category = await findCategory(db, categoryId);
  if (!category) throw categoryNotFound();
  if (!category.active) throw categoryInactive();
  if (joule != null && !category.isWeapon) throw jouleNotAllowed();
  return category;
}

/** Item detail for the caller: archived items exist only for the Vorstand. */
export async function visibleItem(db: Db, id: string, canWrite: boolean) {
  const item = await findItem(db, id);
  if (!item || (item.archived && !canWrite)) throw itemNotFound();
  return item;
}

/** Stock list (SPEC-inventory). Everyone reads, the Vorstand manages. */
export const itemRoutes = securedRouter()
  .get(
    "/",
    requirePermission("inventory.read"),
    validate(
      "query",
      z.object({
        category: z.uuid().optional(),
        q: z.string().trim().max(50).optional(),
        archived: z.enum(["true", "false"]).optional(),
      }),
    ),
    async (c) => {
      const { category, q, archived } = c.req.valid("query");
      const includeArchived = archived === "true";
      if (includeArchived && !c.var.permissions.includes("inventory.write")) {
        throw new ApiError(403, "FORBIDDEN", "Keine Berechtigung.");
      }
      return c.json(
        await listItems(c.var.db, { categoryId: category, q: q || undefined, includeArchived }),
      );
    },
  )
  .get("/:id", requirePermission("inventory.read"), validate("param", IdParam), async (c) => {
    const canWrite = c.var.permissions.includes("inventory.write");
    return c.json(await visibleItem(c.var.db, c.req.valid("param").id, canWrite));
  })
  .post("/", requirePermission("inventory.write"), validate("json", ItemSchema), async (c) => {
    const { quantity, notes, joule, ...body } = c.req.valid("json");
    const db = c.var.db;
    await checkCategory(db, body.categoryId, joule);
    try {
      const [created] = await db
        .insert(inventoryItems)
        .values({
          ...body,
          joule: joule ?? null,
          notes: notes || null,
          qtyInStock: quantity,
          createdBy: c.var.member.id,
        })
        .returning();
      return c.json(await findItem(db, created!.id), 201);
    } catch (err) {
      if (isUniqueViolation(err)) throw itemNoExists(body.itemNo);
      throw err;
    }
  })
  .patch(
    "/:id",
    requirePermission("inventory.write"),
    validate("param", IdParam),
    validate("json", ItemPatchSchema),
    async (c) => {
      const id = c.req.valid("param").id;
      const { archived, ...changes } = c.req.valid("json");
      const db = c.var.db;
      const current = await findItem(db, id);
      if (!current) throw itemNotFound();
      if (changes.categoryId !== undefined || changes.joule !== undefined) {
        const categoryId = changes.categoryId ?? current.category.id;
        const joule = changes.joule === undefined ? current.joule : changes.joule;
        if (categoryId === current.category.id) {
          if (joule != null && !current.category.isWeapon) throw jouleNotAllowed();
        } else {
          await checkCategory(db, categoryId, joule);
        }
      }
      const set = {
        ...changes,
        ...(changes.notes === "" ? { notes: null } : {}),
        // Archiving keeps the first archive time; unarchiving clears it.
        ...(archived === undefined || archived === current.archived
          ? {}
          : { archivedAt: archived ? new Date() : null }),
      };
      if (Object.keys(set).length === 0) return c.json(current);
      try {
        await db.update(inventoryItems).set(set).where(eq(inventoryItems.id, id));
      } catch (err) {
        if (isUniqueViolation(err)) throw itemNoExists(changes.itemNo ?? "");
        throw err;
      }
      return c.json(await findItem(db, id));
    },
  )
  .post(
    "/:id/move",
    requirePermission("inventory.write"),
    validate("param", IdParam),
    validate("json", MoveSchema),
    async (c) => {
      const id = c.req.valid("param").id;
      const moved = await moveUnits(c.var.db, id, c.req.valid("json"), c.var.config.now());
      if (!moved) throw itemNotFound();
      return c.json(await findItem(c.var.db, id));
    },
  )
  .post(
    "/:id/adjust",
    requirePermission("inventory.write"),
    validate("param", IdParam),
    validate("json", AdjustSchema),
    async (c) => {
      const id = c.req.valid("param").id;
      const { inStockDelta } = c.req.valid("json");
      if (!(await adjustInStock(c.var.db, id, inStockDelta, c.var.config.now()))) {
        throw itemNotFound();
      }
      return c.json(await findItem(c.var.db, id));
    },
  )
  .delete("/:id", requirePermission("inventory.write"), validate("param", IdParam), async (c) => {
    const id = c.req.valid("param").id;
    const db = c.var.db;
    const item = await findItem(db, id);
    if (!item) throw itemNotFound();
    // "Used": ever reserved (SPEC-reservations) or handed out.
    const used = item.quantities.reserved + item.quantities.deducted > 0;
    if (used || (await hasReservations(db, id))) throw itemInUse();
    await db.delete(inventoryItems).where(eq(inventoryItems.id, id));
    return c.body(null, 204);
  });
