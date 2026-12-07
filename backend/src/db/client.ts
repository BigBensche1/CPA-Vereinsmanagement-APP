import { drizzle, type NodePgDatabase } from "drizzle-orm/node-postgres";
import pg from "pg";

export type Db = NodePgDatabase;

export function createDb(connectionString: string): { db: Db; pool: pg.Pool } {
  // Small pool: each Vercel Function instance serves few concurrent requests,
  // and Neon's pooled connection string does the real pooling.
  const pool = new pg.Pool({ connectionString, max: 5 });
  return { db: drizzle(pool), pool };
}
