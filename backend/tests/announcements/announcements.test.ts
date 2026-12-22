import { describe, expect, it } from "vitest";
import type { Role } from "../../src/permissions.js";
import { createMember, json, testApp } from "../helpers/app.js";
import { useTestDb } from "../helpers/db.js";

/** SPEC-announcements: Informationen per role, "anzeigen bis", new count. */
const db = useTestDb();
let now = new Date("2026-12-22T10:00:00Z"); // Tuesday, 11:00 in Vienna
const app = () => testApp(db, () => now);
type Auth = Record<string, string>;
const URL = "/api/v1/announcements";
type Post = {
  id: string;
  title: string;
  audience: Role[];
  pinned: boolean;
  isNew: boolean;
  expired: boolean;
  authorName: string | null;
  editedAt: string | null;
};

const base = { title: "Training", body: "Siehe https://cpa.example", visibleUntil: "2026-12-31" };
const post = async (auth: Auth, body: Record<string, unknown>) => {
  const res = await app().request(URL, json({ ...base, ...body }, auth));
  return { status: res.status, post: res.status === 201 ? ((await res.json()) as Post) : null };
};
const list = async (auth: Auth, page = 0) => {
  const res = await app().request(`${URL}?page=${page}`, { headers: auth });
  expect(res.status).toBe(200);
  return (await res.json()) as { items: Post[]; nextPage: number | null };
};
const titles = async (auth: Auth) => (await list(auth)).items.map((p) => p.title);
const count = async (auth: Auth) => {
  const res = await app().request(`${URL}/unread-count`, { headers: auth });
  return ((await res.json()) as { count: number }).count;
};
const seen = (auth: Auth) => app().request(`${URL}/seen`, { method: "POST", headers: auth });
const patch = (auth: Auth, id: string, body: Record<string, unknown>) =>
  app().request(`${URL}/${id}`, { ...json(body, auth), method: "PATCH" });

