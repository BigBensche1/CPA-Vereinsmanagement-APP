import { describe, expect, it } from "vitest";
import { testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { AUTO_CLOSED, GAMEDAY, gameDaySetup, ON_DAY } from "./helpers.js";

const db = useTestDb();
let clock = ON_DAY;
const app = () => testApp(db, () => clock);

type Auth = Record<string, string>;
type Marker = { by: string | null; at: string } | null;

const marker = async (auth: Auth, gameId: string) => {
  const day = (await (await app().request(`${GAMEDAY}/${gameId}`, { headers: auth })).json()) as {
    game: { gameDayClosed: Marker };
  };
  const detail = (await (
    await app().request(`/api/v1/calendar/games/${gameId}`, { headers: auth })
  ).json()) as { gameDayClosed: Marker };
  const upcoming = (await (
    await app().request(`/api/v1/calendar/games?when=upcoming`, { headers: auth })
  ).json()) as { id: string; gameDayClosed: Marker }[];
  return {
    day: day.game.gameDayClosed,
    detail: detail.gameDayClosed,
    list: upcoming.find((g) => g.id === gameId)?.gameDayClosed,
  };
};

describe("game day: closed marker", () => {
  it("shows who closed the game day and when, until it is reopened", async () => {
    clock = ON_DAY;
    const { v, game, borrower } = await gameDaySetup(db);
    expect(await marker(borrower.auth, game.id)).toEqual({ day: null, detail: null, list: null });

    await app().request(`${GAMEDAY}/${game.id}/close`, { method: "POST", headers: v.auth });
    const closed = { by: "Vera Vorstand", at: ON_DAY.toISOString() };
    expect(await marker(borrower.auth, game.id)).toEqual({
      day: closed,
      detail: closed,
      list: closed,
    });

    await app().request(`${GAMEDAY}/${game.id}/reopen`, { method: "POST", headers: v.auth });
    expect((await marker(borrower.auth, game.id)).detail).toBeNull();
  });

  it("has no marker after the automatic close", async () => {
    clock = AUTO_CLOSED;
    const { game, borrower } = await gameDaySetup(db);
    expect((await marker(borrower.auth, game.id)).detail).toBeNull();
  });
});
