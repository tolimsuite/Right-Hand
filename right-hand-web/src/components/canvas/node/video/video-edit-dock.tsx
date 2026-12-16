'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {
    forwardRef,
    memo,
    type PointerEvent as ReactPointerEvent,
    useCallback,
    useImperativeHandle,
    useRef,
    useState
} from 'react'
import {
    ArrowUpOutlined,
    BorderOutlined,
    CloseOutlined,
    LoadingOutlined,
    QuestionCircleOutlined,
    RedoOutlined,
    SyncOutlined,
    UndoOutlined
} from '@ant-design/icons'
import {message} from 'antd'
import {useVideoOperation} from '@/hooks/studio/use-video-operation'
import {useCanvasModelsByFunc} from '@/hooks/studio/use-catalog'
import {useCanvasVideoToolQuote} from '@/hooks/studio/use-canvas-video-tool-quote'
import {canvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {modelSupportsCapability} from '@/utils/model-capability'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore} from '@/stores/canvas/ui'
import type {LayerSplitRect, VideoEditSession} from '@/types'
import {placeImageEditToolbar} from '@/utils/studio/image-edit-toolbar-layout'
import type {AgentDockRect} from '@/utils/studio/node-agent-dock-layout'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {createId} from '@/utils/studio/graph'
import {
    addVideoSubtitleRegion,
    isVideoSubtitleRectMeaningful,
    normalizeVideoSubtitleRect,
    redoVideoSubtitleSelection,
    resetVideoSubtitleSelection,
    undoVideoSubtitleSelection
} from '@/utils/studio/video-subtitle-selection'
import {StudioCreditMark} from '@/components/studio/composer/studio-credit-send-button'
import {CanvasTooltip} from '../../chrome/canvas-tooltip'
import '@/components/studio/composer/studio-video-tools-styles'

export interface VideoEditDockHandle {
    reposition: (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect?: AgentDockRect | null) => void
}

export const VideoEditDock = memo(
    forwardRef<VideoEditDockHandle>(function VideoEditDock(_, ref) {
        const translate = useTranslation()
        const toolbarRef = useRef<HTMLDivElement>(null)
        const surfaceRef = useRef<HTMLDivElement>(null)
        const session = useUiStore((state) => state.videoEditSession)
        const node = useUiStore((state) => state.nodes.find((item) => item.id === session?.nodeId))

        const reposition = useCallback(
            (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect: AgentDockRect | null = null) => {
                const toolbar = toolbarRef.current
                if (toolbar) {
                    const measured = toolbar.getBoundingClientRect()
                    const position = placeImageEditToolbar(selectionRect, viewportRect, {
                        width: measured.width || 280,
                        height: measured.height || 44
                    })
                    toolbar.style.left = `${position.left}px`
                    toolbar.style.top = `${position.top}px`
                }
                const surface = surfaceRef.current
                if (surface && session?.mode === 'region' && previewRect) {
                    surface.style.left = `${previewRect.left}px`
                    surface.style.top = `${previewRect.top}px`
                    surface.style.width = `${previewRect.width}px`
                    surface.style.height = `${previewRect.height}px`
                    surface.style.visibility = 'visible'
                } else if (surface) {
                    surface.style.visibility = 'hidden'
                }
            },
            [session?.mode]
        )

        useImperativeHandle(ref, () => ({reposition}), [reposition])

        if (!session || !node) return null
        return (
            <>
                {session.mode === 'region' ? (
                    <div
                        ref={surfaceRef}
                        className="video-subtitle-surface nodrag nopan nowheel"
                        style={{visibility: 'hidden'}}
                    >
                        <VideoSubtitleSelectionOverlay session={session} />
                    </div>
                ) : null}
                <div
                    ref={toolbarRef}
                    className="video-edit-dock nodrag nowheel"
                    role="toolbar"
                    aria-label={
                        session.mode === 'auto'
                            ? translate('components.canvas.node.video.video.edit.dock.86b8fcce')
                            : translate('components.canvas.node.video.video.edit.dock.73362fb0')
                    }
                    style={{left: -9999, top: 0}}
                    onPointerDown={(event) => event.stopPropagation()}
                    onWheel={(event) => event.stopPropagation()}
                >
                    <VideoSubtitleToolbar session={session} />
                </div>
            </>
        )
    })
)

