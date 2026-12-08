import { Hono } from "hono";
import type { AppEnv } from "./create-app.js";
import { authenticate } from "./auth/middleware.js";

/**
 * Router whose routes all require login. Mount it at its own path: middleware in a router mounted
 * at "/" would also catch the public routes.
 */
export function securedRouter() {
  return new Hono<AppEnv>().use(authenticate);
}
