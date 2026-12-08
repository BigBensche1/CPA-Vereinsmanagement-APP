# Backend (Hono on Vercel)

## Local

```
docker compose up -d            # from repo root: Postgres on localhost:5432 (or use a local Postgres 16)
cd backend && pnpm install
cp .env.example .env            # DATABASE_URL=postgres://verein:verein@localhost:5432/verein_test
pnpm dev                        # http://localhost:3000/api/v1/health
pnpm test && pnpm lint && pnpm typecheck
```

Tests use `TEST_DATABASE_URL` (default `postgres://verein:verein@localhost:5432/verein_test`).

## Vercel deployment (one-time setup)

1. In Vercel: **Add New → Project**, import `BigBensche1/CPA-Vereinsmanagement-APP`, set **Root Directory** to `backend`. The framework is pinned to Hono in `vercel.json` (the source files must not include `src/app.ts`; Vercel would take it as the entry point).
2. In the project: **Storage → Marketplace → Neon (Postgres)**, region **Frankfurt (aws-eu-central-1)**, connect it to the project. This sets `DATABASE_URL` (or `CPA_DATA_PROD_DATABASE_URL` with the prefix used here; both are read).
3. **Settings → Environment Variables**: add `JWT_SECRET` (e.g. `openssl rand -base64 48`) for Production and Preview.
4. Deploy. Every Vercel build runs the database migrations first (`vercel-build` script). Functions run in `fra1` (see `vercel.json`). Check `https://<project>.vercel.app/api/v1/health`.
5. Create the first Vorstand once (works only while there are no members):
   `curl -X POST https://<project>.vercel.app/api/v1/setup/first-vorstand -H "X-Setup-Secret: <JWT_SECRET>" -H "Content-Type: application/json" -d '{"email":"…","name":"…"}'`
   The answer contains the invite code to redeem in the app. Locally, `pnpm seed:vorstand` does the same.

TypeScript is pinned to 6.x because typescript-eslint does not support TS 7 yet.
