# Math Solver Full — Technical Design & Implementation Record

Status: Phase 1 foundation; CAS integration is not yet enabled.
Branch: feature/math-solver-full-balanced
Base: audit/keyscribe-remediation
Product scope: Full mathematics coverage; Balanced APK footprint.

## 1. Target capability

The target is a local-first solver pipeline with these capability groups:

- Arithmetic: exact fractions, decimals, ratios, percentages, powers, roots.
- Algebra: simplification, expansion, factorization, polynomial roots, systems of equations.
- Calculus: limits, derivatives, definite/indefinite integration, basic differential equations where supported.
- Linear algebra: vectors, matrices, determinants, inverses, rank, eigenvalues/eigenvectors.
- Trigonometry and analytic geometry: identities, equations, coordinate geometry and graph-ready expressions.
- Numerical methods: approximate roots, numerical integration and evaluation.
- Handwriting path: ink capture -> candidate transcription -> user correction -> normalized expression -> CAS -> result/steps.

"Full" is a product scope, not a claim that every problem has a guaranteed symbolic solution. Unsupported, ambiguous, singular, or domain-sensitive problems must return explicit limitations rather than fabricated steps.

## 2. Balanced packaging strategy

- Keep the CAS engine modular and lazy-loadable where feasible.
- Do not package the entire Maxima/ECL/Python/Matplotlib stack into the base APK.
- Prefer a Java/Kotlin-compatible LGPL core only after dependency closure, D8/R8 compatibility, method count, native ABI and final APK size have been measured.
- Keep handwriting recognition separate from mathematical parsing: Digital Ink Recognition transcribes character sequences; it is not a structured handwritten-formula OCR engine.
- Online Gemini is optional and must remain clearly separated from deterministic offline CAS.

## 3. Candidate evaluation

| Candidate | Capabilities | License / distribution | Compatibility / footprint | Decision |
|---|---|---|---|---|
| Symja parser, external, core | Symbolic algebra, equation solving, calculus, linear algebra | Upstream README says these modules are LGPL; gpl, api, io, astro are GPL. Audit transitive dependencies and notices per exact release. | Current upstream core sources require Java 21 (Hipparchus 5); KeyScribe currently compiles Java 11. Dependency size and Android runtime compatibility are not yet measured. | Preferred CAS candidate for an isolated compatibility spike; do not add as app dependency yet. |
| GNU Maxima via MaxMath | Broad CAS, matrices, equations, plotting | GNU Maxima GPL; MaxMath documents GPL components including jlatexmath-android. A combined APK creates copyleft/source and notice obligations. | Native ECL/Maxima plus Python/Chaquopy/plotting stack; upstream currently targets arm64-v8a. | Reject for default bundled APK under Balanced target unless project accepts GPL distribution obligations and ABI limitations. |
| Custom Kotlin parser/normalizer | Safe input normalization and validation only | Project-owned code | Small; compatible with current Java 11 target | Implement as adapter boundary, not as a substitute for a CAS. |

### License gate

Before adding any CAS artifact:
1. Pin an immutable release/tag and exact Maven coordinates.
2. Resolve the complete runtime dependency graph (including vendored code).
3. Generate an SBOM and license report.
4. Confirm LGPL/GPL obligations with the project's distribution model; do not assume "open source" means unrestricted.
5. Add upstream license texts, copyright notices and attribution to the app's Third-party licenses screen/docs.
6. Re-check license metadata after every dependency upgrade.

## 4. Architecture

    Ink canvas / typed input
            |
            v
    Recognition candidates (ML Kit id text model / future math-aware recognizer)
            |
            v
    User correction & confidence gate
            |
            v
    MathInputNormalizer
            |
            v
    MathSolver interface
       |                 |
       v                 v
    Offline CAS       Optional Gemini BYOK
       |                 |
       +-------> Result model <-------+
                      |
                      v
             LaTeX / steps / warnings

The offline CAS is authoritative for supported deterministic operations. Gemini may explain or interpret ambiguous handwriting only after explicit user action; it must not silently replace CAS results.

## 5. Recognition language

ML Kit documents id as Indonesian Latin text recognition and id-x-gesture as gesture classification. KeyScribe's DigitalInkRecognitionModel is a text recognizer, so the default must be id, not id-x-gesture. Do not silently fall back to English when the Indonesian model is unavailable.

## 6. Phase plan

- Phase 1 (current): technical audit, architecture/ADR, Indonesian recognition default, lexical normalizer and unit tests.
- Phase 2: Symja LGPL module compatibility spike in an isolated Gradle configuration/module; Java 21 and Android D8/R8 compatibility; license/dependency report; APK size delta.
- Phase 3: implement CAS adapter and capability-based dispatch; exact fractions, arithmetic, algebra, equation solving, calculus, matrices.
- Phase 4: integrate recognition correction flow and Math Studio/IME; add LaTeX rendering and step explanation.
- Phase 5: regression, device/API/ABI, performance, memory, APK size and license verification; draft PR only after green CI.

## 7. Acceptance criteria

- No network required for supported offline CAS operations.
- No solver claims success for unparsed or ambiguous input.
- Exact rational results retained where possible; numerical approximations labelled.
- Domain restrictions and unsupported operations surfaced.
- Unit tests cover normalization, parser errors, arithmetic, algebra, calculus and matrices.
- CI runs unit tests and APK assembly; device tests verify at least one supported physical Android device and minSdk compatibility.
- Release notes, dependency inventory, third-party notices and measured APK size delta are attached to the PR.
- Main remains unchanged until review and CI pass.
