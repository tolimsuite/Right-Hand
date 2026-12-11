# Comment Rules

These rules apply whenever a comment is added, changed, or reviewed.

## Scope

- Comments are allowed only in source code files.
- Never add comments to SQL, XML, YAML, JSON, TOML, Groovy build scripts, shell scripts,
  properties, or Markdown files. Descriptive fields inside committed documents, such as the
  OpenAPI `description`, are content rather than comments and follow their own document rules.
- Existing comments outside source code are not permission to add more; do not copy them into new
  files.
- This rule applies to new and changed code. Do not mass-rewrite untouched files.

## Format

- Default to no comment. Add one only when the code cannot express the why by itself.
- The permitted form is a short, single-line comment in the source language's line-comment
  syntax.
- Python module docstrings and Java `package-info.java` files may carry a single-sentence
  description of the package's role; that is the only doc-comment form allowed.
- Do not use block comments, doc-comment blocks, consecutive comment lines, banners, separators,
  disabled code, or decorative runs.
- Keep one idea per comment. If the idea needs a paragraph, improve the code or move the
  explanation to the change description.

## Content

- Explain why the code exists, the constraint it preserves, or the failure it prevents.
- Do not restate what a clear name already says.
- Update or delete a comment when the code changes; stale comments are defects.
- Do not leave commented-out code. Delete it; version control keeps the history.
- A `TODO` or `FIXME` is allowed only when it names a tracked task and a concrete reason the work
  cannot be completed now.
- Do not add generated, boilerplate, or author-tag comments.

## Generated-code exemption

- Files emitted by code generators may keep the comments the generator emits.
- The exemption covers only generated files as emitted. Do not hand-edit generated files to add
  comments, and prefer regenerating over editing them.

## Review

- When a change adds a comment, confirm it explains a non-obvious why and cannot be replaced by a
  clearer name or structure.
- Inspect the diff for comment additions in non-source files and remove them.
