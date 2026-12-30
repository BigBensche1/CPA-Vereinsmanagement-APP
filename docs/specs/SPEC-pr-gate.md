# Spec: pr-gate

Status: approved by Benji 2026-12-30. Plan: [tasks/plan-pr-gate.md](../../tasks/plan-pr-gate.md).
Part of the development orchestrator; applies to the warehouse app and the club app.

## Objective

GitHub itself refuses a merge while a check is failing, whoever asks for it.

## What gets added

1. **One required check called `Gate` per app.** It passes only when every check that applies has passed.
   In the club app it runs on every pull request but skips the Android jobs when nothing in `android/` changed.
2. **Secret scan** (gitleaks) on every pull request. A finding blocks the merge.
3. **Workflow scan** (zizmor) whenever `.github/` changes. High findings block the merge.
4. **Package scan.** New high or critical vulnerabilities block the merge. The existing `exceljs` finding in the
   warehouse app is a known exception with an expiry date.
5. **Pinned actions and read-only permissions** in the existing workflows.
6. **A rule on `main`:** changes only through a pull request, `Gate` must pass, no force push, no deletion.
   No formal approval is required, because GitHub does not let Benji approve pull requests opened under the
   same account.
7. **A notice when tests are removed or skipped,** shown in the check summary.

## Existing behaviour that has to change

- **Club app checks only start for certain folders.** GitHub keeps a required check that never starts pending
  and [blocks the merge](https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks).
  The always-running `Gate` solves this.
- **The warehouse Android workflow pushes the finished app file straight to `main`.** It will push to a branch
  instead and give a link to open the pull request.

## Testing

Each app gets a trial pull request that is never merged, containing one after the other a failing test, a fake
key, an unpinned action and a documentation-only change.

## Boundaries

- **Always:** keep every check that exists today.
- **Ask Benji first:** anything that makes a check less strict, or adds more than about three minutes to a
  normal pull request.
- **Never:** store new secrets in the repositories, or give a workflow write access it does not need.

## Done when

- [ ] The failing test, the fake key and the unpinned action each block the merge in both apps.
- [ ] A documentation-only pull request can be merged in both apps.
- [ ] A direct push to `main` is rejected in both apps.
- [ ] The Android app file can still be published in the warehouse app.
- [ ] The workflow scan shows no high findings in either app.

The rule on `main` is a repository setting that Benji imports under Settings, Rules, Rulesets. It comes last,
after `Gate` has run successfully.
