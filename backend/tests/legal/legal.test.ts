import { describe, expect, it } from "vitest";
import { legalVersions } from "../../src/db/schema.js";
import { createMember, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { BEFORE_DAY, errorCode, gameDaySetup, put } from "../gameday/helpers.js";

/** SPEC-legal: versioned AGB/Datenschutz/Impressum; own sign-ups and reservations need acceptance. */
const db = useTestDb();
let clock = BEFORE_DAY;
const app = () => testApp(db, () => clock);
type Auth = Record<string, string>;

const call = (method: string, path: string, auth: Auth = {}, body?: unknown) =>
  app().request(`/api/v1${path}`, {
    method,
    headers: { ...auth, "Content-Type": "application/json" },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });
type Overview = {
  documents: { doc: string; current: { id: string; text: string } | null }[];
  acceptanceRequired: boolean;
};
const overview = async (auth: Auth) =>
  (await (await call("GET", "/legal", auth)).json()) as Overview;
const publish = async (auth: Auth, doc: string, text: string) => {
  const res = await call("PUT", `/legal/${doc}`, auth, { text });
  expect(res.status).toBe(201);
  return (await res.json()) as { id: string };
};
const acceptCurrent = async (auth: Auth) => {
  const o = await overview(auth);
  const id = (doc: string) => o.documents.find((d) => d.doc === doc)!.current?.id ?? null;
  return call("POST", "/legal/accept", auth, {
    agbVersionId: id("AGB"),
    datenschutzVersionId: id("DATENSCHUTZ"),
  });
};
const signUp = (auth: Auth, gameId: string, memberId?: string) =>
  app().request(`/api/v1/calendar/games/${gameId}/signup`, put(memberId ? { memberId } : {}, auth));
const reserve = (auth: Auth, gameId: string, itemId: string, quantity: number) =>
  app().request("/api/v1/inventory/reservations", put({ gameId, itemId, quantity }, auth));
const reserveBatch = (auth: Auth, gameId: string, itemId: string, quantity: number) =>
  app().request(
    `/api/v1/inventory/games/${gameId}/reservations`,
    put({ lines: [{ itemId, quantity }] }, auth),
  );

describe("legal texts", () => {
  it("nothing published: no acceptance needed, sign-up works as before", async () => {
    clock = BEFORE_DAY;
    const { game, helper } = await gameDaySetup(db);
    const o = await overview(helper.auth);
    expect(o.acceptanceRequired).toBe(false);
    expect(o.documents.map((d) => [d.doc, d.current])).toEqual([
      ["AGB", null],
      ["DATENSCHUTZ", null],
      ["IMPRESSUM", null],
    ]);
    expect((await signUp(helper.auth, game.id)).status).toBe(200);
    expect((await call("GET", "/legal/public/IMPRESSUM")).status).toBe(404);
  });

  it("publishes versions, keeps old ones, public read only for Impressum + Datenschutz", async () => {
    clock = BEFORE_DAY;
    const v = await createMember(db, ["VORSTAND"]);
    await publish(v.auth, "IMPRESSUM", "Impressum v1");
    clock = new Date(BEFORE_DAY.getTime() + 60_000);
    await publish(v.auth, "IMPRESSUM", "Impressum v2");
    await publish(v.auth, "AGB", "AGB v1");

    const pub = await call("GET", "/legal/public/IMPRESSUM");
    expect(pub.status).toBe(200);
    expect(((await pub.json()) as { text: string }).text).toBe("Impressum v2");
    expect((await call("GET", "/legal/public/AGB")).status).toBe(400);
    expect(await db.select().from(legalVersions)).toHaveLength(3);

    const gast = await createMember(db, ["GAST"]);
    const o = await overview(gast.auth);
    expect(o.documents.find((d) => d.doc === "AGB")!.current!.text).toBe("AGB v1");
    expect(o.acceptanceRequired).toBe(true);
    // Impressum alone never needs acceptance.
    expect((await call("PUT", "/legal/IMPRESSUM", gast.auth, { text: "x" })).status).toBe(403);
  });

  it("own sign-up and reservations need acceptance; a new version needs it again", async () => {
    clock = BEFORE_DAY;
    const { v, game, item, helper } = await gameDaySetup(db);
    await publish(v.auth, "AGB", "AGB v1");
    await publish(v.auth, "DATENSCHUTZ", "DS v1");

    const refused = await signUp(helper.auth, game.id);
    expect(refused.status).toBe(409);
    expect(await errorCode(refused)).toBe("TERMS_NOT_ACCEPTED");
    expect(await errorCode(await reserve(helper.auth, game.id, item.id, 1))).toBe(
      "TERMS_NOT_ACCEPTED",
    );
    expect(await errorCode(await reserveBatch(helper.auth, game.id, item.id, 1))).toBe(
      "TERMS_NOT_ACCEPTED",
    );
    // The Vorstand signing up someone else is not blocked (and the Vorstand hasn't accepted either).
    expect((await signUp(v.auth, game.id, helper.member.id)).status).toBe(200);

    expect((await acceptCurrent(helper.auth)).status).toBe(200);
    expect((await overview(helper.auth)).acceptanceRequired).toBe(false);
    expect((await signUp(helper.auth, game.id)).status).toBe(200);
    expect((await reserve(helper.auth, game.id, item.id, 1)).status).toBe(200);

    clock = new Date(BEFORE_DAY.getTime() + 60_000);
    await publish(v.auth, "DATENSCHUTZ", "DS v2");
    expect((await overview(helper.auth)).acceptanceRequired).toBe(true);
    expect(await errorCode(await signUp(helper.auth, game.id))).toBe("TERMS_NOT_ACCEPTED");
    // Removing own gear (quantity 0) still works without accepting.
    expect((await reserveBatch(helper.auth, game.id, item.id, 0)).status).toBe(200);
  });

  it("accepting stale versions is refused; stats count active people who accepted", async () => {
    clock = BEFORE_DAY;
    const v = await createMember(db, ["VORSTAND"]);
    const m = await createMember(db, [], { displayName: "Anna" });
    const g = await createMember(db, ["GAST"], { displayName: "Gerd" });
    const agb1 = await publish(v.auth, "AGB", "AGB v1");
    clock = new Date(BEFORE_DAY.getTime() + 60_000);
    await publish(v.auth, "AGB", "AGB v2");

    const stale = await call("POST", "/legal/accept", m.auth, {
      agbVersionId: agb1.id,
      datenschutzVersionId: null,
    });
    expect(stale.status).toBe(409);
    expect(await errorCode(stale)).toBe("TERMS_CHANGED");

    expect((await acceptCurrent(g.auth)).status).toBe(200);
    expect((await acceptCurrent(g.auth)).status).toBe(200); // idempotent

    const stats = (await (await call("GET", "/legal/stats", v.auth)).json()) as {
      active: number;
      acceptedCurrent: number;
      members: { displayName: string; acceptedCurrent: boolean; acceptedAt: string | null }[];
    };
    expect(stats.active).toBe(3);
    expect(stats.acceptedCurrent).toBe(1);
    const gerd = stats.members.find((p) => p.displayName === "Gerd")!;
    expect(gerd.acceptedCurrent).toBe(true);
    expect(gerd.acceptedAt).not.toBeNull();
    expect((await call("GET", "/legal/stats", m.auth)).status).toBe(403);
  });
});
