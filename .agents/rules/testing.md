# Testing Rules

These rules apply to tests and pre-handoff verification.

## Coverage

- Add or update tests for behavior changes. Fixes should include a regression test that demonstrates the defect whenever practical.
- Do not delete, skip, or weaken assertions to make the build pass. If reliable testing is not possible, state why and the residual risk in the handoff.
- Currently only right-hand-support has test sources (JUnit 5, five classes and 15 tests now). Other modules are NO-SOURCE; that does not mean their behavior is tested.
- After changing Skill resources, update manifest digests. After changing OpenAPI inputs, regenerate the contract and run validation; do not hand-edit the generated JSON as a substitute for testing.

## Test Design

- Place tests under the corresponding module's src/test/java and name them after the class or behavior under test. Use JUnit 5 and the available Spring Boot Starter Test assertion facilities.
- Keep unit tests deterministic and isolated: do not depend on real network calls, shared mutable files, execution order, wall-clock time, or sleep. Use controllable clocks, condition waiting, or suitable test utilities for async cases.
- Use integration tests only when the behavior under test genuinely depends on real infrastructure semantics. Do not disable security or validation checks just to make tests pass.
- Assert specific values or errors. Do not use a not-null check as the only outcome assertion.

## Verification

- Full verification command, run for every change before handoff:

    ./gradlew clean build --rerun-tasks --warning-mode all --console=plain

It compiles every module, runs available tests, validates api-docs, and packages artifacts.
- Focused tests such as ./gradlew :right-hand-support:test are useful during development but do not replace the full command.
- If verification cannot run, report the specific reason and what was skipped. Never report an unexecuted test as passing.
- If the build has deprecation warnings but no errors, state the warnings accurately; do not treat them as new guarantees.
