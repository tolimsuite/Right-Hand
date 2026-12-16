'use client'

import {useTranslation} from '@/locales'
import {type ComponentType, useEffect, useMemo, useState} from 'react'
import {Button, Modal, Select} from 'antd'
import {LoadingOutlined, ThunderboltOutlined} from '@ant-design/icons'
import ModalTitleWatermark from '@/components/modal-title-watermark'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import AgentPickerModal from '@/components/steps/agent-picker-modal'
import {useCreationStore} from '@/stores/canvas/creation'
import type {BillingQuoteRequest} from '@/types/business-api'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {assetUrl} from '@/utils/asset-url'
import {buildStoryboardScriptSubmitBody} from '@/utils/storyboard-script-submit-body'
import subtractIconRaw from '@/assets/img/icon/Subtract.svg'
import {
    filterAspectRatiosForVideoModal,
    resolveShotDensityValue,
    usePromptDictionary
} from '@/hooks/use-prompt-dictionary'
import {
    type StoryboardAgent,
    useStoryboardGenerateAgents
} from './storyboard-generate-modal/use-storyboard-generate-agents'
import './storyboard-generate-modal-styles'
import './storyboard-generate-modal/story-gen-figma-styles'

const subtractIconUrl = assetUrl(subtractIconRaw)

export type ShotDensity = string

export type VideoModelId = string
export type AspectRatioOption = '16:9' | '9:16' | '4:3' | '1:1'
export type ResolutionOption = '720p' | '1080p'
export type SoundEffectsOption = 'none' | 'with-sound'

export interface StoryboardVideoGenerateSettings {
    agentId: string
    videoModel: string
    videoPromptModelCode?: string
    aspectRatio: AspectRatioOption
    resolution: ResolutionOption
    soundEffects: SoundEffectsOption
}

interface VideoModelOption {
    id: string
    name: string
    desc: string
    tag?: string
    icon: ComponentType<{className?: string}>
    cost: string[]
}

const ViduIcon = ({className}: {className?: string}) => (
    <div
        className={
            className
                ? `video-model-icon-svg video-model-icon-vidu ${className}`
                : 'video-model-icon-svg video-model-icon-vidu'
        }
    >
        {'V'}
    </div>
)

const VALID_RESOLUTION = new Set<string>(['720p', '1080p'])
const VALID_SOUND = new Set<string>(['none', 'with-sound'])
const STATIC_RESOLUTION_OPTIONS = [
    {value: '720p' as const, label: '720P'},
    {value: '1080p' as const, label: '1080P'}
]

interface Props {
    open: boolean
    mode: 'settings' | 'generate'
    source?: 'script' | 'video'
    agent: StoryboardAgent
    shotDensity?: ShotDensity
    videoModel?: string
    aspectRatio?: AspectRatioOption
    resolution?: ResolutionOption
    soundEffects?: SoundEffectsOption
    costPerVideo?: number
    quoteOverwrite?: boolean
    onOpenChange: (v: boolean) => void
    onSave?: (
        settings:
            | {
                  agentId: string
                  shotDensity: ShotDensity
                  modelCode?: string
                  manualAgentModelPick?: boolean
              }
            | StoryboardVideoGenerateSettings
    ) => void
    onConfirm?: (
        settings:
            | {
                  agentId: string
                  shotDensity: ShotDensity
                  modelCode?: string
                  manualAgentModelPick?: boolean
              }
            | StoryboardVideoGenerateSettings
    ) => void
}

function snapToFirstOption<T extends string>(current: T, allowed: T[], fallback: T): T {
    if (!allowed.length) return current ?? fallback
    if (allowed.includes(current)) return current
    return allowed[0]
}

