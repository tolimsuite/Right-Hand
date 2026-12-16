'use client'

import {useTranslation} from '@/locales'
import type {MouseEvent, RefObject} from 'react'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {
    AudioMutedOutlined,
    CameraOutlined,
    DownloadOutlined,
    ExpandAltOutlined,
    PauseOutlined,
    PlayCircleOutlined,
    SoundOutlined
} from '@ant-design/icons'
import type {MenuProps} from 'antd'
import {Dropdown, Tooltip} from 'antd'
import {resolveMediaPlaybackUrl} from '@/utils/media-fetch'
import {inspectMediaUrl} from '@/utils/media-url-policy'
import {isImagePreviewUrl} from '../media-preview'
import {useUiStore} from '@/stores/canvas/ui'
import {useMediaInView} from '@/hooks/studio/use-media-in-view'
import {NodeMediaPlaceholder} from '../node-media-placeholder'

function formatPlaybackClock(seconds: number): string {
    const safe = Number.isFinite(seconds) ? Math.max(0, seconds) : 0
    const minutes = Math.floor(safe / 60)
    const secs = Math.floor(safe % 60)
    return `${minutes}:${String(secs).padStart(2, '0')}`
}

export function VideoNodePreview({
    nodeId,
    mediaUrl,
    directPlayback,
    title,
    videoRef,
    captureBusy,
    onIntrinsicSize,
    onPreview,
    onDownload,
    onCaptureFirst,
    onCaptureCurrent,
    onCaptureLast
}: {
    nodeId?: string
    mediaUrl: string
    directPlayback?: boolean
    title: string
    videoRef?: RefObject<HTMLVideoElement | null>
    captureBusy?: boolean
    onIntrinsicSize?: (width: number, height: number) => void
    onPreview: () => void
    onDownload?: () => void
    onCaptureFirst?: () => void
    onCaptureCurrent?: () => void
    onCaptureLast?: () => void
}) {
    const translate = useTranslation()
    const editing = useUiStore((state) => Boolean(nodeId && state.videoClipSession?.nodeId === nodeId))
    const posterOnly = isImagePreviewUrl(mediaUrl)
    const playbackUrl =
        posterOnly || directPlayback
            ? inspectMediaUrl(mediaUrl).allowed
                ? mediaUrl
                : ''
            : resolveMediaPlaybackUrl(mediaUrl)
    const localVideoRef = useRef<HTMLVideoElement | null>(null)
    const previewRef = useRef<HTMLDivElement | null>(null)
    const inlinePoster = posterOnly && /^data:image\//i.test(playbackUrl)
    const previewRequested = useMediaInView(previewRef, Boolean(directPlayback) && !inlinePoster)
    const [load, setLoad] = useState<{url: string; failed: boolean} | null>(null)
    const [posterAttempt, setPosterAttempt] = useState(0)
    const mediaSettled = load?.url === playbackUrl
    const mediaFailed = mediaSettled && load.failed
    const [hovered, setHovered] = useState(false)
    const hoveredRef = useRef(false)
    const [captureMenuOpen, setCaptureMenuOpen] = useState(false)
    const [playing, setPlaying] = useState(false)
    const [muted, setMuted] = useState(false)
    const [currentTime, setCurrentTime] = useState(0)
    const [duration, setDuration] = useState(0)

    const assignVideoRef = useCallback(
        (node: HTMLVideoElement | null) => {
            localVideoRef.current = node
            if (videoRef) videoRef.current = node
        },
        [videoRef]
    )

    const getVideo = useCallback(() => localVideoRef.current ?? videoRef?.current ?? null, [videoRef])

    const captureMenu: MenuProps = useMemo(
        () => ({
            className: 'toolbar-more-menu toolbar-more-menu--canvas',
            selectable: false,
            items: [
                onCaptureFirst
                    ? {
                          key: 'first',
                          label: translate('components.canvas.node.video.video.node.preview.cb541a84')
                      }
                    : null,
                onCaptureCurrent
                    ? {
                          key: 'current',
                          label: translate('components.canvas.node.video.video.node.preview.83474218')
                      }
                    : null,
                onCaptureLast
                    ? {
                          key: 'last',
                          label: translate('components.canvas.node.video.video.node.preview.6bf0fda3')
                      }
                    : null
            ].filter((item) => item !== null),
            onClick: ({key}) => {
                if (key === 'first') onCaptureFirst?.()
                if (key === 'current') onCaptureCurrent?.()
                if (key === 'last') onCaptureLast?.()
            }
        }),
        [onCaptureCurrent, onCaptureFirst, onCaptureLast, translate]
    )

    const hasCaptureMenu = !posterOnly && captureMenu.items && captureMenu.items.length > 0

    const syncFromVideo = useCallback((video: HTMLVideoElement) => {
        setCurrentTime(Number.isFinite(video.currentTime) ? video.currentTime : 0)
        setDuration(Number.isFinite(video.duration) ? video.duration : 0)
        setPlaying(!video.paused && !video.ended)
        setMuted(video.muted)
    }, [])

    useEffect(() => {
        if (posterOnly) return
        const video = getVideo()
        if (!video) return

        const onTimeUpdate = () => syncFromVideo(video)
        const onMeta = () => syncFromVideo(video)
        const onLoadedMeta = () => syncFromVideo(video)
        const onPlay = () => setPlaying(true)
        const onPause = () => setPlaying(false)
        const onVolume = () => setMuted(video.muted)
        const onEnded = () => {
            setPlaying(false)
            setCurrentTime(Number.isFinite(video.duration) ? video.duration : video.currentTime)
        }

        syncFromVideo(video)
        video.addEventListener('timeupdate', onTimeUpdate)
        video.addEventListener('loadedmetadata', onLoadedMeta)
        video.addEventListener('durationchange', onMeta)
        video.addEventListener('play', onPlay)
        video.addEventListener('pause', onPause)
        video.addEventListener('volumechange', onVolume)
        video.addEventListener('ended', onEnded)
        return () => {
            video.removeEventListener('timeupdate', onTimeUpdate)
            video.removeEventListener('loadedmetadata', onLoadedMeta)
            video.removeEventListener('durationchange', onMeta)
            video.removeEventListener('play', onPlay)
            video.removeEventListener('pause', onPause)
            video.removeEventListener('volumechange', onVolume)
            video.removeEventListener('ended', onEnded)
        }
    }, [getVideo, posterOnly, playbackUrl, syncFromVideo])

    const playVideo = useCallback(async () => {
        const video = getVideo()
        if (!video) return
        try {
            await video.play()
        } catch {
            video.muted = true
            setMuted(true)
            try {
                await video.play()
            } catch {}
        }
    }, [getVideo])

    const pauseAndReset = useCallback(() => {
        const video = getVideo()
        if (!video) return
        video.pause()
        try {
            video.currentTime = 0
        } catch {}
        setPlaying(false)
        setCurrentTime(0)
    }, [getVideo])

    const handlePointerEnter = useCallback(() => {
        if (posterOnly || hoveredRef.current || (directPlayback && previewRef.current?.closest('.is-viewport-moving')))
            return
        hoveredRef.current = true
        setHovered(true)
        if (editing) return
        void playVideo()
    }, [directPlayback, editing, playVideo, posterOnly])

    const handlePointerLeave = useCallback(() => {
        if (posterOnly) return
        hoveredRef.current = false
        if (captureMenuOpen) return
        setHovered(false)
        if (editing) return
        pauseAndReset()
    }, [captureMenuOpen, editing, pauseAndReset, posterOnly])

    const handleCaptureMenuOpenChange = useCallback(
        (open: boolean) => {
            setCaptureMenuOpen(open)
            if (!open && !hoveredRef.current) {
                setHovered(false)
                if (!editing) pauseAndReset()
            }
        },
        [editing, pauseAndReset]
    )

    const togglePlay = useCallback(
        (event: MouseEvent) => {
            event.stopPropagation()
            const video = getVideo()
            if (!video) return
            if (video.paused || video.ended) void playVideo()
            else video.pause()
        },
        [getVideo, playVideo]
    )

    const toggleMute = useCallback(
        (event: MouseEvent) => {
            event.stopPropagation()
            const video = getVideo()
            if (!video) return
            video.muted = !video.muted
            setMuted(video.muted)
        },
        [getVideo]
    )

    const seekTo = useCallback(
        (ratio: number) => {
            const video = getVideo()
            if (!video || !Number.isFinite(video.duration) || video.duration <= 0) return
            const next = Math.min(Math.max(ratio, 0), 1) * video.duration
            video.currentTime = next
            setCurrentTime(next)
        },
        [getVideo]
    )

    const progress = duration > 0 ? Math.min(Math.max(currentTime / duration, 0), 1) : 0

    return (
        <div
            ref={previewRef}
            className={`image-node-preview video-node-preview node-card__preview${posterOnly ? ' node-card__preview--video-poster' : ' video-node-preview--playable'}${hovered ? ' is-hovered' : ''}`}
            onPointerEnter={handlePointerEnter}
            onPointerMove={directPlayback ? handlePointerEnter : undefined}
            onPointerLeave={handlePointerLeave}
            onDoubleClick={(event) => {
                if (posterOnly) return
                event.stopPropagation()
                onPreview()
            }}
        >
            {posterOnly ? (
                <img
                    key={posterAttempt}
                    src={previewRequested ? playbackUrl : undefined}
                    alt={translate('components.canvas.node.video.video.node.preview.1cc56feb', {p0: title ?? ''})}
                    draggable={false}
                    decoding={directPlayback ? 'async' : 'auto'}
                    onLoad={(event) => {
                        if (directPlayback) setLoad({url: playbackUrl, failed: false})
                        onIntrinsicSize?.(event.currentTarget.naturalWidth, event.currentTarget.naturalHeight)
                    }}
                    onError={() => {
                        if (directPlayback) setLoad({url: playbackUrl, failed: true})
                    }}
                />
            ) : (
                <video
                    ref={assignVideoRef}
                    src={playbackUrl || undefined}
                    playsInline
                    preload={!previewRequested && !hovered && !editing ? 'none' : 'metadata'}
                    muted={muted}
                    aria-label={translate('components.canvas.node.video.video.node.preview.1539864c', {
                        p0: title ?? ''
                    })}
                    onLoadedData={() => {
                        if (directPlayback) setLoad({url: playbackUrl, failed: false})
                    }}
                    onError={() => {
                        if (directPlayback) setLoad({url: playbackUrl, failed: true})
                    }}
                    onLoadedMetadata={(event) =>
                        onIntrinsicSize?.(event.currentTarget.videoWidth, event.currentTarget.videoHeight)
                    }
                >
                    {translate('components.canvas.node.video.video.node.preview.f14a595b')}
                </video>
            )}
            {directPlayback && (!mediaSettled || mediaFailed || !playbackUrl) ? (
                <NodeMediaPlaceholder
                    kind="video"
                    failed={mediaFailed || !playbackUrl}
                    onRetry={
                        playbackUrl
                            ? () => {
                                  setLoad(null)
                                  if (posterOnly) setPosterAttempt((attempt) => attempt + 1)
                                  else getVideo()?.load()
                              }
                            : undefined
                    }
                />
            ) : null}
            {posterOnly ? (
                <button
                    type="button"
                    className="video-node-preview__play nodrag"
                    aria-label={translate('components.canvas.node.video.video.node.preview.d5a81ca7', {
                        p0: title ?? ''
                    })}
                    onClick={(event) => {
                        event.stopPropagation()
                        onPreview()
                    }}
                >
                    <PlayCircleOutlined />
                    <span className="node-card__video-placeholder">
                        {translate('components.canvas.node.video.video.node.preview.b9496cca')}
                    </span>
                </button>
            ) : null}
            <div className="image-node-preview__actions nodrag">
                <Tooltip title={translate('components.canvas.node.video.video.node.preview.953be6bc')}>
                    <button
                        type="button"
                        className="image-node-preview__action"
                        aria-label={translate('components.canvas.node.video.video.node.preview.953be6bc')}
                        onClick={(event) => {
                            event.stopPropagation()
                            onPreview()
                        }}
                    >
                        <ExpandAltOutlined />
                    </button>
                </Tooltip>
                {onDownload ? (
                    <Tooltip title={translate('components.canvas.node.video.video.node.preview.8bc55578')}>
                        <button
                            type="button"
                            className="image-node-preview__action"
                            aria-label={translate('components.canvas.node.video.video.node.preview.a2bc5d6e')}
                            onClick={(event) => {
                                event.stopPropagation()
                                onDownload()
                            }}
                        >
                            <DownloadOutlined />
                        </button>
                    </Tooltip>
                ) : null}
            </div>
            {!posterOnly ? (
                <div
                    className={`video-node-preview__bar nodrag nopan nowheel${hovered || editing ? ' is-visible' : ''}`}
                    onPointerDown={(event) => event.stopPropagation()}
                >
                    <button
                        type="button"
                        className="video-node-preview__bar-btn"
                        aria-label={
                            playing
                                ? translate('components.canvas.node.video.video.node.preview.706a8603')
                                : translate('components.canvas.node.video.video.node.preview.556ae3cc')
                        }
                        onClick={togglePlay}
                    >
                        {playing ? <PauseOutlined /> : <PlayCircleOutlined />}
                    </button>
                    <span className="video-node-preview__time">{formatPlaybackClock(currentTime)}</span>
                    <input
                        type="range"
                        className="video-node-preview__seek"
                        min={0}
                        max={1}
                        step={0.001}
                        value={progress}
                        aria-label={translate('components.canvas.node.video.video.node.preview.9da14632')}
                        onChange={(event) => seekTo(Number(event.currentTarget.value))}
                    />
                    <span className="video-node-preview__time">{formatPlaybackClock(duration)}</span>
                    <button
                        type="button"
                        className="video-node-preview__bar-btn"
                        aria-label={
                            muted
                                ? translate('components.canvas.node.video.video.node.preview.ab7216fc')
                                : translate('components.canvas.node.video.video.node.preview.ea7e1e03')
                        }
                        onClick={toggleMute}
                    >
                        {muted ? <AudioMutedOutlined /> : <SoundOutlined />}
                    </button>
                    {hasCaptureMenu ? (
                        <Dropdown
                            menu={captureMenu}
                            trigger={['click']}
                            placement="topRight"
                            open={captureMenuOpen}
                            onOpenChange={handleCaptureMenuOpenChange}
                        >
                            <button
                                type="button"
                                className="video-node-preview__bar-btn"
                                aria-label={translate('components.canvas.node.video.video.node.preview.95247f85')}
                                disabled={captureBusy}
                                onClick={(event) => event.stopPropagation()}
                            >
                                <CameraOutlined />
                            </button>
                        </Dropdown>
                    ) : null}
                </div>
            ) : null}
        </div>
    )
}
