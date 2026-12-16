'use client'

import {useTranslation} from '@/locales'
import {type RefObject, useEffect, useRef, useState} from 'react'
import {message} from 'antd'
import type {ModelOption} from '@/types/model-agent-options'
import {agentList, userModelList, userModelListByFuncCodes} from '@/utils/business-api'
import {modelsFromListByFuncGroups, pickFirstNonEmptyModelPool} from '@/utils/model-list-by-func-batch'
import {waitForCreationStoreHydrated} from '@/hooks/use-creation-store-hydration'
import {useCreationStore} from '@/stores/canvas/creation'
import {buildAgentListScopeParams} from '@/utils/create-flow-project-context'
import {
    agentOptionsFromGroup,
    fetchAgentDefaultModelCode,
    resolveAgentModelCodeInGroup,
    resolvePreferredModelId,
    resolvePreferredModelIdFromAgentCodes,
    resolveSelectedModelOption,
    STORYBOARD_IMAGE_AGENT_BIZ_CATEGORY
} from '@/utils/extract-agent-biz'
import {getProjectGenConfigBySceneCode, STORYBOARD_GEN_CONFIG_SCENE_CODES} from '@/utils/project-gen-config'
import {
    resolveBatchStoryboardVideoAgentBizCategories,
    resolveBatchStoryboardVideoModelFuncCodes,
    shouldPassStoryboardVideoDuration
} from '@/utils/creation-mode-ui-rules'
import {useVideoModelGenerateSettings} from '@/hooks/use-video-model-generate-settings'
import {mapUserModelListItemToModelOption} from '@/utils/user-model-option'
import {pickMatchedOption} from '@/utils/model-capability'
import type {UserModelListItem} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'

const mapVideoModelOption = (item: UserModelListItem): ModelOption =>
    mapUserModelListItemToModelOption(item, {iconBg: 'var(--ant-blue-5)'})

function liveProjectCreationMode(): string {
    return useCreationStore.getState().formData.globalSetting?.creationMode || 'i2v'
}

function modelListScope() {
    return buildAgentListScopeParams(useCreationStore.getState())
}

