import {translate as translateGlobal, useTranslation} from '@/locales'
import {message} from 'antd'
import {useRouter} from 'next/navigation'
import {create} from 'zustand'
import {useCreationStore} from '@/stores/canvas/creation'
import type {GlobalSettingData} from '@/types/creation'
import {CREATE_FIRST_STEP_DEFAULTS} from '@/utils/create-first-step-defaults'
import {
    CREATE_SERIES_EPISODE_LIST_PATH,
    CREATE_SERIES_SCRIPT_UPLOAD_PATH,
    creationStepToRoutePath
} from '@/utils/create-flow-routes'
import {type HomeScreenplayInput, storeHomeScreenplayRequest} from '@/utils/home-composer-screenplay'
import {creationStepAdvance, userScriptSave, userScriptSplitConfirm, userScriptSplitPreview} from '@/utils/business-api'
import {apiErrorMessage} from '@/utils/api-error'
import {createStudioFlowProject, StudioFlowProjectValidationError} from '@/utils/studio/flow-project-create'

interface HomeShellCreateModalState {
    showCreateFirstStepModal: boolean
    createConfirmLoading: boolean
    syncProjectTypeFromParent: boolean
    hideProjectType: boolean
    postCreateDestination: 'steps' | 'choose'
    creationTitleDraft: string
    creationProjectTypeDraft: 'movie' | 'series'
    creationGlobalSettingDraft: GlobalSettingData
}

function cloneStoreGlobalSetting(): GlobalSettingData {
    return JSON.parse(JSON.stringify(useCreationStore.getState().formData.globalSetting)) as GlobalSettingData
}

const useHomeShellCreateModalStore = create<HomeShellCreateModalState>(() => {
    const translate = useTranslation()
    return {
        showCreateFirstStepModal: false,
        createConfirmLoading: false,
        syncProjectTypeFromParent: false,
        hideProjectType: false,
        postCreateDestination: 'steps',
        creationTitleDraft: translate('components.supporting.hooks.use.home.shell.create.modal.9a5f9082'),
        creationProjectTypeDraft: 'series',
        creationGlobalSettingDraft: cloneStoreGlobalSetting()
    }
})

function setShowCreateFirstStepModal(open: boolean) {
    useHomeShellCreateModalStore.setState({showCreateFirstStepModal: open})
}

function setCreationTitleDraft(title: string) {
    useHomeShellCreateModalStore.setState({creationTitleDraft: title})
}

function setCreationProjectTypeDraft(type: 'movie' | 'series') {
    useHomeShellCreateModalStore.setState({creationProjectTypeDraft: type})
}

function syncCreateDraftFromStore() {
    useHomeShellCreateModalStore.setState({
        creationTitleDraft:
            useCreationStore.getState().workTitle ||
            translateGlobal('components.supporting.hooks.use.home.shell.create.modal.9a5f9082'),
        creationGlobalSettingDraft: cloneStoreGlobalSetting(),
        creationProjectTypeDraft: CREATE_FIRST_STEP_DEFAULTS.projectType
    })
}

function updateGlobalSettingDraft(value: GlobalSettingData) {
    useHomeShellCreateModalStore.setState({creationGlobalSettingDraft: value})
}

function patchGlobalSettingDraftStyle(
    patch: Pick<GlobalSettingData, 'selectedStyle' | 'myStyles' | 'style' | 'styleSelectionTouched' | 'styleLocked'>
) {
    const draft = useHomeShellCreateModalStore.getState().creationGlobalSettingDraft
    useHomeShellCreateModalStore.setState({
        creationGlobalSettingDraft: {
            ...draft,
            selectedStyle: patch.selectedStyle,
            myStyles: patch.myStyles,
            style: patch.style,
            styleSelectionTouched: patch.styleSelectionTouched,
            styleLocked: patch.styleLocked
        }
    })
}

function updateGlobalSettingDraftField<K extends keyof GlobalSettingData>(key: K, value: GlobalSettingData[K]) {
    const draft = useHomeShellCreateModalStore.getState().creationGlobalSettingDraft
    useHomeShellCreateModalStore.setState({
        creationGlobalSettingDraft: {
            ...draft,
            [key]: value
        }
    })
}

