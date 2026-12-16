'use client'

import {useImageActions as useStudioImageActions} from '@/hooks/studio/use-image-actions'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {StudioImageMultiAnglePanel} from './studio-image-multi-angle-panel'

export function StudioNodeImageMultiAngleDock({node}: {node: StudioCanvasNode}) {
    const closeImageMultiAngle = useStudioUiStore((state) => state.closeImageMultiAngle)
    const actions = useStudioImageActions(node)

    return (
        <StudioImageMultiAnglePanel
            node={node}
            submitDisabledReason={actions.reasonFor('multiView')}
            onClose={closeImageMultiAngle}
            onSubmit={(prompt) => actions.multiView(prompt)}
            storyboardId={actions.binding.storyboardId}
            multiViewModelCode={actions.pools.multiView[0]?.modelCode}
            aspectRatio={
                node.data.generationOptions?.aspectRatio || actions.pools.multiView[0]?.defaultAspectRatio || '1:1'
            }
        />
    )
}
