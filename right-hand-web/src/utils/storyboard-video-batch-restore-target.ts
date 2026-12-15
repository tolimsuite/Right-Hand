export type VideoBatchRestoreFollowTarget =
    | { kind: 'video'; taskId: number }
    | { kind: 'prompt'; taskId: number }

function parsePositiveId(raw: unknown): number | null {
    const n = Number(raw)
    return Number.isFinite(n) && n > 0 ? n : null
}

export function resolveVideoBatchRestoreFollowTarget(input: {
    listOngoingVideoTaskId?: number | null
    listOngoingPromptTaskId?: number | null
    storeVideoTaskId?: number | null
    storePromptTaskId?: number | null
    storeVideoTaskTrusted?: boolean
    storePromptTaskTrusted?: boolean
}): VideoBatchRestoreFollowTarget | null {
    const listVideo = parsePositiveId(input.listOngoingVideoTaskId)
    if (listVideo != null) return {kind: 'video', taskId: listVideo}

    const storeVideo = parsePositiveId(input.storeVideoTaskId)
    if (storeVideo != null && input.storeVideoTaskTrusted) {
        return {kind: 'video', taskId: storeVideo}
    }

    const listPrompt = parsePositiveId(input.listOngoingPromptTaskId)
    if (listPrompt != null) return {kind: 'prompt', taskId: listPrompt}

    const storePrompt = parsePositiveId(input.storePromptTaskId)
    if (storePrompt != null && input.storePromptTaskTrusted) {
        return {kind: 'prompt', taskId: storePrompt}
    }

    return null
}
