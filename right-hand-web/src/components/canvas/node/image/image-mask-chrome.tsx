'use client'

import {useTranslation} from '@/locales'
import {type ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {
    BorderOutlined,
    ClearOutlined,
    CloseOutlined,
    ColumnWidthOutlined,
    HighlightOutlined,
    RedoOutlined,
    UndoOutlined
} from '@ant-design/icons'
import {message, Slider} from 'antd'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {StudioCreditSendButton} from '@/components/studio/composer/studio-credit-send-button'
import {useImageActions} from '@/hooks/studio/use-image-actions'
import {useCanvasImageEdit} from '@/hooks/studio/use-canvas-image-edit'
import {requestCanvasImageQuote, useCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode, ImageEditSession, ImageMaskTool} from '@/types'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {
    CROP_ASPECT_RATIOS,
    EXPAND_COUNTS,
    EXPAND_QUALITIES,
    MASK_BRUSH_DEFAULT,
    MASK_BRUSH_MAX,
    MASK_BRUSH_MIN
} from '@/utils/studio/image-ai-tools'
import {buildCanvasImageEditMaskFile, buildMaskedEditReferenceFile} from '@/utils/studio/image-mask'
import {canvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {
    buildCountSelectOptions,
    buildQualitySelectOptions,
    modelForCapability,
    parseModelCapability,
    pickMatchedOption,
    resolveModelSizeOptions
} from '@/utils/model-capability'
import {applyRepaintResultToLayerSeparation} from '@/utils/studio/layer-separation'
import {buildCanvasImageEditOutputSettings} from '@/utils/studio/canvas-image-edit-settings'
import {loadCanvasImage} from '@/utils/studio/canvas-image-load'
import {getMaskOverlay, subscribeMaskOverlay} from '@/utils/studio/mask-overlay-registry'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import {CanvasTooltip} from '../../chrome/canvas-tooltip'
import '@/components/studio/composer/studio-image-lighting-panel-styles'
import '@/components/studio/composer/studio-image-ai-tools-styles'

function useMaskOverlay(nodeId: string) {
    const [version, setTick] = useState(0)
    useEffect(() => subscribeMaskOverlay(() => setTick((value) => value + 1)), [])
    return {mask: getMaskOverlay(nodeId), version}
}

function MaskToolButton({
    label,
    active,
    disabled,
    onClick,
    children
}: {
    label: string
    active?: boolean
    disabled?: boolean
    onClick: () => void
    children: ReactNode
}) {
    useTranslation()
    return (
        <CanvasTooltip title={label} placement="bottom">
            <button
                type="button"
                className={`image-tool-bar__tool${active ? ' is-active' : ''}`}
                aria-label={label}
                disabled={disabled}
                onClick={onClick}
            >
                {children}
            </button>
        </CanvasTooltip>
    )
}

export function ImageMaskTopToolbar({nodeId}: {nodeId: string}) {
    const translate = useTranslation()
    const session = useUiStore((state) => state.imageEditSession)
    const patchImageEditSession = useUiStore((state) => state.patchImageEditSession)
    const closeImageEditSession = useUiStore((state) => state.closeImageEditSession)
    const {mask} = useMaskOverlay(nodeId)

    if (!session || (session.mode !== 'erase' && session.mode !== 'repaint') || session.nodeId !== nodeId) {
        return null
    }

    const tool = session.maskTool ?? 'brush'
    const brushSize = session.brushSize ?? MASK_BRUSH_DEFAULT
    const title =
        session.mode === 'erase'
            ? translate('components.canvas.node.image.image.mask.chrome.60688bfb')
            : translate('components.canvas.node.image.image.mask.chrome.e8580977')

    const setTool = (next: ImageMaskTool) => {
        patchImageEditSession({maskTool: next})
    }

    return (
        <div className="image-tool-bar image-tool-bar--mask-top image-tool-bar--chrome">
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.image.mask.chrome.329a817a', {p0: title ?? ''})}
                onClick={() => closeImageEditSession()}
            >
                <CloseOutlined />
                <span>{title}</span>
            </button>
            <span className="image-tool-bar__divider" />
            <MaskToolButton
                label={translate('components.canvas.node.image.image.mask.chrome.e5ddb044')}
                active={tool === 'brush'}
                onClick={() => setTool('brush')}
            >
                <HighlightOutlined />
            </MaskToolButton>
            <MaskToolButton
                label={translate('components.canvas.node.image.image.mask.chrome.f2764029')}
                active={tool === 'rect'}
                onClick={() => setTool('rect')}
            >
                <BorderOutlined />
            </MaskToolButton>
            <MaskToolButton
                label={translate('components.canvas.node.image.image.mask.chrome.a5b362c6')}
                active={tool === 'eraser'}
                onClick={() => setTool('eraser')}
            >
                <ClearOutlined />
            </MaskToolButton>
            <span className="image-tool-bar__divider" />
            <CanvasTooltip
                title={translate('components.canvas.node.image.image.mask.chrome.b6b25eeb')}
                placement="bottom"
            >
                <div className="image-tool-bar__brush image-lighting-slider">
                    <ColumnWidthOutlined aria-hidden />
                    <div className="image-lighting-slider__row">
                        <Slider
                            min={MASK_BRUSH_MIN}
                            max={MASK_BRUSH_MAX}
                            step={0.01}
                            value={brushSize}
                            tooltip={{formatter: null}}
                            onChange={(value) => patchImageEditSession({brushSize: Number(value)})}
                        />
                    </div>
                </div>
            </CanvasTooltip>
            <span className="image-tool-bar__divider" />
            <MaskToolButton
                label={translate('components.canvas.node.image.image.mask.chrome.041da4d4')}
                disabled={!mask?.canUndo()}
                onClick={() => {
                    mask?.undo()
                }}
            >
                <UndoOutlined />
            </MaskToolButton>
            <MaskToolButton
                label={translate('components.canvas.node.image.image.mask.chrome.57d02f90')}
                disabled={!mask?.canRedo()}
                onClick={() => {
                    mask?.redo()
                }}
            >
                <RedoOutlined />
            </MaskToolButton>
        </div>
    )
}

export function ImageMaskBottomToolbar({nodeId}: {nodeId: string}) {
    const session = useUiStore((state) => state.imageEditSession)
    const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
    if (!session || (session.mode !== 'erase' && session.mode !== 'repaint') || session.nodeId !== nodeId || !node) {
        return null
    }
    return <ImageMaskBottomToolbarInner key={`${node.id}:${session.mode}`} node={node} session={session} />
}

function ImageMaskBottomToolbarInner({node, session}: {node: CanvasNode; session: ImageEditSession}) {
    const translate = useTranslation()
    const patchImageEditSession = useUiStore((state) => state.patchImageEditSession)
    const closeImageEditSession = useUiStore((state) => state.closeImageEditSession)
    const updateNodeData = useUiStore((state) => state.updateNodeData)
    const layerSeparation = node.data.layerSeparation
    const actions = useImageActions(node, {
        resultNodeId: layerSeparation ? node.id : null
    })
    const canvasEdit = useCanvasImageEdit(node)
    const {mask, version: maskVersion} = useMaskOverlay(node.id)
    const [busy, setBusy] = useState(false)
    const busyRef = useRef(false)
    const [sourceResource, setSourceResource] = useState<{key: string; resourceId: string} | null>(null)
    const [quoteMaskResource, setQuoteMaskResource] = useState<{key: string; resourceId: string} | null>(null)
    const [sourceSize, setSourceSize] = useState<{width: number; height: number} | null>(null)
    const [wholeImage, setWholeImage] = useState(false)
    const [modelOpen, setModelOpen] = useState(false)
    const [ratioOpen, setRatioOpen] = useState(false)
    const [qualityOpen, setQualityOpen] = useState(false)
    const [countOpen, setCountOpen] = useState(false)

    type ImageToolOptions = NonNullable<CanvasNode['data']['imageToolOptions']>
    const [options, setOptions] = useState<ImageToolOptions>(() => ({
        provider: 'PRO',
        aspectRatio: session.aspectRatio ?? node.data.generationOptions?.aspectRatio ?? '1:1',
        quality: node.data.generationOptions?.quality ?? '2K',
        count: 1
    }))
    const model = options.provider ?? 'PRO'
    const aspectRatio = options.aspectRatio ?? session.aspectRatio ?? '1:1'
    const quality = options.quality ?? '2K'
    const count = options.count ?? 1
    const prompt = session.repaintPrompt ?? ''
    const credits = 10 + count * 4
    const isRepaint = session.mode === 'repaint'
    const funcCode = isRepaint ? 'canvas.image.redraw' : 'canvas.image.erase'
    const capabilityCode = isRepaint && wholeImage ? 'image_edit' : 'image_inpainting'
    const canvasSelection = canvasEdit.select(funcCode, capabilityCode, options.modelCode)
    const {active: canvasEditActive, project: canvasEditProject, ensureSourceResource, uploadResource} = canvasEdit
    const compatibleModels = canvasSelection.models
    const canvasModel =
        compatibleModels.find((item) => item.modelCode === canvasSelection.model?.modelCode) ?? compatibleModels[0]
    const canvasCapabilityModel = modelForCapability(canvasModel, capabilityCode)
    const canvasCapability = parseModelCapability(canvasCapabilityModel)
    const canvasQualityOptions = resolveModelSizeOptions(canvasCapabilityModel).length
        ? buildQualitySelectOptions(canvasCapability)
        : []
    const canvasCountOptions = buildCountSelectOptions(canvasCapability)
    const canvasQuality = pickMatchedOption(
        quality,
        canvasQualityOptions.map((item) => item.value),
        canvasCapability.defaultSize
    )
    const canvasCount = canvasCountOptions.some((item) => item.value === count)
        ? count
        : (canvasCountOptions.find((item) => item.value === canvasCapability.defaultOutputCount)?.value ??
          canvasCountOptions[0]?.value ??
          1)
    const canvasRequestSettings = buildCanvasImageEditOutputSettings({
        operation: isRepaint ? 'REDRAW' : 'ERASE',
        prompt,
        quality: canvasQuality,
        count: canvasCount,
        protectedCanvas: wholeImage && isRepaint ? false : true
    })
    const quoteMaskKey = `${node.id}:${session.mode}:${node.data.mediaUrl ?? ''}:${maskVersion}`
    useEffect(() => {
        if (!canvasEdit.active || !node.data.mediaUrl) return
        let active = true
        setSourceSize(null)
        void loadCanvasImage(node.data.mediaUrl)
            .then((image) => {
                if (active) setSourceSize({width: image.width, height: image.height})
                image.dispose()
            })
            .catch(() => {
                if (active) setSourceSize(null)
            })
        return () => {
            active = false
        }
    }, [canvasEdit.active, node.data.mediaUrl])
    const sourceResourceKey =
        canvasEditActive && canvasEditProject && node.data.mediaUrl
            ? `${canvasEditProject.workspace.workspaceId}:${node.id}:${node.data.mediaUrl}`
            : ''
    const sourceResourceId = sourceResource?.key === sourceResourceKey ? sourceResource.resourceId : ''

    useEffect(() => {
        if (!sourceResourceKey) return
        let active = true
        void ensureSourceResource()
            .then((resource) => {
                if (active) setSourceResource({key: sourceResourceKey, resourceId: String(resource.resourceId)})
            })
            .catch(() => {
                if (active) setSourceResource(null)
            })
        return () => {
            active = false
        }
    }, [ensureSourceResource, sourceResourceKey])

    useEffect(() => {
        if (
            !canvasEditActive ||
            !uploadResource ||
            wholeImage ||
            !mask?.hasPaint() ||
            quoteMaskResource?.key === quoteMaskKey
        )
            return
        const maskCanvas = mask.getMaskCanvas()
        if (!maskCanvas) return
        let active = true
        const timer = window.setTimeout(() => {
            void buildCanvasImageEditMaskFile(node.data.mediaUrl!, maskCanvas)
                .then((file) => uploadResource(file, 'IMAGE'))
                .then((resource) => {
                    if (active) setQuoteMaskResource({key: quoteMaskKey, resourceId: String(resource.resourceId)})
                })
                .catch(() => undefined)
        }, 360)
        return () => {
            active = false
            window.clearTimeout(timer)
        }
    }, [
        canvasEditActive,
        mask,
        maskVersion,
        node.data.mediaUrl,
        quoteMaskKey,
        quoteMaskResource?.key,
        uploadResource,
        wholeImage
    ])

    const quoteMaskResourceId =
        wholeImage && isRepaint ? '' : quoteMaskResource?.key === quoteMaskKey ? quoteMaskResource.resourceId : ''
    const quoteRequest =
        canvasEdit.active &&
        canvasEdit.project &&
        canvasModel &&
        sourceResourceId &&
        (!isRepaint || Boolean(prompt.trim())) &&
        ((wholeImage && isRepaint) || quoteMaskResourceId)
            ? {
                  modelName: canvasModel.modelCode,
                  funcCode,
                  capabilityCode,
                  projectId: String(canvasEdit.project.projectId),
                  workspaceId: String(canvasEdit.project.workspace.workspaceId),
                  clientRequestId: 'image-edit-quote',
                  ...canvasRequestSettings,
                  imageEdit: {
                      operation: isRepaint ? ('REDRAW' as const) : ('ERASE' as const),
                      sourceResourceId,
                      ...(quoteMaskResourceId
                          ? {maskResourceId: quoteMaskResourceId, maskEncoding: 'BLACK_WHITE' as const}
                          : {})
                  }
              }
            : null
    const canvasQuote = useCanvasImageQuote(quoteRequest)
    const quotedCredits = canvasQuoteCredits(canvasQuote.quote)
    const displayedCredits = quotedCredits ?? 0

    const patchOptions = useCallback((patch: Partial<ImageToolOptions>) => {
        setOptions((current) => ({...current, ...patch}))
    }, [])

    const modelItems = useMemo(
        () => [
            {key: 'PRO', label: 'PRO'},
            {key: 'Topazlabs', label: 'Topazlabs'}
        ],
        []
    )

    const ratioItems = useMemo(
        () =>
            CROP_ASPECT_RATIOS.filter((item) => item.value !== 'custom' && item.value !== 'original').map((item) => ({
                key: item.value,
                label: item.label
            })),
        []
    )

    const qualityItems = useMemo(
        () =>
            EXPAND_QUALITIES.map((item) => ({
                key: item.value,
                label: item.label
            })),
        []
    )

    const countItems = useMemo(
        () =>
            EXPAND_COUNTS.map((item) => ({
                key: String(item),
                label: translate('components.canvas.node.image.image.mask.chrome.b74d2b6a', {p0: item ?? ''})
            })),
        [translate]
    )

    const ratioLabel = CROP_ASPECT_RATIOS.find((item) => item.value === aspectRatio)?.label ?? aspectRatio

    const submit = async () => {
        if (busyRef.current) return
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.image.mask.chrome.9657b90a'))
            return
        }
        if (!(canvasEdit.active && wholeImage && isRepaint) && !mask?.hasPaint()) {
            message.warning(
                isRepaint
                    ? translate('components.canvas.node.image.image.mask.chrome.d3d418ef')
                    : translate('components.canvas.node.image.image.mask.chrome.5096c272')
            )
            return
        }
        if (isRepaint && !prompt.trim()) {
            message.warning(translate('components.canvas.node.image.image.mask.chrome.d01449bf'))
            return
        }
        const maskCanvas = mask?.getMaskCanvas()
        if (!(canvasEdit.active && wholeImage && isRepaint) && !maskCanvas) {
            message.warning(translate('components.canvas.node.image.image.mask.chrome.bf3cb500'))
            return
        }
        busyRef.current = true
        setBusy(true)
        let pendingNodeId = ''
        try {
            if (canvasEdit.active) {
                if (canvasEdit.disabledReason || !canvasModel || !canvasEdit.project || !canvasEdit.uploadResource)
                    throw new Error(
                        canvasEdit.disabledReason ||
                            canvasEdit.error ||
                            translate('components.canvas.node.image.image.mask.chrome.8d5995a4')
                    )
                pendingNodeId = canvasEdit.reserve({
                    modelCode: canvasModel.modelCode,
                    funcCode,
                    capabilityCode,
                    expectedImageCount: canvasRequestSettings.expectedImageCount,
                    label: isRepaint
                        ? translate('components.canvas.node.image.image.mask.chrome.e8580977')
                        : translate('components.canvas.node.image.image.mask.chrome.60688bfb'),
                    purpose: isRepaint ? 'repaint' : 'erase',
                    prompt: canvasRequestSettings.prompt
                })
                closeImageEditSession(session)
                const source = sourceResourceId || String((await canvasEdit.ensureSourceResource()).resourceId)
                const maskResource =
                    wholeImage && isRepaint
                        ? null
                        : await canvasEdit.uploadResource(
                              await buildCanvasImageEditMaskFile(node.data.mediaUrl, maskCanvas!),
                              'IMAGE'
                          )
                const request = {
                    modelName: canvasModel.modelCode,
                    funcCode,
                    capabilityCode,
                    projectId: String(canvasEdit.project.projectId),
                    workspaceId: String(canvasEdit.project.workspace.workspaceId),
                    clientRequestId: 'image-edit-quote',
                    ...canvasRequestSettings,
                    imageEdit: {
                        operation: isRepaint ? ('REDRAW' as const) : ('ERASE' as const),
                        sourceResourceId: source,
                        ...(maskResource
                            ? {
                                  maskResourceId: String(maskResource.resourceId),
                                  maskEncoding: 'BLACK_WHITE' as const
                              }
                            : {})
                    }
                }
                if (!canvasQuote.quote) await requestCanvasImageQuote(request)
                const ok = await canvasEdit.submit({
                    modelCode: canvasModel.modelCode,
                    funcCode,
                    capabilityCode,
                    imageEdit: {
                        operation: isRepaint ? 'REDRAW' : 'ERASE',
                        ...(maskResource
                            ? {
                                  maskResourceId: String(maskResource.resourceId),
                                  maskEncoding: 'BLACK_WHITE' as const
                              }
                            : {})
                    },
                    expectedImageCount: canvasRequestSettings.expectedImageCount,
                    ...(canvasRequestSettings.size ? {size: canvasRequestSettings.size} : {}),
                    label: isRepaint
                        ? translate('components.canvas.node.image.image.mask.chrome.e8580977')
                        : translate('components.canvas.node.image.image.mask.chrome.60688bfb'),
                    purpose: isRepaint ? 'repaint' : 'erase',
                    prompt: canvasRequestSettings.prompt,
                    targetId: pendingNodeId
                })
                if (!ok)
                    useUiStore.getState().updateNodeData(pendingNodeId, {
                        status: 'failed',
                        errorMessage: translate('components.canvas.node.image.image.mask.chrome.38c3a04c')
                    })
                return
            }
            const file = await buildMaskedEditReferenceFile(
                node.data.mediaUrl,
                maskCanvas!,
                `${node.data.title}-${session.mode}`
            )
            const markedUrl = await uploadImageToOssWithToast(file, () => undefined)
            if (!markedUrl) return

            updateNodeData(node.id, {
                generationOptions: {
                    ...(node.data.generationOptions ?? {}),
                    aspectRatio,
                    quality,
                    count
                },
                imageToolOptions: {...options, aspectRatio, quality, count, sourceNodeId: node.id}
            })

            const editPrompt = isRepaint
                ? translate('components.canvas.node.image.image.mask.chrome.20468be6', {
                      p0: prompt.trim() ?? '',
                      p1: quality ?? '',
                      p2: ratioLabel ?? ''
                  })
                : translate('components.canvas.node.image.image.mask.chrome.b32b269a', {
                      p0: quality ?? '',
                      p1: ratioLabel ?? ''
                  })
            const ok = await actions.edit(
                editPrompt,
                isRepaint
                    ? translate('components.canvas.node.image.image.mask.chrome.e8580977')
                    : translate('components.canvas.node.image.image.mask.chrome.60688bfb'),
                isRepaint ? 'repaint' : 'erase',
                {referenceImage: markedUrl}
            )
            if (ok) {
                if (isRepaint && layerSeparation) {
                    const latest = useUiStore.getState().nodes.find((item) => item.id === node.id)
                    const resultUrl = latest?.data.mediaUrl
                    if (latest?.data.layerSeparation && resultUrl) {
                        const nextSeparation = applyRepaintResultToLayerSeparation(
                            latest.data.layerSeparation,
                            resultUrl
                        )
                        if (nextSeparation) {
                            updateNodeData(node.id, {
                                mediaUrl: nextSeparation.backgroundUrl,
                                layerSeparation: nextSeparation
                            })
                        }
                    }
                }
                closeImageEditSession(session)
            }
        } catch (error: unknown) {
            if (pendingNodeId) {
                canvasEdit.release(pendingNodeId)
                useUiStore.getState().updateNodeData(pendingNodeId, {
                    status: 'failed',
                    errorMessage:
                        (error as Error)?.message ||
                        translate('components.canvas.node.image.image.mask.chrome.38c3a04c')
                })
            }
            message.error(
                (error as Error)?.message ||
                    (isRepaint
                        ? translate('components.canvas.node.image.image.mask.chrome.d39e9890')
                        : translate('components.canvas.node.image.image.mask.chrome.89aedce3'))
            )
        } finally {
            busyRef.current = false
            setBusy(false)
        }
    }

    const paramsRow = (
        <>
            {canvasEdit.active ? (
                <>
                    <CanvasDropdownPopover
                        open={modelOpen}
                        onOpenChange={setModelOpen}
                        placement="top"
                        ariaLabel={translate('components.canvas.node.image.image.mask.chrome.93e7ce2d')}
                        activeKey={canvasModel?.modelCode}
                        items={compatibleModels.map((item) => ({
                            key: item.modelCode,
                            label: `${item.modelName}${item.providerName ? ` · ${item.providerName}` : ''}`
                        }))}
                        onSelect={(key) => patchOptions({modelCode: key})}
                        trigger={
                            <StudioComposerChip
                                label={
                                    canvasModel?.modelName ??
                                    (canvasEdit.loading || !sourceSize
                                        ? translate('components.canvas.node.image.image.mask.chrome.f82d4cf8')
                                        : translate('components.canvas.node.image.image.mask.chrome.78d53c64'))
                                }
                                active={modelOpen}
                            />
                        }
                    />
                    {wholeImage && isRepaint && canvasQualityOptions.length ? (
                        <CanvasDropdownPopover
                            open={qualityOpen}
                            onOpenChange={setQualityOpen}
                            placement="top"
                            ariaLabel={translate('components.canvas.node.image.image.mask.chrome.fc11012b')}
                            activeKey={canvasQuality}
                            items={canvasQualityOptions.map((item) => ({key: item.value, label: item.label}))}
                            onSelect={(key) => patchOptions({quality: key})}
                            trigger={
                                <StudioComposerChip
                                    label={
                                        canvasQualityOptions.find((item) => item.value === canvasQuality)?.label ??
                                        canvasQuality
                                    }
                                    active={qualityOpen}
                                />
                            }
                        />
                    ) : null}
                    <CanvasDropdownPopover
                        open={countOpen}
                        onOpenChange={setCountOpen}
                        placement="top"
                        ariaLabel={translate('components.canvas.node.image.image.mask.chrome.41e9ed8a')}
                        activeKey={String(canvasCount)}
                        items={canvasCountOptions.map((item) => ({key: String(item.value), label: item.label}))}
                        onSelect={(key) => patchOptions({count: Number(key)})}
                        trigger={
                            <StudioComposerChip
                                label={translate('components.canvas.node.image.image.mask.chrome.b74d2b6a', {
                                    p0: canvasCount ?? ''
                                })}
                                active={countOpen}
                            />
                        }
                    />
                    <StudioCreditSendButton
                        credits={displayedCredits}
                        isFree={canvasQuote.quote?.isFree === true}
                        authoritative={quotedCredits != null}
                        pendingQuote={quotedCredits == null}
                        estimateLoading={canvasQuote.loading}
                        showCredits={Boolean(canvasModel)}
                        estimateError={
                            canvasQuote.error ||
                            (canvasQuote.quote?.matched === false
                                ? translate('components.canvas.node.image.image.mask.chrome.33e56812')
                                : '')
                        }
                        quoteStatus={canvasQuote.status}

                        hasContent={isRepaint ? Boolean(prompt.trim()) : true}
                        mode="agent"
                        loading={busy}
                        disabled={
                            Boolean(canvasEdit.disabledReason) ||
                            !canvasModel ||
                            canvasQuote.quote?.matched === false ||
                            (!(wholeImage && isRepaint) && !mask?.hasPaint())
                        }
                        disabledReason={
                            canvasEdit.disabledReason ||
                            (!canvasModel
                                ? canvasEdit.error ||
                                  (!sourceSize
                                      ? translate('components.canvas.node.image.image.mask.chrome.20f136e4')
                                      : translate('components.canvas.node.image.image.mask.chrome.78d53c64'))
                                : canvasQuote.quote?.matched === false
                                  ? translate('components.canvas.node.image.image.mask.chrome.33e56812')
                                  : !(wholeImage && isRepaint) && !mask?.hasPaint()
                                    ? translate('components.canvas.node.image.image.mask.chrome.22a57a0a')
                                    : undefined)
                        }
                        className="composer__send"
                        onSend={() => {
                            void submit()
                        }}
                    />
                </>
            ) : (
                <>
                    <CanvasDropdownPopover
                        open={modelOpen}
                        onOpenChange={setModelOpen}
                        placement="top"
                        ariaLabel={translate('components.canvas.node.image.image.mask.chrome.17775bee')}
                        activeKey={model}
                        items={modelItems}
                        onSelect={(key) => patchOptions({provider: key})}
                        trigger={<StudioComposerChip label={model} active={modelOpen} />}
                    />
                    <CanvasDropdownPopover
                        open={ratioOpen}
                        onOpenChange={setRatioOpen}
                        placement="top"
                        ariaLabel={translate('components.canvas.node.image.image.mask.chrome.1f5ddb3c')}
                        activeKey={aspectRatio}
                        items={ratioItems}
                        onSelect={(key) => {
                            patchOptions({aspectRatio: key})
                            patchImageEditSession({aspectRatio: key})
                        }}
                        trigger={
                            <StudioComposerChip icon={<ColumnWidthOutlined />} label={ratioLabel} active={ratioOpen} />
                        }
                    />
                    <CanvasDropdownPopover
                        open={qualityOpen}
                        onOpenChange={setQualityOpen}
                        placement="top"
                        ariaLabel={translate('components.canvas.node.image.image.mask.chrome.fc11012b')}
                        activeKey={quality}
                        items={qualityItems}
                        onSelect={(key) => patchOptions({quality: key})}
                        trigger={<StudioComposerChip label={quality} active={qualityOpen} />}
                    />
                    <CanvasDropdownPopover
                        open={countOpen}
                        onOpenChange={setCountOpen}
                        placement="top"
                        ariaLabel={translate('components.canvas.node.image.image.mask.chrome.41e9ed8a')}
                        activeKey={String(count)}
                        items={countItems}
                        onSelect={(key) => patchOptions({count: Number(key)})}
                        trigger={
                            <StudioComposerChip
                                label={translate('components.canvas.node.image.image.mask.chrome.b74d2b6a', {
                                    p0: count ?? ''
                                })}
                                active={countOpen}
                            />
                        }
                    />
                    <StudioCreditSendButton
                        credits={credits}
                        isFree={false}
                        showCredits
                        hasContent={isRepaint ? Boolean(prompt.trim()) : true}
                        mode="agent"
                        loading={busy}
                        className="composer__send"
                        onSend={() => {
                            void submit()
                        }}
                    />
                </>
            )}
        </>
    )

    if (!isRepaint) {
        return (
            <div className="image-tool-bar image-tool-bar--mask-bottom image-tool-bar--expand image-tool-bar--chrome">
                <div className="image-mask-bottom__params">{paramsRow}</div>
            </div>
        )
    }

    return (
        <div className="image-mask-bottom image-mask-bottom--repaint image-tool-bar--chrome nodrag nowheel">
            {canvasEdit.active ? (
                <button type="button" aria-pressed={wholeImage} onClick={() => setWholeImage((current) => !current)}>
                    {wholeImage
                        ? translate('components.canvas.node.image.image.mask.chrome.ca06efc0')
                        : translate('components.canvas.node.image.image.mask.chrome.17c76657')}
                </button>
            ) : null}
            <textarea
                className="image-mask-bottom__prompt"
                rows={2}
                maxLength={1200}
                placeholder={translate('components.canvas.node.image.image.mask.chrome.74b56694')}
                value={prompt}
                onChange={(event) => patchImageEditSession({repaintPrompt: event.target.value})}
            />
            <div className="image-mask-bottom__params">{paramsRow}</div>
        </div>
    )
}
