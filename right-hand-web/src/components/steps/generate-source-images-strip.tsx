'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {CloseOutlined, DownOutlined, PlusOutlined, UpOutlined} from '@ant-design/icons'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {useReferenceAudioPreview} from '@/hooks/use-reference-audio-preview'
import audioIconRaw from '@/assets/img/icon/music-nor.svg'
import {assetUrl} from '@/utils/asset-url'
import {openVideoPreviewModal} from '@/utils/open-video-preview-modal'
import {
    getOverflowReferenceStripEntries,
    getPinnedReferenceStripEntries,
    shouldAutoCollapseReferenceStrip,
    shouldShowReferenceStripCollapseToggle
} from '@/utils/reference-images-strip-collapse'
import './generate-source-images-strip-styles'

const audioIconUrl = assetUrl(audioIconRaw)

export type GenerateSourceStripImage = {
    id?: string | number
    url?: string
    thumbnail?: string
    title?: string
    name?: string
    kind?: 'image' | 'audio' | 'video'
    audioSource?: 'voice_sample' | 'upload'
    durationMs?: number
    durationSeconds?: number
    referenceVideoRecordId?: number
}

export interface GenerateSourceImagesStripProps {
    images: GenerateSourceStripImage[]
    variant?: 'scene' | 'i2v'
    showAdder?: boolean
    showAdderText?: boolean
    adderText?: string
    emptyHint?: string
    enablePreview?: boolean
    useShimmer?: boolean
    onRemove: (index: number) => void
    onPreview?: (img: GenerateSourceStripImage) => void
    onOpenAdder?: () => void
}

