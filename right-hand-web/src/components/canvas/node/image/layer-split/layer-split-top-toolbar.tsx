'use client'

import {useTranslation} from '@/locales'
import {CloseOutlined, RedoOutlined, UndoOutlined} from '@ant-design/icons'
import {useUiStore} from '@/stores/canvas/ui'
import {redoLayerSplitSession, undoLayerSplitSession} from '@/utils/studio/layer-split'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export function LayerSplitTopToolbar({projectMode = false}: {projectMode?: boolean}) {
    const translate = useTranslation()
    const session = useUiStore((state) => state.layerSplitSession)
    const closeLayerSplitSession = useUiStore((state) => state.closeLayerSplitSession)
    const patchLayerSplitSession = useUiStore((state) => state.patchLayerSplitSession)

    if (!session) return null

    return (
        <div
            className="layer-split-top"
            role="toolbar"
            aria-label={translate('components.canvas.node.image.layer.split.layer.split.top.toolbar.b24494e8')}
        >
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.layer.split.layer.split.top.toolbar.17e91099')}
                onClick={() => closeLayerSplitSession()}
            >
                <CloseOutlined />
                <span>{translate('components.canvas.node.image.layer.split.layer.split.top.toolbar.b24494e8')}</span>
            </button>
            {!projectMode ? (
                <>
                    <span className="layer-split-top__divider" aria-hidden />
                    <button
                        type="button"
                        aria-label={translate(
                            'components.canvas.node.image.layer.split.layer.split.top.toolbar.041da4d4'
                        )}
                        disabled={session.historyPast.length === 0}
                        onClick={() => patchLayerSplitSession(undoLayerSplitSession(session))}
                    >
                        <UndoOutlined />
                    </button>
                    <button
                        type="button"
                        aria-label={translate(
                            'components.canvas.node.image.layer.split.layer.split.top.toolbar.57d02f90'
                        )}
                        disabled={session.historyFuture.length === 0}
                        onClick={() => patchLayerSplitSession(redoLayerSplitSession(session))}
                    >
                        <RedoOutlined />
                    </button>
                </>
            ) : null}
        </div>
    )
}
