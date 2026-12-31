# Versioning Policy

KeyScribe uses **Semantic Versioning (SemVer)** for user-facing releases and Android's monotonically increasing `versionCode` for install/update ordering.

## Current baseline

- Product version: `1.0.0`
- Android `versionName`: `1.0.0`
- Android `versionCode`: `1`
- Release status: initial development baseline; this is not a claim that a production release has passed QA.

The canonical human-readable version is stored in the root `VERSION` file. It must match `versionName` in `app/build.gradle.kts`.

## SemVer rules

Format: `MAJOR.MINOR.PATCH`

- **MAJOR**: incompatible behavior, data format, or API change requiring migration or user action.
- **MINOR**: backward-compatible user-facing feature.
- **PATCH**: backward-compatible bug fix, security fix, or maintenance update.

Pre-release labels may be used during development, for example `1.1.0-beta.1` or `1.1.0-rc.1`. Do not label an untested build as stable.

## Android versionCode rules

- Every distributable APK/AAB must have a `versionCode` strictly greater than the last distributed build.
- Never reuse a versionCode, even when a release is withdrawn.
- Increase versionCode for every release candidate that is distributed outside CI testing.
- CI builds that are not distributed may use the branch's current code; do not publish them as a store release.
- Confirm Play Console's existing highest versionCode before publishing. The repository value alone cannot prove the store's current value.

## Required version update procedure

1. Decide whether the change is MAJOR, MINOR, or PATCH using the rules above.
2. Update root `VERSION`.
3. Update `versionName` and increment `versionCode` in `app/build.gradle.kts`.
4. Add a dated entry under `[Unreleased]` or create a release section in `CHANGELOG.md`.
5. Run the version verification script and CI.
6. For a release, create an annotated Git tag using the exact version, prefixed with `v`, e.g. `v1.0.1`.
7. Attach the verified APK/AAB and release notes to the GitHub Release. Never create a release tag before the release candidate has passed its release gates.

## Traceability requirements

Every change must be traceable through:
- a Git commit with a meaningful message;
- a branch dedicated to the change or coherent workstream;
- a pull request describing purpose, scope, risks, tests, and documentation changes;
- a changelog entry for user-visible changes, fixes, security changes, and operational changes;
- test/build evidence and, for releases, a Git tag and release artifact.

Do not silently rewrite or delete published release tags. Correct a bad release by issuing a new version and documenting the correction.
