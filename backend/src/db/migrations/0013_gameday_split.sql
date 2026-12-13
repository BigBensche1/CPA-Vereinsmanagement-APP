DROP INDEX "finance_bookings_game_category_unique";--> statement-breakpoint
CREATE INDEX "finance_bookings_game_idx" ON "finance_bookings" USING btree ("game_id");