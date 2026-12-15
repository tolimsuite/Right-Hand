# Legacy Umi flow components

The files in this directory preserve the pre-fork Umi implementation of the
Studio flow runtime, pipeline panel, step composer, composer router, and editor
drawer. They are kept as source files for reference and incremental migration;
they are not current runtime entry points.

The forked flow components live at:

- `../composer/studio-flow-composer-router.tsx`
- `../composer/studio-flow-step-composer.tsx`
- `../agent/studio-flow-pipeline-panel.tsx`
- `../studio-flow-runtime-provider.tsx`
- `../studio-flow-editor-drawer.tsx`

Only the store and status-type imports were adapted so this preserved snapshot
continues to type-check against the current Umi application.
