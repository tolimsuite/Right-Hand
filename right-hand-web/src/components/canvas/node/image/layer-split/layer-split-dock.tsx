'use client'

import {useTranslation} from '@/locales'
import {useLayerSplitActions} from '@/hooks/studio/use-layer-split-actions'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode} from '@/types'
import {LAYER_SPLIT_CREDIT_DISPLAY, patchActiveLayerSplitPrompt} from '@/utils/studio/layer-split'
import {regionThumbStyle} from '@/utils/studio/region-thumb-style'
import '@/components/studio/composer/studio-image-ai-tools-styles'
import {StudioCreditAmount} from '@/components/studio/composer/studio-credit-send-button'

export function LayerSplitDock({node}: {node: CanvasNode}) {
    const translate = useTranslation()
    const session = useUiStore((state) => state.layerSplitSession)
    const patchLayerSplitSession = useUiStore((state) => state.patchLayerSplitSession)
    const closeLayerSplitSession = useUiStore((state) => state.closeLayerSplitSession)
    const {startSplit} = useLayerSplitActions(node)

    if (!session || session.nodeId !== node.id) return null

    const active = session.regions.find((item) => item.id === session.activeRegionId)
    const promptValue = active ? active.prompt : session.draftPrompt

    return (
        <div
            className="layer-split-panel"
            role="dialog"
            aria-label={translate('components.canvas.node.image.layer.split.layer.split.dock.a68f0996')}
        >
            <h3 className="layer-split-panel__title">
                {translate('components.canvas.node.image.layer.split.layer.split.dock.b24494e8')}
            </h3>
            {session.regions.length > 0 ? (
                <ul className="layer-split-panel__regions">
                    {session.regions.map((region, index) => (
                        <li key={region.id}>
                            <button
                                type="button"
                                className={`layer-split-panel__region${region.id === session.activeRegionId ? ' is-active' : ''}`}
                                onClick={() =>
                                    patchLayerSplitSession({
                                        activeRegionId: region.id,
                                        draftPrompt: region.prompt
                                    })
                                }
                            >
                                {node.data.mediaUrl ? (
                                    <span
                                        className="layer-split-panel__thumb"
                                        style={regionThumbStyle(node.data.mediaUrl, region.rect, 28)}
                                    />
                                ) : (
                                    <span className="layer-split-panel__thumb-fallback">
                                        {translate(
                                            'components.canvas.node.image.layer.split.layer.split.dock.8eb433e2'
                                        )}
                                    </span>
                                )}
                                <span>
                                    {translate('components.canvas.node.image.layer.split.layer.split.dock.8fd031c9', {
                                        p0: index + 1
                                    })}
                                </span>
                            </button>
                        </li>
                    ))}
                </ul>
            ) : null}
            <textarea
                className="layer-split-panel__prompt"
                value={promptValue}
                rows={3}
                placeholder={translate('components.canvas.node.image.layer.split.layer.split.dock.a43a4f3e')}
                onChange={(event) => {
                    patchLayerSplitSession(patchActiveLayerSplitPrompt(session, event.target.value))
                }}
            />
            <div className="layer-split-panel__actions">
                <button
                    type="button"
                    className="layer-split-panel__btn layer-split-panel__btn--ghost"
                    onClick={() => closeLayerSplitSession()}
                >
                    {translate('components.canvas.node.image.layer.split.layer.split.dock.000894d0')}
                </button>
                <button
                    type="button"
                    className="layer-split-panel__btn layer-split-panel__btn--primary"
                    onClick={() => {
                        void startSplit()
                    }}
                >
                    <StudioCreditAmount credits={LAYER_SPLIT_CREDIT_DISPLAY} />
                    {translate('components.canvas.node.image.layer.split.layer.split.dock.d93e8b14')}
                </button>
            </div>
        </div>
    )
}