function openCreateModal(options?: {
    worksTab?: 'film' | 'series'
    hideProjectType?: boolean
    postCreateDestination?: 'steps' | 'choose'
}) {
    const base = cloneStoreGlobalSetting()
    const d = CREATE_FIRST_STEP_DEFAULTS
    const next: Partial<HomeShellCreateModalState> = {
        creationTitleDraft: translateGlobal('components.supporting.hooks.use.home.shell.create.modal.9a5f9082'),
        hideProjectType: Boolean(options?.hideProjectType),
        postCreateDestination: options?.postCreateDestination ?? 'steps',
        creationGlobalSettingDraft: {
            ...base,
            scriptType: d.scriptType,
            modelStrategy: d.modelStrategy,
            creationMode: d.creationMode,
            selectedStyle: null,
            style: '',
            styleSelectionTouched: false,
            styleLocked: false
        }
    }
    if (options?.worksTab) {
        next.syncProjectTypeFromParent = true
        next.creationProjectTypeDraft = options.worksTab === 'series' ? 'series' : 'movie'
    } else {
        next.syncProjectTypeFromParent = false
        next.creationProjectTypeDraft = d.projectType
    }
    next.showCreateFirstStepModal = true
    useHomeShellCreateModalStore.setState(next)
}

async function runCreateConfirm(
    router: {push: (href: string) => void},
    options?: {
        navigateDelayMs?: number
        input?: HomeScreenplayInput
    }
) {
    const state = useHomeShellCreateModalStore.getState()
    if (state.createConfirmLoading) return
    useHomeShellCreateModalStore.setState({createConfirmLoading: true})
    try {
        const finalTitle =
            (state.creationTitleDraft || '').trim() ||
            translateGlobal('components.supporting.hooks.use.home.shell.create.modal.9a5f9082')
        const created = await createStudioFlowProject({
            title: finalTitle,
            projectType: state.creationProjectTypeDraft,
            globalSetting: state.creationGlobalSettingDraft
        })
        useCreationStore.getState().setCurrentStepIndex(1)
        const pid = String(created.projectId)
        const createQuery = `projectId=${pid}&id=${pid}`
        const input = options?.input
        if (input) {
            let destination =
                input.kind === 'series-script'
                    ? `${CREATE_SERIES_SCRIPT_UPLOAD_PATH}?${createQuery}`
                    : `${creationStepToRoutePath('story-script')}?${createQuery}&stepInitAdvance=1`
            try {
                if (input.kind === 'request') {
                    storeHomeScreenplayRequest(created.projectId, input.text)
                } else if (input.kind === 'single-script') {
                    await userScriptSave({projectId: created.projectId, episodeId: 0, originalText: input.text})
                    void message.success(
                        translateGlobal('components.supporting.hooks.use.home.shell.create.modal.83733c3f')
                    )
                } else {
                    const request = {
                        projectId: created.projectId,
                        scriptText: input.text,
                        episodeKeyword: translateGlobal(
                            'components.supporting.hooks.use.home.shell.create.modal.7152a790'
                        )
                    }
                    const preview = await userScriptSplitPreview(request)
                    if (
                        preview.totalEpisodes < 2 ||
                        preview.items.length !== preview.totalEpisodes ||
                        !preview.firstEpisodeNo
                    ) {
                        throw new Error(
                            translateGlobal('components.supporting.hooks.use.home.shell.create.modal.c0607818')
                        )
                    }
                    const result = await userScriptSplitConfirm({...request, firstEpisodeNo: preview.firstEpisodeNo})
                    const firstEpisodeId = result.episodes[0]?.episodeId
                    if (!firstEpisodeId)
                        throw new Error(
                            translateGlobal('components.supporting.hooks.use.home.shell.create.modal.e633060f')
                        )
                    destination = `${CREATE_SERIES_EPISODE_LIST_PATH}?${createQuery}&episodeId=${firstEpisodeId}`
                    const store = useCreationStore.getState()
                    store.setCurrentProjectContext({projectId: created.projectId, episodeId: firstEpisodeId})
                    store.setSeriesFlowEnteredStoryScript(true)
                    await creationStepAdvance({
                        projectId: created.projectId,
                        episodeId: firstEpisodeId,
                        completedStep: 2
                    }).catch(() => {})
                    void message.success(
                        translateGlobal('components.supporting.hooks.use.home.shell.create.modal.8f8f67f6', {
                            p0: result.totalEpisodes ?? ''
                        })
                    )
                }
            } catch (error) {
                const operation =
                    input.kind === 'request'
                        ? translateGlobal('components.supporting.hooks.use.home.shell.create.modal.50808a08')
                        : translateGlobal('components.supporting.hooks.use.home.shell.create.modal.e4e070fe')
                void message.error(
                    apiErrorMessage(error, operation) +
                        translateGlobal('components.supporting.hooks.use.home.shell.create.modal.1d947d81')
                )
            }
            router.push(destination)
            useHomeShellCreateModalStore.setState({createConfirmLoading: false, showCreateFirstStepModal: false})
            return
        }
        message.success(
            created.message || translateGlobal('components.supporting.hooks.use.home.shell.create.modal.056d0c22')
        )
        const navigateToSteps = () => {
            if (state.creationProjectTypeDraft === 'series') {
                router.push(`${CREATE_SERIES_SCRIPT_UPLOAD_PATH}?${createQuery}`)
            } else {
                router.push(`/create?${createQuery}&stepInitAdvance=1`)
            }
        }
        const delay = options?.navigateDelayMs ?? (state.postCreateDestination === 'choose' ? 250 : 2000)
        setTimeout(() => {
            useHomeShellCreateModalStore.setState({
                createConfirmLoading: false,
                showCreateFirstStepModal: false
            })
            if (state.postCreateDestination !== 'choose') {
                navigateToSteps()
                return
            }
            navigateToSteps()
        }, delay)
    } catch (error: unknown) {
        useHomeShellCreateModalStore.setState({createConfirmLoading: false})
        if (error instanceof StudioFlowProjectValidationError) {
            message.warning(error.message)
            return
        }
        const backendMsg =
            error && typeof error === 'object' && 'msg' in error
                ? String((error as {msg?: string}).msg)
                : error instanceof Error
                  ? error.message
                  : ''
        message.error(backendMsg || translateGlobal('components.supporting.hooks.use.home.shell.create.modal.d4569af7'))
    }
}

