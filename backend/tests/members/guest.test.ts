import { eq } from "drizzle-orm";
import { describe, expect, it } from "vitest";
import { guestCodes, memberRoles } from "../../src/db/schema.js";
import { createField, createGame } from "../calendar/helpers.js";
import { BEFORE_DAY, ON_DAY } from "../gameday/helpers.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { createItem } from "../inventory/helpers.js";

/** SPEC-guest-role: Gast role, guest codes, what guests can and can't do. */
const db = useTestDb();
let clock = BEFORE_DAY;
const app = () => testApp(db, () => clock);
type Auth = Record<string, string>;

const call = (method: string, path: string, auth: Auth, body?: unknown) =>
  app().request(`/api/v1${path}`, {
    method,
    headers: { ...auth, "Content-Type": "application/json" },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });
const code = async (res: Response) =>
  ((await res.json()) as { error: { code: string } }).error.code;
const inDays = (days: number) => new Date(clock.getTime() + days * 86_400_000).toISOString();
const newCode = async (auth: Auth, maxUses: number, days = 30) => {
  const res = await call("POST", "/members/guest-codes", auth, {
    maxUses,
    expiresAt: inDays(days),
  });
  expect(res.status).toBe(201);
  return (await res.json()) as { id: string; code: string };
};
let n = 0;
const register = (guestCode: string, email = `gast${++n}@example.org`) =>
  app().request(
    "/api/v1/auth/guest-register",
    json({ code: guestCode, displayName: `Gast ${n}`, email, password: "geheim1234" }),
  );

