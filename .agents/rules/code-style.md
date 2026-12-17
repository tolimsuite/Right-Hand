# Code Style Rules

These rules apply to Java production and test code in this repository.

## Structure

- Organize code by feature under the owning module's established `com.righthand.*` namespace.
  Gradle project names and Java packages are separate: `right-hand-apps` contains
  `com.righthand.apps.*` and `right-hand-mgt` contains `com.righthand.mgt.*`. Keep entities in
  `entity`, repositories in `repository`, Spring configuration in `configuration`, and application
  services with their command/view records in `service`, as described in `architecture.md`.
- HTTP and WebSocket transport code belongs in `right-hand-apps`; domain rules and use cases
  belong in domain modules. See `.agents/rules/architecture.md`.
- Keep framework annotations out of domain value types. Prefer records, sealed types, and
  immutable values for domain objects.
- Use constructor injection. Keep Spring configuration classes narrow.
- Do not create empty modules, packages, or directories beyond what a concrete change requires.
- Do not create catch-all `util`, `common`, or `misc` packages. Share code only after a second
  concrete use, in `right-hand-support`, `right-hand-communal`, or `right-hand-core` as
  appropriate.

## Naming

- Use English for identifiers, code comments, and commit messages.
- Use UpperCamelCase for types, lowerCamelCase for methods and fields, and lowercase package
  names. Name files, types, and functions after what they represent or do.
- Do not prefix type or file names with the product name.
- Database naming is covered by `.agents/rules/database.md`.

## Code

- Prefer immutability and types that make illegal states unrepresentable.
- Keep functions small and focused on one level of abstraction; prefer explicit code over
  clever code.
- Do not return `null` for a collection or array; return an empty value. Use an optional or
  result type only when absence is a real outcome.
- Use `java.time` for dates and times; store and transmit timestamps in UTC.
- Catch the narrowest error type possible; never swallow errors or discard their causes.
- Do not leave dead code, unused parameters, or commented-out code. Delete it; version control
  keeps the history.
- Use the project logging facilities; never print to standard output or standard error.
- Follow `.agents/rules/comment.md` before adding any comment.

## Java and Spring Notes

- The build uses the Java 25 toolchain, Spring Boot 4.2.0, and the Gradle version wrapper committed
  in the repository. Do not upgrade the toolchain or framework incidentally.
- The project uses Jackson 3 (`tools.jackson.*`) throughout. Do not add Jackson 2
  (`com.fasterxml.jackson.*`) imports to new code.
- Use Jakarta APIs (`jakarta.*`) with Spring Boot 4; do not add `javax.*` Servlet/JPA imports.
- Security and error translation belong to the shared infrastructure in `right-hand-core` and
  the boundary classes in `right-hand-apps`; follow the auth and error rules.

## Formatting

- There is currently no repository-wide Java formatter or linter task. Match the format of the
  surrounding file and do not reformat or rename unrelated code.
- `./gradlew build` is the compile, test, and contract-validation gate. Follow the verification
  section in `AGENTS.md`.
