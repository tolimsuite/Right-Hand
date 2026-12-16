# right-hand-core

Shared Spring infrastructure and generic security wiring for the backend, including HTTP, persistence, cache, request context, and the security filter-chain plumbing.

It must not depend on business domain modules. right-hand-identity owns the BrainID OIDC/OAuth2 integration and local authorization model; this module must not host a local credential or account system.