export function StoryboardGenerateModal({
    open,
    mode = 'settings',
    source = 'script',
    agent,
    shotDensity,
    videoModel = 'vidu-q2-pro',
    aspectRatio = '16:9',
    resolution = '720p',
    soundEffects = 'with-sound',
    quoteOverwrite = false,
    onOpenChange,
    onSave,
    onConfirm
}: Props) {
    const translate = useTranslation()
    const {
        ensureLoaded,
        loaded: dictLoaded,
        aspectRatioEnumOptions,
        modelTypeEnumOptions,
        audioSourceEnumOptions,
        storyboardShotDensityEnumOptions
    } = usePromptDictionary()

    const aspectRatioOptionsResolved = filterAspectRatiosForVideoModal(aspectRatioEnumOptions).map((r) => ({
        label: r.label,
        value: r.value as AspectRatioOption
    }))

    const videoModelOptionsResolved: VideoModelOption[] = modelTypeEnumOptions.map((e) => ({
        id: e.value,
        name: e.label,
        desc: '',
        icon: ViduIcon,
        cost: [] as string[]
    }))

    const shotDensityOptionsResolved = storyboardShotDensityEnumOptions.map((r) => ({
        value: r.value,
        label: r.label,
        desc: r.description
    }))

    const resolutionOptionsResolved = STATIC_RESOLUTION_OPTIONS.filter((r) => VALID_RESOLUTION.has(r.value)).map(
        (r) => ({
            label: r.label,
            value: r.value as ResolutionOption
        })
    )

    const soundEffectsOptionsResolved = audioSourceEnumOptions
        .filter((r) => VALID_SOUND.has(r.value))
        .map((r) => ({label: r.label, value: r.value as SoundEffectsOption}))

    const isFigmaLayout = source === 'script' || source === 'video'

    const modalWidth = isFigmaLayout ? 1100 : 560

    const agentColumnHeadTitle =
        source === 'video'
            ? translate('components.steps.storyboard.generate.modal.9d0163d2')
            : translate('components.steps.storyboard.generate.modal.749a3178')

    const figmaTitleWatermark = mode === 'settings' ? 'CONFIG' : source === 'video' ? 'VIDEO' : 'EXTRACT'

    const modalTitle =
        mode === 'settings'
            ? translate('components.steps.storyboard.generate.modal.57f41cc1')
            : source === 'video'
              ? translate('components.steps.storyboard.generate.modal.270635d7')
              : translate('components.steps.storyboard.generate.modal.9d34d047')

    const modalSubtitle =
        source === 'video'
            ? translate('components.steps.storyboard.generate.modal.06ecf1b5')
            : translate('components.steps.storyboard.generate.modal.8bbaf759')

    const currentAgent = agent
    const currentProjectId = useCreationStore((state) => state.currentProjectId)
    const currentEpisodeId = useCreationStore((state) => state.currentEpisodeId)
    const scriptModelCode = useCreationStore((state) => state.storyboardGenerateSettings.modelCode)
    const videoPromptModelCode = useCreationStore((state) => state.storyboardVideoGenerateSettings.videoPromptModelCode)

    const {
        agentPickerOpen,
        setAgentPickerOpen,
        scriptAgentsLoading,
        activeAgentPickerList,
        agentPickerDefaultQuery,
        agentPickerFuncCode,
        agentPickerModelType,
        agentPickerInitialModelCode,
        loadScriptAgents,
        loadVideoAgents,
        openAgentPicker,
        onUnifiedAgentPicked
    } = useStoryboardGenerateAgents({source, agent})

    const [localShotDensity, setLocalShotDensity] = useState<ShotDensity>(
        resolveShotDensityValue(shotDensity, storyboardShotDensityEnumOptions)
    )
    const [localVideoModel, setLocalVideoModel] = useState<string>(videoModel ?? 'vidu-q2-pro')
    const [localAspectRatio, setLocalAspectRatio] = useState<AspectRatioOption>(aspectRatio ?? '16:9')
    const [localResolution, setLocalResolution] = useState<ResolutionOption>(resolution ?? '720p')
    const [localSoundEffects, setLocalSoundEffects] = useState<SoundEffectsOption>(soundEffects ?? 'with-sound')

    const externalSettingsKey = [
        open ? 'open' : 'closed',
        source,
        shotDensity ?? '',
        videoModel ?? '',
        aspectRatio ?? '',
        resolution ?? '',
        soundEffects ?? ''
    ].join('|')
    const [lastExternalSettingsKey, setLastExternalSettingsKey] = useState(externalSettingsKey)
    if (lastExternalSettingsKey !== externalSettingsKey) {
        setLastExternalSettingsKey(externalSettingsKey)
        setLocalShotDensity(resolveShotDensityValue(shotDensity, storyboardShotDensityEnumOptions))
        setLocalVideoModel(videoModel ?? 'vidu-q2-pro')
        setLocalAspectRatio(aspectRatio ?? '16:9')
        setLocalResolution(resolution ?? '720p')
        setLocalSoundEffects(soundEffects ?? 'with-sound')
    }

    const selectedShotDensity = resolveShotDensityValue(
        localShotDensity,
        shotDensityOptionsResolved.map((option) => ({value: option.value, label: option.desc}))
    )
    const selectedVideoModel = snapToFirstOption(
        localVideoModel,
        videoModelOptionsResolved.map((option) => option.id),
        'vidu-q2-pro'
    )
    const selectedAspectRatio = snapToFirstOption(
        localAspectRatio,
        aspectRatioOptionsResolved.map((option) => option.value) as AspectRatioOption[],
        '16:9'
    )
    const selectedResolution = snapToFirstOption(
        localResolution,
        resolutionOptionsResolved.map((option) => option.value) as ResolutionOption[],
        '720p'
    )
    const selectedSoundEffects = snapToFirstOption(
        localSoundEffects,
        soundEffectsOptionsResolved.map((option) => option.value) as SoundEffectsOption[],
        'with-sound'
    )

    const videoQuoteRequest = useMemo(() => {
        const projectId = Number(currentProjectId)
        const episodeId = Number(currentEpisodeId)
        if (source !== 'video' || mode !== 'generate' || !open || !Number.isFinite(projectId) || projectId <= 0)
            return null
        return {
            quoteType: 'STORYBOARD_VIDEO_WITH_PROMPT',
            payload: {
                projectId,
                episodeId: Number.isFinite(episodeId) && episodeId >= 0 ? episodeId : 0,
                ...(currentAgent.id ? {agentCode: currentAgent.id} : {}),
                ...(String(videoPromptModelCode || '').trim() ? {modelCode: String(videoPromptModelCode).trim()} : {}),
                genModelName: selectedVideoModel,
                genAspectRatio: selectedAspectRatio,
                genResolution: selectedResolution,
                genGenerateAudio: selectedSoundEffects === 'with-sound'
            }
        }
    }, [
        currentEpisodeId,
        currentProjectId,
        mode,
        open,
        selectedAspectRatio,
        selectedResolution,
        selectedShotDensity,
        selectedSoundEffects,
        selectedVideoModel,
        source,
        videoPromptModelCode
    ])
    const [scriptQuoteRequest, setScriptQuoteRequest] = useState<BillingQuoteRequest | null>(null)
    useEffect(() => {
        let active = true
        if (source !== 'script' || mode !== 'generate' || !open) {
            setScriptQuoteRequest(null)
            return () => {
                active = false
            }
        }
        const store = useCreationStore.getState()
        void buildStoryboardScriptSubmitBody({
            store: {
                ...store,
                storyboardGenerateSettings: {
                    ...store.storyboardGenerateSettings,
                    agentId: currentAgent.id,
                    modelCode: String(scriptModelCode || '').trim(),
                    shotDensity: selectedShotDensity
                }
            },
            route: getRouteLikeSnapshot(),
            manualAgentModelPick: true,
            overwrite: quoteOverwrite
        })
            .then((submitBody) => {
                if (!active) return
                setScriptQuoteRequest(submitBody ? {quoteType: 'STORYBOARD_SCRIPT', payload: {...submitBody}} : null)
            })
            .catch(() => {
                if (active) setScriptQuoteRequest(null)
            })
        return () => {
            active = false
        }
    }, [currentAgent.id, mode, open, quoteOverwrite, scriptModelCode, selectedShotDensity, source])
    const quoteRequest = source === 'script' ? scriptQuoteRequest : videoQuoteRequest
    const generationQuote = useBillingQuote(quoteRequest)

    useEffect(() => {
        void ensureLoaded()
    }, [])

    useEffect(() => {
        if (open) {
            if (source === 'script') {
                void loadScriptAgents(true)
            } else {
                void loadVideoAgents(true)
            }
        }
    }, [open])

    function handleCancel() {
        onOpenChange(false)
    }

    function handleSaveSettings() {
        if (source === 'video') {
            onSave?.({
                agentId: currentAgent.id,
                videoModel: selectedVideoModel,
                videoPromptModelCode: String(
                    useCreationStore.getState().storyboardVideoGenerateSettings.videoPromptModelCode || ''
                ).trim(),
                aspectRatio: selectedAspectRatio,
                resolution: selectedResolution,
                soundEffects: selectedSoundEffects
            })
        } else {
            onSave?.({
                agentId: currentAgent.id,
                shotDensity: selectedShotDensity,
                modelCode:
                    String(useCreationStore.getState().storyboardGenerateSettings.modelCode || '').trim() || undefined
            })
        }
        onOpenChange(false)
    }

    function handleConfirm() {
        if (source === 'video') {
            onConfirm?.({
                agentId: currentAgent.id,
                videoModel: selectedVideoModel,
                videoPromptModelCode: String(
                    useCreationStore.getState().storyboardVideoGenerateSettings.videoPromptModelCode || ''
                ).trim(),
                aspectRatio: selectedAspectRatio,
                resolution: selectedResolution,
                soundEffects: selectedSoundEffects
            })
        } else {
            onConfirm?.({
                agentId: currentAgent.id,
                shotDensity: selectedShotDensity,
                manualAgentModelPick: true,
                modelCode:
                    String(useCreationStore.getState().storyboardGenerateSettings.modelCode || '').trim() || undefined
            })
        }
        onOpenChange(false)
    }

    const videoSelectPopupProps = {
        classNames: {popup: {root: 'story-gen-video-select-dropdown'}}
    }

    return (
        <>
            <Modal
                open={open}
                width={modalWidth}
                footer={isFigmaLayout ? null : undefined}
                closable={isFigmaLayout}
                centered
                className={
                    isFigmaLayout
                        ? 'storyboard-generate-modal storyboard-generate-modal--figma'
                        : 'storyboard-generate-modal'
                }
                wrapClassName="create-flow-modal"
                onCancel={handleCancel}
                title={
                    isFigmaLayout ? (
                        <ModalTitleWatermark title={modalTitle} watermark={figmaTitleWatermark} />
                    ) : (
                        <div className="modal-header">
                            <span className="modal-title">{modalTitle}</span>
                            <p className="modal-subtitle">{modalSubtitle}</p>
                        </div>
                    )
                }
            >
                {isFigmaLayout ? (
                    <div className="story-gen-figma">
                        <div className="story-gen-figma__grid">
                            <div className="story-gen-figma__col story-gen-figma__col--agent">
                                <div className="story-gen-figma__label">
                                    {translate('components.steps.storyboard.generate.modal.45f4b94d')}
                                </div>
                                <div className="story-gen-extract-columns extract-columns extract-columns--1">
                                    <div className="extract-col">
                                        <div className="extract-col__head">
                                            <span className="extract-col__head-text">{agentColumnHeadTitle}</span>
                                            {source === 'script' ? (
                                                <span
                                                    className="extract-col__head-ico"
                                                    aria-hidden="true"
                                                    role="button"
                                                    tabIndex={0}
                                                    onClick={(e) => {
                                                        e.stopPropagation()
                                                        void openAgentPicker('script')
                                                    }}
                                                    onKeyDown={(e) => {
                                                        if (e.key !== 'Enter') return
                                                        e.preventDefault()
                                                        void openAgentPicker('script')
                                                    }}
                                                >
                                                    <img src={subtractIconUrl} alt="" />
                                                </span>
                                            ) : (
                                                <span
                                                    className="extract-col__head-ico"
                                                    aria-hidden="true"
                                                    role="button"
                                                    tabIndex={0}
                                                    onClick={(e) => {
                                                        e.stopPropagation()
                                                        void openAgentPicker('video')
                                                    }}
                                                    onKeyDown={(e) => {
                                                        if (e.key !== 'Enter') return
                                                        e.preventDefault()
                                                        void openAgentPicker('video')
                                                    }}
                                                >
                                                    <img src={subtractIconUrl} alt="" />
                                                </span>
                                            )}
                                        </div>
                                        <div className="extract-col__box">
                                            <button
                                                type="button"
                                                className="extract-col__card"
                                                onClick={() =>
                                                    void openAgentPicker(source === 'video' ? 'video' : 'script')
                                                }
                                            >
                                                <figure className="extract-col__figure">
                                                    <div className="extract-col__img-wrap">
                                                        {currentAgent.thumbnail ? (
                                                            <ShimmerImage
                                                                src={currentAgent.thumbnail}
                                                                alt={
                                                                    currentAgent.name ||
                                                                    translate(
                                                                        'components.steps.storyboard.generate.modal.45f4b94d'
                                                                    )
                                                                }
                                                                imgClass="extract-col__img"
                                                                wrapperClass="extract-col__img-shimmer"
                                                                objectFit="cover"
                                                                revealDirection="fade"
                                                                minShimmerMs={280}
                                                            />
                                                        ) : source === 'script' && scriptAgentsLoading ? (
                                                            <div className="extract-col__img-placeholder">
                                                                <LoadingOutlined spin />
                                                            </div>
                                                        ) : (
                                                            <div className="extract-col__img-placeholder">
                                                                <ThunderboltOutlined />
                                                            </div>
                                                        )}
                                                    </div>
                                                    <figcaption className="extract-col__caption">
                                                        <div className="extract-col__name">
                                                            {source === 'script' && scriptAgentsLoading
                                                                ? translate(
                                                                      'components.steps.storyboard.generate.modal.cde69830'
                                                                  )
                                                                : currentAgent.name ||
                                                                  translate(
                                                                      'components.steps.storyboard.generate.modal.19bac36a'
                                                                  )}
                                                        </div>
                                                        <p className="extract-col__desc">
                                                            {currentAgent.desc ||
                                                                (currentAgent.name
                                                                    ? translate(
                                                                          'components.steps.storyboard.generate.modal.d85f0c79'
                                                                      )
                                                                    : translate(
                                                                          'components.steps.storyboard.generate.modal.3077fc44'
                                                                      ))}
                                                        </p>
                                                    </figcaption>
                                                </figure>
                                            </button>
                                        </div>
                                    </div>
                                </div>
                            </div>

                            {source === 'script' ? (
                                <div className="story-gen-figma__col story-gen-figma__col--density">
                                    <div className="story-gen-figma__label">
                                        {translate('components.steps.storyboard.generate.modal.395f0363')}
                                    </div>
                                    {!dictLoaded ? (
                                        <p className="story-gen-dict-placeholder">
                                            {translate('components.steps.storyboard.generate.modal.f54539fd')}
                                        </p>
                                    ) : !shotDensityOptionsResolved.length ? (
                                        <p className="story-gen-dict-placeholder">
                                            {translate('components.steps.storyboard.generate.modal.89d9ae34')}
                                        </p>
                                    ) : (
                                        <div
                                            className="story-gen-density-list"
                                            role="listbox"
                                            aria-label={translate(
                                                'components.steps.storyboard.generate.modal.395f0363'
                                            )}
                                        >
                                            {shotDensityOptionsResolved.map((opt) => (
                                                <button
                                                    key={opt.value}
                                                    type="button"
                                                    role="option"
                                                    aria-selected={selectedShotDensity === opt.value}
                                                    className={
                                                        selectedShotDensity === opt.value
                                                            ? 'story-gen-density-card story-gen-density-card--active'
                                                            : 'story-gen-density-card'
                                                    }
                                                    onClick={() => setLocalShotDensity(opt.value)}
                                                >
                                                    <span className="story-gen-density-card__title">{opt.label}</span>
                                                    <span className="story-gen-density-card__desc">{opt.desc}</span>
                                                </button>
                                            ))}
                                        </div>
                                    )}
                                </div>
                            ) : source === 'video' ? (
                                <div className="story-gen-figma__col story-gen-figma__col--video">
                                    <div className="story-gen-figma__label">
                                        {translate('components.steps.storyboard.generate.modal.7b1529c8')}
                                    </div>
                                    {!dictLoaded ? (
                                        <p className="story-gen-dict-placeholder">
                                            {translate('components.steps.storyboard.generate.modal.f54539fd')}
                                        </p>
                                    ) : !videoModelOptionsResolved.length ? (
                                        <p className="story-gen-dict-placeholder">
                                            {translate('components.steps.storyboard.generate.modal.89d9ae34')}
                                        </p>
                                    ) : (
                                        <div
                                            className="story-gen-vm-grid"
                                            role="listbox"
                                            aria-label={translate(
                                                'components.steps.storyboard.generate.modal.7b1529c8'
                                            )}
                                        >
                                            {videoModelOptionsResolved.map((m) => (
                                                <button
                                                    key={m.id}
                                                    type="button"
                                                    role="option"
                                                    aria-selected={selectedVideoModel === m.id}
                                                    className={
                                                        selectedVideoModel === m.id
                                                            ? 'story-gen-vm-card story-gen-vm-card--active'
                                                            : 'story-gen-vm-card'
                                                    }
                                                    onClick={() => setLocalVideoModel(m.id)}
                                                >
                                                    <div className="story-gen-vm-card__top">
                                                        {m.tag ? (
                                                            <span className="story-gen-vm-card__tag">{m.tag}</span>
                                                        ) : (
                                                            <div
                                                                className="story-gen-vm-card__tag-spacer"
                                                                aria-hidden="true"
                                                            />
                                                        )}
                                                        <div className="story-gen-vm-card__icon-wrap">
                                                            <m.icon className="story-gen-vm-card__icon-el" />
                                                        </div>
                                                    </div>
                                                    <div className="story-gen-vm-card__name">{m.name}</div>
                                                    <div className="story-gen-vm-card__desc">{m.desc}</div>
                                                    <div className="story-gen-vm-card__costs">
                                                        {m.cost.map((c, i) => (
                                                            <span key={i} className="story-gen-vm-card__cost">
                                                                {c}
                                                            </span>
                                                        ))}
                                                    </div>
                                                </button>
                                            ))}
                                        </div>
                                    )}

                                    <div className="story-gen-video-select-row">
                                        <div className="story-gen-video-field story-gen-video-field--select">
                                            <div className="story-gen-video-field__label">
                                                {translate('components.steps.storyboard.generate.modal.e0b9174a')}
                                            </div>
                                            <Select
                                                value={selectedAspectRatio}
                                                onChange={(v) => setLocalAspectRatio(v)}
                                                className="story-gen-video-select"
                                                {...videoSelectPopupProps}
                                                options={aspectRatioOptionsResolved}
                                                disabled={!aspectRatioOptionsResolved.length}
                                                notFoundContent={translate(
                                                    'components.steps.storyboard.generate.modal.89d9ae34'
                                                )}
                                                size="large"
                                            />
                                        </div>
                                        <div className="story-gen-video-field story-gen-video-field--select">
                                            <div className="story-gen-video-field__label">
                                                {translate('components.steps.storyboard.generate.modal.fc11012b')}
                                            </div>
                                            <Select
                                                value={selectedResolution}
                                                onChange={(v) => setLocalResolution(v)}
                                                className="story-gen-video-select"
                                                {...videoSelectPopupProps}
                                                options={resolutionOptionsResolved}
                                                disabled={!resolutionOptionsResolved.length}
                                                notFoundContent={translate(
                                                    'components.steps.storyboard.generate.modal.89d9ae34'
                                                )}
                                                size="large"
                                            />
                                        </div>
                                        <div className="story-gen-video-field story-gen-video-field--select">
                                            <div className="story-gen-video-field__label">
                                                {translate('components.steps.storyboard.generate.modal.a32233bb')}
                                            </div>
                                            <Select
                                                value={selectedSoundEffects}
                                                onChange={(v) => setLocalSoundEffects(v)}
                                                className="story-gen-video-select"
                                                {...videoSelectPopupProps}
                                                options={soundEffectsOptionsResolved}
                                                disabled={!soundEffectsOptionsResolved.length}
                                                notFoundContent={translate(
                                                    'components.steps.storyboard.generate.modal.89d9ae34'
                                                )}
                                                size="large"
                                            />
                                        </div>
                                    </div>
                                </div>
                            ) : null}
                        </div>

                        <div className="story-gen-figma__footer">
                            <div className="story-gen-figma__footer-actions">
                                <BillingQuoteHint
                                    quote={generationQuote.quote}
                                    loading={generationQuote.loading}
                                    error={generationQuote.error}
                                    active={Boolean(quoteRequest)}
                                    className="billing-quote-hint--submit"
                                />
                                <Button className="story-gen-figma__btn-cancel" size="large" onClick={handleCancel}>
                                    <div className="text-gradient">
                                        {translate('components.steps.storyboard.generate.modal.000894d0')}
                                    </div>
                                </Button>
                                {mode === 'settings' ? (
                                    <Button
                                        type="primary"
                                        size="large"
                                        className="story-gen-figma__btn-ok"
                                        onClick={handleSaveSettings}
                                    >
                                        {translate('components.steps.storyboard.generate.modal.bb6aee5b')}
                                    </Button>
                                ) : (
                                    <Button
                                        type="primary"
                                        size="large"
                                        className="story-gen-figma__btn-ok"
                                        onClick={handleConfirm}
                                    >
                                        {translate('components.steps.storyboard.generate.modal.276b46df')}
                                    </Button>
                                )}
                            </div>
                        </div>
                    </div>
                ) : null}
            </Modal>

            {isFigmaLayout ? (
                <AgentPickerModal
                    open={agentPickerOpen}
                    onOpenChange={setAgentPickerOpen}
                    agents={activeAgentPickerList}
                    defaultQuery={agentPickerDefaultQuery}
                    funcCode={agentPickerFuncCode}
                    modelType={agentPickerModelType}
                    initialModelCode={agentPickerInitialModelCode}
                    onSelect={onUnifiedAgentPicked}
                />
            ) : null}
        </>
    )
}

export default StoryboardGenerateModal
