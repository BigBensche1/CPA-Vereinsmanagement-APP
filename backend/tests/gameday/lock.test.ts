import { describe, expect, it } from "vitest";
import { createMember, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { AUTO_CLOSED, errorCode, GAMEDAY, gameDaySetup, ON_DAY, put } from "./helpers.js";

/** SPEC-gameday-lock: a closed game day is final for members; the Vorstand may still change it. */
const db = useTestDb();
let clock = ON_DAY;
const app = () => testApp(db, () => clock);

type Auth = Record<string, string>;
const GAMES = "/api/v1/calendar/games";
const RESERVATIONS = "/api/v1/inventory/reservations";

const signUp = (auth: Auth, gameId: string, body: Record<string, unknown> = {}) =>
  app().request(`${GAMES}/${gameId}/signup`, put(body, auth));
const signOff = (auth: Auth, gameId: string, memberId?: string) =>
  app().request(`${GAMES}/${gameId}/signup${memberId ? `?memberId=${memberId}` : ""}`, {
    method: "DELETE",
    headers: auth,
  });
const reserve = (auth: Auth, gameId: string, itemId: string, quantity: number) =>
  app().request(RESERVATIONS, put({ gameId, itemId, quantity }, auth));
const reserveBatch = (auth: Auth, gameId: string, itemId: string, quantity: number) =>
  app().request(
    `/api/v1/inventory/games/${gameId}/reservations`,
    put({ lines: [{ itemId, quantity }] }, auth),
  );
const cancel = (auth: Auth, id: string) =>
  app().request(`${RESERVATIONS}/${id}`, { method: "DELETE", headers: auth });
const close = (auth: Auth, gameId: string) =>
  app().request(`${GAMEDAY}/${gameId}/close`, { method: "POST", headers: auth });
const reopen = (auth: Auth, gameId: string) =>
  app().request(`${GAMEDAY}/${gameId}/reopen`, { method: "POST", headers: auth });
const detail = async (auth: Auth, gameId: string) =>
  (await (await app().request(`${GAMES}/${gameId}`, { headers: auth })).json()) as {
    signupOpen: boolean;
    gameDayDone: boolean;
  };
const availability = async (auth: Auth, gameId: string) =>
  (
    (await (
      await app().request(`/api/v1/inventory/games/${gameId}/availability`, { headers: auth })
    ).json()) as { game: { reservationOpen: boolean } }
  ).game.reservationOpen;

describe("game day lock", () => {
  it("refuses every member change after a manual close, even before the deadline", async () => {
    clock = ON_DAY; // before the game's start, so the deadline alone would still allow changes
    const { v, game, item, borrower, reservation, helper } = await gameDaySetup(db);
    const kassenwart = await createMember(db, ["KASSENWART"], { displayName: "Kai Kasse" });
    expect((await signUp(helper.auth, game.id)).status).toBe(200);
    expect(await detail(helper.auth, game.id)).toMatchObject({
      signupOpen: true,
      gameDayDone: false,
    });

    expect((await close(v.auth, game.id)).status).toBe(204);

    expect(await detail(helper.auth, game.id)).toMatchObject({
      signupOpen: false,
      gameDayDone: true,
    });
    expect(await availability(borrower.auth, game.id)).toBe(false);
    for (const res of [
      await signUp(kassenwart.auth, game.id),
      await signUp(helper.auth, game.id, { guests: 2 }),
      await signOff(helper.auth, game.id),
      await reserve(helper.auth, game.id, item.id, 1),
      await reserveBatch(borrower.auth, game.id, item.id, 1),
      await reserve(borrower.auth, game.id, item.id, 1),
      await cancel(borrower.auth, reservation.id),
    ]) {
      expect(res.status).toBe(409);
      expect(await errorCode(res)).toBe("GAME_DAY_CLOSED");
    }
  });

  it("lets the Vorstand still sign up, sign off and change reservations", async () => {
    clock = ON_DAY;
    const { v, game, item, borrower, reservation, helper } = await gameDaySetup(db);
    await close(v.auth, game.id);

    expect(await availability(v.auth, game.id)).toBe(true);
    expect((await signUp(v.auth, game.id, { memberId: helper.member.id })).status).toBe(200);
    expect((await signOff(v.auth, game.id, helper.member.id)).status).toBe(200);
    const changed = await app().request(
      RESERVATIONS,
      put({ gameId: game.id, itemId: item.id, quantity: 1, memberId: borrower.member.id }, v.auth),
    );
    expect(changed.status).toBe(200);
    expect((await cancel(v.auth, reservation.id)).status).toBe(204);
  });

  it("opens again for members after a reopen, within the deadline", async () => {
    clock = ON_DAY;
    const { v, game, helper } = await gameDaySetup(db);
    await close(v.auth, game.id);
    expect((await reopen(v.auth, game.id)).status).toBe(204);
    expect(await detail(helper.auth, game.id)).toMatchObject({
      signupOpen: true,
      gameDayDone: false,
    });
    expect((await signUp(helper.auth, game.id)).status).toBe(200);
  });

  it("marks the game day as done after the automatic close", async () => {
    clock = AUTO_CLOSED;
    const { game, helper } = await gameDaySetup(db);
    expect(await detail(helper.auth, game.id)).toMatchObject({
      signupOpen: false,
      gameDayDone: true,
    });
    const res = await signUp(helper.auth, game.id);
    expect(await errorCode(res)).toBe("GAME_DAY_CLOSED");
  });
});
