# Web Rules

These rules apply to HTTP handlers in both stacks: Spring MVC controllers in
`right-hand-request` and FastAPI handlers in the Python base package.

## Handler Role

- A handler binds the request, validates it, calls one application service, and maps the result
  to a status code and response body. Nothing else belongs in it.
- Do not branch on business state, call a repository directly, open a transaction, or reference a
  persistence type in a handler.
- `right-hand-request` holds controllers and module assembly only; business logic lives in the
  core modules.
- Keep transport framework annotations out of domain types.
- Name handler types after their feature and keep them in the feature module.

## Request and Response Types

- Define request and response types as dedicated, immutable transport types: Java records or DTO
  classes on the Java side, Pydantic models on the Python side.
- Types that cross the Java ↔ Python boundary mirror `contracts/openapi/apis_api_agent_v1.json` exactly
  (fields, nullability, constraints). Do not invent parallel shapes; update the contract and
  both sides in the same change.
- Do not accept or return untyped maps, arbitrary objects, raw data trees, entities, or domain
  types that carry persistence concerns.
- Do not wrap a successful response in an envelope such as `{"data": ...}`.
- Validate the request at the boundary with the framework's standard validation and let the
  error handler map failures. Do not write manual presence, length, or range checks in the
  handler.
- Apply validation to nested objects and collection elements.
- Use camelCase field names in JSON bodies unless the external contract requires otherwise.

## Status Codes

- A create returns `201` with a `Location` header when it creates a stored resource. `POST
  /apis/right-hand.tolim.cn/v1/runs` executes a run and returns `200` with the result.
- A delete returns `204` with no body.
- A read or update returns `200` with the representation.
- Never return `200` with a `success` flag or an error field.
- Do not set a status code from the handler for a failure; the error handler owns it.

## Collections

- An endpoint that returns stored resources is paginated.
- Accept explicit page and size parameters, cap the size, and return page metadata in the
  response.
- Do not return a bare list from an endpoint that reads storage.

## Review

- For each changed handler, confirm it contains no branch on domain state, no repository call,
  and no persistence type.
- Confirm every response type is a dedicated transport type mirroring the committed contract,
  and every failure path returns the shared error envelope.
