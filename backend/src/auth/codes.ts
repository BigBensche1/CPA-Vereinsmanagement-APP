import { createHash, randomInt } from "node:crypto";

/** No 0/O, 1/I/L: codes are typed by hand from a chat message. */
export const CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
export const CODE_LENGTH = 8;
export const CODE_VALIDITY_MS = 7 * 24 * 60 * 60 * 1000;

export function generateCode(): string {
  let code = "";
  for (let i = 0; i < CODE_LENGTH; i++) code += CODE_ALPHABET[randomInt(CODE_ALPHABET.length)];
  return code;
}

/** Normalises user input (case, spaces, dashes) so "abcd-efgh" matches "ABCDEFGH". */
export function normaliseCode(input: string): string {
  return input.toUpperCase().replace(/[\s-]/g, "");
}

export function hashCode(code: string): string {
  return createHash("sha256").update(normaliseCode(code)).digest("hex");
}
