'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react'
import {type CasePlazaCardItem, casePlazaCardKey} from '~/types/case-plaza'
import type {CasePlazaFeedStatus} from '~/utils/case-plaza-feed-state'
import {distributeCasePlazaItemsToColumns, resolveCasePlazaColumnCount} from '~/utils/case-plaza-masonry-layout'
import {casePlazaFeedbackHeight} from '@/utils/case-plaza-viewport'
import {createStaticStyles, cx} from '@/styles/antd-style'
import CasePlazaCard from './case-plaza-card'

const styles = createStaticStyles(({css}) => ({
    feed: css`
        width: 100%;
        min-width: 0;
        color: var(--home-text-3, var(--v10-subtle, var(--ant-color-text-tertiary)));

        .case-plaza-feed__results {
            animation: home-case-plaza-enter 0.2s ease-out;
        }

        .case-plaza-masonry {
            display: flex;
            align-items: flex-start;
            width: 100%;
            gap: var(--home-case-gutter, 6px);
        }

        .case-plaza-masonry__column {
            display: flex;
            flex: 1 1 0;
            flex-direction: column;
            gap: var(--home-case-gutter, 6px);
            min-width: 0;
        }

        .case-plaza-masonry__item {
            width: 100%;
            min-width: 0;
        }

        .case-plaza-feedback {
            display: flex;
            align-items: center;
            justify-content: center;
            flex-direction: column;
            gap: var(--ant-margin-sm);
            box-sizing: border-box;
            height: 100%;
            min-height: 0;
            padding: var(--ant-padding-xl) var(--ant-padding-lg);
            overflow: auto;
            border-radius: var(--ant-border-radius-lg);
            background: transparent;
            text-align: center;
        }

        .case-plaza-feedback > svg {
            margin-bottom: 6px;
            opacity: 0.55;
        }

        .case-plaza-feedback strong {
            color: var(--home-text-2, var(--v10-text, var(--ant-color-text)));
            font-size: 15px;
            font-weight: 500;
        }

        .case-plaza-feedback p {
            max-width: 420px;
            margin: 0;
            font-size: 13px;
            line-height: 1.7;
            overflow-wrap: anywhere;
        }

        .case-plaza-feed__retry {
            display: inline-flex;
            align-items: center;
            justify-content: center;
            gap: 7px;
            min-height: 34px;
            padding: 0 var(--ant-padding-sm);
            border: 1px solid var(--home-line, var(--v10-hair, var(--ant-color-border-secondary)));
            border-radius: var(--ant-border-radius-lg);
            color: var(--home-text-2, var(--v10-text, var(--ant-color-text)));
            background: var(--home-s1, var(--v10-s1, var(--ant-color-bg-container)));
            font: inherit;
            font-size: 12px;
            cursor: pointer;
            transition:
                background 0.18s ease,
                border-color 0.18s ease;
        }

        .case-plaza-feed__retry:hover {
            border-color: var(--home-line-strong, var(--v10-ring, var(--ant-color-border)));
            background: var(--home-s2, var(--v10-s2, var(--ant-color-fill-secondary)));
        }

        .case-plaza-feed__retry:focus-visible {
            outline: 2px solid var(--home-brand, var(--v10-brand, var(--ant-color-primary)));
            outline-offset: 3px;
        }

        .case-plaza-feed__footer {
            display: flex;
            flex-wrap: wrap;
            align-items: center;
            justify-content: center;
            gap: 10px;
            padding: var(--ant-padding-lg) var(--ant-padding-xs);
            margin: 0;
            font-size: 12px;
        }

        .case-plaza-feed__pulse {
            width: 6px;
            height: 6px;
            border-radius: 50%;
            background: currentColor;
            animation: home-case-plaza-pulse 1.3s ease infinite;
        }

        &.is-feedback {
            height: var(--case-plaza-available-height, 240px);
            min-height: 0;
            container-type: size;
        }

        .case-plaza-pending {
            display: grid;
            height: 100%;
            place-items: center;
        }

        .case-plaza-pending__bar {
            position: relative;
            display: block;
            width: 120px;
            height: 3px;
            overflow: hidden;
            border-radius: 999px;
            background: var(--home-s3, var(--v10-s3, var(--ant-color-fill-tertiary)));
        }

        .case-plaza-pending__bar::after {
            position: absolute;
            inset: 0;
            content: '';
            background: linear-gradient(90deg, transparent, currentColor, transparent);
            opacity: 0.5;
            transform: translateX(-100%);
            animation: home-case-plaza-sweep 1.6s ease-in-out infinite;
        }

        @container (max-height: 240px) {
            .case-plaza-feedback {
                gap: var(--ant-margin-xs);
                padding: var(--ant-padding-sm);
            }

            .case-plaza-feedback > svg {
                display: none;
            }
        }

        @container (max-height: 140px) {
            .case-plaza-feedback p {
                display: none;
            }
        }

        @keyframes home-case-plaza-enter {
            from {
                opacity: 0;
                transform: translateY(5px);
            }

            to {
                opacity: 1;
                transform: none;
            }
        }

        @keyframes home-case-plaza-pulse {
            50% {
                opacity: 0.35;
            }
        }

        @keyframes home-case-plaza-sweep {
            to {
                transform: translateX(100%);
            }
        }

        @media (prefers-reduced-motion: reduce) {
            .case-plaza-feed__results,
            .case-plaza-feed__pulse,
            .case-plaza-pending__bar::after {
                animation: none;
            }

            .case-plaza-feed__retry {
                transition: none;
            }
        }
    `
}))

