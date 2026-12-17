# Web Rules

These rules apply to HTTP handlers in `right-hand-apps`.

## Handler Role

- A controller binds the request, validates it, calls an application service, and maps the
  result to a response. Do not branch on domain state, call a repository, open a transaction, or
  reference a persistence type in a handler.
- Keep transport framework annotations out of domain types. Controllers live in
  `com.righthand.server.endpoint`; transport request/response records and converters live in the
  server module.
- Use constructor injection and one application service per operation where practical.

## Requests and Responses

- Use dedicated immutable transport types (records) for request and response bodies. Do not
  accept or return untyped maps, entities, or domain types carrying persistence concerns.
- Transport types mirror the OpenAPI contract exactly (fields, nullability, constraints).
  Change the server types and regenerate the OpenAPI contract in the same change.
- Use camelCase JSON field names unless an external contract requires otherwise.
- Validate requests at the boundary with Jakarta Bean Validation and the framework's handler
  mapping. Do not write manual presence, length, or range checks in the controller; apply
  validation to nested objects and collection elements.
- Load and persist through domain services; do not add `try`/`catch` blocks in individual
  handlers. Errors are translated by `.agents/rules/error-handling.md`.
- Do not wrap a successful response in an envelope such as `{"data": ...}` or add a `success`
  flag. Return the representation directly. Do not set a failure status from a handler.

## Status Codes and Collections

- A create returns 201 with a Location header where the existing endpoint contract does so; a
  delete returns 204 with no body; reads and updates return 200 with the representation.
- Paged stored-resource collections use `PageResponse<T>` from
  `com.righthand.server.api.PageResponse` with `items`, `page`, `size`, and `total`; it wraps
  the service layer's `com.righthand.communal.page.PageResult`. Accept explicit page and size
  parameters, cap the size at the boundary, and return page metadata.
- Use paging for new large or growing stored-resource lists. Some existing small or
  management endpoints return plain lists; do not widen that pattern.
- For streaming and WebSocket endpoints follow `.agents/rules/architecture.md` and the
  established SSE/ticket patterns in `right-hand-realtime` and `right-hand-apps`.

## Operation IDs

- `OperationIdConfiguration` derives stable operation IDs from handler/method names unless an
  explicit `@Operation(operationId = "...")` is provided. Do not add auto-generated `_<number>`
  suffix IDs. Keep IDs unique and stable across the generated contract.
