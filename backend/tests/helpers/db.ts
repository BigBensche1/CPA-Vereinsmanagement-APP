import { sql } from "drizzle-orm";
import { afterAll, beforeEach } from "vitest";
import { createDb } from "../../src/db/client.js";

export const TEST_DATABASE_URL =
  process.env.TEST_DATABASE_URL ?? "postgres://verein:verein@localhost:5432/verein_test";

/** Shared DB for a test file; all tables are emptied before each test. */
export function useTestDb() {
  const { db, pool } = createDb(TEST_DATABASE_URL);
  beforeEach(async () => {
    await db.execute(
      sql`truncate members, member_roles, access_codes, refresh_tokens, login_attempts, time_entries cascade`,
    );
  });
  afterAll(() => pool.end());
  return db;
}
