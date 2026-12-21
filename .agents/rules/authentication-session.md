# Authentication and Session Rules

These rules apply to sign-in, session, usertype, and public endpoint changes.

## BrainID Sign-in

- Authentication is delegated to BrainID through OIDC. Unauthenticated users are redirected to BrainID to sign in and returned to RightHand through the configured callback.
- RightHand does not own passwords or a local credential store. Do not add local registration, password login, third-party social login, real-name verification, an account-security center, or personal profile modules.
- Do not add department, post, or dictionary modules.
- Use usertype to distinguish ordinary users from administrators. Do not invent a parallel administrator classification.
- RightHand is an internal enterprise system. Recharge and invitation/referral features are out of scope; do not add or reintroduce them.

## Callback and Session Safety

- Preserve OIDC state or nonce validation, signature verification, redirect URI checks, and open-redirect protection. Never accept an arbitrary post-login target.
- Do not log authorization codes, tickets, tokens, cookies, or secrets. Follow .agents/rules/logging.md.
- Do not create a parallel local login or session mechanism alongside the BrainID integration.
- Keep CSRF, CORS, TLS, and session/token protections intact; do not weaken them to make a flow pass.
- Adding or changing a public endpoint is a security change. Explain it explicitly and update SecurityConfig, anonymous-access configuration, and relevant documentation.
- Use usertype for the user/administrator access distinction; do not trust a client-provided usertype or user ID.

## Review

- Confirm local registration/password login, third-party social sign-in, real-name verification, account-security/profile, department/post/dictionary, recharge, or invitation features were not added or restored.
- Confirm OIDC callback state, signature, and redirect checks remain intact and no secrets are logged.
- Confirm protected routes have explicit authorization decisions and public routes are registered with a reason.
