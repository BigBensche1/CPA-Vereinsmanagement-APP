import { Hono } from "hono";
import { z } from "zod";
import type { AppEnv } from "../app.js";
import { PASSWORD_MIN_LENGTH, validate } from "../validation.js";
import { redeemCode } from "./redeem.js";

export const RedeemSchema = z.object({
  code: z.string().trim().min(1).max(32),
  email: z.email(),
  password: z.string().min(PASSWORD_MIN_LENGTH).max(200),
});

/** Public auth endpoints (no access token needed). */
export const authRoutes = new Hono<AppEnv>().post(
  "/redeem",
  validate("json", RedeemSchema),
  async (c) => {
    const tokens = await redeemCode(
      c.var.db,
      c.req.valid("json"),
      c.var.config.jwtSecret,
      c.var.config.now(),
    );
    return c.json(tokens);
  },
);
