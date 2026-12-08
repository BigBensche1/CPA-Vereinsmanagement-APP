// Vercel entry point. Vercel's Hono preset looks for src/app.ts, src/index.ts or
// src/server.ts (in that order) and needs the file to import "hono" itself, so the
// factory lives in create-app.ts and this file mounts it on a top-level Hono app.
import { Hono } from "hono";
import { createApp } from "./create-app.js";
import { createDb } from "./db/client.js";
import { databaseUrl, requireEnv } from "./env.js";

const { db } = createDb(databaseUrl());

export default new Hono().route("/", createApp(db, { jwtSecret: requireEnv("JWT_SECRET") }));
