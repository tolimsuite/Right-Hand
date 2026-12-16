'use client'

import {useTranslation} from '@/locales'
import {useMemo, useState} from 'react'
import {message} from 'antd'
import {StudioCreditSendButton} from '@/components/studio/composer/studio-credit-send-button'
import {useVideoOperation as useStudioVideoOperation} from '@/hooks/studio/use-video-operation'
import {useCanvasVideoToolQuote} from '@/hooks/studio/use-canvas-video-tool-quote'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useCanvasModelsByFunc as useStudioCanvasModelsByFunc} from '@/hooks/studio/use-catalog'
import {findModelCapability, modelSupportsCapability, resolveCapabilityRecord} from '@/utils/model-capability'
import {resolveStudioVideoHdCapabilities} from '@/utils/studio/video-hd-capabilities'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {
    CanvasNode as StudioCanvasNode,
    VideoFrameRate as StudioVideoFrameRate,
    VideoInterpolationMode as StudioVideoInterpolationMode,
    VideoResolution as StudioVideoResolution,
    VideoSlowMotionFactor as StudioVideoSlowMotionFactor
} from '@/types'
import {resolveMediaPlaybackUrl} from '@/utils/media-fetch'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {StudioModelPicker} from './studio-model-picker'
import {StudioPanelSelectTrigger} from './studio-panel-select-trigger'
import './studio-image-ai-tools-styles'
import './studio-video-tools-styles'

export const STUDIO_VIDEO_FRAME_RATES: StudioVideoFrameRate[] = [23.976, 24, 25, 29.97, 30, 48, 50, 59.94, 60, 120]
export const STUDIO_VIDEO_RESOLUTIONS: StudioVideoResolution[] = ['1080', '2K', '4K']
export const STUDIO_VIDEO_SLOW_MOTION_FACTORS: StudioVideoSlowMotionFactor[] = [1, 2, 3, 4, 5]

