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
- Treat cross-site request forgery, cross-site scripting, open redirects, and clickjacking as
  release blockers once a browser-facing surface exists; use the framework's standard protections
  instead of custom schemes.
- Do not disable, bypass, or weaken an existing security control to make a test or a flow pass.

## Current State

- `right-hand-portal` and `right-hand-mgt` authenticate through BrainID OIDC; the Java ↔ Python
  hop uses the internal token (`X-Right-Hand-Token`). Anonymous access is limited to health,
  documentation, share-token-bound asset reads and GET share pages; write surfaces use CSRF
  tokens and rate limits. Do not invent a parallel login or token mechanism. Right-Hand permissions
  come from its own single-enterprise RBAC model; a new service joins the same OIDC clients and
  declares explicit permission checks.

## Secrets

- Never commit secrets, private keys, tokens, or credentials. Configuration holds placeholders;
  real values come from the environment or a secret manager. The datasource placeholder in
  `right-hand-app` follows this rule.
- Never log secrets, tokens, passwords, session identifiers, or full request headers and bodies
  that may contain them.
- Do not hardcode fallback credentials or development backdoors in production code paths.

## Authorization

- Centralize authorization decisions; do not scatter ad hoc permission checks.
- Deny on missing, malformed, or expired credentials; fail closed.
- Record authorization decisions that grant access to sensitive operations.

## Audit

- Log task lifecycles, operation applications, and billing events with a stable event code and
  the acting principal once identities exist.
- Audit logs must not contain credentials, full tokens, or unnecessary personal data.

## Review

- For every change, ask what an attacker controls and what the worst-case consequence is.
- Confirm new endpoints, jobs, and internal calls run under an explicit authorization decision
  once authentication exists.
- Confirm no secret, token, or personal data reaches logs or error responses.
