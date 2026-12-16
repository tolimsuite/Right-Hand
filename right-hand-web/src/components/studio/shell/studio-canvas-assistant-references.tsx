'use client'

import {useTranslation} from '@/locales'
import {
    CloseOutlined,
    FileTextOutlined,
    LoadingOutlined,
    PictureOutlined,
    SoundOutlined,
    VideoCameraOutlined,
    WarningOutlined
} from '@ant-design/icons'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import type {CanvasNode as StudioCanvasNode} from '@/types'

export function StudioCanvasAssistantReferences({
    ids,
    nodes,
    disabled,
    onRemove
}: {
    ids: string[]
    nodes: StudioCanvasNode[]
    disabled: boolean
    onRemove: (id: string) => void
}) {
    const translate = useTranslation()
    const selected = ids.flatMap((id) => {
        const node = nodes.find((item) => item.id === id)
        return node ? [node] : []
    })
    if (!selected.length) return null
    return (
        <ul
            className="canvas-assistant-references"
            aria-label={translate('components.studio.shell.studio.canvas.assistant.references.21de7315')}
        >
            {selected.map((node) => {
                const id = node.id
                const label = String(
                    node.data.title ||
                        node.data.label ||
                        translate('components.studio.shell.studio.canvas.assistant.references.be96c6a3')
                )
                const kind = node.data.kind
                const busy = node.data.canvasTransient && node.data.status === 'generating'
                const failed = node.data.status === 'failed'
                const thumbnail =
                    kind === 'image' &&
                    typeof node.data.mediaUrl === 'string' &&
                    /^(https?:\/\/|blob:)/.test(node.data.mediaUrl)
                        ? node.data.mediaUrl
                        : null
                return (
                    <li key={id} className={`canvas-assistant-reference${failed ? ' is-error' : ''}`}>
                        <StudioCanvasTooltip
                            title={
                                busy
                                    ? translate('components.studio.shell.studio.canvas.assistant.references.baf1046c', {
                                          p0: label ?? ''
                                      })
                                    : failed
                                      ? translate(
                                            'components.studio.shell.studio.canvas.assistant.references.475e8654',
                                            {
                                                p0: label ?? '',
                                                p1:
                                                    (node?.data.errorMessage ||
                                                        translate(
                                                            'components.studio.shell.studio.canvas.assistant.references.d80dfa9f'
                                                        )) ??
                                                    ''
                                            }
                                        )
                                      : label
                            }
                        >
                            <span className="canvas-assistant-reference__body">
                                {busy ? (
                                    <LoadingOutlined aria-hidden />
                                ) : failed ? (
                                    <WarningOutlined aria-hidden />
                                ) : thumbnail ? (
                                    <img src={thumbnail} alt="" loading="lazy" referrerPolicy="no-referrer" />
                                ) : kind === 'image' ? (
                                    <PictureOutlined aria-hidden />
                                ) : kind === 'video' ? (
                                    <VideoCameraOutlined aria-hidden />
                                ) : kind === 'voice' ? (
                                    <SoundOutlined aria-hidden />
                                ) : (
                                    <FileTextOutlined aria-hidden />
                                )}
                                <span>{label}</span>
                            </span>
                        </StudioCanvasTooltip>
                        <StudioCanvasTooltip
                            title={translate('components.studio.shell.studio.canvas.assistant.references.fafa75c2', {
                                p0: label ?? ''
                            })}
                        >
                            <button
                                type="button"
                                aria-label={translate(
                                    'components.studio.shell.studio.canvas.assistant.references.fafa75c2',
                                    {p0: label ?? ''}
                                )}
                                disabled={disabled}
                                onClick={() => onRemove(id)}
                            >
                                <CloseOutlined />
                            </button>
                        </StudioCanvasTooltip>
                    </li>
                )
            })}
        </ul>
    )
}
