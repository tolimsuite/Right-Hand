import {translate as translateGlobal} from '@/locales'
import type {CanvasNode, ImagePurpose} from '@/types'
import {
    buildStoryboardCompositionPrompt,
    getStoryboardComposition,
    resolveStoryboardCompositionReferenceUrl,
    type StoryboardCompositionItem,
    type StoryboardCompositionRoute
} from '@/utils/studio/storyboard-composition'

export type StoryboardCompositionSubmitPlan = {
    item: StoryboardCompositionItem
    finalPrompt: string
    referenceImage: string
    route: StoryboardCompositionRoute
    label: string
    purpose: ImagePurpose
    writeToSelf: boolean
}

export function planStoryboardCompositionSubmit(input: {
    node: CanvasNode
    userPrompt: string
}): StoryboardCompositionSubmitPlan | { error: string } {
    const compositionId = input.node.data.storyboardCompositionId
    const item = getStoryboardComposition(compositionId)
    if (!item) {
        return {error: translateGlobal('components.utils.studio.storyboard.composition.submit.35f057e4')}
    }

    const referenceImage = resolveStoryboardCompositionReferenceUrl(input.node.data)
    if (!referenceImage) {
        return {error: translateGlobal('components.utils.studio.storyboard.composition.submit.485f1a6d')}
    }

    const hasMedia = Boolean(String(input.node.data.mediaUrl || '').trim())
    return {
        item,
        finalPrompt: buildStoryboardCompositionPrompt(item, input.userPrompt),
        referenceImage,
        route: item.generateRoute,
        label: item.label,
        purpose: item.imagePurpose,
        writeToSelf: Boolean(compositionId) && !hasMedia
    }
}
