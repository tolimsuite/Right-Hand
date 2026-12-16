# right-hand-identity

Owns the BrainID identity integration and Right-Hand's local authorization model.

It is the single boundary for BrainID OIDC/OAuth2 client configuration, token verification, and mapping a verified issuer and subject to a local principal. It also owns local user profiles, application roles, permissions, and authorization policy checks. It is not a local login or credential system: BrainID authenticates the user, and this module never stores passwords or implements registration, verification-code login, password recovery, or third-party login flows.

Resource-scoped membership data remains with its owning domain and uses these identity and policy contracts.
