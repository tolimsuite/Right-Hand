'use client'

import {useTranslation} from '@/locales'
import {CaretRightFilled, PauseOutlined, VideoCameraOutlined} from '@ant-design/icons'
import {useRef, useState} from 'react'
import {ShimmerVideo, type ShimmerVideoHandle} from '@/components/share/media/shimmer-video'

export interface ImportAssetVideoThumbProps {
    src: string
    title: string
}

export function ImportAssetVideoThumb({src, title}: ImportAssetVideoThumbProps) {
    const translate = useTranslation()
    const videoRef = useRef<ShimmerVideoHandle | null>(null)
    const [mediaReady, setMediaReady] = useState(false)
    const [playing, setPlaying] = useState(false)

    async function togglePlayback(event: React.MouseEvent<HTMLButtonElement>) {
        event.preventDefault()
        event.stopPropagation()
        const video = videoRef.current?.videoRef
        if (!video) return
        if (!video.paused) {
            video.pause()
            return
        }
        try {
            await video.play()
            setPlaying(true)
        } catch {
            setPlaying(false)
        }
    }

    return (
        <div className="group relative h-full w-full overflow-hidden bg-[var(--ant-color-bg-layout)]">
            <ShimmerVideo
                ref={videoRef}
                src={src}
                wrapperClass="h-full w-full"
                videoClass="h-full w-full"
                objectFit="cover"
                lazy
                preload="metadata"
                onLoad={() => setMediaReady(true)}
                onPause={() => setPlaying(false)}
                onEnded={() => setPlaying(false)}
                errorSlot={
                    <div className="absolute inset-0 flex items-center justify-center text-4xl text-[var(--ant-color-text-tertiary)]">
                        <VideoCameraOutlined />
                    </div>
                }
            />
            {mediaReady ? (
                <button
                    type="button"
                    className="absolute left-1/2 top-1/2 z-[4] flex h-12 w-12 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full border text-xl text-[var(--ant-color-text-light-solid)] shadow-lg transition hover:scale-105 hover:brightness-110 focus-visible:outline focus-visible:outline-2 focus-visible:outline-[var(--ant-color-primary)]"
                    style={{
                        background: 'color-mix(in srgb, var(--ant-color-bg-spotlight) 65%, transparent)',
                        borderColor: 'color-mix(in srgb, var(--ant-color-white) 70%, transparent)'
                    }}
                    title={
                        playing
                            ? translate('components.steps.import.asset.video.thumb.0ac0ba72', {p0: title ?? ''})
                            : translate('components.steps.import.asset.video.thumb.fee5e5fe', {p0: title ?? ''})
                    }
                    aria-label={
                        playing
                            ? translate('components.steps.import.asset.video.thumb.0ac0ba72', {p0: title ?? ''})
                            : translate('components.steps.import.asset.video.thumb.fee5e5fe', {p0: title ?? ''})
                    }
                    onClick={togglePlayback}
                >
                    {playing ? <PauseOutlined /> : <CaretRightFilled className="ml-0.5" />}
                </button>
            ) : null}
        </div>
    )
}
