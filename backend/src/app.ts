import { Hono } from "hono";
import { sql } from "drizzle-orm";
import type { Db } from "./db/client.js";

export type AppEnv = { Variables: { db: Db } };

export function createApp(db: Db) {
  const app = new Hono<AppEnv>().basePath("/api/v1");

  app.use(async (c, next) => {
    c.set("db", db);
    await next();
  });

  app.get("/health", async (c) => {
    try {
      await c.var.db.execute(sql`select 1`);
      return c.json({ ok: true, db: "up" });
    } catch {
      return c.json({ ok: false, db: "down" }, 503);
    }
  });

  return app;
}
