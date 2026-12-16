'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useRef} from 'react'
import type {ShimmerVideoHandle} from '@/components/share/media/shimmer-video'
import {downloadMediaFileWithToast} from '@/utils/media-file-download'
import {useMirrored} from './use-mirrored'

export function useDubbingHeroVideo(options: {getPreviewUrl: () => string; getDownloadName: () => string}) {
    const translate = useTranslation()
    const heroVideoComponentRef = useRef<ShimmerVideoHandle | null>(null)
    const heroVideoPlaying = useMirrored(false)
    const heroVideoMediaReady = useMirrored(false)

    const optionsRef = useRef(options)
    optionsRef.current = options

    function resolveHeroVideoEl(): HTMLVideoElement | null {
        const el = heroVideoComponentRef.current?.videoRef
        return el instanceof HTMLVideoElement ? el : null
    }

    function markHeroVideoMediaReady() {
        heroVideoMediaReady.set(true)
    }

    function pauseHeroVideoPlayback() {
        heroVideoPlaying.set(false)
        const videoEl = resolveHeroVideoEl()
        if (!videoEl) return
        videoEl.pause()
        videoEl.currentTime = 0
        videoEl.muted = true
    }

    function resetHeroVideoPreviewState() {
        heroVideoPlaying.set(false)
        heroVideoMediaReady.set(false)
        pauseHeroVideoPlayback()
    }

    async function toggleHeroVideoPlayback() {
        const url = optionsRef.current.getPreviewUrl()
        if (!url) return

        const videoEl = resolveHeroVideoEl()
        if (!videoEl) return

        if (!videoEl.paused) {
            videoEl.pause()
            videoEl.muted = true
            heroVideoPlaying.set(false)
            return
        }

        if (videoEl.ended) videoEl.currentTime = 0
        videoEl.muted = false
        heroVideoPlaying.set(true)
        try {
            await videoEl.play()
        } catch {
            heroVideoPlaying.set(false)
            videoEl.muted = true
            message.warning(translate('components.steps.edit.storyboard.dubbing.use.dubbing.hero.video.4f0df98c'))
        }
    }

    function onHeroVideoEnded() {
        heroVideoPlaying.set(false)
        const videoEl = resolveHeroVideoEl()
        if (!videoEl) return
        videoEl.muted = true
        videoEl.currentTime = 0
    }

    function onHeroVideoPause() {
        const videoEl = resolveHeroVideoEl()
        if (!videoEl || !videoEl.paused || !heroVideoPlaying.get()) return
        heroVideoPlaying.set(false)
        videoEl.muted = true
    }

    async function handleFullscreenHeroVideo() {
        const videoEl = resolveHeroVideoEl()
        if (!videoEl) return
        try {
            if (videoEl.paused) {
                videoEl.muted = false
                heroVideoPlaying.set(true)
                await videoEl.play()
            }
            await videoEl.requestFullscreen()
        } catch {
            message.warning(translate('components.steps.edit.storyboard.dubbing.use.dubbing.hero.video.7cad8a00'))
        }
    }

    function downloadPreviewVideo() {
        const url = optionsRef.current.getPreviewUrl()
        if (!url) {
            message.warning(translate('components.steps.edit.storyboard.dubbing.use.dubbing.hero.video.fe462855'))
            return
        }
        void downloadMediaFileWithToast(
            url,
            optionsRef.current.getDownloadName(),
            translate('components.steps.edit.storyboard.dubbing.use.dubbing.hero.video.f0387568')
        )
    }

    return {
        heroVideoComponentRef,
        heroVideoPlaying,
        heroVideoMediaReady,
        markHeroVideoMediaReady,
        pauseHeroVideoPlayback,
        resetHeroVideoPreviewState,
        toggleHeroVideoPlayback,
        onHeroVideoEnded,
        onHeroVideoPause,
        handleFullscreenHeroVideo,
        downloadPreviewVideo
    }
}
