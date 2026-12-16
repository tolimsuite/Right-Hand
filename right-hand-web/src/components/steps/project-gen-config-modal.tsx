'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useState} from 'react'
import {Button, message, Modal, Select} from 'antd'
import {AppstoreOutlined, LoadingOutlined} from '@ant-design/icons'
import ModalTitleWatermark from '@/components/modal-title-watermark'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {ModelFreeBadge} from '@/components/share/billing/model-free-badge'
import {type AgentOption, AgentPickerModal} from '@/components/steps/agent-picker-modal'
import type {ProjectGenConfigVO, UserModelListItem} from '@/types/business-api'
import {useCreationStore} from '@/stores/canvas/creation'
import {resolveUserModelProviderLogo} from '@/utils/user-model-option'
import {shouldShowModelFreeBadge} from '@/utils/model-free-status'
import {
    agentOptionsFromGenConfigVo,
    FORM_IMAGE_AGENT_BIZ_CATEGORY,
    pickFirstAgentOption
} from '@/utils/extract-agent-biz'
import {
    buildProjectGenConfigVisibleGroups,
    clearProjectGenConfigCache,
    fetchProjectGenConfigList,
    resolveProjectGenConfigSceneCode,
    saveProjectGenConfigItems
} from '@/utils/project-gen-config'
import {type ProjectGenConfigSceneKind} from '@/utils/project-gen-config-scenes'
import {
    parseModelCapability,
    resolveFixedImageSizeSelection,
    resolveImageGenParamsForModel,
    resolveImageGenParamsFromAgentDefaults,
    resolveModelAspectRatioOptions,
    resolveModelSizeOptions
} from '@/utils/model-capability'
import {assetUrl} from '@/utils/asset-url'
import subtractIconRaw from '@/assets/img/icon/Subtract.svg'
import {LEGACY_PROJECT_GEN_CONFIG_TAB_LABEL_KEYS} from '@/utils/steps/legacy-zh'
import './project-gen-config-modal-styles'

const subtractIconUrl = assetUrl(subtractIconRaw)

const PGC_MODAL_HEIGHT = 'min(740px, calc(100dvh - 48px))'

interface SceneRowDraft {
    agentCode: string
    agentName: string
    agentIconUrl: string
    modelCode: string
    resolution: string
    aspectRatio: string
    source: string
    availableModels: UserModelListItem[]
}

export interface ProjectGenConfigModalProps {
    open: boolean
    projectId: number | null
    episodeId?: number | null
    onOpenChange: (value: boolean) => void
    onSaved?: () => void
}

function tabLabel(title: string, translate: ReturnType<typeof useTranslation>): string {
    const key = LEGACY_PROJECT_GEN_CONFIG_TAB_LABEL_KEYS[title]
    return key ? translate(key) : title
}

function sceneLabelLines(label: string): string[] {
    const text = String(label || '').trim()
    if (!text) return ['']
    if (text.length <= 3) return [text]
    const lines: string[] = []
    for (let i = 0; i < text.length; i += 2) {
        lines.push(text.slice(i, i + 2))
    }
    return lines
}

function configSourceMeta(
    source: string | undefined,
    translate: ReturnType<typeof useTranslation>
): {
    label: string
    className: string
    title: string
} {
    if (source === 'project') {
        return {
            label: translate('components.steps.project.gen.config.modal.a67831bc'),
            className: 'is-project',
            title: translate('components.steps.project.gen.config.modal.be87a360')
        }
    }
    if (source === 'draft') {
        return {
            label: translate('components.steps.project.gen.config.modal.3057ec80'),
            className: 'is-draft',
            title: translate('components.steps.project.gen.config.modal.e154f1a1')
        }
    }
    if (source === 'none') {
        return {
            label: translate('components.steps.project.gen.config.modal.0cff678f'),
            className: 'is-empty',
            title: translate('components.steps.project.gen.config.modal.fa969d6b')
        }
    }
    return {
        label: translate('components.steps.project.gen.config.modal.57c2bd7b'),
        className: 'is-default',
        title: translate('components.steps.project.gen.config.modal.73868e90')
    }
}

function emptyRow(): SceneRowDraft {
    return {
        agentCode: '',
        agentName: '',
        agentIconUrl: '',
        modelCode: '',
        resolution: '',
        aspectRatio: '',
        source: '',
        availableModels: []
    }
}