export function StudioVideoHdPanel({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const sourceId = node.data.videoToolOptions?.sourceNodeId
    const source = useStudioUiStore((state) => state.nodes.find((item) => item.id === sourceId))
    const operation = useStudioVideoOperation()
    const canvasRuntime = useCanvasProjectRuntime()
    const poolKey = String(canvasRuntime?.project?.projectId ?? '')
    const catalog = useStudioCanvasModelsByFunc('video_enhance', poolKey, Boolean(canvasRuntime))
    const pool = {...catalog, models: catalog.data.filter((item) => modelSupportsCapability(item, 'video_enhance'))}
    const options = node.data.videoToolOptions ?? {}
    const selectedModel = pool.models.find((model) => model.modelCode === node.data.model)
    const capability = {
        ...resolveCapabilityRecord(selectedModel),
        ...findModelCapability(selectedModel, 'video_enhance')?.presentation
    }
    const [sourceMetadata, setSourceMetadata] = useState<{url: string; width: number; height: number} | null>(null)
    const sourceHeight =
        sourceMetadata && sourceMetadata.url === source?.data.mediaUrl
            ? Math.min(sourceMetadata.width, sourceMetadata.height)
            : null
    const {resolutions, requiresSourceMetadata, supportsInterpolation, supportsSlowMotion} =
        resolveStudioVideoHdCapabilities(capability, sourceHeight, STUDIO_VIDEO_RESOLUTIONS)
    const resolution = resolutions.includes(options.resolution!) ? options.resolution! : resolutions[0]
    const interpolationMode = supportsInterpolation ? (options.interpolationMode ?? 'none') : 'none'
    const frameRate = options.frameRate ?? 60
    const slowMotionFactor = supportsSlowMotion ? (options.slowMotionFactor ?? 1) : 1
    const processing = node.data.status === 'queued' || node.data.status === 'generating'
    const quote = useCanvasVideoToolQuote(
        source &&
            resolution &&
            canvasRuntime &&
            !pool.loading &&
            pool.models.some((model) => model.modelCode === node.data.model)
            ? {
                  source,
                  targetNodeId: node.id,
                  operation: 'ENHANCE',
                  label: translate('components.studio.composer.studio.video.hd.panel.714a0512'),
                  modelCode: node.data.model,
                  resolution,
                  interpolationMode,
                  slowMotionFactor,
                  ...(interpolationMode === 'high_quality' ? {frameRate} : {})
              }
            : null,
        canvasRuntime
    )
    const quotedCredits = studioCanvasQuoteCredits(quote.quote)
    const credits = canvasRuntime
        ? (quotedCredits ?? 0)
        : node.data.modelIsFree
          ? 0
          : Math.max(0, Number(node.data.modelCostCredits) || 0)
    const patchOptions = (patch: Partial<NonNullable<StudioCanvasNode['data']['videoToolOptions']>>) => {
        const latest = useStudioUiStore.getState().nodes.find((item) => item.id === node.id)
        updateNodeData(node.id, {
            videoToolOptions: {
                ...latest?.data.videoToolOptions,
                ...patch,
                sourceNodeId: sourceId
            }
        })
    }

    const interpolationItems = useMemo(
        () => [
            {key: 'none', label: translate('components.studio.composer.studio.video.hd.panel.5ba2400d')},
            {key: 'high_quality', label: translate('components.studio.composer.studio.video.hd.panel.fe461733')}
        ],
        [translate]
    )
    const frameRateItems = useMemo(
        () =>
            STUDIO_VIDEO_FRAME_RATES.map((value) => ({
                key: String(value),
                label: `${value} FPS`
            })),
        []
    )
    const slowMotionItems = useMemo(
        () =>
            STUDIO_VIDEO_SLOW_MOTION_FACTORS.map((value) => ({
                key: String(value),
                label:
                    value === 1 ? translate('components.studio.composer.studio.video.hd.panel.bcd3d22e') : `${value}×`
            })),
        [translate]
    )

    const submit = async () => {
        if (processing) return
        if (!source?.data.mediaUrl) {
            message.warning(translate('components.studio.composer.studio.video.hd.panel.08f525db'))
            return
        }
        if (!node.data.model || !resolution) {
            message.warning(translate('components.studio.composer.studio.video.hd.panel.39b5e441'))
            return
        }
        await operation.run({
            source,
            targetNodeId: node.id,
            operation: 'ENHANCE',
            label: translate('components.studio.composer.studio.video.hd.panel.714a0512'),
            modelCode: node.data.model,
            resolution,
            interpolationMode,
            slowMotionFactor,
            ...(interpolationMode === 'high_quality' ? {frameRate} : {})
        })
    }

    return (
        <div className="studio-image-ai-panel studio-video-hd-panel nodrag nowheel">
            <div className="studio-image-ai-panel__rows">
                <div className="studio-image-ai-panel__row">
                    <span>{translate('components.studio.composer.studio.video.hd.panel.47eb1006')}</span>
                    <StudioModelPicker
                        value={node.data.model}
                        mediaKind="video"
                        options={canvasRuntime ? pool.models : undefined}
                        optionsLoading={canvasRuntime ? pool.loading : false}
                        optionsError={canvasRuntime ? pool.error : ''}
                        preferredModelCode={canvasRuntime ? pool.defaultModelCode : undefined}
                        variant="panel"
                        onChange={(model, item) =>
                            updateNodeData(node.id, {
                                model,
                                modelName: item.modelName,
                                modelCostCredits: item.costCredits,
                                modelIsFree: item.isFree
                            })
                        }
                    />
                </div>
                <div className="studio-image-ai-panel__row">
                    <span>{translate('components.studio.composer.studio.video.hd.panel.d6f38374')}</span>
                    <div
                        className="studio-image-ai-panel__segment studio-video-hd-panel__resolution"
                        role="tablist"
                        aria-label={translate('components.studio.composer.studio.video.hd.panel.b0d0dae4')}
                    >
                        {resolutions.map((value) => (
                            <button
                                key={value}
                                type="button"
                                role="tab"
                                aria-selected={resolution === value}
                                className={resolution === value ? 'is-active' : ''}
                                onClick={() => patchOptions({resolution: value})}
                            >
                                {value === '720' ? '720p' : value}
                            </button>
                        ))}
                    </div>
                    {!resolutions.length && (
                        <small role="status">
                            {requiresSourceMetadata && sourceHeight == null
                                ? translate('components.studio.composer.studio.video.hd.panel.6d93ee1a')
                                : translate('components.studio.composer.studio.video.hd.panel.549bdc26')}
                        </small>
                    )}
                </div>
                {supportsInterpolation && (
                    <div className="studio-image-ai-panel__row">
                        <span>{translate('components.studio.composer.studio.video.hd.panel.dbb9cb87')}</span>
                        <StudioCanvasDropdownPopover
                            placement="topRight"
                            ariaLabel={translate('components.studio.composer.studio.video.hd.panel.dbb9cb87')}
                            activeKey={interpolationMode}
                            items={interpolationItems}
                            onSelect={(key) => {
                                if (key === 'none' && slowMotionFactor > 1) {
                                    patchOptions({interpolationMode: 'none', slowMotionFactor: 1})
                                    message.info(translate('components.studio.composer.studio.video.hd.panel.93db7d43'))
                                    return
                                }
                                patchOptions({interpolationMode: key as StudioVideoInterpolationMode})
                            }}
                            trigger={
                                <StudioPanelSelectTrigger
                                    label={
                                        interpolationMode === 'high_quality'
                                            ? translate('components.studio.composer.studio.video.hd.panel.fe461733')
                                            : translate('components.studio.composer.studio.video.hd.panel.5ba2400d')
                                    }
                                    ariaLabel={translate('components.studio.composer.studio.video.hd.panel.82e1fa10')}
                                />
                            }
                        />
                    </div>
                )}
                {interpolationMode === 'high_quality' ? (
                    <div className="studio-image-ai-panel__row">
                        <span>{translate('components.studio.composer.studio.video.hd.panel.984473bb')}</span>
                        <StudioCanvasDropdownPopover
                            placement="topRight"
                            ariaLabel={translate('components.studio.composer.studio.video.hd.panel.984473bb')}
                            activeKey={String(frameRate)}
                            items={frameRateItems}
                            onSelect={(key) => patchOptions({frameRate: Number(key) as StudioVideoFrameRate})}
                            trigger={
                                <StudioPanelSelectTrigger
                                    label={`${frameRate} FPS`}
                                    ariaLabel={translate('components.studio.composer.studio.video.hd.panel.154d8784')}
                                />
                            }
                        />
                    </div>
                ) : null}
                {supportsSlowMotion && (
                    <div className="studio-image-ai-panel__row">
                        <span>{translate('components.studio.composer.studio.video.hd.panel.31e36801')}</span>
                        <StudioCanvasDropdownPopover
                            placement="topRight"
                            ariaLabel={translate('components.studio.composer.studio.video.hd.panel.31e36801')}
                            activeKey={String(slowMotionFactor)}
                            items={slowMotionItems}
                            onSelect={(key) => {
                                const factor = Number(key) as StudioVideoSlowMotionFactor
                                if (factor > 1 && interpolationMode === 'none') {
                                    patchOptions({slowMotionFactor: factor, interpolationMode: 'high_quality'})
                                    message.info(translate('components.studio.composer.studio.video.hd.panel.ba8cf669'))
                                    return
                                }
                                patchOptions({slowMotionFactor: factor})
                            }}
                            trigger={
                                <StudioPanelSelectTrigger
                                    label={
                                        slowMotionFactor === 1
                                            ? translate('components.studio.composer.studio.video.hd.panel.bcd3d22e')
                                            : `${slowMotionFactor}×`
                                    }
                                    ariaLabel={translate('components.studio.composer.studio.video.hd.panel.10a748cc')}
                                />
                            }
                        />
                    </div>
                )}
            </div>
            <footer className="studio-image-ai-panel__footer">
                {source?.data.mediaUrl ? (
                    <video
                        className="studio-image-ai-panel__thumb"
                        src={resolveMediaPlaybackUrl(source.data.mediaUrl)}
                        muted
                        playsInline
                        preload="metadata"
                        onLoadedMetadata={(event) =>
                            setSourceMetadata({
                                url: source.data.mediaUrl!,
                                width: event.currentTarget.videoWidth,
                                height: event.currentTarget.videoHeight
                            })
                        }
                        onError={() => setSourceMetadata({url: source.data.mediaUrl!, width: 0, height: 0})}
                    />
                ) : (
                    <span />
                )}
                <div className="studio-image-ai-panel__actions">
                    <span className="studio-image-ai-panel__eta">
                        {resolution} ·{' '}
                        {interpolationMode === 'high_quality'
                            ? `${frameRate} FPS`
                            : translate('components.studio.composer.studio.video.hd.panel.5ba2400d')}{' '}
                        · {slowMotionFactor}×
                    </span>
                    <StudioCreditSendButton
                        credits={credits}
                        isFree={canvasRuntime ? quote.quote?.isFree === true : Boolean(node.data.modelIsFree)}
                        authoritative={Boolean(canvasRuntime && quotedCredits != null)}
                        pendingQuote={Boolean(
                            canvasRuntime
                                ? quotedCredits == null
                                : pool.loading || !node.data.model || (!node.data.modelIsFree && credits === 0)
                        )}
                        estimateLoading={Boolean(canvasRuntime && (pool.loading || quote.loading))}
                        estimateLoadingLabel={
                            pool.loading
                                ? translate('components.studio.composer.studio.video.hd.panel.45ac1be5')
                                : undefined
                        }
                        estimateError={
                            canvasRuntime && !pool.loading
                                ? pool.error ||
                                  quote.error ||
                                  (quote.quote?.matched === false
                                      ? translate('components.studio.composer.studio.video.hd.panel.33e56812')
                                      : '')
                                : ''
                        }
                        quoteStatus={Boolean(canvasRuntime) ? (pool.loading ? 'LOADING' : quote.status) : undefined}

                        showCredits
                        hasContent={Boolean(source?.data.mediaUrl && node.data.model)}
                        mode="agent"
                        loading={operation.busy || processing}
                        disabled={!source?.data.mediaUrl || !node.data.model || !resolution || processing}
                        className="composer__send"
                        onSend={() => {
                            void submit()
                        }}
                    />
                </div>
            </footer>
        </div>
    )
}

export default StudioVideoHdPanel