describe("announcements", () => {
  it("each role sees only posts naming one of its roles; detail 404s otherwise", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const m = await createMember(db, []);
    const k = await createMember(db, ["KASSENWART"]);
    const g = await createMember(db, ["GAST"]);
    const at = (minute: number) => (now = new Date(Date.UTC(2026, 11, 22, 9, minute)));
    at(1);
    await post(v.auth, { title: "Mitglieder", audience: ["MITGLIED"] });
    at(2);
    const forKassa = (await post(v.auth, { title: "Kassa", audience: ["KASSENWART"] })).post!;
    at(3);
    await post(v.auth, { title: "Gäste", audience: ["GAST"] });
    at(4);
    await post(v.auth, { title: "Alle", audience: ["MITGLIED", "GAST", "GAST"] });
    now = new Date("2026-12-22T10:00:00Z");

    expect(await titles(m.auth)).toEqual(["Alle", "Mitglieder"]);
    expect(await titles(k.auth)).toEqual(["Alle", "Kassa", "Mitglieder"]);
    expect(await titles(g.auth)).toEqual(["Alle", "Gäste"]);
    expect(await titles(v.auth)).toEqual(["Alle", "Gäste", "Kassa", "Mitglieder"]);
    expect((await list(v.auth)).items[0]!.audience).toEqual(["MITGLIED", "GAST"]);

    expect((await app().request(`${URL}/${forKassa.id}`, { headers: m.auth })).status).toBe(404);
    expect((await app().request(`${URL}/${forKassa.id}`, { headers: k.auth })).status).toBe(200);
    expect(await count(m.auth)).toBe(2);
    expect(await count(g.auth)).toBe(2);
  });

  it("pinned first, then newest; paging; expired posts only for the Vorstand, last", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const m = await createMember(db, []);
    for (let i = 1; i <= 21; i++) {
      now = new Date(Date.UTC(2026, 11, 1, 10, i));
      await post(v.auth, {
        title: `Post ${i}`,
        audience: ["MITGLIED"],
        visibleUntil: "2026-12-31",
      });
    }
    now = new Date("2026-12-01T09:00:00Z");
    await post(v.auth, { title: "Wichtig", audience: ["MITGLIED"], pinned: true });
    await post(v.auth, { title: "Kurz", audience: ["MITGLIED"], visibleUntil: "2026-12-05" });
    now = new Date("2026-12-22T10:00:00Z");

    const first = await list(m.auth);
    expect(first.items.map((p) => p.title).slice(0, 3)).toEqual(["Wichtig", "Post 21", "Post 20"]);
    expect(first.items).toHaveLength(20);
    expect(first.nextPage).toBe(1);
    const second = await list(m.auth, 1);
    expect(second.items.map((p) => p.title)).toEqual(["Post 2", "Post 1"]);
    expect(second.nextPage).toBeNull();

    const vorstand = await list(v.auth, 1);
    const last = vorstand.items.at(-1)!;
    expect(last).toMatchObject({ title: "Kurz", expired: true });

    // Still visible on its last day (Vienna), gone the day after.
    now = new Date("2026-12-31T22:30:00Z"); // 31.12. 23:30 Vienna
    expect((await list(m.auth)).items).toHaveLength(20);
    now = new Date("2026-12-31T23:30:00Z"); // 01.01. 00:30 Vienna
    expect((await list(m.auth)).items).toHaveLength(0);
    now = new Date("2026-12-22T10:00:00Z");
  });

  it("new count: since last opened, never my own, not expired", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const v2 = await createMember(db, ["VORSTAND"]);
    const m = await createMember(db, []);
    await post(v.auth, { title: "Eins", audience: ["MITGLIED"] });
    await post(v.auth, { title: "Zwei", audience: ["MITGLIED"] });
    expect(await count(m.auth)).toBe(2);
    expect(await count(v.auth)).toBe(0);
    expect(await count(v2.auth)).toBe(2);
    expect((await list(m.auth)).items.every((p) => p.isNew)).toBe(true);

    expect((await seen(m.auth)).status).toBe(204);
    expect(await count(m.auth)).toBe(0);
    expect((await list(m.auth)).items.some((p) => p.isNew)).toBe(false);

    now = new Date("2026-12-22T11:00:00Z");
    await post(v.auth, { title: "Drei", audience: ["MITGLIED"] });
    expect(await count(m.auth)).toBe(1);
    expect((await list(m.auth)).items.filter((p) => p.isNew).map((p) => p.title)).toEqual(["Drei"]);
    now = new Date("2026-12-22T10:00:00Z");
  });

  it("Vorstand writes, edits (any post), extends and deletes; validation", async () => {
    const v = await createMember(db, ["VORSTAND"]);
    const v2 = await createMember(db, ["VORSTAND"]);
    const m = await createMember(db, []);
    const created = await post(v.auth, { audience: ["MITGLIED"] });
    expect(created.status).toBe(201);
    expect(created.post).toMatchObject({ authorName: v.member.displayName, editedAt: null });
    const id = created.post!.id;

    const pinned = await patch(v2.auth, id, { pinned: true });
    expect(pinned.status).toBe(200);
    expect(((await pinned.json()) as Post).editedAt).toBeNull();
    const edited = await patch(v2.auth, id, { body: "Neuer Text" });
    expect(((await edited.json()) as Post).editedAt).not.toBeNull();

    expect((await post(v.auth, { audience: [] })).status).toBe(400);
    expect((await post(v.auth, { audience: ["ADMIN"] })).status).toBe(400);
    expect((await post(v.auth, { audience: ["MITGLIED"], title: " " })).status).toBe(400);
    expect((await post(v.auth, { audience: ["MITGLIED"], visibleUntil: undefined })).status).toBe(
      400,
    );
    expect(
      (await post(v.auth, { audience: ["MITGLIED"], visibleUntil: "2026-12-21" })).status,
    ).toBe(400);
    expect(
      (await post(v.auth, { audience: ["MITGLIED"], visibleUntil: "2026-02-30" })).status,
    ).toBe(400);
    expect(
      (await post(v.auth, { audience: ["MITGLIED"], visibleUntil: "2026-12-22" })).status,
    ).toBe(201);
    expect((await patch(v.auth, id, { visibleUntil: "2026-12-01" })).status).toBe(400);
    expect((await patch(v.auth, id, { visibleUntil: "2027-01-31" })).status).toBe(200);

    expect((await post(m.auth, { audience: ["MITGLIED"] })).status).toBe(403);
    const del = await app().request(`${URL}/${id}`, { method: "DELETE", headers: v2.auth });
    expect(del.status).toBe(204);
    expect((await app().request(`${URL}/${id}`, { headers: v.auth })).status).toBe(404);
  });
});
