import { sql } from "drizzle-orm";
import { migrate } from "drizzle-orm/node-postgres/migrator";
import { createDb } from "../../src/db/client.js";
import { TEST_DATABASE_URL } from "../helpers/db.js";

/** Rebuilds the test database from the migrations once per test run. */
export default async function setup() {
  const { db, pool } = createDb(TEST_DATABASE_URL);
  await db.execute(sql`drop schema if exists drizzle cascade`);
  await db.execute(sql`drop schema if exists public cascade`);
  await db.execute(sql`create schema public`);
  await migrate(db, { migrationsFolder: "src/db/migrations" });
  await pool.end();
}
