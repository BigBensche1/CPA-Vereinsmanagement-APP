import { eq, sql } from "drizzle-orm";
import { z } from "zod";
import { games } from "../db/schema.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import {
  fieldInactive,
  fieldNotFound,
  gameHasSignups,
  gameNotFound,
  invalidTimes,
} from "./errors.js";
import { findField } from "./fields.js";
import { rolesView } from "./roles.js";
import { findGame, listGames, listSignups } from "./service.js";

const IdParam = z.object({ id: z.uuid() });
const Instant = z.iso.datetime({ offset: true }).transform((s) => new Date(s));
const Price = z.number().int().min(0).max(99_999);
const MaxPlayers = z.number().int().min(1).max(500);
const Notes = z.string().trim().max(1000);

const GameSchema = z.object({
  fieldId: z.uuid(),
  startsAt: Instant,
  endsAt: Instant.optional(),
  priceCents: Price.optional(),
  maxPlayers: MaxPlayers.optional(),
  signupDeadline: Instant.optional(),
  notes: Notes.optional(),
});

const GamePatchSchema = z
  .object({
    fieldId: z.uuid().optional(),
    startsAt: Instant.optional(),
    endsAt: Instant.nullable().optional(),
    priceCents: Price.nullable().optional(),
    maxPlayers: MaxPlayers.nullable().optional(),
    signupDeadline: Instant.nullable().optional(),
    notes: Notes.nullable().optional(),
    cancelled: z.boolean().optional(),
  })
  .refine((v) => Object.values(v).some((x) => x !== undefined), { message: "Nichts zu ändern." });

type Times = { startsAt: Date; endsAt?: Date | null; signupDeadline?: Date | null };

function checkTimes({ startsAt, endsAt, signupDeadline }: Times) {
  if (endsAt && endsAt <= startsAt) throw invalidTimes("Das Ende muss nach dem Beginn liegen.");
  if (signupDeadline && signupDeadline > startsAt) {
    throw invalidTimes("Der Anmeldeschluss darf nicht nach dem Spielbeginn liegen.");
  }
}

/** Spielkalender games (SPEC-calendar). Everyone reads, the Vorstand manages. */
export const gameRoutes = securedRouter()
  .get(
    "/",
    requirePermission("calendar.read"),
    validate("query", z.object({ when: z.enum(["upcoming", "past"]).default("upcoming") })),
    async (c) => {
      const { db, config, member } = c.var;
      return c.json(await listGames(db, c.req.valid("query").when, member.id, config.now()));
    },
  )
  .get("/:id", requirePermission("calendar.read"), validate("param", IdParam), async (c) => {
    const { db, config, member } = c.var;
    const game = await findGame(db, c.req.valid("param").id, member.id, config.now());
    if (!game) throw gameNotFound();
    const detail = { ...game, ...(await rolesView(db, game, config.now())) };
    // Names only for the Vorstand; members see the count (SPEC-calendar decision 4).
    if (!c.var.permissions.includes("calendar.write")) return c.json(detail);
    return c.json({ ...detail, signups: await listSignups(db, game.id) });
  })
  .post("/", requirePermission("calendar.write"), validate("json", GameSchema), async (c) => {
    const { db, config, member } = c.var;
    const body = c.req.valid("json");
    checkTimes(body);
    const field = await findField(db, body.fieldId);
    if (!field) throw fieldNotFound();
    if (!field.active) throw fieldInactive();
    const [created] = await db
      .insert(games)
      .values({ ...body, notes: body.notes || null, createdBy: member.id })
      .returning({ id: games.id });
    return c.json(await findGame(db, created!.id, member.id, config.now()), 201);
  })
  .patch(
    "/:id",
    requirePermission("calendar.write"),
    validate("param", IdParam),
    validate("json", GamePatchSchema),
    async (c) => {
      const { db, config, member } = c.var;
      const id = c.req.valid("param").id;
      const { cancelled, ...changes } = c.req.valid("json");
      const [existing] = await db.select().from(games).where(eq(games.id, id));
      if (!existing) throw gameNotFound();
      checkTimes({ ...existing, ...changes });
      if (changes.fieldId && changes.fieldId !== existing.fieldId) {
        const field = await findField(db, changes.fieldId);
        if (!field) throw fieldNotFound();
        if (!field.active) throw fieldInactive();
      }
      if (changes.notes === "") changes.notes = null;
      const cancelledAt =
        cancelled === undefined ? {} : { cancelledAt: cancelled ? config.now() : null };
      await db
        .update(games)
        .set({ ...changes, ...cancelledAt })
        .where(eq(games.id, id));
      return c.json(await findGame(db, id, member.id, config.now()));
    },
  )
  .delete("/:id", requirePermission("calendar.write"), validate("param", IdParam), async (c) => {
    const db = c.var.db;
    const id = c.req.valid("param").id;
    const [row] = await db
      .select({
        id: games.id,
        hasSignups: sql<boolean>`exists (select 1 from "game_signups" s where s."game_id" = "games"."id")`,
      })
      .from(games)
      .where(eq(games.id, id));
    if (!row) throw gameNotFound();
    if (row.hasSignups) throw gameHasSignups();
    await db.delete(games).where(eq(games.id, id));
    return c.body(null, 204);
  });
