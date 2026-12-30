import { Hono } from "hono";
import { sql } from "drizzle-orm";
import { authRoutes } from "./auth/routes.js";
import type { Db } from "./db/client.js";
import { handleError } from "./errors.js";
import { meRoutes } from "./members/me.js";
import { guestCodeRoutes } from "./members/guest-codes.js";
import { memberRoutes } from "./members/routes.js";
import { announcementRoutes } from "./announcements/routes.js";
import { agendaRoutes, clubEventRoutes } from "./calendar/events.js";
import { fieldRoutes } from "./calendar/fields.js";
import { gameRoutes } from "./calendar/games.js";
import { gameRoleRoutes, pickerMemberRoutes } from "./calendar/roles.js";
import { signupRoutes } from "./calendar/signups.js";
import { gameDayRoutes, lendingRoutes } from "./gameday/routes.js";
import { financeBookingRoutes, financeSummaryRoutes } from "./finances/bookings.js";
import { dashboardRoutes } from "./dashboard/routes.js";
import { financeCategoryRoutes } from "./finances/categories.js";
import { gameDaySuggestionRoutes } from "./finances/gameday.js";
import { categoryRoutes } from "./inventory/categories.js";
import { itemRoutes } from "./inventory/items.js";
import { inventoryGameRoutes, reservationRoutes } from "./inventory/reservations.js";
import { legalRoutes, publicLegalRoutes } from "./legal/routes.js";
import { setupRoutes } from "./setup/routes.js";
import { tokenRoutes } from "./tokens/routes.js";
import { activityRoutes } from "./time/activities.js";
import { entryRoutes, summaryRoutes } from "./time/entries.js";
import { overviewRoutes } from "./time/overview.js";
import type { findMemberWithRoles } from "./members/queries.js";
import type { Permission } from "./permissions.js";

export interface AppConfig {
  jwtSecret: string;
  /** Injectable clock for tests. */
  now: () => Date;
}

export type AppEnv = {
  Variables: {
    db: Db;
    config: AppConfig;
    member: NonNullable<Awaited<ReturnType<typeof findMemberWithRoles>>>;
    permissions: Permission[];
  };
};

export function createApp(db: Db, config: Partial<AppConfig> & Pick<AppConfig, "jwtSecret">) {
  const fullConfig: AppConfig = { now: () => new Date(), ...config };
  const app = new Hono<AppEnv>().basePath("/api/v1");

  app.onError(handleError);
  app.use(async (c, next) => {
    c.set("db", db);
    c.set("config", fullConfig);
    await next();
  });

  // Public
  app.get("/health", async (c) => {
    try {
      await c.var.db.execute(sql`select 1`);
      return c.json({ ok: true, db: "up" });
    } catch {
      return c.json({ ok: false, db: "down" }, 503);
    }
  });
  app.route("/auth", authRoutes);
  app.route("/legal/public", publicLegalRoutes); // Impressum + Datenschutz (SPEC-legal)
  app.route("/setup", setupRoutes); // guarded by X-Setup-Secret, see src/setup/routes.ts

  // Logged in: every router below is built with securedRouter() (src/router.ts).
  app.route("/me", meRoutes);
  app.route("/legal", legalRoutes);
  app.route("/members/guest-codes", guestCodeRoutes);
  app.route("/members", memberRoutes);
  app.route("/time/activities", activityRoutes);
  app.route("/time/entries", entryRoutes);
  app.route("/time/summary", summaryRoutes);
  app.route("/tokens", tokenRoutes);
  app.route("/time", overviewRoutes);
  app.route("/calendar/fields", fieldRoutes);
  app.route("/calendar/games", gameRoutes);
  app.route("/calendar/games", gameRoleRoutes); // /calendar/games/:id/roles/:role (SPEC-game-roles)
  app.route("/calendar/members", pickerMemberRoutes);
  app.route("/calendar/events", clubEventRoutes); // SPEC-club-calendar
  app.route("/calendar/agenda", agendaRoutes);
  app.route("/announcements", announcementRoutes); // SPEC-announcements
  app.route("/calendar/games", signupRoutes); // /calendar/games/:id/signup // /time/overview, /time/members/:id/entries

  app.route("/inventory/categories", categoryRoutes);
  app.route("/inventory/items", itemRoutes);
  app.route("/inventory/reservations", reservationRoutes);
  app.route("/inventory/games", inventoryGameRoutes); // /inventory/games/:id/availability, /:id/reservations
  app.route("/gameday/games", gameDayRoutes); // SPEC-game-day
  app.route("/gameday/lendings", lendingRoutes);
  app.route("/finances/categories", financeCategoryRoutes); // SPEC-finances
  app.route("/finances/bookings", financeBookingRoutes);
  app.route("/finances/summary", financeSummaryRoutes);
  app.route("/dashboard", dashboardRoutes); // SPEC-vorstand-dashboard
  app.route("/finances/gameday-suggestions", gameDaySuggestionRoutes);

  return app;
}
