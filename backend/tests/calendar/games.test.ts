import { describe, expect, it } from "vitest";
import { createMember, json } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";
import {
  addSignup,
  calendarApp,
  createField,
  createGame,
  del,
  type Game,
  GAMES,
  NOW,
  patch,
} from "./helpers.js";

const db = useTestDb();
const app = () => calendarApp(db);
const vorstand = async () => (await createMember(db, ["VORSTAND"])).auth;

async function list(auth: Record<string, string>, when?: string) {
  const res = await app().request(when ? `${GAMES}?when=${when}` : GAMES, { headers: auth });
  expect(res.status).toBe(200);
  return (await res.json()) as Game[];
}

describe("calendar games", () => {
  it("creates a game with all optional fields and shows it to members", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const g = await createGame(db, v, f.id, {
      endsAt: "2026-12-14T16:00:00+01:00",
      priceCents: 1250,
      maxPlayers: 24,
      signupDeadline: "2026-12-13T18:00:00+01:00",
      notes: "Mittagessen inklusive",
    });
    expect(g).toMatchObject({
      startsAt: "2026-12-14T09:00:00.000Z",
      priceCents: 1250,
      maxPlayers: 24,
      cancelled: false,
      full: false,
      signupOpen: true,
      signedUpCount: 0,
      mySignup: null,
      field: { name: "Waldgelände", address: "Waldweg 1, 1234 Wald" },
    });
    const { auth } = await createMember(db);
    expect((await list(auth)).map((x) => x.id)).toEqual([g.id]);
    const detail = await app().request(`${GAMES}/${g.id}`, { headers: auth });
    expect(await detail.json()).toMatchObject({ id: g.id, notes: "Mittagessen inklusive" });
  });

  it("splits upcoming (soonest first) and past (newest first) around now", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const later = await createGame(db, v, f.id, { startsAt: "2027-01-10T10:00:00+01:00" });
    const soon = await createGame(db, v, f.id, { startsAt: "2026-12-10T12:00:01+01:00" });
    const old = await createGame(db, v, f.id, { startsAt: "2026-11-01T10:00:00+01:00" });
    const justPast = await createGame(db, v, f.id, { startsAt: "2026-12-10T11:59:00+01:00" });
    expect((await list(v)).map((g) => g.id)).toEqual([soon.id, later.id]);
    expect((await list(v, "past")).map((g) => g.id)).toEqual([justPast.id, old.id]);
  });

  it("keeps the local time across the DST change (summer game)", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const g = await createGame(db, v, f.id, { startsAt: "2027-04-03T10:00:00+02:00" });
    expect(g.startsAt).toBe("2027-04-03T08:00:00.000Z");
  });

  it("counts members plus guests and shows my own sign-up", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const g = await createGame(db, v, f.id, { maxPlayers: 4 });
    const a = await createMember(db);
    const b = await createMember(db);
    await addSignup(db, g.id, a.member.id, 2);
    await addSignup(db, g.id, b.member.id, 1);
    const [seenByA] = await list(a.auth);
    expect(seenByA).toMatchObject({ signedUpCount: 5, full: true, mySignup: { guests: 2 } });
    const [seenByV] = await list(v);
    expect(seenByV?.mySignup).toBeNull();
  });

  it("closes sign-up after the deadline, or after the start without one", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const closed = await createGame(db, v, f.id, {
      signupDeadline: new Date(NOW.getTime() - 60_000).toISOString(),
    });
    expect(closed.signupOpen).toBe(false);
    const open = await createGame(db, v, f.id);
    expect(open.signupOpen).toBe(true);
  });

  it("rejects end before start and a deadline after the start", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const bad = [
      { endsAt: "2026-12-14T09:00:00+01:00" },
      { endsAt: "2026-12-14T10:00:00+01:00" },
      { signupDeadline: "2026-12-14T10:30:00+01:00" },
    ];
    for (const body of bad) {
      const res = await app().request(
        GAMES,
        json({ fieldId: f.id, startsAt: "2026-12-14T10:00:00+01:00", ...body }, v),
      );
      expect(res.status).toBe(400);
      expect(await res.json()).toMatchObject({ error: { code: "INVALID_TIMES" } });
    }
  });

  it("rejects invalid input and an inactive or unknown field", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    for (const body of [{ priceCents: 100_000 }, { maxPlayers: 0 }, { startsAt: "2026-12-14" }]) {
      const res = await app().request(
        GAMES,
        json({ fieldId: f.id, startsAt: "2026-12-14T10:00:00+01:00", ...body }, v),
      );
      expect(res.status).toBe(400);
    }
    await app().request(`/api/v1/calendar/fields/${f.id}`, patch({ active: false }, v));
    const inactive = await app().request(
      GAMES,
      json({ fieldId: f.id, startsAt: "2026-12-14T10:00:00+01:00" }, v),
    );
    expect(await inactive.json()).toMatchObject({ error: { code: "FIELD_INACTIVE" } });
    const unknown = await app().request(
      GAMES,
      json(
        { fieldId: "00000000-0000-4000-8000-000000000000", startsAt: "2026-12-14T10:00:00Z" },
        v,
      ),
    );
    expect(unknown.status).toBe(404);
  });

  it("edits a game, clears optional values and checks times against the stored ones", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const g = await createGame(db, v, f.id, { priceCents: 1500, notes: "Alt" });
    const res = await app().request(
      `${GAMES}/${g.id}`,
      patch({ priceCents: null, notes: "", maxPlayers: 30 }, v),
    );
    expect(await res.json()).toMatchObject({ priceCents: null, notes: null, maxPlayers: 30 });
    const bad = await app().request(
      `${GAMES}/${g.id}`,
      patch({ endsAt: "2026-12-14T08:00:00+01:00" }, v),
    );
    expect(await bad.json()).toMatchObject({ error: { code: "INVALID_TIMES" } });
  });

  it("keeps an inactive field on a game but refuses to move a game onto one", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const other = await createField(db, v, "Halle");
    const g = await createGame(db, v, f.id);
    await app().request(`/api/v1/calendar/fields/${f.id}`, patch({ active: false }, v));
    expect(
      (await app().request(`${GAMES}/${g.id}`, patch({ notes: "x", fieldId: f.id }, v))).status,
    ).toBe(200);
    await app().request(`/api/v1/calendar/fields/${other.id}`, patch({ active: false }, v));
    const moved = await app().request(`${GAMES}/${g.id}`, patch({ fieldId: other.id }, v));
    expect(await moved.json()).toMatchObject({ error: { code: "FIELD_INACTIVE" } });
  });

  it("cancels and reopens a game", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const g = await createGame(db, v, f.id);
    const cancelled = await app().request(`${GAMES}/${g.id}`, patch({ cancelled: true }, v));
    expect(await cancelled.json()).toMatchObject({ cancelled: true, signupOpen: false });
    const reopened = await app().request(`${GAMES}/${g.id}`, patch({ cancelled: false }, v));
    expect(await reopened.json()).toMatchObject({ cancelled: false, signupOpen: true });
  });

  it("deletes a game without sign-ups, but not one with sign-ups", async () => {
    const v = await vorstand();
    const f = await createField(db, v);
    const empty = await createGame(db, v, f.id);
    expect((await app().request(`${GAMES}/${empty.id}`, del(v))).status).toBe(204);
    const g = await createGame(db, v, f.id);
    const { member } = await createMember(db);
    await addSignup(db, g.id, member.id);
    const res = await app().request(`${GAMES}/${g.id}`, del(v));
    expect(res.status).toBe(409);
    expect(await res.json()).toMatchObject({ error: { code: "GAME_HAS_SIGNUPS" } });
  });

  it("answers 404 for an unknown game", async () => {
    const v = await vorstand();
    const id = "00000000-0000-4000-8000-000000000000";
    expect((await app().request(`${GAMES}/${id}`, { headers: v })).status).toBe(404);
    expect((await app().request(`${GAMES}/${id}`, patch({ notes: "x" }, v))).status).toBe(404);
    expect((await app().request(`${GAMES}/${id}`, del(v))).status).toBe(404);
  });
});
