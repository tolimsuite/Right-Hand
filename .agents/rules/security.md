# Security Rules

Security is a product requirement. These rules apply to every change, with extra scrutiny for identity, tokens, permissions, keys, and external input.

## Baseline

- Deny by default and apply least privilege. Protected endpoints need an explicit authentication and authorization decision.
- Treat all external input as untrusted. Validate type and shape at the boundary, and encode output for its destination context: SQL, HTML, shell, URL, logs.
- Use parameterized SQL (MyBatis #{} bindings or parameterized JdbcTemplate). Never concatenate external input into SQL, commands, or dynamic code.
- Never trust client-supplied roles, usertype, user IDs, tenant IDs, permissions, or redirect targets. Verify them server-side.
- Do not disable or weaken CSRF, CORS, TLS, authentication, or encryption checks to make tests or workflows pass. Any security relaxation needs an explicit reason and review.
- Never commit credentials, tokens, private keys, captcha answers, or sensitive personal data. Do not write them to logs, error responses, or build artifacts.

## Authentication and Authorization

- Authentication is delegated to BrainID through OIDC redirects. Do not add a parallel password, QR-code, or other local sign-in mechanism.
- Use usertype to distinguish ordinary users from administrators. Do not trust a client-provided usertype.
- Use the existing @PreAuthorize and @ss.hasPermi pattern for protected routes. Permission codes must match repository naming conventions.
- New public paths require security review and must be registered explicitly in SecurityConfig or the existing anonymous-access configuration. Do not open access accidentally through broad wildcard patterns.
- Do not bypass rate limiting or replay protection on BrainID sign-in callbacks or similar authentication endpoints.
- See .agents/rules/authentication-session.md for details.

## Inputs, Files, and Integrations

- Validate size, type, and path for uploads and downloads. Prevent path traversal and arbitrary file reads. Only content intended to be public belongs in public static directories.
- Reuse existing adapters for third-party SDK and HTTP calls. Set explicit timeouts and retry limits. Do not treat external responses as trusted local data.
- Use the existing integration and cryptography facilities for callbacks, signatures, encryption, and decryption. Do not implement weak algorithms yourself.
- Do not add new security libraries that duplicate existing facilities.

## Review

- For every change, ask what an attacker controls and what the worst-case impact is.
- Confirm every new endpoint, job, and internal call has an explicit authorization decision or a documented reason it cannot be reached by an attacker.
- Confirm no secret, token, or sensitive personal data reaches logs, exception messages, or responses.