describe("Gast role", () => {
  it("invites a guest alone; GAST can't be combined; a guest becomes a Mitglied", async () => {
    clock = BEFORE_DAY;
    const v = await createMember(db, ["VORSTAND"]);
    const res = await call("POST", "/members", v.auth, {
      email: "gast@example.org",
      displayName: "Gerd Gast",
      roles: ["GAST"],
    });
    expect(res.status).toBe(201);
    const { id } = (await res.json()) as { id: string };
    const roles = await db.select().from(memberRoles).where(eq(memberRoles.memberId, id));
    expect(roles.map((r) => r.role)).toEqual(["GAST"]);

    const both = await call("POST", "/members", v.auth, {
      email: "x@example.org",
      displayName: "X",
      roles: ["GAST", "KASSENWART"],
    });
    expect(both.status).toBe(400);
    expect(await code(both)).toBe("GUEST_EXCLUSIVE");

    const promoted = await call("PUT", `/members/${id}/roles`, v.auth, { roles: [] });
    expect(await promoted.json()).toEqual({ roles: ["MITGLIED"] });
  });

  it("creates, lists and ends guest codes within the limits", async () => {
    clock = BEFORE_DAY;
    const v = await createMember(db, ["VORSTAND"]);
    const tooMany = await call("POST", "/members/guest-codes", v.auth, {
      maxUses: 101,
      expiresAt: inDays(10),
    });
    expect(tooMany.status).toBe(400);
    const tooLong = await call("POST", "/members/guest-codes", v.auth, {
      maxUses: 5,
      expiresAt: inDays(91),
    });
    expect(tooLong.status).toBe(400);

    const created = await newCode(v.auth, 2);
    expect(created.code).toMatch(/^[A-Z2-9]{8}$/);
    const [stored] = await db.select().from(guestCodes);
    expect(stored!.codeHash).not.toContain(created.code);

    expect((await register(created.code)).status).toBe(201);
    const list = (await (await call("GET", "/members/guest-codes", v.auth)).json()) as {
      usedCount: number;
      maxUses: number;
      active: boolean;
    }[];
    expect(list[0]).toMatchObject({ usedCount: 1, maxUses: 2, active: true });
    expect(list[0]).not.toHaveProperty("code");

    expect((await call("POST", `/members/guest-codes/${created.id}/revoke`, v.auth)).status).toBe(
      200,
    );
    expect(await code(await register(created.code))).toBe("INVALID_CODE");
  });

  it("registers guests until the code is used up or expired, never over the limit", async () => {
    clock = BEFORE_DAY;
    const v = await createMember(db, ["VORSTAND"]);
    const { code: three } = await newCode(v.auth, 3);
    const results = await Promise.all(Array.from({ length: 10 }, () => register(three)));
    expect(results.filter((r) => r.status === 201)).toHaveLength(3);
    for (const r of results.filter((x) => x.status !== 201))
      expect(await code(r)).toBe("INVALID_CODE");
    const guests = await db.select().from(memberRoles).where(eq(memberRoles.role, "GAST"));
    expect(guests).toHaveLength(3);

    const { code: short } = await newCode(v.auth, 5, 1);
    clock = new Date(BEFORE_DAY.getTime() + 2 * 86_400_000);
    expect(await code(await register(short))).toBe("INVALID_CODE");
  });

  it("logs the new guest in and refuses a taken email without using up the code", async () => {
    clock = new Date(); // access tokens are checked against the real time

    const v = await createMember(db, ["VORSTAND"]);
    const { id, code: one } = await newCode(v.auth, 1);
    const taken = await register(one, v.member.email);
    expect(await code(taken)).toBe("EMAIL_TAKEN");
    const ok = await register(one);
    expect(ok.status).toBe(201);
    const { accessToken } = (await ok.json()) as { accessToken: string };
    const me = (await (
      await call("GET", "/me", { Authorization: `Bearer ${accessToken}` })
    ).json()) as { roles: string[]; permissions: string[] };
    expect(me.roles).toEqual(["GAST"]);
    expect(me.permissions).toEqual([
      "profile.own",
      "calendar.read",
      "announcements.read",
      "inventory.reserve",
      "legal.read",
    ]);
    const [row] = await db.select().from(guestCodes).where(eq(guestCodes.id, id));
    expect(row!.usedCount).toBe(1);
  });

  it("locks an email out after 5 wrong codes", async () => {
    clock = BEFORE_DAY;
    for (let i = 0; i < 5; i++) await register("WRONGCOD", "brute@example.org");
    expect(await code(await register("WRONGCOD", "brute@example.org"))).toBe("TOO_MANY_ATTEMPTS");
  });

  it("lets a guest sign up with guests and reserve, but not help or appear in member lists", async () => {
    clock = BEFORE_DAY;
    const v = await createMember(db, ["VORSTAND"]);
    const field = await createField(db, v.auth);
    const game = await createGame(db, v.auth, field.id, { priceCents: 1000 });
    const item = await createItem(db, v.auth, { quantity: 3, lendingPriceCents: 500 });
    const gast = await createMember(db, ["GAST"], { displayName: "Gina Gast" });
    const mitglied = await createMember(db, [], { displayName: "Max Mitglied" });

    const signup = await call("PUT", `/calendar/games/${game.id}/signup`, gast.auth, { guests: 2 });
    expect(signup.status).toBe(200);
    const reserve = await call("PUT", "/inventory/reservations", gast.auth, {
      gameId: game.id,
      itemId: item.id,
      quantity: 1,
    });
    expect(reserve.status).toBe(200);
    expect((await call("GET", "/inventory/items", gast.auth)).status).toBe(403);
    expect((await call("GET", `/calendar/games/${game.id}`, gast.auth)).status).toBe(200);

    expect(
      (await call("PUT", `/calendar/games/${game.id}/roles/orga`, gast.auth, { memberIds: [] }))
        .status,
    ).toBe(403);
    const picker = (await (await call("GET", "/calendar/members", mitglied.auth)).json()) as {
      name: string;
    }[];
    expect(picker.map((m) => m.name)).not.toContain("Gina Gast");
    const pickGuest = await call("PUT", `/calendar/games/${game.id}/roles/orga`, mitglied.auth, {
      memberIds: [gast.member.id],
    });
    expect(pickGuest.status).toBe(422);

    const time = (await (await call("GET", "/time/overview", v.auth)).json()) as {
      members: { displayName: string }[];
    };
    expect(time.members.map((m) => m.displayName)).not.toContain("Gina Gast");
    const tokens = (await (await call("GET", "/tokens/overview", v.auth)).json()) as {
      members: { displayName: string }[];
    };
    expect(tokens.members.map((m) => m.displayName)).not.toContain("Gina Gast");

    clock = ON_DAY;
    expect(
      (await call("POST", `/gameday/games/${game.id}/unlock`, gast.auth, { pin: "1234" })).status,
    ).toBe(403);
    const day = (await (await call("GET", `/gameday/games/${game.id}`, v.auth)).json()) as {
      borrowers: { displayName: string; guest: boolean }[];
    };
    expect(day.borrowers.find((b) => b.displayName === "Gina Gast")?.guest).toBe(true);
  });
});
