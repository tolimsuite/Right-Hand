'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, useEffect, useRef, useState} from 'react'
import {CaseMediaImage, CaseMediaLoading} from './case-media-loading'

function AutoplayVideo({src, poster, title}: {src: string; poster?: string; title: string}) {
    const translate = useTranslation()
    const ref = useRef<HTMLVideoElement>(null)
    const attempt = useRef(0)
    const [muted, setMuted] = useState(false)
    const [blocked, setBlocked] = useState(false)
    const [phase, setPhase] = useState<'loading' | 'buffering' | 'ready' | 'error'>('loading')
    const [hasFrame, setHasFrame] = useState(false)
    useEffect(() => {
        const video = ref.current
        if (!video) return
        const generation = ++attempt.current
        const active = () => generation === attempt.current
        void video.play().catch(async (error: unknown) => {
            if (!active()) return
            if ((error as {name?: string}).name === 'NotAllowedError') {
                video.muted = true
                setMuted(true)
                try {
                    await video.play()
                    if (active()) setBlocked(false)
                    return
                } catch {}
            }
            if (active()) setBlocked(true)
        })
        return () => {
            attempt.current += 1
            video.pause()
        }
    }, [src])

    async function playWithSound() {
        const video = ref.current
        if (!video) return
        const generation = ++attempt.current
        video.muted = false
        setMuted(false)
        if (video.error) video.load()
        try {
            await video.play()
            if (generation === attempt.current) setBlocked(false)
        } catch {
            if (generation === attempt.current) setBlocked(true)
        }
    }

    function ready() {
        setHasFrame(true)
        setPhase('ready')
    }

    function retry() {
        setHasFrame(false)
        setPhase('loading')
        setBlocked(false)
        ref.current?.load()
        void playWithSound()
    }

    return (
        <>
            <video
                ref={ref}
                className="case-detail-video case-detail-video--contain"
                src={src}
                poster={poster || undefined}
                style={{opacity: hasFrame ? 1 : 0}}
                aria-label={title}
                controls
                playsInline
                autoPlay
                preload="auto"
                onVolumeChange={(event) => setMuted(event.currentTarget.muted)}
                onLoadedData={ready}
                onCanPlay={ready}
                onPlaying={() => {
                    ready()
                    setBlocked(false)
                }}
                onWaiting={() => setPhase(hasFrame ? 'buffering' : 'loading')}
                onStalled={(event) => {
                    if (!event.currentTarget.paused && event.currentTarget.readyState < 3)
                        setPhase(hasFrame ? 'buffering' : 'loading')
                }}
                onPause={(event) => {
                    if (hasFrame && !event.currentTarget.error && phase !== 'error') setPhase('ready')
                }}
                onError={() => {
                    setPhase('error')
                    setBlocked(false)
                }}
            />
            {phase !== 'ready' ? (
                <CaseMediaLoading
                    label={
                        phase === 'error'
                            ? translate('components.case.case.detail.media.d1589acd')
                            : phase === 'buffering'
                              ? translate('components.case.case.detail.media.86f64ed9')
                              : translate('components.case.case.detail.media.7eaadd70')
                    }
                    compact={phase === 'buffering'}
                    placement="center"
                    error={phase === 'error'}
                    onRetry={phase === 'error' ? retry : undefined}
                />
            ) : null}
            {(blocked || muted) && phase !== 'error' ? (
                <button type="button" className="case-detail-play-action" onClick={() => void playWithSound()}>
                    {blocked
                        ? translate('components.case.case.detail.media.c5c8eda8')
                        : translate('components.case.case.detail.media.d769dc95')}
                </button>
            ) : null}
        </>
    )
}

export function CaseDetailMedia({
    videoUrl,
    imageUrl,
    title,
    aspectRatio = 16 / 9
}: {
    videoUrl?: string
    imageUrl?: string
    title: string
    aspectRatio?: number
}) {
    const translate = useTranslation()
    const ratio = Number.isFinite(aspectRatio) && aspectRatio > 0 ? aspectRatio : 16 / 9
    return (
        <div className="case-detail-video-wrap" style={{'--case-detail-media-ratio': ratio} as CSSProperties}>
            {videoUrl ? (
                <AutoplayVideo key={videoUrl} src={videoUrl} poster={imageUrl} title={title} />
            ) : imageUrl ? (
                <CaseMediaImage src={imageUrl} alt={title} className="case-detail-cover case-detail-cover--contain" />
            ) : (
                <p className="case-detail-media-empty">{translate('components.case.case.detail.media.3567e0ab')}</p>
            )}
        </div>
    )
}