export function GenerateSourceImagesStrip({
                                              images,
                                              variant = 'scene',
                                              showAdder = false,
                                              showAdderText = true,
                                              adderText: adderTextProp,
                                              emptyHint = '',
                                              enablePreview = false,
                                              useShimmer = true,
                                              onRemove,
                                              onPreview,
                                              onOpenAdder
                                          }: GenerateSourceImagesStripProps) {
    const translate = useTranslation()
    const adderText = adderTextProp ?? translate('components.steps.generate.source.images.strip.3a7b7e08')
    const [expanded, setExpanded] = useState(false)
    const {playingId, play} = useReferenceAudioPreview()

    function isAudioItem(img: GenerateSourceStripImage) {
        return (
            img?.kind === 'audio' || img?.audioSource === 'voice_sample' || img?.audioSource === 'upload'
        )
    }

    function audioPlayKey(img: GenerateSourceStripImage, idx: number) {
        return `strip-audio-${img.id ?? idx}-${img.url || ''}`
    }

    function isAudioPlaying(img: GenerateSourceStripImage, idx: number) {
        return isAudioItem(img) && playingId === audioPlayKey(img, idx)
    }

    function formatAudioDurationSec(img: GenerateSourceStripImage): string {
        const ms = Number(img?.durationMs)
        if (!Number.isFinite(ms) || ms <= 0) return ''
        const sec = ms / 1000
        if (sec >= 10) return `${Math.round(sec)}s`
        const rounded = Math.round(sec * 10) / 10
        return `${rounded}s`
    }

    const showCollapseToggle = shouldShowReferenceStripCollapseToggle(images?.length ?? 0)

    const pinnedEntries = getPinnedReferenceStripEntries(images ?? []).map((e) => ({
        img: e.item,
        originalIndex: e.originalIndex
    }))

    const overflowEntries = getOverflowReferenceStripEntries(images ?? []).map((e) => ({
        img: e.item,
        originalIndex: e.originalIndex
    }))

    const imagesCount = images?.length ?? 0
    useEffect(() => {
        if (shouldAutoCollapseReferenceStrip(imagesCount)) {
            setExpanded(false)
        }
    }, [imagesCount])

    function resolveSrc(img: GenerateSourceStripImage) {
        return String(img?.url || img?.thumbnail || '')
    }

    function resolveAlt(img: GenerateSourceStripImage, idx: number) {
        return img?.title || img?.name || translate('components.steps.generate.source.images.strip.d2e28ec1', {p0: (idx + 1)})
    }

    function resolveItemKey(img: GenerateSourceStripImage, idx: number) {
        return img?.id != null ? `ref-${img.id}` : `${resolveSrc(img)}-${idx}`
    }

    function onThumbClick(img: GenerateSourceStripImage, idx = 0) {
        if (isAudioItem(img)) {
            void play(String(img.url || ''), audioPlayKey(img, idx))
            return
        }
        if (img?.kind === 'video') {
            const url = resolveSrc(img)
            if (url) openVideoPreviewModal({url, title: resolveAlt(img, idx)})
            return
        }
        if (!enablePreview) return
        if (img?.url || img?.thumbnail) {
            onPreview?.(img)
        }
    }

    function renderThumb(entry: { img: GenerateSourceStripImage; originalIndex: number }) {
        const {img, originalIndex} = entry
        const thumbClass = [
            'generate-source-thumb',
            enablePreview || isAudioItem(img) ? 'is-clickable' : '',
            isAudioItem(img) ? 'generate-source-thumb--audio' : '',
            img?.kind === 'video' ? 'generate-source-thumb--video' : '',
            isAudioPlaying(img, originalIndex) ? 'is-playing' : ''
        ]
            .filter(Boolean)
            .join(' ')
        return (
            <div
                key={resolveItemKey(img, originalIndex)}
                className={thumbClass}
                onClick={() => onThumbClick(img, originalIndex)}
            >
                {isAudioItem(img) ? (
                    <>
                        {formatAudioDurationSec(img) ? (
                            <span className="generate-source-audio-duration">
                {formatAudioDurationSec(img)}
              </span>
                        ) : null}
                        {isAudioPlaying(img, originalIndex) ? (
                            <span className="generate-source-audio-eq" aria-hidden="true">
                <span className="generate-source-eq-bar generate-source-eq-bar-1"/>
                <span className="generate-source-eq-bar generate-source-eq-bar-2"/>
                <span className="generate-source-eq-bar generate-source-eq-bar-3"/>
              </span>
                        ) : (
                            <img className="generate-source-audio-icon" src={audioIconUrl} alt=""/>
                        )}
                        <span className="generate-source-audio-name">{resolveAlt(img, originalIndex)}</span>
                    </>
                ) : img?.kind === 'video' ? (
                    <video
                        className="generate-source-thumb__image"
                        src={resolveSrc(img)}
                        muted
                        playsInline
                        preload="metadata"
                    />
                ) : useShimmer ? (
                    <ShimmerImage
                        src={resolveSrc(img)}
                        alt={resolveAlt(img, originalIndex)}
                        imgClass="generate-source-thumb__image"
                        objectFit="cover"
                        revealDirection="fade"
                    />
                ) : (
                    <img src={resolveSrc(img)} alt={resolveAlt(img, originalIndex)}/>
                )}
                <button
                    type="button"
                    className="generate-source-thumb__remove"
                    onClick={(e) => {
                        e.stopPropagation()
                        onRemove(originalIndex)
                    }}
                >
                    <CloseOutlined/>
                </button>
            </div>
        )
    }

    return (
        <div className={`generate-source-images-strip generate-source-images-strip--${variant}`}>
            <div className="generate-source-images-list">
                {pinnedEntries.map((entry) => renderThumb(entry))}

                {showAdder ? (
                    <button
                        type="button"
                        className="generate-source-thumb generate-source-thumb--adder"
                        onClick={() => onOpenAdder?.()}
                    >
                        <PlusOutlined/>
                        {showAdderText ? <span className="adder-text">{adderText}</span> : null}
                    </button>
                ) : null}

                {emptyHint ? <span className="generate-source-empty-hint">{emptyHint}</span> : null}

                {expanded ? overflowEntries.map((entry) => renderThumb(entry)) : null}

                {showCollapseToggle ? (
                    <button
                        type="button"
                        className="generate-source-collapse-toggle"
                        aria-expanded={expanded}
                        aria-label={expanded ? translate('components.steps.generate.source.images.strip.90380321') : translate('components.steps.generate.source.images.strip.faed6339')}
                        onClick={() => setExpanded((v) => !v)}
                    >
                        {expanded ? <UpOutlined/> : <DownOutlined/>}
                    </button>
                ) : null}
            </div>
        </div>
    )
}

export default GenerateSourceImagesStrip
