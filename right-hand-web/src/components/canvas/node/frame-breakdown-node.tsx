'use client'

import {useTranslation} from '@/locales'
import {
    AppstoreOutlined,
    CloudUploadOutlined,
    LoadingOutlined,
    PlayCircleOutlined,
    SelectOutlined,
    SoundOutlined,
    SwapOutlined,
    ThunderboltOutlined,
    VideoCameraAddOutlined
} from '@ant-design/icons'
import {message} from 'antd'
import {type ChangeEvent, type ReactNode, useMemo, useRef, useState} from 'react'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore} from '@/stores/canvas/ui'
import type {NodeData} from '@/types'
import {resolveMediaPlaybackUrl} from '@/utils/media-fetch'
import {createTrackedObjectUrl, revokeObjectUrl} from '@/utils/object-url'
import {uploadVideoToOssWithToast} from '@/utils/oss-upload'
import {
    FRAME_BREAKDOWN_DIMENSIONS,
    isFrameBreakdownVideoCandidate,
    normalizeFrameBreakdownDimensions,
    toggleFrameBreakdownDimension
} from '@/utils/studio/frame-breakdown'
import {type CanvasDropdownItem, CanvasDropdownPopover} from '../chrome/canvas-dropdown-menu'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'

const DIMENSION_ICONS: Record<string, ReactNode> = {
    storyboard: <AppstoreOutlined />,
    motion: <ThunderboltOutlined />,
    music: <SoundOutlined />
}

