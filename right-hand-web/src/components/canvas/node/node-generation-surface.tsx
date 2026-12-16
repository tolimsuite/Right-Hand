'use client'

import {type ReactNode, useEffect, useRef, useState} from 'react'
import {
    NodeGeneratingPreview,
    type NodeGeneratingPreviewProps,
    useGeneratingReducedMotion
} from './node-generating-preview'

type Phase = 'idle' | 'generating' | 'waiting' | 'revealing'

export function NodeGenerationSurface({
    enabled,
    active,
    successful,
    resultKey,
    children,
    ...preview
}: NodeGeneratingPreviewProps & {
    enabled: boolean
    active: boolean
    successful: boolean
    resultKey: string
    children: ReactNode
}) {
    const reduce = useGeneratingReducedMotion(preview.reducedMotion)
    const resultRef = useRef<HTMLDivElement>(null)
    const generating = enabled && active
    const [cycle, setCycle] = useState({
        active: generating,
        phase: generating ? ('generating' as Phase) : ('idle' as Phase),
        resultKey
    })
    if (cycle.active !== generating) {
        setCycle({
            active: generating,
            resultKey,
            phase: generating ? 'generating' : enabled && successful && cycle.phase !== 'idle' ? 'waiting' : 'idle'
        })
    } else if (cycle.resultKey !== resultKey) {
        setCycle({...cycle, resultKey, phase: cycle.phase === 'revealing' ? 'waiting' : cycle.phase})
    }
    const phase = cycle.phase
    const overlay = enabled && (generating || (successful && phase !== 'idle'))

    useEffect(() => {
        if (phase !== 'waiting' || !successful || generating) return
        const result = resultRef.current
        if (!result) return
        let disposed = false,
            ready = false,
            minimumPassed = reduce
        let firstFrame = 0,
            secondFrame = 0
        const preloads = new Map<HTMLVideoElement, HTMLVideoElement['preload']>()
        const reveal = () => {
            if (disposed || ready) return
            const media = Array.from(result.querySelectorAll<HTMLImageElement | HTMLMediaElement>('img,video,audio'))
            for (const item of media) {
                if (item instanceof HTMLVideoElement && item.readyState < 2 && !preloads.has(item)) {
                    preloads.set(item, item.preload)
                    item.preload = 'auto'
                    item.load()
                }
            }
            if (!minimumPassed) return
            if (
                media.some((item) =>
                    item instanceof HTMLImageElement ? item.complete && !item.naturalWidth : !!item.error
                )
            ) {
                ready = true
                setCycle((value) => ({...value, phase: 'idle'}))
                return
            }
            if (
                media.some((item) =>
                    item instanceof HTMLImageElement
                        ? !item.complete
                        : item.readyState < (item instanceof HTMLVideoElement ? 2 : 1)
                )
            )
                return
            ready = true
            firstFrame = requestAnimationFrame(() => {
                secondFrame = requestAnimationFrame(() => {
                    if (!disposed) setCycle((value) => ({...value, phase: 'revealing'}))
                })
            })
        }
        const timer = window.setTimeout(
            () => {
                minimumPassed = true
                reveal()
            },
            reduce ? 0 : 450
        )
        const observer = new MutationObserver(reveal)
        observer.observe(result, {childList: true, subtree: true, attributes: true, attributeFilter: ['src']})
        for (const event of ['load', 'loadeddata', 'loadedmetadata', 'error'])
            result.addEventListener(event, reveal, true)
        reveal()
        return () => {
            disposed = true
            window.clearTimeout(timer)
            cancelAnimationFrame(firstFrame)
            cancelAnimationFrame(secondFrame)
            observer.disconnect()
            for (const event of ['load', 'loadeddata', 'loadedmetadata', 'error'])
                result.removeEventListener(event, reveal, true)
            for (const [video, preload] of preloads) video.preload = preload
        }
    }, [phase, successful, generating, resultKey, reduce])

    useEffect(() => {
        if (phase !== 'revealing') return
        const timer = window.setTimeout(() => setCycle((value) => ({...value, phase: 'idle'})), reduce ? 0 : 1100)
        return () => window.clearTimeout(timer)
    }, [phase, reduce])

    return (
        <div
            className={`node-card__media-stage${overlay ? ' node-generation-surface' : ''}${phase === 'revealing' ? ' is-done' : ''}${reduce ? ' is-reduced-motion' : ''}`}
            data-generation-phase={phase}
        >
            {overlay ? (
                <NodeGeneratingPreview
                    {...preview}
                    reducedMotion={reduce}
                    completed={!generating && successful}
                    done={phase === 'revealing'}
                />
            ) : null}
            {!generating ? (
                <div
                    ref={resultRef}
                    className={overlay ? 'node-generation__result' : 'node-generation__content'}
                    inert={overlay}
                    aria-hidden={overlay || undefined}
                >
                    {children}
                </div>
            ) : null}
        </div>
    )
}
