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

/** Finance categories seeded by migration 0012 as [type, name, systemKey]. */
export const SEEDED_FINANCE_CATEGORIES: ["INCOME" | "EXPENSE", string, string | null][] = [
  ["INCOME", "Mitgliedsbeitrag", null],
  ["INCOME", "Spielgebühr", "GAME_FEE"],
  ["INCOME", "Leihgebühr", "LENDING_FEE"],
  ["INCOME", "Spende", null],
  ["INCOME", "Sonstiges", null],
  ["EXPENSE", "Spielfeldmiete", null],
  ["EXPENSE", "Ausrüstung", null],
  ["EXPENSE", "Reparatur", null],
  ["EXPENSE", "Verpflegung", null],
  ["EXPENSE", "Gebühren", null],
  ["EXPENSE", "Sonstiges", null],
];

/** Categories seeded by migration 0005 as [name, isWeapon]. */
export const SEEDED_CATEGORIES: [string, boolean][] = [
  ["Waffen", true],
  ["Schutzausrüstung", false],
  ["BBs & Gas", false],
  ["Zubehör", false],
  ["Sonstiges", false],
];

export const TEST_DATABASE_URL =
  process.env.TEST_DATABASE_URL ?? "postgres://verein:verein@localhost:5432/verein_test";

/** Shared DB for a test file; all tables are emptied before each test. */
export function useTestDb() {
  const { db, pool } = createDb(TEST_DATABASE_URL);
  beforeEach(async () => {
    await db.execute(
      sql`truncate finance_bookings, members, member_roles, access_codes, refresh_tokens, login_attempts, time_entries, token_bookings, token_settings, game_day_item_payments, game_day_game_payments, inventory_lendings, game_day_access, game_days, game_signups, games, fields, inventory_reservations, inventory_items cascade`,
    );
    // Categories seeded by migration 0005, restored to their starting state before each test.
    await db.execute(sql`delete from inventory_categories`);
    await db.execute(
      sql`insert into inventory_categories (name, is_weapon, sort_order) values ${sql.join(
        SEEDED_CATEGORIES.map(([n, w], i) => sql`(${n}, ${w}, ${i + 1})`),
        sql`, `,
      )}`,
    );
    await db.execute(sql`delete from finance_categories`);
    await db.execute(
      sql`insert into finance_categories (type, name, sort_order, system_key) values ${sql.join(
        SEEDED_FINANCE_CATEGORIES.map(
          ([t, n, k]) =>
            sql`(${t}, ${n}, ${SEEDED_FINANCE_CATEGORIES.filter(([x]) => x === t).findIndex(([, m]) => m === n) + 1}, ${k})`,
        ),
        sql`, `,
      )}`,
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
