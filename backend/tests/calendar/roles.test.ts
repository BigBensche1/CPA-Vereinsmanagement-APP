import { describe, expect, it } from "vitest";
import { createMember, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { AUTO_CLOSED, BEFORE_DAY, errorCode, GAMEDAY, put } from "../gameday/helpers.js";
import { createField, createGame, GAMES } from "./helpers.js";

const db = useTestDb();
let clock = BEFORE_DAY;
const app = () => testApp(db, () => clock);

type Auth = Record<string, string>;
type Holder = { memberId: string; name: string };
type Detail = {
  roles: { orga: Holder[]; leitung: Holder[]; aufbau: Holder[] };
  rolesEditable: boolean;
};

const setRole = (auth: Auth, gameId: string, role: string, memberIds: string[]) =>
  app().request(`${GAMES}/${gameId}/roles/${role}`, put({ memberIds }, auth));
const detail = async (auth: Auth, gameId: string) =>
  (await (await app().request(`${GAMES}/${gameId}`, { headers: auth })).json()) as Detail;

async function setup() {
  clock = BEFORE_DAY;
  const v = await createMember(db, ["VORSTAND"], { displayName: "Vera Vorstand" });
  const field = await createField(db, v.auth);
  const game = await createGame(db, v.auth, field.id);
  const max = await createMember(db, [], { displayName: "Max Muster" });
  const anna = await createMember(db, [], { displayName: "Anna Aufbau" });
  return { v, game, max, anna };
}

describe("game roles", () => {
  it("lets a member put themselves and others on a job; everyone sees the names", async () => {
    const { v, game, max, anna } = await setup();
    const res = await setRole(max.auth, game.id, "aufbau", [max.member.id, anna.member.id]);
    expect(res.status).toBe(200);
    const expected = [
      { memberId: anna.member.id, name: "Anna Aufbau" },
      { memberId: max.member.id, name: "Max Muster" },
    ];
    expect(((await res.json()) as Detail).roles.aufbau).toEqual(expected);
    const seen = await detail(v.auth, game.id);
    expect(seen.roles).toEqual({ orga: [], leitung: [], aufbau: expected });
    expect(seen.rolesEditable).toBe(true);
    expect((await detail(anna.auth, game.id)).roles.aufbau).toEqual(expected);
  });

  it("replaces the list per job, ignores duplicates and clears with an empty list", async () => {
    const { game, max, anna } = await setup();
    await setRole(max.auth, game.id, "orga", [max.member.id, max.member.id]);
    await setRole(max.auth, game.id, "leitung", [anna.member.id]);
    await setRole(anna.auth, game.id, "orga", [anna.member.id]);
    let roles = (await detail(max.auth, game.id)).roles;
    expect(roles.orga.map((h) => h.name)).toEqual(["Anna Aufbau"]);
    expect(roles.leitung.map((h) => h.name)).toEqual(["Anna Aufbau"]);
    await setRole(max.auth, game.id, "orga", []);
    roles = (await detail(max.auth, game.id)).roles;
    expect(roles.orga).toEqual([]);
    expect(roles.leitung).toHaveLength(1);
  });

  it("rejects unknown, inactive or invited members and unknown jobs", async () => {
    const { game, max } = await setup();
    const gone = await createMember(db, [], { status: "deactivated" });
    const invited = await createMember(db, [], { status: "invited" });
    for (const id of [gone.member.id, invited.member.id, "00000000-0000-4000-8000-000000000000"]) {
      const res = await setRole(max.auth, game.id, "orga", [max.member.id, id]);
      expect(res.status).toBe(422);
      expect(await errorCode(res)).toBe("INVALID_MEMBERS");
    }
    expect((await detail(max.auth, game.id)).roles.orga).toEqual([]);
    expect((await setRole(max.auth, game.id, "kasse", [max.member.id])).status).toBe(400);
    const missing = "00000000-0000-4000-8000-000000000000";
    expect((await setRole(max.auth, missing, "orga", [])).status).toBe(404);
  });

  it("locks for everyone once the game day is closed, and opens again after a reopen", async () => {
    const { v, game, max } = await setup();
    clock = new Date("2026-12-14T08:00:00Z");
    await app().request(`${GAMEDAY}/${game.id}/close`, { method: "POST", headers: v.auth });
    expect((await detail(max.auth, game.id)).rolesEditable).toBe(false);
    for (const auth of [max.auth, v.auth]) {
      const res = await setRole(auth, game.id, "orga", [max.member.id]);
      expect(res.status).toBe(409);
      expect(await errorCode(res)).toBe("GAME_DAY_CLOSED");
    }
    await app().request(`${GAMEDAY}/${game.id}/reopen`, { method: "POST", headers: v.auth });
    expect((await setRole(max.auth, game.id, "orga", [max.member.id])).status).toBe(200);
  });

  it("locks after the automatic close", async () => {
    const { v, game, max } = await setup();
    clock = AUTO_CLOSED;
    expect((await detail(max.auth, game.id)).rolesEditable).toBe(false);
    expect((await setRole(v.auth, game.id, "orga", [max.member.id])).status).toBe(409);
  });

  it("removes the roles when the game is deleted", async () => {
    const { v, game, max } = await setup();
    await setRole(max.auth, game.id, "orga", [max.member.id]);
    expect(
      (await app().request(`${GAMES}/${game.id}`, { method: "DELETE", headers: v.auth })).status,
    ).toBe(204);
    expect((await setRole(max.auth, game.id, "orga", [])).status).toBe(404);
  });

  it("keeps roles off the Spielkalender list", async () => {
    const { game, max } = await setup();
    await setRole(max.auth, game.id, "orga", [max.member.id]);
    const list = (await (
      await app().request(`${GAMES}?when=upcoming`, { headers: max.auth })
    ).json()) as Record<string, unknown>[];
    expect(list.find((g) => g.id === game.id)).not.toHaveProperty("roles");
  });
});

describe("member list for the role picker", () => {
  it("lists only active members with id and name, sorted", async () => {
    const { max } = await setup();
    await createMember(db, [], { displayName: "Zoe Weg", status: "deactivated" });
    const res = await app().request("/api/v1/calendar/members", { headers: max.auth });
    expect(res.status).toBe(200);
    const list = (await res.json()) as Record<string, unknown>[];
    expect(list.map((m) => m.name)).toEqual(["Anna Aufbau", "Max Muster", "Vera Vorstand"]);
    expect(Object.keys(list[0]!).sort()).toEqual(["id", "name"]);
  });
});
