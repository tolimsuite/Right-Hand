# Authentication and Session Rules

These rules apply whenever code touches authentication, sessions, tokens, permissions, or
service-to-service credentials.

## Current Model

- BrainID is the sole identity provider for Right-Hand. Do not implement local login, password
  storage, registration, password recovery, verification-code login, or third-party login flows.
- `right-hand-identity` is the single boundary for BrainID OIDC integration, ID Token principal
  mapping, local user profiles, roles, permissions, and authorization policy checks.
- Authentication is exclusively interactive OpenID Connect Authorization Code login through
  Spring Security's OAuth2/OIDC Client. There is no Spring Security resource server, no bearer
  JWT access-token authentication, and no local credential flow. Do not decode, validate, or
  accept BrainID access tokens for Right-Hand API calls.
- Login starts at `/oauth2/authorization/brainid` and returns to
  `/login/oauth2/code/brainid`. `BRAINID_ISSUER_URI` is the application-scoped OIDC issuer
  published by BrainID (including its app code). The configured redirect URI must exactly match
  the BrainID client registration.
- Spring Security discovers the provider endpoints and sends `state`, `nonce`, and PKCE (`S256`).
  The configured scopes must include `openid`. The callback validates the ID Token (signature,
  issuer, audience, expiry, and nonce) with the framework OIDC client, then uses the verified ID
  Token claims as the only identity source for login. Do not trust email, phone, display name, or
  a client-supplied user id for identity mapping.
- `right-hand-core` owns `SecurityConfiguration`, OIDC login session, and CSRF wiring. The filter
  chain is authenticated by default; only its explicit allowlist and the two OIDC login endpoints
  are public. Resource-owning domains enforce ownership and workspace access.
- On successful login, Spring Security stores the authenticated `LocalOidcUser` in a
  server-side `HttpSession`; business APIs authenticate with the session cookie, not with a
  bearer token. Use the framework session and CSRF mechanisms. The session cookie is HttpOnly and
  SameSite=Lax. Successful login currently redirects to the versioned `/identity/me` endpoint.
- CSRF protection is enabled using `CookieCsrfTokenRepository` with a readable `XSRF-TOKEN`
  cookie. State-changing requests must send its value in `X-XSRF-TOKEN`. `CsrfCookieFilter`
  ensures the token cookie is written. Do not disable CSRF. Unauthenticated API requests return
  the 401 error envelope; authenticated authorization or CSRF failures return 403.
- New local users receive the seeded `USER` role; configured bootstrap mgt subjects receive
  `MGT`. Local permissions and the derived `usertype:admin` authority become authorities on the
  authenticated OIDC principal. Never trust roles or permissions supplied only by the client.
- BrainID emits a `user_type` claim in its ID Token with the protocol values `user` and `admin`.
  Read the claim from the verified ID Token, normalize it, persist it on the local user, and
  expose the camel-case API field `userType` from `/identity/me` and `/mgt/users`. These external
  values are not management-module naming. `user_type=admin` is the gate for the management
  backend: `SecurityConfiguration` requires the derived `usertype:admin` authority for `/mgt/**`
  and `/assistant/mgt/**`, and admin principals also receive the effective `MGT` role permissions
  for the login (without persisting a role assignment) and count as `isMgt()` for ownership
  checks. `user_type=user` is denied those routes even if local MGT permissions exist. Other
  endpoints continue to authorize with local roles and permissions.
- BrainID's ID Token subject is its user id. Resolve local users by `(issuer, subject)`; the
  `(issuer, username)` fallback is retained only to link legacy local records created by an older
  access-token integration. Never rely on username alone for authorization and never trust a
  client-supplied identifier.

## Implementation Requirements

- Use the approved Spring Security OAuth2 Client stack (`oauth2Login`, the OIDC token endpoint
  client, and `OidcIdTokenDecoderFactory` for ID Token validation). Do not hand-roll JWT
  validation, nonce checking, state persistence, session, cookie, or CSRF mechanisms, and do not
  add a second authentication framework or a resource-server path.
- Configure the BrainID issuer, client id, client secret, redirect URI, and scopes through
  environment/configuration properties (`right-hand.identity.*` in `application.yml`). Never
  commit credentials or real environment values. A model provider's access token is unrelated to
  Right-Hand user authentication.
- Register the callback and redirect target with BrainID and validate them against configuration;
  never echo an unvalidated target back to the client.
- Do not read or write BrainID databases, tables, Redis keys, or sessions directly. Integrate only
  through its supported OIDC protocol and API contracts.
- BrainID authenticates the principal; it does not replace Right-Hand authorization.
  `right-hand-identity` owns local roles, permissions, and policy checks. Register authorization
  at the transport boundary with framework-standard checks and make role/permission decisions
  from the project's own model.
- The application-side HTTP session is the approved login state for this backend. Do not add a
  second session store, cache, or service-to-service credential flow. If the mechanism changes,
  record the decision in `AGENTS.md` and update these rules in the same change.
- Keep all Spring Security artifacts aligned to the single Spring Boot version in
  `gradle/libs.versions.toml`.

## Review

- Confirm no resource-server or bearer access-token authentication path remains.
- Confirm protected routes remain authenticated by default and new public paths are explicit.
- Confirm CSRF is enabled for session-authenticated writes and redirects, cookies, and secrets
  are configuration-backed and not logged.
