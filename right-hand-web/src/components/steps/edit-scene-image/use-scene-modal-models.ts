'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useRef} from 'react'
import type {ModelOption} from '@/components/steps/model-select-dropdown'
import {useModelList} from '@/hooks/use-model-list'
import {useModelGenerateSettings} from '@/hooks/use-model-generate-settings'
import {mapUserModelListItemToModelOption} from '@/utils/user-model-option'
import {AI_MODEL_FUNC_CODE} from '@/utils/ai-model-func-codes'
import {
    fetchAgentDefaultModelCodes,
    FORM_IMAGE_AGENT_BIZ_CATEGORY,
    getAgentDefaultModelCacheKey,
    IMAGE_MULTI_VIEW_AGENT_BIZ_CATEGORY,
    IMAGE_MULTI_VIEW_AGENT_CODE,
    resolvePreferredModelIdFromAgentCodes,
    resolveSelectedModelOption
} from '@/utils/extract-agent-biz'
import {modelsFromListByFuncGroups, uniqueTrimmedCodes} from '@/utils/model-list-by-func-batch'
import {buildAgentListScopeParams} from '@/utils/create-flow-project-context'
import {userModelListByFuncCodes} from '@/utils/business-api'
import type {UserModelListItem} from '@/types/business-api'
import type {SelectOption} from '@/utils/model-capability'
import {findModelByReference} from '@/utils/model-reference'
import type {EditSceneImageModalCtx} from './types'
import {type Mirrored, useMirrored} from './use-mirrored'

export interface SceneModalGenerationSettings {
    model: string
    aspectRatio: string
    count: number
    quality: string
}

export interface SceneModalModelsApi {
    dialogueSettings: Mirrored<SceneModalGenerationSettings>
    resolveDialogueOutputSettings: () => Pick<SceneModalGenerationSettings, 'aspectRatio' | 'quality' | 'count'>
    multiViewSettings: Mirrored<{model: string}>
    dialogueModelDropdownExpanded: Mirrored<boolean>
    multiViewModelDropdownExpanded: Mirrored<boolean>
    dialogueModelOptions: ModelOption[]
    multiViewModelOptions: ModelOption[]
    upscaleModelPool: Mirrored<UserModelListItem[]>
    initImageModelOptions: () => Promise<void>
    selectedDialogueModel: () => ModelOption
    selectedDialogueRawModel: () => UserModelListItem | null
    multiViewSelectedModel: () => ModelOption
    dialogueAspectRatioSelectOptions: SelectOption<string>[]
    updateDialogueDimensions: (patch: {aspectRatio?: string; quality?: string}) => void
    dialogueCountSelectOptions: SelectOption<number>[]
    dialogueQualitySelectOptions: SelectOption<string>[]
    handleSelectDialogueModel: (model: ModelOption) => void
    handleSelectMultiViewModel: (model: ModelOption) => void
}

const fallbackModelOptions: ModelOption[] = []

const fallbackMultiViewModelOptions: ModelOption[] = [
    {
        id: 'wan2.7-image',
        name: 'components.steps.edit.scene.image.use.scene.modal.models.71937000',
        iconBg: 'var(--ant-blue-5)',
        desc: 'components.steps.edit.scene.image.use.scene.modal.models.218f200a',
        prices: []
    }
]

const mapSceneModalModelItem = (item: Parameters<typeof mapUserModelListItemToModelOption>[0]): ModelOption =>
    mapUserModelListItemToModelOption(item, {iconBg: 'var(--ant-green-5)'})