function VideoSubtitleSelectionOverlay({session}: {session: VideoEditSession}) {
    const translate = useTranslation()
    const patchSession = useUiStore((state) => state.patchVideoEditSession)
    const [draft, setDraft] = useState<{
        pointerId: number
        start: {x: number; y: number}
        end: {x: number; y: number}
    } | null>(null)

    const pointFromEvent = (event: ReactPointerEvent<HTMLDivElement>) => {
        const rect = event.currentTarget.getBoundingClientRect()
        return {
            x: Math.max(0, Math.min(1, (event.clientX - rect.left) / Math.max(1, rect.width))),
            y: Math.max(0, Math.min(1, (event.clientY - rect.top) / Math.max(1, rect.height)))
        }
    }

    const finish = (event: ReactPointerEvent<HTMLDivElement>) => {
        if (!draft || draft.pointerId !== event.pointerId) return
        const nextRect = normalizeVideoSubtitleRect(draft.start, pointFromEvent(event))
        setDraft(null)
        if (!isVideoSubtitleRectMeaningful(nextRect)) return
        const latest = useUiStore.getState().videoEditSession
        if (!latest || latest.nodeId !== session.nodeId || latest.mode !== 'region') return
        const next = addVideoSubtitleRegion(latest, {id: createId('subtitle-region'), rect: nextRect})
        patchSession(next)
    }

    const draftRect = draft ? normalizeVideoSubtitleRect(draft.start, draft.end) : null
    return (
        <div
            className="video-subtitle-overlay"
            aria-label={translate('components.canvas.node.video.video.edit.dock.7c0c4a67')}
            onPointerDown={(event) => {
                if (event.button !== 0) return
                event.preventDefault()
                event.stopPropagation()
                event.currentTarget.setPointerCapture(event.pointerId)
                const point = pointFromEvent(event)
                setDraft({pointerId: event.pointerId, start: point, end: point})
            }}
            onPointerMove={(event) => {
                if (!draft || draft.pointerId !== event.pointerId) return
                setDraft({...draft, end: pointFromEvent(event)})
            }}
            onPointerUp={finish}
            onPointerCancel={() => setDraft(null)}
        >
            {session.regions.map((region, index) => (
                <SubtitleRegionBox key={region.id} rect={region.rect} label={index + 1} />
            ))}
            {draftRect ? <SubtitleRegionBox rect={draftRect} draft /> : null}
            {!session.regions.length && !draft ? (
                <span className="video-subtitle-overlay__hint">
                    {translate('components.canvas.node.video.video.edit.dock.ff7dd738')}
                </span>
            ) : null}
        </div>
    )
}

function SubtitleRegionBox({rect, label, draft = false}: {rect: LayerSplitRect; label?: number; draft?: boolean}) {
    useTranslation()
    return (
        <span
            className={`video-subtitle-overlay__region${draft ? ' is-draft' : ''}`}
            style={{
                left: `${rect.x * 100}%`,
                top: `${rect.y * 100}%`,
                width: `${rect.w * 100}%`,
                height: `${rect.h * 100}%`
            }}
        >
            {label ? <b>{label}</b> : null}
        </span>
    )
}

