import { and, desc, eq, gte, isNull, ne, or, sql, type SQL } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { announcementSeen, announcements, members, roleEnum } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission, type Role } from "../permissions.js";
import { securedRouter } from "../router.js";
import { isCalendarDate, todayInVienna } from "../time/dates.js";
import { validate } from "../validation.js";

/**
 * Informationen (SPEC-announcements): posts by the Vorstand, each visible to the roles it names
 * until its "anzeigen bis" day. The Vorstand sees every post, expired ones included.
 */
export const PAGE_SIZE = 20;

const notFound = () => new ApiError(404, "NOT_FOUND", "Information nicht gefunden.");
const pastDate = () =>
  new ApiError(400, "VALIDATION", "„Anzeigen bis“ darf nicht in der Vergangenheit liegen.");

/** Who is asking: their id, roles, whether they see everything, and today's Vienna date. */
export type Viewer = { id: string; roles: Role[]; seesAll: boolean; today: string };

/**
 * The one visibility filter shared by list, detail and count, so no endpoint can show a post to a
 * role that wasn't picked: the post names one of my roles and hasn't expired. The Vorstand
 * (`announcements.write`) sees everything.
 */
export function visibleTo(viewer: Viewer): SQL | undefined {
  if (viewer.seesAll) return undefined;
  // Postgres array literal from enum values (no user text), passed as one parameter.
  const roles = `{${viewer.roles.join(",")}}`;
  return and(
    sql`${announcements.audience} && ${roles}::role[]`,
    gte(announcements.visibleUntil, viewer.today),
  );
}

const columns = {
  id: announcements.id,
  title: announcements.title,
  body: announcements.body,
  audience: announcements.audience,
  pinned: announcements.pinned,
  visibleUntil: announcements.visibleUntil,
  createdAt: announcements.createdAt,
  editedAt: announcements.editedAt,
  createdBy: announcements.createdBy,
  authorName: members.displayName,
};
type Row = {
  id: string;
  title: string;
  body: string;
  audience: Role[];
  pinned: boolean;
  visibleUntil: string;
  createdAt: Date;
  editedAt: Date | null;
  createdBy: string | null;
  authorName: string | null;
};

const toPost = (r: Row, viewer: Viewer, seenAt: Date | null) => ({
  id: r.id,
  title: r.title,
  body: r.body,
  audience: r.audience,
  pinned: r.pinned,
  visibleUntil: r.visibleUntil,
  authorName: r.authorName,
  createdAt: r.createdAt,
  editedAt: r.editedAt,
  expired: r.visibleUntil < viewer.today,
  isNew: isNewFor(r, viewer, seenAt),
});

function isNewFor(r: Row, viewer: Viewer, seenAt: Date | null) {
  if (r.createdBy === viewer.id || r.visibleUntil < viewer.today) return false;
  return seenAt === null || r.createdAt > seenAt;
}

async function lastSeen(db: Db, memberId: string): Promise<Date | null> {
  const [row] = await db
    .select({ seenAt: announcementSeen.seenAt })
    .from(announcementSeen)
    .where(eq(announcementSeen.memberId, memberId));
  return row?.seenAt ?? null;
}

/** One page, newest first with pinned posts on top; expired posts (Vorstand only) come last. */
export async function listPosts(db: Db, viewer: Viewer, page: number) {
  const seenAt = await lastSeen(db, viewer.id);
  const rows = await db
    .select(columns)
    .from(announcements)
    .leftJoin(members, eq(announcements.createdBy, members.id))
    .where(visibleTo(viewer))
    .orderBy(
      sql`${announcements.visibleUntil} < ${viewer.today}`,
      desc(announcements.pinned),
      desc(announcements.createdAt),
      desc(announcements.id),
    )
    .limit(PAGE_SIZE + 1)
    .offset(page * PAGE_SIZE);
  return {
    items: rows.slice(0, PAGE_SIZE).map((r) => toPost(r as Row, viewer, seenAt)),
    nextPage: rows.length > PAGE_SIZE ? page + 1 : null,
  };
}

export async function findPost(db: Db, viewer: Viewer, id: string) {
  const [row] = await db
    .select(columns)
    .from(announcements)
    .leftJoin(members, eq(announcements.createdBy, members.id))
    .where(and(eq(announcements.id, id), visibleTo(viewer)));
  if (!row) throw notFound();
  return toPost(row as Row, viewer, await lastSeen(db, viewer.id));
}

