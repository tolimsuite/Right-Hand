'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {useEffect, useMemo, useRef, useState} from 'react'
import {message} from 'antd'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {StudioCreditAmount} from '@/components/studio/composer/studio-credit-send-button'
import {CanvasDropdownPopover} from '../../../chrome/canvas-dropdown-menu'
import {CanvasTooltip} from '../../../chrome/canvas-tooltip'
import {requestCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import {useCanvasQuote} from '@/hooks/studio/use-canvas-quote'
import {useCanvasGatewayIdentity} from '@/hooks/studio/use-canvas-gateway-identity'
import {canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {canvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {useUiStore} from '@/stores/canvas/ui'
import type {BillingQuoteVO, UserModelListByFuncGroupVO} from '@/types/business-api'
import type {UserImageGenerationRequest} from '@/types/generation-api'
import type {CanvasNode} from '@/types'
import {apiErrorMessage} from '@/utils/api-error'
import {canvasUserModelListByFuncCodes} from '@/utils/business/model'
import {
    findModelCapability,
    modelForCapability,
    modelSupportsCapability,
    resolveModelSizeOptions
} from '@/utils/model-capability'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {regionThumbStyle} from '@/utils/studio/region-thumb-style'

const FUNC_CODE = 'canvas.image.layer_split'
const CAPABILITY_CODE = 'image_layer_decomposition'
const DEFAULT_PROMPT_KEY = 'components.canvas.node.image.layer.split.canvas.layer.split.dock.e15eb3fc'

type PreparedQuote = {
    fingerprint: string
    identity: string
    source: {resourceId: string; expectedVersion: number}
    quote: BillingQuoteVO
}

export function CanvasLayerSplitDock({node}: {node: CanvasNode}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const {identity, connected} = useCanvasGatewayIdentity()
    const session = useUiStore((state) => state.layerSplitSession)
    const closeSession = useUiStore((state) => state.closeLayerSplitSession)
    const addNode = useUiStore((state) => state.addNode)
    const addConnection = useUiStore((state) => state.addConnection)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const projectId = String(runtime?.project?.projectId || '')
    const [catalog, setCatalog] = useState<{
        projectId: string
        identity: string
        group: UserModelListByFuncGroupVO | null
        error: string
    } | null>(null)
    const [modelCode, setModelCode] = useState('')
    const [size, setSize] = useState('')
    const [layerCount, setLayerCount] = useState<number | null>(null)
    const [textRecognition, setTextRecognition] = useState(false)
    const [promptOverride, setPromptOverride] = useState<string | null>(() => session?.draftPrompt?.trim() || null)
    const [prepared, setPrepared] = useState<PreparedQuote | null>(null)
    const [modelOpen, setModelOpen] = useState(false)
    const [sizeOpen, setSizeOpen] = useState(false)
    const [busy, setBusy] = useState(false)
    const busyRef = useRef(false)
    const regions = session?.regions ?? []
    const activeRegion = regions.find((region) => region.id === session?.activeRegionId) ?? regions.at(-1)
    const prompt = promptOverride ?? translate(DEFAULT_PROMPT_KEY)
    const selectionInstruction = regions
        .map((region, index) => {
            const {x, y, w, h} = region.rect
            return translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.1614b325', {
                p0: index + 1,
                p1: Math.round(x * 100),
                p2: Math.round(y * 100),
                p3: Math.round(w * 100),
                p4: Math.round(h * 100)
            })
        })
        .join(translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.selectionSeparator'))
    const requestPrompt = selectionInstruction
        ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.34c083bf', {
              p0: prompt.trim() ?? '',
              p1: selectionInstruction ?? ''
          })
        : prompt.trim()

    useEffect(() => {
        if (!projectId || !connected) return
        let active = true
        void canvasUserModelListByFuncCodes([FUNC_CODE], projectId)
            .then((groups) => {
                if (active)
                    setCatalog({
                        projectId,
                        identity,
                        group: groups.find((group) => group.funcCode === FUNC_CODE) || null,
                        error: ''
                    })
            })
            .catch((error: unknown) => {
                if (active)
                    setCatalog({
                        projectId,
                        identity,
                        group: null,
                        error: apiErrorMessage(
                            error,
                            translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.df2ac977')
                        )
                    })
            })
        return () => {
            active = false
        }
    }, [projectId, identity, connected])

    const currentCatalog =
        connected && catalog?.projectId === projectId && catalog.identity === identity ? catalog : null
    const group = currentCatalog?.group
    const models = useMemo(
        () => (group?.models || []).filter((item) => modelSupportsCapability(item, CAPABILITY_CODE)),
        [group]
    )
    const selectedCode =
        modelCode ||
        models.find((item) => item.modelCode === group?.defaultModelCode)?.modelCode ||
        models[0]?.modelCode ||
        ''
    const model = models.find((item) => item.modelCode === selectedCode)
    const capability = findModelCapability(model, CAPABILITY_CODE)
    const sizeParameter = capability?.parameterSchema?.find((parameter) => parameter.name === 'size')
    const countParameter = capability?.parameterSchema?.find((parameter) => parameter.name === 'expectedImageCount')
    const minCount = countParameter?.minimum ?? 17
    const maxCount = countParameter?.maximum ?? 17
    const count = layerCount ?? Number(countParameter?.defaultValue ?? 17)
    const countValid = Number.isInteger(count) && count >= minCount && count <= maxCount
    const canRecognizeText = Boolean(
        capability?.parameterSchema
            ?.find((parameter) => parameter.name === 'options')
            ?.properties?.some((parameter) => parameter.name === 'textRecognition')
    )
    const parameters = canRecognizeText ? {textRecognition} : undefined
    const capabilityModel = modelForCapability(model, CAPABILITY_CODE)
    const schemaSizes = (sizeParameter?.choices || []).filter((choice): choice is string => typeof choice === 'string')
    const sizes = schemaSizes.length ? schemaSizes : resolveModelSizeOptions(capabilityModel)
    const defaultSize = String(sizeParameter?.defaultValue || model?.defaultSizeCode || sizes[0] || '').trim()
    const selectedSize =
        sizes.find((item) => item.toLowerCase() === size.toLowerCase()) ||
        sizes.find((item) => item.toLowerCase() === defaultSize.toLowerCase()) ||
        sizes[0] ||
        ''
    const fingerprint = JSON.stringify({
        projectId,
        nodeId: node.id,
        mediaUrl: node.data.mediaUrl,
        modelCode: selectedCode,
        size: selectedSize,
        count,
        parameters,
        prompt: requestPrompt
    })
    const prepareSource = runtime?.prepareLayerSplitSource
    const unavailable = !connected
        ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.ed14b29a')
        : !runtime?.canEdit
          ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.1ec4b019')
          : !runtime.canUseFeature('canvas.generate')
            ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.ee5e93f1')
            : runtime.isNodeBusy(node.id)
              ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.6eb19cb8')
              : !model
                ? currentCatalog
                    ? currentCatalog.error ||
                      translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.140c4ee4')
                    : translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.bcddfba3')
                : !selectedSize
                  ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.ff71d3a9')
                  : !countValid
                    ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.6a0de685', {
                          p0: minCount ?? '',
                          p1: maxCount ?? ''
                      })
                    : ''

    const requestFor = (source: PreparedQuote['source']): UserImageGenerationRequest => ({
        modelName: selectedCode,
        funcCode: FUNC_CODE,
        capabilityCode: CAPABILITY_CODE,
        projectId,
        workspaceId: String(runtime?.project?.workspace.workspaceId || ''),
        clientRequestId: 'layer-split-quote',
        prompt: requestPrompt,
        size: selectedSize,
        expectedImageCount: count,
        parameters,
        imageEdit: {
            operation: 'LAYER_SPLIT',
            sourceResourceId: source.resourceId,
            sourceObjectId: node.id,
            sourceExpectedVersion: source.expectedVersion
        }
    })

    const pricing = useCanvasQuote(
        'layer-split',
        session?.nodeId === node.id && prepareSource && !unavailable && prompt.trim() && regions.length
            ? (JSON.parse(fingerprint) as Record<string, unknown>)
            : null,
        async (_request, signal) => {
            if (!prepareSource)
                throw new Error(translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.9357c5b9'))
            const identity = canvasQuoteIdentity()
            const source = await prepareSource(node.id)
            signal.throwIfAborted()
            const nextQuote = await requestCanvasImageQuote(requestFor(source))
            signal.throwIfAborted()
            if (canvasQuoteIdentity() !== identity)
                throw new Error(translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.4aa2f8f6'))
            setPrepared({fingerprint, identity, source, quote: nextQuote})
            return nextQuote
        }
    )
    const quote = pricing.quote
    const readySource =
        prepared?.fingerprint === fingerprint && prepared.identity === canvasQuoteIdentity() ? prepared.source : null
    const quotedCredits = canvasQuoteCredits(quote)

    if (!session || session.nodeId !== node.id || !runtime) return null

    const submitDisabledReason = !regions.length
        ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.4584a0ed')
        : unavailable ||
          (!prompt.trim()
              ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.dc207490')
              : '') ||
          pricing.error ||
          (!quote && !pricing.loading
              ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.d15b92c8')
              : '')
    const actionHint = !regions.length
        ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.4584a0ed')
        : !prompt.trim()
          ? translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.dc207490')
          : ''

    const run = () => {
        if (busyRef.current || unavailable || !quote || !readySource || !regions.length) return
        busyRef.current = true
        setBusy(true)
        let resultId = ''
        try {
            if (!prompt.trim())
                throw new Error(translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.dc207490'))
            const source = readySource
            const state = useUiStore.getState()
            const sourceNode = state.nodes.find((item) => item.id === node.id)
            if (!sourceNode?.data.mediaUrl)
                throw new Error(translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.a7460827'))
            const occupied = state.nodes.map(toNodeRect)
            const position = placeNodeWithoutOverlap(
                {x: sourceNode.position.x + 310, y: sourceNode.position.y},
                {width: 240, height: 180},
                occupied
            )
            resultId = addNode('image', position, {
                title: translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.8bc74bac', {
                    p0: sourceNode.data.title ?? ''
                }),
                subtitle: translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.2ab4dc16', {
                    p0: sourceNode.data.title ?? ''
                }),
                zoneId: sourceNode.data.zoneId,
                storyboardId: sourceNode.data.storyboardId,
                status: 'queued',
                mediaKind: 'image',
                imagePurpose: 'layer_separation',
                composerHidden: true,
                prompt: requestPrompt,
                model: model!.modelCode,
                modelName: model!.modelName,
                modelCostCredits: model!.costCredits,
                modelIsFree: model!.isFree,
                generationOptions: {...sourceNode.data.generationOptions, count},
                composerRefs: [nodeToComposerRef(sourceNode)],
                imageToolOptions: {sourceNodeId: sourceNode.id, modelCode: model!.modelCode},
                resultSummary: translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.6bf541d2')
            })
            addConnection(
                {
                    source: sourceNode.id,
                    target: resultId,
                    sourceHandle: null,
                    targetHandle: null
                },
                'reference'
            )
            selectNodes([resultId])
            closeSession()
            window.requestAnimationFrame(() => requestNodeToolFocus(resultId))
            void runtime
                .generateNode('image', resultId, requestPrompt, {
                    imageEdit: {
                        sourceNodeId: sourceNode.id,
                        sourceResourceId: source.resourceId,
                        modelCode: model!.modelCode,
                        funcCode: FUNC_CODE,
                        capabilityCode: CAPABILITY_CODE,
                        expectedImageCount: count,
                        parameters,
                        size: selectedSize,
                        imageEdit: {
                            operation: 'LAYER_SPLIT',
                            sourceObjectId: sourceNode.id,
                            sourceExpectedVersion: source.expectedVersion
                        }
                    }
                })
                .then((accepted) => {
                    if (
                        !accepted &&
                        useUiStore.getState().nodes.find((item) => item.id === resultId)?.data.status === 'queued'
                    ) {
                        useUiStore.getState().updateNodeData(resultId, {
                            status: 'failed',
                            errorMessage: translate(
                                'components.canvas.node.image.layer.split.canvas.layer.split.dock.035e869f'
                            )
                        })
                    }
                })
                .catch((error: unknown) => {
                    useUiStore.getState().updateNodeData(resultId, {
                        status: 'failed',
                        errorMessage: apiErrorMessage(
                            error,
                            translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.035e869f')
                        )
                    })
                    message.error(
                        apiErrorMessage(
                            error,
                            translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.035e869f')
                        )
                    )
                })
        } catch (error: unknown) {
            if (resultId)
                useUiStore.getState().updateNodeData(resultId, {
                    status: 'failed',
                    errorMessage: apiErrorMessage(
                        error,
                        translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.035e869f')
                    )
                })
            message.error(
                apiErrorMessage(
                    error,
                    translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.035e869f')
                )
            )
        } finally {
            busyRef.current = false
            setBusy(false)
        }
    }

    return (
        <div
            className="layer-split-panel"
            role="dialog"
            aria-label={translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.a68f0996')}
        >
            <h3 className="layer-split-panel__title">
                {translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.b24494e8')}
            </h3>
            <div className="layer-split-panel__fields">
                <label>
                    {translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.17775bee')}
                    <CanvasDropdownPopover
                        ariaLabel={translate(
                            'components.canvas.node.image.layer.split.canvas.layer.split.dock.312eab1c'
                        )}
                        open={modelOpen}
                        onOpenChange={setModelOpen}
                        items={models.map((item) => ({key: item.modelCode, label: item.modelName}))}
                        activeKey={selectedCode}
                        onSelect={(value) => {
                            if (value === selectedCode) return
                            setModelCode(value)
                            setSize('')
                            setLayerCount(null)
                            setTextRecognition(false)
                            setPrepared(null)
                        }}
                        trigger={
                            <button
                                type="button"
                                className="layer-split-panel__select"
                                disabled={busy || !models.length}
                            >
                                {model?.modelName ||
                                    translate(
                                        'components.canvas.node.image.layer.split.canvas.layer.split.dock.0e5c0f55'
                                    )}
                                <span aria-hidden>⌄</span>
                            </button>
                        }
                    />
                </label>
                <label>
                    {translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.fc11012b')}
                    <CanvasDropdownPopover
                        ariaLabel={translate(
                            'components.canvas.node.image.layer.split.canvas.layer.split.dock.85680d66'
                        )}
                        open={sizeOpen}
                        onOpenChange={setSizeOpen}
                        items={sizes.map((item) => ({key: item, label: item}))}
                        activeKey={selectedSize}
                        onSelect={(value) => {
                            if (value === selectedSize) return
                            setSize(value)
                            setPrepared(null)
                        }}
                        trigger={
                            <button
                                type="button"
                                className="layer-split-panel__select"
                                disabled={busy || !sizes.length}
                            >
                                {selectedSize ||
                                    translate(
                                        'components.canvas.node.image.layer.split.canvas.layer.split.dock.ed64c592'
                                    )}
                                <span aria-hidden>⌄</span>
                            </button>
                        }
                    />
                </label>
            </div>
            {maxCount > minCount || canRecognizeText ? (
                <div className="layer-split-panel__fields">
                    {maxCount > minCount ? (
                        <label>
                            {translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.37051c28')}
                            <input
                                type="number"
                                className="layer-split-panel__select"
                                min={minCount}
                                max={maxCount}
                                value={layerCount !== null && Number.isNaN(layerCount) ? '' : count}
                                disabled={busy}
                                aria-invalid={!countValid}
                                onChange={(event) => setLayerCount(event.target.valueAsNumber)}
                            />
                        </label>
                    ) : null}
                    {canRecognizeText ? (
                        <label>
                            {translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.18b07bae')}
                            <input
                                type="checkbox"
                                checked={textRecognition}
                                disabled={busy}
                                onChange={(event) => setTextRecognition(event.target.checked)}
                            />
                        </label>
                    ) : null}
                </div>
            ) : null}
            <div className="layer-split-panel__prompt-wrap">
                {activeRegion && node.data.mediaUrl ? (
                    <span
                        className="layer-split-panel__thumb"
                        role="img"
                        aria-label={translate(
                            'components.canvas.node.image.layer.split.canvas.layer.split.dock.f2b262ff'
                        )}
                        style={regionThumbStyle(node.data.mediaUrl, activeRegion.rect, 48)}
                    />
                ) : null}
                <textarea
                    className="layer-split-panel__prompt"
                    value={prompt}
                    rows={3}
                    placeholder={translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.63692e07')}
                    onChange={(event) => {
                        setPromptOverride(event.target.value)
                        setPrepared(null)
                    }}
                />
            </div>
            {unavailable ? (
                <p className="layer-split-panel__status" role="status">
                    {unavailable}
                </p>
            ) : null}
            {!unavailable && pricing.error ? (
                <div className="layer-split-panel__status">
                    <p role="status">{pricing.error}</p>
                    <button
                        type="button"
                        className="layer-split-panel__btn layer-split-panel__btn--ghost"
                        disabled={busy || pricing.loading}
                        onClick={pricing.refresh}
                    >
                        {translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.c36f5b04')}
                    </button>
                </div>
            ) : null}

            <div className="layer-split-panel__actions">
                {actionHint && !busy ? (
                    <p className="layer-split-panel__reason" role="status">
                        {actionHint}
                    </p>
                ) : null}
                <button
                    type="button"
                    className="layer-split-panel__btn layer-split-panel__btn--ghost"
                    onClick={() => closeSession()}
                >
                    {translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.000894d0')}
                </button>
                <CanvasTooltip title={submitDisabledReason || undefined}>
                    <span>
                        <button
                            type="button"
                            className="layer-split-panel__btn layer-split-panel__btn--primary"
                            disabled={
                                busy ||
                                Boolean(unavailable) ||
                                !prompt.trim() ||
                                !quote ||
                                !readySource ||
                                !regions.length
                            }
                            onClick={run}
                        >
                            {busy ? (
                                translate('components.canvas.node.image.layer.split.canvas.layer.split.dock.b5c590ac')
                            ) : (
                                <>
                                    <StudioCreditAmount
                                        credits={quotedCredits ?? 0}
                                        isFree={quote?.isFree === true}
                                        authoritative={quotedCredits != null}
                                        pendingQuote={quotedCredits == null}
                                        loading={pricing.loading}
                                        error={pricing.error}
                                        quoteStatus={pricing.status}
                                    />
                                    {translate(
                                        'components.canvas.node.image.layer.split.canvas.layer.split.dock.4d809de5'
                                    )}
                                </>
                            )}
                        </button>
                    </span>
                </CanvasTooltip>
            </div>
        </div>
    )
}
