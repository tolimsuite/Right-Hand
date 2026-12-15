export const activeStoryboardImageModalGenFollowIds = new Set<number>()
export const activeStoryboardImageModalDialogueFollowIds = new Set<number>()
export const activeStoryboardImageModalOverlayFollowIds = new Set<number>()

export const activeStoryboardImageModalRestoreFollowIds = new Set<number>()

function normSid(storyboardId: number): number | null {
    const sid = Number(storyboardId)
    return Number.isFinite(sid) && sid > 0 ? sid : null
}

export function isStoryboardImageModalLiveOwned(storyboardId: number): boolean {
    const sid = normSid(storyboardId)
    if (sid == null) return false
    return (
        activeStoryboardImageModalGenFollowIds.has(sid) ||
        activeStoryboardImageModalDialogueFollowIds.has(sid) ||
        activeStoryboardImageModalOverlayFollowIds.has(sid)
    )
}

export function releaseStoryboardImageModalLiveOwned(storyboardId: number): void {
    const sid = normSid(storyboardId)
    if (sid == null) return
    activeStoryboardImageModalGenFollowIds.delete(sid)
    activeStoryboardImageModalDialogueFollowIds.delete(sid)
    activeStoryboardImageModalOverlayFollowIds.delete(sid)
}

export function shouldOuterFollowStoryboardImageModalTask(input: {
    taskId: number
    storyboardId: number
    modalLiveOwned: boolean
}): boolean {
    const tid = Number(input.taskId)
    const sid = Number(input.storyboardId)
    if (!Number.isFinite(tid) || tid <= 0) return false
    if (!Number.isFinite(sid) || sid <= 0) return false
    return false
}
