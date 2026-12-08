import { zValidator } from "@hono/zod-validator";
import type { ValidationTargets } from "hono";
import type { ZodType } from "zod";
import { errorBody } from "./errors.js";

/** zValidator that answers invalid input with the API's error shape (400 VALIDATION). */
export function validate<T extends ZodType, Target extends keyof ValidationTargets>(
  target: Target,
  schema: T,
) {
  return zValidator(target, schema, (result, c) => {
    if (!result.success) {
      const message = result.error.issues
        .map((i) => `${i.path.join(".") || target}: ${i.message}`)
        .join("; ");
      return c.json(errorBody("VALIDATION", message), 400);
    }
  });
}

export const PASSWORD_MIN_LENGTH = 10;
