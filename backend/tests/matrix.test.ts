import { describe, expect, it } from "vitest";
import type { Permission, Role } from "../src/permissions.js";
import { ROLE_PERMISSIONS } from "../src/permissions.js";
import { createMember, testApp } from "./helpers/app.js";
import { useTestDb } from "./helpers/db.js";

/**
 * Permission matrix: every endpoint × every role combination.
 * Adding an endpoint without an entry here fails "covers every registered endpoint".
 */
/** "public": no login; "login": any logged-in member; otherwise the permission required. */
type Access = "public" | "login" | Permission;
const ENDPOINTS: { method: string; path: string; access: Access }[] = [
  { method: "GET", path: "/api/v1/health", access: "public" },
  { method: "POST", path: "/api/v1/auth/redeem", access: "public" },
  { method: "POST", path: "/api/v1/auth/login", access: "public" },
  { method: "POST", path: "/api/v1/auth/guest-register", access: "public" },
  { method: "POST", path: "/api/v1/auth/refresh", access: "public" },
  { method: "POST", path: "/api/v1/auth/logout", access: "login" },
  // No login; guarded by X-Setup-Secret instead (tests/setup-route).
  { method: "POST", path: "/api/v1/setup/first-vorstand", access: "public" },
  { method: "POST", path: "/api/v1/setup/reset-code", access: "public" },
  { method: "GET", path: "/api/v1/legal/public/:doc", access: "public" },
  { method: "GET", path: "/api/v1/me", access: "profile.own" },
  { method: "GET", path: "/api/v1/legal", access: "legal.read" },
  { method: "POST", path: "/api/v1/legal/accept", access: "legal.read" },
  { method: "GET", path: "/api/v1/legal/stats", access: "legal.write" },
  { method: "PUT", path: "/api/v1/legal/:doc", access: "legal.write" },
  { method: "PATCH", path: "/api/v1/me", access: "profile.own" },
  { method: "GET", path: "/api/v1/members", access: "members.manage" },
  { method: "POST", path: "/api/v1/members", access: "members.manage" },
  { method: "PUT", path: "/api/v1/members/:id/roles", access: "members.manage" },
  { method: "PUT", path: "/api/v1/members/:id/status", access: "members.manage" },
  { method: "PUT", path: "/api/v1/members/:id/recruiter", access: "members.manage" },
  { method: "POST", path: "/api/v1/members/:id/reset-code", access: "members.manage" },
  { method: "GET", path: "/api/v1/members/guest-codes", access: "members.manage" },
  { method: "POST", path: "/api/v1/members/guest-codes", access: "members.manage" },
  { method: "POST", path: "/api/v1/members/guest-codes/:id/revoke", access: "members.manage" },
  { method: "GET", path: "/api/v1/time/activities", access: "time.own.read" },
  { method: "POST", path: "/api/v1/time/activities", access: "time.all.write" },
  { method: "GET", path: "/api/v1/time/activities/settings", access: "time.all.write" },
  { method: "PUT", path: "/api/v1/time/activities/settings", access: "time.all.write" },
  { method: "PATCH", path: "/api/v1/time/activities/:id", access: "time.all.write" },
  { method: "DELETE", path: "/api/v1/time/activities/:id", access: "time.all.write" },
  { method: "GET", path: "/api/v1/time/entries", access: "time.own.read" },
  { method: "POST", path: "/api/v1/time/entries", access: "time.own.write" },
  { method: "PATCH", path: "/api/v1/time/entries/:id", access: "time.own.write" },
  { method: "DELETE", path: "/api/v1/time/entries/:id", access: "time.own.write" },
  { method: "GET", path: "/api/v1/time/summary", access: "time.own.read" },
  { method: "GET", path: "/api/v1/time/overview", access: "time.all.read" },
  { method: "GET", path: "/api/v1/time/members/:id/entries", access: "time.all.read" },
  { method: "GET", path: "/api/v1/dashboard", access: "dashboard.view" },
  { method: "GET", path: "/api/v1/tokens", access: "tokens.own.read" },
  { method: "GET", path: "/api/v1/tokens/overview", access: "tokens.all.read" },
  { method: "GET", path: "/api/v1/tokens/members/:id", access: "tokens.all.read" },
  { method: "POST", path: "/api/v1/tokens/members/:id/bookings", access: "tokens.spend.write" },
  { method: "POST", path: "/api/v1/tokens/bookings/:id/cancel", access: "tokens.spend.write" },
  { method: "GET", path: "/api/v1/calendar/fields", access: "calendar.read" },
  { method: "POST", path: "/api/v1/calendar/fields", access: "calendar.write" },
  { method: "PATCH", path: "/api/v1/calendar/fields/:id", access: "calendar.write" },
  { method: "DELETE", path: "/api/v1/calendar/fields/:id", access: "calendar.write" },
  { method: "GET", path: "/api/v1/calendar/games", access: "calendar.read" },
  { method: "GET", path: "/api/v1/calendar/games/:id", access: "calendar.read" },
  { method: "POST", path: "/api/v1/calendar/games", access: "calendar.write" },
  { method: "PATCH", path: "/api/v1/calendar/games/:id", access: "calendar.write" },
  { method: "DELETE", path: "/api/v1/calendar/games/:id", access: "calendar.write" },
  { method: "PUT", path: "/api/v1/calendar/games/:id/signup", access: "calendar.read" },
  { method: "DELETE", path: "/api/v1/calendar/games/:id/signup", access: "calendar.read" },
  { method: "PUT", path: "/api/v1/calendar/games/:id/roles/:role", access: "calendar.help" },
  { method: "GET", path: "/api/v1/calendar/members", access: "calendar.help" },
  { method: "GET", path: "/api/v1/calendar/events/:id", access: "club.read" },
  { method: "POST", path: "/api/v1/calendar/events", access: "calendar.write" },
  { method: "PATCH", path: "/api/v1/calendar/events/:id", access: "calendar.write" },
  { method: "DELETE", path: "/api/v1/calendar/events/:id", access: "calendar.write" },
  { method: "GET", path: "/api/v1/calendar/agenda", access: "club.read" },
  { method: "GET", path: "/api/v1/announcements", access: "announcements.read" },
  { method: "GET", path: "/api/v1/announcements/unread-count", access: "announcements.read" },
  { method: "POST", path: "/api/v1/announcements/seen", access: "announcements.read" },
  { method: "GET", path: "/api/v1/announcements/:id", access: "announcements.read" },
  { method: "POST", path: "/api/v1/announcements", access: "announcements.write" },
  { method: "PATCH", path: "/api/v1/announcements/:id", access: "announcements.write" },
  { method: "DELETE", path: "/api/v1/announcements/:id", access: "announcements.write" },
  { method: "GET", path: "/api/v1/finances/categories", access: "finance.read" },
  { method: "POST", path: "/api/v1/finances/categories", access: "finance.write" },
  { method: "PATCH", path: "/api/v1/finances/categories/:id", access: "finance.write" },
  { method: "DELETE", path: "/api/v1/finances/categories/:id", access: "finance.write" },
  { method: "GET", path: "/api/v1/finances/bookings", access: "finance.read" },
  { method: "POST", path: "/api/v1/finances/bookings", access: "finance.write" },
  { method: "POST", path: "/api/v1/finances/bookings/:id/cancel", access: "finance.write" },
  { method: "GET", path: "/api/v1/finances/summary", access: "finance.read" },
  { method: "GET", path: "/api/v1/finances/gameday-suggestions", access: "finance.read" },
  { method: "POST", path: "/api/v1/finances/gameday-suggestions/:gameId", access: "finance.write" },
  {
    method: "GET",
    path: "/api/v1/finances/gameday-suggestions/:gameId/payers",
    access: "finance.read",
  },
  { method: "GET", path: "/api/v1/inventory/categories", access: "inventory.read" },
  { method: "POST", path: "/api/v1/inventory/categories", access: "inventory.write" },
  { method: "PATCH", path: "/api/v1/inventory/categories/:id", access: "inventory.write" },
  { method: "DELETE", path: "/api/v1/inventory/categories/:id", access: "inventory.write" },
  { method: "GET", path: "/api/v1/inventory/items", access: "inventory.read" },
  { method: "GET", path: "/api/v1/inventory/items/:id", access: "inventory.read" },
  { method: "POST", path: "/api/v1/inventory/items", access: "inventory.write" },
  { method: "PATCH", path: "/api/v1/inventory/items/:id", access: "inventory.write" },
  { method: "POST", path: "/api/v1/inventory/items/:id/move", access: "inventory.write" },
  { method: "POST", path: "/api/v1/inventory/items/:id/adjust", access: "inventory.write" },
  { method: "DELETE", path: "/api/v1/inventory/items/:id", access: "inventory.write" },
  { method: "GET", path: "/api/v1/inventory/reservations/mine", access: "inventory.reserve" },
  { method: "PUT", path: "/api/v1/inventory/reservations", access: "inventory.reserve" },
  { method: "DELETE", path: "/api/v1/inventory/reservations/:id", access: "inventory.reserve" },
  {
    method: "GET",
    path: "/api/v1/inventory/games/:id/availability",
    access: "inventory.reserve",
  },
  {
    method: "GET",
    path: "/api/v1/inventory/games/:id/reservations",
    access: "inventory.write",
  },
  {
    method: "PUT",
    path: "/api/v1/inventory/games/:id/reservations",
    access: "inventory.reserve",
  },
  // Game day (SPEC-game-day): borrowers and writes additionally need the day PIN (tests/gameday).
  { method: "GET", path: "/api/v1/gameday/games/:id", access: "calendar.read" },
  { method: "PUT", path: "/api/v1/gameday/games/:id/pin", access: "inventory.write" },
  { method: "POST", path: "/api/v1/gameday/games/:id/unlock", access: "calendar.help" },
  { method: "POST", path: "/api/v1/gameday/games/:id/reopen", access: "inventory.write" },
  { method: "POST", path: "/api/v1/gameday/games/:id/handouts", access: "calendar.help" },
  { method: "PUT", path: "/api/v1/gameday/games/:id/payments/:memberId", access: "calendar.help" },
  {
    method: "DELETE",
    path: "/api/v1/gameday/games/:id/payments/:memberId",
    access: "calendar.help",
  },
  {
    method: "PUT",
    path: "/api/v1/gameday/games/:id/payments/:memberId/items/:itemId",
    access: "calendar.help",
  },
  {
    method: "DELETE",
    path: "/api/v1/gameday/games/:id/payments/:memberId/items/:itemId",
    access: "calendar.help",
  },
  {
    method: "PUT",
    path: "/api/v1/gameday/games/:id/payments/:memberId/game",
    access: "calendar.help",
  },
  {
    method: "DELETE",
    path: "/api/v1/gameday/games/:id/payments/:memberId/game",
    access: "calendar.help",
  },
  { method: "POST", path: "/api/v1/gameday/games/:id/close", access: "calendar.help" },
  { method: "DELETE", path: "/api/v1/gameday/lendings/:id", access: "calendar.help" },
  { method: "POST", path: "/api/v1/gameday/lendings/:id/return", access: "calendar.help" },
];

