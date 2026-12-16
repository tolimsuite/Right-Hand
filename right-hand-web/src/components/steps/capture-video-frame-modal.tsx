'use client'

import {useTranslation} from '@/locales'
import type {ChangeEvent} from 'react'
import {useEffect, useMemo, useRef, useState} from 'react'
import {Button, message, Modal} from 'antd'
import {LeftOutlined, PauseCircleOutlined, PlayCircleOutlined, RightOutlined} from '@ant-design/icons'
import {useCreationStore} from '@/stores/canvas/creation'
import {
    collectOriginalStoryboardVideosFromPanels,
    type StoryboardVideoPick
} from '@/utils/collect-project-storyboard-videos'
import {
    type CapturedVideoFrame,
    captureVideoTimelineFrames,
    captureVideoUrlFrame,
    clampVideoFrameTime
} from '@/utils/video-frame-capture'
import {formatVideoFrameName} from '@/utils/video-frame-name'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {emptyImageIconUrl as emptyImageIconRaw} from '@/utils/empty-image-icon'
import {assetUrl} from '@/utils/asset-url'
import {useVideoPlaybackSpaceShortcut} from '@/hooks/use-video-playback-space-shortcut'
import {ShimmerVideo} from '@/components/share/media/shimmer-video'
import './capture-video-frame-modal-styles'

const emptyImageIconUrl = assetUrl(emptyImageIconRaw)

export interface CaptureVideoFrameModalProps {
    open: boolean
    projectId: number
    episodeId?: number | null
    zIndex?: number
    onOpenChange: (open: boolean) => void
    onCaptured: (payload: CapturedVideoFrame) => void
}