/** Posts visible to me, not expired, not my own, created since I last opened the list. */
export async function unreadCount(db: Db, viewer: Viewer) {
  const seenAt = await lastSeen(db, viewer.id);
  const [row] = await db
    .select({ count: sql<number>`count(*)::int` })
    .from(announcements)
    .where(
      and(
        visibleTo(viewer),
        gte(announcements.visibleUntil, viewer.today),
        or(isNull(announcements.createdBy), ne(announcements.createdBy, viewer.id)),
        seenAt ? sql`${announcements.createdAt} > ${seenAt}` : undefined,
      ),
    );
  return row?.count ?? 0;
}

const Roles = z.array(z.enum(roleEnum.enumValues)).min(1);
const Day = z.string().refine(isCalendarDate, { message: "Datum im Format JJJJ-MM-TT." });
const PostBody = z.object({
  title: z.string().trim().min(1).max(100),
  body: z.string().trim().min(1).max(4000),
  audience: Roles,
  pinned: z.boolean().default(false),
  visibleUntil: Day,
});
const IdParam = z.object({ id: z.uuid() });

const uniqueRoles = (roles: Role[]) => [...new Set(roles)];

const viewerOf = (c: {
  var: { member: { id: string; roles: Role[] }; permissions: string[]; config: { now(): Date } };
}): Viewer => ({
  id: c.var.member.id,
  roles: c.var.member.roles,
  seesAll: c.var.permissions.includes("announcements.write"),
  today: todayInVienna(c.var.config.now()),
});

/** Mounted at /announcements. */
export const announcementRoutes = securedRouter()
  .get(
    "/",
    requirePermission("announcements.read"),
    validate("query", z.object({ page: z.coerce.number().int().min(0).default(0) })),
    async (c) => c.json(await listPosts(c.var.db, viewerOf(c), c.req.valid("query").page)),
  )
  .get("/unread-count", requirePermission("announcements.read"), async (c) =>
    c.json({ count: await unreadCount(c.var.db, viewerOf(c)) }),
  )
  .post("/seen", requirePermission("announcements.read"), async (c) => {
    const seenAt = c.var.config.now();
    await c.var.db
      .insert(announcementSeen)
      .values({ memberId: c.var.member.id, seenAt })
      .onConflictDoUpdate({ target: announcementSeen.memberId, set: { seenAt } });
    return c.body(null, 204);
  })
  .get("/:id", requirePermission("announcements.read"), validate("param", IdParam), async (c) =>
    c.json(await findPost(c.var.db, viewerOf(c), c.req.valid("param").id)),
  )
  .post("/", requirePermission("announcements.write"), validate("json", PostBody), async (c) => {
    const viewer = viewerOf(c);
    const body = c.req.valid("json");
    if (body.visibleUntil < viewer.today) throw pastDate();
    const [row] = await c.var.db
      .insert(announcements)
      .values({
        ...body,
        audience: uniqueRoles(body.audience),
        createdBy: viewer.id,
        createdAt: c.var.config.now(),
      })
      .returning({ id: announcements.id });
    return c.json(await findPost(c.var.db, viewer, row!.id), 201);
  })
  .patch(
    "/:id",
    requirePermission("announcements.write"),
    validate("param", IdParam),
    validate(
      "json",
      PostBody.partial().refine((b) => Object.keys(b).length > 0, { message: "Keine Änderung." }),
    ),
    async (c) => {
      const viewer = viewerOf(c);
      const id = c.req.valid("param").id;
      const body = c.req.valid("json");
      if (body.visibleUntil !== undefined && body.visibleUntil < viewer.today) throw pastDate();
      const textChanged = body.title !== undefined || body.body !== undefined;
      const [row] = await c.var.db
        .update(announcements)
        .set({
          ...body,
          ...(body.audience ? { audience: uniqueRoles(body.audience) } : {}),
          ...(textChanged ? { editedAt: c.var.config.now() } : {}),
        })
        .where(eq(announcements.id, id))
        .returning({ id: announcements.id });
      if (!row) throw notFound();
      return c.json(await findPost(c.var.db, viewer, id));
    },
  )
  .delete(
    "/:id",
    requirePermission("announcements.write"),
    validate("param", IdParam),
    async (c) => {
      const [row] = await c.var.db
        .delete(announcements)
        .where(eq(announcements.id, c.req.valid("param").id))
        .returning({ id: announcements.id });
      if (!row) throw notFound();
      return c.body(null, 204);
    },
  );
