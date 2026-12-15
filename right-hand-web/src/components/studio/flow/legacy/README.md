# Legacy Umi flow components

The files in this directory preserve the pre-fork Umi implementation of the
Studio flow runtime, pipeline panel, step composer, composer router, and editor
drawer. They are kept as source files for reference and incremental migration;
they are not the active runtime entry points.

The active flow canvas uses the forked implementations:

- `../composer/StudioFlowComposerRouter.tsx`
- `../composer/StudioFlowStepComposer.tsx`
- `../agent/StudioFlowPipelinePanel.tsx`
- `../StudioFlowRuntimeProvider.tsx`
- `../StudioFlowEditorDrawer.tsx`

Only the store and status-type imports were adapted so this preserved snapshot
continues to type-check against the current Umi application.
