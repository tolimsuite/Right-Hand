'use client'

import {useTranslation} from '@/locales'
import {SettingOutlined} from '@ant-design/icons'
import {Select, Tooltip} from 'antd'
import type {ReactNode} from 'react'
import type {SelectOption} from '@/utils/model-capability'
import './generate-model-config-block-styles'

export interface GenerateModelConfigBlockProps {
    aspectRatioOptions?: SelectOption<string>[]
    countOptions?: SelectOption<number>[]
    qualityOptions?: SelectOption<string>[]
    videoAspectRatioOptions?: SelectOption<string>[]
    videoDurationOptions?: SelectOption<string>[]
    videoCountOptions?: SelectOption<number>[]
    videoQualityOptions?: SelectOption<string>[]
    videoAudioOptions?: SelectOption<string>[]
    showDuration?: boolean
    showAudio?: boolean
    durationTip?: string
    showAction?: boolean
    showTitle?: boolean
    showFieldLabels?: boolean
    title?: string
    modelLabel?: string
    paramColumns?: 2 | 3 | 4
    columns?: 2 | 3 | 4
    selectClass?: string
    density?: 'scene' | 'storyboard'
    mode?: 'image' | 'video'
    selectPopupClassName?: string
    getPopupContainer?: (triggerNode: HTMLElement) => HTMLElement
    onSelectOpenChange?: (open: boolean) => void
    showQuality3k?: boolean
    aspectRatio: string
    onAspectRatioChange?: (value: string) => void
    count: number
    onCountChange?: (value: number) => void
    quality: string
    onQualityChange?: (value: string) => void
    duration?: string
    onDurationChange?: (value: string) => void
    audio?: string
    onAudioChange?: (value: string) => void
    modelSlot?: ReactNode
    actionSlot?: ReactNode
}

const DEFAULT_ASPECT_RATIO_OPTIONS: SelectOption<string>[] = [
    {value: '16:9', label: '16:9'},
    {value: '9:16', label: '9:16'},
    {value: '1:1', label: '1:1'}
]
const DEFAULT_COUNT_OPTIONS: SelectOption<number>[] = [
    {value: 1, label: 'components.steps.generate.model.config.block.c4730794'},
    {value: 2, label: 'components.steps.generate.model.config.block.70480096'},
    {value: 3, label: 'components.steps.generate.model.config.block.a9f36f31'},
    {value: 4, label: 'components.steps.generate.model.config.block.394b8267'}
]
const DEFAULT_QUALITY_OPTIONS: SelectOption<string>[] = [
    {value: '1k', label: '1K'},
    {value: '2k', label: '2K'},
    {value: '4k', label: '4K'}
]

const DEFAULT_VIDEO_ASPECT_OPTIONS: SelectOption<string>[] = [
    {value: '16:9', label: '16:9'},
    {value: '9:16', label: '9:16'},
    {value: '1:1', label: '1:1'}
]
const DEFAULT_VIDEO_DURATION_OPTIONS: SelectOption<string>[] = [
    {value: '5', label: '5 s'},
    {value: '10', label: '10 s'}
]
const DEFAULT_VIDEO_COUNT_OPTIONS: SelectOption<number>[] = [
    {value: 1, label: 'components.steps.generate.model.config.block.c9e1788a'},
    {value: 2, label: 'components.steps.generate.model.config.block.805bec48'},
    {value: 3, label: 'components.steps.generate.model.config.block.116ffe24'},
    {value: 4, label: 'components.steps.generate.model.config.block.9447a8a7'}
]
const DEFAULT_VIDEO_QUALITY_OPTIONS: SelectOption<string>[] = [
    {value: '1080p', label: '1080P'},
    {value: '720p', label: '720P'}
]
const DEFAULT_VIDEO_AUDIO_OPTIONS: SelectOption<string>[] = [
    {value: 'silent', label: 'components.steps.generate.model.config.block.b3edf192'},
    {value: 'with_audio', label: 'components.steps.generate.model.config.block.b4cdfcc5'}
]

