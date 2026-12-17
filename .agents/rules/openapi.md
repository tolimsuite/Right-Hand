# OpenAPI Contract Rules

The generated OpenAPI 3.0 contract is a committed API artifact. Keep it in sync with the server
and do not hand-edit it.

## Sources and Tasks

- Contract: `api-docs/openapi/v3_0/apis_api_<version>.json`. `<version>` and `info.version` come
  from the root `VERSIONS` file through the Gradle project version.
- Server fragment: `right-hand-apps/build/api-docs/server.json`, produced by
  `:right-hand-apps:generateOpenApiDocs`. That task runs the `api-docs`-tagged
  `ApiDocsGenerationTest`; the tag is excluded from the normal `:right-hand-apps:test` task.
- Merge and validate: `:api-docs:generateOpenApiDocs` merges the fragment and rewrites the
  committed contract. `:api-docs:validateOpenApiDocs` checks it. `:api-docs:check` and
  `:api-docs:assemble` depend on validation, so `./gradlew build` includes validation.
- `OpenApiDocumentMerger` and `OpenApiDocumentValidator` are the only contract merge/validation
  implementations. Do not add a parallel generator or a second source of truth.
- The API prefix is `/apis/right-hand.tolim.cn/{version}`. `com.righthand.support.ApiPaths.API_PATH`
  builds it from the Gradle-generated `Version.VERSION`, and the `apiPrefix` variable in
  `api-docs/build.gradle` builds it from the same Gradle project version (`VERSIONS`). Both are
  derived inputs, not independent hardcoded versions: a version bump changes the API path, the
  contract filename, and the validator input together. Do not introduce another literal prefix.

## Workflow

- After changing a controller, request/response type, validation rule, route, or API annotation,
  run `./gradlew :api-docs:generateOpenApiDocs`, review the contract diff, and commit the updated
  contract with the code.
- Run `./gradlew :api-docs:validateOpenApiDocs` after generation and before handing off API
  changes. A normal `./gradlew build` must also pass.
- Do not edit files under `api-docs/openapi/` by hand; change server code or the merge/validate
  code and regenerate.
- Do not add endpoints, parameters, or schemas directly to the checked-in JSON as a shortcut.

## Contract Invariants

`OpenApiDocumentValidator` and the merge code enforce these; keep generated output compliant:

- `openapi` is 3.0.x; `info.title` is `Right-Hand`; `info.version` matches `VERSIONS`.
- Every published path is under `/apis/right-hand.tolim.cn/<version>/...` or the explicit
  `/.well-known/...` exemption. Do not publish a duplicated versioned prefix or operational paths
  such as `/actuator`, `/error`, `/swagger-ui`, or `/v3/api-docs` in the contract.
- Every operation has one unique `operationId` and at least one response. Do not rely on
  auto-generated numeric suffix IDs such as `foo_2`; `OperationIdConfiguration` provides stable
  IDs from handler/method names or explicit `@Operation(operationId = "...")` values.
- Every path parameter is declared, required, and has no duplicates. Operation tags must not be
  blank.
- All `$ref` schema references resolve and every schema is referenced. Do not leave orphaned or
  conflicting schema definitions.
- Preserve `servers`, tags, security schemes, and component schemas as produced by the merge;
  keep security-scheme definitions identical across fragments.
- The springdoc generation profile uses OpenAPI 3.0 output and is intentionally separated from
  the normal test task. Do not rely on the normal test task to refresh the contract.
