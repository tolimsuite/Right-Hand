import type {LayerSplitData} from '@/types/business-api'
import type {NodeData} from '@/types'
import {translate as translateGlobal} from '@/locales'
import {buildLayerSeparationFromSplitResult} from '@/utils/studio/layer-separation'

export function applyLayerSplitSuccess(input: {sourceNodeId: string; resultNodeId: string; data: LayerSplitData}): {
    sourcePatch: Partial<NodeData>
    resultPatch: Partial<NodeData>
} {
    const layerSeparation = buildLayerSeparationFromSplitResult({
        sourceNodeId: input.sourceNodeId,
        backgroundResourceId: input.data.backgroundResourceId,
        backgroundUrl: input.data.backgroundUrl,
        canvasWidth: input.data.canvasWidth,
        canvasHeight: input.data.canvasHeight,
        layers: input.data.layers
    })
    const resourceIds = [
        ...new Set([
            ...(input.data.backgroundResourceId ? [input.data.backgroundResourceId] : []),
            ...input.data.layers.map((layer) => layer.resourceId).filter((id): id is string => Boolean(id))
        ])
    ]

    return {
        sourcePatch: {},
        resultPatch: {
            status: 'success',
            mediaUrl: input.data.backgroundUrl,
            mediaKind: 'image',
            imagePurpose: 'layer_separation',
            composerHidden: true,
            layerSeparation,
            canvasResourceIds: resourceIds,
            ...(input.data.backgroundResourceId ? {canvasPrimaryResourceId: input.data.backgroundResourceId} : {}),
            resultSummary: translateGlobal('components.utils.studio.layer-split-submit.b24494e8'),
            errorMessage: undefined
        }
    }
}
