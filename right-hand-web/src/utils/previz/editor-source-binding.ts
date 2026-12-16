import {translate as translateGlobal} from '@/locales'
import type {PrevizProject} from '@/types/previz'
import {captureEditorSnapshot} from './editor-snapshot'

export function previzEditorSourceBinding(
    project: Pick<PrevizProject, 'remoteWorkspaceId' | 'remoteSourceVersion'>,
    projectId: string,
    sourceVersion: string | null
) {
    if (project.remoteWorkspaceId && project.remoteWorkspaceId !== projectId)
        throw new Error(translateGlobal('components.supporting.utils.previz.editor.source.binding.e7bbfc24'))
    const bindDocument =
        project.remoteSourceVersion === sourceVersion ||
        (project.remoteSourceVersion === undefined && sourceVersion === null)
    return {bindDocument, sourceDiverged: !bindDocument}
}

export async function preparePrevizEditorSnapshot(options: {
    projectId: string
    sourceVersion: string | null
    getProject: () => PrevizProject
    assertCurrent: () => void
    flushDocument: () => Promise<void>
    flushLocal: () => Promise<void>
    currentEditor: () => Promise<{editorVersion: string | null}>
    selected: string[]
    frame: number
    selectedObjectId?: string
}) {
    const {projectId, sourceVersion, getProject, assertCurrent} = options
    assertCurrent()
    const binding = previzEditorSourceBinding(getProject(), projectId, sourceVersion)
    await (binding.bindDocument ? options.flushDocument() : options.flushLocal())
    assertCurrent()
    const observed = getProject(),
        scene = observed.scene
    previzEditorSourceBinding(observed, projectId, sourceVersion)
    const expectedVersion = observed.editorVersion ?? (await options.currentEditor()).editorVersion ?? null
    assertCurrent()
    if (getProject().scene !== scene)
        throw new Error(translateGlobal('components.supporting.utils.previz.editor.source.binding.99010ef9'))
    const state = await captureEditorSnapshot(scene, options.selected, options.frame, options.selectedObjectId)
    assertCurrent()
    const current = getProject(),
        finalBinding = previzEditorSourceBinding(current, projectId, sourceVersion)
    if (current.scene !== scene)
        throw new Error(translateGlobal('components.supporting.utils.previz.editor.source.binding.2ba83368'))
    if (
        binding.bindDocument &&
        finalBinding.bindDocument &&
        observed.remoteDocumentVersion === current.remoteDocumentVersion &&
        current.remoteDocumentVersion
    )
        state.documentVersion = current.remoteDocumentVersion
    return {state, expectedVersion}
}