export function FrameBreakdownNode({nodeId, data}: {nodeId: string; data: NodeData}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const inputRef = useRef<HTMLInputElement>(null)
    const videoRef = useRef<HTMLVideoElement>(null)
    const [menuOpen, setMenuOpen] = useState(false)
    const [uploadProgress, setUploadProgress] = useState<number | null>(null)
    const [pendingPreviewUrl, setPendingPreviewUrl] = useState<string | null>(null)
    const nodeData = useUiStore((state) => state.nodes.find((node) => node.id === nodeId)?.data) ?? data
    const sourceNode = useUiStore((state) => {
        const sourceNodeId = state.nodes.find((node) => node.id === nodeId)?.data.frameBreakdown?.sourceNodeId
        return sourceNodeId ? state.nodes.find((node) => node.id === sourceNodeId) : undefined
    })
    const hasCanvasVideos = useUiStore((state) =>
        state.nodes.some((candidate) => isFrameBreakdownVideoCandidate(nodeId, candidate))
    )
    const beginReferencePick = useUiStore((state) => state.beginReferencePick)
    const setFrameBreakdownSource = useUiStore((state) => state.setFrameBreakdownSource)
    const updateNodeData = useUiStore((state) => state.updateNodeData)
    const readOnly = Boolean(canvasRuntime && !canvasRuntime.canEdit)
    const dimensions = normalizeFrameBreakdownDimensions(nodeData.frameBreakdown?.dimensions)
    const mediaUrl = pendingPreviewUrl || sourceNode?.data.mediaUrl || nodeData.mediaUrl || ''
    const sourceTitle =
        sourceNode?.data.title ||
        nodeData.frameBreakdown?.sourceTitle ||
        translate('components.canvas.node.frame.breakdown.node.da5277e8')
    const uploading = uploadProgress !== null

    const menuItems = useMemo<CanvasDropdownItem[]>(
        () => [
            {
                key: 'upload',
                label: translate('components.canvas.node.frame.breakdown.node.dbead6dc'),
                icon: <CloudUploadOutlined />,
                disabled: readOnly || uploading,
                disabledHint: readOnly ? translate('components.canvas.node.frame.breakdown.node.5de30c41') : undefined
            },
            {
                key: 'canvas',
                label: translate('components.canvas.node.frame.breakdown.node.1c8da507'),
                icon: <StudioChromeIcon name="reference" fallback={<SelectOutlined />} />,
                disabled: readOnly || !hasCanvasVideos || uploading,
                disabledHint: readOnly
                    ? translate('components.canvas.node.frame.breakdown.node.5de30c41')
                    : !hasCanvasVideos
                      ? translate('components.canvas.node.frame.breakdown.node.8705ef0c')
                      : undefined
            }
        ],
        [hasCanvasVideos, readOnly, uploading, translate]
    )

    const selectSourceAction = (key: string) => {
        if (key === 'upload') {
            inputRef.current?.click()
            return
        }
        if (key === 'canvas') beginReferencePick(nodeId)
    }

    const sourceMenu = (trigger: ReactNode) => (
        <CanvasDropdownPopover
            items={menuItems}
            onSelect={selectSourceAction}
            trigger={trigger}
            placement="bottom"
            open={menuOpen}
            onOpenChange={setMenuOpen}
            ariaLabel={translate('components.canvas.node.frame.breakdown.node.7e62340e')}
        />
    )

    const uploadVideo = async (event: ChangeEvent<HTMLInputElement>) => {
        const file = event.target.files?.[0]
        event.target.value = ''
        if (!file || uploading || readOnly) return
        if (!file.type.startsWith('video/')) {
            message.error(translate('components.canvas.node.frame.breakdown.node.3c7a3892'))
            return
        }

        const previewUrl = createTrackedObjectUrl(file)
        setPendingPreviewUrl(previewUrl)
        setUploadProgress(0)
        try {
            const resource = canvasRuntime ? await canvasRuntime.uploadResource(file, 'VIDEO') : null
            const remoteUrl =
                resource?.resourceUrl ||
                (canvasRuntime ? null : await uploadVideoToOssWithToast(file, setUploadProgress))
            if (!remoteUrl) throw new Error(translate('components.canvas.node.frame.breakdown.node.73ae9bea'))
            const resourceId = resource?.resourceId ? String(resource.resourceId) : undefined
            setFrameBreakdownSource(nodeId, {
                title: file.name,
                mediaUrl: remoteUrl,
                resourceIds: resourceId ? [resourceId] : [],
                primaryResourceId: resourceId
            })
            message.success(translate('components.canvas.node.frame.breakdown.node.16b9f276'))
        } catch (error: unknown) {
            const detail = error as {msg?: string; message?: string}
            message.error(
                detail.msg || detail.message || translate('components.canvas.node.frame.breakdown.node.2da8f3f1')
            )
        } finally {
            revokeObjectUrl(previewUrl)
            setPendingPreviewUrl(null)
            setUploadProgress(null)
        }
    }

    const toggleDimension = (dimension: (typeof FRAME_BREAKDOWN_DIMENSIONS)[number]['id']) => {
        const nextDimensions = toggleFrameBreakdownDimension(dimensions, dimension)
        if (
            nextDimensions.length === dimensions.length &&
            nextDimensions.every((item, index) => item === dimensions[index])
        )
            return
        updateNodeData(
            nodeId,
            {
                frameBreakdown: {
                    ...nodeData.frameBreakdown,
                    dimensions: nextDimensions
                }
            },
            true
        )
    }

    const playPreview = () => {
        if (!videoRef.current || uploading) return
        void videoRef.current.play().catch(() => undefined)
    }

    const stopPreview = () => {
        const video = videoRef.current
        if (!video) return
        video.pause()
        try {
            video.currentTime = 0
        } catch {}
    }

    return (
        <section
            className="frame-breakdown nowheel"
            aria-label={translate('components.canvas.node.frame.breakdown.node.9eea1c7d')}
        >
            <header className="frame-breakdown__header">
                <span className="frame-breakdown__mark">
                    <VideoCameraAddOutlined />
                </span>
                <div>
                    <strong>{translate('components.canvas.node.frame.breakdown.node.dbe2873e')}</strong>
                    <small>{translate('components.canvas.node.frame.breakdown.node.0491c4a7')}</small>
                </div>
                <span className="frame-breakdown__badge">
                    {translate('components.canvas.node.frame.breakdown.node.4148c87f')}
                </span>
            </header>

            <div className="frame-breakdown__section-label">
                <span>{translate('components.canvas.node.frame.breakdown.node.725005ce')}</span>
                {mediaUrl ? (
                    <CanvasTooltip title={sourceTitle}>
                        <small>{sourceTitle}</small>
                    </CanvasTooltip>
                ) : null}
            </div>

            {mediaUrl ? (
                <div
                    className={`frame-breakdown__media${uploading ? ' is-uploading' : ''}`}
                    onMouseEnter={playPreview}
                    onMouseLeave={stopPreview}
                >
                    <video
                        ref={videoRef}
                        src={resolveMediaPlaybackUrl(mediaUrl)}
                        muted
                        loop
                        playsInline
                        preload="metadata"
                        aria-label={translate('components.canvas.node.frame.breakdown.node.9fcebed8', {
                            p0: sourceTitle ?? ''
                        })}
                    />
                    <span className="frame-breakdown__play-hint">
                        <PlayCircleOutlined /> {translate('components.canvas.node.frame.breakdown.node.d0f066a8')}
                    </span>
                    {sourceMenu(
                        <button
                            type="button"
                            className="frame-breakdown__replace nodrag"
                            aria-label={translate('components.canvas.node.frame.breakdown.node.252274db')}
                            disabled={readOnly || uploading}
                        >
                            {uploading ? <LoadingOutlined spin /> : <SwapOutlined />}
                        </button>
                    )}
                    {uploading ? (
                        <span
                            className="frame-breakdown__upload-progress"
                            role="progressbar"
                            aria-valuemin={0}
                            aria-valuemax={100}
                            aria-valuenow={uploadProgress ?? 0}
                        >
                            <i style={{width: `${Math.max(3, uploadProgress ?? 0)}%`}} />
                        </span>
                    ) : null}
                </div>
            ) : (
                sourceMenu(
                    <button type="button" className="frame-breakdown__empty nodrag" disabled={readOnly}>
                        <VideoCameraAddOutlined />
                        <strong>{translate('components.canvas.node.frame.breakdown.node.691aad60')}</strong>
                        <span>{translate('components.canvas.node.frame.breakdown.node.e85d0309')}</span>
                    </button>
                )
            )}

            <div className="frame-breakdown__section-label frame-breakdown__section-label--dimensions">
                <span>{translate('components.canvas.node.frame.breakdown.node.279eeb79')}</span>
                <small>{translate('components.canvas.node.frame.breakdown.node.4c03167e')}</small>
            </div>
            <div
                className="frame-breakdown__dimensions"
                role="group"
                aria-label={translate('components.canvas.node.frame.breakdown.node.279eeb79')}
            >
                {FRAME_BREAKDOWN_DIMENSIONS.map((item) => {
                    const active = dimensions.includes(item.id)
                    return (
                        <CanvasTooltip key={item.id} title={item.description}>
                            <button
                                type="button"
                                className={`nodrag${active ? ' is-active' : ''}`}
                                aria-pressed={active}
                                disabled={readOnly}
                                onClick={() => toggleDimension(item.id)}
                            >
                                {DIMENSION_ICONS[item.id]}
                                <span>{item.label}</span>
                            </button>
                        </CanvasTooltip>
                    )
                })}
            </div>

            <button
                type="button"
                className="frame-breakdown__start nodrag"
                disabled={!mediaUrl || uploading || readOnly}
                onClick={() => message.info(translate('components.canvas.node.frame.breakdown.node.8d9b92a3'))}
            >
                <PlayCircleOutlined />
                <span>
                    {mediaUrl
                        ? translate('components.canvas.node.frame.breakdown.node.b7d9275a')
                        : translate('components.canvas.node.frame.breakdown.node.1ad2d724')}
                </span>
            </button>

            <input
                ref={inputRef}
                type="file"
                accept="video/mp4,video/webm,video/quicktime,video/*"
                hidden
                onChange={(event) => {
                    void uploadVideo(event)
                }}
            />
        </section>
    )
}
