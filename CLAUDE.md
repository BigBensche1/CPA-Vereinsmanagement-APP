# CPA Vereinsmanagement App

App for the airsoft club CPA. `backend/`: TypeScript REST API (Hono on Vercel, Drizzle, Postgres on Neon).
`android/`: Kotlin app (Jetpack Compose, Material 3, Hilt, Retrofit). UI texts are German; code, comments, docs and
commits are English.

## Commands

Run the block for each part you changed before pushing.

```
# backend/ (Node 22, pnpm 10, Postgres 16 on localhost:5432)
pnpm install --frozen-lockfile
pnpm lint
pnpm typecheck
pnpm test                 # about 2 minutes; one file: pnpm test tests/tokens/own.test.ts

# android/ (JDK 17 or newer, Android SDK in ANDROID_HOME; about 4 minutes)
./gradlew assembleDebug testDebugUnitTest lintDebug ktlintCheck
./gradlew ktlintFormat    # fixes formatting
```

- Database for the tests: `docker compose up -d` in the root, or any local Postgres 16 with user, password `verein`
  and database `verein_test`. Never point the tests at another database: they reset it.
- Emulator UI tests (`connectedDebugAndroidTest`) run in GitHub Actions on pull requests into `main`.

## Where things are

- `backend/src/<module>/`: routes and services per module. `backend/tests/<module>/`: their tests.
- `backend/src/permissions.ts`: the only place that maps roles to permissions. The server decides; the app only hides.
- `backend/src/db/schema.ts` and `backend/src/db/migrations/`: schema. Create migrations with `pnpm db:generate`.
- `android/app/src/main/java/de/cpa/verein/`: `core/` (network, login), `feature/<module>/`, `ui/`.
- `docs/specs/CAPABILITY-MAP.md`: modules and decisions. `docs/specs/SPEC-*.md`: what to build.
- `tasks/plan-*.md` and `tasks/todo-*.md`: how, and what is open. `tasks/BACKLOG.md`: later work and open checks.
  Work starts from an approved spec and plan. The status line at the top says whether Benji approved it.
  Current plan: `tasks/plan-pr-gate.md`, open tasks in `tasks/todo-pr-gate.md`. Update this line when a new plan starts.

## Conventions

- Every new endpoint needs an entry in `backend/tests/matrix.test.ts`, which checks it against every role.
- Validate every request with Zod. Error texts shown to members are German.
- Android screens get a unit test for logic and a Compose test in `androidTest/` for behaviour.
- `backend/src/app.ts` must not exist: Vercel would take it as the entry point.
- TypeScript stays on 6.x until typescript-eslint supports 7.

## What a merge does

Merging to `main` deploys the backend to Vercel, and the build runs all new migrations on the production database.
There is no separate staging step, so treat every merge as a release. The phone app is not published by a merge.

## Risky areas

Changes here need extra care, tests and a clear note in the pull request:
`backend/src/db/migrations/`, `backend/src/auth/`, `backend/src/setup/`, `backend/src/permissions.ts`,
`backend/src/finances/`, `android/app/src/main/java/de/cpa/verein/core/auth/`, `.github/`.

This repository is public. Never put member names, email addresses or other personal data in code, tests, docs or
screenshots.

## Rules for agents

**Always**
- Work on a branch and open a pull request that links the spec or task.
- Run the commands above before pushing.
- Show evidence for each acceptance criterion: a test name, command output or a screenshot.

**Ask Benji first**
- New database migrations, changes to login or permissions, new packages, workflow changes.
- Anything outside the approved plan.

**Never**
- Merge a pull request or push to `main`. Benji merges.
- Commit secrets.
- Edit a migration that is already on `main`. Write a new one.
- Run SQL against the production database. Schema changes go through migration files.
- Delete, skip or weaken a test or check to get a pass.
