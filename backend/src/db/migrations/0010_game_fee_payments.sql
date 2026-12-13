CREATE TABLE "game_day_game_payments" (
	"game_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"persons" integer NOT NULL,
	"amount_cents" integer NOT NULL,
	"marked_by" uuid,
	"marked_at" timestamp with time zone DEFAULT now() NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "game_day_game_payments_game_id_member_id_pk" PRIMARY KEY("game_id","member_id"),
	CONSTRAINT "game_day_game_payments_persons_check" CHECK ("game_day_game_payments"."persons" >= 1),
	CONSTRAINT "game_day_game_payments_amount_check" CHECK ("game_day_game_payments"."amount_cents" >= 0)
);
--> statement-breakpoint
ALTER TABLE "game_day_game_payments" ADD CONSTRAINT "game_day_game_payments_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_game_payments" ADD CONSTRAINT "game_day_game_payments_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_day_game_payments" ADD CONSTRAINT "game_day_game_payments_marked_by_members_id_fk" FOREIGN KEY ("marked_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;