const COMBINATIONS: Role[][] = [
  ["MITGLIED"],
  ["MITGLIED", "KASSENWART"],
  ["MITGLIED", "VORSTAND"],
  ["MITGLIED", "KASSENWART", "VORSTAND"],
  ["GAST"],
];

const db = useTestDb();

/** Concrete URL for a route pattern (a random, non-existing id is fine: we only test 401/403). */
const url = (path: string) =>
  path.replace(/:id|:memberId|:itemId/g, "00000000-0000-4000-8000-000000000000");

describe("permission matrix", () => {
  it("covers every registered endpoint", () => {
    const registered = testApp(db)
      .routes.filter((r) => r.method !== "ALL")
      .map((r) => `${r.method} ${r.path}`);
    const listed = ENDPOINTS.map((e) => `${e.method} ${e.path}`);
    expect([...new Set(registered)].sort()).toEqual(listed.sort());
  });

  for (const endpoint of ENDPOINTS.filter((e) => e.access !== "public")) {
    const permission = endpoint.access as Permission;

    it(`${endpoint.method} ${endpoint.path} without login → 401`, async () => {
      const res = await testApp(db).request(url(endpoint.path), { method: endpoint.method });
      expect(res.status).toBe(401);
    });

    for (const roles of COMBINATIONS) {
      const allowed =
        endpoint.access === "login" || roles.some((r) => ROLE_PERMISSIONS[r].includes(permission));
      it(`${endpoint.method} ${endpoint.path} as ${roles.join("+")} → ${allowed ? "allowed" : "403"}`, async () => {
        const { auth } = await createMember(
          db,
          roles.filter((r) => r !== "MITGLIED"),
        );
        const res = await testApp(db).request(url(endpoint.path), {
          method: endpoint.method,
          headers: { ...auth, "Content-Type": "application/json" },
          ...(endpoint.method === "GET" ? {} : { body: "{}" }),
        });
        if (allowed) expect([401, 403]).not.toContain(res.status);
        else expect(res.status).toBe(403);
      });
    }
  }

  for (const endpoint of ENDPOINTS.filter((e) => e.access === "public")) {
    it(`${endpoint.method} ${endpoint.path} is reachable without login`, async () => {
      const res = await testApp(db).request(url(endpoint.path), {
        method: endpoint.method,
        headers: { "Content-Type": "application/json" },
        ...(endpoint.method === "GET" ? {} : { body: "{}" }),
      });
      expect([401, 403]).not.toContain(res.status);
    });
  }
});
