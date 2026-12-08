import { describe, expect, it } from "vitest";
import { CODE_ALPHABET, CODE_LENGTH, generateCode, hashCode } from "../src/auth/codes.js";

describe("access codes", () => {
  it("are 8 characters from the unambiguous alphabet", () => {
    for (let i = 0; i < 500; i++) {
      const code = generateCode();
      expect(code).toHaveLength(CODE_LENGTH);
      for (const ch of code) expect(CODE_ALPHABET).toContain(ch);
    }
  });

  it("never use look-alike characters", () => {
    for (const ch of "0O1IL") expect(CODE_ALPHABET).not.toContain(ch);
  });

  it("hash the same regardless of case, spaces and dashes", () => {
    expect(hashCode("abcd-efgh")).toBe(hashCode("ABCD EFGH"));
    expect(hashCode("ABCDEFGH")).not.toBe(hashCode("ABCDEFGJ"));
  });
});
