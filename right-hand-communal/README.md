# right-hand-communal

Holds thin cross-domain application contracts, shared value types, and base abstractions used by more than one backend module. Keep it small; move anything owned by one domain back into that domain. It also owns the Liquibase XML master changelog and versioned schema files under `src/main/resources/db/`.
