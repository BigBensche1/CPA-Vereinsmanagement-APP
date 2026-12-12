import { sql } from "drizzle-orm";

/**
 * SQL for what a reservation row still holds back: its quantity minus what its member already got
 * of the item on that game day (SPEC-game-day). Handed-out units have already left In Stock, so
 * counting the full reservation would block them twice.
 *
 * @param alias the table name or alias of the `inventory_reservations` row in the query
 */
export function outstandingSql(alias = "inventory_reservations") {
  const r = sql.raw(`"${alias}"`);
  return sql`greatest(${r}."quantity" - coalesce((select sum(l."quantity") from "inventory_lendings" l where l."game_id" = ${r}."game_id" and l."item_id" = ${r}."item_id" and l."member_id" = ${r}."member_id"), 0), 0)`;
}
