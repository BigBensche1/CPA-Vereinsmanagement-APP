import { describe, expect, it } from "vitest";
import { databaseUrl } from "../src/env.js";

describe("databaseUrl", () => {
  it("prefers DATABASE_URL", () => {
    expect(databaseUrl({ DATABASE_URL: "a", CPA_DATA_PROD_DATABASE_URL: "b" })).toBe("a");
  });
  it("falls back to the Vercel Neon integration variable", () => {
    expect(databaseUrl({ CPA_DATA_PROD_DATABASE_URL: "b" })).toBe("b");
  });
  it("throws when neither is set", () => {
    expect(() => databaseUrl({})).toThrow(/DATABASE_URL or CPA_DATA_PROD_DATABASE_URL/);
  });
});
