CREATE TYPE "public"."token_booking_kind" AS ENUM('spend', 'bonus', 'correction');--> statement-breakpoint
CREATE TABLE "token_bookings" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"member_id" uuid NOT NULL,
	"kind" "token_booking_kind" NOT NULL,
	"amount" integer NOT NULL,
	"reason" text NOT NULL,
	"created_by" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"cancelled_at" timestamp with time zone,
	"cancelled_by" uuid,
	CONSTRAINT "token_bookings_amount_check" CHECK ("token_bookings"."amount" <> 0 and abs("token_bookings"."amount") <= 10000 and ("token_bookings"."kind" <> 'spend' or "token_bookings"."amount" < 0) and ("token_bookings"."kind" <> 'bonus' or "token_bookings"."amount" > 0)),
	CONSTRAINT "token_bookings_reason_check" CHECK (char_length("token_bookings"."reason") between 1 and 200)
);
--> statement-breakpoint
ALTER TABLE "token_bookings" ADD CONSTRAINT "token_bookings_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "token_bookings" ADD CONSTRAINT "token_bookings_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "token_bookings" ADD CONSTRAINT "token_bookings_cancelled_by_members_id_fk" FOREIGN KEY ("cancelled_by") REFERENCES "public"."members"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "token_bookings_member_idx" ON "token_bookings" USING btree ("member_id");