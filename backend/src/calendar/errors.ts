import { ApiError } from "../errors.js";

/** Postgres unique violation, also when wrapped by drizzle. */
export function isUniqueViolation(err: unknown): boolean {
  const e = err as { code?: string; cause?: { code?: string } };
  return e?.code === "23505" || e?.cause?.code === "23505";
}

export const fieldNotFound = () => new ApiError(404, "NOT_FOUND", "Spielfeld nicht gefunden.");
export const gameNotFound = () => new ApiError(404, "NOT_FOUND", "Spiel nicht gefunden.");
export const fieldExists = (name: string) =>
  new ApiError(409, "FIELD_EXISTS", `Das Spielfeld „${name}“ gibt es bereits.`);
export const fieldInactive = () =>
  new ApiError(400, "FIELD_INACTIVE", "Dieses Spielfeld ist deaktiviert.");
export const fieldInUse = () =>
  new ApiError(
    409,
    "FIELD_IN_USE",
    "Auf diesem Spielfeld sind Spiele geplant. Bitte deaktivieren statt löschen.",
  );
export const invalidTimes = (message: string) => new ApiError(400, "INVALID_TIMES", message);
export const gameHasSignups = () =>
  new ApiError(
    409,
    "GAME_HAS_SIGNUPS",
    "Für dieses Spiel gibt es Anmeldungen. Bitte absagen statt löschen.",
  );