function applyVoToRow(
    vo: ProjectGenConfigVO,
    rows: Record<string, SceneRowDraft>,
    agentOptionsByScene: Record<string, AgentOption[]>
) {
    const code = resolveProjectGenConfigSceneCode(vo)
    if (!code) return
    const agentCode = String(vo.agentCode || '').trim()
    const agents = agentOptionsByScene[code] ?? []
    const agentHit = agents.find((a) => a.id === agentCode)
    rows[code] = {
        agentCode,
        agentName: agentHit?.name || agentCode,
        agentIconUrl: String(agentHit?.thumbnail || vo.agentIconUrl || '').trim(),
        modelCode: String(vo.modelCode || '').trim(),
        resolution: String(vo.resolution || '').trim(),
        aspectRatio: String(vo.aspectRatio || '').trim(),
        source: String(vo.source || '').trim(),
        availableModels: Array.isArray(vo.availableModels) ? vo.availableModels : []
    }
}

function pickDefaultModelCode(
    sceneCode: string,
    agentCode: string,
    availableModels: UserModelListItem[],
    agentOptionsByScene: Record<string, AgentOption[]>,
    preferredModelCode?: string
): string {
    const preferred = String(preferredModelCode || '').trim()
    if (preferred && availableModels.some((m) => String(m.modelCode || '').trim() === preferred)) {
        return preferred
    }

    const agent = (agentOptionsByScene[sceneCode] ?? []).find((a) => a.id === agentCode)
    const agentDefault = String(agent?.defaultModelCode || '').trim()
    if (agentDefault && availableModels.some((m) => String(m.modelCode || '').trim() === agentDefault)) {
        return agentDefault
    }

    const sorted = [...availableModels].sort((a, b) => Number(b.priority ?? 0) - Number(a.priority ?? 0))
    return String(sorted[0]?.modelCode || '').trim()
}

function applyImageParamDefaults(
    kind: ProjectGenConfigSceneKind,
    draft: SceneRowDraft,
    opts?: {forceModelDefaults?: boolean}
): SceneRowDraft {
    if (kind !== 'image') return draft

    const modelCode = String(draft.modelCode || '').trim()
    const hit = draft.availableModels.find((m) => String(m.modelCode || '').trim() === modelCode)
    const params = resolveImageGenParamsForModel(draft, hit, opts)
    return {...draft, ...params}
}

function applyAgentImageParamDefaults(kind: ProjectGenConfigSceneKind, draft: SceneRowDraft): SceneRowDraft {
    if (kind !== 'image') return draft

    const modelCode = String(draft.modelCode || '').trim()
    const hit = draft.availableModels.find((m) => String(m.modelCode || '').trim() === modelCode)
    return {
        ...draft,
        ...resolveImageGenParamsFromAgentDefaults(draft, hit)
    }
}

function seedSceneRowDefaults(
    sceneCode: string,
    kind: ProjectGenConfigSceneKind,
    rows: Record<string, SceneRowDraft>,
    agentOptionsByScene: Record<string, AgentOption[]>
) {
    const cur = rows[sceneCode] ?? emptyRow()
    const agents = agentOptionsByScene[sceneCode] ?? []

    let agentCode = String(cur.agentCode || '').trim()
    let agentName = String(cur.agentName || '').trim()
    let agentIconUrl = String(cur.agentIconUrl || '').trim()

    if (!agentCode) {
        const first = pickFirstAgentOption(agents)
        if (first) {
            agentCode = first.id
            agentName = first.name
            agentIconUrl = String(first.thumbnail || '').trim()
        }
    } else {
        const hit = agents.find((a) => a.id === agentCode)
        if (hit) {
            agentName = hit.name
            agentIconUrl = String(hit.thumbnail || agentIconUrl || '').trim()
        } else {
            const first = pickFirstAgentOption(agents)
            if (first) {
                agentCode = first.id
                agentName = first.name
                agentIconUrl = String(first.thumbnail || '').trim()
            } else if (!agentName) {
                agentName = agentCode
            }
        }
    }

    const availableModels = Array.isArray(cur.availableModels) ? [...cur.availableModels] : []

    let modelCode = String(cur.modelCode || '').trim()
    if (!modelCode) {
        modelCode = pickDefaultModelCode(sceneCode, agentCode, availableModels, agentOptionsByScene)
    }
    if (
        modelCode &&
        availableModels.length &&
        !availableModels.some((m) => String(m.modelCode || '').trim() === modelCode)
    ) {
        modelCode = pickDefaultModelCode(sceneCode, agentCode, availableModels, agentOptionsByScene)
    }

    rows[sceneCode] = applyAgentImageParamDefaults(kind, {
        agentCode,
        agentName,
        agentIconUrl,
        modelCode,
        resolution: cur.resolution,
        aspectRatio: cur.aspectRatio,
        source: cur.source,
        availableModels
    })
}

