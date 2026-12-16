export interface StudioFlowScriptRefreshGuard {
    projectId: number
    episodeId: number | null
    requestRevision: number
    editorContent: string
    baselineRevision: string
    preserveUnsaved: boolean
}

export function canApplyStudioFlowScriptRefresh(
    start: StudioFlowScriptRefreshGuard,
    current: Omit<StudioFlowScriptRefreshGuard, 'preserveUnsaved'>
): boolean {
    return (
        !start.preserveUnsaved &&
        start.projectId === current.projectId &&
        start.episodeId === current.episodeId &&
        start.requestRevision === current.requestRevision &&
        start.editorContent === current.editorContent &&
        start.baselineRevision === current.baselineRevision
    )
}
