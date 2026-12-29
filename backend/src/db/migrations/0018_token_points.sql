CREATE TYPE "public"."points_mode" AS ENUM('NONE', 'FLAT', 'PER_HOUR');--> statement-breakpoint
CREATE TABLE "token_settings" (
	"id" boolean PRIMARY KEY DEFAULT true NOT NULL,
	"recruit_points_milli" integer DEFAULT 5000 NOT NULL,
	CONSTRAINT "token_settings_single_row" CHECK ("token_settings"."id"),
	CONSTRAINT "token_settings_recruit_check" CHECK ("token_settings"."recruit_points_milli" between 0 and 1000000)
);
--> statement-breakpoint
ALTER TABLE "members" ADD COLUMN "recruited_by" uuid;--> statement-breakpoint
ALTER TABLE "time_activities" ADD COLUMN "points_mode" "points_mode" DEFAULT 'NONE' NOT NULL;--> statement-breakpoint
ALTER TABLE "time_activities" ADD COLUMN "points_milli" integer DEFAULT 0 NOT NULL;--> statement-breakpoint
ALTER TABLE "time_activities" ADD COLUMN "min_minutes" integer;--> statement-breakpoint
ALTER TABLE "members" ADD CONSTRAINT "members_recruited_by_members_id_fk" FOREIGN KEY ("recruited_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "members" ADD CONSTRAINT "members_recruited_by_check" CHECK ("members"."recruited_by" <> "members"."id");--> statement-breakpoint
ALTER TABLE "time_activities" ADD CONSTRAINT "time_activities_points_check" CHECK ("time_activities"."points_milli" between 0 and 1000000);--> statement-breakpoint
ALTER TABLE "time_activities" ADD CONSTRAINT "time_activities_min_minutes_check" CHECK ("time_activities"."min_minutes" between 15 and 1440);--> statement-breakpoint
INSERT INTO "token_settings" ("id") VALUES (true);--> statement-breakpoint
-- Fresh start (SPEC-token-points, decision 4, chosen by Benji): all hours and token bookings go.
DELETE FROM "time_entries";--> statement-breakpoint
DELETE FROM "token_bookings";
