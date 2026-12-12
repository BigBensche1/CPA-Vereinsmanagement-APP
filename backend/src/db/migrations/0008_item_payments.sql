CREATE TABLE "game_day_item_payments" (
	"game_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"item_id" uuid NOT NULL,
	"quantity" integer NOT NULL,
	"amount_cents" integer NOT NULL,
	"marked_by" uuid,
	"marked_at" timestamp with time zone DEFAULT now() NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "game_day_item_payments_game_id_member_id_item_id_pk" PRIMARY KEY("game_id","member_id","item_id"),
	CONSTRAINT "game_day_item_payments_quantity_check" CHECK ("game_day_item_payments"."quantity" >= 1),
	CONSTRAINT "game_day_item_payments_amount_check" CHECK ("game_day_item_payments"."amount_cents" >= 0)
);
--> statement-breakpoint
ALTER TABLE "game_day_item_payments" ADD CONSTRAINT "game_day_item_payments_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_item_payments" ADD CONSTRAINT "game_day_item_payments_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_item_payments" ADD CONSTRAINT "game_day_item_payments_item_id_inventory_items_id_fk" FOREIGN KEY ("item_id") REFERENCES "public"."inventory_items"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_item_payments" ADD CONSTRAINT "game_day_item_payments_marked_by_members_id_fk" FOREIGN KEY ("marked_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
-- Carry over old per-borrower ticks: every item line of that borrower counts as paid with what was owed
-- (the reservation, or more if more was handed out).
INSERT INTO "game_day_item_payments" ("game_id", "member_id", "item_id", "quantity", "amount_cents", "marked_by", "marked_at")
SELECT p."game_id", p."member_id", l."item_id", l."owed", l."owed" * i."lending_price_cents", p."marked_by", p."marked_at"
FROM "game_day_payments" p
JOIN (
	SELECT "game_id", "member_id", "item_id", greatest(sum("reserved"), sum("lent"))::int AS "owed"
	FROM (
		SELECT "game_id", "member_id", "item_id", "quantity" AS "reserved", 0 AS "lent" FROM "inventory_reservations"
		UNION ALL
		SELECT "game_id", "member_id", "item_id", 0, "quantity" FROM "inventory_lendings"
	) x
	GROUP BY "game_id", "member_id", "item_id"
) l ON l."game_id" = p."game_id" AND l."member_id" = p."member_id"
JOIN "inventory_items" i ON i."id" = l."item_id"
WHERE l."owed" > 0;
