import type { Context } from "hono";
import type { ContentfulStatusCode } from "hono/utils/http-status";

/** Error with a stable machine-readable code; rendered as { error: { code, message } }. */
export class ApiError extends Error {
  constructor(
    readonly status: ContentfulStatusCode,
    readonly code: string,
    message: string,
  ) {
    super(message);
  }
}

export function errorBody(code: string, message: string) {
  return { error: { code, message } };
}

export function handleError(err: Error, c: Context) {
  if (err instanceof ApiError) return c.json(errorBody(err.code, err.message), err.status);
  console.error(err);
  return c.json(errorBody("INTERNAL", "Interner Fehler."), 500);
}
