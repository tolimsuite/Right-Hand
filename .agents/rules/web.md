# Web Rules

These rules apply to HTTP/WebSocket/SSE endpoints, their request and response types, and their controller mappings.

## Handler Role

- Entry modules are right-hand-consumer (customer/public endpoints) and right-hand-mgt (management endpoints).
- A controller binds request parameters, triggers Bean Validation, calls a service, and maps the result to the project's existing response type. Do not put business branches, mapper calls, transactions, or complex data assembly in controllers.
- Put reusable business logic in right-hand-application-core services. Respect the module dependency direction in AGENTS.md.
- Protocol adapters (WebSocket, SSE, file upload/download) may stay in consumer. Do not leak protocol details into domain entities.

## Request and Response Types

- Prefer dedicated DTOs for new request and response models. Do not use untyped maps, raw Object, or persistence entities as new public API models. Do not mass-rewrite historic response shapes for style consistency.
- Use Jakarta Bean Validation annotations such as @NotBlank and @Size with @Valid/@Validated. Validate nested objects and collection elements.
- JSON fields default to camelCase. Follow the external protocol when it requires another convention.
- The main response envelopes are AjaxResult (code/msg/data) and TableDataInfo. Files, SSE, XML callbacks, and third-party APIs use ResponseEntity, SseEmitter, or strings as already implemented. Do not globally replace the envelope style or switch to Problem Details without an approved contract change.
- Use the existing ServiceException/GlobalExceptionHandler machinery for errors. Do not add a hand-written try/catch in every controller.

## Status Codes and Content Types

- Most existing endpoints return HTTP 200 with a business code in AjaxResult. That is the current contract. New endpoints follow the conventions of their module; do not mass-change existing status semantics.
- New file downloads must set an explicit Content-Type, file name, and cache headers. New uploads must reuse existing storage/OSS/local file services and enforce size and type limits.
- SSE and streaming endpoints need the correct produces value and must release resources on cancel or close.
- Do not replace a proper error response with a success status and boolean flag, unless it follows the module's existing AjaxResult convention.

## API Documentation

- After changing paths, parameters, DTOs, validation, @Operation, or @Tag, run ./gradlew :api-docs:generateOpenApiDocs and commit the updated contract.
- Do not hand-edit generated JSON under api-docs/openapi.

## Review

Confirm controllers contain no business branches, direct mapper calls, or transactions. Confirm boundary validation and response shapes match the module's existing conventions. Confirm authorization, permission codes, and public paths follow the security rules.
