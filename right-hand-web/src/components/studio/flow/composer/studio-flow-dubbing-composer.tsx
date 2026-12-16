'use client'

import {useTranslation} from '@/locales'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'

export function StudioFlowDubbingComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={translate('components.studio.flow.composer.studio.flow.dubbing.composer.b1715d6b')}
            />
            <StudioComposerFrame
                node={node}
                placeholder={translate('components.studio.flow.composer.studio.flow.dubbing.composer.45bdbdf2')}
                showSend={false}
            />
            <small className="studio-flow-composer__hint">
                {translate('components.studio.flow.composer.studio.flow.dubbing.composer.17d8179c')}
            </small>
            <button
                type="button"
                className="studio-flow-composer__secondary-action"
                onClick={() =>
                    updateNodeData(node.id, {
                        resultSummary: node.data.prompt.slice(0, 180)
                    })
                }
            >
                {translate('components.studio.flow.composer.studio.flow.dubbing.composer.c20c49e9')}
            </button>
        </div>
    )
}
