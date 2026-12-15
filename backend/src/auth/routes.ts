import { Hono } from "hono";
import { z } from "zod";
import type { AppEnv } from "../create-app.js";
import { authenticate } from "./middleware.js";
import { PASSWORD_MIN_LENGTH, validate } from "../validation.js";
import { login } from "./login.js";
import { redeemCode } from "./redeem.js";
import { GuestRegisterSchema, registerGuest } from "../members/guest-codes.js";
import { logout, refreshSession } from "./refresh.js";

export const RedeemSchema = z.object({
  code: z.string().trim().min(1).max(32),
  email: z.email(),
  password: z.string().min(PASSWORD_MIN_LENGTH).max(200),
});

const LoginSchema = z.object({
  email: z.email(),
  password: z.string().min(1).max(200),
});

const RefreshSchema = z.object({ refreshToken: z.string().min(1).max(200) });

/** Auth endpoints. All public except logout. */
export const authRoutes = new Hono<AppEnv>()
  .post("/redeem", validate("json", RedeemSchema), async (c) => {
    const { db, config } = c.var;
    return c.json(await redeemCode(db, c.req.valid("json"), config.jwtSecret, config.now()));
  })
  /** Self-registration with a multi-use guest code (SPEC-guest-role). */
  .post("/guest-register", validate("json", GuestRegisterSchema), async (c) => {
    const { db, config } = c.var;
    return c.json(
      await registerGuest(db, c.req.valid("json"), config.jwtSecret, config.now()),
      201,
    );
  })
  .post("/login", validate("json", LoginSchema), async (c) => {
    const { db, config } = c.var;
    return c.json(await login(db, c.req.valid("json"), config.jwtSecret, config.now()));
  })
  .post("/refresh", validate("json", RefreshSchema), async (c) => {
    const { db, config } = c.var;
    const { refreshToken } = c.req.valid("json");
    return c.json(await refreshSession(db, refreshToken, config.jwtSecret, config.now()));
  })
  // The only auth route that needs login; guarded per route, not per router (see src/router.ts).
  .post("/logout", authenticate, validate("json", RefreshSchema), async (c) => {
    await logout(c.var.db, c.var.member.id, c.req.valid("json").refreshToken, c.var.config.now());
    return c.body(null, 204);
  });
