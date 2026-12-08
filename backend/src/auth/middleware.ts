import { createMiddleware } from "hono/factory";
import type { AppEnv } from "../create-app.js";
import { errorBody } from "../errors.js";
import { findMemberWithRoles } from "../members/queries.js";
import { permissionsFor } from "../permissions.js";
import { verifyAccessToken } from "./tokens.js";

/**
 * Requires a valid access token and an active member. Loads roles and permissions from the
 * database on every request, so role changes and deactivation apply immediately.
 */
export const authenticate = createMiddleware<AppEnv>(async (c, next) => {
  const header = c.req.header("Authorization");
  const token = header?.startsWith("Bearer ") ? header.slice(7) : null;
  const memberId = token ? await verifyAccessToken(token, c.var.config.jwtSecret) : null;
  const member = memberId ? await findMemberWithRoles(c.var.db, memberId) : null;

  if (!member || member.status !== "active") {
    return c.json(errorBody("UNAUTHENTICATED", "Nicht angemeldet."), 401);
  }

  c.set("member", member);
  c.set("permissions", permissionsFor(member.roles));
  await next();
});
