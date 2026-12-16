'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useRef, useState} from 'react'
import {message} from 'antd'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import {useCanvasQuoteReferencePreparation} from '@/hooks/studio/use-canvas-quote-reference-preparation'
import {canvasResourceMatchesNodeMedia} from '@/utils/canvas/canvas-current-result-resource'
import {StudioCreditSendButton} from '@/components/studio/composer/studio-credit-send-button'
import {StudioModelPicker} from '@/components/studio/composer/studio-model-picker'
import {useImageActions as useStudioImageActions} from '@/hooks/studio/use-image-actions'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode, ImageHdScale as StudioImageHdScale} from '@/types'
import {billingQuoteCreditsForDisplay} from '@/utils/billing-quote-display'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {HD_SCALES as STUDIO_HD_SCALES} from '@/utils/studio/image-ai-tools'
import {loadCanvasImage as loadStudioCanvasImage} from '@/utils/studio/canvas-image-load'
import {estimateCredits as estimateStudioCredits} from '@/utils/studio/credit-estimate'
import {modelSupportsCapability} from '@/utils/model-capability'
import {canvasImageUpscaleScales, canvasImageUpscaleSettings} from '@/utils/studio/canvas-image-upscale'
import './studio-image-ai-tools-styles'

export function StudioImageHdPanel({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const sourceId = node.data.imageToolOptions?.sourceNodeId
    const source = useStudioUiStore((state) => state.nodes.find((item) => item.id === sourceId))
    const actions = useStudioImageActions(source ?? node, {resultNodeId: node.id})
    const [busy, setBusy] = useState(false)
    const busyRef = useRef(false)
    const [sourceSize, setSourceSize] = useState<{url: string; width: number; height: number} | null>(null)
    const [sizeFailedUrl, setSizeFailedUrl] = useState('')
    const options = useMemo(() => node.data.imageToolOptions ?? {}, [node.data.imageToolOptions])
    const scale = options.scale ?? 2
    const models = useMemo(
        () =>
            canvasRuntime
                ? actions.canvasUpscaleModels.data.filter((model) => modelSupportsCapability(model, 'image_upscale'))
                : actions.pools.upscale,
        [actions.canvasUpscaleModels.data, actions.pools.upscale, canvasRuntime]
    )
    const selectedModel = models.find((model) => model.modelCode === options.modelCode) ?? models[0]
    const sourceUrl = source?.data.mediaUrl ?? ''
    const sourceResource =
        source &&
        canvasRuntime
            ?.nodeResources(source.id)
            .find((resource) => resource.mediaType === 'IMAGE' && canvasResourceMatchesNodeMedia(resource, source.data))
    const preparation = useCanvasQuoteReferencePreparation(source ?? node, canvasRuntime, {
        onlySelf: true,
        ownerNodeId: node.id,
        auto: Boolean(sourceUrl && !sourceResource)
    })
    const modelsLoading = canvasRuntime ? actions.canvasUpscaleModels.loading : actions.modelsLoading
    const sizeError =
        sizeFailedUrl === sourceUrl ? translate('components.studio.composer.studio.image.hd.panel.e44f81ea') : ''

    useEffect(() => {
        if (!sourceUrl) return
        let active = true
        void loadStudioCanvasImage(sourceUrl)
            .then((image) => {
                if (active) setSourceSize({url: sourceUrl, width: image.width, height: image.height})
                if (active) setSizeFailedUrl('')
                image.dispose()
            })
            .catch(() => {
                if (!active) return
                setSourceSize(null)
                setSizeFailedUrl(sourceUrl)
            })
        return () => {
            active = false
        }
    }, [sourceUrl])

    const width = sourceSize?.url === sourceUrl ? sourceSize.width * scale : 0
    const height = sourceSize?.url === sourceUrl ? sourceSize.height * scale : 0
    const maxPixels = selectedModel?.capability?.maxOutputPixels
    const scaleOptions = selectedModel ? canvasImageUpscaleScales(selectedModel) : STUDIO_HD_SCALES
    const readingDimensions = !sizeError && scaleOptions.includes(scale) && (!width || !height)
    const dimensionError =
        sizeError ||
        (!scaleOptions.includes(scale)
            ? translate('components.studio.composer.studio.image.hd.panel.0d06b857')
            : !width || !height
              ? translate('components.studio.composer.studio.image.hd.panel.20f136e4')
              : width > 32000 ||
                  height > 32000 ||
                  (typeof maxPixels === 'number' && maxPixels > 0 && width * height > maxPixels)
                ? translate('components.studio.composer.studio.image.hd.panel.dcdeca4f')
                : '')
    const referenceError =
        canvasRuntime && sourceUrl && !sourceResource
            ? translate('components.studio.composer.studio.image.hd.panel.419b7602')
            : ''
    const disabledReason = modelsLoading
        ? translate('components.studio.composer.studio.image.hd.panel.b50ccf74')
        : actions.reasonFor('upscale') ||
          (!selectedModel ? translate('components.studio.composer.studio.image.hd.panel.1c9a17e6') : dimensionError) ||
          referenceError
    const quoteRequest =
        canvasRuntime?.project && !disabledReason && selectedModel && sourceResource
            ? {
                  modelName: selectedModel.modelCode,
                  capabilityCode: 'image_upscale',
                  projectId: String(canvasRuntime.project.projectId),
                  workspaceId: String(canvasRuntime.project.workspace.workspaceId),
                  clientRequestId: 'image-upscale-quote',
                  ...canvasImageUpscaleSettings(selectedModel, sourceSize!.width, sourceSize!.height, scale),
                  expectedImageCount: 1,
                  references: [
                      {
                          resourceId: String(sourceResource.resourceId),
                          mention: translate('components.studio.composer.studio.image.hd.panel.728e2833'),
                          role: 'REFERENCE' as const
                      }
                  ]
              }
            : null
    const quote = useCanvasImageQuote(quoteRequest)
    const credits = canvasRuntime ? studioCanvasQuoteCredits(quote.quote) : billingQuoteCreditsForDisplay(quote.quote)
    const displayedCredits = canvasRuntime
        ? (credits ?? 0)
        : (credits ??
          estimateStudioCredits({
              costCredits: selectedModel?.costCredits,
              count: 1,
              mediaKind: 'image'
          }))
    const sendDisabledReason = preparation.busy
        ? translate('components.studio.composer.studio.image.hd.panel.8cea7b59')
        : preparation.error ||
          disabledReason ||
          (canvasRuntime && quote.quote?.matched === false
              ? translate('components.studio.composer.studio.image.hd.panel.33e56812')
              : '')

    const chooseModel = (modelCode: string) => {
        const model = models.find((item) => item.modelCode === modelCode)
        if (!model) return
        updateNodeData(node.id, {
            model: model.modelCode,
            modelName: model.modelName,
            modelCostCredits: model.costCredits,
            modelIsFree: model.isFree,
            imageToolOptions: {...options, modelCode: model.modelCode}
        })
    }

    const submit = async () => {
        if (busyRef.current) return
        if (sendDisabledReason || !selectedModel || !sourceSize || !sourceId) {
            message.warning(
                sendDisabledReason || translate('components.studio.composer.studio.image.hd.panel.498c886a')
            )
            return
        }
        busyRef.current = true
        setBusy(true)
        try {
            if (canvasRuntime) {
                if (!source || !canvasRuntime.project)
                    throw new Error(translate('components.studio.composer.studio.image.hd.panel.481f5e8f'))
                if (!sourceResource || !quoteRequest || !quote.quote)
                    throw new Error(translate('components.studio.composer.studio.image.hd.panel.ed543d9a'))
            }
            chooseModel(selectedModel.modelCode)
            await actions.upscale({
                modelCode: selectedModel.modelCode,
                sourceWidth: sourceSize.width,
                sourceHeight: sourceSize.height,
                scale
            })
        } catch (error: unknown) {
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.studio.composer.studio.image.hd.panel.864bd405')
            )
        } finally {
            busyRef.current = false
            setBusy(false)
        }
    }

    return (
        <div className="studio-image-ai-panel studio-image-ai-panel--hd nodrag nowheel">
            <header className="studio-image-ai-panel__tabs">
                <button type="button" className="is-active">
                    {translate('components.studio.composer.studio.image.hd.panel.6b278867')}
                </button>
                <button type="button" disabled>
                    {translate('components.studio.composer.studio.image.hd.panel.208d24fc')}
                </button>
            </header>
            <div className="studio-image-ai-panel__rows">
                <label className="studio-image-ai-panel__row">
                    <span>{translate('components.studio.composer.studio.image.hd.panel.55bed09c')}</span>
                    <StudioModelPicker
                        value={selectedModel?.modelCode}
                        mediaKind="image"
                        options={models}
                        optionsLoading={canvasRuntime ? actions.canvasUpscaleModels.loading : actions.modelsLoading}
                        optionsError={canvasRuntime ? actions.canvasUpscaleModels.error : ''}
                        selectedModelMeta={
                            selectedModel
                                ? {
                                      modelName: selectedModel.modelName,
                                      isFree: selectedModel.isFree,
                                      costCredits: selectedModel.costCredits
                                  }
                                : undefined
                        }
                        variant="panel"
                        ariaLabel={translate('components.studio.composer.studio.image.hd.panel.8e8d6f5b')}
                        onChange={(modelCode) => chooseModel(modelCode)}
                    />
                </label>
                <div className="studio-image-ai-panel__row">
                    <span>{translate('components.studio.composer.studio.image.hd.panel.a49c257e')}</span>
                    <div
                        className="studio-image-ai-panel__segment"
                        role="group"
                        aria-label={translate('components.studio.composer.studio.image.hd.panel.a49c257e')}
                    >
                        {scaleOptions.map((item) => (
                            <button
                                key={item}
                                type="button"
                                className={scale === item ? 'is-active' : ''}
                                onClick={() =>
                                    updateNodeData(node.id, {
                                        imageToolOptions: {
                                            ...options,
                                            scale: item as StudioImageHdScale
                                        }
                                    })
                                }
                            >
                                {`${item}x`}
                            </button>
                        ))}
                    </div>
                </div>
                <div className="studio-image-ai-panel__row">
                    <span>{translate('components.studio.composer.studio.image.hd.panel.7261cb4b')}</span>
                    <span>
                        {width && height
                            ? `${width} × ${height}`
                            : translate('components.studio.composer.studio.image.hd.panel.08655893')}
                    </span>
                </div>
                {dimensionError && !readingDimensions ? (
                    <p className="studio-image-ai-panel__hint" role="alert">
                        {dimensionError}
                    </p>
                ) : null}
                {!models.length && !(canvasRuntime ? actions.canvasUpscaleModels.loading : actions.modelsLoading) ? (
                    <p className="studio-image-ai-panel__hint">
                        {translate('components.studio.composer.studio.image.hd.panel.adf4ce26')}
                    </p>
                ) : null}
                {!canvasRuntime && quote.error ? (
                    <p className="studio-image-ai-panel__hint" role="status">
                        {translate('components.studio.composer.studio.image.hd.panel.5f1e11af', {
                            p0: quote.error ?? ''
                        })}
                    </p>
                ) : null}
            </div>
            <footer className="studio-image-ai-panel__footer">
                {sourceUrl ? (
                    <img
                        className="studio-image-ai-panel__thumb"
                        src={sourceUrl}
                        alt={translate('components.studio.composer.studio.image.hd.panel.14d369eb')}
                    />
                ) : (
                    <span />
                )}
                <div className="studio-image-ai-panel__actions">
                    <StudioCreditSendButton
                        credits={displayedCredits}
                        isFree={
                            canvasRuntime
                                ? quote.quote?.isFree === true
                                : quote.quote?.isFree === true || selectedModel?.isFree === true
                        }
                        authoritative={credits != null}
                        pendingQuote={Boolean(canvasRuntime && credits == null)}
                        estimateLoading={Boolean(canvasRuntime && (modelsLoading || quote.loading))}
                        estimateLoadingLabel={
                            modelsLoading
                                ? translate('components.studio.composer.studio.image.hd.panel.45ac1be5')
                                : undefined
                        }
                        showCredits={Boolean(selectedModel)}
                        estimateError={
                            modelsLoading
                                ? ''
                                : preparation.error ||
                                  referenceError ||
                                  quote.error ||
                                  (canvasRuntime && quote.quote?.matched === false
                                      ? translate('components.studio.composer.studio.image.hd.panel.33e56812')
                                      : '')
                        }
                        quoteStatus={
                            Boolean(canvasRuntime)
                                ? modelsLoading
                                    ? 'LOADING'
                                    : referenceError
                                      ? 'BLOCKED'
                                      : quote.status
                                : undefined
                        }

                        disabled={Boolean(sendDisabledReason)}
                        disabledReason={sendDisabledReason}
                        hasContent
                        mode="agent"
                        loading={busy}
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
