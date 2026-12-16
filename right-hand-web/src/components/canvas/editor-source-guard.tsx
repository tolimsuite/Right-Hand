'use client'

import {useTranslation} from '@/locales'
import {Modal} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import {editorSourceChanged} from '@/utils/studio/editor-source'

export function EditorSourceGuard() {
    const translate = useTranslation()
    const session = useUiStore(
        (state) =>
            state.imageEditSession ??
            state.videoEditSession ??
            state.videoClipSession ??
            state.touchEditSession ??
            state.layerSplitSession
    )
    const node = useUiStore((state) => state.nodes.find((item) => item.id === session?.nodeId))
    const changed = Boolean(session && node && editorSourceChanged(session.sourceIdentity, node))
    const restart = () => {
        const state = useUiStore.getState()
        if (state.imageEditSession === session && state.imageEditSession) {
            state.openImageEditSession({
                ...state.imageEditSession,
                rect: {x: 0, y: 0, w: 1, h: 1},
                selectedCells: [],
                regionSelected: false
            })
        } else if (state.videoEditSession === session && state.videoEditSession)
            state.openVideoEditSession(state.videoEditSession)
        else if (state.videoClipSession === session && state.videoClipSession)
            state.openVideoClipSession({
                ...state.videoClipSession,
                range: {startSeconds: 0, endSeconds: 0, durationSeconds: 0},
                cropRect: undefined
            })
        else if (state.touchEditSession === session && state.touchEditSession)
            state.openTouchEditSession(state.touchEditSession)
        else if (state.layerSplitSession === session && state.layerSplitSession)
            state.openLayerSplitSession(state.layerSplitSession)
    }
    const close = () => {
        const state = useUiStore.getState()
        if (state.imageEditSession === session) state.closeImageEditSession()
        else if (state.videoEditSession === session) state.closeVideoEditSession()
        else if (state.videoClipSession === session) state.closeVideoClipSession()
        else if (state.touchEditSession === session) state.closeTouchEditSession()
        else if (state.layerSplitSession === session) state.closeLayerSplitSession()
    }
    return (
        <Modal
            open={changed}
            title={translate('components.canvas.editor.source.guard.37e6c25d')}
            getContainer={false}
            closable={false}
            keyboard={false}
            mask={{closable: false}}
            okText={translate('components.canvas.editor.source.guard.06fe3730')}
            cancelText={translate('components.canvas.editor.source.guard.8b6eb892')}
            onOk={restart}
            onCancel={close}
        >
            <p>{translate('components.canvas.editor.source.guard.76507372')}</p>
            <p>{translate('components.canvas.editor.source.guard.88e61326')}</p>
        </Modal>
    )
}
