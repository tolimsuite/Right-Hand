# High-throughput channel decision

Status: accepted, 2026-12-12.

## Context

The Java control plane and the Python AI plane exchange JSON over HTTP against
`contracts/openapi/apis_api_agent_v1.yaml`. Streaming agent runs already use SSE
(`run.delta` → `run.completed`), with deltas coalesced at 64 characters on the Python side.
Token-level deltas are the highest-frequency cross-plane traffic; JSON framing, SSE parsing
and per-event HTTP overhead dominate at that rate, and the same stream must be relayed across
Java instances.

## Decision

Adopt gRPC server-streaming with protobuf for the internal run-delta channel:

- `contracts/proto/right_hand/agent/v1/run_stream.proto` is the contract for that channel.
- The channel mirrors the frozen v1 SSE semantics. `run.delta` maps to
  `StreamRunResponse.delta` and `run.completed` maps to `StreamRunResponse.completed`; the
  completed payload is the same `RunResponse` shape, including the frozen `TaskStatus` state
  machine and the `Operation` envelope.
- Canonical lowercase UUID identifiers, the operation batch ordering rule and the checkpoint
  resume semantics stay unchanged; required-field rules remain enforced by the receiving side
  because proto3 cannot express the OpenAPI `required` lists.
- `options` and `Operation.params` keep arbitrary JSON payloads through
  `google.protobuf.Struct`; `FieldPrecondition.expected` keeps arbitrary JSON values through
  `google.protobuf.Value`.
- OpenAPI remains the source of truth for every request/response management API. The public
  client surface stays HTTP/SSE; only the internal Java↔Python transport changes.
- The internal token travels as call metadata (`x-right-hand-token`), preserving the current
  authentication model.

## Staging

1. Phase 1 (this change): the decision and the proto contract, plus `buf.yaml` for lint and
   breaking checks.
2. Phase 2: Python gRPC server behind a setting and Java client adoption, keeping HTTP/SSE as
   the fallback path.
3. Phase 3: retire the internal SSE consumption path once the gRPC channel has proven itself.
   The public SSE surface is unaffected in every phase.

## Tooling

`buf.yaml` configures `buf lint` (STANDARD) and `buf breaking` (FILE). No protobuf toolchain
(`buf`, `protoc`, `grpcio-tools`) is installed in the current development environment, so the
files here follow proto3 and buf STANDARD conventions but were not linted locally; code
generation configuration arrives with phase 2.
