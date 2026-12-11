# Frontend UI Rules

No frontend exists in the repository yet. These rules apply once a frontend is added, and the
repository records that decision in `AGENTS.md`.

## Design System

- Build on one component library and one design-token source. Do not mix component libraries or
  copy primitives from another library.
- Put shared components and tokens in a shared UI package; application code consumes them instead
  of re-implementing primitives.
- Before adding a UI dependency, confirm the existing library does not already cover the need.

## Styling and Motion

- Style with the shared design tokens; do not hard-code colors, spacing, radii, or shadows the
  theme already defines.
- Use one styling approach and one animation engine across the frontend.
- Animate transform and opacity only; use tokens for durations and easing.
- Every animation must respect the reduced-motion preference and land on the final state
  instantly when motion is reduced.

## Accessibility

- Every interactive component must be reachable and operable by keyboard, with visible focus
  states.
- Preserve ARIA attributes, focus management, and keyboard handlers provided by the component
  library.
- Do not remove semantic structure; use landmarks, headings, and labels as intended.
- Meet WCAG 2.1 AA contrast for text and interactive elements.

## Review

- Confirm no second component library, styling system, animation library, or charting library
  appears in any package manifest.
- Confirm new UI uses shared tokens, preserves keyboard and ARIA behavior, and honors reduced
  motion.
