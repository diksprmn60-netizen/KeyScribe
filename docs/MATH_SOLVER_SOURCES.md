# Math Solver — Source Register

Research snapshot: 2026-12-31. Prefer the upstream project documentation and pinned commit/release over third-party summaries. Verify version and license again before each release.

## MaxMath (primary optional-engine candidate)

| Source | What KeyScribe uses it for |
|---|---|
| https://github.com/ParuhParhat/MaxMath | Primary repository, architecture, requirements, capabilities and current constraints |
| https://github.com/ParuhParhat/MaxMath/releases/tag/v1.1.1 | Release reference for the version reviewed |
| https://github.com/ParuhParhat/MaxMath/blob/main/native/README.md | Host tools, NDK version, native build steps, generated runtime paths and ABI limitations |
| https://github.com/ParuhParhat/MaxMath/blob/main/THIRD_PARTY_NOTICES.md | Upstream dependency versions, license identifiers and redistribution notes |
| https://github.com/ParuhParhat/MaxMath/blob/main/LICENSE | Scope of MaxMath's own MIT license |
| https://github.com/ParuhParhat/MaxMath/blob/main/app/src/main/AndroidManifest.xml | Evidence that the internal EngineService is declared android:exported=false; not a public IPC contract |

## Third-party components identified by MaxMath

| Component | Source |
|---|---|
| GNU Maxima | https://www.gnu.org/software/maxima/ |
| ECL license | https://ecl.common-lisp.dev/posts/ECL-license.html |
| jlatexmath-android 0.2.0 | https://central.sonatype.com/artifact/ru.noties/jlatexmath-android/0.2.0 |
| Chaquopy | https://github.com/chaquo/chaquopy |
| Matplotlib license | https://matplotlib.org/3.6.0/users/project/license.html |
| NumPy | https://github.com/numpy/numpy |
| ContourPy | https://github.com/contourpy/contourpy |
| Pillow | https://github.com/python-pillow/Pillow |

## Alternative CAS evaluated

| Source | What KeyScribe uses it for |
|---|---|
| https://github.com/axkr/symja_android_library | Symja source, module structure, compatibility and license investigation |

## KeyScribe implementation references

| Source | What KeyScribe uses it for |
|---|---|
| https://github.com/diksprmn60-netizen/KeyScribe | Project repository |
| https://github.com/diksprmn60-netizen/KeyScribe/tree/feature/math-solver-full-balanced/docs | Math Solver design and audit documentation |
| https://github.com/diksprmn60-netizen/KeyScribe/pull/2 | Draft implementation review and change history |

## Research and validation notes

- The MaxMath repository README describes its offline capabilities, process architecture, minimum Android version and current native ABI limitation.
- The native README describes the required Linux host toolchain and the commands to produce ECL/Maxima runtime assets.
- The upstream Android manifest marks EngineService non-exported. KeyScribe must not treat the standalone APK as a callable plugin.
- The upstream third-party notice is the starting point for license inventory, not a complete legal opinion. Rebuild an SBOM from the exact supplied revision and generated binary artifacts.
