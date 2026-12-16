# Authentication and Session Rules

These rules apply whenever code touches authentication, sessions, tokens, permissions, or
service-to-service credentials.

## Current State

- BrainID is the sole identity provider for Right-Hand. Do not implement a local login system,
  password storage, registration, password recovery, verification-code login, or third-party
  login flows.
- Right-Hand backend authentication is implemented as a stateless OAuth2 resource server:
  `right-hand-identity` validates BrainID access tokens against the configured issuer, JWKS URI,
  and audience and maps `iss` + `sub` to a local user. There is no application-side HTTP session.
  Record any change to this token or session model in `AGENTS.md` in the same change.
- `right-hand-identity` is the single backend boundary for BrainID OIDC/OAuth2 integration and
  Right-Hand's local user profiles, roles, permissions, and authorization policy checks. It is
  not a local login or credential system.
- Do not infer the previous system's auth design from git history.

## BrainID Identity Provider

- Treat BrainID as the source of truth for authentication identities. Map an authenticated
  principal by the verified issuer and subject claim, not by mutable email, phone, display name,
  or a client-supplied user identifier.
- Use BrainID's standard OIDC/OAuth2 endpoints and metadata. Browser sign-in uses the
  authorization-code flow with PKCE. Backend resource-server or BFF token validation must check
  issuer, audience, signature, and time claims against BrainID discovery/JWKS using the approved
  framework rather than hand-rolled validation.
- Configure the BrainID issuer, client ID, callback URLs, scopes, and credentials through
  environment or secret configuration. Never commit them. Register callbacks, redirects, and
  logout targets with BrainID and validate them against an allowlist.
- Do not read or write BrainID databases, tables, Redis keys, or sessions directly. Integrate
  only through BrainID's supported protocol and API contracts.
- BrainID authenticates the principal; it does not replace Right-Hand application authorization.
  `right-hand-identity` owns local roles, permissions, and policy checks; resource-owning modules
  own resource-scoped membership and call these contracts. Never trust roles or permissions
  supplied only by the client.
- If the chosen integration keeps an application-side session after OIDC sign-in, let the
  approved framework manage it, store only minimal identifiers, and keep session lifetime and
  revocation policy in configuration. Do not add a separate password or credential store.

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
