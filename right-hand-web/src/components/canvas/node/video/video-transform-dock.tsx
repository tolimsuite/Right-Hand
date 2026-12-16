'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover} from '../../chrome/canvas-popover'
import {
    CheckOutlined,
    CloseOutlined,
    DisconnectOutlined,
    LinkOutlined,
    LoadingOutlined,
    RetweetOutlined
} from '@ant-design/icons'
import {Tooltip} from 'antd'
import {
    forwardRef,
    type PointerEvent as ReactPointerEvent,
    useCallback,
    useEffect,
    useImperativeHandle,
    useLayoutEffect,
    useRef,
    useState
} from 'react'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode, LayerSplitRect, VideoClipRange, VideoClipSession} from '@/types'
import {useVideoTransform} from '@/hooks/studio/use-video-transform'
import {StudioVideoClipTimeline} from '@/components/studio/composer/studio-video-clip-timeline'
import {placeImageEditToolbar} from '@/utils/studio/image-edit-toolbar-layout'
import {applyCropHandleDelta, type CropHandle} from '@/utils/studio/image-ai-tools'
import {createVideoClipRange, normalizeVideoClipRange} from '@/utils/studio/video-clip'
import {editVideoRange, videoCropPixels, videoEditorKeyRange} from '@/utils/studio/video-editing'
import type {VideoClipDockHandle} from './video-clip-dock'
import './video-transform-styles'

const HANDLES: CropHandle[] = ['nw', 'n', 'ne', 'w', 'e', 'sw', 's', 'se']
const SHORTCUTS = [
    ['components.canvas.node.video.video.transform.dock.ff290f96', '←', '→'],
    [
        'components.canvas.node.video.video.transform.dock.d02ca1a3',
        'components.canvas.node.video.video.transform.dock.364c3811'
    ],
    ['components.canvas.node.video.video.transform.dock.11eb50b4', '↑', '↓'],
    ['components.canvas.node.video.video.transform.dock.ef115f44', '⌘/Ctrl + ↑/↓'],
    ['components.canvas.node.video.video.transform.dock.8b580d60', 'I', 'O'],
    ['components.canvas.node.video.video.transform.dock.631bad3b', 'Space'],
    ['components.canvas.node.video.video.transform.dock.d0b5a93e', 'Esc'],
    ['components.canvas.node.video.video.transform.dock.d53d3024', 'Enter']
]

export const VideoTransformDock = forwardRef<
    VideoClipDockHandle,
    {
        node: CanvasNode
        session: VideoClipSession
    }
