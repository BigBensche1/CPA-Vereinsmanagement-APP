import { notGuest } from "../members/queries.js";
import { asc, desc, eq, sql } from "drizzle-orm";
import { z } from "zod";
import type { Db } from "../db/client.js";
import { members, timeEntries } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import { monthRange, todayInVienna } from "./dates.js";
import { actorOf, YearQuery, yearOf } from "./entries.js";
import { listEntries } from "./service.js";

/**
 * Hours of every member for one year (and the current calendar month), most hours first.
 * Deactivated members stay in the list; invited members appear with 0 until they log hours.
 */
export async function overview(db: Db, range: { from: string; to: string }, now: Date) {
  const month = monthRange(todayInVienna(now));
  const sumBetween = (r: { from: string; to: string }) =>
    sql<number>`coalesce(sum(${timeEntries.minutes}) filter (where ${timeEntries.workDate} between ${r.from} and ${r.to}), 0)::int`;
  const yearMinutes = sumBetween(range);
  const rows = await db
    .select({
      memberId: members.id,
      displayName: members.displayName,
      status: members.status,
      yearMinutes,
      monthMinutes: sumBetween(month),
    })
    .from(members)
    .leftJoin(timeEntries, eq(timeEntries.memberId, members.id))
    .where(notGuest)
    .groupBy(members.id)
    .orderBy(desc(yearMinutes), asc(members.displayName));
  return {
    totalMinutes: rows.reduce((sum, r) => sum + r.yearMinutes, 0),
    members: rows,
  };
}

const MemberParam = z.object({ id: z.uuid() });

/** Vorstand views of everyone's hours (`time.all.read`). */
// Mounted at /time next to other routers, so the permission is checked per route, not with use().
export const overviewRoutes = securedRouter()
  .get("/overview", requirePermission("time.all.read"), validate("query", YearQuery), async (c) => {
    const range = yearOf(c, c.req.valid("query").year);
    return c.json({
      year: Number(range.from.slice(0, 4)),
      ...(await overview(c.var.db, range, c.var.config.now())),
    });
  })
  .get(
    "/members/:id/entries",
    requirePermission("time.all.read"),
    validate("param", MemberParam),
    validate("query", YearQuery),
    async (c) => {
      const id = c.req.valid("param").id;
      const [member] = await c.var.db
        .select({ id: members.id })
        .from(members)
        .where(eq(members.id, id));
      if (!member) throw new ApiError(404, "NOT_FOUND", "Mitglied nicht gefunden.");
      const range = yearOf(c, c.req.valid("query").year);
      return c.json(await listEntries(c.var.db, id, range, actorOf(c), c.var.config.now()));
    },
  );
