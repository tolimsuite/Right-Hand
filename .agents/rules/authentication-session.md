# Authentication and Session Rules

These rules apply whenever code touches authentication, sessions, tokens, permissions, or
service-to-service credentials.

## Current State

- `right-hand-portal` and `right-hand-mgt` authenticate users through BrainID's OIDC provider
  (authorization code + Spring Session); the Java ↔ Python hop stays internal. The OIDC clients
  are configured per service (`RIGHT_HAND_AUTH_BASE_URL`, `RIGHT_HAND_PORTAL_CLIENT_*`,
  `RIGHT_HAND_MGT_CLIENT_*`); never hardcode client secrets. Right-Hand authorization is its own
  single-enterprise RBAC model (`users`, `roles`, `permissions`, ADMIN/USER seeds); first login
  provisions a local user and mgt requires `mgt.access`. Do not treat BrainID claims as
  Right-Hand permissions.

## Framework Ownership

- When authentication lands, use one approved framework for login state, session and token
  lifecycle, permission checks, and any SSO flows. Do not hand-roll parallel session, cookie, or
  token mechanisms.
- Keep every artifact of that framework on the same version, declared once in the single
  dependency management location.

## Sessions and Tokens

- Configure token name, timeout, activity timeout, concurrency policy, and token style through
  configuration; do not scatter these values as constants in code.
- Persist sessions through the framework's server-side store abstraction; local runs and tests
  may use an in-memory implementation.
- Do not put long-lived personal data in session values or token payloads; store identifiers and
  resolve details server-side.
- Logout and kick-out must revoke server-side state, not only clear the client cookie.

## Authorization

- Register one interceptor, filter, or equivalent at the transport boundary for route-level
  rules, and use the framework's authorization annotations or checks on handlers.
- Permission and role data comes from the project's own authorization model; never trust
  authorization claims supplied by clients.
- Deny by default: a protected route must carry an explicit check.

## Service-to-Service

- Every Java ↔ Python call carries an explicit credential decision: `HttpAgentGateway` and
  `HttpMemoryKernelGateway` send `X-Right-Hand-Token`, and the Python ASGI middleware rejects
  unauthenticated `/apis/**` calls when `RIGHT_HAND_INTERNAL_TOKEN` is configured. Never trust
  client-supplied identity, role, or tenant claims forwarded across the hop.
- All redirect, callback, and logout targets are validated against configuration or an
  allowlist; never echo an unvalidated target back to the client.

## Review

- Confirm no parallel token, session, or credential mechanism was introduced.
- Confirm protected routes carry an explicit authorization check.
- Confirm session storage and timeouts are configuration, not code paths.
