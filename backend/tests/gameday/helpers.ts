import type { Db } from "../../src/db/client.js";
import { inventoryReservations } from "../../src/db/schema.js";
import { addSignup, createField, createGame } from "../calendar/helpers.js";
import { createMember, json } from "../helpers/app.js";
import { createItem } from "../inventory/helpers.js";

export const GAMEDAY = "/api/v1/gameday/games";

/** 14.12.2026 10:00 Vienna is the game; these instants are relative to it. */
export const BEFORE_DAY = new Date("2026-12-10T11:00:00Z");
export const ON_DAY = new Date("2026-12-14T08:00:00Z");
/** Last minute before the automatic close (end of 15.12. in Vienna = 15.12. 23:00 UTC). */
export const LAST_MINUTE = new Date("2026-12-15T22:59:00Z");
export const AUTO_CLOSED = new Date("2026-12-15T23:00:00Z");

export const errorCode = async (res: Response) =>
  ((await res.json()) as { error: { code: string } }).error.code;

export const put = (body: unknown, auth: Record<string, string>) => ({
  ...json(body, auth),
  method: "PUT",
});

/**
 * Vorstand, a game on 14.12., an item (3 units, 15 € per game day) and a borrower who is signed up
 * and reserved 2 units.
 */
export async function gameDaySetup(db: Db) {
  const v = await createMember(db, ["VORSTAND"], { displayName: "Vera Vorstand" });
  const field = await createField(db, v.auth);
  const game = await createGame(db, v.auth, field.id);
  const item = await createItem(db, v.auth, { quantity: 3, lendingPriceCents: 1500 });
  const borrower = await createMember(db, [], { displayName: "Bert Borger" });
  await addSignup(db, game.id, borrower.member.id);
  const [reservation] = await db
    .insert(inventoryReservations)
    .values({ gameId: game.id, itemId: item.id, memberId: borrower.member.id, quantity: 2 })
    .returning();
  const helper = await createMember(db, [], { displayName: "Hanna Helfer" });
  return { v, field, game, item, borrower, reservation: reservation!, helper };
}
