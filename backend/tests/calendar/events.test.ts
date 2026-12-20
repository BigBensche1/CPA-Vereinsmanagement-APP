import { describe, expect, it } from "vitest";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import { createField, createGame, NOW } from "./helpers.js";

/** SPEC-club-calendar: club dates by the Vorstand, agenda with games for Mitglieder only. */
const db = useTestDb();
const app = () => testApp(db, () => NOW);
type Auth = Record<string, string>;
const EVENTS = "/api/v1/calendar/events";

const create = (auth: Auth, body: Record<string, unknown>) =>
  app().request(EVENTS, json(body, auth));
const agenda = async (auth: Auth, from: string, to: string) => {
  const res = await app().request(`/api/v1/calendar/agenda?from=${from}&to=${to}`, {
    headers: auth,
  });
  return { status: res.status, items: res.status === 200 ? ((await res.json()) as Item[]) : [] };
};
type Item = { type: string; id: string; title?: string; color?: string; fieldName?: string };
const base = {
  title: "Jahreshauptversammlung",
  kind: "VERSAMMLUNG",
  color: "BLUE",
  startsAt: "2026-12-12T18:00:00Z",
};

describe("club dates", () => {
  it("Vorstand creates, edits and deletes; validation", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const res = await create(v.auth, { ...base, place: "", description: "Tagesordnung folgt" });
    expect(res.status).toBe(201);
    const created = (await res.json()) as { id: string; place: string | null; allDay: boolean };
    expect(created.place).toBeNull();
    expect(created.allDay).toBe(false);

    const patched = await app().request(`${EVENTS}/${created.id}`, {
      ...json({ color: "GREEN", endsAt: "2026-12-12T20:00:00Z" }, v.auth),
      method: "PATCH",
    });
    expect(patched.status).toBe(200);
    expect(((await patched.json()) as { color: string }).color).toBe("GREEN");

    const backwards = await app().request(`${EVENTS}/${created.id}`, {
      ...json({ endsAt: "2026-12-12T17:00:00Z" }, v.auth),
      method: "PATCH",
    });
    expect(backwards.status).toBe(400);
    expect((await create(v.auth, { ...base, title: " " })).status).toBe(400);
    expect((await create(v.auth, { ...base, kind: "ARBEITSEINSATZ" })).status).toBe(400);
    expect((await create(v.auth, { ...base, color: "PINK" })).status).toBe(400);

    const del = await app().request(`${EVENTS}/${created.id}`, {
      method: "DELETE",
      headers: v.auth,
    });
    expect(del.status).toBe(204);
    expect((await app().request(`${EVENTS}/${created.id}`, { headers: v.auth })).status).toBe(404);
  });

  it("agenda merges games and dates in order; Vorstand-only dates hidden; guests refused", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const field = await createField(db, v.auth);
    const game = await createGame(db, v.auth, field.id); // 14.12.2026 09:00 UTC
    await create(v.auth, {
      ...base,
      title: "Feier",
      kind: "FEIER",
      color: "RED",
      startsAt: "2026-12-20T17:00:00Z",
    });
    const secret = (await (
      await create(v.auth, {
        ...base,
        title: "Vorstandssitzung",
        kind: "SITZUNG",
        vorstandOnly: true,
      })
    ).json()) as { id: string };
    await create(v.auth, { ...base, title: "Januar", startsAt: "2027-01-10T18:00:00Z" });

    const m = await createMember(db, []);
    const mine = await agenda(m.auth, "2026-12-01T00:00:00Z", "2027-01-01T00:00:00Z");
    expect(mine.status).toBe(200);
    expect(mine.items.map((i) => i.title ?? i.type)).toEqual(["GAME", "Feier"]);
    expect(mine.items[0]).toMatchObject({ type: "GAME", id: game.id, fieldName: field.name });
    expect((await app().request(`${EVENTS}/${secret.id}`, { headers: m.auth })).status).toBe(404);

    const vorstand = await agenda(v.auth, "2026-12-01T00:00:00Z", "2027-01-01T00:00:00Z");
    expect(vorstand.items.map((i) => i.title ?? i.type)).toEqual([
      "Vorstandssitzung",
      "GAME",
      "Feier",
    ]);

    const gast = await createMember(db, ["GAST"]);
    expect((await agenda(gast.auth, "2026-12-01T00:00:00Z", "2027-01-01T00:00:00Z")).status).toBe(
      403,
    );
    expect((await agenda(m.auth, "2027-01-01T00:00:00Z", "2026-12-01T00:00:00Z")).status).toBe(400);
  });

  it("a multi-day date shows in a range that starts after its first day", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    await create(v.auth, {
      ...base,
      title: "Trainingslager",
      kind: "TRAINING",
      allDay: true,
      startsAt: "2026-11-29T23:00:00Z",
      endsAt: "2026-12-02T23:00:00Z",
    });
    const dec = await agenda(v.auth, "2026-11-30T23:00:00Z", "2026-12-31T23:00:00Z");
    expect(dec.items.map((i) => i.title)).toEqual(["Trainingslager"]);
  });
});
