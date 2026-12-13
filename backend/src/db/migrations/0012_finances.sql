CREATE TYPE "public"."finance_account" AS ENUM('VEREINSKONTO', 'BARKASSE');--> statement-breakpoint
CREATE TYPE "public"."finance_booking_kind" AS ENUM('INCOME', 'EXPENSE', 'TRANSFER', 'OPENING');--> statement-breakpoint
CREATE TYPE "public"."finance_category_type" AS ENUM('INCOME', 'EXPENSE');--> statement-breakpoint
CREATE TABLE "finance_bookings" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"kind" "finance_booking_kind" NOT NULL,
	"account" "finance_account" NOT NULL,
	"to_account" "finance_account",
	"amount_cents" integer NOT NULL,
	"booked_on" date NOT NULL,
	"category_id" uuid,
	"note" text,
	"game_id" uuid,
	"created_by" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"cancelled_by" uuid,
	"cancelled_at" timestamp with time zone,
	CONSTRAINT "finance_bookings_amount_check" CHECK ("finance_bookings"."amount_cents" between 1 and 99999999),
	CONSTRAINT "finance_bookings_transfer_check" CHECK (("finance_bookings"."kind" = 'TRANSFER') = ("finance_bookings"."to_account" is not null) and "finance_bookings"."to_account" is distinct from "finance_bookings"."account"),
	CONSTRAINT "finance_bookings_category_check" CHECK (("finance_bookings"."kind" in ('INCOME', 'EXPENSE')) = ("finance_bookings"."category_id" is not null)),
	CONSTRAINT "finance_bookings_note_check" CHECK (char_length("finance_bookings"."note") <= 500)
);
--> statement-breakpoint
CREATE TABLE "finance_categories" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"type" "finance_category_type" NOT NULL,
	"name" "citext" NOT NULL,
	"sort_order" integer NOT NULL,
	"active" boolean DEFAULT true NOT NULL,
	"system_key" text,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "finance_categories_system_key_unique" UNIQUE("system_key"),
	CONSTRAINT "finance_categories_type_name_unique" UNIQUE("type","name"),
	CONSTRAINT "finance_categories_name_check" CHECK (char_length("finance_categories"."name") between 1 and 40),
	CONSTRAINT "finance_categories_system_key_check" CHECK ("finance_categories"."system_key" in ('GAME_FEE', 'LENDING_FEE'))
);
--> statement-breakpoint
ALTER TABLE "finance_bookings" ADD CONSTRAINT "finance_bookings_category_id_finance_categories_id_fk" FOREIGN KEY ("category_id") REFERENCES "public"."finance_categories"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "finance_bookings" ADD CONSTRAINT "finance_bookings_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "finance_bookings" ADD CONSTRAINT "finance_bookings_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "finance_bookings" ADD CONSTRAINT "finance_bookings_cancelled_by_members_id_fk" FOREIGN KEY ("cancelled_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "finance_bookings_booked_on_idx" ON "finance_bookings" USING btree ("booked_on");--> statement-breakpoint
CREATE INDEX "finance_bookings_category_idx" ON "finance_bookings" USING btree ("category_id");--> statement-breakpoint
CREATE UNIQUE INDEX "finance_bookings_game_category_unique" ON "finance_bookings" USING btree ("game_id","category_id") WHERE "finance_bookings"."cancelled_at" is null and "finance_bookings"."game_id" is not null;--> statement-breakpoint
-- Starting categories (SPEC-finances); the Kassenwart maintains them in the app afterwards.
INSERT INTO "finance_categories" ("type", "name", "sort_order", "system_key") VALUES
	('INCOME', 'Mitgliedsbeitrag', 1, NULL),
	('INCOME', 'Spielgebühr', 2, 'GAME_FEE'),
	('INCOME', 'Leihgebühr', 3, 'LENDING_FEE'),
	('INCOME', 'Spende', 4, NULL),
	('INCOME', 'Sonstiges', 5, NULL),
	('EXPENSE', 'Spielfeldmiete', 1, NULL),
	('EXPENSE', 'Ausrüstung', 2, NULL),
	('EXPENSE', 'Reparatur', 3, NULL),
	('EXPENSE', 'Verpflegung', 4, NULL),
	('EXPENSE', 'Gebühren', 5, NULL),
	('EXPENSE', 'Sonstiges', 6, NULL);
