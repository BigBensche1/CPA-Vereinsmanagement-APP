CREATE TABLE "inventory_categories" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"name" "citext" NOT NULL,
	"is_weapon" boolean DEFAULT false NOT NULL,
	"sort_order" integer NOT NULL,
	"active" boolean DEFAULT true NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "inventory_categories_name_unique" UNIQUE("name"),
	CONSTRAINT "inventory_categories_name_check" CHECK (char_length("inventory_categories"."name") between 1 and 40)
);
--> statement-breakpoint
CREATE TABLE "inventory_items" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"category_id" uuid NOT NULL,
	"item_no" "citext" NOT NULL,
	"name" text NOT NULL,
	"joule" numeric(4, 2),
	"value_cents" integer NOT NULL,
	"lending_price_cents" integer DEFAULT 0 NOT NULL,
	"notes" text,
	"qty_in_stock" integer NOT NULL,
	"qty_internal" integer DEFAULT 0 NOT NULL,
	"qty_reserved" integer DEFAULT 0 NOT NULL,
	"qty_deducted" integer DEFAULT 0 NOT NULL,
	"archived_at" timestamp with time zone,
	"created_by" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "inventory_items_item_no_unique" UNIQUE("item_no"),
	CONSTRAINT "inventory_items_item_no_check" CHECK (char_length("inventory_items"."item_no") between 1 and 20),
	CONSTRAINT "inventory_items_name_check" CHECK (char_length("inventory_items"."name") between 1 and 80),
	CONSTRAINT "inventory_items_notes_check" CHECK (char_length("inventory_items"."notes") <= 1000),
	CONSTRAINT "inventory_items_joule_check" CHECK ("inventory_items"."joule" >= 0),
	CONSTRAINT "inventory_items_value_check" CHECK ("inventory_items"."value_cents" between 0 and 9999999),
	CONSTRAINT "inventory_items_lending_check" CHECK ("inventory_items"."lending_price_cents" between 0 and 9999999),
	CONSTRAINT "inventory_items_qty_check" CHECK ("inventory_items"."qty_in_stock" >= 0 and "inventory_items"."qty_internal" >= 0 and "inventory_items"."qty_reserved" >= 0 and "inventory_items"."qty_deducted" >= 0 and "inventory_items"."qty_in_stock" + "inventory_items"."qty_internal" + "inventory_items"."qty_reserved" + "inventory_items"."qty_deducted" >= 1)
);
--> statement-breakpoint
ALTER TABLE "inventory_items" ADD CONSTRAINT "inventory_items_category_id_inventory_categories_id_fk" FOREIGN KEY ("category_id") REFERENCES "public"."inventory_categories"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "inventory_items" ADD CONSTRAINT "inventory_items_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "inventory_items_category_idx" ON "inventory_items" USING btree ("category_id");--> statement-breakpoint
-- Starting categories (SPEC-inventory decision 2); the Vorstand maintains them in the app afterwards.
INSERT INTO "inventory_categories" ("name", "is_weapon", "sort_order") VALUES
	('Waffen', true, 1),
	('Schutzausrüstung', false, 2),
	('BBs & Gas', false, 3),
	('Zubehör', false, 4),
	('Sonstiges', false, 5);
