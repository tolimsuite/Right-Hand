# Security Rules

Security is a product concern. These rules apply to every change, with extra scrutiny on code
that handles identity, credentials, secrets, or authorization decisions.

## Baseline

- Follow least privilege and deny by default. An authorization check must be explicit; absence of
  a rule must never grant access.
- Treat every external input as untrusted: validate shape and type at the boundary, and encode
  output for the context it enters (HTML, SQL, shell, URLs, logs).
- Prevent injection by construction: parameterized queries, safe template engines, argument
  arrays instead of shell string building, and no dynamic code evaluation on external input.
- Never trust client-supplied data for security decisions: roles, tenant identifiers, redirect
  targets, and identity claims must be verified server-side.
- Do not disable, bypass, or weaken an existing security control to make a test or a flow pass.
  If a browser-facing surface is added, treat CSRF, XSS, open redirects, and clickjacking as
  release blockers and use framework-standard protections.

## Current State

- BrainID is the identity provider. `right-hand-identity` maps verified OIDC ID Token claims and
  owns local roles, permissions, and policy checks; `right-hand-core` contains the OIDC login,
  session, and CSRF wiring. There is no bearer access-token authentication path. Resource-owning
  domains enforce ownership and workspace access.
- The allowlist in `SecurityConfiguration` is the only public route set; every other request is
  authenticated by default. Do not add a public path without a concrete protocol reason.
- Session-authenticated state-changing requests require the CSRF token; do not disable CSRF or
  weaken cookie, redirect, or token validation to make a test pass.
- Record permission-model changes in `AGENTS.md` in the same change.

## Secrets

- Never commit secrets, private keys, tokens, or credentials. Configuration holds placeholders;
  real values come from the environment or a secret manager.
- Never log secrets, tokens, passwords, session identifiers, or full request headers and bodies
  that may contain them.
- Do not hardcode fallback credentials or development backdoors in production code paths.

## Authorization and Audit

- Centralize authorization decisions; do not scatter ad hoc permission checks. Use the
  published identity/policy contracts for local roles and permissions.
- Deny on missing, malformed, or expired credentials; fail closed.
- Record authorization decisions that grant access to sensitive operations where an audit trail
  exists. Security-relevant lifecycles use the audit facility and must not contain credentials,
  full tokens, or unnecessary personal data.

## Review

- For every change, ask what an attacker controls and what the worst-case consequence is.
- Confirm new endpoints, jobs, and internal calls run under an explicit authorization decision.
- Confirm no secret, token, or personal data reaches logs or error responses.
