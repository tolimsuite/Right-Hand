# Code Style Rules

These rules apply to all source code in the repository, whatever the language or framework.

## Structure

- Organize code by feature. Do not create catch-all `util`, `common`, or `misc` modules; share
  code only after a second concrete use and give it a narrowly named home.
- Keep transport, application, domain, and persistence concerns in separate layers when those
  layers exist. Transport code handles binding and translation; transaction boundaries belong to
  the application layer.
- Keep framework annotations out of domain types.
- Keep mutable state out of shared singletons.
- Do not create empty modules, packages, or directories beyond what a concrete change requires.

## Naming

- Use intention-revealing names. Prefer a rename over a comment that explains a poor name.
- Use English for identifiers, comments, and commit messages.
- Use kebab-case for frontend source, style, and test filenames. Keep framework-reserved
  filenames and generated `.umi*` files unchanged.
- Name files, types, and functions after what they represent or do, not after the layer that
  contains them.
- Do not prefix type or file names with the product name.

## Code

- Prefer immutability. Build types that make illegal states unrepresentable.
- Keep functions small and focused on one level of abstraction.
- Prefer explicit code over clever code.
- Do not return `null` for a collection or array; return an empty value. Use an optional or result
  type only when absence is a real outcome.
- Use the language's date and time library; store and transmit timestamps in UTC with an explicit
  offset or zone.
- Do not leave dead code, unused parameters, or commented-out code. Delete it; version control
  keeps the history.
- Catch the narrowest error type possible; never swallow errors or discard their causes.
- Use the project's logging facility; never print to standard output or standard error.
- Follow `.agents/rules/comment.md` before adding any comment.

## Stack Notes

- Apply these notes only once the corresponding stack exists in the repository.
- Java: prefer records and sealed types for value types; keep framework annotations out of domain
  packages.
- Python: target 3.11 or newer; public functions carry type hints; use typed models rather than
  ad-hoc dictionaries at boundaries.

## Formatting

- Follow the formatter and linter configuration committed in the repository. When tooling does not
  settle a style question, match the surrounding code.
- Add an auto-formatting or linting tool only with an explicit decision recorded in the repository.
- Do not reformat or rename unrelated code.

## Dependencies

- Add a dependency only for a concrete, present need. Do not add a second library for a capability
  the standard library or an existing dependency already provides.
- State why a new dependency is required in the change description; follow
  `.agents/rules/dependencies.md`.
