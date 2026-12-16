'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import './case-media-loading-styles'

export function CaseMediaLoading({
    label,
    variant = 'status',
    compact = false,
    placement = 'corner',
    error = false,
    onRetry
}: {
    label?: string
    variant?: 'cover' | 'status'
    compact?: boolean
    placement?: 'center' | 'corner'
    error?: boolean
    onRetry?: () => void
}) {
    const translate = useTranslation()
    const resolvedLabel = label ?? translate('components.case.case.media.loading.1c4acbb0')
    const coverSkeleton = variant === 'cover' && !error
    return (
        <div
            className={`case-media-loading${variant === 'cover' ? ' is-cover' : ''}${compact ? ' is-compact' : ''}${placement === 'center' ? ' is-centered' : ''}${error ? ' is-error' : ''}`}
            role={error ? 'alert' : 'status'}
        >
            {coverSkeleton ? (
                <span className="case-media-loading__sr-only">{resolvedLabel}</span>
            ) : (
                <div className="case-media-loading__content">
                    <span className="case-media-loading__message">
                        {!error ? <i className="case-media-loading__spinner" aria-hidden="true" /> : null}
                        <span>{resolvedLabel}</span>
                    </span>
                    {onRetry ? (
                        <button type="button" onClick={onRetry}>
                            {translate('components.case.case.media.loading.ca03b1cf')}
                        </button>
                    ) : null}
                </div>
            )}
        </div>
    )
}

function DecodedImage({
    src,
    alt,
    className,
    onReady
}: {
    src: string
    alt: string
    className?: string
    onReady?: (width: number, height: number) => void
}) {
    const translate = useTranslation()
    const ref = useRef<HTMLImageElement>(null)
    const callback = useRef(onReady)
    const [status, setStatus] = useState<'loading' | 'ready' | 'error'>('loading')
    useEffect(() => {
        callback.current = onReady
    }, [onReady])
    useEffect(() => {
        let active = true
        const image = ref.current
        if (!image) return
        const ready = async () => {
            if (!image.naturalWidth) {
                if (active) setStatus('error')
                return
            }
            try {
                await image.decode?.()
            } catch {}
            if (!active) return
            setStatus('ready')
            callback.current?.(image.naturalWidth, image.naturalHeight)
        }
        const failed = () => {
            if (active) setStatus('error')
        }
        image.addEventListener('load', ready)
        image.addEventListener('error', failed)
        if (image.complete) {
            if (image.naturalWidth) void ready()
            else if (image.currentSrc) failed()
        }
        return () => {
            active = false
            image.removeEventListener('load', ready)
            image.removeEventListener('error', failed)
        }
    }, [])
    return (
        <>
            <img
                ref={ref}
                src={src}
                alt={alt}
                className={`${className ?? ''} case-decoded-image`}
                data-ready={status === 'ready'}
                loading="lazy"
                decoding="async"
            />
            {status !== 'ready' ? (
                <CaseMediaLoading
                    variant="cover"
                    label={
                        status === 'error'
                            ? translate('components.case.case.media.loading.7a4b352a')
                            : translate('components.case.case.media.loading.1c4acbb0')
                    }
                    error={status === 'error'}
                />
            ) : null}
        </>
    )
}

export function CaseMediaImage(props: {
    src: string
    alt: string
    className?: string
    onReady?: (width: number, height: number) => void
}) {
    return <DecodedImage key={props.src} {...props} />
}
