import { describe, expect, it } from "vitest";
import { gameDayGamePayments, gameDayItemPayments, gameDays } from "../../src/db/schema.js";
import { testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { AUTO_CLOSED, ON_DAY, errorCode, gameDaySetup } from "../gameday/helpers.js";
import { BOOKINGS, type Booking, SUMMARY, type Summary, kassenwart, vorstand } from "./helpers.js";

const db = useTestDb();
const SUGGESTIONS = "/api/v1/finances/gameday-suggestions";
type Auth = Record<string, string>;
type Suggestion = {
  gameId: string;
  fieldName: string;
  gameFeesCents: number;
  lendingFeesCents: number;
};

const at = (now: Date) => testApp(db, () => now);
const suggestions = async (auth: Auth, now = AUTO_CLOSED) =>
  (await (await at(now).request(SUGGESTIONS, { headers: auth })).json()) as Suggestion[];
type Part = { barkasseCents: number; vereinskontoCents: number };
const cash = (cents: number): Part => ({ barkasseCents: cents, vereinskontoCents: 0 });
/** Books with the given split; without one, everything that is open goes to the Barkasse. */
async function bookIt(
  auth: Auth,
  gameId: string,
  now = AUTO_CLOSED,
  split?: { gameFees: Part; lendingFees: Part },
) {
  const open = (await suggestions(auth, now)).find((s) => s.gameId === gameId);
  const body = split ?? {
    gameFees: cash(open?.gameFeesCents ?? 0),
    lendingFees: cash(open?.lendingFeesCents ?? 0),
  };
  return at(now).request(`${SUGGESTIONS}/${gameId}`, {
    method: "POST",
    headers: { ...auth, "content-type": "application/json" },
    body: JSON.stringify(body),
  });
}
const bookings = async (auth: Auth) =>
  (await (await at(AUTO_CLOSED).request(BOOKINGS, { headers: auth })).json()) as Booking[];

/** Game on 14.12. with a paid game fee of 30 € (Bert + 1 guest) and paid lending fees of 30 €. */
async function paidSetup(gameCents = 3000, itemCents = 3000) {
  const s = await gameDaySetup(db);
  if (gameCents > 0) {
    await db.insert(gameDayGamePayments).values({
      gameId: s.game.id,
      memberId: s.borrower.member.id,
      persons: 2,
      amountCents: gameCents,
    });
  }
  if (itemCents > 0) {
    await db.insert(gameDayItemPayments).values({
      gameId: s.game.id,
      memberId: s.borrower.member.id,
      itemId: s.item.id,
      quantity: 2,
      amountCents: itemCents,
    });
  }
  return s;
}

describe("finances: game-day suggestions", () => {
  it("suggests the paid game and lending fees only once the day is closed", async () => {
    const { game } = await paidSetup();
    const k = await kassenwart(db);
    expect(await suggestions(k, ON_DAY)).toEqual([]);
    expect((await bookIt(k, game.id, ON_DAY)).status).toBe(409);
    expect(await suggestions(k)).toEqual([
      expect.objectContaining({ gameId: game.id, gameFeesCents: 3000, lendingFeesCents: 3000 }),
    ]);
  });

  it("shows a manually closed day straight away", async () => {
    const { game } = await paidSetup();
    await db.insert(gameDays).values({ gameId: game.id, closedAt: ON_DAY });
    expect(await suggestions(await kassenwart(db), ON_DAY)).toHaveLength(1);
  });

  it("books two Einnahmen to the Barkasse on the game day, then the suggestion disappears", async () => {
    const { game } = await paidSetup(3000, 4500);
    const k = await kassenwart(db);
    expect((await bookIt(k, game.id)).status).toBe(204);
    const list = await bookings(k);
    expect(
      list.map((b) => [b.kind, b.account, b.categoryName, b.amountCents, b.bookedOn, b.gameId]),
    ).toEqual(
      expect.arrayContaining([
        ["INCOME", "BARKASSE", "Spielgebühr", 3000, "2026-12-14", game.id],
        ["INCOME", "BARKASSE", "Leihgebühr", 4500, "2026-12-14", game.id],
      ]),
    );
    expect(list[0]?.note).toBe("Spieltag 14.12.2026");
    const summary = (await (
      await at(AUTO_CLOSED).request(SUMMARY, { headers: k })
    ).json()) as Summary;
    expect(summary.balances.BARKASSE).toBe(7500);
    expect(await suggestions(k)).toEqual([]);
    const again = await bookIt(k, game.id);
    expect(again.status).toBe(409);
    expect(await errorCode(again)).toBe("GAMEDAY_BOOKED");
  });

  it("skips a sum of 0", async () => {
    const { game } = await paidSetup(2000, 0);
    const k = await kassenwart(db);
    expect(await suggestions(k)).toEqual([
      expect.objectContaining({ gameFeesCents: 2000, lendingFeesCents: 0 }),
    ]);
    await bookIt(k, game.id);
    expect((await bookings(k)).map((b) => b.categoryName)).toEqual(["Spielgebühr"]);
  });

  it("frees the game day again after a Storno, with the current ticks", async () => {
    const { game } = await paidSetup();
    const k = await kassenwart(db);
    await bookIt(k, game.id);
    for (const b of await bookings(k)) {
      await at(AUTO_CLOSED).request(`${BOOKINGS}/${b.id}/cancel`, { method: "POST", headers: k });
    }
    // A tick changed after a reopen: the game fee is now 45 €.
    await db.update(gameDayGamePayments).set({ amountCents: 4500, persons: 3 });
    expect(await suggestions(k)).toEqual([
      expect.objectContaining({ gameFeesCents: 4500, lendingFeesCents: 3000 }),
    ]);
    expect((await bookIt(k, game.id)).status).toBe(204);
  });

  it("books only the cancelled part when one of the two was cancelled", async () => {
    const { game } = await paidSetup();
    const k = await kassenwart(db);
    await bookIt(k, game.id);
    const lending = (await bookings(k)).find((b) => b.categoryName === "Leihgebühr")!;
    await at(AUTO_CLOSED).request(`${BOOKINGS}/${lending.id}/cancel`, {
      method: "POST",
      headers: k,
    });
    expect(await suggestions(k)).toEqual([
      expect.objectContaining({ gameFeesCents: 0, lendingFeesCents: 3000 }),
    ]);
  });

  it("refuses a second booking when two taps race", async () => {
    const { game } = await paidSetup();
    const k = await kassenwart(db);
    const split = { gameFees: cash(3000), lendingFees: cash(3000) };
    const results = await Promise.all(
      Array.from({ length: 8 }, () => bookIt(k, game.id, AUTO_CLOSED, split)),
    );
    expect(results.map((r) => r.status).sort()).toEqual([204, ...Array(7).fill(409)]);
    expect((await bookings(k)).length).toBe(2);
  });

  it("lets the Vorstand see suggestions and payers but not book them", async () => {
    const { game } = await paidSetup();
    const v = await vorstand(db);
    expect(await suggestions(v)).toHaveLength(1);
    expect((await bookIt(v, game.id)).status).toBe(403);
    expect(
      (await at(AUTO_CLOSED).request(`${SUGGESTIONS}/${game.id}/payers`, { headers: v })).status,
    ).toBe(200);
  });

  it("splits each part between Barkasse and Vereinskonto", async () => {
    const { game } = await paidSetup(18000, 6500);
    const k = await kassenwart(db);
    const res = await bookIt(k, game.id, AUTO_CLOSED, {
      gameFees: { barkasseCents: 12000, vereinskontoCents: 6000 },
      lendingFees: cash(6500),
    });
    expect(res.status).toBe(204);
    expect((await bookings(k)).map((b) => [b.account, b.categoryName, b.amountCents])).toEqual(
      expect.arrayContaining([
        ["BARKASSE", "Spielgebühr", 12000],
        ["VEREINSKONTO", "Spielgebühr", 6000],
        ["BARKASSE", "Leihgebühr", 6500],
      ]),
    );
    expect((await bookings(k)).length).toBe(3);
    const summary = (await (
      await at(AUTO_CLOSED).request(SUMMARY, { headers: k })
    ).json()) as Summary;
    expect(summary.balances).toEqual(
      expect.objectContaining({ BARKASSE: 18500, VEREINSKONTO: 6000 }),
    );
    expect(await suggestions(k)).toEqual([]);
  });

  it("refuses a split that does not add up to the open amount", async () => {
    const { game } = await paidSetup(18000, 6500);
    const k = await kassenwart(db);
    for (const split of [
      { gameFees: { barkasseCents: 12000, vereinskontoCents: 5000 }, lendingFees: cash(6500) },
      { gameFees: cash(18000), lendingFees: cash(0) },
      { gameFees: cash(18100), lendingFees: cash(6500) },
    ]) {
      const res = await bookIt(k, game.id, AUTO_CLOSED, split);
      expect(res.status).toBe(400);
      expect(await errorCode(res)).toBe("SPLIT_MISMATCH");
    }
    const bad = await at(AUTO_CLOSED).request(`${SUGGESTIONS}/${game.id}`, {
      method: "POST",
      headers: k,
    });
    expect(bad.status).toBe(400);
    expect(await bookings(k)).toEqual([]);
  });

  it("re-offers exactly a cancelled split part, bookable to the other account", async () => {
    const { game } = await paidSetup(18000, 6500);
    const k = await kassenwart(db);
    await bookIt(k, game.id, AUTO_CLOSED, {
      gameFees: { barkasseCents: 12000, vereinskontoCents: 6000 },
      lendingFees: cash(6500),
    });
    const bank = (await bookings(k)).find((b) => b.account === "VEREINSKONTO")!;
    await at(AUTO_CLOSED).request(`${BOOKINGS}/${bank.id}/cancel`, { method: "POST", headers: k });
    expect(await suggestions(k)).toEqual([
      expect.objectContaining({ gameFeesCents: 6000, lendingFeesCents: 0 }),
    ]);
    expect(
      (await bookIt(k, game.id, AUTO_CLOSED, { gameFees: cash(6000), lendingFees: cash(0) }))
        .status,
    ).toBe(204);
    expect(await suggestions(k)).toEqual([]);
  });

  it("offers only the difference when ticks were added after a booking", async () => {
    const { game } = await paidSetup(3000, 3000);
    const k = await kassenwart(db);
    await bookIt(k, game.id);
    await db.update(gameDayGamePayments).set({ amountCents: 4500, persons: 3 });
    expect(await suggestions(k)).toEqual([
      expect.objectContaining({ gameFeesCents: 1500, lendingFeesCents: 0 }),
    ]);
  });

  it("shows nothing for a part where more was booked than paid", async () => {
    const { game } = await paidSetup(3000, 3000);
    const k = await kassenwart(db);
    await bookIt(k, game.id);
    await db.update(gameDayGamePayments).set({ amountCents: 1500, persons: 1 });
    expect(await suggestions(k)).toEqual([]);
  });

  it("lists who paid what, game fee incl. guests and lending fees", async () => {
    const s = await paidSetup(3000, 4500);
    const k = await kassenwart(db);
    const res = await at(AUTO_CLOSED).request(`${SUGGESTIONS}/${s.game.id}/payers`, { headers: k });
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual([
      {
        memberId: s.borrower.member.id,
        name: s.borrower.member.displayName,
        gameFeeCents: 3000,
        lendingFeeCents: 4500,
      },
    ]);
    const unknown = await at(AUTO_CLOSED).request(
      `${SUGGESTIONS}/00000000-0000-4000-8000-000000000000/payers`,
      { headers: k },
    );
    expect(unknown.status).toBe(404);
  });

  it("answers 404 for an unknown game", async () => {
    const res = await bookIt(await kassenwart(db), "00000000-0000-4000-8000-000000000000");
    expect(res.status).toBe(404);
  });
});
