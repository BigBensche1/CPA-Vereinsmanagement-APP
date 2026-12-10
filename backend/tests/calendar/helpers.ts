import { expect } from "vitest";
import type { Db } from "../../src/db/client.js";
import { gameSignups } from "../../src/db/schema.js";
import { json, testApp } from "../helpers/app.js";

export const FIELDS = "/api/v1/calendar/fields";
export const GAMES = "/api/v1/calendar/games";
/** Fixed "now" for the calendar tests: Wed 10.12.2026 12:00 Vienna. */
export const NOW = new Date("2026-12-10T11:00:00Z");

export type Field = {
  id: string;
  name: string;
  address: string;
  notes: string | null;
  active: boolean;
  inUse?: boolean;
};
export type Game = {
  id: string;
  startsAt: string;
  endsAt: string | null;
  priceCents: number | null;
  maxPlayers: number | null;
  signupDeadline: string | null;
  notes: string | null;
  cancelled: boolean;
  full: boolean;
  signupOpen: boolean;
  signedUpCount: number;
  mySignup: { guests: number } | null;
  field: { id: string; name: string; address: string };
};

export const calendarApp = (db: Db) => testApp(db, () => NOW);

export const patch = (body: unknown, headers: Record<string, string>) => ({
  ...json(body, headers),
  method: "PATCH",
});
export const del = (headers: Record<string, string>) => ({ method: "DELETE", headers });

export async function createField(db: Db, auth: Record<string, string>, name = "Waldgelände") {
  const res = await calendarApp(db).request(
    FIELDS,
    json({ name, address: "Waldweg 1, 1234 Wald" }, auth),
  );
  expect(res.status).toBe(201);
  return (await res.json()) as Field;
}

export async function createGame(
  db: Db,
  auth: Record<string, string>,
  fieldId: string,
  body: Record<string, unknown> = {},
) {
  const res = await calendarApp(db).request(
    GAMES,
    json({ fieldId, startsAt: "2026-12-14T10:00:00+01:00", ...body }, auth),
  );
  expect(res.status).toBe(201);
  return (await res.json()) as Game;
}

/** Direct insert until the sign-up API exists (T2). */
export async function addSignup(db: Db, gameId: string, memberId: string, guests = 0) {
  await db.insert(gameSignups).values({ gameId, memberId, guests });
}
