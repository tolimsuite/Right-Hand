'use client'

import {useTranslation} from '@/locales'
import type {MouseEvent as ReactMouseEvent, PointerEvent as ReactPointerEvent} from 'react'
import {useEffect, useRef, useState} from 'react'
import Link, {useLinkStatus} from 'next/link'
import {CaseMediaImage, CaseMediaLoading} from '@/components/case/case-media-loading'
import {createStaticStyles, cx} from '@/styles/antd-style'
import groupAvatarRaw from '~/assets/img/home/Group-avtor.svg'
import {useCasePlazaPreviewLock} from '~/hooks/use-case-plaza-preview-lock'
import {type CasePlazaCardItem, type CasePlazaCategory, casePlazaCardKey} from '~/types/case-plaza'
import {assetUrl} from '~/utils/asset-url'
import {resolveCasePlazaAspectRatio} from '~/utils/case-plaza-aspect-ratio'
import {resolveCasePlazaDetailPath} from '~/utils/case-plaza-navigation'
import {acquireMediaLoadSlot} from '~/utils/media-load-gate'

const groupAvatarUrl = assetUrl(groupAvatarRaw)

const CASE_PLAZA_CATEGORY_LABEL_KEYS: Record<CasePlazaCategory, string> = {
    canvas: 'components.shared.87ddd849',
    film: 'components.shared.862c82e5',
    image: 'components.shared.0d35c2f1',
    series: 'components.shared.75a6169a',
    video: 'components.shared.8ef5f76d'
}

