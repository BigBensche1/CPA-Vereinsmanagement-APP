import { Hono } from "hono";
import { describe, expect, it } from "vitest";
import {
  PERMISSIONS,
  ROLE_PERMISSIONS,
  permissionsFor,
  requirePermission,
  type Permission,
  type Role,
} from "../src/permissions.js";

// Mirrors the table in docs/specs/SPEC-identity-roles.md (GAST: SPEC-guest-role). Change both together.
const SPEC_TABLE: Record<Permission, Role[]> = {
  "profile.own": ["MITGLIED", "KASSENWART", "VORSTAND", "GAST"],
  "time.own.read": ["MITGLIED", "KASSENWART", "VORSTAND"],
  "time.own.write": ["MITGLIED", "KASSENWART", "VORSTAND"],
  "time.all.read": ["VORSTAND"],
  "time.all.write": ["VORSTAND"],
  "tokens.own.read": ["MITGLIED", "KASSENWART", "VORSTAND"],
  "tokens.all.read": ["KASSENWART", "VORSTAND"],
  "tokens.spend.write": ["KASSENWART", "VORSTAND"],
  "tokens.all.write": ["VORSTAND"],
  "calendar.read": ["MITGLIED", "KASSENWART", "VORSTAND", "GAST"],
  "calendar.help": ["MITGLIED", "KASSENWART", "VORSTAND"],
  "calendar.write": ["VORSTAND"],
  "announcements.read": ["MITGLIED", "KASSENWART", "VORSTAND", "GAST"],
  "announcements.write": ["VORSTAND"],
  "helpbox.submit": ["MITGLIED", "KASSENWART", "VORSTAND"],
  "helpbox.review": ["VORSTAND"],
  "finance.read": ["KASSENWART", "VORSTAND"],
  "finance.write": ["KASSENWART"],
  "inventory.read": ["MITGLIED", "KASSENWART", "VORSTAND"],
  "inventory.reserve": ["MITGLIED", "KASSENWART", "VORSTAND", "GAST"],
  "inventory.write": ["VORSTAND"],
  "members.manage": ["VORSTAND"],
  "dashboard.view": ["VORSTAND"],
  "legal.read": ["MITGLIED", "KASSENWART", "VORSTAND", "GAST"],
  "legal.write": ["VORSTAND"],
  "club.read": ["MITGLIED", "KASSENWART", "VORSTAND"],
};

describe("role → permission table", () => {
  for (const permission of PERMISSIONS) {
    it(`${permission} is granted exactly to ${SPEC_TABLE[permission].join(", ")}`, () => {
      const holders = (Object.keys(ROLE_PERMISSIONS) as Role[]).filter((role) =>
        ROLE_PERMISSIONS[role].includes(permission),
      );
      expect(holders.sort()).toEqual([...SPEC_TABLE[permission]].sort());
    });
  }

  it("combines several roles as a union without duplicates", () => {
    const both = permissionsFor(["MITGLIED", "KASSENWART", "VORSTAND"]);
    expect(both).toContain("finance.write");
    expect(both).toContain("members.manage");
    expect(new Set(both).size).toBe(both.length);
  });

  it("gives no permissions without roles", () => {
    expect(permissionsFor([])).toEqual([]);
  });
});

describe("requirePermission", () => {
  function appWith(permissions: Permission[] | undefined) {
    return new Hono<{ Variables: { permissions?: Permission[] } }>()
      .use(async (c, next) => {
        if (permissions) c.set("permissions", permissions);
        await next();
      })
      .get("/x", requirePermission("members.manage"), (c) => c.text("ok"));
  }

  it("lets a member with the permission through", async () => {
    expect((await appWith(["members.manage"]).request("/x")).status).toBe(200);
  });

  it("returns 403 without the permission", async () => {
    const res = await appWith(["profile.own"]).request("/x");
    expect(res.status).toBe(403);
    expect(await res.json()).toMatchObject({ error: { code: "FORBIDDEN" } });
  });

  it("returns 401 when nobody is logged in", async () => {
    expect((await appWith(undefined).request("/x")).status).toBe(401);
  });
});
