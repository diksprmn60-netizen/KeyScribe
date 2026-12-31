# Math Solver — Preliminary Third-Party License Audit

Audit date: 2026-12-31
Status: Preliminary source-level review. No third-party CAS runtime has been added to KeyScribe.

## 1. MaxMath / GNU Maxima (optional user-provided integration)

Primary upstream: https://github.com/ParuhParhat/MaxMath

The upstream repository states that its original code without separate notices is MIT. That MIT grant does not cover its third-party runtime components. Its THIRD_PARTY_NOTICES.md identifies, among others:

| Component | Upstream-declared license | Role / notes |
|---|---|---|
| MaxMath original source | MIT | Only original project contributions without separate notices |
| GNU Maxima 5.49.0 | GPL | Symbolic computation engine |
| ECL 26.3.27 | LGPL-2.1-or-later | Common Lisp runtime |
| jlatexmath-android / font-greek 0.2.0 | GPL-2.0 | Android LaTeX rendering |
| Chaquopy 17.0.0 | MIT | Embedded CPython |
| Matplotlib 3.6.0 | Matplotlib License | 2D rendering |
| NumPy 1.23.3 | BSD-3-Clause | Numerical arrays |
| ContourPy / kiwisolver | BSD-3-Clause | Plotting dependencies |
| Pillow 9.2.0 | HPND | Image support |
| AndroidX / Compose | Apache-2.0 | Android UI/runtime |

The exact dependency versions and notices must be refreshed from the exact upstream revision supplied by the user. This is not a substitute for a complete generated SBOM.

### Integration and redistribution decision

- MaxMath is optional and not part of the default KeyScribe APK.
- Installing the standalone MaxMath APK does not provide a documented public IPC interface for KeyScribe. The upstream manifest declares `EngineService` with `android:exported="false"`; direct binding from KeyScribe is therefore not a supported route.
- A native engine integration would require source/build outputs and a separately reviewed adapter or module. Reusing or redistributing any MaxMath/Maxima/ECL/Python/native artifacts requires compliance with each component's license, including source-code and notice obligations where applicable.
- Do not extract binaries from a user's APK or redistribute them as KeyScribe assets without confirming rights, provenance, and exact license terms.
- The user remains responsible for supplying materials they are entitled to use; KeyScribe should validate version, ABI, checksums, required files and license manifest before enabling the provider.

## 2. Symja

Upstream: https://github.com/axkr/symja_android_library

Upstream README identifies parser, external and core modules as LGPL for the relevant releases, while gpl, api, io and astro are GPL. Its core module has a broad runtime dependency closure. Current upstream Java 21 requirements conflict with KeyScribe's current Java 11 toolchain. No production dependency is approved until exact version, dependency graph, license report, Android D8/R8 build and size measurements pass.

## 3. KeyScribe project license gate

The public KeyScribe repository currently has no root LICENSE file. Public visibility does not itself grant permission to reuse or redistribute KeyScribe code. Before publishing an APK that bundles third-party code, the project owner must establish KeyScribe's own license and confirm compatibility with all bundled components.

## 4. Required before optional engine activation or distribution

- Exact upstream repository URL, tag/commit and provenance of supplied source/build outputs.
- Complete runtime dependency inventory/SBOM and corresponding license texts.
- Confirmation of redistribution rights for every supplied binary and source component.
- Native ABI and Android API compatibility check.
- SHA-256 manifest for supplied engine artifacts.
- Device tests, execution timeout/cancellation tests and measured APK size delta.
- Updated third-party notices and user-facing attribution.
- Legal review for the exact distribution model.

This is an engineering compliance assessment, not a legal opinion.
