// Vercel entry point: Vercel detects a Hono app exported from src/index.ts.
import { createApp } from "./app.js";
import { createDb } from "./db/client.js";
import { requireEnv } from "./env.js";

const { db } = createDb(requireEnv("DATABASE_URL"));

export default createApp(db, { jwtSecret: requireEnv("JWT_SECRET") });