>(function VideoTransformDock({node, session}, ref) {
    const translate = useTranslation()
    const rootRef = useRef<HTMLDivElement>(null)
    const cropSurfaceRef = useRef<HTMLDivElement>(null)
    const videoRef = useRef<HTMLVideoElement | null>(null)
    const latestSession = useRef(session)
    latestSession.current = session
    const [metadata, setMetadata] = useState({width: 0, height: 0, duration: 0})
    const [playhead, setPlayhead] = useState(0)
    const [helpOpen, setHelpOpen] = useState(false)
    const patch = useUiStore((state) => state.patchVideoClipSession)
    const close = useUiStore((state) => state.closeVideoClipSession)
    const {busy, progress, confirm} = useVideoTransform(node, session)
    const cropMode = session.mode === 'crop'
    const ready = metadata.duration > 0 && metadata.width >= 2 && metadata.height >= 2
    const crop = session.cropRect ?? {x: 0.1, y: 0.1, w: 0.8, h: 0.8}
    const pixels = videoCropPixels(crop, metadata.width, metadata.height)
    const drag = useRef<{
        id: number
        handle: CropHandle | 'move'
        x: number
        y: number
        width: number
        height: number
        rect: LayerSplitRect
    } | null>(null)
    const lastLayout = useRef<Parameters<VideoClipDockHandle['reposition']> | null>(null)

    const reposition = useCallback<VideoClipDockHandle['reposition']>(
        (selection, viewport, preview) => {
            lastLayout.current = [selection, viewport, preview]
            const root = rootRef.current
            if (root) {
                const position = placeImageEditToolbar(selection, viewport, {
                    width: cropMode ? 244 : 960,
                    height: root.getBoundingClientRect().height || 74
                })
                root.style.left = `${position.left}px`
                root.style.top = `${position.top}px`
                root.style.width = `${position.width}px`
            }
            const surface = cropSurfaceRef.current
            if (surface && preview) {
                const ratio = metadata.width / metadata.height || preview.width / preview.height
                const width = Math.min(preview.width, preview.height * ratio)
                const height = width / ratio
                surface.style.left = `${preview.left + (preview.width - width) / 2}px`
                surface.style.top = `${preview.top + (preview.height - height) / 2}px`
                surface.style.width = `${width}px`
                surface.style.height = `${height}px`
            }
        },
        [cropMode, metadata.width, metadata.height]
    )
    useImperativeHandle(ref, () => ({reposition}), [reposition])
    useLayoutEffect(() => {
        if (lastLayout.current) reposition(...lastLayout.current)
    }, [reposition])

    useEffect(() => {
        let frame = 0
        let detach: (() => void) | undefined
        const connect = () => {
            const video = document.querySelector<HTMLVideoElement>(
                `.react-flow__node[data-id="${CSS.escape(node.id)}"] .video-node-preview video`
            )
            if (!video) {
                frame = requestAnimationFrame(connect)
                return
            }
            videoRef.current = video
            video.pause()
            const onMeta = () => {
                if (!Number.isFinite(video.duration) || video.duration <= 0) return
                setMetadata({width: video.videoWidth, height: video.videoHeight, duration: video.duration})
                const current = latestSession.current.range
                if (Math.abs(current.durationSeconds - video.duration) > 0.000001) {
                    const fullRange = current.startSeconds === 0 && current.endSeconds === current.durationSeconds
                    patch({
                        range: fullRange
                            ? createVideoClipRange(video.duration)
                            : normalizeVideoClipRange(current, video.duration)
                    })
                }
            }
            const onTime = () => setPlayhead(video.currentTime)
            const onEnded = () => {
                if (latestSession.current.loopSelection) {
                    video.currentTime = latestSession.current.range.startSeconds
                    void video.play().catch(() => undefined)
                }
            }
            const tick = () => {
                const selection = latestSession.current
                if (
                    !video.paused &&
                    !video.seeking &&
                    selection.loopSelection &&
                    (video.currentTime >= selection.range.endSeconds ||
                        video.currentTime < selection.range.startSeconds)
                ) {
                    video.currentTime = selection.range.startSeconds
                }
                frame = requestAnimationFrame(tick)
            }
            onMeta()
            onTime()
            video.addEventListener('loadedmetadata', onMeta)
            video.addEventListener('timeupdate', onTime)
            video.addEventListener('ended', onEnded)
            frame = requestAnimationFrame(tick)
            detach = () => {
                video.pause()
                video.removeEventListener('loadedmetadata', onMeta)
                video.removeEventListener('timeupdate', onTime)
                video.removeEventListener('ended', onEnded)
            }
        }
        connect()
        return () => {
            cancelAnimationFrame(frame)
            detach?.()
            videoRef.current = null
        }
    }, [node.id, node.data.mediaUrl, patch])

    const changeRange = useCallback(
        (range: VideoClipRange) => {
            if (busy) return
            const previous = latestSession.current.range
            patch({range})
            const video = videoRef.current
            if (video && video.readyState >= 1) {
                const endChanged =
                    range.startSeconds === previous.startSeconds && range.endSeconds !== previous.endSeconds
                video.currentTime = Math.max(
                    0,
                    Math.min(
                        video.duration,
                        endChanged && video.paused ? range.endSeconds - 1 / 30 : range.startSeconds
                    )
                )
            }
        },
        [busy, patch]
    )

    useEffect(() => {
        const onKey = (event: KeyboardEvent) => {
            if (
                event.target instanceof HTMLElement &&
                event.target.closest('input, textarea, select, [contenteditable="true"]')
            )
                return
            const key = event.key.toLowerCase()
            if (
                (key === 'arrowleft' || key === 'arrowright') &&
                event.target instanceof HTMLElement &&
                event.target.closest('.video-clip__handle')
            )
                return
            if (!['escape', 'enter', ' ', 'arrowleft', 'arrowright', 'arrowup', 'arrowdown', 'i', 'o'].includes(key))
                return
            if (cropMode && !['escape', 'enter'].includes(key)) return
            event.preventDefault()
            event.stopImmediatePropagation()
            if (busy) return
            if (key === 'escape') {
                if (helpOpen) setHelpOpen(false)
                else close()
                return
            }
            if (!ready) return
            if (key === 'enter') {
                if (!event.repeat) void confirm()
                return
            }
            const video = videoRef.current
            if (key === ' ') {
                if (video && !event.repeat) {
                    if (video.paused) void video.play().catch(() => undefined)
                    else video.pause()
                }
            } else if (key === 'i' || key === 'o') {
                changeRange(
                    editVideoRange(
                        session.range,
                        key === 'i' ? 'start' : 'end',
                        video?.currentTime ?? 0,
                        Boolean(session.snapToSeconds && !event.shiftKey)
                    )
                )
            } else {
                const step = event.shiftKey ? 1 / 30 : event.ctrlKey || event.metaKey ? 5 : 1
                changeRange(
                    videoEditorKeyRange(
                        session.range,
                        event.key,
                        step,
                        Boolean(session.snapToSeconds && !event.shiftKey)
                    )
                )
            }
        }
        window.addEventListener('keydown', onKey, true)
        return () => window.removeEventListener('keydown', onKey, true)
    }, [busy, changeRange, close, confirm, cropMode, helpOpen, ready, session])

    const beginCrop = (event: ReactPointerEvent<HTMLElement>, handle: CropHandle | 'move') => {
        if (busy || !ready || event.button !== 0) return
        event.preventDefault()
        event.stopPropagation()
        const rect = cropSurfaceRef.current?.getBoundingClientRect()
        if (!rect) return
        event.currentTarget.setPointerCapture(event.pointerId)
        drag.current = {
            id: event.pointerId,
            handle,
            x: event.clientX,
            y: event.clientY,
            width: rect.width,
            height: rect.height,
            rect: crop
        }
    }
    const moveCrop = (event: ReactPointerEvent<HTMLDivElement>) => {
        const active = drag.current
        if (!active || active.id !== event.pointerId) return
        const dx = (event.clientX - active.x) / active.width
        const dy = (event.clientY - active.y) / active.height
        const rect = active.rect
        patch({
            cropRect:
                active.handle === 'move'
                    ? {
                          ...rect,
                          x: Math.max(0, Math.min(1 - rect.w, rect.x + dx)),
                          y: Math.max(0, Math.min(1 - rect.h, rect.y + dy))
                      }
                    : applyCropHandleDelta(rect, active.handle, dx, dy, null)
        })
    }
    const toggleLoop = () => {
        patch({loopSelection: !session.loopSelection})
        const video = videoRef.current
        if (!session.loopSelection && video) {
            video.currentTime = session.range.startSeconds
            void video.play().catch(() => undefined)
        }
    }
    const help = (
        <div className="video-shortcuts">
            <div className="video-shortcuts__heading">
                <strong>{translate('components.canvas.node.video.video.transform.dock.6cc4fb75')}</strong>
                <button
                    aria-label={translate('components.canvas.node.video.video.transform.dock.3e560906')}
                    onClick={() => setHelpOpen(false)}
                >
                    <CloseOutlined />
                </button>
            </div>
            <div className="video-shortcuts__grid">
                {SHORTCUTS.map(([labelKey, ...keys]) => (
                    <div key={labelKey}>
                        <span>{translate(labelKey)}</span>
                        <span>
                            {keys.map((key) => (
                                <kbd key={key}>{translate(key)}</kbd>
                            ))}
                        </span>
                    </div>
                ))}
            </div>
        </div>
    )

    return (
        <>
            {cropMode ? (
                <div
                    ref={cropSurfaceRef}
                    className="video-crop-surface nodrag nopan"
                    style={{left: -9999}}
                    onPointerDown={(event) => event.stopPropagation()}
                    onWheel={(event) => event.stopPropagation()}
                >
                    <div
                        className="video-crop-frame"
                        style={{
                            left: `${crop.x * 100}%`,
                            top: `${crop.y * 100}%`,
                            width: `${crop.w * 100}%`,
                            height: `${crop.h * 100}%`
                        }}
                        onPointerDown={(event) => beginCrop(event, 'move')}
                        onPointerMove={moveCrop}
                        onPointerUp={(event) => {
                            moveCrop(event)
                            drag.current = null
                        }}
                        onPointerCancel={() => {
                            drag.current = null
                        }}
                    >
                        <span className="video-crop-frame__size">
                            {ready
                                ? `${pixels.width} × ${pixels.height}`
                                : translate('components.canvas.node.video.video.transform.dock.e4207d9d')}
                        </span>
                        <div className="video-crop-frame__grid" />
                        {HANDLES.map((handle) => (
                            <button
                                key={handle}
                                type="button"
                                disabled={busy || !ready}
                                className={`video-crop-handle is-${handle}`}
                                aria-label={translate('components.canvas.node.video.video.transform.dock.b446ab6e', {
                                    p0: handle ?? ''
                                })}
                                onPointerDown={(event) => beginCrop(event, handle)}
                            />
                        ))}
                    </div>
                </div>
            ) : null}
            <div
                ref={rootRef}
                className={`video-transform-dock nodrag nopan nowheel${cropMode ? ' is-crop' : ''}`}
                role="toolbar"
                aria-label={
                    cropMode
                        ? translate('components.canvas.node.video.video.transform.dock.a3b0a88a')
                        : translate('components.canvas.node.video.video.transform.dock.4dfe79b9')
                }
                aria-busy={busy}
                style={{left: -9999, top: 0}}
                onPointerDown={(event) => event.stopPropagation()}
                onWheel={(event) => event.stopPropagation()}
            >
                <Tooltip title={translate('components.canvas.node.video.video.transform.dock.42fff6f6')}>
                    <button
                        type="button"
                        disabled={busy}
                        aria-label={translate('components.canvas.node.video.video.transform.dock.87d4519c')}
                        onClick={() => close()}
                    >
                        <CloseOutlined />
                    </button>
                </Tooltip>
                {cropMode ? (
                    <span className="video-transform-dock__size">
                        {ready
                            ? `${pixels.width} × ${pixels.height}`
                            : translate('components.canvas.node.video.video.transform.dock.e4207d9d')}
                    </span>
                ) : (
                    <>
                        <CanvasPopover
                            content={help}
                            open={helpOpen}
                            onOpenChange={setHelpOpen}
                            trigger="click"
                            placement="topLeft"
                            classNames={{root: 'video-shortcuts-popover'}}
                        >
                            <Tooltip title={translate('components.canvas.node.video.video.transform.dock.6cc4fb75')}>
                                <button
                                    type="button"
                                    aria-label={translate('components.canvas.node.video.video.transform.dock.6cc4fb75')}
                                    aria-expanded={helpOpen}
                                >
                                    <svg
                                        width="20"
                                        height="20"
                                        viewBox="0 0 24 24"
                                        fill="none"
                                        stroke="currentColor"
                                        strokeWidth="1.6"
                                        aria-hidden="true"
                                    >
                                        <rect x="2" y="5" width="20" height="14" rx="3" />
                                        <path d="M5 9h2m2 0h2m2 0h2m2 0h2M5 12h2m2 0h2m2 0h2m2 0h2M7 15h10" />
                                    </svg>
                                </button>
                            </Tooltip>
                        </CanvasPopover>
                        <div className="video-transform-dock__timeline" inert={busy || !ready}>
                            <StudioVideoClipTimeline
                                videoUrl={node.data.mediaUrl!}
                                value={session.range}
                                onChange={changeRange}
                                showCount={false}
                                snapToSeconds={session.snapToSeconds}
                                playheadSeconds={playhead}
                            />
                        </div>
                        <Tooltip
                            title={translate('components.canvas.node.video.video.transform.dock.16e40aea', {
                                p0:
                                    (session.snapToSeconds
                                        ? translate('components.canvas.node.video.video.transform.dock.5d549bfd')
                                        : translate('components.canvas.node.video.video.transform.dock.2f4bc44b')) ?? ''
                            })}
                        >
                            <button
                                type="button"
                                disabled={busy}
                                aria-label={translate('components.canvas.node.video.video.transform.dock.96f5d391', {
                                    p0:
                                        (session.snapToSeconds
                                            ? translate('components.canvas.node.video.video.transform.dock.5d549bfd')
                                            : translate(
                                                  'components.canvas.node.video.video.transform.dock.2f4bc44b'
                                              )) ?? ''
                                })}
                                aria-pressed={Boolean(session.snapToSeconds)}
                                onClick={() => patch({snapToSeconds: !session.snapToSeconds})}
                            >
                                {session.snapToSeconds ? <LinkOutlined /> : <DisconnectOutlined />}
                            </button>
                        </Tooltip>
                        <Tooltip
                            title={translate('components.canvas.node.video.video.transform.dock.46554d98', {
                                p0:
                                    (session.loopSelection
                                        ? translate('components.canvas.node.video.video.transform.dock.5d549bfd')
                                        : translate('components.canvas.node.video.video.transform.dock.2f4bc44b')) ?? ''
                            })}
                        >
                            <button
                                type="button"
                                disabled={busy || !ready}
                                aria-label={translate('components.canvas.node.video.video.transform.dock.46554d98', {
                                    p0:
                                        (session.loopSelection
                                            ? translate('components.canvas.node.video.video.transform.dock.5d549bfd')
                                            : translate(
                                                  'components.canvas.node.video.video.transform.dock.2f4bc44b'
                                              )) ?? ''
                                })}
                                aria-pressed={Boolean(session.loopSelection)}
                                onClick={toggleLoop}
                            >
                                <RetweetOutlined />
                            </button>
                        </Tooltip>
                    </>
                )}
                <Tooltip
                    title={
                        busy
                            ? translate('components.canvas.node.video.video.transform.dock.7ca3d374', {
                                  p0: progress ?? ''
                              })
                            : translate('components.canvas.node.video.video.transform.dock.f076eee5')
                    }
                >
                    <button
                        type="button"
                        className="video-transform-dock__submit"
                        disabled={busy || !ready}
                        aria-label={
                            busy
                                ? translate('components.canvas.node.video.video.transform.dock.7ca3d374', {
                                      p0: progress ?? ''
                                  })
                                : translate('components.canvas.node.video.video.transform.dock.3468e03d')
                        }
                        onClick={() => void confirm()}
                    >
                        {busy ? <LoadingOutlined /> : <CheckOutlined />}
                    </button>
                </Tooltip>
                {busy ? (
                    <div
                        className="video-transform-dock__progress"
                        role="progressbar"
                        aria-label={translate('components.canvas.node.video.video.transform.dock.1363fc01')}
                        aria-valuenow={progress}
                        aria-valuemin={0}
                        aria-valuemax={100}
                    >
                        <span style={{width: `${progress}%`}} />
                        <output>{progress}%</output>
                    </div>
                ) : null}
            </div>
        </>
    )
})
