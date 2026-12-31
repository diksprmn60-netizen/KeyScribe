# KeyScribe

KeyScribe is a native Android keyboard / Input Method Editor (IME) application.

> This repository is under active development. Builds from development branches are not production releases. Review the audit register and validation status before distributing an APK.

## Project documentation

- [Build instructions](docs/BUILDING.md)
- [Development and change-control workflow](docs/DEVELOPMENT_WORKFLOW.md)
- [Versioning policy](docs/VERSIONING.md)
- [Changelog](CHANGELOG.md)
- [Static audit and remediation register](docs/AUDIT_REMEDIATION_REGISTER.md)

## Current version baseline

See the root [VERSION](VERSION) file. The canonical version must match `versionName` in `app/build.gradle.kts`; CI checks this consistency.

## Development rules

- Work on a dedicated branch; do not make routine commits directly to `main`.
- Open a Pull Request for every coherent change.
- Keep work-in-progress PRs in Draft.
- Add regression tests and update documentation/changelog as applicable.
- Do not commit Firebase configuration, tokens, debug/release keystores, or passwords.
- Do not publish an APK as a release until CI, device validation, privacy/security checks, and release signing are complete.

See [Development Workflow](docs/DEVELOPMENT_WORKFLOW.md) for the full process.


## Language packs

- [On-demand language packs and model installation](docs/ON_DEMAND_LANGUAGE_PACKS.md)
