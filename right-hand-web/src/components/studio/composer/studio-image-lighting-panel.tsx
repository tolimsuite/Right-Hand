'use client'

import {type MessageParams, useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {message, Slider, Switch, Tooltip} from 'antd'
import {CloseOutlined, InfoCircleOutlined, RedoOutlined, SunOutlined} from '@ant-design/icons'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {useCanvasImageEdit} from '@/hooks/studio/use-canvas-image-edit'
import {useCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {BillingQuoteRequest} from '@/types/business-api'
import {billingQuoteCreditsForDisplay} from '@/utils/billing-quote-display'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {StudioCreditSendButton} from './studio-credit-send-button'
import {StudioModelPicker} from './studio-model-picker'
import {type LightingViewMode, StudioLightingR3FScene} from './lighting/studio-lighting-r3-f-scene'
import {
    DEFAULT_LIGHT_POSE,
    DEFAULT_RIM_LIGHT_POSE,
    LIGHT_DIRECTION_ANGLES,
    type StudioLightingDirection
} from './lighting/lighting-scene-math'
import './studio-image-ai-tools-styles'
import './studio-image-lighting-panel-styles'

export type {StudioLightingDirection}

export interface StudioLightingValues {
    brightness: number
    temperature: number
    direction: StudioLightingDirection
    azimuth: number
    elevation: number
    rimLight: boolean
    rimAzimuth: number
    rimElevation: number
}

export const DEFAULT_LIGHTING: StudioLightingValues = {
    brightness: 50,
    temperature: 5600,
    direction: DEFAULT_LIGHT_POSE.direction,
    azimuth: DEFAULT_LIGHT_POSE.azimuth,
    elevation: DEFAULT_LIGHT_POSE.elevation,
    rimLight: false,
    rimAzimuth: DEFAULT_RIM_LIGHT_POSE.azimuth,
    rimElevation: DEFAULT_RIM_LIGHT_POSE.elevation
}

const DIRECTION_PRESET_DEFINITIONS: Array<{value: StudioLightingDirection; labelKey: string}> = [
    {value: 'left', labelKey: 'components.studio.composer.studio.image.lighting.panel.4670f86c'},
    {value: 'top', labelKey: 'components.studio.composer.studio.image.lighting.panel.cca37317'},
    {value: 'right', labelKey: 'components.studio.composer.studio.image.lighting.panel.f452095f'},
    {value: 'front', labelKey: 'components.studio.composer.studio.image.lighting.panel.a46fbbde'},
    {value: 'bottom', labelKey: 'components.studio.composer.studio.image.lighting.panel.ab96cd45'},
    {value: 'back', labelKey: 'components.studio.composer.studio.image.lighting.panel.f026b5ab'}
]

export function StudioImageLightingPanel({
    node,
    submitDisabledReason,
    onClose,
    onSubmit,
    storyboardId,
    editModelCode,
    aspectRatio = '1:1',
    quality = '2K'
}: {
    node: StudioCanvasNode
    submitDisabledReason: string | null
    onClose: () => void
    onSubmit: (prompt: string) => Promise<unknown>
    storyboardId?: number | null
    editModelCode?: string | null
    aspectRatio?: string
    quality?: string
}) {
    const translate = useTranslation()
    const [values, setValues] = useState<StudioLightingValues>(DEFAULT_LIGHTING)
    const [viewMode, setViewMode] = useState<LightingViewMode>('perspective')
    const [submitting, setSubmitting] = useState(false)
    const submittingRef = useRef(false)
    const canvasEdit = useCanvasImageEdit(node)
    const ensureCanvasSourceResource = canvasEdit.ensureSourceResource
    const [canvasModelCode, setCanvasModelCode] = useState('')
    const [sourceResource, setSourceResource] = useState<{url: string; id: string} | null>(null)
    const sourceResourceId = sourceResource && sourceResource.url === node.data.mediaUrl ? sourceResource.id : null
    const canvasSelection = canvasEdit.select('canvas.image.relight', 'image_edit', canvasModelCode)
    const canvasModel = canvasSelection.model
    const prompt = useMemo(() => buildStudioLightingPrompt(values, translate), [values, translate])
    const lighting = useMemo(
        () => ({
            brightness: Math.round((values.brightness - 50) * 2),
            colorTemperature: Math.round(values.temperature),
            keyLightAzimuth: ((Math.round(values.azimuth) % 360) + 360) % 360,
            keyLightElevation: Math.round(values.elevation),
            rimLightEnabled: values.rimLight,
            rimLightAzimuth: ((Math.round(values.rimAzimuth) % 360) + 360) % 360,
            rimLightElevation: Math.round(values.rimElevation)
        }),
        [values]
    )

    useEffect(() => {
        if (!canvasEdit.active || !canvasEdit.project?.workspace.workspaceId) return
        let active = true
        void ensureCanvasSourceResource()
            .then((resource) => {
                if (active) setSourceResource({url: node.data.mediaUrl!, id: String(resource.resourceId)})
            })
            .catch((reason: unknown) => {
                if (active)
                    message.error(
                        reason instanceof Error
                            ? reason.message
                            : translate('components.studio.composer.studio.image.lighting.panel.883ea967')
                    )
            })
        return () => {
            active = false
        }
    }, [
        canvasEdit.active,
        canvasEdit.project?.workspace.workspaceId,
        ensureCanvasSourceResource,
        node.id,
        node.data.mediaUrl
    ])

    const quoteRequest = useMemo<BillingQuoteRequest | null>(() => {
        if (submitDisabledReason || !node.data.mediaUrl || !storyboardId || !editModelCode || !prompt) return null
        return {
            quoteType: 'STORYBOARD_EDIT_IMAGE',
            payload: {
                storyboardId,
                referenceImage: node.data.mediaUrl,
                prompt,
                modelCode: editModelCode,
                aspectRatio,
                size: quality,
                imageCount: 1
            }
        }
    }, [aspectRatio, editModelCode, node.data.mediaUrl, prompt, quality, storyboardId, submitDisabledReason])

    const quote = useBillingQuote(canvasEdit.active ? null : quoteRequest)
    const canvasQuote = useCanvasImageQuote(
        canvasEdit.active && canvasEdit.project && canvasModel && sourceResourceId
            ? {
                  modelName: canvasModel.modelCode,
                  funcCode: 'canvas.image.relight',
                  capabilityCode: 'image_edit',
                  projectId: String(canvasEdit.project.projectId),
                  workspaceId: String(canvasEdit.project.workspace.workspaceId),
                  clientRequestId: 'image-relight-quote',
                  prompt,
                  expectedImageCount: 1,
                  imageEdit: {operation: 'RELIGHT', sourceResourceId, lighting}
              }
            : null
    )
    const activeQuote = canvasEdit.active ? canvasQuote : quote
    const quotedCredits = canvasEdit.active
        ? studioCanvasQuoteCredits(activeQuote.quote)
        : billingQuoteCreditsForDisplay(activeQuote.quote)
    const quoteCredits = quotedCredits ?? 0
    const quoteIsFree = canvasEdit.active ? canvasQuote.quote?.isFree === true : quotedCredits === 0
    const activeDisabledReason = canvasEdit.active
        ? canvasEdit.disabledReason ||
          (!canvasModel
              ? canvasEdit.error || translate('components.studio.composer.studio.image.lighting.panel.ca9fe3fc')
              : !sourceResourceId
                ? translate('components.studio.composer.studio.image.lighting.panel.f42f2064')
                : canvasQuote.error ||
                  (canvasQuote.quote?.matched === false
                      ? translate('components.studio.composer.studio.image.lighting.panel.33e56812')
                      : !canvasQuote.quote
                        ? translate('components.studio.composer.studio.image.lighting.panel.2df3a1a3')
                        : ''))
        : submitDisabledReason

    const update = <K extends keyof StudioLightingValues>(key: K, value: StudioLightingValues[K]) => {
        setValues((current) => ({...current, [key]: value}))
    }

    const applyPreset = (direction: StudioLightingDirection) => {
        const angles = LIGHT_DIRECTION_ANGLES[direction]
        setValues((current) => ({
            ...current,
            direction,
            azimuth: angles.azimuth,
            elevation: angles.elevation
        }))
    }

    const handleLightMove = useCallback((azimuth: number, elevation: number, direction: StudioLightingDirection) => {
        setValues((current) => {
            if (current.azimuth === azimuth && current.elevation === elevation && current.direction === direction) {
                return current
            }
            return {...current, azimuth, elevation, direction}
        })
    }, [])

    const handleRimMove = useCallback((rimAzimuth: number, rimElevation: number) => {
        setValues((current) => {
            if (current.rimAzimuth === rimAzimuth && current.rimElevation === rimElevation) return current
            return {...current, rimAzimuth, rimElevation}
        })
    }, [])

    const resetValues = () => setValues(DEFAULT_LIGHTING)

    const handleSubmit = () => {
        if (submittingRef.current || activeDisabledReason) return
        submittingRef.current = true
        setSubmitting(true)
        void (
            canvasEdit.active && canvasModel
                ? canvasEdit.submit({
                      modelCode: canvasModel.modelCode,
                      funcCode: 'canvas.image.relight',
                      capabilityCode: 'image_edit',
                      imageEdit: {operation: 'RELIGHT', lighting},
                      expectedImageCount: 1,
                      label: translate('components.studio.composer.studio.image.lighting.panel.79337849'),
                      purpose: node.data.imagePurpose ?? 'generic',
                      prompt
                  })
                : onSubmit(prompt)
        )
            .then((ok) => {
                if (ok) onClose()
            })
            .catch((reason: unknown) =>
                message.error(
                    reason instanceof Error
                        ? reason.message
                        : translate('components.studio.composer.studio.image.lighting.panel.abedfb34')
                )
            )
            .finally(() => {
                submittingRef.current = false
                setSubmitting(false)
            })
    }

    return (
        <div className="studio-image-lighting-shell studio-image-lighting-shell--dock">
            <div className="studio-image-lighting-layout">
                <section className="studio-image-lighting-viewport">
                    <div
                        className="studio-image-lighting-viewport__tabs"
                        role="tablist"
                        aria-label={translate('components.studio.composer.studio.image.lighting.panel.dd86b04d')}
                    >
                        {(['perspective', 'front'] as const).map((mode) => (
                            <button
                                key={mode}
                                type="button"
                                role="tab"
                                aria-selected={viewMode === mode}
                                className={viewMode === mode ? 'is-active' : ''}
                                onClick={() => setViewMode(mode)}
                            >
                                {mode === 'perspective'
                                    ? translate('components.studio.composer.studio.image.lighting.panel.3ad9468d')
                                    : translate('components.studio.composer.studio.image.lighting.panel.c523f72d')}
                            </button>
                        ))}
                    </div>
                    <div className="studio-image-lighting-viewport__stage">
                        <div className="studio-image-lighting-viewport__canvas">
                            <StudioLightingR3FScene
                                imageUrl={node.data.mediaUrl || ''}
                                azimuth={values.azimuth}
                                elevation={values.elevation}
                                brightness={values.brightness}
                                temperature={values.temperature}
                                rimLight={values.rimLight}
                                rimAzimuth={values.rimAzimuth}
                                rimElevation={values.rimElevation}
                                viewMode={viewMode}
                                onLightMove={handleLightMove}
                                onRimMove={handleRimMove}
                            />
                        </div>
                    </div>
                    <div className="studio-image-lighting-viewport__footer">
                        <span className="studio-image-lighting-viewport__badge">
                            {translate('components.studio.composer.studio.image.lighting.panel.f39919e4')}
                        </span>
                        <button type="button" className="studio-image-lighting-viewport__reset" onClick={resetValues}>
                            <RedoOutlined aria-hidden />
                            {translate('components.studio.composer.studio.image.lighting.panel.206c6a7d')}
                        </button>
                    </div>
                </section>

                <aside className="studio-image-lighting-global">
                    <header className="studio-image-lighting-global__header">
                        <strong>{translate('components.studio.composer.studio.image.lighting.panel.5dd9c89a')}</strong>
                        <button
                            type="button"
                            aria-label={translate('components.studio.composer.studio.image.lighting.panel.5d549bfd')}
                            onClick={onClose}
                        >
                            <CloseOutlined />
                        </button>
                    </header>

                    <div className="studio-image-lighting-global__body">
                        {canvasEdit.active ? (
                            <div className="studio-image-lighting-model">
                                <span className="studio-image-lighting-slider__label">
                                    {translate('components.studio.composer.studio.image.lighting.panel.f3b9d285')}
                                </span>
                                <StudioModelPicker
                                    value={canvasModelCode || canvasModel?.modelCode}
                                    options={canvasSelection.models}
                                    variant="panel"
                                    size="compact"
                                    ariaLabel={translate(
                                        'components.studio.composer.studio.image.lighting.panel.f3b9d285'
                                    )}
                                    onChange={(modelCode) => setCanvasModelCode(modelCode)}
                                />
                            </div>
                        ) : null}
                        <LightingSliderRow
                            label={translate('components.studio.composer.studio.image.lighting.panel.12eca47b')}
                            value={values.brightness}
                            min={0}
                            max={100}
                            suffix="%"
                            icon={<SunOutlined aria-hidden />}
                            onChange={(value) => update('brightness', value)}
                        />
                        <LightingSliderRow
                            label={translate('components.studio.composer.studio.image.lighting.panel.6d8c8a5f')}
                            value={values.temperature}
                            min={2000}
                            max={10000}
                            step={100}
                            suffix="K"
                            tone
                            onChange={(value) => update('temperature', value)}
                        />

                        <div className="studio-image-lighting-presets">
                            <span className="studio-image-lighting-presets__label">
                                {translate('components.studio.composer.studio.image.lighting.panel.f39919e4')}
                            </span>
                            <div className="studio-image-lighting-presets__grid">
                                {DIRECTION_PRESET_DEFINITIONS.map((item) => (
                                    <button
                                        key={item.value}
                                        type="button"
                                        className={values.direction === item.value ? 'is-active' : ''}
                                        onClick={() => applyPreset(item.value)}
                                    >
                                        {translate(item.labelKey)}
                                    </button>
                                ))}
                            </div>
                        </div>

                        <div className="studio-image-lighting-rim">
                            <span className="studio-image-lighting-rim__label">
                                {translate('components.studio.composer.studio.image.lighting.panel.4b7005c0')}
                                <Tooltip
                                    title={translate('components.studio.composer.studio.image.lighting.panel.f92e3379')}
                                >
                                    <InfoCircleOutlined aria-hidden />
                                </Tooltip>
                            </span>
                            <Switch
                                size="small"
                                checked={values.rimLight}
                                onChange={(checked) => update('rimLight', checked)}
                            />
                        </div>
                    </div>
                </aside>
            </div>

            <footer className="studio-image-lighting-footer">
                <Tooltip title={activeDisabledReason || ''}>
                    <span>
                        <StudioCreditSendButton
                            credits={quoteCredits}
                            isFree={quoteIsFree}
                            hasContent={Boolean(prompt.trim())}
                            mode="agent"
                            loading={submitting}
                            className="studio-image-lighting-footer__send"
                            authoritative={quotedCredits != null}
                            pendingQuote={Boolean(canvasEdit.active && quotedCredits == null)}
                            estimateLoading={activeQuote.loading}
                            estimateError={activeQuote.error}
                            quoteStatus={canvasEdit.active ? canvasQuote.status : undefined}

                            disabled={Boolean(activeDisabledReason)}
                            disabledReason={activeDisabledReason || ''}
                            onSend={handleSubmit}
                        />
                    </span>
                </Tooltip>
            </footer>
        </div>
    )
}

function LightingSliderRow({
    label,
    value,
    min,
    max,
    step = 1,
    suffix,
    icon,
    tone = false,
    onChange
}: {
    label: string
    value: number
    min: number
    max: number
    step?: number
    suffix: string
    icon?: React.ReactNode
    tone?: boolean
    onChange: (value: number) => void
}) {
    useTranslation()
    return (
        <label className={`image-lighting-slider${tone ? ' studio-image-lighting-slider--tone' : ''}`}>
            <span className="studio-image-lighting-slider__label">{label}</span>
            <div className="image-lighting-slider__row">
                <Slider value={value} min={min} max={max} step={step} onChange={onChange} />
                <span className="studio-image-lighting-slider__value">
                    {icon}
                    <b>{value}</b>
                    <em>{suffix}</em>
                </span>
            </div>
        </label>
    )
}

export function buildStudioLightingPrompt(
    values: StudioLightingValues,
    translate: (key: string, params?: MessageParams) => string
): string {
    const direction = {
        front: translate('components.studio.composer.studio.image.lighting.panel.0623bc0c'),
        left: translate('components.studio.composer.studio.image.lighting.panel.f9f6c251'),
        right: translate('components.studio.composer.studio.image.lighting.panel.17ede7ee'),
        top: translate('components.studio.composer.studio.image.lighting.panel.3698f703'),
        bottom: translate('components.studio.composer.studio.image.lighting.panel.436e613c'),
        back: translate('components.studio.composer.studio.image.lighting.panel.a14e1718')
    }[values.direction]
    const temperature =
        values.temperature > 6000
            ? translate('components.studio.composer.studio.image.lighting.panel.998977c9')
            : values.temperature < 4500
              ? translate('components.studio.composer.studio.image.lighting.panel.99432e3d')
              : translate('components.studio.composer.studio.image.lighting.panel.2274151a')
    const brightnessDelta = values.brightness - 50
    const rim = values.rimLight
        ? translate('components.studio.composer.studio.image.lighting.panel.0379ba0c', {
              p0: Math.round(values.rimAzimuth) ?? '',
              p1: Math.round(values.rimElevation) ?? ''
          })
        : translate('components.studio.composer.studio.image.lighting.panel.5c8edc75')
    const angleHint = translate('components.studio.composer.studio.image.lighting.panel.ef08d77d', {
        p0: Math.round(values.azimuth) ?? '',
        p1: Math.round(values.elevation) ?? ''
    })
    return translate('components.studio.composer.studio.image.lighting.panel.7b3a3a34', {
        p0: direction,
        p1: angleHint,
        p2: brightnessDelta >= 0 ? '+' : '',
        p3: brightnessDelta,
        p4: values.temperature,
        p5: temperature,
        p6: rim
    })
}
