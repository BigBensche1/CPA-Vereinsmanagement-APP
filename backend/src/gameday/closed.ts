import type { gameDays, games } from "../db/schema.js";
import { viennaMidnightAfter } from "./time.js";

type GameDayState = Pick<typeof gameDays.$inferSelect, "closedAt" | "reopenedAt">;

/**
 * When the game day closes by itself (SPEC-game-day decision 3): at the end of the day after the
 * game, or after the day of the last reopen if that is later.
 */
export function autoCloseAt(
  game: Pick<typeof games.$inferSelect, "startsAt">,
  gameDay?: GameDayState | null,
): Date {
  const reopened = gameDay?.reopenedAt;
  const base = reopened && reopened > game.startsAt ? reopened : game.startsAt;
  return viennaMidnightAfter(base, 2);
}

/** Closed with the button, or automatically (SPEC-game-day); a reopen clears the manual close. */
export function isClosed(
  game: Pick<typeof games.$inferSelect, "startsAt">,
  gameDay: GameDayState | null,
  now: Date,
) {
  return gameDay?.closedAt != null || now >= autoCloseAt(game, gameDay);
}
