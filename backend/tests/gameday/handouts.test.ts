import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { gameDayItemPayments, inventoryReservations } from "../../src/db/schema.js";
import { addSignup } from "../calendar/helpers.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { createItem, ITEMS, type Item } from "../inventory/helpers.js";
import { AUTO_CLOSED, errorCode, GAMEDAY, gameDaySetup, ON_DAY, put } from "./helpers.js";

const db = useTestDb();
let clock = ON_DAY;
const app = () => testApp(db, () => clock);

type Auth = Record<string, string>;
type Lending = { id: string; quantity: number; reservationId: string | null };

const handOut = (auth: Auth, gameId: string, body: Record<string, unknown>) =>
  app().request(`${GAMEDAY}/${gameId}/handouts`, json(body, auth));
const giveBack = (auth: Auth, lendingId: string, body: Record<string, number>) =>
  app().request(`/api/v1/gameday/lendings/${lendingId}/return`, json(body, auth));
const undo = (auth: Auth, lendingId: string) =>
  app().request(`/api/v1/gameday/lendings/${lendingId}`, { method: "DELETE", headers: auth });
const pay = (auth: Auth, gameId: string, memberId: string, method = "PUT") =>
  app().request(`${GAMEDAY}/${gameId}/payments/${memberId}`, { method, headers: auth });
type View = {
  borrowers: {
    feeCents: number;
    paid: { amountCents: number; markedBy: string } | null;
    items: { itemId: string; owed: number; feeCents: number; paid: unknown }[];
  }[];
  signedUp: { displayName: string }[];
};
const view = async (auth: Auth, gameId: string) =>
  (await (await app().request(`${GAMEDAY}/${gameId}`, { headers: auth })).json()) as View;
const close = (auth: Auth, gameId: string) =>
  app().request(`${GAMEDAY}/${gameId}/close`, { method: "POST", headers: auth });
const quantities = async (auth: Auth, itemId: string) => {
  const res = await app().request(`${ITEMS}/${itemId}`, { headers: auth });
  return ((await res.json()) as Item).quantities;
};

/** Setup plus a day PIN the helper has unlocked. */
async function unlockedSetup() {
  clock = ON_DAY;
  const s = await gameDaySetup(db);
  await app().request(`${GAMEDAY}/${s.game.id}/pin`, put({ pin: "4711" }, s.v.auth));
  const res = await app().request(
    `${GAMEDAY}/${s.game.id}/unlock`,
    json({ pin: "4711" }, s.helper.auth),
  );
  expect(res.status).toBe(204);
  return s;
}

