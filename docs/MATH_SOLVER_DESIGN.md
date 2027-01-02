# Math Solver Full — Technical Design & Implementation Record

Status: Built-in pure-Kotlin deterministic engine (`OnDeviceMathEngine`) and specialized on-device math handwriting recognizer (`MathInkRecognizer`) are implemented behind `MathSolverProvider`/`MathSolverRouter` and wired into both the IME Math panel and AI Studio. Optional MaxMath/CAS providers and offline translation remain planned.
Branch: feature/math-solver-full-balanced
Base: audit/keyscribe-remediation
Product scope: Full mathematics coverage; Balanced APK footprint.

## 1. Target capability

- Arithmetic: exact fractions, decimals, ratios, percentages, powers, roots.
- Algebra: simplification, expansion, factorization, polynomial roots, systems of equations.
- Calculus: limits, derivatives, definite/indefinite integration, differential equations where supported.
- Linear algebra: vectors, matrices, determinants, inverses, rank, eigenvalues/eigenvectors.
- Trigonometry and analytic geometry.
- Numerical methods and graph-ready expressions.
- Handwriting path: ink capture -> recognition candidates -> user correction -> normalization -> CAS -> result/steps.

"Full" is the target capability set, not a guarantee that every symbolic problem has a closed-form solution. Unsupported, ambiguous, singular, or domain-sensitive inputs must produce explicit limitations.

## 2. Packaging policy: Balanced

- The default KeyScribe APK must work without MaxMath.
- MaxMath is an optional, user-supplied engine integration; it is not a mandatory dependency and its native runtime must not be bundled by default.
- Keep the offline solver interface provider-neutral: a validated local CAS is authoritative for supported math, Google ML Kit / Android on-device services handle only supported perception tasks, and Gemini BYOK remains a separate optional online assistant.
- Do not describe Google on-device services as a general math solver or a cloud backup. They may provide local OCR, barcode, or other explicitly supported on-device capabilities, but they do not replace a CAS.
- A user who only installed the standalone MaxMath APK cannot be assumed to have an integration API. Upstream declares its EngineService as android:exported=false, so another app cannot bind to it as a public service. No supported external IPC contract was identified.
- If a user only has the MaxMath APK, provide manual copy/paste handoff as a fallback. For direct offline integration, the user must provide the corresponding source/build outputs and comply with all upstream licenses; KeyScribe then builds a separately enabled optional provider.
- Do not copy the MaxMath app UI or repackage its complete APK as a dependency.

## 3. Optional MaxMath integration model

Three states must be visible in the UI:
1. Not configured: KeyScribe's own solver remains available; show a setup guide.
2. Configured and validated: enable MaxMath-backed operations supported by the verified engine build.
3. Invalid/incompatible: disable the provider and show a diagnostic without blocking KeyScribe.

Integration must use a narrow adapter boundary (MathSolverProvider) with explicit capability discovery, cancellation, execution timeout, input limits, structured result/error types, and no implicit network calls.

A direct app-to-app integration with a separately installed MaxMath APK is not supported by the upstream manifest at the time of this audit. Do not use package-name probing or private APIs as a substitute for a documented contract.

## 4. Candidate evaluation

| Candidate | Capabilities | License / distribution | Compatibility / footprint | Decision |
|---|---|---|---|---|
| MaxMath / GNU Maxima | Broad symbolic algebra, equations, matrices, calculus and plotting | MaxMath original code MIT, but its documented runtime closure includes GPL GNU Maxima and GPL-2.0 jlatexmath-android plus ECL, Chaquopy, Matplotlib, NumPy and others under their own terms. | Native engine build currently targets arm64-v8a; native toolchain and Python runtime create substantial setup/size cost. EngineService is non-exported. | Optional user-provided integration only; no default bundled runtime and no APK-to-APK IPC assumption. |
| Symja | Symbolic algebra, equations, calculus, linear algebra | Module-specific LGPL/GPL split; complete dependency closure must be audited. | Current upstream core Java 21 versus KeyScribe Java 11; Android D8/R8 and APK size unproven. | Separate compatibility spike only; not yet approved. |
| Custom Kotlin normalizer | Input normalization and validation only | Project-owned code | Small and compatible | Foundation only, not a CAS. |

## 5. Architecture

    Image / ink / typed input
          |
          v
    OCR / optional math-recognition candidates -> user correction
          |
          v
    MathInputNormalizer
          |
          v
    MathSolverProvider interface
       |              |                 |
       v              v                 v
    Local CAS      Optional          Optional online
                   MaxMath engine    Gemini BYOK
       |              |                 |
       +--------------+-----------------+
                      |
                      v
             Structured MathResult
                      |
                      v
            LaTeX / steps / warnings

The offline CAS is authoritative for supported deterministic operations. Google on-device recognition is a task-scoped input provider, not a solver. Gemini may explain or interpret ambiguous handwriting only after explicit user action; it must not silently replace deterministic results or run when Online AI is disabled.

## 6. Recognition language

ML Kit documents `id` as Indonesian Latin text recognition and `id-x-gesture` as gesture classification. KeyScribe's DigitalInkRecognitionModel is a text recognizer, so the default is `id`, not `id-x-gesture`. Do not silently fall back to English.

## 7. Phase plan

- Phase 1: technical audit, architecture, Indonesian recognition default, lexical normalizer and tests.
- Phase 2: provider-neutral adapter contract and bounded router implemented; next, validate a candidate engine's API/ABI, license closure, reproducible setup and runtime behavior. MaxMath feasibility remains blocked until source/build materials are supplied.
- Phase 3: implement a real built-in CAS capability provider and, only if approved, an optional external engine provider behind explicit configuration.
- Phase 4: integrate recognition correction flow and Math Studio/IME; add LaTeX rendering and explanation.
- Phase 5: add an offline translation model and scanner integration per `docs/SCANNER_IMPLEMENTATION_PLAN.md`; regression, physical-device, API/ABI, performance, memory, APK size and license verification; draft PR only after green CI.

See `docs/MATH_SOLVER_ADAPTER.md` for the implemented provider contract, routing limits, failure behavior, and MIT licensing boundary.

## 8. Acceptance criteria

- Base APK operates without MaxMath or network access for supported built-in operations.
- Optional MaxMath setup is user-initiated and reports prerequisites before building.
- No solver claims success for unparsed or ambiguous input.
- Exact rational results retained where possible; numerical approximations labelled.
- Domain restrictions and unsupported operations surfaced.
- Unit tests cover normalization, parser errors, arithmetic, algebra, calculus, matrices and provider failure modes.
- CI runs unit tests and APK assembly; device tests cover a supported physical Android device.
- Release notes, dependency inventory, third-party notices and measured APK size delta accompany the PR.
- Main remains unchanged until review and CI pass.
