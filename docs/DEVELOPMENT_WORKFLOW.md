# Development and Change-Control Workflow

This document is the standard operating procedure for changes to KeyScribe. It applies to code, UI, configuration, dependencies, database schema, CI/CD, and documentation.

## Branch model

- `main`: protected stable integration line. Do not commit routine work directly here.
- `feature/<short-name>`: new functionality.
- `fix/<short-name>`: bug fixes.
- `security/<short-name>`: security/privacy remediation.
- `docs/<short-name>`: documentation-only work.
- `release/<version>`: release preparation, when needed.

Use a separate branch for each coherent change. Avoid mixing unrelated refactors and fixes in one PR.

## Standard workflow

1. **Record the work**: create or update an issue/task with the problem, expected outcome, acceptance criteria, and risk.
2. **Branch**: create a branch from the latest `main`.
3. **Inspect**: understand affected modules, callers, persistence, permissions, and compatibility before editing.
4. **Implement**: make small, reviewable commits.
5. **Test**: add regression tests for the defect or feature; run unit tests and relevant instrumentation/manual tests.
6. **Document**: update `CHANGELOG.md`, relevant technical docs, user-facing help, and migration notes where applicable.
7. **Open/update PR**: use the PR template. Keep it Draft while incomplete.
8. **Review**: inspect Files changed, commits, CI checks, security/privacy impact, and test evidence.
9. **Merge**: only after required checks pass and review is complete. Prefer Squash and merge for a clean, traceable integration commit unless preserving individual commits is important.
10. **Release**: update version metadata, tag the exact commit, publish release notes, and attach only verified artifacts.

## Commit message convention

Use Conventional Commits:

```
<type>(<scope>): <imperative summary>
```

Allowed common types:
- `feat`: new capability
- `fix`: bug fix
- `security`: security/privacy improvement
- `refactor`: code restructuring without intended behavior change
- `perf`: performance improvement
- `test`: tests only
- `docs`: documentation
- `build`: build/dependency configuration
- `ci`: automation pipeline
- `chore`: maintenance

Examples:
- `fix(vault): enforce aggregate import quota`
- `test(ime): cover password editor behavior`
- `docs(release): define versioning policy`

Avoid vague messages such as `update`, `changes`, or `fix stuff`.

## Pull Request rules

A PR must state:
- problem and reason for change;
- what changed and what did not change;
- affected modules and data flows;
- security/privacy implications;
- tests run and results (do not claim tests that were not run);
- documentation/changelog impact;
- migration, rollback, or compatibility concerns.

Keep a PR Draft until the change is implemented, documented, and has initial validation. Mark it Ready for review only when it is genuinely ready for human review. Never merge solely because a PR exists.

## Definition of Done

A change is not complete until applicable items are satisfied:

- [ ] Code/configuration change is scoped and reviewed.
- [ ] Relevant automated tests exist and pass.
- [ ] Manual/device tests are recorded for Android behavior that cannot be validated in unit tests.
- [ ] No secrets, tokens, keystores, or private Firebase configuration are committed.
- [ ] Error handling and failure/empty states are addressed.
- [ ] Accessibility, screen sizes, orientation, and lifecycle impact are considered for UI changes.
- [ ] `CHANGELOG.md` is updated when behavior, functionality, security, dependencies, or operations change.
- [ ] Technical docs and user-facing help are updated where applicable.
- [ ] Database/schema changes include migration and rollback considerations.
- [ ] Version metadata is updated only when preparing a distributable release.
- [ ] CI evidence is available before merge.

## Traceability

Git commits record individual snapshots; PRs preserve discussion, review, checks, and the diff; changelog records the human-readable impact; release tags identify the exact source snapshot used for a published build. These records complement one another and must not be treated as interchangeable.
