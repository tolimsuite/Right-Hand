import {applyStoryboardScriptPanelsFromApi} from '@/hooks/use-create-flow-storyboard-sync'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardPanel} from '@/types/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {userStoryboardList} from '@/utils/business-api'
import {mapStoryboardListRowToPanel} from '@/utils/storyboard-panel-map'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'


export async function refreshStoryboardPanelsFromApiForBatchModal(
    route: RouteLikeLocation
): Promise<StoryboardPanel[] | null> {
    const creationStore = useCreationStore.getState()
    const ctx = await resolveStoryScriptSaveContext(creationStore, route)
    if (!ctx) return null

    const list = await userStoryboardList({
        projectId: ctx.projectId,
        episodeId: ctx.episodeId
    })
    const sorted = [...list].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
    const panels = sorted.map((row, index) => mapStoryboardListRowToPanel(row, index))
    applyStoryboardScriptPanelsFromApi(panels)
    return creationStore.formData.storyboardScript.panels as StoryboardPanel[]
}
