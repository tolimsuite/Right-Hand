# Authentication and Session Rules

These rules apply whenever code touches authentication, sessions, tokens, permissions, or
service-to-service credentials.

## Current State

- No authentication implementation exists. Record the chosen identity provider, session model,
  and authorization model in `AGENTS.md` before or in the same change that introduces them.
- Do not infer the previous system's auth design from git history.

## Framework Ownership

- Use one approved framework for login state, session and token lifecycle, permission checks,
  and any single sign-on flows. Do not hand-roll parallel session, cookie, or token mechanisms.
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

- Every internal service-to-service call carries an explicit credential decision, recorded in
  `AGENTS.md` when the hop is introduced. Never trust client-supplied identity, role, or tenant
  claims forwarded across the hop.
- All redirect, callback, and logout targets are validated against configuration or an
  allowlist; never echo an unvalidated target back to the client.

## Review

- Confirm no parallel token, session, or credential mechanism was introduced.
- Confirm protected routes carry an explicit authorization check.
- Confirm session storage and timeouts are configuration, not code paths.
