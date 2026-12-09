/**
 * Calendar-day helpers for time tracking. Days are plain "YYYY-MM-DD" strings in the club's time
 * zone (Europe/Vienna), never timestamps, so an entry can't slip into another day or month.
 */
export const CLUB_TIME_ZONE = "Europe/Vienna";

/** Number of calendar months back a member may create or edit entries. */
export const MEMBER_WINDOW_MONTHS = 2;

const viennaDate = new Intl.DateTimeFormat("en-CA", {
  timeZone: CLUB_TIME_ZONE,
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

/** Today's date in Vienna for the given instant. */
export function todayInVienna(now: Date): string {
  return viennaDate.format(now); // en-CA formats as YYYY-MM-DD
}

function parts(day: string): [number, number, number] {
  const [y, m, d] = day.split("-").map(Number);
  return [y ?? 0, m ?? 0, d ?? 0];
}

const pad = (n: number, width = 2) => String(n).padStart(width, "0");

function daysInMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

/** Same day `months` months earlier, clamped to the end of a shorter month (31.12. → 31.10., 30.04. → 28./29.02.). */
export function minusMonths(day: string, months: number): string {
  const [y, m, d] = parts(day);
  const index = y * 12 + (m - 1) - months;
  const year = Math.floor(index / 12);
  const month = (index % 12) + 1;
  return `${pad(year, 4)}-${pad(month)}-${pad(Math.min(d, daysInMonth(year, month)))}`;
}

/** First day a member may still create or edit an entry for. */
export function memberWindowStart(today: string): string {
  return minusMonths(today, MEMBER_WINDOW_MONTHS);
}

/** True if `day` is a valid calendar date in YYYY-MM-DD form. */
export function isCalendarDate(day: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return false;
  const [y, m, d] = parts(day);
  return m >= 1 && m <= 12 && d >= 1 && d <= daysInMonth(y, m);
}

export function yearRange(year: number): { from: string; to: string } {
  return { from: `${pad(year, 4)}-01-01`, to: `${pad(year, 4)}-12-31` };
}

export function monthRange(day: string): { from: string; to: string } {
  const [y, m] = parts(day);
  return {
    from: `${pad(y, 4)}-${pad(m)}-01`,
    to: `${pad(y, 4)}-${pad(m)}-${pad(daysInMonth(y, m))}`,
  };
}