export function useBatchStoryboardModels(options: {
    projectCreationMode: string
    routeRef: RefObject<RouteLikeLocation>
}) {
    const translate = useTranslation()
    const {projectCreationMode, routeRef} = options

    const videoModelLoadGenRef = useRef(0)

    const [agent, setAgent] = useState('')
    const agentRef = useRef('')
    const [model, setModel] = useState('')
    const [agentOptions, setAgentOptions] = useState<Array<{label: string; value: string}>>([])
    const [modelOptions, setModelOptionsState] = useState<Array<{label: string; value: string}>>([])
    const modelOptionsRef = useRef<Array<{label: string; value: string}>>([])
    const [agentsLoading, setAgentsLoading] = useState(false)
    const [videoModel, setVideoModelState] = useState('')
    const videoModelRef = useRef('')
    const [videoModelOptions, setVideoModelOptionsState] = useState<ModelOption[]>([])
    const videoModelOptionsRef = useRef<ModelOption[]>([])
    const [videoRawModelList, setVideoRawModelListState] = useState<UserModelListItem[]>([])
    const videoRawModelListRef = useRef<UserModelListItem[]>([])
    const [videoModelsLoading, setVideoModelsLoading] = useState(false)
    const [videoModelDropdownExpanded, setVideoModelDropdownExpanded] = useState(false)
    const [videoQuality, setVideoQualityState] = useState('1080p')
    const videoQualityRef = useRef('1080p')
    const [videoDuration, setVideoDurationState] = useState('5')
    const videoDurationRef = useRef('5')
    const projectAspectRatio = useCreationStore((state) => state.formData.globalSetting?.aspectRatio || '16:9')
    const [videoAspectRatio, setVideoAspectRatio] = useState<string>(projectAspectRatio)
    const [videoCount, setVideoCount] = useState(1)
    const [videoAudio, setVideoAudioState] = useState('with_audio')
    const videoAudioRef = useRef('with_audio')

    const setVideoQuality = (v: string) => {
        videoQualityRef.current = v
        setVideoQualityState(v)
    }
    const setVideoDuration = (v: string) => {
        videoDurationRef.current = v
        setVideoDurationState(v)
    }
    const setVideoAudio = (v: string) => {
        videoAudioRef.current = v
        setVideoAudioState(v)
    }

    const setVideoModel = (v: string) => {
        videoModelRef.current = v
        setVideoModelState(v)
    }
    const setModelOptions = (list: Array<{label: string; value: string}>) => {
        modelOptionsRef.current = list
        setModelOptionsState(list)
    }
    const setVideoModelOptions = (list: ModelOption[]) => {
        videoModelOptionsRef.current = list
        setVideoModelOptionsState(list)
    }
    const setVideoRawModelList = (list: UserModelListItem[]) => {
        videoRawModelListRef.current = list
        setVideoRawModelListState(list)
    }

    const selectedVideoModel = resolveSelectedModelOption(videoModelOptions, videoModel)

    const {
        capabilitySnapshot,
        qualitySelectOptions: videoQualityOptions,
        durationSelectOptions: videoDurationOptions,
        audioSelectOptions: videoAudioOptions,
        supportsDuration: modelSupportsDuration,
        supportsAudio: videoConfigShowAudio,
        syncSettingsToModel: syncVideoSettingsToModel
    } = useVideoModelGenerateSettings({
        selectedModelCode: videoModel,
        rawModelList: videoRawModelList,
        generationSettings: {
            aspectRatio: videoAspectRatio,
            count: videoCount,
            quality: videoQuality,
            duration: videoDuration,
            audio: videoAudio
        },
        onGenerationSettingsChange: (v) => {
            setVideoAspectRatio(v.aspectRatio)
            setVideoCount(v.count)
            setVideoQuality(v.quality)
            setVideoDuration(v.duration)
            setVideoAudio(v.audio)
        }
    })

    const videoConfigShowDuration = shouldPassStoryboardVideoDuration(projectCreationMode) && modelSupportsDuration

    function handleSelectVideoModel(option: ModelOption) {
        setVideoModel(option.id)
        setVideoModelDropdownExpanded(false)
        syncVideoSettingsToModel({selectedModelCode: option.id})
    }

    const audioWatchFirstRunRef = useRef(true)
    useEffect(() => {
        if (audioWatchFirstRunRef.current) {
            audioWatchFirstRunRef.current = false
            return
        }
        if (!videoConfigShowAudio) {
            setVideoAudio('silent')
            return
        }
        const saved = useCreationStore.getState().storyboardVideoGenerateSettings.soundEffects
        if (saved === 'with-sound') setVideoAudio('with_audio')
        else if (saved === 'none') setVideoAudio('silent')
        else setVideoAudio('with_audio')
    }, [videoConfigShowAudio])

    const videoModelWatchFirstRunRef = useRef(true)
    useEffect(() => {
        if (videoModelWatchFirstRunRef.current) {
            videoModelWatchFirstRunRef.current = false
            return
        }
        syncVideoSettingsToModel()
    }, [videoModel])

    async function loadImageAgents() {
        setAgentsLoading(true)
        try {
            const bizCategoryCode = STORYBOARD_IMAGE_AGENT_BIZ_CATEGORY
            const groups = await agentList({
                bizCategoryCodes: [bizCategoryCode],
                ...modelListScope()
            })
            const opts = agentOptionsFromGroup(groups, bizCategoryCode)
            setAgentOptions(opts.map((o) => ({label: o.name, value: o.id})))

            const projectId = Number(useCreationStore.getState().currentProjectId)
            let defaultAgent = ''
            if (Number.isFinite(projectId) && projectId > 0) {
                try {
                    const cfg = await getProjectGenConfigBySceneCode(projectId, STORYBOARD_GEN_CONFIG_SCENE_CODES.image)
                    defaultAgent = String(cfg?.agentCode || '').trim()
                } catch {}
            }
            const nextAgent = defaultAgent && opts.some((o) => o.id === defaultAgent) ? defaultAgent : ''
            agentRef.current = nextAgent
            setAgent(nextAgent)
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.batch.generate.storyboard.use.batch.storyboard.models.b84604b6')
            )
            setAgentOptions([])
            agentRef.current = ''
            setAgent('')
        } finally {
            setAgentsLoading(false)
        }
    }

    async function loadImageModelOptions() {
        const bizCategoryCode = STORYBOARD_IMAGE_AGENT_BIZ_CATEGORY
        let list: UserModelListItem[] = []
        try {
            const groups = await userModelListByFuncCodes([bizCategoryCode], modelListScope())
            list = modelsFromListByFuncGroups(groups, bizCategoryCode)
        } catch {
            list = []
        }
        if (!list.length) {
            try {
                list = await userModelList({modelType: 'image'})
            } catch {
                list = []
            }
        }
        setModelOptions(
            list.map((item) => ({
                label:
                    item.modelName ||
                    item.modelCode ||
                    translate('components.steps.batch.generate.storyboard.use.batch.storyboard.models.8e2fa3fb'),
                value: String(item.modelCode || item.id)
            }))
        )
    }

    async function initImageModelSelection() {
        await loadImageModelOptions()
        const projectId = Number(useCreationStore.getState().currentProjectId)
        let cfgModel = ''
        if (Number.isFinite(projectId) && projectId > 0) {
            try {
                const cfg = await getProjectGenConfigBySceneCode(projectId, STORYBOARD_GEN_CONFIG_SCENE_CODES.image)
                cfgModel = String(cfg?.modelCode || '').trim()
            } catch {}
        }
        const scope = modelListScope()
        const agentDefaultModelCode = await fetchAgentDefaultModelCode({
            bizCategoryCode: STORYBOARD_IMAGE_AGENT_BIZ_CATEGORY,
            agentCode: agentRef.current,
            ...scope
        })
        const optionIds = modelOptionsRef.current.map((x) => ({id: x.value}))
        setModel(
            resolvePreferredModelId(optionIds, {
                savedId: cfgModel,
                agentDefaultCode: agentDefaultModelCode
            })
        )
    }

    async function loadVideoModelOptions() {
        if (typeof window === 'undefined') return
        const gen = ++videoModelLoadGenRef.current
        setVideoModelsLoading(true)
        try {
            await waitForCreationStoreHydrated(useCreationStore.getState(), routeRef.current)
            if (gen !== videoModelLoadGenRef.current) return

            const funcCodes = resolveBatchStoryboardVideoModelFuncCodes(liveProjectCreationMode())
            let list: UserModelListItem[] = []
            if (funcCodes.length) {
                try {
                    const groups = await userModelListByFuncCodes(funcCodes, modelListScope())
                    if (gen !== videoModelLoadGenRef.current) return
                    list = pickFirstNonEmptyModelPool(groups, funcCodes)
                } catch {
                    list = []
                }
            }
            if (!list.length) {
                try {
                    list = await userModelList({modelType: 'video'})
                    if (gen !== videoModelLoadGenRef.current) return
                } catch {
                    list = []
                }
            }
            setVideoRawModelList(list)
            setVideoModelOptions(list.map(mapVideoModelOption))
        } catch (e: unknown) {
            if (gen !== videoModelLoadGenRef.current) return
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.batch.generate.storyboard.use.batch.storyboard.models.802cbecf')
            )
            setVideoRawModelList([])
            setVideoModelOptions([])
        } finally {
            if (gen === videoModelLoadGenRef.current) {
                setVideoModelsLoading(false)
            }
        }
    }

    async function initVideoModelSelection() {
        await loadVideoModelOptions()
        const saved = useCreationStore.getState().storyboardVideoGenerateSettings
        let nextQuality = ''
        if (saved.resolution) {
            nextQuality = String(saved.resolution).toLowerCase()
            setVideoQuality(nextQuality)
        }
        let nextDuration = ''
        const savedDuration = Number(saved.durationSeconds)
        if (Number.isFinite(savedDuration) && savedDuration > 0) {
            nextDuration = String(Math.floor(savedDuration))
            setVideoDuration(nextDuration)
        }
        let nextAudio = 'with_audio'
        if (saved.soundEffects === 'with-sound') nextAudio = 'with_audio'
        else if (saved.soundEffects === 'none') nextAudio = 'silent'
        else nextAudio = 'with_audio'
        setVideoAudio(nextAudio)
        if (!nextQuality) nextQuality = videoQualityRef.current
        if (!nextDuration) nextDuration = videoDurationRef.current

        const agentBizCodes = resolveBatchStoryboardVideoAgentBizCategories(liveProjectCreationMode())
        let agentDefaultCodes: string[] = []
        if (agentBizCodes.length) {
            try {
                const groups = await agentList({
                    bizCategoryCodes: agentBizCodes,
                    ...modelListScope()
                })
                agentDefaultCodes = agentBizCodes
                    .map((biz) => resolveAgentModelCodeInGroup(groups, biz))
                    .filter(Boolean)
            } catch {
                agentDefaultCodes = []
            }
        }

        const preferred =
            resolvePreferredModelIdFromAgentCodes(videoModelOptionsRef.current, {
                savedId: String(saved.videoModel || '').trim(),
                agentDefaultCodes
            }) ||
            videoModelOptionsRef.current[0]?.id ||
            ''
        setVideoModel(preferred)
        syncVideoSettingsToModel({
            selectedModelCode: preferred,
            rawModelList: videoRawModelListRef.current,
            settings: {
                aspectRatio: useCreationStore.getState().formData.globalSetting?.aspectRatio || '16:9',
                count: videoCount,
                quality: nextQuality,
                duration: nextDuration,
                audio: nextAudio
            }
        })
    }

    function invalidateVideoModelLoad() {
        videoModelLoadGenRef.current++
    }

    return {
        agent,
        setAgent,
        model,
        agentOptions,
        modelOptions,
        agentsLoading,
        loadImageAgents,
        initImageModelSelection,
        videoModel,
        projectAspectRatio,
        videoAspectRatio: pickMatchedOption(
            projectAspectRatio,
            capabilitySnapshot.aspectRatioOptions,
            capabilitySnapshot.defaultAspectRatio
        ),
        videoModelOptions,
        videoModelsLoading,
        videoModelDropdownExpanded,
        setVideoModelDropdownExpanded,
        videoQuality,
        setVideoQuality,
        videoDuration,
        setVideoDuration,
        videoAudio,
        setVideoAudio,
        videoQualityOptions,
        videoDurationOptions,
        videoAudioOptions,
        videoConfigShowAudio,
        videoConfigShowDuration,
        selectedVideoModel,
        handleSelectVideoModel,
        initVideoModelSelection,
        invalidateVideoModelLoad
    }
}
