import { createMiddleware } from "hono/factory";

export const ROLES = ["MITGLIED", "KASSENWART", "VORSTAND", "GAST"] as const;
export type Role = (typeof ROLES)[number];

export const PERMISSIONS = [
  "profile.own",
  "time.own.read",
  "time.own.write",
  "time.all.read",
  "time.all.write",
  "tokens.own.read",
  "tokens.all.read",
  "tokens.spend.write",
  "tokens.all.write",
  "calendar.read",
  "calendar.write",
  "calendar.help",
  "announcements.read",
  "announcements.write",
  "helpbox.submit",
  "helpbox.review",
  "finance.read",
  "finance.write",
  "inventory.read",
  "inventory.reserve",
  "inventory.write",
  "members.manage",
  "dashboard.view",
  "legal.read",
  "legal.write",
  "club.read",
] as const;
export type Permission = (typeof PERMISSIONS)[number];

const MITGLIED: Permission[] = [
  "profile.own",
  "time.own.read",
  "time.own.write",
  "tokens.own.read",
  "calendar.read",
  "calendar.help",
  "announcements.read",
  "helpbox.submit",
  "inventory.read",
  "inventory.reserve",
  "legal.read",
  "club.read",
];

/**
 * Gast (SPEC-guest-role): games, own sign-up and own reservations only. No `calendar.help` (game
 * roles, day-PIN hand-outs), no Bestand list, hours, tokens or member lists.
 */
const GAST: Permission[] = [
  "profile.own",
  "calendar.read",
  "inventory.reserve",
  "legal.read",
  "announcements.read",
];

/** Single source of truth for role → permission mapping (SPEC-identity-roles, "Roles and permissions"). */
export const ROLE_PERMISSIONS: Record<Role, readonly Permission[]> = {
  MITGLIED,
  GAST,
  KASSENWART: [
    ...MITGLIED,
    "tokens.all.read",
    "tokens.spend.write",
    "finance.read",
    "finance.write",
  ],
  VORSTAND: [
    ...MITGLIED,
    "time.all.read",
    "time.all.write",
    "tokens.all.read",
    "tokens.spend.write",
    "tokens.all.write",
    "calendar.write",
    "announcements.write",
    "helpbox.review",
    "finance.read",
    "inventory.write",
    "members.manage",
    "dashboard.view",
    "legal.write",
  ],
};

/** Union of the permissions of all roles held, in the order of PERMISSIONS. */
export function permissionsFor(roles: readonly Role[]): Permission[] {
  const granted = new Set(roles.flatMap((role) => ROLE_PERMISSIONS[role]));
  return PERMISSIONS.filter((p) => granted.has(p));
}

/**
 * Route guard. Expects an auth middleware to have set `c.var.permissions` for the current member
 * (loaded from the database per request). Without it the request is unauthenticated → 401.
 */
export function requirePermission(permission: Permission) {
  return createMiddleware<{ Variables: { permissions?: Permission[] } }>(async (c, next) => {
    const permissions = c.get("permissions");
    if (!permissions) {
      return c.json({ error: { code: "UNAUTHENTICATED", message: "Nicht angemeldet." } }, 401);
    }
    if (!permissions.includes(permission)) {
      return c.json({ error: { code: "FORBIDDEN", message: "Keine Berechtigung." } }, 403);
    }
    await next();
  });
}
