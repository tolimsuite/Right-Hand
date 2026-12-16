'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {useEffect, useMemo, useRef, useState} from 'react'
import {Slider} from 'antd'
import {ControlOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {AspectRatioShape} from '@/components/share/picker/aspect-ratio-picker-popover'
import {useModels as useStudioModels} from '@/hooks/studio/use-catalog'
import {useStudioPreferredModelCode} from '@/hooks/studio/use-preferred-model-code'
import type {UserModelListItem} from '@/types/business-api'
import type {MediaKind as StudioMediaKind, NodeData as StudioNodeData} from '@/types'
import {
    buildAudioSelectOptions,
    coerceGenerationSettings,
    coerceVideoGenerationSettings,
    resolveCapabilityRecord,
    resolveFixedImageSizeSelection
} from '@/utils/model-capability'
import {resolveComposerModelFromNode as resolveStudioComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {resolveParamsPanelOptions as resolveStudioParamsPanelOptions} from '@/utils/studio/generation-options'
import {imageOutputOptions as studioImageOutputOptions} from '@/utils/studio/canvas-generation-parameters'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {readRecommendedDurationSeconds, resolveVideoDurationOption} from '@/utils/resolve-video-duration-option'
import {StudioComposerChip} from './studio-composer-chip'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

type GenerationOptions = NonNullable<StudioNodeData['generationOptions']>

export function StudioParamsPopover({
    mode,
    value,
    onChange,
    modelCode,
    modelOptions,
    sceneCode,
    mediaKind,
    recommendedDurationSeconds,
    singleResultVideo = false,
    allowAutomaticDuration = false,
    syncDefaults = true,
    audioControls = false
}: {
    mode: 'image' | 'video'
    value: GenerationOptions
    onChange: (next: GenerationOptions) => void
    modelCode?: string
    modelOptions?: UserModelListItem[]
    sceneCode?: string
    mediaKind?: StudioMediaKind
    recommendedDurationSeconds?: number | null
    singleResultVideo?: boolean
    allowAutomaticDuration?: boolean
    syncDefaults?: boolean
    audioControls?: boolean
}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const resolvedMediaKind = mediaKind ?? mode
    const catalog = useStudioModels(resolvedMediaKind, {enabled: modelOptions == null})
    const options = modelOptions ?? catalog.data
    const preferredModelCode = useStudioPreferredModelCode(sceneCode)
    const model = useMemo(
        () =>
            (!syncDefaults
                ? options.find((item) => item.modelCode === modelCode)
                : resolveStudioComposerModelFromNode(options, {data: {model: modelCode}}, [preferredModelCode])) ??
            null,
        [modelCode, options, preferredModelCode, syncDefaults]
    )

    const panel = useMemo(() => {
        const resolved = resolveStudioParamsPanelOptions(mode, model, allowAutomaticDuration)
        const supportsSizePreset = model?.supportsSizePreset ?? resolveCapabilityRecord(model).supportsSizePreset
        if (mode !== 'image' || supportsSizePreset !== false) return resolved
        return {
            ...resolved,
            snapshot: {...resolved.snapshot, sizeOptions: [], defaultSize: ''},
            qualityOptions: []
        }
    }, [allowAutomaticDuration, mode, model])
    const {
        snapshot,
        ratioOptions: panelRatios,
        qualityOptions: panelQualities,
        countOptions,
        durationOptions: durationSelectOptions,
        supportsDuration
    } = panel
    const imageSize = mode === 'image' ? resolveFixedImageSizeSelection(snapshot, value) : undefined
    const ratioOptions = imageSize?.ratioOptions ?? panelRatios
    const qualityOptions = imageSize?.qualityOptions ?? panelQualities
    const activeRatio = imageSize?.aspectRatio ?? value.aspectRatio
    const activeQuality = imageSize?.quality ?? value.quality
    const imageControls = mode === 'image' ? studioImageOutputOptions(model) : []
    const imageOptions = value.imageParameters ?? {}
    const setImageOption = (name: string, option: string | boolean) => {
        const next = {...imageOptions, [name]: option}
        if (name === 'background' && option === 'transparent') next.output_format = 'png'
        onChange({...value, imageParameters: next})
    }

    const durationValues = [
        ...new Set(durationSelectOptions.map((item) => Number(item.value)).filter((n) => Number.isFinite(n) && n > 0))
    ].sort((left, right) => left - right)
    const supportsAutomaticDuration = durationSelectOptions.some((item) => item.value === '-1')
    const audioOptions =
        mode === 'video' && audioControls ? buildAudioSelectOptions(snapshot.supportsAudio, snapshot.audioOptions) : []
    const normalizedRecommendedDuration = readRecommendedDurationSeconds({recommendedDurationSeconds})
    const resolvedRecommendedDuration =
        normalizedRecommendedDuration == null
            ? null
            : resolveVideoDurationOption({
                  recommendedDurationSeconds: normalizedRecommendedDuration,
                  durationOptions: snapshot.durationOptions,
                  defaultDurationSeconds: snapshot.defaultDurationSeconds
              })

    const configuredDuration = value.duration ?? resolvedRecommendedDuration ?? snapshot.defaultDurationSeconds
    const manualDuration = durationValues.includes(configuredDuration)
        ? configuredDuration
        : durationValues.includes(snapshot.defaultDurationSeconds)
          ? snapshot.defaultDurationSeconds
          : durationValues[0]

    const onChangeRef = useRef(onChange)
    const valueRef = useRef(value)

    useEffect(() => {
        onChangeRef.current = onChange
        valueRef.current = value
    }, [onChange, value])

    useEffect(() => {
        if (!syncDefaults || !model) return
        const current = valueRef.current
        if (mode === 'video') {
            const desiredDuration = resolvedRecommendedDuration ?? current.duration ?? snapshot.defaultDurationSeconds
            const coerced = coerceVideoGenerationSettings(
                {
                    aspectRatio: current.aspectRatio ?? '',
                    count: singleResultVideo ? 1 : (current.count ?? 1),
                    quality: current.quality ?? '',
                    duration: String(desiredDuration),
                    audio: 'silent'
                },
                snapshot
            )
            const nextDuration = Number(coerced.duration)
            const next: GenerationOptions = {
                ...current,
                aspectRatio: coerced.aspectRatio,
                count: singleResultVideo ? 1 : coerced.count,
                quality: coerced.quality,
                ...(Number.isFinite(nextDuration) &&
                (nextDuration > 0 || (nextDuration === -1 && supportsAutomaticDuration))
                    ? {duration: nextDuration}
                    : {})
            }
            if (
                next.aspectRatio !== current.aspectRatio ||
                next.count !== current.count ||
                next.quality !== current.quality ||
                next.duration !== current.duration
            ) {
                onChangeRef.current(next)
            }
            return
        }

        const coerced = coerceGenerationSettings(
            {
                aspectRatio: current.aspectRatio ?? '',
                count: current.count ?? 1,
                quality: current.quality ?? ''
            },
            snapshot
        )
        if (
            coerced.aspectRatio !== current.aspectRatio ||
            coerced.count !== current.count ||
            (qualityOptions.length ? coerced.quality : '') !== current.quality
        ) {
            onChangeRef.current({
                ...current,
                aspectRatio: coerced.aspectRatio,
                count: coerced.count,
                quality: qualityOptions.length ? coerced.quality : ''
            })
        }
    }, [
        mode,
        model,
        qualityOptions.length,
        resolvedRecommendedDuration,
        singleResultVideo,
        snapshot,
        supportsAutomaticDuration,
        syncDefaults
    ])

    const activeQualityLabel =
        qualityOptions.find((item) => item.value === activeQuality)?.label ?? activeQuality ?? snapshot.defaultSize
    const showCount = countOptions.length > 0 && !(mode === 'video' && singleResultVideo)
    const chipLabel = [
        ratioOptions.find((item) => item.value === activeRatio)?.label ??
            (ratioOptions.length ? (activeRatio ?? snapshot.defaultAspectRatio) : ''),
        activeQualityLabel,
        mode === 'video' && supportsDuration
            ? (value.duration ?? resolvedRecommendedDuration ?? snapshot.defaultDurationSeconds) === -1
                ? translate('components.studio.composer.studio.params.popover.7fe8d9c7')
                : `${value.duration ?? resolvedRecommendedDuration ?? snapshot.defaultDurationSeconds}s`
            : '',
        showCount
            ? translate(
                  mode === 'video'
                      ? 'components.studio.composer.studio.params.popover.b1667548'
                      : 'components.studio.composer.studio.params.popover.3cfb276c',
                  {p0: value.count ?? 1}
              )
            : '',
        audioOptions.length
            ? value.audioEnabled
                ? translate('components.studio.composer.studio.params.popover.181d8e2f')
                : translate('components.studio.composer.studio.params.popover.990a8c11')
            : ''
    ]
        .filter(Boolean)
        .join(translate('components.shared.bac0ba03'))

    return (
        <StudioCanvasPopover
            open={open}
            onOpenChange={setOpen}
            trigger="click"
            nodePlacement
            arrow={false}
            getPopupContainer={getStudioComposerPopupContainer}
            classNames={{root: 'studio-composer-popover studio-composer-popover--canvas'}}
            content={
                <div
                    className="studio-params-panel studio-params-panel--generation"
                    role="dialog"
                    aria-label={
                        mode === 'image'
                            ? translate('components.studio.composer.studio.params.popover.04b65c87')
                            : translate('components.studio.composer.studio.params.popover.dbfee7ec')
                    }
                >
                    {ratioOptions.length ? (
                        <ParamGroup
                            title={translate('components.studio.composer.studio.params.popover.e0b9174a')}
                            variant="ratios"
                        >
                            {ratioOptions.map(({value: ratio, label}) => (
                                <button
                                    key={ratio}
                                    type="button"
                                    aria-pressed={activeRatio === ratio}
                                    className={activeRatio === ratio ? 'is-active' : ''}
                                    onClick={() => {
                                        const next = imageSize
                                            ? resolveFixedImageSizeSelection(snapshot, {
                                                  aspectRatio: ratio,
                                                  quality: activeQuality
                                              })
                                            : undefined
                                        onChange({
                                            ...value,
                                            aspectRatio: ratio,
                                            ...(next ? {quality: next.quality} : {})
                                        })
                                    }}
                                >
                                    <AspectRatioShape value={ratio} />
                                    <span>{label}</span>
                                </button>
                            ))}
                        </ParamGroup>
                    ) : null}
                    {supportsDuration ? (
                        <ParamGroup
                            title={
                                resolvedRecommendedDuration == null
                                    ? translate('components.studio.composer.studio.params.popover.5e7894f6')
                                    : translate('components.studio.composer.studio.params.popover.57ef30c0', {
                                          p0: resolvedRecommendedDuration ?? ''
                                      })
                            }
                        >
                            {supportsAutomaticDuration && (
                                <button
                                    type="button"
                                    aria-pressed={value.duration === -1}
                                    className={value.duration === -1 ? 'is-active' : ''}
                                    onClick={() =>
                                        onChange({
                                            ...value,
                                            duration: -1
                                        })
                                    }
                                >
                                    {translate('components.studio.composer.studio.params.popover.7fe8d9c7')}
                                </button>
                            )}
                            {supportsAutomaticDuration && durationValues.length > 0 && (
                                <button
                                    type="button"
                                    aria-pressed={value.duration !== -1}
                                    className={value.duration !== -1 ? 'is-active' : ''}
                                    onClick={() => {
                                        if (value.duration === -1)
                                            onChange({
                                                ...value,
                                                duration: manualDuration
                                            })
                                    }}
                                >
                                    {translate('components.studio.composer.studio.params.popover.ce71a492')}
                                </button>
                            )}
                            {manualDuration != null && (
                                <StudioVideoDurationSlider
                                    key={JSON.stringify([modelCode, durationValues, value.duration === -1])}
                                    values={durationValues}
                                    value={manualDuration}
                                    disabled={value.duration === -1}
                                    onCommit={(duration) => {
                                        if (duration !== manualDuration) onChange({...value, duration})
                                    }}
                                />
                            )}
                        </ParamGroup>
                    ) : null}
                    {audioOptions.length ? (
                        <ParamGroup
                            title={translate('components.studio.composer.studio.params.popover.4ff8df03')}
                            variant="segmented"
                        >
                            {audioOptions.map((option) => (
                                <button
                                    key={option.value}
                                    type="button"
                                    aria-pressed={(value.audioEnabled === true) === (option.value === 'with_audio')}
                                    className={
                                        (value.audioEnabled === true) === (option.value === 'with_audio')
                                            ? 'is-active'
                                            : ''
                                    }
                                    onClick={() =>
                                        onChange({
                                            ...value,
                                            audioEnabled: option.value === 'with_audio'
                                        })
                                    }
                                >
                                    {option.value === 'with_audio'
                                        ? translate('components.studio.composer.studio.params.popover.692d932f')
                                        : translate('components.studio.composer.studio.params.popover.b3edf192')}
                                </button>
                            ))}
                        </ParamGroup>
                    ) : null}
                    {showCount ? (
                        <ParamGroup
                            title={
                                mode === 'video'
                                    ? translate('components.studio.composer.studio.params.popover.48533395')
                                    : translate('components.studio.composer.studio.params.popover.b1e59a99')
                            }
                            variant="choices"
                        >
                            {countOptions.length === 1 ? (
                                <p className="studio-params-panel__fixed-count">
                                    {translate('components.studio.composer.studio.params.popover.fab19d91', {
                                        p0: countOptions[0].label ?? ''
                                    })}
                                </p>
                            ) : (
                                countOptions.map(({value: count, label}) => (
                                    <button
                                        key={count}
                                        type="button"
                                        aria-pressed={(value.count ?? 1) === count}
                                        className={(value.count ?? 1) === count ? 'is-active' : ''}
                                        onClick={() => onChange({...value, count})}
                                    >
                                        {label}
                                    </button>
                                ))
                            )}
                        </ParamGroup>
                    ) : null}
                    {qualityOptions.length ? (
                        <ParamGroup
                            title={translate('components.studio.composer.studio.params.popover.fc11012b')}
                            variant="quality"
                        >
                            {qualityOptions.map(({value: quality, label}) => (
                                <button
                                    key={quality}
                                    type="button"
                                    aria-pressed={activeQuality === quality}
                                    className={activeQuality === quality ? 'is-active' : ''}
                                    onClick={() =>
                                        onChange({
                                            ...value,
                                            quality,
                                            imageCustomSize: undefined,
                                            ...(imageSize ? {aspectRatio: imageSize.aspectRatio} : {})
                                        })
                                    }
                                >
                                    <span>{formatQualityLabel(label)}</span>
                                </button>
                            ))}
                        </ParamGroup>
                    ) : null}
                    {imageControls.length && resolveCapabilityRecord(model).allowCustomWH ? (
                        <ParamGroup title={translate('components.studio.composer.studio.params.popover.803926a0')}>
                            <input
                                type="text"
                                aria-label={translate('components.studio.composer.studio.params.popover.0c69b074')}
                                placeholder={translate('components.studio.composer.studio.params.popover.5ae5447e')}
                                value={value.imageCustomSize ?? ''}
                                maxLength={30}
                                onChange={(event) => onChange({...value, imageCustomSize: event.target.value})}
                            />
                        </ParamGroup>
                    ) : null}
                    {imageControls.map((parameter) => (
                        <ParamGroup key={parameter.name} title={parameter.label}>
                            {(parameter.type === 'boolean' ? [true, false] : (parameter.choices ?? [])).map(
                                (option) => {
                                    if (typeof option !== 'string' && typeof option !== 'boolean') return null
                                    const selected = (imageOptions[parameter.name] ?? parameter.defaultValue) === option
                                    return (
                                        <button
                                            key={String(option)}
                                            type="button"
                                            aria-pressed={selected}
                                            className={selected ? 'is-active' : ''}
                                            disabled={
                                                parameter.name === 'output_format' &&
                                                option === 'jpeg' &&
                                                imageOptions.background === 'transparent'
                                            }
                                            onClick={() => setImageOption(parameter.name, option)}
                                        >
                                            {option === true
                                                ? translate('components.studio.composer.studio.params.popover.2f4bc44b')
                                                : option === false
                                                  ? translate(
                                                        'components.studio.composer.studio.params.popover.5d549bfd'
                                                    )
                                                  : option === 'auto'
                                                    ? translate(
                                                          'components.studio.composer.studio.params.popover.34c3352a'
                                                      )
                                                    : option === 'transparent'
                                                      ? translate(
                                                            'components.studio.composer.studio.params.popover.72864153'
                                                        )
                                                      : option === 'opaque'
                                                        ? translate(
                                                              'components.studio.composer.studio.params.popover.281e20df'
                                                          )
                                                        : option.toUpperCase()}
                                        </button>
                                    )
                                }
                            )}
                        </ParamGroup>
                    ))}
                </div>
            }
        >
            <StudioCanvasTooltip title={chipLabel} open={open ? false : undefined}>
                <span className={`studio-composer-chip-trigger studio-composer-chip-trigger--params-${mode}`}>
                    <StudioComposerChip
                        className={`studio-composer-chip--params studio-composer-chip--params-${mode}`}
                        icon={<StudioChromeIcon name="generationParams" fallback={<ControlOutlined />} />}
                        label={chipLabel}
                        aria-label={translate('components.studio.composer.studio.params.popover.795eade3', {
                            p0: chipLabel ?? ''
                        })}
                        aria-haspopup="dialog"
                        aria-expanded={open}
                    />
                </span>
            </StudioCanvasTooltip>
        </StudioCanvasPopover>
    )
}

function StudioVideoDurationSlider({
    values,
    value,
    disabled,
    onCommit
}: {
    values: number[]
    value: number
    disabled: boolean
    onCommit: (duration: number) => void
}) {
    const translate = useTranslation()
    const [draft, setDraft] = useState<number | null>(null)
    const preview = draft ?? value
    const first = values[0]
    const last = values[values.length - 1]
    const marks = Object.fromEntries(values.map((duration) => [duration, `${duration}s`]))

    return (
        <div className="studio-video-duration">
            {first !== last ? (
                <Slider
                    min={first}
                    max={last}
                    step={null}
                    marks={marks}
                    value={preview}
                    disabled={disabled}
                    tooltip={{open: false}}
                    ariaLabelForHandle={translate('components.studio.composer.studio.params.popover.5e7894f6')}
                    ariaValueTextFormatterForHandle={(seconds) =>
                        translate('components.studio.composer.studio.params.popover.276bfdc0', {p0: seconds ?? ''})
                    }
                    onChange={setDraft}
                    onChangeComplete={(duration) => {
                        setDraft(null)
                        if (duration !== value) onCommit(duration)
                    }}
                />
            ) : null}
            <span className="studio-video-duration__value" aria-hidden={first !== last || undefined}>
                {disabled
                    ? translate('components.studio.composer.studio.params.popover.34c3352a')
                    : translate('components.studio.composer.studio.params.popover.276bfdc0', {p0: preview ?? ''})}
            </span>
        </div>
    )
}

function ParamGroup({
    title,
    children,
    variant
}: {
    title: string
    children: React.ReactNode
    variant?: 'ratios' | 'segmented' | 'choices' | 'quality'
}) {
    useTranslation()
    return (
        <section className={`studio-params-panel__group${variant ? ` studio-params-panel__group--${variant}` : ''}`}>
            <h4>{title}</h4>
            <div>{children}</div>
        </section>
    )
}

function formatQualityLabel(label: string): string {
    if (/^auto$/i.test(label)) return translateGlobal('components.studio.composer.studio.params.popover.34c3352a')
    return label.replace(/^(\d+)\s*[x×*]\s*(\d+)$/i, '$1 × $2')
}