const styles = createStaticStyles(({css}) => ({
    card: css`
        display: block;
        width: 100%;
        color: inherit;
        text-decoration: none;
        cursor: pointer;

        &:focus-visible {
            outline: 2px solid var(--home-brand, var(--v10-brand, var(--ant-color-primary)));
            outline-offset: 3px;
        }
    `,
    defaultCard: css`
        overflow: hidden;
        border: 1px solid var(--home-line, var(--v10-hair, var(--ant-color-border-secondary)));
        border-radius: var(--ant-border-radius-sm);
        background: var(--home-s1, var(--v10-s1, var(--ant-color-bg-container)));
        box-shadow: var(--v10-lit, none);
        transition:
            transform 0.2s ease,
            border-color 0.2s ease,
            box-shadow 0.2s ease;

        &:hover {
            border-color: color-mix(in srgb, var(--ant-color-primary) 30%, transparent);
            box-shadow: var(--ant-box-shadow-secondary, var(--v10-shadow, none));
            transform: translateY(-2px);
        }

        .case-plaza-card__media {
            position: relative;
            overflow: hidden;
            background: var(--home-s3, var(--v10-s3, var(--ant-color-fill-tertiary)));
        }

        .case-plaza-card__image,
        .case-plaza-card__video {
            display: block;
            width: 100%;
            height: 100%;
            object-fit: cover;
        }

        .case-plaza-card__image {
            transition: transform 0.3s ease;
        }

        &:hover .case-plaza-card__image {
            transform: scale(1.025);
        }

        .case-plaza-card__video {
            position: absolute;
            inset: 0;
            z-index: 10;
            transition: opacity 0.2s ease;
        }

        .case-plaza-card__overlay {
            position: absolute;
            right: 0;
            bottom: 0;
            left: 0;
            z-index: 20;
            padding: 56px var(--ant-padding) var(--ant-padding);
            color: var(--ant-color-text-light-solid);
            background: linear-gradient(
                to top,
                var(--ant-color-bg-mask),
                color-mix(in srgb, var(--ant-color-bg-mask) 75%, transparent),
                transparent
            );
            opacity: 0;
            transform: translateY(8px);
            transition:
                opacity 0.2s ease,
                transform 0.2s ease;
            pointer-events: none;
        }

        &:hover .case-plaza-card__overlay,
        &:focus-visible .case-plaza-card__overlay {
            opacity: 1;
            transform: none;
        }

        .case-plaza-card__overlay h3 {
            display: -webkit-box;
            margin: 0 0 var(--ant-margin-xs);
            overflow: hidden;
            color: inherit;
            font-size: 15px;
            font-weight: 600;
            line-height: 1.35;
            text-shadow: 0 1px 2px color-mix(in srgb, var(--ant-color-bg-mask) 70%, transparent);
            -webkit-box-orient: vertical;
            -webkit-line-clamp: 2;
        }

        .case-plaza-card__meta {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: var(--ant-padding-sm);
        }

        .case-plaza-card__author {
            display: flex;
            flex: 1;
            align-items: center;
            min-width: 0;
            gap: 6px;
            font-size: 12px;
            color: color-mix(in srgb, var(--ant-color-text-light-solid) 75%, transparent);
        }

        .case-plaza-card__author > span:last-child {
            overflow: hidden;
            white-space: nowrap;
            text-overflow: ellipsis;
        }

        .case-plaza-card__avatar {
            display: inline-flex;
            flex: none;
            width: 16px;
            height: 16px;
            overflow: hidden;
            border-radius: 50%;
        }

        .case-plaza-card__avatar-img {
            width: 16px;
            height: 16px;
            object-fit: cover;
        }

        .case-plaza-card__stats {
            display: flex;
            flex: none;
            align-items: center;
            gap: 6px;
            color: color-mix(in srgb, var(--ant-color-text-light-solid) 70%, transparent);
            font-size: 11px;
        }

        @media (prefers-reduced-motion: reduce) {
            &,
            .case-plaza-card__image,
            .case-plaza-card__video,
            .case-plaza-card__overlay {
                transition: none;
            }

            &:hover {
                transform: none;
            }

            &:hover .case-plaza-card__image {
                transform: none;
            }
        }
    `,
    homeCard: css`
        .home-case__frame {
            position: relative;
            overflow: hidden;
            border-radius: var(--ant-border-radius-lg);
            background: var(--home-s2, var(--v10-s2, var(--ant-color-fill-secondary)));
            transition: box-shadow 0.2s ease;
        }

        .home-case__frame::after {
            position: absolute;
            inset: 0;
            z-index: 3;
            border: 1px solid var(--home-line, var(--v10-hair, var(--ant-color-border-secondary)));
            border-radius: inherit;
            content: '';
            pointer-events: none;
            transition: border-color 0.2s ease;
        }

        &:hover .home-case__frame {
            box-shadow: var(--ant-box-shadow-secondary, var(--v10-shadow, none));
        }

        &:hover .home-case__frame::after {
            border-color: var(--home-line-strong, var(--v10-ring, var(--ant-color-border)));
        }

        .home-case__media {
            position: absolute;
            inset: 0;
            width: 100%;
            height: 100%;
            object-fit: cover;
            transition:
                opacity 0.2s ease,
                transform 0.25s var(--home-ease, var(--v10-ease, ease));
        }

        &:hover .home-case__media {
            transform: scale(1.015);
        }

        .home-case__video {
            opacity: 0;
            pointer-events: none;
        }

        .home-case__video[data-ready='true'] {
            opacity: 1;
        }

        .home-case__opening {
            position: absolute;
            inset: 0;
            z-index: 4;
            display: grid;
            place-items: center;
            color: var(--ant-color-text-light-solid);
            background: var(--ant-color-bg-mask);
            font-size: 13px;
            pointer-events: none;
        }

        .home-case__tag {
            position: absolute;
            top: var(--ant-padding-xs);
            left: var(--ant-padding-xs);
            z-index: 3;
            padding: 2px 7px;
            border-radius: 6px;
            color: var(--ant-color-text-light-solid);
            background: var(--ant-color-bg-mask);
            font-size: 11px;
        }

        .home-case__tag.is-hot {
            color: var(--home-brand, var(--v10-brand, var(--ant-color-primary)));
        }

        .home-case__meta {
            display: flex;
            align-items: center;
            gap: var(--ant-padding-xs);
            padding: 6px 2px 2px;
        }

        .home-case__avatar {
            flex: none;
            width: 20px;
            height: 20px;
            overflow: hidden;
            border-radius: 50%;
        }

        .home-case__avatar img {
            width: 20px;
            height: 20px;
            object-fit: cover;
        }

        .home-case__meta b {
            flex: 1;
            min-width: 0;
            overflow: hidden;
            color: var(--home-text, var(--v10-text, var(--ant-color-text)));
            font-size: 13px;
            font-weight: 500;
            white-space: nowrap;
            text-overflow: ellipsis;
        }

        .home-case__stat {
            flex: none;
            color: var(--home-text-3, var(--v10-subtle, var(--ant-color-text-tertiary)));
            font-family: var(--home-mono, var(--v10-font-mono, ui-monospace));
            font-size: 11px;
        }

        @media (prefers-reduced-motion: reduce) {
            .home-case__frame,
            .home-case__frame::after,
            .home-case__media {
                transition: none;
            }

            &:hover .home-case__media {
                transform: none;
            }
        }
    `
}))

