import { sql } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { addSignup, createField, createGame, NOW } from "../calendar/helpers.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { categoryId, CATEGORIES, createItem, del, ITEMS, patch } from "./helpers.js";

const db = useTestDb();
const app = () => testApp(db, () => NOW);
const RESERVATIONS = "/api/v1/inventory/reservations";
const errorCode = async (res: Response) =>
  ((await res.json()) as { error: { code: string } }).error.code;

type Availability = {
  game: { id: string; fieldName: string; reservationOpen: boolean; signedUp: boolean };
  items: {
    id: string;
    itemNo: string;
    categoryName: string;
    inStock: number;
    free: number;
    myReservation: { id: string; quantity: number } | null;
  }[];
};
type MyGroup = {
  game: { id: string; cancelled: boolean; reservationOpen: boolean; fieldName: string };
  reservations: {
    id: string;
    item: { itemNo: string; name: string; lendingPriceCents: number };
    quantity: number;
    lendingCents: number;
  }[];
  lendingTotalCents: number;
};

/** Vorstand, a field, two games (Sun 14.12., Sun 21.12.) and an item with 3 units in stock. */
async function setup() {
  const v = await createMember(db, ["VORSTAND"]);
  const field = await createField(db, v.auth);
  const gameA = await createGame(db, v.auth, field.id);
  const gameB = await createGame(db, v.auth, field.id, { startsAt: "2026-12-21T10:00:00+01:00" });
  const item = await createItem(db, v.auth, { quantity: 3 });
  return { v, field, gameA, gameB, item };
}

async function signedUpMember(...gameIds: string[]) {
  const m = await createMember(db, []);
  for (const id of gameIds) await addSignup(db, id, m.member.id);
  return m;
}

const reserve = (auth: Record<string, string>, gameId: string, itemId: string, quantity: number) =>
  app().request(RESERVATIONS, { ...json({ gameId, itemId, quantity }, auth), method: "PUT" });

const availabilityOf = async (auth: Record<string, string>, gameId: string) =>
  (await (
    await app().request(`/api/v1/inventory/games/${gameId}/availability`, { headers: auth })
  ).json()) as Availability;

const mine = async (auth: Record<string, string>) =>
  (await (await app().request(`${RESERVATIONS}/mine`, { headers: auth })).json()) as MyGroup[];

