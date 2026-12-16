import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { gameDays } from "../../src/db/schema.js";
import { viennaMidnightAfter } from "../../src/gameday/time.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import {
  AUTO_CLOSED,
  BEFORE_DAY,
  errorCode,
  GAMEDAY,
  gameDaySetup,
  LAST_MINUTE,
  ON_DAY,
  put,
} from "./helpers.js";

const db = useTestDb();
let clock = BEFORE_DAY;
const app = () => testApp(db, () => clock);

type View = {
  game: { id: string; field: { name: string }; signedUpCount: number };
  isGameDay: boolean;
  closed: boolean;
  pinSet: boolean;
  unlocked: boolean;
  pinSetBy?: string | null;
  pinSetAt?: string | null;
  borrowers?: {
    memberId: string;
    displayName: string;
    feeCents: number;
    paid: unknown;
    items: {
      itemId: string;
      reservationId: string | null;
      reserved: number;
      lendings: unknown[];
    }[];
  }[];
};

const view = async (auth: Record<string, string>, gameId: string) => {
  const res = await app().request(`${GAMEDAY}/${gameId}`, { headers: auth });
  expect(res.status).toBe(200);
  return (await res.json()) as View;
};
const setPin = (auth: Record<string, string>, gameId: string, pin: string) =>
  app().request(`${GAMEDAY}/${gameId}/pin`, put({ pin }, auth));
const unlock = (auth: Record<string, string>, gameId: string, pin: string) =>
  app().request(`${GAMEDAY}/${gameId}/unlock`, json({ pin }, auth));
const reopen = (auth: Record<string, string>, gameId: string) =>
  app().request(`${GAMEDAY}/${gameId}/reopen`, { method: "POST", headers: auth });

