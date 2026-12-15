'use client'

import {useTranslation} from '@/locales'
import {ReloadOutlined, UploadOutlined} from '@ant-design/icons'
import type {ReactNode} from 'react'
import type {NodeKind} from '@/types'
import {STUDIO_NODE_META} from '@/utils/studio/catalog'
import {NodeIcon} from './node-icon'
import {CanvasTooltip} from '../chrome/canvas-tooltip'

export function NodeEmptyPreview({
                                     kind,
                                     showNextSteps = false,
                                     uploadable,
                                     onUpload,
                                     recoveryAction,
                                     statusMessage
                                 }: {
    kind: NodeKind
    showNextSteps?: boolean
    uploadable: boolean
    onUpload: () => void
    statusMessage?: string
    recoveryAction?: {
        label: string
        onClick: () => void
    }
}) {
    const translate = useTranslation()
    const meta = STUDIO_NODE_META[kind]
    const uploadLabel = kind === 'video' || kind === 'image' || kind === 'voice'
        ? translate('components.canvas.node.node.empty.preview.8394d9a1')
        : kind === 'text'
            ? translate('components.canvas.node.node.empty.preview.6ceb6e25')
            : translate('components.canvas.node.node.empty.preview.a49357f9', {p0: (meta.label) ?? ''})
    const showUpload = !recoveryAction && uploadable && kind !== 'director' && !showNextSteps
    const action: { label: string; title?: string; icon: ReactNode; onClick: () => void } | null = recoveryAction
        ? {
            label: recoveryAction.label,
            title: translate('components.canvas.node.node.empty.preview.8915b64b'),
            icon: <ReloadOutlined aria-hidden/>,
            onClick: recoveryAction.onClick
        }
        : showUpload
            ? {
                label: uploadLabel,
                icon: <UploadOutlined aria-hidden/>,
                onClick: onUpload
            }
            : null

    return (
        <div className="node-empty-preview">
            <div className="node-empty-preview__stage">
        <span className="node-empty-preview__watermark" aria-hidden>
          <NodeIcon kind={kind} variant="watermark"/>
        </span>
                {statusMessage ? (
                    <CanvasTooltip title={statusMessage} placement="bottom">
                        <span className="node-empty-preview__status nodrag" role="status">{statusMessage}</span>
                    </CanvasTooltip>
                ) : null}
                {action ? (
                    <CanvasTooltip title={action.title}>
                        <button
                            type="button"
                            className="node-empty-preview__upload nodrag"
                            onClick={(event) => {
                                event.stopPropagation()
                                action.onClick()
                            }}
                        >
                            {action.icon}
                            {action.label}
                        </button>
                    </CanvasTooltip>
                ) : null}
            </div>
        </div>
    )
}
