'use client'

import {useTranslation} from '@/locales'
import type {UserModelListItem} from '@/types/business-api'
import type {CanvasNode as StudioCanvasNode, NodeData as StudioNodeData} from '@/types'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {pickComposerDefaultModel as pickStudioComposerDefaultModel} from '@/utils/studio/composer-default-model'
import {explicitModelSelection as studioExplicitModelSelection} from '@/utils/studio/explicit-model-selection'

export function useCanvasComposerModel(
    original: StudioCanvasNode,
    models: UserModelListItem[],
    options: {
        enabled: boolean
        loading: boolean
        preferredModelCode?: string
        capability?: string
        draftPatch?: Partial<StudioNodeData>
    }
) {
    const translate = useTranslation()
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const missing = !String(original.data.model || '').trim()
    const model =
        options.enabled && !options.loading && missing
            ? pickStudioComposerDefaultModel(models, [options.preferredModelCode])
            : undefined
    const patch: Partial<StudioNodeData> | undefined =
        options.draftPatch ??
        (model
            ? original.data.kind === 'image' || original.data.kind === 'video'
                ? studioExplicitModelSelection(
                      original.data.kind,
                      model,
                      original.data.generationOptions ?? {},
                      Boolean(options.capability)
                  )
                : {
                      model: model.modelCode,
                      modelName: model.modelName,
                      modelCostCredits: model.costCredits,
                      modelIsFree: model.isFree
                  }
            : undefined)
    const node = patch ? {...original, data: {...original.data, ...patch}} : original

    const commit = (changes: Partial<StudioNodeData> = {}) => {
        const store = useStudioUiStore.getState()
        const latest = store.nodes.find((item) => item.id === original.id)
        if (store.scopeKey !== scopeKey || !latest)
            throw new Error(translate('components.supporting.hooks.studio.use.canvas.composer.model.c0fef742'))
        if (
            patch &&
            JSON.stringify([
                latest.data.model,
                latest.data.generationOptions,
                latest.data.mediaUrl,
                latest.data.composerRefs,
                latest.data.videoPurpose,
                latest.data.imageDescribe
            ]) !==
                JSON.stringify([
                    original.data.model,
                    original.data.generationOptions,
                    original.data.mediaUrl,
                    original.data.composerRefs,
                    original.data.videoPurpose,
                    original.data.imageDescribe
                ])
        )
            throw new Error(translate('components.supporting.hooks.studio.use.canvas.composer.model.9ea1b633'))
        if (patch || Object.keys(changes).length) store.updateNodeData(original.id, {...patch, ...changes})
    }

    return {node, commit}
}
