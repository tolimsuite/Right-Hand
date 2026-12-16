'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {CloseOutlined} from '@ant-design/icons'
import {forwardRef, memo, useCallback, useImperativeHandle, useRef} from 'react'
import {message} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import {placeImageEditToolbar} from '@/utils/studio/image-edit-toolbar-layout'
import type {AgentDockRect} from '@/utils/studio/node-agent-dock-layout'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {StudioVideoClipTimeline} from '@/components/studio/composer/studio-video-clip-timeline'
import {VideoTransformDock} from './video-transform-dock'
import {videoOperationPromptLead} from '@/utils/studio/video-operation-prompt'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'

export interface VideoClipDockHandle {
    reposition: (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect?: AgentDockRect | null) => void
}

export const VideoClipDock = memo(
    forwardRef<VideoClipDockHandle>(function VideoClipDock(_, ref) {
        const translate = useTranslation()
        const rootRef = useRef<HTMLDivElement>(null)
        const transformRef = useRef<VideoClipDockHandle>(null)
        const session = useUiStore((state) => state.videoClipSession)
        const node = useUiStore((state) => state.nodes.find((item) => item.id === session?.nodeId))
        const patchSession = useUiStore((state) => state.patchVideoClipSession)
        const closeSession = useUiStore((state) => state.closeVideoClipSession)
        const addNode = useUiStore((state) => state.addNode)
        const addConnection = useUiStore((state) => state.addConnection)
        const selectNodes = useUiStore((state) => state.selectNodes)

        const reposition = useCallback(
            (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect?: AgentDockRect | null) => {
                transformRef.current?.reposition(selectionRect, viewportRect, previewRect)
                const root = rootRef.current
                if (!root) return
                const measured = root.getBoundingClientRect()
                const position = placeImageEditToolbar(selectionRect, viewportRect, {
                    width: measured.width || 520,
                    height: measured.height || 70
                })
                root.style.left = `${position.left}px`
                root.style.top = `${position.top}px`
            },
            []
        )

        useImperativeHandle(ref, () => ({reposition}), [reposition])

        if (!session || !node || !node.data.mediaUrl) return null
        if (session.mode === 'trim' || session.mode === 'crop') {
            return (
                <VideoTransformDock
                    key={`${node.id}:${session.mode}`}
                    ref={transformRef}
                    node={node}
                    session={session}
                />
            )
        }

        const confirmContinuation = () => {
            const source = useUiStore.getState().nodes.find((item) => item.id === session.nodeId)
            if (!source?.data.mediaUrl) {
                message.warning(translate('components.canvas.node.video.video.clip.dock.bf5fd8f3'))
                closeSession()
                return
            }
            const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
            const position = placeNodeWithoutOverlap(
                {x: source.position.x + 350, y: source.position.y},
                {width: 320, height: 180},
                occupied
            )
            const promptContext = videoOperationPromptLead('continuation', source.data.title)
            const targetId = addNode('video', position, {
                title: translate('components.canvas.node.video.video.clip.dock.f82bd2d6', {
                    p0: source.data.title ?? ''
                }),
                subtitle: translate('components.canvas.node.video.video.clip.dock.9ff1ba15', {
                    p0: source.data.title ?? ''
                }),
                zoneId: source.data.zoneId,
                status: 'empty',
                mediaKind: 'video',
                prompt: promptContext,
                composerRefs: [{...nodeToComposerRef(source), channel: 'mention'}],
                videoPurpose: 'continuation',
                composerHidden: false,
                storyboardId: source.data.storyboardId,
                videoToolOptions: {
                    sourceNodeId: source.id,
                    clipRange: session.range,
                    promptContext
                },
                resultSummary: translate('components.canvas.node.video.video.clip.dock.68dad82f')
            })
            addConnection({source: source.id, target: targetId, sourceHandle: null, targetHandle: null}, 'reference')
            closeSession()
            selectNodes([targetId])
            window.requestAnimationFrame(() => {
                requestNodeToolFocus(targetId)
            })
        }

        return (
            <div
                ref={rootRef}
                className="video-clip-dock nodrag nopan nowheel"
                role="toolbar"
                aria-label={translate('components.canvas.node.video.video.clip.dock.0ee2185e')}
                style={{left: -9999, top: 0}}
                onPointerDown={(event) => event.stopPropagation()}
                onWheel={(event) => event.stopPropagation()}
            >
                <button
                    type="button"
                    className="video-clip-dock__close"
                    aria-label={translate('components.canvas.node.video.video.clip.dock.a9028eb6')}
                    onClick={() => closeSession()}
                >
                    <CloseOutlined />
                </button>
                <StudioVideoClipTimeline
                    videoUrl={node.data.mediaUrl}
                    value={session.range}
                    showCount={false}
                    onChange={(range) => patchSession({range})}
                />
                <button type="button" className="video-clip-dock__confirm" onClick={confirmContinuation}>
                    {translate('components.canvas.node.video.video.clip.dock.32b633d0')}
                </button>
            </div>
        )
    })
)