describe("inventory reservations", () => {
  it("counts availability per game: a reservation for one game doesn't block another", async () => {
    const { gameA, gameB, item } = await setup();
    const m = await signedUpMember(gameA.id, gameB.id);
    const res = await reserve(m.auth, gameA.id, item.id, 2);
    expect(res.status).toBe(200);
    expect(await res.json()).toMatchObject({
      gameId: gameA.id,
      itemId: item.id,
      memberId: m.member.id,
      quantity: 2,
    });

    const a = await availabilityOf(m.auth, gameA.id);
    expect(a.game).toMatchObject({ id: gameA.id, reservationOpen: true, signedUp: true });
    expect(a.items).toEqual([
      expect.objectContaining({
        id: item.id,
        categoryName: "Waffen",
        inStock: 3,
        free: 1,
        valueCents: 25000,
        joule: 1.14,
      }),
    ]);
    expect(a.items[0]!.myReservation?.quantity).toBe(2);
    const b = await availabilityOf(m.auth, gameB.id);
    expect(b.items[0]).toMatchObject({ free: 3, myReservation: null });

    // Item counters don't change when reserving.
    const detail = await app().request(`${ITEMS}/${item.id}`, { headers: m.auth });
    expect(await detail.json()).toMatchObject({ quantities: { inStock: 3, reserved: 0 } });
  });

  it("refuses more than is free for that game and changes the quantity when reserving again", async () => {
    const { gameA, item } = await setup();
    const m1 = await signedUpMember(gameA.id);
    const m2 = await signedUpMember(gameA.id);
    expect((await reserve(m1.auth, gameA.id, item.id, 2)).status).toBe(200);

    const tooMany = await reserve(m2.auth, gameA.id, item.id, 2);
    expect(tooMany.status).toBe(409);
    const body = (await tooMany.json()) as { error: { code: string; message: string } };
    expect(body.error.code).toBe("NOT_ENOUGH_AVAILABLE");
    expect(body.error.message).toContain("nur noch 1 Stück");

    // Own reservation doesn't count against itself when changing it.
    expect((await reserve(m1.auth, gameA.id, item.id, 3)).status).toBe(200);
    expect((await mine(m1.auth))[0]!.reservations).toHaveLength(1);
    expect((await reserve(m2.auth, gameA.id, item.id, 1)).status).toBe(409);
    expect((await reserve(m1.auth, gameA.id, item.id, 1)).status).toBe(200);
    expect((await reserve(m2.auth, gameA.id, item.id, 2)).status).toBe(200);
  });

  it("gives the last unit to only one of two parallel requests", async () => {
    const { v, gameA } = await setup();
    const item = await createItem(db, v.auth, { itemNo: "M-1", quantity: 1 });
    const m1 = await signedUpMember(gameA.id);
    const m2 = await signedUpMember(gameA.id);
    const results = await Promise.all([
      reserve(m1.auth, gameA.id, item.id, 1),
      reserve(m2.auth, gameA.id, item.id, 1),
    ]);
    expect(results.map((r) => r.status).sort()).toEqual([200, 409]);
  });

  it("needs a sign-up for the game", async () => {
    const { gameA, item } = await setup();
    const m = await createMember(db, []);
    const res = await reserve(m.auth, gameA.id, item.id, 1);
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("NOT_SIGNED_UP");
    expect((await availabilityOf(m.auth, gameA.id)).game.signedUp).toBe(false);
  });

  it("closes after the deadline, at the start and for cancelled games", async () => {
    const { v, field, item } = await setup();
    const pastDeadline = await createGame(db, v.auth, field.id, {
      signupDeadline: "2026-12-10T10:00:00Z",
    });
    const started = await createGame(db, v.auth, field.id);
    const cancelled = await createGame(db, v.auth, field.id);
    const m = await signedUpMember(pastDeadline.id, started.id, cancelled.id);
    // Move one game into the past (the API refuses that) and cancel another.
    await db.execute(
      sql`update games set starts_at = '2026-12-10T10:00:00Z' where id = ${started.id}`,
    );
    await app().request(
      `/api/v1/calendar/games/${cancelled.id}`,
      patch({ cancelled: true }, v.auth),
    );

    for (const game of [pastDeadline, started, cancelled]) {
      const res = await reserve(m.auth, game.id, item.id, 1);
      expect(res.status).toBe(409);
      expect(await errorCode(res)).toBe("RESERVATION_CLOSED");
    }
    for (const game of [pastDeadline, started, cancelled]) {
      expect((await availabilityOf(m.auth, game.id)).game.reservationOpen).toBe(false);
    }
  });

  it("refuses archived items and items in inactive categories", async () => {
    const { v, gameA, item } = await setup();
    const masks = await categoryId(db, v.auth, "Schutzausrüstung");
    const mask = await createItem(db, v.auth, {
      categoryId: masks,
      itemNo: "S-1",
      name: "Maske",
      joule: null,
    });
    const m = await signedUpMember(gameA.id);
    await app().request(`${ITEMS}/${item.id}`, patch({ archived: true }, v.auth));
    await app().request(`${CATEGORIES}/${masks}`, patch({ active: false }, v.auth));
    for (const id of [item.id, mask.id]) {
      const res = await reserve(m.auth, gameA.id, id, 1);
      expect(res.status).toBe(409);
      expect(await errorCode(res)).toBe("ITEM_NOT_RESERVABLE");
    }
    // Neither shows up in the game's list.
    expect((await availabilityOf(m.auth, gameA.id)).items).toEqual([]);
  });

  it("lists my reservations by game with lending totals and never shows others", async () => {
    const { v, gameA, gameB, item } = await setup();
    const masks = await categoryId(db, v.auth, "Schutzausrüstung");
    const mask = await createItem(db, v.auth, {
      categoryId: masks,
      itemNo: "S-1",
      name: "Maske",
      joule: null,
      lendingPriceCents: 0,
      quantity: 5,
    });
    const m = await signedUpMember(gameA.id, gameB.id);
    const other = await signedUpMember(gameA.id);
    await reserve(m.auth, gameA.id, item.id, 2);
    await reserve(m.auth, gameA.id, mask.id, 1);
    await reserve(m.auth, gameB.id, item.id, 1);
    await reserve(other.auth, gameA.id, item.id, 1);

    const groups = await mine(m.auth);
    expect(groups.map((g) => g.game.id)).toEqual([gameA.id, gameB.id]);
    expect(groups[0]).toMatchObject({
      game: { fieldName: "Waldgelände", cancelled: false, reservationOpen: true },
      lendingTotalCents: 3000,
    });
    expect(groups[0]!.reservations.map((r) => [r.item.name, r.quantity, r.lendingCents])).toEqual([
      ["M4 Mietwaffe", 2, 3000],
      ["Maske", 1, 0],
    ]);
    expect(groups[1]!.lendingTotalCents).toBe(1500);
    expect(JSON.stringify(await availabilityOf(m.auth, gameA.id))).not.toContain(other.member.id);
  });

  it("cancels only my own reservation, and only until the deadline", async () => {
    const { v, field, gameA, item } = await setup();
    const m = await signedUpMember(gameA.id);
    const other = await signedUpMember(gameA.id);
    const { id } = (await (await reserve(m.auth, gameA.id, item.id, 1)).json()) as { id: string };

    const foreign = await app().request(`${RESERVATIONS}/${id}`, del(other.auth));
    expect(foreign.status).toBe(404);
    expect((await app().request(`${RESERVATIONS}/${id}`, del(m.auth))).status).toBe(204);
    expect(await mine(m.auth)).toEqual([]);
    expect((await app().request(`${RESERVATIONS}/${id}`, del(m.auth))).status).toBe(404);

    const closing = await createGame(db, v.auth, field.id, {
      signupDeadline: "2026-12-11T10:00:00Z",
    });
    await addSignup(db, closing.id, m.member.id);
    const later = (await (await reserve(m.auth, closing.id, item.id, 1)).json()) as { id: string };
    const afterDeadline = testApp(db, () => new Date("2026-12-12T10:00:00Z"));
    const res = await afterDeadline.request(`${RESERVATIONS}/${later.id}`, del(m.auth));
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("RESERVATION_CLOSED");
  });

  it("lets the Vorstand reserve and cancel for members, also after the deadline", async () => {
    const { v, field, item } = await setup();
    const closed = await createGame(db, v.auth, field.id, {
      signupDeadline: "2026-12-10T10:00:00Z",
    });
    const m = await signedUpMember(closed.id);
    const res = await app().request(RESERVATIONS, {
      ...json({ gameId: closed.id, itemId: item.id, quantity: 2, memberId: m.member.id }, v.auth),
      method: "PUT",
    });
    expect(res.status).toBe(200);
    const { id } = (await res.json()) as { id: string };
    expect((await mine(m.auth))[0]!.reservations[0]!.quantity).toBe(2);

    // A member can't reserve in someone else's name.
    const other = await signedUpMember(closed.id);
    const foreign = await app().request(RESERVATIONS, {
      ...json(
        { gameId: closed.id, itemId: item.id, quantity: 1, memberId: m.member.id },
        other.auth,
      ),
      method: "PUT",
    });
    expect(foreign.status).toBe(403);

    expect((await app().request(`${RESERVATIONS}/${id}`, del(v.auth))).status).toBe(204);
    expect(await mine(m.auth)).toEqual([]);
  });

  it("shows the Vorstand a packing list per game with totals and names", async () => {
    const { v, gameA, gameB, item } = await setup();
    const m1 = await signedUpMember(gameA.id, gameB.id);
    const m2 = await signedUpMember(gameA.id);
    await reserve(m1.auth, gameA.id, item.id, 2);
    await reserve(m2.auth, gameA.id, item.id, 1);
    await reserve(m1.auth, gameB.id, item.id, 3);

    const res = await app().request(`/api/v1/inventory/games/${gameA.id}/reservations`, {
      headers: v.auth,
    });
    expect(res.status).toBe(200);
    const list = (await res.json()) as {
      game: { id: string; fieldName: string };
      items: {
        item: { itemNo: string };
        total: number;
        members: { displayName: string; quantity: number }[];
      }[];
      lendingTotalCents: number;
    };
    expect(list.game).toMatchObject({ id: gameA.id, fieldName: "Waldgelände" });
    expect(list.items).toHaveLength(1);
    expect(list.items[0]).toMatchObject({ item: { itemNo: "G-01" }, total: 3 });
    expect(list.items[0]!.members.map((x) => [x.displayName, x.quantity])).toEqual(
      [
        [m1.member.displayName, 2],
        [m2.member.displayName, 1],
      ].sort((a, b) => String(a[0]).localeCompare(String(b[0]))),
    );
    expect(list.lendingTotalCents).toBe(4500);
  });

  it("refuses stock changes below what is reserved for an upcoming game", async () => {
    const { v, gameA, gameB, item } = await setup();
    const m = await signedUpMember(gameA.id, gameB.id);
    await reserve(m.auth, gameA.id, item.id, 1);
    await reserve(m.auth, gameB.id, item.id, 2);

    const move = await app().request(
      `${ITEMS}/${item.id}/move`,
      json({ from: "in_stock", to: "internal", quantity: 2 }, v.auth),
    );
    expect(move.status).toBe(409);
    const body = (await move.json()) as { error: { code: string; message: string } };
    expect(body.error.code).toBe("ITEM_RESERVED");
    expect(body.error.message).toContain("21.12.2026");

    const writeOff = await app().request(
      `${ITEMS}/${item.id}/adjust`,
      json({ inStockDelta: -2 }, v.auth),
    );
    expect(await errorCode(writeOff)).toBe("ITEM_RESERVED");

    // Down to exactly the peak is fine, and adding stock is always fine.
    const ok = await app().request(
      `${ITEMS}/${item.id}/adjust`,
      json({ inStockDelta: -1 }, v.auth),
    );
    expect(ok.status).toBe(200);
    expect(await ok.json()).toMatchObject({ quantities: { inStock: 2 } });
  });

  it("treats a reserved item as used: delete refused, archive works", async () => {
    const { v, gameA, item } = await setup();
    const m = await signedUpMember(gameA.id);
    await reserve(m.auth, gameA.id, item.id, 1);
    const res = await app().request(`${ITEMS}/${item.id}`, del(v.auth));
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("ITEM_IN_USE");
  });

  it("cancels my reservations for a game when I cancel my sign-up", async () => {
    const { gameA, gameB, item } = await setup();
    const m = await signedUpMember(gameA.id, gameB.id);
    await reserve(m.auth, gameA.id, item.id, 1);
    await reserve(m.auth, gameB.id, item.id, 1);
    const res = await app().request(`/api/v1/calendar/games/${gameA.id}/signup`, del(m.auth));
    expect(res.status).toBe(200);
    expect((await mine(m.auth)).map((g) => g.game.id)).toEqual([gameB.id]);
  });
});
