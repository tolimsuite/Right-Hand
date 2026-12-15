import type {useCreationStore} from '@/stores/canvas/creation'
import {userEpisodeExportStatus} from '@/utils/business-api'

type CreationStore = ReturnType<typeof useCreationStore>

export async function syncFullVideoExportMediaToStore(store: CreationStore): Promise<void> {
    const projectId = Number(store.currentProjectId)
    const episodeId = store.currentProjectType === 'movie' ? 0 : Number(store.currentEpisodeId)
    const editorId = Number(store.currentEpisodeEditorId)
    const hasEditor = Number.isFinite(editorId) && editorId > 0
    const hasProjectEpisode =
        Number.isFinite(projectId) &&
        projectId > 0 &&
        Number.isFinite(episodeId) &&
        episodeId >= 0
    if (!hasEditor && !hasProjectEpisode) return

    const status = await userEpisodeExportStatus({
        episodeEditorId: hasEditor ? editorId : null,
        projectId: hasProjectEpisode ? projectId : undefined,
        episodeId: hasProjectEpisode ? episodeId : undefined
    })

    const nextFinal = String(status.finalVideoUrl || '').trim()
    const nextPending = String(status.pendingVideoUrl || '').trim()
    const prevFinal = String(store.currentFinalVideoUrl || '').trim()

    store.setCurrentMediaContext({
        episodeEditorId: status.episodeEditorId,
        exportStatus: status.exportStatus,
        pendingVideoUrl: nextPending || null,
        finalVideoUrl: nextFinal || prevFinal || null
    })
}
