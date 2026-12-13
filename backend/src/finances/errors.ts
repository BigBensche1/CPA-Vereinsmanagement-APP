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
