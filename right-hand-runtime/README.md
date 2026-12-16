# right-hand-runtime

Owns the versioned runtime agent model and the generic runtime execution surface. It depends on the
model catalog for text-provider resolution, on right-hand-skill for skill references, on
right-hand-realtime for run event delivery and on right-hand-sandbox for sandboxed agent execution.

## Capabilities

- Versioned runtime agents: create/list/detail/identity edit/status/remove/restore, draft
  detail/save/validate/discard/publish, version list/detail/activate, builtin skill dependency
  preparation, module bindings and impact preview/retire.
- Model, skill and tool option lists derived from the catalog and skill services.
- Generic runtime: test grants, catalog groups/members/models, invoke, run detail/cancel/history,
  input response, persisted run events and SSE event streams, delegated run aliases, and creator
  authoring for skills and agents.
- Persistence: rh_runtime_agent, rh_runtime_agent_draft, rh_runtime_agent_version,
  rh_runtime_agent_skill_binding, rh_runtime_agent_tool_binding, rh_runtime_module_binding,
  rh_runtime_test_grant, rh_runtime_run, rh_runtime_run_event and
  rh_runtime_model_retirement.
- Permissions: existing skill permissions plus runtime:read, runtime:execute and runtime:manage.
  The creator surface reuses skill:execute and runtime:execute as appropriate.

## Sandbox agent loop

When `right-hand.sandbox.enabled` is true, an AGENT run creates a Tencent Cloud Agent Sandbox
session linked by `runtimeRunId` and loops over text-provider JSON plans until a final answer or a
limit is reached. Each reply is one JSON object, optionally fenced:

- `{"type":"tool","tool":"<name>","arguments":{...}}` calls one of `sandbox_run_code`,
  `sandbox_run_command`, `sandbox_write_file` or `sandbox_read_file`.
- `{"type":"final","content":"..."}` finishes the run.

The loop passes the system prompt with tool schemas, the user prompt and inputs, previous assistant
replies and JSON tool results back to the same text provider. Tool argument errors, unknown tools
and sandbox `DomainException` failures are returned to the model as tool results and still consume
a tool call. `maxTurns` and `maxToolCalls` default to 5 and are capped at 20; `maxRepairAttempts`
defaults to 1 for invalid plans. Failures use `RUNTIME_AGENT_MAX_STEPS_EXCEEDED`,
`RUNTIME_AGENT_MAX_TOOL_CALLS_EXCEEDED`, `RUNTIME_AGENT_INVALID_PLAN`,
`RUNTIME_AGENT_EMPTY_OUTPUT` or `RUNTIME_AGENT_OUTPUT_TOO_LONG`.

Run events record `sandbox.created` (session id and template), `tool.called` and a compact
`tool.result` status/summary before the existing terminal event. The sandbox session is terminated
in a finally block after the run reaches a terminal state; cleanup failures are logged at WARN and
do not change the run result. `GET /api/v1/runtime/runs/{runId}/sandbox-sessions` (`runtime:read`,
owner or admin) lists the sessions linked to a run. When sandbox is disabled, an AGENT run keeps
the original single text-provider turn and creates no sandbox session.

## Current limits

- With sandbox enabled, runtime execution only exposes the four sandbox tools; bound skills and
  other tool bindings are validated and recorded but are not executed by the loop. With sandbox
  disabled an AGENT run still performs a single text-provider turn.
- Runtime runs do not create billing holds; runtime execution is not charged.
- Model retirement is recorded in runtime-scoped state (rh_runtime_model_retirement) and filters
  runtime options; it does not modify the shared model lifecycle.
- Builtin skill preparation creates a skill identity and draft, not a published version.
- Skill runtime events are emitted by the new runtime invoke path; legacy
  /api/v1/skill-versions/{id}/runs calls keep their original synchronous contract.
