import { notGuest } from "../members/queries.js";
import { and, asc, eq, inArray } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { gameDays, gameRoles, games, members } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { gameDayClosed } from "../gameday/errors.js";
import { isClosed } from "../gameday/service.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { gameNotFound } from "./errors.js";

/** The three jobs per game (SPEC-game-roles), as used in the API. */
export const ROLE_KEYS = ["orga", "leitung", "aufbau"] as const;
type RoleKey = (typeof ROLE_KEYS)[number];
type Holder = { memberId: string; name: string };
type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

const invalidMembers = () =>
  new ApiError(422, "INVALID_MEMBERS", "Nur aktive Mitglieder können eingetragen werden.");

/** Who holds which job for the game, names sorted. */
export async function listRoles(db: Db, gameId: string): Promise<Record<RoleKey, Holder[]>> {
  const rows = await db
    .select({ role: gameRoles.role, memberId: gameRoles.memberId, name: members.displayName })
    .from(gameRoles)
    .innerJoin(members, eq(gameRoles.memberId, members.id))
    .where(eq(gameRoles.gameId, gameId));
  const result: Record<RoleKey, Holder[]> = { orga: [], leitung: [], aufbau: [] };
  for (const r of rows)
    result[r.role.toLowerCase() as RoleKey].push({ memberId: r.memberId, name: r.name });
  for (const list of Object.values(result)) list.sort((a, b) => a.name.localeCompare(b.name, "de"));
  return result;
}

/** Everyone, the Vorstand included, edits only while the game day is open (decision 2). */
async function closed(db: Db | Tx, game: { id: string; startsAt: Date }, now: Date) {
  const [day] = await db.select().from(gameDays).where(eq(gameDays.gameId, game.id));
  return isClosed(game, day ?? null, now);
}

export async function rolesView(db: Db, game: { id: string; startsAt: Date }, now: Date) {
  return { roles: await listRoles(db, game.id), rolesEditable: !(await closed(db, game, now)) };
}

/** Replaces the holders of one job in one go; an empty list clears it. */
export async function saveRole(
  db: Db,
  args: { gameId: string; role: RoleKey; memberIds: string[]; by: string; now: Date },
) {
  const ids = [...new Set(args.memberIds)];
  await db.transaction(async (tx: Tx) => {
    const [game] = await tx.select().from(games).where(eq(games.id, args.gameId)).for("update");
    if (!game) throw gameNotFound();
    if (await closed(tx, game, args.now)) throw gameDayClosed();
    if (ids.length > 0) {
      const active = await tx
        .select({ id: members.id })
        .from(members)
        .where(and(inArray(members.id, ids), eq(members.status, "active"), notGuest));
      if (active.length !== ids.length) throw invalidMembers();
    }
    const role = args.role.toUpperCase();
    await tx
      .delete(gameRoles)
      .where(and(eq(gameRoles.gameId, args.gameId), eq(gameRoles.role, role)));
    if (ids.length > 0) {
      await tx
        .insert(gameRoles)
        .values(
          ids.map((memberId) => ({ gameId: args.gameId, role, memberId, assignedBy: args.by })),
        );
    }
  });
}

const Params = z.object({ id: z.uuid(), role: z.enum(ROLE_KEYS) });
const Body = z.object({ memberIds: z.array(z.uuid()).max(100) });

/** PUT /calendar/games/:id/roles/:role, for every member (SPEC-game-roles). */
export const gameRoleRoutes = securedRouter().put(
  "/:id/roles/:role",
  requirePermission("calendar.help"),
  validate("param", Params),
  validate("json", Body),
  async (c) => {
    const { db, config, member } = c.var;
    const { id, role } = c.req.valid("param");
    const now = config.now();
    await saveRole(db, {
      gameId: id,
      role,
      memberIds: c.req.valid("json").memberIds,
      by: member.id,
      now,
    });
    const [game] = await db.select().from(games).where(eq(games.id, id));
    return c.json(await rolesView(db, game!, now));
  },
);

/** Active members for the role picker only: id and name, nothing else (decision 1). */
export const pickerMemberRoutes = securedRouter().get(
  "/",
  requirePermission("calendar.help"),
  async (c) => {
    const rows = await c.var.db
      .select({ id: members.id, name: members.displayName })
      .from(members)
      .where(and(eq(members.status, "active"), notGuest))
      .orderBy(asc(members.displayName));
    return c.json(rows.sort((a, b) => a.name.localeCompare(b.name, "de")));
  },
);
