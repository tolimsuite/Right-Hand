# API Routing Rules

These rules apply to HTTP paths, WebSocket/SSE addresses, permission codes, callback URLs, and generated URLs.

## Existing Contracts

- Every HTTP API route uses the fixed prefix /apis/right-hand.tolim.cn/v1 from RightHandConstants.API_PATH before its route segment. Prefix class-level controller mappings with API_PATH, and update security rules, callbacks, WebSocket registrations, and URL builders to the same prefix. Do not repeat /api/ or right-hand- path segments after it, or add unrequested aliases to existing paths.
- Within the prefix, customer endpoints use /user/..., /public/..., /media/..., and /callback/...; management endpoints use their resource segment directly (for example /compute/node), along with /config/..., /system/..., and /monitor/.... Authentication is delegated to BrainID; do not add standalone routes for local login, registration, recharge, or invitation flows.
- Paths, permission codes, WebSocket/SSE addresses, and callback URLs are contracts. Before renaming or moving one, search controller annotations, URL-building strings, security configuration, callers, and permission data. Describe the migration impact in the change notes. The OpenAPI validator rejects paths outside the fixed prefix or with repeated /api/ or right-hand- segments.
- Where a brand appears in a URL, use the existing right-hand convention (for example /right-hand-config/...). Do not mix old brand forms or casing.

## Path Design

- Use lowercase, short path segments for new routes. Prefer nouns for resources and HTTP methods for operations. Do not mass-rewrite existing paths.
- Use query parameters for filtering, sorting, and pagination. Do not encode filter state into path segments.
- Keep identifiers opaque. Do not expose internal storage paths or secrets in URLs.

## Ownership

- Customer/public entry points belong in right-hand-consumer; management entry points in right-hand-mgt; shared business services in application-core. Do not add public endpoints in the wrong module.
- Paths that do not require login need explicit security review and registration as permitAll under the authentication rules. Do not expose them merely because a browser needs to call them first.
- Scheduled jobs, MQ consumers, and internal service calls are not public HTTP endpoints. Do not expose them as anonymous controllers for testing convenience.

## Documentation and Verification

- After changing a path, parameter, or HTTP method, regenerate and validate the OpenAPI contract and check permission configuration and callers.
- Do not edit the OpenAPI JSON without changing the controller, or vice versa.
