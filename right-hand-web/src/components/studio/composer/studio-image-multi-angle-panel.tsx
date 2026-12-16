'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useState} from 'react'
import {message, Slider, Switch} from 'antd'
import {CloseOutlined, RedoOutlined} from '@ant-design/icons'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {useCanvasImageEdit} from '@/hooks/studio/use-canvas-image-edit'
import {useCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {BillingQuoteRequest} from '@/types/business-api'
import {billingQuoteCreditsForDisplay} from '@/utils/billing-quote-display'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {estimateCredits as estimateStudioCredits} from '@/utils/studio/credit-estimate'
import {fetchMediaBlob} from '@/utils/media-fetch'
import {StudioCreditSendButton} from './studio-credit-send-button'
import {StudioComposerChip} from './studio-composer-chip'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {StudioMultiAngleCubeScene} from './multi-angle/studio-multi-angle-cube-scene'
import {
    applyMultiAnglePreset,
    buildStudioMultiAnglePrompt,
    DEFAULT_MULTI_ANGLE,
    focalToLabel,
    MULTI_ANGLE_PRESET_TABS,
    type MultiAnglePresetId,
    presetPromptHint,
    type StudioMultiAngleValues
} from './multi-angle/multi-angle-scene-math'
import './studio-image-multi-angle-panel-styles'
import './studio-image-lighting-panel-styles'

export type {MultiAnglePresetId, StudioMultiAngleValues}

export function StudioImageMultiAnglePanel({
    node,
    submitDisabledReason,
    onClose,
    onSubmit,
    storyboardId,
    multiViewModelCode,
    aspectRatio = '1:1'
}: {
    node: StudioCanvasNode
    submitDisabledReason: string | null
    onClose: () => void
    onSubmit: (prompt: string) => Promise<unknown>
    storyboardId?: number | null
    multiViewModelCode?: string | null
    aspectRatio?: string
}) {
    const translate = useTranslation()
    const [values, setValues] = useState<StudioMultiAngleValues>(DEFAULT_MULTI_ANGLE)
    const [submitting, setSubmitting] = useState(false)
    const [sceneReady, setSceneReady] = useState(false)
    const [resolvedImageUrl, setResolvedImageUrl] = useState<string | null>(node.data.mediaUrl ? null : '')
    const canvasEdit = useCanvasImageEdit(node)
    const ensureSourceResource = canvasEdit.ensureSourceResource
    const runtime = useCanvasProjectRuntime()
    const [canvasModelCode, setCanvasModelCode] = useState('')
    const [canvasModelOpen, setCanvasModelOpen] = useState(false)
    const [sourceResource, setSourceResource] = useState<{url: string; id: string; version: number} | null>(null)
    const sourceResourceId = sourceResource && sourceResource.url === node.data.mediaUrl ? sourceResource.id : ''
    const sourceVersion =
        sourceResource && sourceResource.url === node.data.mediaUrl ? sourceResource.version : undefined
    const canvasSelection = canvasEdit.select('canvas.image.multi_view', 'image_edit', canvasModelCode)
    const canvasModel = canvasSelection.model
    const camera = useMemo(
        () => ({
            yaw: ((Math.round(values.horizontal) % 360) + 360) % 360,
            pitch: Math.max(-90, Math.min(90, Math.round(values.vertical))),
            framing: (values.focal <= 3 ? 'WIDE' : values.focal >= 7 ? 'CLOSE' : 'MEDIUM') as
                'WIDE' | 'MEDIUM' | 'CLOSE'
        }),
        [values.horizontal, values.vertical, values.focal]
    )
    useEffect(() => {
        if (!canvasEdit.active || !node.data.mediaUrl) return
        let active = true
        void ensureSourceResource()
            .then((resource) => {
                const version = runtime?.getNodeVersion(node.id)
                if (active && version)
                    setSourceResource({
                        url: node.data.mediaUrl!,
                        id: String(resource.resourceId),
                        version
                    })
            })
            .catch(() => {
                if (active) setSourceResource(null)
            })
        return () => {
            active = false
        }
    }, [canvasEdit.active, ensureSourceResource, node.data.mediaUrl, node.id, runtime])

    const prompt = useMemo(() => buildStudioMultiAnglePrompt(values, translate), [translate, values])
    const hintText = useMemo(() => presetPromptHint(values.preset, translate), [translate, values.preset])

    const quoteRequest = useMemo<BillingQuoteRequest | null>(() => {
        if (submitDisabledReason || !node.data.mediaUrl || !storyboardId || !multiViewModelCode || !prompt) return null
        return {
            quoteType: 'STORYBOARD_MULTI_VIEW_IMAGE',
            payload: {
                storyboardId,
                imageUrl: node.data.mediaUrl,
                angles: [prompt],
                modelCode: multiViewModelCode,
                aspectRatio
            }
        }
    }, [aspectRatio, multiViewModelCode, node.data.mediaUrl, prompt, storyboardId, submitDisabledReason])

    const quote = useBillingQuote(canvasEdit.active ? null : quoteRequest)
    const canvasQuoteRequest =
        canvasEdit.active && canvasEdit.project && canvasModel && sourceResourceId && sourceVersion
            ? {
                  modelName: canvasModel.modelCode,
                  funcCode: 'canvas.image.multi_view',
                  capabilityCode: 'image_edit',
                  projectId: String(canvasEdit.project.projectId),
                  workspaceId: String(canvasEdit.project.workspace.workspaceId),
                  clientRequestId: 'multi-view-quote',
                  prompt,
                  expectedImageCount: 1,
                  imageEdit: {
                      operation: 'MULTI_VIEW' as const,
                      sourceResourceId,
                      sourceObjectId: node.id,
                      sourceExpectedVersion: sourceVersion,
                      camera
                  }
              }
            : null
    const canvasQuote = useCanvasImageQuote(canvasQuoteRequest)
    const activeQuote = canvasEdit.active ? canvasQuote : quote
    const quotedCredits = canvasEdit.active
        ? studioCanvasQuoteCredits(activeQuote.quote)
        : billingQuoteCreditsForDisplay(activeQuote.quote)
    const quoteCredits = canvasEdit.active
        ? (quotedCredits ?? 0)
        : (quotedCredits ?? estimateStudioCredits({mediaKind: 'image'}))
    const quoteIsFree = canvasEdit.active ? canvasQuote.quote?.isFree === true : quotedCredits === 0
    const activeReason = canvasEdit.active
        ? canvasEdit.disabledReason ||
          (!canvasModel
              ? canvasEdit.error || translate('components.studio.composer.studio.image.multi.angle.panel.76ab4724')
              : !sourceResourceId || !sourceVersion
                ? translate('components.studio.composer.studio.image.multi.angle.panel.cb6fe575')
                : canvasQuote.error ||
                  (canvasQuote.quote?.matched === false
                      ? translate('components.studio.composer.studio.image.multi.angle.panel.33e56812')
                      : !canvasQuote.quote
                        ? translate('components.studio.composer.studio.image.multi.angle.panel.2df3a1a3')
                        : ''))
        : submitDisabledReason

    useEffect(() => {
        setSceneReady(false)
        const source = node.data.mediaUrl
        if (!source) {
            setResolvedImageUrl('')
            return
        }
        let objectUrl: string | null = null
        let cancelled = false
        setResolvedImageUrl(null)
        void (async () => {
            try {
                const blob = await fetchMediaBlob(source)
                if (cancelled) return
                if (blob) {
                    objectUrl = URL.createObjectURL(blob)
                    setResolvedImageUrl(objectUrl)
                    return
                }
            } catch {}
            if (!cancelled) setResolvedImageUrl(source)
        })()
        return () => {
            cancelled = true
            if (objectUrl) URL.revokeObjectURL(objectUrl)
        }
    }, [node.data.mediaUrl])

    const applyPreset = (preset: MultiAnglePresetId) => {
        setValues(applyMultiAnglePreset(preset))
    }

    const patchAngles = useCallback(
        (patch: Partial<Pick<StudioMultiAngleValues, 'horizontal' | 'vertical' | 'focal'>>) => {
            setValues((current) => ({
                ...current,
                preset: 'custom',
                ...patch
            }))
        },
        []
    )

    const handleCameraMove = useCallback(
        (horizontal: number, vertical: number) => {
            patchAngles({horizontal, vertical})
        },
        [patchAngles]
    )

    const handleSceneReady = useCallback(() => setSceneReady(true), [])
    const resetValues = () => setValues(DEFAULT_MULTI_ANGLE)
    const sceneUrlReady = resolvedImageUrl !== null

    const handleSubmit = () => {
        if (activeReason || submitting) return
        if (canvasEdit.active && runtime?.getNodeVersion(node.id) !== sourceVersion) {
            message.warning(translate('components.studio.composer.studio.image.multi.angle.panel.62918f03'))
            setSourceResource(null)
            void ensureSourceResource()
                .then((resource) => {
                    const version = runtime?.getNodeVersion(node.id)
                    if (version) setSourceResource({url: node.data.mediaUrl!, id: String(resource.resourceId), version})
                })
                .catch(() => undefined)
            return
        }
        setSubmitting(true)
        void (
            canvasEdit.active && canvasModel
                ? canvasEdit.submit({
                      modelCode: canvasModel.modelCode,
                      funcCode: 'canvas.image.multi_view',
                      capabilityCode: 'image_edit',
                      imageEdit: {
                          operation: 'MULTI_VIEW',
                          sourceObjectId: node.id,
                          sourceExpectedVersion: sourceVersion,
                          camera
                      },
                      expectedImageCount: 1,
                      label: translate('components.studio.composer.studio.image.multi.angle.panel.bbca33fa'),
                      purpose: node.data.imagePurpose ?? 'generic',
                      prompt
                  })
                : onSubmit(prompt)
        )
            .then((ok) => {
                if (ok) onClose()
            })
            .catch((error: unknown) =>
                message.error(
                    error instanceof Error
                        ? error.message
                        : translate('components.studio.composer.studio.image.multi.angle.panel.58c8a4ef')
                )
            )
            .finally(() => setSubmitting(false))
    }

    return (
        <div className="studio-image-multi-angle-shell studio-image-multi-angle-shell--dock">
            <header className="studio-image-multi-angle-header">
                <strong>{translate('components.studio.composer.studio.image.multi.angle.panel.c97911ea')}</strong>
                <button
                    type="button"
                    aria-label={translate('components.studio.composer.studio.image.multi.angle.panel.5d549bfd')}
                    onClick={onClose}
                >
                    <CloseOutlined />
                </button>
            </header>

            <div
                className="studio-image-multi-angle-tabs"
                role="tablist"
                aria-label={translate('components.studio.composer.studio.image.multi.angle.panel.271a15f2')}
            >
                {MULTI_ANGLE_PRESET_TABS.map((tab) => (
                    <button
                        key={tab.id}
                        type="button"
                        role="tab"
                        aria-selected={values.preset === tab.id}
                        className={values.preset === tab.id ? 'is-active' : ''}
                        onClick={() => applyPreset(tab.id)}
                    >
                        {translate(tab.labelKey)}
                    </button>
                ))}
            </div>

            <div className="studio-image-multi-angle-layout">
                <section className="studio-image-multi-angle-viewport">
                    <div className={`studio-image-multi-angle-viewport__stage${sceneReady ? ' is-ready' : ''}`}>
                        <div className="studio-image-multi-angle-viewport__canvas">
                            {sceneUrlReady ? (
                                <StudioMultiAngleCubeScene
                                    imageUrl={resolvedImageUrl ?? ''}
                                    horizontal={values.horizontal}
                                    vertical={values.vertical}
                                    focal={values.focal}
                                    onCameraMove={handleCameraMove}
                                    onReady={handleSceneReady}
                                />
                            ) : null}
                        </div>
                        {!sceneUrlReady || !sceneReady ? (
                            <div className="studio-image-multi-angle-viewport__loading" aria-hidden />
                        ) : null}
                    </div>
                    <div className="studio-image-multi-angle-viewport__footer">
                        <button
                            type="button"
                            className="studio-image-multi-angle-viewport__reset"
                            onClick={resetValues}
                        >
                            <RedoOutlined aria-hidden />
                            {translate('components.studio.composer.studio.image.multi.angle.panel.edd0adc4')}
                        </button>
                    </div>
                </section>

                <aside className="studio-image-multi-angle-controls">
                    <MultiAngleSliderRow
                        label={translate('components.studio.composer.studio.image.multi.angle.panel.7bea671b')}
                        value={values.horizontal}
                        min={0}
                        max={360}
                        displayValue={Math.round(values.horizontal)}
                        unit="°"
                        onChange={(v) => patchAngles({horizontal: v})}
                    />
                    <MultiAngleSliderRow
                        label={translate('components.studio.composer.studio.image.multi.angle.panel.ccbac44e')}
                        value={values.vertical}
                        min={-75}
                        max={75}
                        displayValue={Math.round(values.vertical)}
                        unit="°"
                        onChange={(v) => patchAngles({vertical: v})}
                    />
                    <MultiAngleSliderRow
                        label={translate('components.studio.composer.studio.image.multi.angle.panel.77de5cfe')}
                        value={values.focal}
                        min={0}
                        max={10}
                        step={1}
                        displayValue={focalToLabel(values.focal, translate)}
                        unit=""
                        onChange={(v) => patchAngles({focal: v})}
                    />

                    <div className="studio-image-multi-angle-hint-row">
                        <span>{translate('components.studio.composer.studio.image.multi.angle.panel.cf98209c')}</span>
                        <Switch
                            size="small"
                            checked={values.promptHint}
                            onChange={(checked) => setValues((c) => ({...c, promptHint: checked}))}
                        />
                    </div>

                    {values.promptHint && hintText ? (
                        <p className="studio-image-multi-angle-hint-text">{hintText}</p>
                    ) : null}
                </aside>
            </div>

            <footer className="studio-image-multi-angle-footer">
                {canvasEdit.active && (
                    <StudioCanvasDropdownPopover
                        open={canvasModelOpen}
                        onOpenChange={setCanvasModelOpen}
                        placement="top"
                        ariaLabel={translate('components.studio.composer.studio.image.multi.angle.panel.5c1100c4')}
                        activeKey={canvasModel?.modelCode || ''}
                        items={canvasSelection.models.map((item) => ({key: item.modelCode, label: item.modelName}))}
                        onSelect={setCanvasModelCode}
                        trigger={
                            <StudioComposerChip
                                label={
                                    canvasModel?.modelName ||
                                    translate('components.studio.composer.studio.image.multi.angle.panel.47eb1006')
                                }
                                active={canvasModelOpen}
                            />
                        }
                    />
                )}
                <StudioCreditSendButton
                    credits={quoteCredits}
                    isFree={quoteIsFree}
                    hasContent={Boolean(prompt.trim())}
                    mode="agent"
                    loading={submitting}
                    className="studio-image-multi-angle-footer__send"
                    authoritative={quotedCredits != null}
                    pendingQuote={Boolean(canvasEdit.active && quotedCredits == null)}
                    estimateLoading={Boolean(activeQuote.loading)}
                    estimateError={activeQuote.error}
                    quoteStatus={canvasEdit.active ? canvasQuote.status : undefined}

                    disabled={Boolean(activeReason)}
                    disabledReason={activeReason || ''}
                    onSend={handleSubmit}
                />
            </footer>
        </div>
    )
}

function MultiAngleSliderRow({
    label,
    value,
    min,
    max,
    step = 1,
    displayValue,
    unit,
    onChange
}: {
    label: string
    value: number
    min: number
    max: number
    step?: number
    displayValue: string | number
    unit: string
    onChange: (value: number) => void
}) {
    useTranslation()
    return (
        <label className="image-lighting-slider">
            <span className="studio-image-lighting-slider__label">{label}</span>
            <div className="image-lighting-slider__row">
                <Slider min={min} max={max} step={step} value={value} onChange={onChange} tooltip={{open: false}} />
                <span className="studio-image-lighting-slider__value">
                    <b>{displayValue}</b>
                    {unit ? <em>{unit}</em> : null}
                </span>
            </div>
        </label>
    )
}
