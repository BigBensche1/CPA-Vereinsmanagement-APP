import { ApiError } from "../errors.js";

export { isUniqueViolation } from "../calendar/errors.js";

export const categoryNotFound = () => new ApiError(404, "NOT_FOUND", "Kategorie nicht gefunden.");
export const categoryExists = (name: string) =>
  new ApiError(409, "CATEGORY_EXISTS", `Die Kategorie „${name}“ gibt es bereits.`);
export const categoryInUse = () =>
  new ApiError(
    409,
    "CATEGORY_IN_USE",
    "In dieser Kategorie gibt es Buchungen. Bitte deaktivieren statt löschen.",
  );
export const systemCategory = () =>
  new ApiError(
    409,
    "SYSTEM_CATEGORY",
    "Diese Kategorie wird für die Spieltag-Einnahmen gebraucht. Umbenennen geht, löschen oder deaktivieren nicht.",
  );
export const categoryInactive = () =>
  new ApiError(400, "CATEGORY_INACTIVE", "Diese Kategorie ist deaktiviert.");
export const categoryWrongType = () =>
  new ApiError(400, "CATEGORY_WRONG_TYPE", "Die Kategorie passt nicht zur Buchungsart.");
export const futureDate = () =>
  new ApiError(400, "FUTURE_DATE", "Das Datum darf nicht in der Zukunft liegen.");
export const bookingNotFound = () => new ApiError(404, "NOT_FOUND", "Buchung nicht gefunden.");
export const alreadyCancelled = () =>
  new ApiError(409, "ALREADY_CANCELLED", "Diese Buchung ist schon storniert.");
export const gameDayNotClosedYet = () =>
  new ApiError(
    409,
    "GAMEDAY_NOT_CLOSED",
    "Der Spieltag ist noch offen. Einnahmen können erst nach dem Abschließen gebucht werden.",
  );
export const gameDayBooked = () =>
  new ApiError(409, "GAMEDAY_BOOKED", "Die Einnahmen dieses Spieltags sind schon gebucht.");
export const splitMismatch = () =>
  new ApiError(
    400,
    "SPLIT_MISMATCH",
    "Barkasse und Vereinskonto müssen zusammen genau den offenen Betrag ergeben.",
  );
