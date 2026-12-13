import { and, eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { games, gameSignups } from "../../src/db/schema.js";
import { addSignup } from "../calendar/helpers.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { errorCode, GAMEDAY, gameDaySetup, ON_DAY, put } from "./helpers.js";

const db = useTestDb();
const app = () => testApp(db, () => ON_DAY);

type Auth = Record<string, string>;
type Paid = { amountCents: number; markedBy: string | null } | null;
type Borrower = {
  memberId: string;
  displayName: string;
  gameFee: { persons: number; priceCents: number; feeCents: number; paid: Paid } | null;
  feeCents: number;
  paid: Paid;
  status: "open" | "out" | "done";
};

const borrowers = async (auth: Auth, gameId: string) =>
  (
    (await (await app().request(`${GAMEDAY}/${gameId}`, { headers: auth })).json()) as {
      borrowers: Borrower[];
    }
  ).borrowers;
const pay = (auth: Auth, gameId: string, memberId: string, line = "", method = "PUT") =>
  app().request(`${GAMEDAY}/${gameId}/payments/${memberId}${line}`, { method, headers: auth });
const handOut = (auth: Auth, gameId: string, body: Record<string, unknown>) =>
  app().request(`${GAMEDAY}/${gameId}/handouts`, json(body, auth));

/** Game day on 14.12. with a price of 15 €, Bert (reserved 2 × 15 € gear) and Gina (2 guests, no gear). */
async function pricedSetup() {
  const s = await gameDaySetup(db);
  await db.update(games).set({ priceCents: 1500 }).where(eq(games.id, s.game.id));
  const gina = await createMember(db, [], { displayName: "Gina Gast" });
  await addSignup(db, s.game.id, gina.member.id, 2);
  await app().request(`${GAMEDAY}/${s.game.id}/pin`, put({ pin: "4711" }, s.v.auth));
  return { ...s, gina };
}

describe("game day: game fee", () => {
  it("gives every signed-up member a tile with price × (1 + guests)", async () => {
    const { v, game } = await pricedSetup();
    const list = await borrowers(v.auth, game.id);
    expect(list.map((b) => [b.displayName, b.gameFee?.persons, b.feeCents, b.status])).toEqual([
      ["Bert Borger", 1, 1500 + 3000, "open"],
      ["Gina Gast", 3, 4500, "open"],
    ]);
  });

  it("ticks the game fee alone; a member without gear is then done", async () => {
    const { v, game, gina } = await pricedSetup();
    const res = await pay(v.auth, game.id, gina.member.id, "/game");
    expect(await res.json()).toEqual({ amountCents: 4500 });
    const g = (await borrowers(v.auth, game.id)).find((b) => b.displayName === "Gina Gast")!;
    expect(g).toMatchObject({
      gameFee: { paid: { amountCents: 4500, markedBy: "Vera Vorstand" } },
      paid: { amountCents: 4500 },
      status: "done",
    });

    expect((await pay(v.auth, game.id, gina.member.id, "/game", "DELETE")).status).toBe(204);
    const again = (await borrowers(v.auth, game.id)).find((b) => b.displayName === "Gina Gast")!;
    expect(again.status).toBe("open");
  });

  it("opens the game fee again when guests are added after paying", async () => {
    const { v, game, gina } = await pricedSetup();
    await pay(v.auth, game.id, gina.member.id, "/game");
    await db
      .update(gameSignups)
      .set({ guests: 3 })
      .where(and(eq(gameSignups.gameId, game.id), eq(gameSignups.memberId, gina.member.id)));
    const g = (await borrowers(v.auth, game.id)).find((b) => b.displayName === "Gina Gast")!;
    expect(g).toMatchObject({
      gameFee: { persons: 4, feeCents: 6000, paid: null },
      status: "open",
    });
  });

  it("Alles bezahlt covers game fee and gear; status follows hand-out and return", async () => {
    const { v, game, item, borrower } = await pricedSetup();
    const res = await pay(v.auth, game.id, borrower.member.id);
    expect(await res.json()).toEqual({ amountCents: 4500 });
    const bert = async () =>
      (await borrowers(v.auth, game.id)).find((b) => b.displayName === "Bert Borger")!;
    // Paid, but the reserved gear isn't handed out yet: still open.
    expect(await bert()).toMatchObject({ paid: { amountCents: 4500 }, status: "open" });

    const lent = await handOut(v.auth, game.id, {
      memberId: borrower.member.id,
      itemId: item.id,
      quantity: 2,
    });
    const { id } = (await lent.json()) as { id: string };
    expect((await bert()).status).toBe("out");
    await app().request(
      `/api/v1/gameday/lendings/${id}/return`,
      json({ returned: 2, repair: 0, lost: 0 }, v.auth),
    );
    expect((await bert()).status).toBe("done");

    expect((await pay(v.auth, game.id, borrower.member.id, "", "DELETE")).status).toBe(204);
    expect(await bert()).toMatchObject({ gameFee: { paid: null }, paid: null, status: "open" });
  });

  it("lists open tiles first and has no game fee without a price", async () => {
    const { v, game, gina } = await pricedSetup();
    await pay(v.auth, game.id, gina.member.id, "/game");
    expect((await borrowers(v.auth, game.id)).map((b) => b.status)).toEqual(["open", "done"]);

    await db.update(games).set({ priceCents: null }).where(eq(games.id, game.id));
    const list = await borrowers(v.auth, game.id);
    expect(list.map((b) => [b.displayName, b.gameFee])).toEqual([["Bert Borger", null]]);
    const nothing = await pay(v.auth, game.id, gina.member.id, "/game");
    expect(await errorCode(nothing)).toBe("NOTHING_TO_PAY");
  });
});
