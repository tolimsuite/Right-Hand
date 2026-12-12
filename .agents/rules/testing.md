# Testing Rules

These rules apply to all test changes.

## Required Coverage

- Add or update tests for every behavior change. A bug fix must include a regression test that
  demonstrates the failure.
- Do not weaken, delete, or skip a test merely to make a build pass.
- Treat smoke tests and context-loading tests as wiring checks, not as coverage for application
  behavior.
- Cover the failure paths of boundaries: invalid input, missing resources, conflicts, canvas
  version mismatches, and permission denials.

## Stacks and Commands

- Java: JUnit through the Spring Boot test starters. `./gradlew build` compiles every module and
  runs every Java test.
- Python: stdlib `unittest`, discovered per member from its `tests` package. Memory member:
  `PYTHONPATH=right-hand-core/right-hand-core-memory/src python3 -m unittest discover -s right-hand-core/right-hand-core-memory -p "test_*.py"`.
  Record a member's command here when its suite lands; do not claim Python test results otherwise.
- Contract: changes to `contracts/openapi/apis_api_agent_v1.json` must keep
  `npx --yes @redocly/cli lint contracts/openapi/apis_api_agent_v1.json` green and update the Pydantic
  mirror in `right-hand-core-base/src/contracts/agent_api.py` in the same change.

## Test Design

- Mirror the production module structure in the test tree and name test files after the unit
  under test.
- Name tests after the behavior and condition, not after the implementation.
- Prefer a plain unit test when the unit can be isolated. Use integration tests when the subject
  is wiring, persistence, or protocol behavior.
- Use the project's established test framework and assertion library; keep one style across the
  suite.
- Keep tests deterministic and independent. Do not depend on execution order, wall-clock time,
  shared mutable files, or a live network.
- Do not use sleep-based waiting. Use the project's async test facilities or await observable
  conditions.
- Integration tests run against real dependencies (for example PostgreSQL) when only that
  dependency provides the semantics under test; do not substitute an in-memory fake for behavior
  the production system defines.
- Tests must not weaken security controls: do not disable TLS verification, CSRF protection, or
  authorization checks to make a test pass.

## Assertions

- Assert observable behavior instead of private implementation details.
- Test one logical behavior per test. Multiple assertions are allowed when they describe that
  behavior.
- Assert the specific value or error. Do not use a bare not-null assertion as the only outcome
  check.

## Verification

- Run the commands documented in `AGENTS.md` before handing off changes: `./gradlew build`, the
  contract lint, plus Python tests once configured. A focused subset is useful during development
  but does not replace the full suite.
- The verification must pass for the whole repository, not only the modules touched by the
  change.
- Report any check that could not run and why. Never present an unexecuted check as passing.

## Task Completion

- After every completed change, run the documented full verification before reporting the task
  as done. Skip it only when the user explicitly waives testing for that task.
- Report the commands that were run and their results. If a command cannot run, say why, and do
  not report the task as complete.
