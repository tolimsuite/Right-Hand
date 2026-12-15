'use client'

import {useLocale, useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {message} from 'antd'
import {PlusOutlined} from '@ant-design/icons'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import dialogSelectNorRaw from '@/assets/img/icon/dialog-select-nor.svg'
import dialogSelectSelRaw from '@/assets/img/icon/dialog-select-sel.svg'
import {assetUrl} from '@/utils/asset-url'
import type {CapturedVideoFrame} from '@/utils/video-frame-capture'
import {appendVideoFrame, listVideoFrames, type VideoFrameLocalItem} from '@/utils/video-frame-local-store'
import {videoFrameScopeKey} from '@/utils/video-frame-scope'
import {CaptureVideoFrameModal} from './capture-video-frame-modal'
import {MEDIA_SOURCE} from '@/utils/steps/media-source'
import './select-asset-video-frame-tab-styles'

const dialogSelectNorIcon = assetUrl(dialogSelectNorRaw)
const dialogSelectSelIcon = assetUrl(dialogSelectSelRaw)

export type VideoFrameAssetItem = {
    id: string
    url: string
    thumbnail: string
    title: string
    name: string
    importDate: string
    source: typeof MEDIA_SOURCE.VIDEO_FRAME
    kind: 'image'
}

export interface SelectAssetVideoFrameTabProps {
    open: boolean
    projectId: number
    episodeId?: number | null
    isSelected?: (item: VideoFrameAssetItem) => boolean
    modalZIndex?: number
    onToggle: (item: VideoFrameAssetItem) => void
}

export function SelectAssetVideoFrameTab({
                                             open,
                                             projectId,
                                             episodeId = null,
                                             isSelected = () => false,
                                             modalZIndex = 1200,
                                             onToggle
                                         }: SelectAssetVideoFrameTabProps) {
    const translate = useTranslation()
    const locale = useLocale()
    const [frames, setFrames] = useState<VideoFrameLocalItem[]>([])
    const [captureModalOpen, setCaptureModalOpen] = useState(false)
    const [captureProjectId, setCaptureProjectId] = useState(0)
    const [captureEpisodeId, setCaptureEpisodeId] = useState<number | null>(null)
    const captureProjectIdRef = useRef(captureProjectId)
    captureProjectIdRef.current = captureProjectId
    const captureEpisodeIdRef = useRef(captureEpisodeId)
    captureEpisodeIdRef.current = captureEpisodeId

    function reloadFrames() {
        setFrames(listVideoFrames(projectId, episodeId))
    }

    function toAssetItem(frame: VideoFrameLocalItem): VideoFrameAssetItem {
        return {
            id: frame.id,
            url: frame.url,
            thumbnail: frame.thumbnail || frame.url,
            title: frame.name,
            name: frame.name,
            importDate: frame.createdAt,
            source: MEDIA_SOURCE.VIDEO_FRAME,
            kind: 'image'
        }
    }

    function isFrameSelected(frame: VideoFrameLocalItem): boolean {
        return isSelected(toAssetItem(frame))
    }

    function toggleFrame(frame: VideoFrameLocalItem) {
        onToggle(toAssetItem(frame))
    }

    function openCaptureModal() {
        if (!Number.isFinite(Number(projectId)) || Number(projectId) <= 0) {
            message.error(translate('components.steps.select.asset.video.frame.tab.7dce2767'))
            return
        }
        setCaptureProjectId(Number(projectId))
        const epId = Number(episodeId)
        setCaptureEpisodeId(Number.isFinite(epId) && epId > 0 ? epId : null)
        setCaptureModalOpen(true)
    }

    function createFrameId(): string {
        if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
            return `vf-${crypto.randomUUID()}`
        }
        return `vf-${Date.now()}-${Math.random().toString(36).slice(2)}`
    }

    function onCaptured(payload: CapturedVideoFrame) {
        const saved = appendVideoFrame(captureProjectIdRef.current, captureEpisodeIdRef.current, {
            id: createFrameId(),
            url: payload.url,
            thumbnail: payload.url,
            name: payload.name,
            sourceVideoId: payload.sourceVideoId,
            sourceLabel: payload.sourceLabel,
            capturedAtMs: payload.capturedAtMs
        })
        const capturedScope = videoFrameScopeKey(captureProjectIdRef.current, captureEpisodeIdRef.current)
        const currentScope = videoFrameScopeKey(projectId, episodeId)
        if (capturedScope === currentScope) setFrames((prev) => [...prev, saved])
    }

    function formatDate(value: string): string {
        if (!value) return ''
        return new Date(value).toLocaleString(locale, {
            year: 'numeric',
            month: '2-digit',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit'
        })
    }

    useEffect(() => {
        if (open) reloadFrames()
        else setCaptureModalOpen(false)
    }, [open])

    const scopeMountedRef = useRef(false)
    useEffect(() => {
        if (!scopeMountedRef.current) {
            scopeMountedRef.current = true
            return
        }
        setCaptureModalOpen(false)
        if (open) reloadFrames()
    }, [projectId, episodeId])

    return (
        <div className="savft-root">
            <div className="savft-scroll">
                <div className="savft-grid">
                    <button type="button" className="savft-add-card" onClick={openCaptureModal}>
                        <PlusOutlined className="savft-add-card__icon"/>
                        <span>{translate('components.steps.select.asset.video.frame.tab.2a42d629')}</span>
                    </button>

                    {frames.map((frame) => (
                        <button
                            key={frame.id}
                            type="button"
                            className={`savft-card${isFrameSelected(frame) ? ' is-selected' : ''}`}
                            title={frame.name}
                            onClick={() => toggleFrame(frame)}
                        >
                            <div className="savft-card__media">
                                <ShimmerImage
                                    src={frame.thumbnail || frame.url}
                                    imgClass="savft-card__img"
                                    wrapperClass="savft-card__shimmer"
                                    objectFit="cover"
                                    revealDirection="fade"
                                />
                                <img
                                    className="savft-card__select"
                                    src={isFrameSelected(frame) ? dialogSelectSelIcon : dialogSelectNorIcon}
                                    alt=""
                                />
                            </div>
                            <span className="savft-card__meta">{formatDate(frame.createdAt)}</span>
                        </button>
                    ))}
                </div>
            </div>

            <CaptureVideoFrameModal
                open={captureModalOpen}
                onOpenChange={setCaptureModalOpen}
                projectId={captureProjectId}
                episodeId={captureEpisodeId}
                zIndex={modalZIndex}
                onCaptured={onCaptured}
            />
        </div>
    )
}

export default SelectAssetVideoFrameTab
