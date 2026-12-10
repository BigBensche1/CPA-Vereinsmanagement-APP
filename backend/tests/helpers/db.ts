import { sql } from "drizzle-orm";
import { afterAll, beforeEach } from "vitest";
import { createDb } from "../../src/db/client.js";

/** Activities seeded by migration 0002; tests may add others, which are removed before each test. */
export const SEEDED_ACTIVITIES = [
  "Platzpflege",
  "Aufbau/Abbau Spieltag",
  "Spieltag-Orga",
  "Material/Reparatur",
  "Verwaltung/Orga",
  "Sonstiges",
];

export const TEST_DATABASE_URL =
  process.env.TEST_DATABASE_URL ?? "postgres://verein:verein@localhost:5432/verein_test";

/** Shared DB for a test file; all tables are emptied before each test. */
export function useTestDb() {
  const { db, pool } = createDb(TEST_DATABASE_URL);
  beforeEach(async () => {
    await db.execute(
      sql`truncate members, member_roles, access_codes, refresh_tokens, login_attempts, time_entries, token_bookings, game_signups, games, fields cascade`,
    );
    await db.execute(
      sql`delete from time_activities where name not in (${sql.join(
        SEEDED_ACTIVITIES.map((n) => sql`${n}`),
        sql`, `,
      )})`,
    );
  });
  afterAll(() => pool.end());
  return db;
}
