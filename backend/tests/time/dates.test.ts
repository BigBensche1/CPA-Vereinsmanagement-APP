import { describe, expect, it } from "vitest";
import {
  isCalendarDate,
  memberWindowStart,
  minusMonths,
  monthRange,
  todayInVienna,
  yearRange,
} from "../../src/time/dates.js";

describe("todayInVienna", () => {
  it("uses the Vienna day, not the UTC day", () => {
    expect(todayInVienna(new Date("2026-12-31T23:30:00Z"))).toBe("2027-01-01");
    expect(todayInVienna(new Date("2026-12-31T22:59:00Z"))).toBe("2026-12-31");
  });

  it("follows summer time (UTC+2)", () => {
    expect(todayInVienna(new Date("2026-06-30T22:30:00Z"))).toBe("2026-07-01");
    expect(todayInVienna(new Date("2026-06-30T21:30:00Z"))).toBe("2026-06-30");
  });
});

describe("memberWindowStart (2 months back)", () => {
  it.each([
    ["2026-12-09", "2026-10-09"],
    ["2026-12-31", "2026-10-31"],
    ["2026-04-30", "2026-02-28"],
    ["2028-04-30", "2028-02-29"],
    ["2027-01-15", "2026-11-15"],
    ["2027-02-28", "2026-12-28"],
  ])("%s → %s", (today, start) => {
    expect(memberWindowStart(today)).toBe(start);
  });
});

describe("minusMonths", () => {
  it("crosses several years", () => {
    expect(minusMonths("2026-03-31", 13)).toBe("2025-02-28");
  });
});

describe("isCalendarDate", () => {
  it.each(["2026-02-28", "2028-02-29", "2026-12-31"])("accepts %s", (day) => {
    expect(isCalendarDate(day)).toBe(true);
  });
  it.each(["2026-02-29", "2026-13-01", "2026-00-10", "2026-4-1", "09.12.2026", ""])(
    "rejects %s",
    (day) => {
      expect(isCalendarDate(day)).toBe(false);
    },
  );
});

describe("ranges", () => {
  it("covers a whole year", () => {
    expect(yearRange(2026)).toEqual({ from: "2026-01-01", to: "2026-12-31" });
  });
  it("covers a whole month, incl. leap February", () => {
    expect(monthRange("2028-02-10")).toEqual({ from: "2028-02-01", to: "2028-02-29" });
    expect(monthRange("2026-12-09")).toEqual({ from: "2026-12-01", to: "2026-12-31" });
  });
});