export function GenerateModelConfigBlock({
                                             aspectRatioOptions,
                                             countOptions,
                                             qualityOptions,
                                             videoAspectRatioOptions,
                                             videoDurationOptions,
                                             videoCountOptions,
                                             videoQualityOptions,
                                             videoAudioOptions,
                                             showDuration = true,
                                             showAudio = true,
                                             durationTip = '',
                                             showAction = true,
                                             showTitle = false,
                                             showFieldLabels = false,
                                             title: titleProp,
                                             modelLabel: modelLabelProp,
                                             paramColumns = 3,
                                             columns = 3,
                                             selectClass = 'setting-select',
                                             density = 'scene',
                                             mode = 'image',
                                             selectPopupClassName = '',
                                             getPopupContainer,
                                             onSelectOpenChange,
                                             showQuality3k = false,
                                             aspectRatio,
                                             onAspectRatioChange,
                                             count,
                                             onCountChange,
                                             quality,
                                             onQualityChange,
                                             duration = '5',
                                             onDurationChange,
                                             audio = 'with_audio',
                                             onAudioChange,
                                             modelSlot,
                                             actionSlot
                                         }: GenerateModelConfigBlockProps) {
    const translate = useTranslation()
    const title = titleProp ?? translate('components.steps.generate.model.config.block.3e11906f')
    const modelLabel = modelLabelProp ?? translate('components.steps.generate.model.config.block.f1af8db2')
    const resolvedParamColumns = paramColumns ?? columns ?? 3

    const aspectRatioSelectOptions = aspectRatioOptions ?? DEFAULT_ASPECT_RATIO_OPTIONS
    const countSelectOptions = countOptions?.length
        ? countOptions
        : DEFAULT_COUNT_OPTIONS.map((option) => ({...option, label: translate(option.label)}))
    const qualitySelectOptions = (() => {
        const base = qualityOptions ?? DEFAULT_QUALITY_OPTIONS
        if (!qualityOptions && showQuality3k && !base.some((o) => o.value === '3k')) {
            return [...base, {value: '3k', label: '3K'}]
        }
        if (!showQuality3k) {
            return base.filter((o) => o.value !== '3k')
        }
        return base
    })()

    const videoAspectRatioSelectOptions = videoAspectRatioOptions?.length
        ? videoAspectRatioOptions
        : DEFAULT_VIDEO_ASPECT_OPTIONS
    const videoDurationSelectOptions = videoDurationOptions?.length
        ? videoDurationOptions
        : DEFAULT_VIDEO_DURATION_OPTIONS
    const videoCountSelectOptions = videoCountOptions?.length
        ? videoCountOptions
        : DEFAULT_VIDEO_COUNT_OPTIONS.map((option) => ({...option, label: translate(option.label)}))
    const videoQualitySelectOptions = videoQualityOptions?.length
        ? videoQualityOptions
        : DEFAULT_VIDEO_QUALITY_OPTIONS
    const videoAudioSelectOptions =
        videoAudioOptions != null
            ? videoAudioOptions
            : DEFAULT_VIDEO_AUDIO_OPTIONS.map((option) => ({...option, label: translate(option.label)}))

    const selectPopupProps = {
        ...(getPopupContainer ? {getPopupContainer} : {}),
        ...(onSelectOpenChange ? {onOpenChange: onSelectOpenChange} : {}),
        ...(selectPopupClassName ? {classNames: {popup: {root: selectPopupClassName}}} : {})
    }

    return (
        <div
            className={`generate-model-config-block generate-model-config-block--${density}`}
        >
            {showTitle ? (
                <div className="model-config-title">
                    <SettingOutlined/>
                    <span>{title}</span>
                </div>
            ) : null}

            <div className="generate-settings-stacked">
                <div className="setting-item setting-item--model">
                    {showFieldLabels ? <label>{modelLabel}</label> : null}
                    {modelSlot}
                </div>

                <div
                    className={`generate-settings-params generate-settings-params--cols-${resolvedParamColumns}`}
                >
                    {mode === 'video' ? (
                        <>
                            <div className="setting-item">
                                {showFieldLabels ?
                                    <label>{translate('components.steps.generate.model.config.block.d6f38374')}</label> : null}
                                <Select
                                    value={aspectRatio}
                                    onChange={(v) => onAspectRatioChange?.(v)}
                                    className={selectClass}
                                    {...selectPopupProps}
                                    disabled={!videoAspectRatioSelectOptions.length}
                                    options={videoAspectRatioSelectOptions}
                                />
                            </div>
                            {showDuration ? (
                                <div className="setting-item">
                                    {showFieldLabels ?
                                        <label>{translate('components.steps.generate.model.config.block.89508d9b')}</label> : null}
                                    <div className="setting-duration-select-wrap">
                                        <Tooltip title={durationTip || undefined} placement="top">
                                            <Select
                                                value={duration}
                                                onChange={(v) => onDurationChange?.(v)}
                                                className={selectClass}
                                                {...selectPopupProps}
                                                disabled={!videoDurationSelectOptions.length}
                                                options={videoDurationSelectOptions}
                                            />
                                        </Tooltip>
                                    </div>
                                </div>
                            ) : null}
                            <div className="setting-item">
                                {showFieldLabels ?
                                    <label>{translate('components.steps.generate.model.config.block.6905a05f')}</label> : null}
                                <Select
                                    value={count}
                                    onChange={(v) => onCountChange?.(v)}
                                    className={selectClass}
                                    {...selectPopupProps}
                                    disabled={!videoCountSelectOptions.length}
                                    options={videoCountSelectOptions}
                                />
                            </div>
                            <div className="setting-item">
                                {showFieldLabels ?
                                    <label>{translate('components.steps.generate.model.config.block.437f0436')}</label> : null}
                                <Select
                                    value={quality}
                                    onChange={(v) => onQualityChange?.(v)}
                                    className={selectClass}
                                    {...selectPopupProps}
                                    disabled={!videoQualitySelectOptions.length}
                                    options={videoQualitySelectOptions}
                                />
                            </div>
                            {showAudio ? (
                                <div className="setting-item">
                                    {showFieldLabels ?
                                        <label>{translate('components.steps.generate.model.config.block.4ff8df03')}</label> : null}
                                    <Select
                                        value={audio}
                                        onChange={(v) => onAudioChange?.(v)}
                                        className={selectClass}
                                        {...selectPopupProps}
                                        disabled={!videoAudioSelectOptions.length}
                                        options={videoAudioSelectOptions}
                                    />
                                </div>
                            ) : null}
                        </>
                    ) : (
                        <>
                            <div className="setting-item">
                                {showFieldLabels ?
                                    <label>{translate('components.steps.generate.model.config.block.e0b9174a')}</label> : null}
                                <Select
                                    aria-label={translate('components.steps.generate.model.config.block.e0b9174a')}
                                    value={aspectRatio}
                                    onChange={(v) => onAspectRatioChange?.(v)}
                                    className={selectClass}
                                    {...selectPopupProps}
                                    disabled={!aspectRatioSelectOptions.length}
                                    options={aspectRatioSelectOptions}
                                />
                            </div>
                            <div className="setting-item">
                                {showFieldLabels ?
                                    <label>{translate('components.steps.generate.model.config.block.b1e59a99')}</label> : null}
                                <Select
                                    value={count}
                                    onChange={(v) => onCountChange?.(v)}
                                    className={selectClass}
                                    {...selectPopupProps}
                                    disabled={!countSelectOptions.length}
                                    options={countSelectOptions}
                                />
                            </div>
                            <div className="setting-item">
                                {showFieldLabels ?
                                    <label>{translate('components.steps.generate.model.config.block.fc11012b')}</label> : null}
                                <Select
                                    aria-label={translate('components.steps.generate.model.config.block.fc11012b')}
                                    value={quality}
                                    onChange={(v) => onQualityChange?.(v)}
                                    className={selectClass}
                                    {...selectPopupProps}
                                    disabled={!qualitySelectOptions.length}
                                    options={qualitySelectOptions}
                                />
                            </div>
                        </>
                    )}
                </div>
            </div>

            {showAction ? (
                <div className="generate-model-config-block__action">{actionSlot}</div>
            ) : null}
        </div>
    )
}

export default GenerateModelConfigBlock
