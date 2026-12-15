'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {shouldShowPreviewReadyOverlay} from '@/utils/preview-player-poster'

const FADE_MS = 180

export function usePreviewPlayerReadyOverlay(deps: {
    scopeKey: string
    timelineLoading: boolean
    videoClipCount: number
    hasPlayableAtCurrentTime: boolean
    frameReady: boolean
    posterUrl: string
}) {
    const translate = useTranslation()
    const shouldShow = shouldShowPreviewReadyOverlay({
        timelineLoading: deps.timelineLoading,
        videoClipCount: deps.videoClipCount,
        hasPlayableAtCurrentTime: deps.hasPlayableAtCurrentTime,
        frameReady: deps.frameReady
    })

    const [overlayMounted, setOverlayMounted] = useState(shouldShow)
    const [overlayOpaque, setOverlayOpaque] = useState(shouldShow)
    const fadeTimerRef = useRef<number | null>(null)
    const shouldShowRef = useRef(shouldShow)
    shouldShowRef.current = shouldShow

    function clearFadeTimer() {
        if (fadeTimerRef.current != null) {
            window.clearTimeout(fadeTimerRef.current)
            fadeTimerRef.current = null
        }
    }

    useEffect(() => {
        if (shouldShow) {
            clearFadeTimer()
            setOverlayMounted(true)
            setOverlayOpaque(true)
            return
        }
        setOverlayOpaque(false)
        clearFadeTimer()
        fadeTimerRef.current = window.setTimeout(() => {
            fadeTimerRef.current = null
            if (!shouldShowRef.current) setOverlayMounted(false)
        }, FADE_MS)
    }, [shouldShow])

    const prevScopeKeyRef = useRef(deps.scopeKey)
    useEffect(() => {
        if (prevScopeKeyRef.current === deps.scopeKey) return
        prevScopeKeyRef.current = deps.scopeKey
        clearFadeTimer()
        setOverlayMounted(shouldShowRef.current)
        setOverlayOpaque(shouldShowRef.current)
    }, [deps.scopeKey])

    useEffect(() => {
        return () => clearFadeTimer()
    }, [])

    return {
        overlayMounted,
        overlayOpaque,
        hintText: translate('components.supporting.hooks.use.preview.player.ready.overlay.cf54f1d6'),
        posterUrl: deps.posterUrl,
        shouldShow
    }
}
