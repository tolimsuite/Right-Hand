'use client'

import {useTranslation} from '@/locales'
import {useCallback} from 'react'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'

export function useSmartEditGeneration() {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    return useCallback(
        async (nodeId: string): Promise<boolean> => {
            const node = useStudioUiStore.getState().nodes.find((item) => item.id === nodeId)
            if (!runtime || !node)
                throw new Error(translate('components.supporting.hooks.studio.use.smart.edit.generation.cb5c0e04'))
            if (!runtime.canEdit || !runtime.canMutate)
                throw new Error(translate('components.supporting.hooks.studio.use.smart.edit.generation.66017b87'))
            if (node.data.kind === 'voice') {
                const errorMessage = translate('components.supporting.hooks.studio.use.smart.edit.generation.b3d9cd53')
                useStudioUiStore.getState().updateNodeData(nodeId, {status: 'failed', errorMessage})
                throw new Error(errorMessage)
            }
            if (node.data.kind !== 'video')
                throw new Error(translate('components.supporting.hooks.studio.use.smart.edit.generation.8a77c9dc'))
            return runtime.generateNode('video', nodeId, node.data.prompt)
        },
        [runtime, translate]
    )
}
