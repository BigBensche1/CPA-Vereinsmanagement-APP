import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { tokenOverview } from "./service.js";

/** CPA Tokens (SPEC-cpa-tokens). */
export const tokenRoutes = securedRouter().get(
  "/",
  requirePermission("tokens.own.read"),
  async (c) => c.json(await tokenOverview(c.var.db, c.var.member.id)),
);
