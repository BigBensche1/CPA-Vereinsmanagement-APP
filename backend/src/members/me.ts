import { securedRouter } from "../router.js";
import { requirePermission } from "../permissions.js";

/** Own profile. Mounted behind `authenticate`. */
export const meRoutes = securedRouter().get("/", requirePermission("profile.own"), (c) => {
  const m = c.var.member;
  return c.json({
    id: m.id,
    email: m.email,
    displayName: m.displayName,
    roles: m.roles,
    permissions: c.var.permissions,
  });
});
