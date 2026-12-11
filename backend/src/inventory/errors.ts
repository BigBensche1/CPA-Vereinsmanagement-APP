import { ApiError } from "../errors.js";

export { isUniqueViolation } from "../calendar/errors.js";

export const categoryNotFound = () => new ApiError(404, "NOT_FOUND", "Kategorie nicht gefunden.");
export const categoryExists = (name: string) =>
  new ApiError(409, "CATEGORY_EXISTS", `Die Kategorie „${name}“ gibt es bereits.`);
export const categoryInUse = () =>
  new ApiError(
    409,
    "CATEGORY_IN_USE",
    "In dieser Kategorie gibt es Artikel. Bitte deaktivieren statt löschen.",
  );
export const categoryInactive = () =>
  new ApiError(400, "CATEGORY_INACTIVE", "Diese Kategorie ist deaktiviert.");
export const jouleNotAllowed = (message = "Joule gibt es nur bei Waffen-Kategorien.") =>
  new ApiError(400, "JOULE_NOT_ALLOWED", message);
export const itemNotFound = () => new ApiError(404, "NOT_FOUND", "Artikel nicht gefunden.");
export const itemNoExists = (itemNo: string) =>
  new ApiError(409, "ITEM_NO_EXISTS", `Die Artikelnummer „${itemNo}“ gibt es bereits.`);
export const itemInUse = () =>
  new ApiError(
    409,
    "ITEM_IN_USE",
    "Dieser Artikel wurde schon reserviert oder ausgegeben. Bitte archivieren statt löschen.",
  );
export const notEnoughStock = (message = "So viele Stück sind nicht vorhanden.") =>
  new ApiError(409, "NOT_ENOUGH_STOCK", message);
export const reservationNotFound = () =>
  new ApiError(404, "NOT_FOUND", "Reservierung nicht gefunden.");
export const notEnoughAvailable = (free: number) =>
  new ApiError(
    409,
    "NOT_ENOUGH_AVAILABLE",
    free === 0
      ? "Für dieses Spiel ist kein Stück mehr frei."
      : `Für dieses Spiel ${free === 1 ? "ist nur noch 1 Stück" : `sind nur noch ${free} Stück`} frei.`,
  );
export const reservationClosed = (
  message = "Für dieses Spiel kann nicht mehr reserviert werden.",
) => new ApiError(409, "RESERVATION_CLOSED", message);
export const itemNotReservable = () =>
  new ApiError(409, "ITEM_NOT_RESERVABLE", "Dieser Artikel kann nicht reserviert werden.");
export const notSignedUpForGame = () =>
  new ApiError(
    409,
    "NOT_SIGNED_UP",
    "Bitte melde dich zuerst für das Spiel an, dann kannst du reservieren.",
  );
const gameDate = (d: Date) =>
  d.toLocaleDateString("de-AT", {
    timeZone: "Europe/Vienna",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  });
export const itemReserved = (startsAt: Date, reserved: number) =>
  new ApiError(
    409,
    "ITEM_RESERVED",
    `Für das Spiel am ${gameDate(startsAt)} ${reserved === 1 ? "ist 1 Stück" : `sind ${reserved} Stück`} reserviert. Bitte zuerst die Reservierungen ändern.`,
  );