function VideoSubtitleToolbar({session}: {session: VideoEditSession}) {
    const translate = useTranslation()
    const node = useUiStore((state) => state.nodes.find((item) => item.id === session.nodeId))
    const closeSession = useUiStore((state) => state.closeVideoEditSession)
    const patchSession = useUiStore((state) => state.patchVideoEditSession)
    const addNode = useUiStore((state) => state.addNode)
    const addConnection = useUiStore((state) => state.addConnection)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const operation = useVideoOperation()
    const canvasRuntime = useCanvasProjectRuntime()
    const pool = useCanvasModelsByFunc(
        'video_subtitle_remove',
        String(canvasRuntime?.project?.projectId || ''),
        Boolean(canvasRuntime)
    )
    const modelCode = pool.data.find((item) => modelSupportsCapability(item, 'video_subtitle_remove'))?.modelCode
    const quote = useCanvasVideoToolQuote(
        canvasRuntime && node && modelCode && (session.mode === 'auto' || session.regions.length > 0)
            ? {
                  source: node,
                  targetNodeId: '',
                  operation: session.mode === 'auto' ? 'REMOVE_SUBTITLE_AUTO' : 'REMOVE_SUBTITLE_REGION',
                  label:
                      session.mode === 'auto'
                          ? translate('components.canvas.node.video.video.edit.dock.cdcd0e3e')
                          : translate('components.canvas.node.video.video.edit.dock.638d6986'),
                  modelCode,
                  regions: session.mode === 'region' ? session.regions : undefined
              }
            : null,
        canvasRuntime
    )
    const quotedCredits = canvasQuoteCredits(quote.quote)
    const quoteError =
        pool.error ||
        quote.error ||
        (quote.quote?.matched === false ? translate('components.canvas.node.video.video.edit.dock.33e56812') : '')
    const submittingRef = useRef(false)

    const applySession = useCallback((next: VideoEditSession) => patchSession(next), [patchSession])

    if (!node) return null
    const submit = async () => {
        if (submittingRef.current || (canvasRuntime && quotedCredits == null)) return
        if (session.mode === 'region' && !session.regions.length) {
            message.warning(translate('components.canvas.node.video.video.edit.dock.e577be78'))
            return
        }
        submittingRef.current = true
        try {
            const label =
                session.mode === 'auto'
                    ? translate('components.canvas.node.video.video.edit.dock.cdcd0e3e')
                    : translate('components.canvas.node.video.video.edit.dock.638d6986')
            const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
            const position = placeNodeWithoutOverlap(
                {x: node.position.x + 330, y: node.position.y},
                {width: 320, height: 180},
                occupied
            )
            const targetId = addNode('video', position, {
                title: label,
                subtitle: translate('components.canvas.node.video.video.edit.dock.9ff1ba15', {
                    p0: node.data.title ?? ''
                }),
                zoneId: node.data.zoneId,
                status: 'queued',
                mediaKind: 'video',
                videoPurpose: 'subtitle_removal',
                composerHidden: true,
                storyboardId: node.data.storyboardId,
                videoToolOptions: {
                    sourceNodeId: node.id,
                    subtitleMode: session.mode,
                    subtitleRegions: session.regions
                },
                resultSummary: translate('components.canvas.node.video.video.edit.dock.5dcc4131', {p0: label ?? ''})
            })
            addConnection({source: node.id, target: targetId, sourceHandle: null, targetHandle: null}, 'reference')
            selectNodes([node.id])
            const ok = await operation.run({
                source: node,
                targetNodeId: targetId,
                operation: session.mode === 'auto' ? 'REMOVE_SUBTITLE_AUTO' : 'REMOVE_SUBTITLE_REGION',
                label,
                modelCode,
                regions: session.mode === 'region' ? session.regions : undefined
            })
            if (!ok) return
            closeSession()
            selectNodes([targetId])
            window.requestAnimationFrame(() => {
                requestNodeToolFocus(targetId)
            })
        } finally {
            submittingRef.current = false
        }
    }

    const updateFromStore = (fn: (value: VideoEditSession) => VideoEditSession) => {
        const latest = useUiStore.getState().videoEditSession
        if (!latest || latest.nodeId !== session.nodeId) return
        applySession(fn(latest))
    }

    return (
        <div className={`video-subtitle-toolbar video-subtitle-toolbar--${session.mode}`}>
            <CanvasTooltip title={translate('components.canvas.node.video.video.edit.dock.5d549bfd')}>
                <button
                    type="button"
                    aria-label={translate('components.canvas.node.video.video.edit.dock.ef54206b')}
                    onClick={() => closeSession()}
                >
                    <CloseOutlined />
                </button>
            </CanvasTooltip>
            <span className="video-subtitle-toolbar__divider" aria-hidden />
            <strong>
                {session.mode === 'auto'
                    ? translate('components.canvas.node.video.video.edit.dock.63a121a3')
                    : translate('components.canvas.node.video.video.edit.dock.638d6986')}
            </strong>
            {session.mode === 'region' ? (
                <>
                    <CanvasTooltip title={translate('components.canvas.node.video.video.edit.dock.ffa3a8f9')}>
                        <button
                            type="button"
                            aria-label={translate('components.canvas.node.video.video.edit.dock.099cf0ad')}
                        >
                            <QuestionCircleOutlined />
                        </button>
                    </CanvasTooltip>
                    <button
                        type="button"
                        className="is-active"
                        aria-label={translate('components.canvas.node.video.video.edit.dock.9a7aaef0')}
                    >
                        <BorderOutlined />
                    </button>
                    <CanvasTooltip title={translate('components.canvas.node.video.video.edit.dock.73078ee0')}>
                        <button
                            type="button"
                            aria-label={translate('components.canvas.node.video.video.edit.dock.da49dbd4')}
                            disabled={!session.historyPast.length}
                            onClick={() => updateFromStore(undoVideoSubtitleSelection)}
                        >
                            <UndoOutlined />
                        </button>
                    </CanvasTooltip>
                    <CanvasTooltip title={translate('components.canvas.node.video.video.edit.dock.b9cbbd39')}>
                        <button
                            type="button"
                            aria-label={translate('components.canvas.node.video.video.edit.dock.7203ebc3')}
                            disabled={!session.historyFuture.length}
                            onClick={() => updateFromStore(redoVideoSubtitleSelection)}
                        >
                            <RedoOutlined />
                        </button>
                    </CanvasTooltip>
                    <CanvasTooltip title={translate('components.canvas.node.video.video.edit.dock.7207c1fd')}>
                        <button
                            type="button"
                            aria-label={translate('components.canvas.node.video.video.edit.dock.20d632b2')}
                            disabled={!session.regions.length}
                            onClick={() => updateFromStore(resetVideoSubtitleSelection)}
                        >
                            <SyncOutlined />
                        </button>
                    </CanvasTooltip>
                </>
            ) : null}
            <span className="video-subtitle-toolbar__cost">
                {!canvasRuntime || (quotedCredits != null && !quoteError) ? (
                    <>
                        <StudioCreditMark />{' '}
                        {canvasRuntime
                            ? quote.quote?.isFree
                                ? translate('components.canvas.node.video.video.edit.dock.1cbbbe94')
                                : translate('components.canvas.node.video.video.edit.dock.5a2f3e19', {
                                      p0: quotedCredits ?? ''
                                  })
                            : translate('components.canvas.node.video.video.edit.dock.803f82a1')}
                    </>
                ) : (
                    '\u00a0'
                )}
            </span>
            <CanvasTooltip
                title={
                    session.mode === 'region' && !session.regions.length
                        ? translate('components.canvas.node.video.video.edit.dock.d6f22866')
                        : quoteError
                          ? translate('components.canvas.node.video.video.edit.dock.b253bf09')
                          : translate('components.canvas.node.video.video.edit.dock.9c92233b')
                }
            >
                <button
                    type="button"
                    className="video-subtitle-toolbar__submit"
                    aria-label={translate('components.canvas.node.video.video.edit.dock.9786e60b')}
                    disabled={
                        operation.busy ||
                        (session.mode === 'region' && !session.regions.length) ||
                        Boolean(canvasRuntime && quotedCredits == null)
                    }
                    onClick={() => {
                        void submit()
                    }}
                >
                    {operation.busy ? <LoadingOutlined spin /> : <ArrowUpOutlined />}
                </button>
            </CanvasTooltip>
        </div>
    )
}

export default VideoEditDock
