# Code Style Rules

These rules apply to all source code in the repository. Also follow the root AGENTS.md.

## Structure

- Organize code by feature and follow the existing layers. Do not create empty modules, packages, or directories.
- Controllers handle protocol binding, validation, and service calls only. Business branches, mapper calls, and transaction boundaries belong in application-core services.
- Cross-module reuse must follow the dependency direction in AGENTS.md. Do not introduce lower-layer dependencies into upper-layer business types.
- Extract shared utilities only after a second real use, and place them in the appropriate support or communal package.
- Do not change formatting, naming, or implementation unrelated to the current task.

## Naming

- Use RightHand as the English brand. Select the case style that fits the context: RightHand, rightHand, right-hand, right_hand, or RIGHT_HAND.
- Use 右手 AI as the Chinese brand name. Do not restore the previous brand name in Chinese copy.
- Use intention-revealing English identifiers. Existing Chinese comments, Javadoc, and Chinese user-facing copy may remain; match the surrounding file when adding new text.
- Do not rename existing public APIs, database tables or columns, permission codes, or HTTP paths for style alone. Those are contracts and need a migration note.
- Do not create new types, files, or constants with the previous brand prefix.

## Code

- Prefer immutable values. Never return null for a collection; return an empty collection instead.
- Use java.time with an explicit zone. Store and transmit timestamps in UTC or with an explicit offset.
- Do not leave dead code, unused parameters, or commented-out implementations.
- Catch the narrowest useful exception; do not swallow errors or discard their causes.
- Use SLF4J (commonly Lombok @Slf4j). Do not use System.out, System.err, or printStackTrace.
- Follow .agents/rules/comment.md for comments.

## Formatting

- Java formatting is enforced by Spotless with Palantir Java Format. The formatter configuration lives in the root build.gradle; its version is managed in gradle/libs.versions.toml.
- Run ./gradlew spotlessApply to format Java source and ./gradlew spotlessCheck to verify it. The full build runs spotlessCheck.
- Keep UTF-8 encoding. Do not hand-format code in a way that conflicts with the configured formatter; a requested repository-wide formatting pass is allowed.

## Dependencies

- Do not add a library unless the standard library, Spring Boot, or an approved dependency cannot meet a concrete requirement.
- Manage every version in gradle/libs.versions.toml. Module build.gradle files use only libs.* aliases.
- See .agents/rules/dependencies.md.