export function ProjectGenConfigModal({
    open,
    projectId,
    episodeId = null,
    onOpenChange,
    onSaved
}: ProjectGenConfigModalProps) {
    const translate = useTranslation()
    const [loading, setLoading] = useState(false)
    const [saving, setSaving] = useState(false)
    const [activeTabIndex, setActiveTabIndex] = useState(0)
    const [rows, setRows] = useState<Record<string, SceneRowDraft>>({})
    const [agentOptionsByScene, setAgentOptionsByScene] = useState<Record<string, AgentOption[]>>({})
    const [applicableSceneCodes, setApplicableSceneCodes] = useState<string[]>([])

    const visibleSceneGroups = useMemo(
        () => buildProjectGenConfigVisibleGroups(applicableSceneCodes),
        [applicableSceneCodes]
    )

    const [agentPickerOpen, setAgentPickerOpen] = useState(false)
    const [pickerSceneCode, setPickerSceneCode] = useState('')
    const [pickerAgents, setPickerAgents] = useState<AgentOption[]>([])
    const [pickerAvailableModels, setPickerAvailableModels] = useState<UserModelListItem[]>([])
    const [pickerInitialModelCode, setPickerInitialModelCode] = useState('')

    const activeGroup = visibleSceneGroups[activeTabIndex] ?? visibleSceneGroups[0]

    function rowValue(sceneCode: string): SceneRowDraft {
        return rows[sceneCode] ?? emptyRow()
    }

    function selectedAgent(sceneCode: string): AgentOption | undefined {
        const r = rowValue(sceneCode)
        const code = String(r.agentCode || '').trim()
        if (!code) return undefined
        return (agentOptionsByScene[sceneCode] ?? []).find((a) => a.id === code)
    }

    function selectedModelItem(sceneCode: string): UserModelListItem | undefined {
        const r = rowValue(sceneCode)
        const code = String(r.modelCode || '').trim()
        if (!code) return undefined
        return r.availableModels.find((m) => String(m.modelCode || '').trim() === code)
    }

    function agentDisplayName(sceneCode: string): string {
        const r = rowValue(sceneCode)
        return r.agentName || r.agentCode || translate('components.steps.project.gen.config.modal.218daf8d')
    }

    function agentDisplayDesc(sceneCode: string): string {
        const agent = selectedAgent(sceneCode)
        if (agent?.desc) return agent.desc
        if (rowValue(sceneCode).agentCode) return translate('components.steps.project.gen.config.modal.de1cb5da')
        return translate('components.steps.project.gen.config.modal.90170887')
    }

    function agentThumbnail(sceneCode: string): string {
        return String(selectedAgent(sceneCode)?.thumbnail || rowValue(sceneCode).agentIconUrl || '').trim()
    }

    function modelDisplayName(sceneCode: string): string {
        const hit = selectedModelItem(sceneCode)
        if (hit?.modelName) return String(hit.modelName)
        const code = rowValue(sceneCode).modelCode
        return code || translate('components.steps.project.gen.config.modal.47eb1006')
    }

    function modelDisplayLogo(sceneCode: string): string {
        return resolveUserModelProviderLogo(selectedModelItem(sceneCode))
    }

    function modelDisplayInitial(sceneCode: string): string {
        const name = selectedModelItem(sceneCode)?.modelName || rowValue(sceneCode).modelCode
        if (!name) return 'M'
        return name.slice(0, 1).toUpperCase()
    }

    function fixedImageSelectionFor(sceneCode: string) {
        const {resolution, aspectRatio} = rowValue(sceneCode)
        return resolveFixedImageSizeSelection(parseModelCapability(selectedModelItem(sceneCode)), {
            quality: resolution,
            aspectRatio
        })
    }

    function resolutionOptionsFor(sceneCode: string) {
        const fixed = fixedImageSelectionFor(sceneCode)
        if (fixed) return fixed.qualityOptions
        const opts = resolveModelSizeOptions(selectedModelItem(sceneCode))
        return opts.map((v) => ({label: v, value: v}))
    }

    function aspectRatioOptionsFor(sceneCode: string) {
        const fixed = fixedImageSelectionFor(sceneCode)
        if (fixed) return fixed.ratioOptions
        const opts = resolveModelAspectRatioOptions(selectedModelItem(sceneCode))
        return opts.map((v) => ({label: v, value: v}))
    }

    async function loadAll() {
        const pid = Number(projectId)
        if (!Number.isFinite(pid) || pid <= 0) {
            message.warning(translate('components.steps.project.gen.config.modal.2064d05d'))
            return
        }

        setLoading(true)
        setActiveTabIndex(0)
        try {
            setAgentOptionsByScene({})
            setRows({})
            setApplicableSceneCodes([])

            clearProjectGenConfigCache(pid)

            const nextAgentOptions: Record<string, AgentOption[]> = {}
            const nextRows: Record<string, SceneRowDraft> = {}

            const eid = Number(episodeId)
            const list = await fetchProjectGenConfigList(pid, {
                force: true,
                ...(Number.isFinite(eid) && eid > 0 ? {episodeId: eid} : {})
            })
            const sceneCodes: string[] = []

            for (const vo of list) {
                const code = resolveProjectGenConfigSceneCode(vo)
                if (!code) continue
                sceneCodes.push(code)
                nextAgentOptions[code] = agentOptionsFromGenConfigVo(vo)
                applyVoToRow(vo, nextRows, nextAgentOptions)
            }

            const scenes = buildProjectGenConfigVisibleGroups(sceneCodes).flatMap((g) => g.scenes)
            for (const scene of scenes) {
                const code = String(scene.sceneCode)
                if (!nextRows[code]) nextRows[code] = emptyRow()
                seedSceneRowDefaults(code, scene.kind, nextRows, nextAgentOptions)
            }

            setAgentOptionsByScene(nextAgentOptions)
            setRows(nextRows)
            setApplicableSceneCodes(sceneCodes)
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(err?.msg || err?.message || translate('components.steps.project.gen.config.modal.26af1bfa'))
        } finally {
            setLoading(false)
        }
    }

    useEffect(() => {
        if (open) void loadAll()
    }, [open, projectId, episodeId])

    function openAgentPicker(sceneCode: string) {
        const agents = agentOptionsByScene[sceneCode] ?? []
        setPickerSceneCode(sceneCode)
        setPickerInitialModelCode(rowValue(sceneCode).modelCode)
        setPickerAgents(agents)
        setPickerAvailableModels([...(rowValue(sceneCode).availableModels ?? [])])
        if (!agents.length) {
            message.warning(translate('components.steps.project.gen.config.modal.849fca95'))
            return
        }
        setAgentPickerOpen(true)
    }

    function sceneKindFor(sceneCode: string): ProjectGenConfigSceneKind {
        const hit = visibleSceneGroups.flatMap((g) => g.scenes).find((s) => String(s.sceneCode) === sceneCode)
        return hit?.kind ?? 'text'
    }

    function onAgentPicked(payload: {agent?: AgentOption; modelCode?: string}) {
        const sceneCode = pickerSceneCode
        if (!sceneCode) return
        const cur = {...rowValue(sceneCode)}
        const agent = payload.agent
        if (agent) {
            cur.agentCode = agent.id
            cur.agentName = agent.name
            cur.agentIconUrl = String(agent.thumbnail || '').trim()
        }
        const pickedModel = String(payload.modelCode || agent?.defaultModelCode || '').trim()
        if (pickedModel) {
            cur.modelCode = pickedModel
        }
        cur.source = 'draft'
        const next = applyImageParamDefaults(sceneKindFor(sceneCode), cur, {
            forceModelDefaults: Boolean(pickedModel)
        })
        setRows((prev) => ({...prev, [sceneCode]: next}))
    }

    function onResolutionChange(sceneCode: string, v: string) {
        const cur = {...rowValue(sceneCode), resolution: String(v || '').trim(), source: 'draft'}
        setRows((prev) => ({...prev, [sceneCode]: cur}))
    }

    function onAspectRatioChange(sceneCode: string, v: string) {
        const current = rowValue(sceneCode)
        const aspectRatio = String(v || '').trim()
        const fixed = resolveFixedImageSizeSelection(parseModelCapability(selectedModelItem(sceneCode)), {
            aspectRatio,
            quality: current.resolution
        })
        setRows((prev) => ({
            ...prev,
            [sceneCode]: {...current, aspectRatio, resolution: fixed?.quality ?? current.resolution, source: 'draft'}
        }))
    }

    async function handleSave() {
        const pid = Number(projectId)
        if (!Number.isFinite(pid) || pid <= 0) {
            message.warning(translate('components.steps.project.gen.config.modal.0866a782'))
            return
        }

        const configs = visibleSceneGroups
            .flatMap((g) => g.scenes)
            .map((scene) => {
                const r = rowValue(String(scene.sceneCode))
                if (!r.agentCode || !r.modelCode) return null
                return {
                    sceneCode: String(scene.sceneCode),
                    agentCode: r.agentCode,
                    modelCode: r.modelCode,
                    ...(scene.kind === 'image' && r.resolution ? {resolution: r.resolution} : {}),
                    ...(scene.kind === 'image' && r.aspectRatio ? {aspectRatio: r.aspectRatio} : {})
                }
            })
            .filter(Boolean) as Array<{
            sceneCode: string
            agentCode: string
            modelCode: string
            resolution?: string
            aspectRatio?: string
        }>

        if (!configs.length) {
            message.warning(translate('components.steps.project.gen.config.modal.6c0a284b'))
            return
        }

        setSaving(true)
        try {
            await saveProjectGenConfigItems(pid, configs)
            const imageCodes: {scene?: string; character?: string; prop?: string} = {}
            for (const item of configs) {
                const code = String(item.modelCode || '').trim()
                if (!code) continue
                if (item.sceneCode === FORM_IMAGE_AGENT_BIZ_CATEGORY.scene) imageCodes.scene = code
                else if (item.sceneCode === FORM_IMAGE_AGENT_BIZ_CATEGORY.character) imageCodes.character = code
                else if (item.sceneCode === FORM_IMAGE_AGENT_BIZ_CATEGORY.prop) imageCodes.prop = code
            }
            if (imageCodes.scene || imageCodes.character || imageCodes.prop) {
                useCreationStore.getState().updateExtractImageModelCodes(imageCodes)
            }
            message.success(translate('components.steps.project.gen.config.modal.70beff6e'))
            onSaved?.()
            onOpenChange(false)
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(err?.msg || err?.message || translate('components.steps.project.gen.config.modal.bf2ff699'))
        } finally {
            setSaving(false)
        }
    }

    function handleCancel() {
        onOpenChange(false)
    }

    return (
        <Modal
            open={open}
            width="58%"
            footer={null}
            centered
            className="project-gen-config-modal"
            wrapClassName="create-flow-modal project-gen-config-modal-wrap"
            destroyOnHidden
            onCancel={handleCancel}
            styles={{
                container: {
                    height: PGC_MODAL_HEIGHT,
                    maxHeight: 'calc(100dvh - 48px)',
                    display: 'flex',
                    flexDirection: 'column',
                    overflow: 'hidden',
                    padding: '20px 24px'
                }
            }}
            title={
                <ModalTitleWatermark
                    title={translate('components.steps.project.gen.config.modal.7d3f99fd')}
                    watermark="CONFIGURATION"
                />
            }
        >
            <div className="pgc-shell">
                <div className="pgc-body">
                    <p className="pgc-desc">{translate('components.steps.project.gen.config.modal.94bd4f19')}</p>
                    {loading ? (
                        <div className="pgc-loading" role="status" aria-live="polite" aria-busy="true">
                            <LoadingOutlined spin className="pgc-loading__icon" />
                            <p className="pgc-loading__text">
                                {translate('components.steps.project.gen.config.modal.78e33dd4')}
                            </p>
                        </div>
                    ) : (
                        <>
                            <div className="header-tabs">
                                <div className="import-tab-bar__inner">
                                    <nav
                                        className="import-tab-inner"
                                        aria-label={translate('components.steps.project.gen.config.modal.4d820cbe')}
                                    >
                                        {visibleSceneGroups.map((group, index) => (
                                            <button
                                                key={group.title}
                                                type="button"
                                                className={`import-tab${activeTabIndex === index ? ' import-tab--active' : ''}`}
                                                onClick={() => setActiveTabIndex(index)}
                                            >
                                                {tabLabel(group.title, translate)}
                                            </button>
                                        ))}
                                    </nav>
                                </div>
                            </div>

                            <div className="pgc-scenes-scroll">
                                <div className="pgc-scenes">
                                    {(activeGroup?.scenes ?? []).map((scene) => (
                                        <section key={String(scene.sceneCode)} className="pgc-scene-panel">
                                            <div className="pgc-scene-label">
                                                {sceneLabelLines(scene.label).map((line, lineIndex) => (
                                                    <span key={lineIndex} className="pgc-scene-label__line">
                                                        {line}
                                                    </span>
                                                ))}
                                            </div>

                                            <div
                                                className={`pgc-scene-config${scene.kind === 'image' ? ' pgc-scene-config--image' : ''}`}
                                            >
                                                <div className="pgc-config-head-row">
                                                    <div className="pgc-config-head">
                                                        <span className="pgc-config-head__text">
                                                            {translate(
                                                                'components.steps.project.gen.config.modal.fed56e9c'
                                                            )}
                                                        </span>
                                                        {(() => {
                                                            const source = configSourceMeta(
                                                                rowValue(String(scene.sceneCode)).source,
                                                                translate
                                                            )
                                                            return (
                                                                <span
                                                                    className={`pgc-config-source ${source.className}`}
                                                                    title={source.title}
                                                                >
                                                                    {source.label}
                                                                </span>
                                                            )
                                                        })()}
                                                        <span className="pgc-config-head__ico" aria-hidden="true">
                                                            <img
                                                                onClick={() => openAgentPicker(String(scene.sceneCode))}
                                                                src={subtractIconUrl}
                                                                alt=""
                                                            />
                                                        </span>
                                                    </div>
                                                    {scene.kind === 'image' ? (
                                                        <>
                                                            <div className="pgc-config-head pgc-config-head--param">
                                                                <span className="pgc-config-head__text">
                                                                    {translate(
                                                                        'components.steps.project.gen.config.modal.fc11012b'
                                                                    )}
                                                                </span>
                                                            </div>
                                                            <div className="pgc-config-head pgc-config-head--param">
                                                                <span className="pgc-config-head__text">
                                                                    {translate(
                                                                        'components.steps.project.gen.config.modal.e0b9174a'
                                                                    )}
                                                                </span>
                                                            </div>
                                                        </>
                                                    ) : null}
                                                </div>

                                                <div className="pgc-config-row">
                                                    <button
                                                        type="button"
                                                        className="pgc-agent-model-card"
                                                        onClick={() => openAgentPicker(String(scene.sceneCode))}
                                                    >
                                                        <div className="pgc-agent-model-card__agent">
                                                            <div className="pgc-agent-model-card__avatar">
                                                                {agentThumbnail(String(scene.sceneCode)) ? (
                                                                    <ShimmerImage
                                                                        src={agentThumbnail(String(scene.sceneCode))}
                                                                        alt={agentDisplayName(String(scene.sceneCode))}
                                                                        imgClass="pgc-agent-model-card__avatar-img"
                                                                        wrapperClass="pgc-agent-model-card__avatar-shimmer"
                                                                        objectFit="cover"
                                                                        revealDirection="fade"
                                                                        minShimmerMs={280}
                                                                    />
                                                                ) : (
                                                                    <AppstoreOutlined className="pgc-agent-model-card__avatar-ico" />
                                                                )}
                                                            </div>
                                                            <div className="pgc-agent-model-card__info">
                                                                <div className="pgc-agent-model-card__name">
                                                                    {agentDisplayName(String(scene.sceneCode))}
                                                                </div>
                                                                <div className="pgc-agent-model-card__desc">
                                                                    {agentDisplayDesc(String(scene.sceneCode))}
                                                                </div>
                                                            </div>
                                                        </div>

                                                        <span className="pgc-agent-model-card__sep" aria-hidden="true">
                                                            /
                                                        </span>

                                                        <div className="pgc-agent-model-card__model">
                                                            <div className="pgc-agent-model-card__avatar pgc-agent-model-card__avatar--model">
                                                                {modelDisplayLogo(String(scene.sceneCode)) ? (
                                                                    <img
                                                                        src={modelDisplayLogo(String(scene.sceneCode))}
                                                                        alt={modelDisplayName(String(scene.sceneCode))}
                                                                        className="pgc-agent-model-card__avatar-img"
                                                                    />
                                                                ) : (
                                                                    <span>
                                                                        {modelDisplayInitial(String(scene.sceneCode))}
                                                                    </span>
                                                                )}
                                                            </div>
                                                            <div className="pgc-agent-model-card__info">
                                                                <div className="pgc-agent-model-card__model-name-row">
                                                                    <div className="pgc-agent-model-card__name">
                                                                        {modelDisplayName(String(scene.sceneCode))}
                                                                    </div>
                                                                    {shouldShowModelFreeBadge(
                                                                        selectedModelItem(String(scene.sceneCode)) || {}
                                                                    ) ? (
                                                                        <ModelFreeBadge />
                                                                    ) : null}
                                                                </div>
                                                            </div>
                                                        </div>
                                                    </button>

                                                    {scene.kind === 'image' ? (
                                                        <>
                                                            <div className="pgc-param-field">
                                                                <Select
                                                                    className="pgc-select pgc-select--param"
                                                                    value={
                                                                        rowValue(String(scene.sceneCode)).resolution ||
                                                                        undefined
                                                                    }
                                                                    placeholder={translate(
                                                                        'components.steps.project.gen.config.modal.fc11012b'
                                                                    )}
                                                                    options={resolutionOptionsFor(
                                                                        String(scene.sceneCode)
                                                                    )}
                                                                    disabled={
                                                                        !resolutionOptionsFor(String(scene.sceneCode))
                                                                            .length
                                                                    }
                                                                    classNames={{popup: {root: 'pgc-select-popup'}}}
                                                                    onChange={(v) =>
                                                                        onResolutionChange(
                                                                            String(scene.sceneCode),
                                                                            String(v ?? '')
                                                                        )
                                                                    }
                                                                />
                                                            </div>
                                                            <div className="pgc-param-field">
                                                                <Select
                                                                    className="pgc-select pgc-select--param"
                                                                    value={
                                                                        rowValue(String(scene.sceneCode)).aspectRatio ||
                                                                        undefined
                                                                    }
                                                                    placeholder={translate(
                                                                        'components.steps.project.gen.config.modal.e0b9174a'
                                                                    )}
                                                                    options={aspectRatioOptionsFor(
                                                                        String(scene.sceneCode)
                                                                    )}
                                                                    disabled={
                                                                        !aspectRatioOptionsFor(String(scene.sceneCode))
                                                                            .length
                                                                    }
                                                                    classNames={{popup: {root: 'pgc-select-popup'}}}
                                                                    onChange={(v) =>
                                                                        onAspectRatioChange(
                                                                            String(scene.sceneCode),
                                                                            String(v ?? '')
                                                                        )
                                                                    }
                                                                />
                                                            </div>
                                                        </>
                                                    ) : null}
                                                </div>
                                            </div>
                                        </section>
                                    ))}
                                </div>
                                <p className="pgc-fallback-note">
                                    {translate('components.steps.project.gen.config.modal.773692a1')}
                                </p>
                            </div>
                        </>
                    )}
                </div>

                <div className="pgc-footer">
                    <Button size="large" className="pgc-btn-cancel" disabled={loading} onClick={handleCancel}>
                        <div className="text-gradient">
                            {translate('components.steps.project.gen.config.modal.000894d0')}
                        </div>
                    </Button>
                    <Button
                        type="primary"
                        size="large"
                        className="pgc-btn-save"
                        loading={saving}
                        disabled={loading}
                        onClick={handleSave}
                    >
                        {translate('components.steps.project.gen.config.modal.276b46df')}
                    </Button>
                </div>
            </div>

            <AgentPickerModal
                open={agentPickerOpen}
                onOpenChange={setAgentPickerOpen}
                agents={pickerAgents}
                models={pickerAvailableModels}
                initialModelCode={pickerInitialModelCode}
                onSelect={onAgentPicked}
            />
        </Modal>
    )
}

export default ProjectGenConfigModal
