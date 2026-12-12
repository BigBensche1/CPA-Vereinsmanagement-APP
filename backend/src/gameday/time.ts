import { CLUB_TIME_ZONE, todayInVienna } from "../time/dates.js";

const offsetFormat = new Intl.DateTimeFormat("en-US", {
  timeZone: CLUB_TIME_ZONE,
  timeZoneName: "longOffset",
});

/** Vienna's UTC offset in minutes at the given instant (+60 in winter, +120 in summer). */
function viennaOffsetMinutes(at: Date): number {
  const name = offsetFormat.formatToParts(at).find((p) => p.type === "timeZoneName")?.value ?? "";
  const m = /GMT([+-])(\d{2}):(\d{2})/.exec(name);
  if (!m) return 0;
  const minutes = Number(m[2]) * 60 + Number(m[3]);
  return m[1] === "-" ? -minutes : minutes;
}

/** 00:00 in Vienna on the calendar day `days` after the Vienna date of `at`, as an instant. */
export function viennaMidnightAfter(at: Date, days: number): Date {
  const [y, m, d] = todayInVienna(at).split("-").map(Number);
  const utcMidnight = Date.UTC(y ?? 0, (m ?? 1) - 1, (d ?? 1) + days);
  // Midnight never falls in a DST switch in Vienna (switches happen at 02:00/03:00).
  return new Date(utcMidnight - viennaOffsetMinutes(new Date(utcMidnight)) * 60_000);
}