export interface CasePlazaCardProps<T extends CasePlazaCardItem> {
    item: T
    onOpen?: (item: T) => void
    onMeasure?: (item: T, width: number, height: number) => void
    appearance?: 'default' | 'home-v4'
}

export default function CasePlazaCard<T extends CasePlazaCardItem>({
    item,
    onOpen,
    onMeasure,
    appearance = 'default'
}: CasePlazaCardProps<T>) {
    const translate = useTranslation()
    const cardRef = useRef<HTMLAnchorElement | null>(null)
    const videoRef = useRef<HTMLVideoElement | null>(null)
    const releaseLoadSlotRef = useRef<(() => void) | null>(null)
    const [isInView, setIsInView] = useState(false)
    const [loadGranted, setLoadGranted] = useState(false)
    const [readyPreview, setReadyPreview] = useState('')
    const {isActive, acquire, release} = useCasePlazaPreviewLock(casePlazaCardKey(item))
    const resolvedRatio = resolveCasePlazaAspectRatio(item)
    const canPreview = Boolean(item.previewVideoUrl)
    const shouldMountVideo = canPreview && isActive && loadGranted
    const coverUrl = item.coverImage
    const title =
        item.title ||
        translate(item.sourceKind === 'discovery' ? 'components.shared.e6f9c0fb' : 'components.shared.0c959423', {
            p0: item.id
        })
    const categoryLabel = translate(CASE_PLAZA_CATEGORY_LABEL_KEYS[item.category])
    const authorName =
        item.authorName ||
        translate(
            item.sourceKind === 'canvas'
                ? 'components.shared.cd461e91'
                : item.sourceKind === 'discovery'
                  ? String(item.sourceType).toUpperCase() === 'ADMIN'
                      ? 'components.shared.1a478df7'
                      : 'components.shared.8714396c'
                  : 'components.shared.eb6edced'
        )

    function releaseLoadSlot() {
        releaseLoadSlotRef.current?.()
        releaseLoadSlotRef.current = null
    }

    function pauseVideo() {
        const video = videoRef.current
        if (!video) return
        video.pause()
        video.removeAttribute('src')
        video.load()
    }

    useEffect(() => {
        const card = cardRef.current
        if (!card) return
        if (typeof IntersectionObserver === 'undefined') {
            const frame = requestAnimationFrame(() => setIsInView(true))
            return () => cancelAnimationFrame(frame)
        }

        const observer = new IntersectionObserver(
            ([entry]) => {
                const inView = Boolean(entry?.isIntersecting)
                setIsInView(inView)
                if (!inView) release()
            },
            {rootMargin: '500px 0px', threshold: 0.01}
        )
        observer.observe(card)
        return () => observer.disconnect()
    }, [release])

    useEffect(() => {
        if (!isActive || !canPreview) {
            pauseVideo()
            releaseLoadSlot()
            return
        }

        let cancelled = false
        void acquireMediaLoadSlot(1).then((releaseSlot) => {
            if (cancelled) {
                releaseSlot()
                return
            }
            releaseLoadSlotRef.current = releaseSlot
            setLoadGranted(true)
        })

        return () => {
            cancelled = true
            pauseVideo()
            releaseLoadSlot()
        }
    }, [canPreview, isActive])

    useEffect(() => {
        if (!shouldMountVideo) return
        const video = videoRef.current
        if (!video) return
        void video.play().catch(() => {})
    }, [shouldMountVideo])

    function handlePointerEnter(event: ReactPointerEvent<HTMLElement>) {
        if (event.pointerType !== 'mouse' || !isInView || !canPreview) return
        setLoadGranted(false)
        setReadyPreview('')
        acquire()
    }

    function handlePointerLeave() {
        release()
    }

    function handleVideoReady() {
        setReadyPreview(item.previewVideoUrl)
        releaseLoadSlot()
        void videoRef.current?.play().catch(() => {})
    }

    function handleVideoError() {
        releaseLoadSlot()
        setLoadGranted(false)
        release()
    }

    function measureCover(width: number, height: number) {
        if (item.sourceKind === 'canvas' && resolvedRatio.source === 'fallback') {
            onMeasure?.(item, width, height)
        }
    }

    const href = resolveCasePlazaDetailPath(item)
    const openCard = (event: ReactMouseEvent<HTMLAnchorElement>) => {
        if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
        release()
        onOpen?.(item)
    }

    if (appearance === 'home-v4') {
        const hot = item.isHot === true
        return (
            <Link
                ref={cardRef}
                href={href}
                className={cx('home-case', styles.card, styles.homeCard)}
                aria-label={translate('components.home.case.plaza.card.7e2073bc', {p0: title})}
                data-gallery-work-id={item.id}
                onClick={openCard}
                onPointerEnter={handlePointerEnter}
                onPointerLeave={handlePointerLeave}
                onPointerCancel={handlePointerLeave}
            >
                <div className="home-case__frame" style={{aspectRatio: resolvedRatio.ratio}}>
                    <CaseMediaImage src={coverUrl} alt="" className="home-case__media" onReady={measureCover} />
                    {shouldMountVideo ? (
                        <video
                            ref={videoRef}
                            src={item.previewVideoUrl}
                            poster={coverUrl}
                            className="home-case__media home-case__video"
                            data-ready={readyPreview === item.previewVideoUrl}
                            muted
                            playsInline
                            loop
                            preload="metadata"
                            aria-hidden="true"
                            onLoadedData={handleVideoReady}
                            onCanPlay={handleVideoReady}
                            onError={handleVideoError}
                        />
                    ) : null}
                    {shouldMountVideo && readyPreview !== item.previewVideoUrl ? (
                        <CaseMediaLoading compact label={translate('components.home.case.plaza.card.f8562262')} />
                    ) : null}
                    {categoryLabel ? (
                        <span className={`home-case__tag${hot ? ' is-hot' : ''}`}>{categoryLabel}</span>
                    ) : null}
                    <CardNavigationStatus />
                </div>
                <div className="home-case__meta">
                    <span className="home-case__avatar">
                        <img src={item.authorAvatar || groupAvatarUrl} alt="" width={20} height={20} />
                    </span>
                    <b title={title}>{title}</b>
                    {item.viewCount > 0 ? <span className="home-case__stat">{item.viewCount}</span> : null}
                </div>
            </Link>
        )
    }

    return (
        <Link
            ref={cardRef}
            href={href}
            data-gallery-work-id={item.id}
            className={cx('case-plaza-card', styles.card, styles.defaultCard)}
            aria-label={translate('components.home.case.plaza.card.7e2073bc', {p0: title})}
            data-ratio-label={resolvedRatio.label}
            data-ratio-source={resolvedRatio.source}
            onClick={openCard}
            onPointerEnter={handlePointerEnter}
            onPointerLeave={handlePointerLeave}
            onPointerCancel={handlePointerLeave}
        >
            <div className="case-plaza-card__media" style={{aspectRatio: resolvedRatio.ratio}}>
                <CaseMediaImage src={coverUrl} alt={title} className="case-plaza-card__image" onReady={measureCover} />
                {shouldMountVideo ? (
                    <video
                        ref={videoRef}
                        src={item.previewVideoUrl}
                        poster={coverUrl}
                        className="case-plaza-card__video"
                        style={{opacity: readyPreview === item.previewVideoUrl ? 1 : 0}}
                        muted
                        playsInline
                        loop
                        preload="metadata"
                        aria-hidden="true"
                        onLoadedData={handleVideoReady}
                        onCanPlay={handleVideoReady}
                        onError={handleVideoError}
                    />
                ) : null}
                <div className="case-plaza-card__overlay">
                    <h3 title={title}>{title}</h3>
                    <div className="case-plaza-card__meta">
                        <span className="case-plaza-card__author">
                            <span className="case-plaza-card__avatar" aria-hidden="true">
                                <img
                                    src={item.authorAvatar || groupAvatarUrl}
                                    alt=""
                                    width={16}
                                    height={16}
                                    className="case-plaza-card__avatar-img"
                                />
                            </span>
                            <span>{authorName}</span>
                        </span>
                        <span className="case-plaza-card__stats">
                            {item.viewCount > 0 ? (
                                <span>
                                    {translate('components.home.case.plaza.card.bfd31850', {p0: item.viewCount ?? ''})}
                                </span>
                            ) : null}
                            <span>{categoryLabel}</span>
                        </span>
                    </div>
                </div>
            </div>
        </Link>
    )
}

function CardNavigationStatus() {
    const translate = useTranslation()
    const {pending} = useLinkStatus()
    return pending ? (
        <span className="home-case__opening" role="status">
            {translate('components.home.case.plaza.card.f5e79bc5')}
        </span>
    ) : null
}
