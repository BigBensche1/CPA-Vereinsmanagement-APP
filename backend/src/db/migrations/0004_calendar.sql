CREATE TABLE "fields" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"name" "citext" NOT NULL,
	"address" text NOT NULL,
	"notes" text,
	"active" boolean DEFAULT true NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "fields_name_unique" UNIQUE("name")
);
--> statement-breakpoint
CREATE TABLE "game_signups" (
	"game_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"guests" integer DEFAULT 0 NOT NULL,
	"created_by" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "game_signups_game_id_member_id_pk" PRIMARY KEY("game_id","member_id"),
	CONSTRAINT "game_signups_guests_check" CHECK ("game_signups"."guests" between 0 and 10)
);
--> statement-breakpoint
CREATE TABLE "games" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"field_id" uuid NOT NULL,
	"starts_at" timestamp with time zone NOT NULL,
	"ends_at" timestamp with time zone,
	"price_cents" integer,
	"max_players" integer,
	"signup_deadline" timestamp with time zone,
	"notes" text,
	"cancelled_at" timestamp with time zone,
	"created_by" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "games_price_check" CHECK ("games"."price_cents" between 0 and 99999),
	CONSTRAINT "games_max_players_check" CHECK ("games"."max_players" between 1 and 500),
	CONSTRAINT "games_notes_length_check" CHECK (char_length("games"."notes") <= 1000),
	CONSTRAINT "games_ends_after_start_check" CHECK ("games"."ends_at" > "games"."starts_at"),
	CONSTRAINT "games_deadline_check" CHECK ("games"."signup_deadline" <= "games"."starts_at")
);
--> statement-breakpoint
ALTER TABLE "game_signups" ADD CONSTRAINT "game_signups_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_signups" ADD CONSTRAINT "game_signups_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_signups" ADD CONSTRAINT "game_signups_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "games" ADD CONSTRAINT "games_field_id_fields_id_fk" FOREIGN KEY ("field_id") REFERENCES "public"."fields"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "games" ADD CONSTRAINT "games_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "games_starts_at_idx" ON "games" USING btree ("starts_at");