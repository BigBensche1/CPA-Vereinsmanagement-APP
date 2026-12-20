CREATE TYPE "public"."club_event_color" AS ENUM('RED', 'ORANGE', 'YELLOW', 'GREEN', 'TEAL', 'BLUE', 'PURPLE', 'GREY');--> statement-breakpoint
CREATE TYPE "public"."club_event_kind" AS ENUM('VERSAMMLUNG', 'SITZUNG', 'FEIER', 'TRAINING', 'SONSTIGES');--> statement-breakpoint
CREATE TABLE "club_events" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"title" text NOT NULL,
	"kind" "club_event_kind" NOT NULL,
	"color" "club_event_color" NOT NULL,
	"starts_at" timestamp with time zone NOT NULL,
	"ends_at" timestamp with time zone,
	"all_day" boolean DEFAULT false NOT NULL,
	"place" text,
	"description" text,
	"vorstand_only" boolean DEFAULT false NOT NULL,
	"created_by" uuid,
	"updated_by" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "club_events_title_check" CHECK (char_length("club_events"."title") between 1 and 100),
	CONSTRAINT "club_events_place_check" CHECK (char_length("club_events"."place") <= 200),
	CONSTRAINT "club_events_description_check" CHECK (char_length("club_events"."description") <= 2000),
	CONSTRAINT "club_events_ends_after_start_check" CHECK ("club_events"."ends_at" >= "club_events"."starts_at")
);
--> statement-breakpoint
ALTER TABLE "club_events" ADD CONSTRAINT "club_events_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "club_events" ADD CONSTRAINT "club_events_updated_by_members_id_fk" FOREIGN KEY ("updated_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "club_events_starts_at_idx" ON "club_events" USING btree ("starts_at");