describe("game day: hand-out and return", () => {
  it("moves handed-out units to Deducted and back to In Stock, Internal or out", async () => {
    const { v, game, item, borrower, reservation, helper } = await unlockedSetup();
    const res = await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 2,
    });
    expect(res.status).toBe(201);
    const lending = (await res.json()) as Lending;
    expect(lending).toMatchObject({ quantity: 2, reservationId: reservation.id });
    expect(await quantities(v.auth, item.id)).toMatchObject({ inStock: 1, deducted: 2, total: 3 });

    const wrongSum = await giveBack(helper.auth, lending.id, { returned: 1, repair: 0, lost: 0 });
    expect(wrongSum.status).toBe(400);
    expect(await errorCode(wrongSum)).toBe("RETURN_SUM_MISMATCH");

    const back = await giveBack(helper.auth, lending.id, { returned: 0, repair: 1, lost: 1 });
    expect(back.status).toBe(200);
    expect(await back.json()).toMatchObject({ itemArchived: false });
    expect(await quantities(v.auth, item.id)).toMatchObject({
      inStock: 1,
      internal: 1,
      deducted: 0,
      total: 2,
    });
    const again = await giveBack(helper.auth, lending.id, { returned: 0, repair: 0, lost: 2 });
    expect(await errorCode(again)).toBe("ALREADY_RETURNED");
    expect((await undo(helper.auth, lending.id)).status).toBe(409);
  });

  it("undoes a hand-out recorded by mistake", async () => {
    const { v, game, item, borrower, helper } = await unlockedSetup();
    const res = await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    const lending = (await res.json()) as Lending;
    expect((await undo(helper.auth, lending.id)).status).toBe(204);
    expect(await quantities(v.auth, item.id)).toMatchObject({ inStock: 3, deducted: 0 });
    expect((await undo(helper.auth, lending.id)).status).toBe(404);
  });

  it("archives an item whose last unit is lost", async () => {
    const { v, game, borrower, helper } = await unlockedSetup();
    const single = await createItem(db, v.auth, { itemNo: "W-09", name: "Weste", quantity: 1 });
    const res = await handOut(v.auth, game.id, {
      memberId: borrower.member.id,
      itemId: single.id,
      quantity: 1,
    });
    const lending = (await res.json()) as Lending;
    expect(lending.reservationId).toBeNull();
    const back = await giveBack(helper.auth, lending.id, { returned: 0, repair: 0, lost: 1 });
    expect(await back.json()).toMatchObject({ itemArchived: true });
    const res2 = await app().request(`${ITEMS}/${single.id}`, { headers: v.auth });
    expect(await res2.json()).toMatchObject({ archived: true, quantities: { total: 0 } });
  });

  it("hands out unreserved gear only from units nobody else has reserved", async () => {
    const { game, item, borrower, helper } = await unlockedSetup();
    const other = await createMember(db, [], { displayName: "Olga Ohne" });
    await addSignup(db, game.id, other.member.id);
    // 3 in stock, Bert reserved 2: only 1 is free for Olga.
    const tooMany = await handOut(helper.auth, game.id, {
      memberId: other.member.id,
      itemId: item.id,
      quantity: 2,
    });
    expect(tooMany.status).toBe(409);
    expect(await errorCode(tooMany)).toBe("NOT_ENOUGH_AVAILABLE");
    const one = await handOut(helper.auth, game.id, {
      memberId: other.member.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(one.status).toBe(201);
    // Bert still gets his 2; then nothing is left.
    const bert = await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 2,
    });
    expect(bert.status).toBe(201);
    const none = await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(await errorCode(none)).toBe("NOT_ENOUGH_IN_STOCK");
  });

  it("refuses members who aren't signed up for the game", async () => {
    const { game, item, helper } = await unlockedSetup();
    const res = await handOut(helper.auth, game.id, {
      memberId: helper.member.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("NOT_SIGNED_UP");
  });

  it("never hands out the last unit twice", async () => {
    const { v, game, borrower } = await unlockedSetup();
    const single = await createItem(db, v.auth, { itemNo: "W-10", name: "Maske", quantity: 1 });
    const results = await Promise.all(
      [0, 1].map(() =>
        handOut(v.auth, game.id, { memberId: borrower.member.id, itemId: single.id, quantity: 1 }),
      ),
    );
    expect(results.map((r) => r.status).sort()).toEqual([201, 409]);
    expect(await quantities(v.auth, single.id)).toMatchObject({ inStock: 0, deducted: 1 });
  });

  it("needs the day PIN for anyone but the Vorstand", async () => {
    clock = ON_DAY;
    const { game, item, borrower } = await gameDaySetup(db);
    const res = await handOut(borrower.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(res.status).toBe(403);
    expect(await errorCode(res)).toBe("FORBIDDEN");
  });

  it("doesn't count handed-out reservations twice when the Vorstand changes stock", async () => {
    const { v, game, item, borrower } = await unlockedSetup();
    await handOut(v.auth, game.id, { memberId: borrower.member.id, itemId: item.id, quantity: 2 });
    // In Stock 1, nothing reserved is outstanding: the last unit may go to Internal.
    const move = await app().request(
      `${ITEMS}/${item.id}/move`,
      json({ from: "in_stock", to: "internal", quantity: 1 }, v.auth),
    );
    expect(move.status).toBe(200);
  });

  it("keeps an item that was handed out from being deleted", async () => {
    const { v, game, item, borrower, reservation } = await unlockedSetup();
    const res = await handOut(v.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    const lending = (await res.json()) as Lending;
    await giveBack(v.auth, lending.id, { returned: 1, repair: 0, lost: 0 });
    await db.delete(inventoryReservations).where(eq(inventoryReservations.id, reservation.id));
    const del = await app().request(`${ITEMS}/${item.id}`, { method: "DELETE", headers: v.auth });
    expect(del.status).toBe(409);
    expect(await errorCode(del)).toBe("ITEM_IN_USE");
  });
});

describe("game day: bezahlt and close", () => {
  it("ticks bezahlt for all reserved lines before hand-out, with who marked it", async () => {
    const { game, borrower, helper } = await unlockedSetup();
    const nothing = await pay(helper.auth, game.id, helper.member.id);
    expect(await errorCode(nothing)).toBe("NOTHING_TO_PAY");
    // Reserved 2 × 15 € is owed before anything is handed out.
    const res = await pay(helper.auth, game.id, borrower.member.id);
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual({ amountCents: 3000 });

    const body = await view(helper.auth, game.id);
    expect(body.borrowers[0]).toMatchObject({
      feeCents: 3000,
      paid: { amountCents: 3000, markedBy: "Hanna Helfer" },
      items: [{ reserved: 2, owed: 2, feeCents: 3000, paid: { amountCents: 3000 } }],
    });
    expect(body.signedUp.map((m) => m.displayName)).toEqual(["Bert Borger"]);

    expect((await pay(helper.auth, game.id, borrower.member.id, "DELETE")).status).toBe(204);
    expect(await db.select().from(gameDayItemPayments)).toHaveLength(0);
  });

  it("ticks single lines; extra gear makes a paid line open again", async () => {
    const { v, game, item, borrower, helper } = await unlockedSetup();
    const other = await createItem(db, v.auth, {
      itemNo: "G-02",
      quantity: 2,
      lendingPriceCents: 500,
    });
    const line = (itemId: string, method = "PUT") =>
      app().request(`${GAMEDAY}/${game.id}/payments/${borrower.member.id}/items/${itemId}`, {
        method,
        headers: helper.auth,
      });
    expect(await errorCode(await line(other.id))).toBe("NOTHING_TO_PAY");
    await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: other.id,
      quantity: 1,
    });
    const res = await line(item.id);
    expect(await res.json()).toEqual({ amountCents: 3000 });
    let body = await view(helper.auth, game.id);
    expect(body.borrowers[0]!.paid).toBeNull();
    expect(body.borrowers[0]!.feeCents).toBe(3500);

    await line(other.id);
    body = await view(helper.auth, game.id);
    expect(body.borrowers[0]!.paid).toMatchObject({ amountCents: 3500 });

    // One more unit of the paid item than reserved: that line is open again.
    await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 3,
    });
    body = await view(helper.auth, game.id);
    const reserved = body.borrowers[0]!.items.find((l) => l.itemId === item.id)!;
    expect(reserved).toMatchObject({ owed: 3, feeCents: 4500, paid: null });
    expect(body.borrowers[0]!.paid).toBeNull();

    expect((await line(other.id, "DELETE")).status).toBe(204);
    expect(await db.select().from(gameDayItemPayments)).toHaveLength(1);
  });

  it("closes only when every hand-out is back; unpicked reservations don't block", async () => {
    const { v, game, item, borrower, helper } = await unlockedSetup();
    const res = await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    const lending = (await res.json()) as Lending;
    const blocked = await close(helper.auth, game.id);
    expect(blocked.status).toBe(409);
    expect(await errorCode(blocked)).toBe("HANDOUTS_OPEN");

    await giveBack(helper.auth, lending.id, { returned: 1, repair: 0, lost: 0 });
    expect((await close(helper.auth, game.id)).status).toBe(204);
    expect(await errorCode(await close(v.auth, game.id))).toBe("GAME_DAY_CLOSED");

    // After the close the PIN holder can't record any more; the Vorstand still can.
    const late = await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(await errorCode(late)).toBe("GAME_DAY_CLOSED");
    const vorstand = await handOut(v.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(vorstand.status).toBe(201);
  });

  it("stops PIN holders at the automatic close", async () => {
    const { game, item, borrower, helper } = await unlockedSetup();
    clock = AUTO_CLOSED;
    const res = await handOut(helper.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(await errorCode(res)).toBe("GAME_DAY_CLOSED");
  });
});
