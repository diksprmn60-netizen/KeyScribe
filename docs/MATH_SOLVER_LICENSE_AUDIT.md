# Math Solver — Preliminary Third-Party License Audit

Audit date: 2026-12-31
Status: Preliminary source-level review; no third-party CAS dependency has been added to KeyScribe.

## Symja

Upstream: https://github.com/axkr/symja_android_library

Upstream README identifies:
- parser, external, core: LGPL (upstream says LGPL v3 for components beginning with Symja 2.0.0).
- gpl, api, io, astro: GPL v3.
- matheclipse-core transitively depends on parser and external; dependencies of the selected module must be reviewed, not just the top-level artifact.
- Current upstream core source is Java 21 because Hipparchus 5 requires Java 21.

Preliminary decision: evaluate only LGPL modules in an isolated proof-of-compatibility module. No dependency is approved for production until a pinned version, dependency tree, license report, Android D8/R8 build, and final size delta are available. LGPL distribution/relinking and notice requirements still apply.

## MaxMath / GNU Maxima

Upstream: https://github.com/ParuhParhat/MaxMath

MaxMath describes its own original source as MIT but explicitly documents GPL-2.0 jlatexmath-android and GPL-licensed GNU Maxima, with additional third-party components. Its native computation engine currently targets arm64-v8a and the complete source checkout does not contain a ready-to-use prebuilt runtime.

Preliminary decision: do not embed the complete MaxMath stack in the base APK for the Balanced target. Revisit only if the project explicitly accepts GPL obligations, provides corresponding source/required notices, and accepts ABI/size trade-offs.

## KeyScribe-owned code

The initial MathInputNormalizer and adapter boundary are project-authored and do not import a third-party CAS. Maintain copyright headers and the project's selected license policy when that policy is finalized.

## Required before release

- Exact dependency coordinates and immutable versions.
- Complete runtime dependency/license inventory (SBOM).
- Copy of every required license and copyright notice.
- LGPL compliance review for the exact Android linking/distribution arrangement.
- APK/AAB size and native ABI report.
- CI evidence and manual device test record.

This document is an engineering compliance assessment, not a legal opinion.
