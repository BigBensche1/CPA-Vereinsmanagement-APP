import { readFileSync } from "node:fs";
import { sql } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { gameDayItemPayments, inventoryLendings } from "../../src/db/schema.js";
import { useTestDb } from "../helpers/db.js";
import { createItem } from "../inventory/helpers.js";
import { gameDaySetup } from "./helpers.js";

const db = useTestDb();

/** The carry-over statement of migration 0008 (old per-borrower ticks → per item line). */
const migration = readFileSync(
  new URL("../../src/db/migrations/0008_item_payments.sql", import.meta.url),
  "utf8",
);
const carryOver = migration.slice(migration.indexOf("INSERT INTO"));

describe("migration 0008", () => {
  it("turns an old bezahlt tick into one paid row per reserved or lent item", async () => {
    const { v, game, item, borrower } = await gameDaySetup(db);
    const extra = await createItem(db, v.auth, { itemNo: "G-02", lendingPriceCents: 500 });
    await db.insert(inventoryLendings).values({
      gameId: game.id,
      itemId: extra.id,
      memberId: borrower.member.id,
      quantity: 1,
    });
    await db.transaction(async (tx) => {
      await tx.execute(
        sql`create temp table game_day_payments (game_id uuid, member_id uuid, amount_cents int, marked_by uuid, marked_at timestamptz) on commit drop`,
      );
      await tx.execute(
        sql`insert into game_day_payments values (${game.id}, ${borrower.member.id}, 500, ${v.member.id}, now())`,
      );
      await tx.execute(sql.raw(carryOver));
    });
    const rows = await db.select().from(gameDayItemPayments);
    expect(rows.map((r) => [r.itemId, r.quantity, r.amountCents]).sort()).toEqual(
      [
        [item.id, 2, 3000],
        [extra.id, 1, 500],
      ].sort(),
    );
  });
});
