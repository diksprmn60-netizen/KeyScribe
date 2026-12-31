# Math Solver Provider Adapter

Status: Adapter contract implemented; no computation engine is bundled or enabled yet.

## Purpose

The adapter separates KeyScribe's input/UI flow from any particular computer-algebra system (CAS). It lets the app compile and run without MaxMath, Maxima, a network connection, or a user-supplied binary.

Source:
- `app/src/main/java/com/example/math/MathSolverProvider.kt`
- `app/src/main/java/com/example/math/MathSolverRouter.kt`
- `app/src/test/java/com/example/math/MathSolverRouterTest.kt`

## Contract

`MathSolverProvider` exposes provider identity, display name, explicit capabilities, asynchronous runtime availability validation, and a suspendable solve operation.

Requests are bounded to 512 expression characters, 16 variables, and 16 assumptions. Results carry plain text, optional LaTeX, steps, warnings, exactness metadata, and provider identity. The router validates provider identity and applies a configurable execution timeout (100 ms to 120 seconds; default 10 seconds).

The router does not parse or solve mathematics itself, create dummy successful results, make network requests, silently fall back to Gemini/another online service, or infer capabilities not declared by a provider. Unsupported operations fail explicitly. Provider availability failures are reported instead of blocking KeyScribe.

## MaxMath integration boundary

No concrete MaxMath implementation is included because the user does not yet have its APK or source repository, and the upstream standalone APK does not expose a documented public IPC contract. The future integration must implement `MathSolverProvider` only after the exact source/build artifacts, runtime contract, ABI, provenance, and license closure have been verified.

Do not assume that an APK can be used as a library. Do not extract/repackage third-party binaries without rights. If the only available deliverable remains a standalone APK, the supported fallback is a user-initiated copy/paste handoff, not direct service binding.

A future MaxMath provider must:
1. declare only capabilities confirmed by engine tests;
2. validate required runtime files and SHA-256 hashes;
3. validate Android API level and ABI before activation;
4. enforce execution timeout, cancellation, memory and input bounds;
5. return structured errors and never claim success on parse failure;
6. expose third-party notices and exact version/commit metadata;
7. remain optional so a missing/incompatible engine cannot break KeyScribe.

## Licensing decision

The project owner has selected MIT as the intended license for original KeyScribe code. The repository-level `LICENSE` file and copyright-holder line still need to be finalized before making the license claim public.

MIT for KeyScribe's original code does not relicense MaxMath's third-party dependencies. MaxMath's original code is MIT according to its upstream repository, but its documented runtime closure includes GNU Maxima under GPL and other components under separate licenses. Do not bundle the complete MaxMath/Maxima runtime into a MIT-distributed KeyScribe APK unless a component-by-component compatibility and distribution review approves that exact design.

Preferred first integration gate: evaluate a permissively licensed, Android-compatible CAS or implement narrowly scoped Kotlin operations behind this adapter. A GPL-based engine can only be considered after a deliberate distribution/licensing decision, not by treating it as MIT.

## Current limitations

- Adapter and routing contract only; there is no built-in CAS implementation.
- No MaxMath source or binary is present.
- No direct APK-to-APK IPC is implemented.
- No Math Solver UI is wired to the router yet.
- The router's timeout is a coroutine boundary; a provider must also terminate its underlying native process when cancellation occurs.
