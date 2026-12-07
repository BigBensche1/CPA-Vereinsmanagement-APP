import { afterAll, describe, expect, it } from "vitest";
import { createApp } from "../src/app.js";
import { createDb } from "../src/db/client.js";

const { db, pool } = createDb(
  process.env.TEST_DATABASE_URL ?? "postgres://verein:verein@localhost:5432/verein_test",
);

afterAll(() => pool.end());

describe("GET /api/v1/health", () => {
  it("reports the database as up", async () => {
    const res = await createApp(db).request("/api/v1/health");
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual({ ok: true, db: "up" });
  });

  it("returns 503 when the database is unreachable", async () => {
    const broken = createDb("postgres://nobody:wrong@localhost:1/none");
    const res = await createApp(broken.db).request("/api/v1/health");
    await broken.pool.end();
    expect(res.status).toBe(503);
    expect(await res.json()).toEqual({ ok: false, db: "down" });
  });
});
