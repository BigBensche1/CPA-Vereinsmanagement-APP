import { ApiError } from "../errors.js";

export const pinNotSet = () =>
  new ApiError(
    409,
    "PIN_NOT_SET",
    "Für diesen Spieltag hat der Vorstand noch keine PIN festgelegt.",
  );
export const pinWrong = (left: number) =>
  new ApiError(
    403,
    "PIN_WRONG",
    left === 1 ? "Falsche PIN. Noch 1 Versuch." : `Falsche PIN. Noch ${left} Versuche.`,
  );
export const pinLocked = () =>
  new ApiError(
    429,
    "PIN_LOCKED",
    "Zu viele falsche Versuche. Bitte in 15 Minuten wieder versuchen.",
  );
export const notGameDay = () =>
  new ApiError(409, "NOT_GAME_DAY", "Der Spieltag hat noch nicht begonnen.");
export const gameDayClosed = () =>
  new ApiError(409, "GAME_DAY_CLOSED", "Dieser Spieltag ist abgeschlossen.");
export const gameDayNotClosed = () =>
  new ApiError(409, "GAME_DAY_NOT_CLOSED", "Dieser Spieltag ist nicht abgeschlossen.");
export const noGameDayAccess = () =>
  new ApiError(403, "FORBIDDEN", "Bitte zuerst die Tages-PIN eingeben.");
