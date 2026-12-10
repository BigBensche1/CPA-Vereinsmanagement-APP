import { describe, expect, it } from "vitest";
import { createMember, json } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { calendarApp, createField, createGame, type Game, GAMES, NOW, patch } from "./helpers.js";

const db = useTestDb();
const app = () => calendarApp(db);
const vorstand = async () => (await createMember(db, ["VORSTAND"])).auth;

const put = (body: unknown, headers: Record<string, string>) => ({
  ...json(body, headers),
  method: "PUT",
});
const signup = (gameId: string, body: unknown, auth: Record<string, string>) =>
  app().request(`${GAMES}/${gameId}/signup`, put(body, auth));
const leave = (gameId: string, auth: Record<string, string>, memberId?: string) =>
  app().request(`${GAMES}/${gameId}/signup${memberId ? `?memberId=${memberId}` : ""}`, {
    method: "DELETE",
    headers: auth,
  });

async function game(body: Record<string, unknown> = {}) {
  const v = await vorstand();
  const f = await createField(db, v);
  return { v, game: await createGame(db, v, f.id, body) };
}

describe("game sign-ups", () => {
  it("signs a member up with guests, changes the guests and cancels", async () => {
    const { game: g } = await game();
    const { auth } = await createMember(db);
    const res = await signup(g.id, { guests: 2 }, auth);
    expect(res.status).toBe(200);
    expect(await res.json()).toMatchObject({ signedUpCount: 3, mySignup: { guests: 2 } });
    const changed = (await (await signup(g.id, { guests: 0 }, auth)).json()) as Game;
    expect(changed).toMatchObject({ signedUpCount: 1, mySignup: { guests: 0 } });
    const left = await leave(g.id, auth);
    expect(await left.json()).toMatchObject({ signedUpCount: 0, mySignup: null });
    expect((await leave(g.id, auth)).status).toBe(404);
  });

  it("defaults to no guests and rejects more than 10", async () => {
    const { game: g } = await game();
    const { auth } = await createMember(db);
    expect(await (await signup(g.id, {}, auth)).json()).toMatchObject({ signedUpCount: 1 });
    expect((await signup(g.id, { guests: 11 }, auth)).status).toBe(400);
  });

  it("counts guests against max. players, also when changing", async () => {
    const { game: g } = await game({ maxPlayers: 4 });
    const a = await createMember(db);
    const b = await createMember(db);
    expect((await signup(g.id, { guests: 2 }, a.auth)).status).toBe(200);
    const tooMany = await signup(g.id, { guests: 1 }, b.auth);
    expect(tooMany.status).toBe(409);
    expect(await tooMany.json()).toMatchObject({ error: { code: "GAME_FULL" } });
    expect((await signup(g.id, { guests: 0 }, b.auth)).status).toBe(200);
    // a's own spots are freed before the check: 3 → 3 is fine, 3 → 4 is not.
    expect((await signup(g.id, { guests: 2 }, a.auth)).status).toBe(200);
    expect((await signup(g.id, { guests: 3 }, a.auth)).status).toBe(409);
  });

  it("lets only one of two parallel requests take the last spot", async () => {
    const { game: g } = await game({ maxPlayers: 1 });
    const a = await createMember(db);
    const b = await createMember(db);
    const statuses = (await Promise.all([signup(g.id, {}, a.auth), signup(g.id, {}, b.auth)])).map(
      (r) => r.status,
    );
    expect(statuses.sort()).toEqual([200, 409]);
  });

  it("closes sign-up, changes and cancelling for members after the deadline, not for the Vorstand", async () => {
    const { v, game: g } = await game();
    const { member, auth } = await createMember(db);
    expect((await signup(g.id, {}, auth)).status).toBe(200);
    await app().request(
      `${GAMES}/${g.id}`,
      patch({ signupDeadline: new Date(NOW.getTime() - 1000).toISOString() }, v),
    );
    for (const res of [await signup(g.id, { guests: 1 }, auth), await leave(g.id, auth)]) {
      expect(res.status).toBe(409);
      expect(await res.json()).toMatchObject({ error: { code: "SIGNUP_CLOSED" } });
    }
    expect((await signup(g.id, { guests: 1, memberId: member.id }, v)).status).toBe(200);
    expect((await leave(g.id, v, member.id)).status).toBe(200);
  });

  it("closes sign-up at the start when there is no deadline", async () => {
    const { game: g } = await game({ startsAt: new Date(NOW.getTime() - 1000).toISOString() });
    const { auth } = await createMember(db);
    expect(await (await signup(g.id, {}, auth)).json()).toMatchObject({
      error: { code: "SIGNUP_CLOSED" },
    });
  });

  it("refuses sign-ups for a cancelled game but lets people leave it", async () => {
    const { v, game: g } = await game();
    const { auth } = await createMember(db);
    await signup(g.id, {}, auth);
    await app().request(`${GAMES}/${g.id}`, patch({ cancelled: true }, v));
    const res = await signup(g.id, { guests: 1 }, auth);
    expect(await res.json()).toMatchObject({ error: { code: "GAME_CANCELLED" } });
    expect((await leave(g.id, auth)).status).toBe(200);
  });

  it("lets the Vorstand sign others up and out, but not a plain member", async () => {
    const { v, game: g } = await game();
    const a = await createMember(db);
    const b = await createMember(db, ["KASSENWART"]);
    const res = await signup(g.id, { guests: 1, memberId: a.member.id }, v);
    expect(await res.json()).toMatchObject({ signedUpCount: 2, mySignup: null });
    expect((await signup(g.id, { memberId: a.member.id }, b.auth)).status).toBe(403);
    expect((await leave(g.id, b.auth, a.member.id)).status).toBe(403);
    expect((await leave(g.id, v, a.member.id)).status).toBe(200);
    const unknown = "00000000-0000-4000-8000-000000000000";
    expect((await signup(g.id, { memberId: unknown }, v)).status).toBe(404);
  });

  it("shows names only to the Vorstand", async () => {
    const { v, game: g } = await game();
    const anna = await createMember(db, [], { displayName: "Anna Zeller" });
    const bernd = await createMember(db, ["KASSENWART"], { displayName: "Bernd Auer" });
    await signup(g.id, { guests: 2 }, anna.auth);
    await signup(g.id, {}, bernd.auth);

    const detail = await (await app().request(`${GAMES}/${g.id}`, { headers: v })).json();
    expect(detail).toMatchObject({
      signedUpCount: 4,
      signups: [
        { memberId: anna.member.id, displayName: "Anna Zeller", guests: 2 },
        { memberId: bernd.member.id, displayName: "Bernd Auer", guests: 0 },
      ],
    });

    // No response to a non-Vorstand caller contains another member's name.
    const responses = [
      await app().request(`${GAMES}/${g.id}`, { headers: bernd.auth }),
      await app().request(GAMES, { headers: bernd.auth }),
      await app().request(`${GAMES}?when=past`, { headers: bernd.auth }),
      await signup(g.id, { guests: 1 }, bernd.auth),
      await leave(g.id, bernd.auth),
    ];
    for (const res of responses) {
      const text = await res.text();
      expect(text).not.toContain("Anna");
      expect(text).not.toContain(anna.member.id);
      expect(text).not.toContain("signups");
    }
  });

  it("answers 404 for an unknown game", async () => {
    const { auth } = await createMember(db);
    const id = "00000000-0000-4000-8000-000000000000";
    expect((await signup(id, {}, auth)).status).toBe(404);
    expect((await leave(id, auth)).status).toBe(404);
  });
});
