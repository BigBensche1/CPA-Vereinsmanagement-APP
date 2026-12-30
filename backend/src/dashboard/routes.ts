import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { todayInVienna } from "../time/dates.js";
import { YearQuery } from "../time/entries.js";
import { validate } from "../validation.js";
import { dashboard } from "./service.js";

/** GET /dashboard?year=: the Vorstand dashboard, read-only (SPEC-vorstand-dashboard). */
export const dashboardRoutes = securedRouter().get(
  "/",
  requirePermission("dashboard.view"),
  validate("query", YearQuery),
  async (c) => {
    const now = c.var.config.now();
    const year = c.req.valid("query").year ?? Number(todayInVienna(now).slice(0, 4));
    return c.json(await dashboard(c.var.db, year, now));
  },
);
