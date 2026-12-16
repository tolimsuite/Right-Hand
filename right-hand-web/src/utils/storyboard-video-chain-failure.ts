import {translate as translateGlobal} from '@/locales'
import type {StoryboardVideoPanel} from '@/types/creation'

export interface StoryboardVideoChainFailureTarget {
    index: number
    storyboardId: number
}

interface StoryboardVideoChainFailureStore {
    clearStoryboardPanelVideoGenStatus(storyboardId: number): void

    setStoryboardPanelVideoGenStatus(storyboardId: number, status: 'failed'): void

    setStoryboardPanelVideoGenError(storyboardId: number, message: string): void

    finalizeStoryboardVideoBatchGeneration(): void
}

export function excludeCoveredStoryboardIds(
    targetStoryboardIds: number[],
    coveredStoryboardIds?: ReadonlySet<number>
): number[] {
    if (!coveredStoryboardIds?.size) return [...targetStoryboardIds]
    return targetStoryboardIds.filter((id) => !coveredStoryboardIds.has(id))
}

export function finalizeStoryboardVideoChainFailure(input: {
    store: StoryboardVideoChainFailureStore
    videoPanels: StoryboardVideoPanel[]
    targets: StoryboardVideoChainFailureTarget[]
    targetStoryboardIds: number[]
    message: string
}): StoryboardVideoPanel[] {
    const message =
        String(input.message || '').trim() ||
        translateGlobal('components.supporting.utils.storyboard.video.chain.failure.50aaabb5')
    const targetIds = new Set(
        input.targetStoryboardIds.map((id) => Number(id)).filter((id) => Number.isFinite(id) && id > 0)
    )
    const targetByIndex = new Map(
        input.targets
            .filter((target) => targetIds.has(target.storyboardId))
            .map((target) => [target.index, target.storyboardId])
    )

    for (const storyboardId of targetIds) {
        input.store.clearStoryboardPanelVideoGenStatus(storyboardId)
        input.store.setStoryboardPanelVideoGenStatus(storyboardId, 'failed')
        input.store.setStoryboardPanelVideoGenError(storyboardId, message)
    }

    const panels = input.videoPanels.map((panel, index) => {
        if (!targetByIndex.has(index)) return panel
        return {
            ...panel,
            generating: false,
            generateError: message,
            videos: []
        }
    })

    input.store.finalizeStoryboardVideoBatchGeneration()
    return panels
}
