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
export const lendingNotFound = () => new ApiError(404, "NOT_FOUND", "Ausgabe nicht gefunden.");
export const borrowerNotSignedUp = () =>
  new ApiError(409, "NOT_SIGNED_UP", "Diese Person ist für das Spiel nicht angemeldet.");
export const notEnoughInStock = (inStock: number) =>
  new ApiError(
    409,
    "NOT_ENOUGH_IN_STOCK",
    inStock === 0
      ? "Davon ist nichts mehr auf Lager."
      : `Auf Lager sind nur noch ${inStock} Stück.`,
  );
export const notEnoughFree = (free: number) =>
  new ApiError(
    409,
    "NOT_ENOUGH_AVAILABLE",
    free === 0
      ? "Ohne Reservierung ist davon nichts mehr frei."
      : `Ohne Reservierung sind nur noch ${free} Stück frei.`,
  );
export const returnSumMismatch = (quantity: number) =>
  new ApiError(
    400,
    "RETURN_SUM_MISMATCH",
    `Zurück, Reparatur und Verloren müssen zusammen ${quantity} ergeben.`,
  );
export const alreadyReturned = () =>
  new ApiError(409, "ALREADY_RETURNED", "Diese Ausgabe wurde schon zurückgenommen.");
export const handoutsOpen = (count: number) =>
  new ApiError(
    409,
    "HANDOUTS_OPEN",
    count === 1
      ? "Eine Ausgabe ist noch nicht zurück."
      : `${count} Ausgaben sind noch nicht zurück.`,
  );
export const nothingToPay = () =>
  new ApiError(409, "NOTHING_TO_PAY", "Für diese Person ist nichts reserviert oder ausgegeben.");