function formatVideoTime(value: number): string {
    const totalMilliseconds = Math.max(0, Math.floor((Number(value) || 0) * 1000))
    const totalSeconds = Math.floor(totalMilliseconds / 1000)
    const minutes = Math.floor(totalSeconds / 60)
    const seconds = totalSeconds % 60
    const milliseconds = totalMilliseconds % 1000
    return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}.${String(milliseconds).padStart(3, '0')}`
}

export function CaptureVideoFrameModal(props: CaptureVideoFrameModalProps) {
    if (!props.open) return null
    return <CaptureVideoFrameSession key={`${props.projectId}:${props.episodeId ?? ''}`} {...props} />
}

function CaptureVideoFrameSession({open, zIndex = 1200, onOpenChange, onCaptured}: CaptureVideoFrameModalProps) {
    const translate = useTranslation()
    const panels = useCreationStore((s) => s.formData.storyboardVideo.panels)
    const videos = useMemo<StoryboardVideoPick[]>(() => collectOriginalStoryboardVideosFromPanels(panels), [panels])

    const [selectedVideoId, setSelectedVideoId] = useState(() => videos[0]?.id || '')
    const selectedVideo = videos.find((video) => video.id === selectedVideoId) || null

    const videoRef = useRef<HTMLVideoElement | null>(null)
    const videoStripRef = useRef<HTMLElement | null>(null)
    const [duration, setDuration] = useState(0)
    const [currentTime, setCurrentTime] = useState(0)
    const captureTimeRef = useRef(0)
    const pendingSeekRef = useRef(false)
    const [videoReady, setVideoReadyState] = useState(false)
    const videoReadyRef = useRef(false)
    const [videoError, setVideoErrorState] = useState(false)
    const videoErrorRef = useRef(false)
    const [isPlaying, setIsPlaying] = useState(false)
    const [confirming, setConfirmingState] = useState(false)
    const confirmingRef = useRef(false)
    const [canScrollLeft, setCanScrollLeft] = useState(false)
    const [canScrollRight, setCanScrollRight] = useState(false)
    const [timelineFrames, setTimelineFrames] = useState<string[]>([])
    const [timelineLoading, setTimelineLoading] = useState(false)
    const timelineProgress = !duration ? 0 : Math.min(100, Math.max(0, (currentTime / duration) * 100))
    const canTogglePlaybackWithSpace = open && videoReady && !videoError && !confirming
    useVideoPlaybackSpaceShortcut(canTogglePlaybackWithSpace, togglePlayback)
    const resizeObserverRef = useRef<ResizeObserver | null>(null)
    const timelineFrameGenerationRef = useRef(0)
    const playbackAnimationFrameRef = useRef<number | null>(null)
    const openRef = useRef(open)

    function setVideoReady(value: boolean) {
        videoReadyRef.current = value
        setVideoReadyState(value)
    }

    function setVideoError(value: boolean) {
        videoErrorRef.current = value
        setVideoErrorState(value)
    }

    function setConfirming(value: boolean) {
        confirmingRef.current = value
        setConfirmingState(value)
    }

    function stopPlaybackProgressAnimation() {
        if (playbackAnimationFrameRef.current == null) return
        window.cancelAnimationFrame(playbackAnimationFrameRef.current)
        playbackAnimationFrameRef.current = null
    }

    function syncPlaybackProgressFrame() {
        const video = videoRef.current
        if (!video || video.paused || video.ended) {
            playbackAnimationFrameRef.current = null
            return
        }
        onTimeUpdate()
        playbackAnimationFrameRef.current = window.requestAnimationFrame(syncPlaybackProgressFrame)
    }

    function startPlaybackProgressAnimation() {
        stopPlaybackProgressAnimation()
        playbackAnimationFrameRef.current = window.requestAnimationFrame(syncPlaybackProgressFrame)
    }

    function syncSelectedVideo() {
        const currentExists = videos.some((video) => video.id === selectedVideoId)
        if (!currentExists) {
            resetVideoState()
            setSelectedVideoId(videos[0]?.id || '')
        }
        requestAnimationFrame(updateScrollState)
    }

    function resetVideoState() {
        stopPlaybackProgressAnimation()
        setDuration(0)
        setCurrentTime(0)
        captureTimeRef.current = 0
        pendingSeekRef.current = false
        setVideoReady(false)
        setVideoError(false)
        setIsPlaying(false)
        timelineFrameGenerationRef.current += 1
        setTimelineFrames([])
        setTimelineLoading(false)
    }

    function selectVideo(id: string) {
        if (selectedVideoId === id) return
        videoRef.current?.pause()
        resetVideoState()
        setSelectedVideoId(id)
    }

    function onLoadedMetadata() {
        const video = videoRef.current
        if (!video) return
        setDuration(Number.isFinite(video.duration) ? Math.max(0, video.duration) : 0)
        captureTimeRef.current = Math.max(0, video.currentTime || 0)
        setCurrentTime(captureTimeRef.current)
        setVideoReady(video.videoWidth > 0 && video.videoHeight > 0)
        setVideoError(false)
    }

    async function refreshTimelineFrames() {
        const sourceUrl = selectedVideo?.url || ''
        const generation = ++timelineFrameGenerationRef.current
        setTimelineFrames([])
        if (!sourceUrl || !videoReadyRef.current || videoErrorRef.current) {
            setTimelineLoading(false)
            return
        }

        setTimelineLoading(true)
        try {
            const frames = await captureVideoTimelineFrames(sourceUrl, {
                count: 10,
                shouldContinue: () => generation === timelineFrameGenerationRef.current && openRef.current
            })
            if (generation === timelineFrameGenerationRef.current) setTimelineFrames(frames)
        } catch (error) {
            if (generation === timelineFrameGenerationRef.current) {
                setTimelineFrames([])
                console.error('[capture-video-frame] timeline frames failed', error)
            }
        } finally {
            if (generation === timelineFrameGenerationRef.current) setTimelineLoading(false)
        }
    }

    function onTimeUpdate() {
        const video = videoRef.current
        if (!video || video.seeking || pendingSeekRef.current) return
        captureTimeRef.current = Math.max(0, video.currentTime || 0)
        setCurrentTime(captureTimeRef.current)
    }

    function onVideoPlay() {
        setIsPlaying(true)
        startPlaybackProgressAnimation()
    }

    function onVideoPause() {
        setIsPlaying(false)
        stopPlaybackProgressAnimation()
        onTimeUpdate()
    }

    function onVideoEnded() {
        setIsPlaying(false)
        stopPlaybackProgressAnimation()
        onTimeUpdate()
    }

    function onVideoError() {
        stopPlaybackProgressAnimation()
        setVideoReady(false)
        setVideoError(true)
        setIsPlaying(false)
    }

    async function togglePlayback() {
        const video = videoRef.current
        if (!video || !videoReadyRef.current || videoErrorRef.current || confirmingRef.current) return
        if (!video.paused) {
            video.pause()
            return
        }
        if (video.ended && duration > 0) video.currentTime = 0
        try {
            await video.play()
        } catch {
            message.error(translate('components.steps.capture.video.frame.modal.8dade868'))
        }
    }

    function setVideoTime(value: number) {
        const video = videoRef.current
        if (!video || !videoReadyRef.current) return
        const safeValue = Math.min(Math.max(0, value), duration || 0)
        pendingSeekRef.current = true
        captureTimeRef.current = safeValue
        video.pause()
        setIsPlaying(false)
        setCurrentTime(safeValue)
        video.currentTime = safeValue
        if (!video.seeking) pendingSeekRef.current = false
    }

    function onScrubInput(event: ChangeEvent<HTMLInputElement>) {
        setVideoTime(Number(event.target.value))
    }

    function seekToBoundary(boundary: 'start' | 'end') {
        if (boundary === 'start') {
            setVideoTime(0)
            return
        }
        setVideoTime(clampVideoFrameTime(duration, duration))
    }

    async function confirmCapture() {
        const video = videoRef.current
        const source = selectedVideo
        if (confirmingRef.current || !video || !source || !videoReady || videoError) return

        setConfirming(true)
        try {
            video.pause()
            const capturedAt = clampVideoFrameTime(captureTimeRef.current, duration)
            const capturedAtMs = Math.max(0, Math.floor(capturedAt * 1000))
            const name = formatVideoFrameName(source.label, capturedAtMs, new Date())
            const file = await captureVideoUrlFrame(source.url, capturedAt, name)
            if (!openRef.current) return
            const url = await uploadImageToOssWithToast(file)
            if (!url || !openRef.current) return
            onCaptured({
                url,
                name,
                sourceVideoId: source.id,
                sourceLabel: source.label,
                capturedAtMs
            })
            onOpenChange(false)
        } catch (error) {
            console.error('[capture-video-frame] capture failed', error)
            if (openRef.current) message.error(translate('components.steps.capture.video.frame.modal.185607da'))
        } finally {
            setConfirming(false)
        }
    }

    function closeModal() {
        if (confirmingRef.current) return
        onOpenChange(false)
    }

    function updateScrollState() {
        const element = videoStripRef.current
        if (!element) {
            setCanScrollLeft(false)
            setCanScrollRight(false)
            return
        }
        const maxScrollLeft = Math.max(0, element.scrollWidth - element.clientWidth)
        setCanScrollLeft(element.scrollLeft > 2)
        setCanScrollRight(maxScrollLeft - element.scrollLeft > 2)
    }

    function scrollVideoStrip(direction: -1 | 1) {
        const element = videoStripRef.current
        if (!element) return
        element.scrollBy({
            left: direction * Math.max(180, element.clientWidth * 0.8),
            behavior: 'smooth'
        })
    }

    function setVideoStripElement(element: HTMLDivElement | null) {
        const previous = videoStripRef.current
        if (previous === element) return
        if (previous) resizeObserverRef.current?.unobserve(previous)
        if (element) resizeObserverRef.current?.observe(element)
        videoStripRef.current = element
        requestAnimationFrame(updateScrollState)
    }

    useEffect(() => {
        syncSelectedVideo()
    }, [videos])

    useEffect(() => {
        openRef.current = true
        if (typeof ResizeObserver !== 'undefined') {
            resizeObserverRef.current = new ResizeObserver(updateScrollState)
            if (videoStripRef.current) resizeObserverRef.current.observe(videoStripRef.current)
        }
        window.addEventListener('resize', updateScrollState)
        return () => {
            openRef.current = false
            timelineFrameGenerationRef.current += 1
            stopPlaybackProgressAnimation()
            videoRef.current?.pause()
            resizeObserverRef.current?.disconnect()
            window.removeEventListener('resize', updateScrollState)
        }
    }, [])

    useEffect(() => {
        if (videoReady && !videoError) void refreshTimelineFrames()
        return () => {
            timelineFrameGenerationRef.current += 1
        }
    }, [selectedVideo?.url, videoReady, videoError])

    return (
        <Modal
            open={open}
            width={1050}
            footer={null}
            zIndex={zIndex}
            closable={!confirming}
            mask={{closable: !confirming}}
            keyboard={!confirming}
            title={translate('components.steps.capture.video.frame.modal.dbab68e2')}
            className="capture-video-frame-modal"
            wrapClassName="create-flow-modal capture-video-frame-modal-wrap"
            onCancel={closeModal}
        >
            <div className="cvfm-content">
                {videos.length > 0 ? (
                    <>
                        <section
                            className="cvfm-picker"
                            aria-label={translate('components.steps.capture.video.frame.modal.7d829fce')}
                        >
                            {canScrollLeft && (
                                <button
                                    type="button"
                                    className="cvfm-scroll-btn cvfm-scroll-btn--left"
                                    aria-label={translate('components.steps.capture.video.frame.modal.1929b977')}
                                    onClick={() => scrollVideoStrip(-1)}
                                >
                                    <LeftOutlined />
                                </button>
                            )}
                            <div ref={setVideoStripElement} className="cvfm-video-strip" onScroll={updateScrollState}>
                                {videos.map((video) => (
                                    <button
                                        key={video.id}
                                        type="button"
                                        className={`cvfm-video-card${selectedVideoId === video.id ? ' is-active' : ''}`}
                                        title={video.label}
                                        onClick={() => selectVideo(video.id)}
                                    >
                                        <ShimmerVideo
                                            src={video.url}
                                            videoClass="cvfm-video-card__media"
                                            wrapperClass="cvfm-video-card__shimmer"
                                            objectFit="cover"
                                            preload="metadata"
                                            revealDirection="fade"
                                            minShimmerMs={220}
                                        />
                                        <span className="cvfm-video-card__label">{video.label}</span>
                                    </button>
                                ))}
                            </div>
                            {canScrollRight && (
                                <button
                                    type="button"
                                    className="cvfm-scroll-btn cvfm-scroll-btn--right"
                                    aria-label={translate('components.steps.capture.video.frame.modal.f1fcb1b1')}
                                    onClick={() => scrollVideoStrip(1)}
                                >
                                    <RightOutlined />
                                </button>
                            )}
                        </section>

                        <section className="cvfm-preview">
                            {selectedVideo && (
                                <video
                                    key={`${selectedVideo.id}-${selectedVideo.url}`}
                                    ref={videoRef}
                                    className="cvfm-preview__video"
                                    src={selectedVideo.url}
                                    poster={selectedVideo.poster}
                                    playsInline
                                    preload="auto"
                                    aria-label={translate('components.steps.capture.video.frame.modal.b31d916a')}
                                    onClick={togglePlayback}
                                    onLoadedMetadata={onLoadedMetadata}
                                    onTimeUpdate={onTimeUpdate}
                                    onSeeked={() => {
                                        pendingSeekRef.current = false
                                        onTimeUpdate()
                                    }}
                                    onPlay={onVideoPlay}
                                    onPause={onVideoPause}
                                    onEnded={onVideoEnded}
                                    onError={onVideoError}
                                />
                            )}
                            {selectedVideo && videoReady && !videoError && !isPlaying && (
                                <button
                                    type="button"
                                    className="dubbing-video-play-btn dubbing-video-play-btn--card"
                                    aria-label={translate('components.steps.capture.video.frame.modal.c5c8eda8')}
                                    onClick={togglePlayback}
                                />
                            )}
                            {videoError && (
                                <div className="cvfm-preview__error">
                                    <img
                                        src={emptyImageIconUrl}
                                        alt=""
                                        className="empty-image-icon empty-image-icon--md"
                                    />
                                    <span>{translate('components.steps.capture.video.frame.modal.f45e854a')}</span>
                                </div>
                            )}
                        </section>

                        <section
                            className="cvfm-timeline"
                            aria-label={translate('components.steps.capture.video.frame.modal.aa2ae338')}
                        >
                            <div className="cvfm-timeline__main">
                                <button
                                    type="button"
                                    className="cvfm-play-btn"
                                    disabled={!videoReady || videoError}
                                    aria-label={
                                        isPlaying
                                            ? translate('components.steps.capture.video.frame.modal.0185c61e')
                                            : translate('components.steps.capture.video.frame.modal.c5c8eda8')
                                    }
                                    onClick={togglePlayback}
                                >
                                    {isPlaying ? <PauseCircleOutlined /> : <PlayCircleOutlined />}
                                </button>
                                <div
                                    className={`cvfm-filmstrip${!videoReady || videoError ? ' is-disabled' : ''}${timelineLoading ? ' is-loading' : ''}`}
                                >
                                    {timelineFrames.map((frame, index) => (
                                        <span
                                            key={`${selectedVideoId}-${index}`}
                                            className="cvfm-filmstrip__frame"
                                            style={{backgroundImage: `url(${frame})`}}
                                        />
                                    ))}
                                    {timelineFrames.length === 0 && (
                                        <span
                                            className={`cvfm-filmstrip__placeholder${timelineLoading ? ' is-loading' : ''}`}
                                        />
                                    )}
                                    <span className="cvfm-filmstrip__playhead" style={{left: `${timelineProgress}%`}} />
                                    <input
                                        className="cvfm-filmstrip__input"
                                        type="range"
                                        min={0}
                                        max={duration || 0}
                                        step={0.001}
                                        value={currentTime}
                                        disabled={!videoReady || videoError}
                                        aria-label={translate('components.steps.capture.video.frame.modal.7775b998')}
                                        onChange={onScrubInput}
                                    />
                                </div>
                                <span className="cvfm-time">{formatVideoTime(currentTime)}</span>
                            </div>
                            <div className="cvfm-timeline__quick">
                                <span>{translate('components.steps.capture.video.frame.modal.4b6b9eff')}</span>
                                <button
                                    type="button"
                                    className="cvfm-boundary-btn"
                                    disabled={!videoReady || videoError}
                                    onClick={() => seekToBoundary('start')}
                                >
                                    {translate('components.steps.capture.video.frame.modal.b562915a')}
                                </button>
                                <button
                                    type="button"
                                    className="cvfm-boundary-btn"
                                    disabled={!videoReady || videoError}
                                    onClick={() => seekToBoundary('end')}
                                >
                                    {translate('components.steps.capture.video.frame.modal.f38a87a5')}
                                </button>
                            </div>
                        </section>
                    </>
                ) : (
                    <div className="cvfm-empty">
                        <img src={emptyImageIconUrl} alt="" className="empty-image-icon empty-image-icon--xl" />
                        <p>{translate('components.steps.capture.video.frame.modal.6086abfe')}</p>
                        <span>{translate('components.steps.capture.video.frame.modal.4b36d154')}</span>
                    </div>
                )}

                <footer className="cvfm-footer">
                    <Button className="cvfm-cancel-btn" disabled={confirming} onClick={closeModal}>
                        {translate('components.steps.capture.video.frame.modal.000894d0')}
                    </Button>
                    <Button
                        type="primary"
                        className="cvfm-confirm-btn"
                        loading={confirming}
                        disabled={!selectedVideo || !videoReady || videoError}
                        onClick={confirmCapture}
                    >
                        {translate('components.steps.capture.video.frame.modal.499885b9')}
                    </Button>
                </footer>
            </div>
        </Modal>
    )
}

export default CaptureVideoFrameModal
