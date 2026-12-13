CREATE TABLE "game_roles" (
	"game_id" uuid NOT NULL,
	"role" text NOT NULL,
	"member_id" uuid NOT NULL,
	"assigned_by" uuid,
	"assigned_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "game_roles_game_id_role_member_id_pk" PRIMARY KEY("game_id","role","member_id"),
	CONSTRAINT "game_roles_role_check" CHECK ("game_roles"."role" in ('ORGA', 'LEITUNG', 'AUFBAU'))
);
--> statement-breakpoint
ALTER TABLE "game_roles" ADD CONSTRAINT "game_roles_game_id_games_id_fk" FOREIGN KEY ("game_id") REFERENCES "public"."games"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_roles" ADD CONSTRAINT "game_roles_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE restrict ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "game_roles" ADD CONSTRAINT "game_roles_assigned_by_members_id_fk" FOREIGN KEY ("assigned_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;