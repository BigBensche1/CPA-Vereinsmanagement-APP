ALTER TYPE "public"."role" ADD VALUE 'GAST';--> statement-breakpoint
CREATE TABLE "guest_codes" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"code_hash" text NOT NULL,
	"max_uses" integer NOT NULL,
	"used_count" integer DEFAULT 0 NOT NULL,
	"expires_at" timestamp with time zone NOT NULL,
	"revoked_at" timestamp with time zone,
	"created_by" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "guest_codes_code_hash_unique" UNIQUE("code_hash"),
	CONSTRAINT "guest_codes_max_uses_check" CHECK ("guest_codes"."max_uses" between 1 and 100),
	CONSTRAINT "guest_codes_used_count_check" CHECK ("guest_codes"."used_count" between 0 and "guest_codes"."max_uses")
);
--> statement-breakpoint
ALTER TABLE "guest_codes" ADD CONSTRAINT "guest_codes_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;