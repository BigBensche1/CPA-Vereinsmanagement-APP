CREATE TABLE "game_day_access" (
	"game_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"granted_at" timestamp with time zone,
	"failed_tries" integer DEFAULT 0 NOT NULL,
	"locked_until" timestamp with time zone,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "game_day_access_game_id_member_id_pk" PRIMARY KEY("game_id","member_id")
);
--> statement-breakpoint
CREATE TABLE "game_day_payments" (
	"game_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"amount_cents" integer NOT NULL,
	"marked_by" uuid,
	"marked_at" timestamp with time zone DEFAULT now() NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "game_day_payments_game_id_member_id_pk" PRIMARY KEY("game_id","member_id"),
	CONSTRAINT "game_day_payments_amount_check" CHECK ("game_day_payments"."amount_cents" >= 0)
);
--> statement-breakpoint
CREATE TABLE "game_days" (
	"game_id" uuid PRIMARY KEY NOT NULL,
	"pin_hash" text,
	"pin_set_by" uuid,
	"pin_set_at" timestamp with time zone,
	"closed_at" timestamp with time zone,
	"closed_by" uuid,
	"reopened_at" timestamp with time zone,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "inventory_lendings" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"game_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"item_id" uuid NOT NULL,
	"reservation_id" uuid,
	"quantity" integer NOT NULL,
	"handed_out_by" uuid,
	"handed_out_at" timestamp with time zone DEFAULT now() NOT NULL,
	"returned_qty" integer,
	"repair_qty" integer,
	"lost_qty" integer,
	"returned_by" uuid,
	"returned_at" timestamp with time zone,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "inventory_lendings_quantity_check" CHECK ("inventory_lendings"."quantity" between 1 and 9999),
	CONSTRAINT "inventory_lendings_return_check" CHECK ("inventory_lendings"."returned_at" is null or ("inventory_lendings"."returned_qty" >= 0 and "inventory_lendings"."repair_qty" >= 0 and "inventory_lendings"."lost_qty" >= 0 and "inventory_lendings"."returned_qty" + "inventory_lendings"."repair_qty" + "inventory_lendings"."lost_qty" = "inventory_lendings"."quantity"))
);
--> statement-breakpoint
ALTER TABLE "inventory_items" DROP CONSTRAINT "inventory_items_qty_check";--> statement-breakpoint
ALTER TABLE "game_day_access" ADD CONSTRAINT "game_day_access_game_id_game_days_game_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."game_days"("game_id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_access" ADD CONSTRAINT "game_day_access_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_payments" ADD CONSTRAINT "game_day_payments_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_payments" ADD CONSTRAINT "game_day_payments_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_payments" ADD CONSTRAINT "game_day_payments_marked_by_members_id_fk" FOREIGN KEY ("marked_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_days" ADD CONSTRAINT "game_days_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_days" ADD CONSTRAINT "game_days_pin_set_by_members_id_fk" FOREIGN KEY ("pin_set_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_days" ADD CONSTRAINT "game_days_closed_by_members_id_fk" FOREIGN KEY ("closed_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "inventory_lendings" ADD CONSTRAINT "inventory_lendings_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "inventory_lendings" ADD CONSTRAINT "inventory_lendings_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "inventory_lendings" ADD CONSTRAINT "inventory_lendings_item_id_inventory_items_id_fk" FOREIGN KEY ("item_id") REFERENCES "public"."inventory_items"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "inventory_lendings" ADD CONSTRAINT "inventory_lendings_reservation_id_inventory_reservations_id_fk" FOREIGN KEY ("reservation_id") REFERENCES "public"."inventory_reservations"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "inventory_lendings" ADD CONSTRAINT "inventory_lendings_handed_out_by_members_id_fk" FOREIGN KEY ("handed_out_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "inventory_lendings" ADD CONSTRAINT "inventory_lendings_returned_by_members_id_fk" FOREIGN KEY ("returned_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "inventory_lendings_game_idx" ON "inventory_lendings" USING btree ("game_id");--> statement-breakpoint
CREATE INDEX "inventory_lendings_item_idx" ON "inventory_lendings" USING btree ("item_id");--> statement-breakpoint
ALTER TABLE "inventory_items" ADD CONSTRAINT "inventory_items_qty_check" CHECK ("inventory_items"."qty_in_stock" >= 0 and "inventory_items"."qty_internal" >= 0 and "inventory_items"."qty_reserved" >= 0 and "inventory_items"."qty_deducted" >= 0 and ("inventory_items"."qty_in_stock" + "inventory_items"."qty_internal" + "inventory_items"."qty_reserved" + "inventory_items"."qty_deducted" >= 1 or "inventory_items"."archived_at" is not null));