function applyComposerDraft(payload: {input: HomeScreenplayInput; globalSetting: GlobalSettingData}) {
    const d = CREATE_FIRST_STEP_DEFAULTS
    useHomeShellCreateModalStore.setState({
        syncProjectTypeFromParent: false,
        postCreateDestination: 'steps',
        creationProjectTypeDraft: payload.input.kind === 'series-script' ? 'series' : 'movie',
        creationTitleDraft: translateGlobal('components.supporting.hooks.use.home.shell.create.modal.9a5f9082'),
        creationGlobalSettingDraft: {
            ...payload.globalSetting,
            description: '',
            scriptType: d.scriptType,
            modelStrategy: d.modelStrategy,
            creationMode: d.creationMode
        }
    })
}

export type HomeShellCreateModalApi = ReturnType<typeof useHomeShellCreateModal>

export function useHomeShellCreateModal() {
    const router = useRouter()
    const state = useHomeShellCreateModalStore()

    return {
        ...state,
        setShowCreateFirstStepModal,
        setCreationTitleDraft,
        setCreationProjectTypeDraft,
        syncCreateDraftFromStore,
        updateGlobalSettingDraft,
        patchGlobalSettingDraftStyle,
        updateGlobalSettingDraftField,
        openCreateModal,
        handleCreateConfirm: () => runCreateConfirm(router),
        createFromComposer: (payload: {input: HomeScreenplayInput; globalSetting: GlobalSettingData}) => {
            if (useHomeShellCreateModalStore.getState().createConfirmLoading) return
            applyComposerDraft(payload)
            return runCreateConfirm(router, {input: payload.input})
        }
    }
}
