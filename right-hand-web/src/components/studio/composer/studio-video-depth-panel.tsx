'use client'

import {useTranslation} from '@/locales'
import {useRef} from 'react'
import {LoadingOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useVideoOperation as useStudioVideoOperation} from '@/hooks/studio/use-video-operation'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useCanvasModelsByFunc as useStudioCanvasModelsByFunc} from '@/hooks/studio/use-catalog'
import {useCanvasVideoToolQuote} from '@/hooks/studio/use-canvas-video-tool-quote'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {modelSupportsCapability} from '@/utils/model-capability'
import type {CanvasNode as StudioCanvasNode, VideoDepthResolution as StudioVideoDepthResolution} from '@/types'
import {
    DEPTH_CAPTURE_ENABLED as STUDIO_DEPTH_CAPTURE_ENABLED,
    resolveDepthSource as resolveStudioDepthSource
} from '@/utils/studio/video-depth'
import './studio-video-depth-styles'

const RESOLUTIONS: StudioVideoDepthResolution[] = ['480', '720']

export function StudioVideoDepthPanel({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const nodes = useStudioUiStore((state) => state.nodes)
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const operation = useStudioVideoOperation()
    const canvasRuntime = useCanvasProjectRuntime()
    const enabled = Boolean(canvasRuntime) || STUDIO_DEPTH_CAPTURE_ENABLED
    const submitting = useRef(false)
    const source = resolveStudioDepthSource(node, nodes)
    const pool = useStudioCanvasModelsByFunc(
        'video_depth_map',
        String(canvasRuntime?.project?.projectId || ''),
        Boolean(canvasRuntime)
    )
    const modelCode = pool.data.find((item) => modelSupportsCapability(item, 'video_depth_map'))?.modelCode
    const quote = useCanvasVideoToolQuote(
        canvasRuntime && source?.data.mediaUrl && modelCode
            ? {
                  source,
                  targetNodeId: node.id,
                  operation: 'DEPTH_CAPTURE',
                  label: translate('components.studio.composer.studio.video.depth.panel.ec43c3ef'),
                  modelCode
              }
            : null,
        canvasRuntime
    )
    const quotedCredits = studioCanvasQuoteCredits(quote.quote)
    const quoteError =
        pool.error ||
        quote.error ||
        (quote.quote?.matched === false
            ? translate('components.studio.composer.studio.video.depth.panel.33e56812')
            : '')
    const resolution = node.data.videoToolOptions?.depthResolution === '720' ? '720' : '480'
    const processing = operation.busy || node.data.status === 'generating' || node.data.status === 'queued'

    const selectResolution = (value: StudioVideoDepthResolution) => {
        if (processing) return
        const current = useStudioUiStore.getState().nodes.find((item) => item.id === node.id)
        if (!current) return
        updateNodeData(node.id, {videoToolOptions: {...current.data.videoToolOptions, depthResolution: value}})
    }
    const submit = async () => {
        if (processing || submitting.current || !enabled || (canvasRuntime && (quotedCredits == null || quote.loading)))
            return
        const store = useStudioUiStore.getState()
        const current = store.nodes.find((item) => item.id === node.id)
        if (!current || current.data.mediaUrl || ['generating', 'queued'].includes(current.data.status)) return
        const input = resolveStudioDepthSource(current, store.nodes)
        if (!input?.data.mediaUrl) {
            message.warning(translate('components.studio.composer.studio.video.depth.panel.df3c63c2'))
            return
        }
        submitting.current = true
        try {
            await operation.run({
                source: input,
                targetNodeId: node.id,
                operation: 'DEPTH_CAPTURE',
                label: translate('components.studio.composer.studio.video.depth.panel.ec43c3ef'),
                modelCode,
                resolution: current.data.videoToolOptions?.depthResolution === '720' ? '720' : '480'
            })
        } finally {
            submitting.current = false
        }
    }

    return (
        <section
            className="studio-video-depth-panel nodrag nowheel"
            aria-label={translate('components.studio.composer.studio.video.depth.panel.dd8999e6')}
            aria-busy={processing}
        >
            <strong>{translate('components.studio.composer.studio.video.depth.panel.ec43c3ef')}</strong>
            <span>{translate('components.studio.composer.studio.video.depth.panel.fc11012b')}</span>
            {canvasRuntime ? (
                <small>{translate('components.studio.composer.studio.video.depth.panel.7058daf1')}</small>
            ) : (
                <div
                    className="studio-video-depth-panel__resolutions"
                    role="tablist"
                    aria-label={translate('components.studio.composer.studio.video.depth.panel.307ed44b')}
                >
                    {RESOLUTIONS.map((value, index) => (
                        <button
                            key={value}
                            type="button"
                            role="tab"
                            aria-selected={resolution === value}
                            tabIndex={resolution === value ? 0 : -1}
                            disabled={processing}
                            onClick={() => selectResolution(value)}
                            onKeyDown={(event) => {
                                if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
                                event.preventDefault()
                                const next = event.key === 'Home' ? 0 : event.key === 'End' ? 1 : 1 - index
                                selectResolution(RESOLUTIONS[next])
                                event.currentTarget.parentElement
                                    ?.querySelectorAll<HTMLButtonElement>('button')
                                    [next]?.focus()
                            }}
                        >{`${value} P`}</button>
                    ))}
                </div>
            )}
            {!enabled ? (
                <small role="status">{translate('components.studio.composer.studio.video.depth.panel.7c4a9c81')}</small>
            ) : !source?.data.mediaUrl ? (
                <small role="status">{translate('components.studio.composer.studio.video.depth.panel.08674f04')}</small>
            ) : null}
            {canvasRuntime ? (
                <small className="studio-video-depth-panel__price" role="status">
                    {quotedCredits != null && !quoteError
                        ? quote.quote?.isFree
                            ? translate('components.studio.composer.studio.video.depth.panel.81824b04')
                            : translate('components.studio.composer.studio.video.depth.panel.fec730f9', {
                                  p0: quotedCredits ?? ''
                              })
                        : '\u00a0'}
                </small>
            ) : null}
            <StudioCanvasTooltip
                title={
                    quoteError
                        ? translate('components.studio.composer.studio.video.depth.panel.b253bf09')
                        : !source?.data.mediaUrl
                          ? translate('components.studio.composer.studio.video.depth.panel.e75eef40')
                          : undefined
                }
            >
                <span className="studio-video-depth-panel__action">
                    <button
                        type="button"
                        className="video-depth__confirm"
                        disabled={
                            !enabled ||
                            !source?.data.mediaUrl ||
                            processing ||
                            Boolean(canvasRuntime && quotedCredits == null)
                        }
                        onClick={() => {
                            void submit()
                        }}
                    >
                        {processing ? (
                            <>
                                <LoadingOutlined aria-hidden spin />{' '}
                                {translate('components.studio.composer.studio.video.depth.panel.86cdfc5b')}
                            </>
                        ) : (
                            translate('components.studio.composer.studio.video.depth.panel.c2c7cf6e')
                        )}
                    </button>
                </span>
            </StudioCanvasTooltip>
        </section>
    )
}
