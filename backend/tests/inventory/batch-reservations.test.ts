import { describe, expect, it } from "vitest";
import { addSignup, createField, createGame, NOW } from "../calendar/helpers.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { createItem } from "./helpers.js";

const db = useTestDb();
const app = () => testApp(db, () => NOW);
const errorBody = async (res: Response) =>
  ((await res.json()) as { error: { code: string; message: string } }).error;

type Auth = Record<string, string>;
type Line = { itemId: string; quantity: number };

const batch = (auth: Auth, gameId: string, lines: Line[], memberId?: string) =>
  app().request(`/api/v1/inventory/games/${gameId}/reservations`, {
    ...json({ lines, ...(memberId ? { memberId } : {}) }, auth),
    method: "PUT",
  });

/** Vorstand, a game on 14.12., a rental gun (3 units) and a mask (1 unit), a signed-up member. */
async function setup() {
  const v = await createMember(db, ["VORSTAND"]);
  const field = await createField(db, v.auth);
  const game = await createGame(db, v.auth, field.id);
  const gun = await createItem(db, v.auth, { quantity: 3 });
  const mask = await createItem(db, v.auth, { itemNo: "S-01", name: "Vollmaske", quantity: 1 });
  const m = await createMember(db, []);
  await addSignup(db, game.id, m.member.id);
  return { v, game, gun, mask, m };
}

describe("reservations: several at once", () => {
  it("saves two items in one go and removes one with quantity 0", async () => {
    const { game, gun, mask, m } = await setup();
    const res = await batch(m.auth, game.id, [
      { itemId: gun.id, quantity: 2 },
      { itemId: mask.id, quantity: 1 },
    ]);
    expect(res.status).toBe(200);
    const saved = (await res.json()) as Line[];
    expect(saved.map((r) => [r.itemId, r.quantity]).sort()).toEqual(
      [
        [gun.id, 2],
        [mask.id, 1],
      ].sort(),
    );

    const again = await batch(m.auth, game.id, [{ itemId: mask.id, quantity: 0 }]);
    expect(((await again.json()) as Line[]).map((r) => r.itemId)).toEqual([gun.id]);
  });

  it("saves nothing when one line fails, and names the item", async () => {
    const { game, gun, mask, m } = await setup();
    const res = await batch(m.auth, game.id, [
      { itemId: gun.id, quantity: 1 },
      { itemId: mask.id, quantity: 2 },
    ]);
    expect(res.status).toBe(409);
    const error = await errorBody(res);
    expect(error.code).toBe("NOT_ENOUGH_AVAILABLE");
    expect(error.message).toMatch(/^Vollmaske: /);
    const after = await batch(m.auth, game.id, [{ itemId: gun.id, quantity: 0 }]);
    expect(await after.json()).toEqual([]);
  });

  it("keeps the single-reservation rules: sign-up, other members, duplicates", async () => {
    const { v, game, gun, m } = await setup();
    const stranger = await createMember(db, []);
    expect(
      (await errorBody(await batch(stranger.auth, game.id, [{ itemId: gun.id, quantity: 1 }])))
        .code,
    ).toBe("NOT_SIGNED_UP");
    const forOther = await batch(
      stranger.auth,
      game.id,
      [{ itemId: gun.id, quantity: 1 }],
      m.member.id,
    );
    expect(forOther.status).toBe(403);
    const twice = await batch(m.auth, game.id, [
      { itemId: gun.id, quantity: 1 },
      { itemId: gun.id, quantity: 2 },
    ]);
    expect(twice.status).toBe(400);
    // The Vorstand may reserve for the member.
    expect(
      (await batch(v.auth, game.id, [{ itemId: gun.id, quantity: 1 }], m.member.id)).status,
    ).toBe(200);
  });

  it("gives the last unit to only one of two parallel batches", async () => {
    const { game, mask, m } = await setup();
    const other = await createMember(db, []);
    await addSignup(db, game.id, other.member.id);
    const statuses = await Promise.all(
      [m, other].map(
        async (who) => (await batch(who.auth, game.id, [{ itemId: mask.id, quantity: 1 }])).status,
      ),
    );
    expect(statuses.sort()).toEqual([200, 409]);
  });
});
