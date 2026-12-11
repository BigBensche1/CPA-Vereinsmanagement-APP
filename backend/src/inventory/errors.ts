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