export function useSceneModalModels(ctx: EditSceneImageModalCtx): SceneModalModelsApi {
    const translate = useTranslation()
    const localizeOption = (option: ModelOption): ModelOption => {
        if (!option.name.startsWith('components.')) return option
        return {
            ...option,
            name: translate(option.name),
            ...(option.desc?.startsWith('components.') ? {desc: translate(option.desc)} : {})
        }
    }
    const modelLoadVersion = useRef(0)
    const dialogueSettings = useMirrored<SceneModalGenerationSettings>({
        model: '',
        aspectRatio: '16:9',
        count: 1,
        quality: '2k'
    })

    const dialogueModelDropdownExpanded = useMirrored(false)

    const {
        modelList: dialogueModelOptions,
        setModelList: setDialogueModelOptions,
        getModelList: getDialogueModelOptions,
        setRawModelList: setDialogueRawModelList,
        getRawModelList: getDialogueRawModelList
    } = useModelList<ModelOption>({
        funcCode: AI_MODEL_FUNC_CODE.IMAGE_EDIT,
        modelType: 'image',
        fallback: fallbackModelOptions,
        mapItem: mapSceneModalModelItem,
        onError: (e) => {
            const err = e as {msg?: string; message?: string}
            message.warning(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.edit.scene.image.use.scene.modal.models.0d176fc5')
            )
        }
    })

    const {
        modelList: multiViewModelOptions,
        setModelList: setMultiViewModelOptions,
        getModelList: getMultiViewModelOptions
    } = useModelList<ModelOption>({
        funcCode: AI_MODEL_FUNC_CODE.IMAGE_MULTI_VIEW,
        modelType: 'image',
        fallback: fallbackMultiViewModelOptions,
        mapItem: (item) => mapUserModelListItemToModelOption(item, {iconBg: 'var(--ant-blue-5)'}),
        onError: (e) => {
            const err = e as {msg?: string; message?: string}
            message.warning(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.edit.scene.image.use.scene.modal.models.066b6447')
            )
        }
    })

    const multiViewSettings = useMirrored<{model: string}>({model: ''})
    const multiViewModelDropdownExpanded = useMirrored(false)

    const upscaleModelPool = useMirrored<UserModelListItem[]>([])

    function applySceneModalDialogueModelPool(groups: Awaited<ReturnType<typeof userModelListByFuncCodes>>) {
        const list = modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_EDIT)
        if (list.length > 0) {
            setDialogueRawModelList(list)
            setDialogueModelOptions(list.map(mapSceneModalModelItem))
            return true
        }
        return false
    }

    function applySceneModalMultiViewModelPool(groups: Awaited<ReturnType<typeof userModelListByFuncCodes>>) {
        const list = modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_MULTI_VIEW)
        if (list.length > 0) {
            setMultiViewModelOptions(
                list.map((item) => mapUserModelListItemToModelOption(item, {iconBg: 'var(--ant-blue-5)'}))
            )
            return true
        }
        return false
    }

    async function initImageModelOptions() {
        const version = ++modelLoadVersion.current
        const assetType = ctx.resolveSceneModalAssetType()
        const agentCode = String(ctx.store().extractAgents[assetType]?.id || '').trim()
        const formImageBiz = FORM_IMAGE_AGENT_BIZ_CATEGORY[assetType]
        const funcCodes = uniqueTrimmedCodes([
            AI_MODEL_FUNC_CODE.IMAGE_EDIT,
            AI_MODEL_FUNC_CODE.IMAGE_MULTI_VIEW,
            AI_MODEL_FUNC_CODE.IMAGE_UPSCALE
        ])
        const listScope = buildAgentListScopeParams(ctx.store())
        const agentPayloads = [
            {bizCategoryCode: formImageBiz, agentCode, ...listScope},
            {
                bizCategoryCode: IMAGE_MULTI_VIEW_AGENT_BIZ_CATEGORY,
                agentCode: IMAGE_MULTI_VIEW_AGENT_CODE,
                ...listScope
            }
        ]

        const [agentResult, modelResult] = await Promise.allSettled([
            fetchAgentDefaultModelCodes(agentPayloads),
            userModelListByFuncCodes(funcCodes, listScope)
        ])
        if (
            version !== modelLoadVersion.current ||
            !ctx.props().open ||
            JSON.stringify(buildAgentListScopeParams(ctx.store())) !== JSON.stringify(listScope) ||
            ctx.resolveSceneModalAssetType() !== assetType
        )
            return
        if (modelResult.status === 'rejected') {
            message.warning(translate('components.steps.edit.scene.image.use.scene.modal.models.30415753'))
            return
        }
        const modelGroups = modelResult.value
        const agentCodes = agentResult.status === 'fulfilled' ? agentResult.value : {}

        if (!applySceneModalDialogueModelPool(modelGroups)) {
            setDialogueRawModelList([])
            setDialogueModelOptions([])
        }
        if (!applySceneModalMultiViewModelPool(modelGroups)) {
            setMultiViewModelOptions([])
        }

        upscaleModelPool.set(modelsFromListByFuncGroups(modelGroups, AI_MODEL_FUNC_CODE.IMAGE_UPSCALE))

        const agentDefaultModelCode = agentCodes[getAgentDefaultModelCacheKey(formImageBiz, agentCode, listScope)] || ''
        const multiViewAgentDefault =
            agentCodes[
                getAgentDefaultModelCacheKey(
                    IMAGE_MULTI_VIEW_AGENT_BIZ_CATEGORY,
                    IMAGE_MULTI_VIEW_AGENT_CODE,
                    listScope
                )
            ] || ''

        dialogueSettings.set({
            ...dialogueSettings.get(),
            model: resolvePreferredModelIdFromAgentCodes(getDialogueModelOptions(), {
                savedId: dialogueSettings.get().model,
                agentDefaultCodes: [
                    modelGroups.find((group) => group.funcCode === AI_MODEL_FUNC_CODE.IMAGE_EDIT)?.defaultModelCode,
                    agentDefaultModelCode
                ]
            })
        })
        syncDialogueSettingsToModel()
        multiViewSettings.set({
            model: resolvePreferredModelIdFromAgentCodes(getMultiViewModelOptions(), {
                savedId: multiViewSettings.get().model,
                agentDefaultCodes: [
                    modelGroups.find((group) => group.funcCode === AI_MODEL_FUNC_CODE.IMAGE_MULTI_VIEW)
                        ?.defaultModelCode,
                    multiViewAgentDefault
                ]
            })
        })
    }

    const selectedDialogueModel = (): ModelOption =>
        resolveSelectedModelOption(getDialogueModelOptions(), dialogueSettings.get().model)

    const selectedDialogueRawModel = (): UserModelListItem | null =>
        findModelByReference(getDialogueRawModelList(), dialogueSettings.get().model)

    const {
        aspectRatioSelectOptions: dialogueAspectRatioSelectOptions,
        countSelectOptions: dialogueCountSelectOptionsRaw,
        qualitySelectOptions: dialogueQualitySelectOptions,
        resolveGenerationSettings: resolveDialogueOutputSettings,
        syncSettingsToModel: syncDialogueSettingsToModel
    } = useModelGenerateSettings({
        getSelectedModel: selectedDialogueModel,
        getRawModelList: getDialogueRawModelList,
        getGenerationSettings: () => {
            const s = dialogueSettings.get()
            return {aspectRatio: s.aspectRatio, count: s.count, quality: s.quality}
        },
        setGenerationSettings: (v) => {
            dialogueSettings.set({
                ...dialogueSettings.get(),
                aspectRatio: v.aspectRatio,
                count: v.count,
                quality: v.quality
            })
        },
        include3k: true
    })

    const dialogueCountSelectOptions = (() => {
        const capped = dialogueCountSelectOptionsRaw.filter((o) => o.value >= 1 && o.value <= 4)
        if (capped.length) return capped
        return [
            {value: 1, label: translate('components.steps.edit.scene.image.use.scene.modal.models.c4730794')},
            {value: 2, label: translate('components.steps.edit.scene.image.use.scene.modal.models.70480096')},
            {value: 3, label: translate('components.steps.edit.scene.image.use.scene.modal.models.a9f36f31')},
            {value: 4, label: translate('components.steps.edit.scene.image.use.scene.modal.models.394b8267')}
        ]
    })()

    const handleSelectDialogueModel = (model: ModelOption) => {
        dialogueSettings.set({...dialogueSettings.get(), model: model.id})
        dialogueModelDropdownExpanded.set(false)
        syncDialogueSettingsToModel()
    }

    const handleSelectMultiViewModel = (model: ModelOption) => {
        multiViewSettings.set({model: model.id})
        multiViewModelDropdownExpanded.set(false)
    }

    const multiViewSelectedModel = (): ModelOption =>
        localizeOption(resolveSelectedModelOption(getMultiViewModelOptions(), multiViewSettings.get().model))

    return {
        dialogueSettings,
        resolveDialogueOutputSettings,
        multiViewSettings,
        dialogueModelDropdownExpanded,
        multiViewModelDropdownExpanded,
        dialogueModelOptions: dialogueModelOptions.map(localizeOption),
        multiViewModelOptions: multiViewModelOptions.map(localizeOption),
        upscaleModelPool,
        initImageModelOptions,
        selectedDialogueModel: () => localizeOption(selectedDialogueModel()),
        selectedDialogueRawModel,
        multiViewSelectedModel,
        updateDialogueDimensions: syncDialogueSettingsToModel,
        dialogueAspectRatioSelectOptions,
        dialogueCountSelectOptions,
        dialogueQualitySelectOptions,
        handleSelectDialogueModel,
        handleSelectMultiViewModel
    }
}