export interface CasePlazaMasonryProps<T extends CasePlazaCardItem> {
    items: T[]
    status: CasePlazaFeedStatus
    hasMore: boolean
    error: string
    onLoadMore?: () => void
    onReload?: () => void
    onOpen?: (item: T) => void
    appearance?: 'default' | 'home-v4'
}

const HOME_CASE_GUTTER = 8

function CasePlazaPending() {
    const translate = useTranslation()
    const [visible, setVisible] = useState(false)
    useEffect(() => {
        const timer = window.setTimeout(() => setVisible(true), 200)
        return () => window.clearTimeout(timer)
    }, [])
    return (
        <div
            className="case-plaza-pending"
            role="status"
            aria-label={translate('components.home.case.plaza.masonry.7b2926a9')}
        >
            {visible ? <span className="case-plaza-pending__bar" aria-hidden="true" /> : null}
        </div>
    )
}

export default function CasePlazaMasonry<T extends CasePlazaCardItem>({
    items,
    status,
    hasMore,
    error,
    onLoadMore,
    onReload,
    onOpen,
    appearance = 'default'
}: CasePlazaMasonryProps<T>) {
    const translate = useTranslation()
    const containerRef = useRef<HTMLDivElement | null>(null)
    const sentinelRef = useRef<HTMLDivElement | null>(null)
    const [columnCount, setColumnCount] = useState(4)
    const loadingFirst = status === 'loadingFirst'
    const loadingMore = status === 'loadingMore'
    const feedback = loadingFirst || status === 'errorFirst' || !items.length
    const [measurements, setMeasurements] = useState<
        Record<string, {cover: string; mediaWidth: number; mediaHeight: number}>
    >({})

    const measure = useCallback((item: T, width: number, height: number) => {
        if (width <= 0 || height <= 0) return
        const key = casePlazaCardKey(item)
        setMeasurements((current) => {
            const previous = current[key]
            if (
                previous?.cover === item.coverImage &&
                previous.mediaWidth === width &&
                previous.mediaHeight === height
            ) {
                return current
            }
            return {
                ...current,
                [key]: {cover: item.coverImage, mediaWidth: width, mediaHeight: height}
            }
        })
    }, [])

    useLayoutEffect(() => {
        const container = containerRef.current
        if (!container) return

        const updateColumnCount = () => {
            const width = container.clientWidth
            if (width <= 0) return
            setColumnCount(
                appearance === 'home-v4'
                    ? Math.max(2, Math.floor((width + HOME_CASE_GUTTER) / (260 + HOME_CASE_GUTTER)))
                    : resolveCasePlazaColumnCount(width)
            )
            if (feedback) {
                const height = `${casePlazaFeedbackHeight(container)}px`
                if (container.style.getPropertyValue('--case-plaza-available-height') !== height) {
                    container.style.setProperty('--case-plaza-available-height', height)
                }
            }
        }

        updateColumnCount()
        let frame = 0
        const scheduleMeasurement = () => {
            if (!frame) {
                frame = window.requestAnimationFrame(() => {
                    frame = 0
                    updateColumnCount()
                })
            }
        }
        const removeListeners = () => {
            window.cancelAnimationFrame(frame)
            window.removeEventListener('resize', scheduleMeasurement)
            window.removeEventListener('scroll', scheduleMeasurement, true)
            window.visualViewport?.removeEventListener('resize', scheduleMeasurement)
        }
        window.addEventListener('resize', scheduleMeasurement)
        window.addEventListener('scroll', scheduleMeasurement, {capture: true, passive: true})
        window.visualViewport?.addEventListener('resize', scheduleMeasurement)
        if (typeof ResizeObserver === 'undefined') return removeListeners

        const observer = new ResizeObserver(scheduleMeasurement)
        observer.observe(container)
        for (let parent = container.parentElement; parent && parent !== document.body; parent = parent.parentElement) {
            observer.observe(parent)
            if (/(auto|scroll)/.test(getComputedStyle(parent).overflowY)) break
        }
        return () => {
            observer.disconnect()
            removeListeners()
        }
    }, [appearance, feedback])

    useEffect(() => {
        const sentinel = sentinelRef.current
        if (!sentinel || !hasMore || status !== 'ready') return
        if (typeof IntersectionObserver === 'undefined') return

        const observer = new IntersectionObserver(
            ([entry]) => {
                if (entry?.isIntersecting) onLoadMore?.()
            },
            {rootMargin: '1200px 0px', threshold: 0}
        )
        observer.observe(sentinel)
        return () => observer.disconnect()
    }, [hasMore, onLoadMore, status])

    const columns = useMemo(
        () =>
            distributeCasePlazaItemsToColumns(
                items.map((item) => {
                    const size = measurements[casePlazaCardKey(item)]
                    return size?.cover === item.coverImage
                        ? {...item, mediaWidth: size.mediaWidth, mediaHeight: size.mediaHeight}
                        : item
                }),
                columnCount,
                appearance === 'home-v4' ? HOME_CASE_GUTTER : undefined
            ),
        [appearance, columnCount, items, measurements]
    )

    const themed = appearance === 'home-v4'
    return (
        <div
            ref={containerRef}
            className={cx(
                'case-plaza-feed',
                themed ? 'home-case-feed' : undefined,
                feedback ? 'is-feedback' : undefined,
                styles.feed
            )}
            aria-busy={loadingFirst || loadingMore}
            style={themed ? ({'--home-case-gutter': `${HOME_CASE_GUTTER}px`} as CSSProperties) : undefined}
        >
            {loadingFirst ? (
                <CasePlazaPending />
            ) : status === 'errorFirst' ? (
                <CasePlazaFeedback
                    error={error || translate('components.home.case.plaza.masonry.6a083f6e')}
                    onRetry={onReload}
                />
            ) : !items.length ? (
                <CasePlazaFeedback />
            ) : (
                <>
                    <div className="case-plaza-masonry case-plaza-feed__results" role="list">
                        {columns.map((columnItems, columnIndex) => (
                            <div key={columnIndex} className="case-plaza-masonry__column">
                                {columnItems.map((item) => (
                                    <div
                                        key={casePlazaCardKey(item)}
                                        className="case-plaza-masonry__item"
                                        role="listitem"
                                    >
                                        <CasePlazaCard
                                            item={item}
                                            onOpen={onOpen}
                                            onMeasure={measure}
                                            appearance={appearance}
                                        />
                                    </div>
                                ))}
                            </div>
                        ))}
                    </div>
                    <div ref={sentinelRef} aria-hidden="true" />

                    {loadingMore ? (
                        <div className="case-plaza-feed__footer" role="status">
                            <span className="case-plaza-feed__pulse" aria-hidden="true" />
                            {translate('components.home.case.plaza.masonry.0660702b')}
                        </div>
                    ) : null}

                    {status === 'errorMore' ? (
                        <div className="case-plaza-feed__footer" role="alert">
                            <span>{error || translate('components.home.case.plaza.masonry.5d267787')}</span>
                            <button type="button" className="case-plaza-feed__retry" onClick={onLoadMore}>
                                {translate('components.home.case.plaza.masonry.5894a012')}
                            </button>
                        </div>
                    ) : null}

                    {!hasMore && status === 'ready' ? (
                        <p className="case-plaza-feed__footer">
                            {translate('components.home.case.plaza.masonry.b7016eec')}
                        </p>
                    ) : null}
                </>
            )}
        </div>
    )
}