describe("game day: day PIN and access", () => {
  it("stores only a hash of the PIN, with who set it and when", async () => {
    clock = BEFORE_DAY;
    const { v, game } = await gameDaySetup(db);
    expect((await setPin(v.auth, game.id, "4711")).status).toBe(204);

    const [row] = await db.select().from(gameDays).where(eq(gameDays.gameId, game.id));
    expect(row?.pinHash).toMatch(/^\$argon2/);
    expect(row?.pinHash).not.toContain("4711");

    const seen = await view(v.auth, game.id);
    expect(seen).toMatchObject({ pinSet: true, unlocked: true, pinSetBy: "Vera Vorstand" });
    expect(seen.pinSetAt).toBe(BEFORE_DAY.toISOString());
  });

  it("refuses PINs that aren't 4 to 6 digits", async () => {
    const { v, game } = await gameDaySetup(db);
    for (const pin of ["123", "1234567", "12a4", ""]) {
      expect((await setPin(v.auth, game.id, pin)).status).toBe(400);
    }
  });

  it("shows members without the PIN only the header, never borrowers", async () => {
    clock = ON_DAY;
    const { v, game, helper } = await gameDaySetup(db);
    await setPin(v.auth, game.id, "4711");
    const kassenwart = await createMember(db, ["KASSENWART"]);
    for (const who of [helper, kassenwart]) {
      const seen = await view(who.auth, game.id);
      expect(seen).toMatchObject({ isGameDay: true, closed: false, pinSet: true, unlocked: false });
      expect(seen.game).toMatchObject({ id: game.id, signedUpCount: 1 });
      expect(seen.borrowers).toBeUndefined();
      expect(seen.pinSetBy).toBeUndefined();
    }
  });

  it("unlocks borrowers with the right PIN on the game day", async () => {
    const { v, game, helper, borrower, item, reservation } = await gameDaySetup(db);
    clock = BEFORE_DAY;
    await setPin(v.auth, game.id, "4711");
    const early = await unlock(helper.auth, game.id, "4711");
    expect(early.status).toBe(409);
    expect(await errorCode(early)).toBe("NOT_GAME_DAY");

    clock = ON_DAY;
    const wrong = await unlock(helper.auth, game.id, "0000");
    expect(wrong.status).toBe(403);
    expect(await errorCode(wrong)).toBe("PIN_WRONG");
    expect((await unlock(helper.auth, game.id, "4711")).status).toBe(204);

    const seen = await view(helper.auth, game.id);
    expect(seen).toMatchObject({ unlocked: true, pinSetBy: "Vera Vorstand" });
    expect(seen.borrowers).toEqual([
      {
        memberId: borrower.member.id,
        displayName: "Bert Borger",
        guest: false,
        gameFee: null,
        feeCents: 3000,
        paid: null,
        status: "open",
        items: [
          expect.objectContaining({
            itemId: item.id,
            reservationId: reservation.id,
            reserved: 2,
            owed: 2,
            feeCents: 3000,
            paid: null,
            lendings: [],
          }),
        ],
      },
    ]);
  });

  it("locks a member out for 15 minutes after 5 wrong tries", async () => {
    clock = ON_DAY;
    const { v, game, helper } = await gameDaySetup(db);
    await setPin(v.auth, game.id, "4711");
    for (let i = 0; i < 4; i++) {
      expect(await errorCode(await unlock(helper.auth, game.id, "0000"))).toBe("PIN_WRONG");
    }
    const fifth = await unlock(helper.auth, game.id, "0000");
    expect(fifth.status).toBe(429);
    expect(await errorCode(fifth)).toBe("PIN_LOCKED");
    expect(await errorCode(await unlock(helper.auth, game.id, "4711"))).toBe("PIN_LOCKED");

    clock = new Date(ON_DAY.getTime() + 16 * 60_000);
    expect((await unlock(helper.auth, game.id, "4711")).status).toBe(204);
  });

  it("says when no PIN is set yet", async () => {
    clock = ON_DAY;
    const { game, helper } = await gameDaySetup(db);
    const res = await unlock(helper.auth, game.id, "4711");
    expect(res.status).toBe(409);
    expect(await errorCode(res)).toBe("PIN_NOT_SET");
  });

  it("a new PIN ends earlier unlocks", async () => {
    clock = ON_DAY;
    const { v, game, helper } = await gameDaySetup(db);
    await setPin(v.auth, game.id, "4711");
    await unlock(helper.auth, game.id, "4711");
    await setPin(v.auth, game.id, "8080");
    expect((await view(helper.auth, game.id)).unlocked).toBe(false);
    expect((await unlock(helper.auth, game.id, "8080")).status).toBe(204);
  });

  it("closes by itself at the end of the day after the game", async () => {
    clock = ON_DAY;
    const { v, game, helper } = await gameDaySetup(db);
    await setPin(v.auth, game.id, "4711");
    await unlock(helper.auth, game.id, "4711");

    clock = LAST_MINUTE;
    expect(await view(helper.auth, game.id)).toMatchObject({ closed: false, unlocked: true });

    clock = AUTO_CLOSED;
    expect(await view(helper.auth, game.id)).toMatchObject({ closed: true, unlocked: false });
    expect(await errorCode(await unlock(helper.auth, game.id, "4711"))).toBe("GAME_DAY_CLOSED");
    expect(await errorCode(await setPin(v.auth, game.id, "1111"))).toBe("GAME_DAY_CLOSED");
    // The Vorstand still sees everything.
    expect((await view(v.auth, game.id)).borrowers).toHaveLength(1);
  });

  it("lets only a closed game day be reopened; the PIN then works again", async () => {
    clock = ON_DAY;
    const { v, game, helper } = await gameDaySetup(db);
    await setPin(v.auth, game.id, "4711");
    const open = await reopen(v.auth, game.id);
    expect(open.status).toBe(409);
    expect(await errorCode(open)).toBe("GAME_DAY_NOT_CLOSED");

    clock = AUTO_CLOSED;
    expect((await reopen(v.auth, game.id)).status).toBe(204);
    expect((await view(helper.auth, game.id)).closed).toBe(false);
    expect((await unlock(helper.auth, game.id, "4711")).status).toBe(204);

    // Reopened on 16.12. (Vienna): open until the end of 17.12. (17.12. 23:00 UTC).
    clock = new Date("2026-12-17T22:59:00Z");
    expect((await view(helper.auth, game.id)).closed).toBe(false);
    clock = new Date("2026-12-17T23:00:00Z");
    expect((await view(helper.auth, game.id)).closed).toBe(true);
  });

  it("returns 404 for an unknown game", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const res = await app().request(`${GAMEDAY}/00000000-0000-4000-8000-000000000000`, {
      headers: v.auth,
    });
    expect(res.status).toBe(404);
  });
});

describe("viennaMidnightAfter", () => {
  it("handles winter and summer time", () => {
    expect(viennaMidnightAfter(new Date("2026-12-14T09:00:00Z"), 2).toISOString()).toBe(
      "2026-12-15T23:00:00.000Z",
    );
    expect(viennaMidnightAfter(new Date("2026-07-04T09:00:00Z"), 0).toISOString()).toBe(
      "2026-07-03T22:00:00.000Z",
    );
    // Day of the switch to summer time (29.03.2026): midnight is still winter time.
    expect(viennaMidnightAfter(new Date("2026-03-28T12:00:00Z"), 1).toISOString()).toBe(
      "2026-03-28T23:00:00.000Z",
    );
    // 23:30 in Vienna is still the 14th; midnight after it starts the 15th.
    expect(viennaMidnightAfter(new Date("2026-12-14T22:30:00Z"), 1).toISOString()).toBe(
      "2026-12-14T23:00:00.000Z",
    );
    // 00:30 in Vienna on the 15th (still the 14th in UTC).
    expect(viennaMidnightAfter(new Date("2026-12-14T23:30:00Z"), 0).toISOString()).toBe(
      "2026-12-14T23:00:00.000Z",
    );
  });
});
