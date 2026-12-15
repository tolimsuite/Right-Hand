import {useCreationStore} from '@/stores/canvas/creation'

export type CreationLiveGenScopeCtx = {
    scopeKey: string
    projectId: number | null
    episodeId: number | null
}

export function captureCreationLiveGenScope(): CreationLiveGenScopeCtx {
    const store = useCreationStore.getState()
    return {
        scopeKey: store.step3GenVisualScopeKey(),
        projectId: store.currentProjectId,
        episodeId: store.currentEpisodeId
    }
}

export function matchesCreationLiveGenScope(ctx: CreationLiveGenScopeCtx): boolean {
    const store = useCreationStore.getState()
    return (
        store.step3GenVisualScopeKey() === ctx.scopeKey &&
        store.currentProjectId === ctx.projectId &&
        store.currentEpisodeId === ctx.episodeId
    )
}