function CasePlazaFeedback({error, onRetry}: {error?: string; onRetry?: () => void}) {
    const translate = useTranslation()
    return (
        <div className="case-plaza-feedback" role={error ? 'alert' : 'status'}>
            <svg
                width="64"
                height="56"
                viewBox="0 0 64 56"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.5"
                aria-hidden="true"
            >
                <rect x="6" y="9" width="34" height="34" rx="7" transform="rotate(-9 6 9)" opacity=".3" />
                <rect x="23" y="8" width="34" height="42" rx="7" />
                <path d="m33 21 13 8-13 8z" strokeLinejoin="round" />
            </svg>
            <strong>
                {error
                    ? translate('components.home.case.plaza.masonry.9db654b9')
                    : translate('components.home.case.plaza.masonry.c342aec3')}
            </strong>
            <p>{error || translate('components.home.case.plaza.masonry.f8005f3a')}</p>
            {error && onRetry ? (
                <button type="button" className="case-plaza-feed__retry" onClick={onRetry}>
                    <svg
                        width="14"
                        height="14"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="1.7"
                        aria-hidden="true"
                    >
                        <path d="M20 7v5h-5M20 12a8 8 0 1 0-2 5" />
                    </svg>
                    {translate('components.home.case.plaza.masonry.ca03b1cf')}
                </button>
            ) : null}
        </div>
    )
}
