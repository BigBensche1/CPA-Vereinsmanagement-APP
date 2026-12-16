import { z } from "zod";
import { Hono } from "hono";
import type { AppEnv } from "../create-app.js";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import {
  accept,
  LEGAL_DOCS,
  LEGAL_TEXT_MAX,
  legalOverview,
  legalStats,
  PUBLIC_DOCS,
  publicText,
  publish,
} from "./service.js";

const DocParam = z.object({ doc: z.enum(LEGAL_DOCS) });

/** Impressum and Datenschutz without login (SPEC-legal), mounted at /legal/public. */
export const publicLegalRoutes = new Hono<AppEnv>().get(
  "/:doc",
  validate("param", z.object({ doc: z.enum(PUBLIC_DOCS) })),
  async (c) => c.json(await publicText(c.var.db, c.req.valid("param").doc)),
);

/** AGBs, Datenschutz, Impressum: read, accept, and for the Vorstand publish + stats. */
export const legalRoutes = securedRouter()
  .get("/", requirePermission("legal.read"), async (c) =>
    c.json(await legalOverview(c.var.db, c.var.member.id)),
  )
  .post(
    "/accept",
    requirePermission("legal.read"),
    validate(
      "json",
      z.object({ agbVersionId: z.uuid().nullable(), datenschutzVersionId: z.uuid().nullable() }),
    ),
    async (c) =>
      c.json(await accept(c.var.db, c.var.member.id, c.req.valid("json"), c.var.config.now())),
  )
  .get("/stats", requirePermission("legal.write"), async (c) => c.json(await legalStats(c.var.db)))
  .put(
    "/:doc",
    requirePermission("legal.write"),
    validate("param", DocParam),
    validate("json", z.object({ text: z.string().trim().min(1).max(LEGAL_TEXT_MAX) })),
    async (c) => {
      const { db, config, member } = c.var;
      const doc = c.req.valid("param").doc;
      const saved = await publish(db, doc, c.req.valid("json").text, member.id, config.now());
      return c.json(saved, 201);
    },
  );
