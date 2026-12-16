'use client'

import {useTranslation} from '@/locales'
import {createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useRef, useState} from 'react'
import {Button, message, Result, Select} from 'antd'
import {useRouter, useSearchParams} from 'next/navigation'
import type {FlowStep as StudioFlowStep, Task as StudioTask} from '@/types'
import type {UserEpisodeRow} from '@/types/business-api'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {waitForCreationStoreHydrated} from '@/hooks/creation-store-step3-hydration'
import {applyStoryboardScriptPanelsFromApi} from '@/hooks/use-create-flow-storyboard-sync'
import {
    applyEpisodeRowToCreationStore,
    hydrateCreationStoreFromProjectDetail
} from '@/utils/hydrate-creation-store-from-project-detail'
import {resolveStoryScriptEditorHtmlAfterApiLoad, storyScriptOriginalTextForApi} from '@/utils/html-plain'
import type {StoryScriptFlushResult} from '@/utils/story-script-persistence'
import {
    getStoryScriptServerBaseline,
    readStoryScriptLocalSnapshot,
    setStoryScriptServerBaseline
} from '@/utils/story-script-persistence'
import {
    canApplyStudioFlowScriptRefresh,
    type StudioFlowScriptRefreshGuard
} from '@/utils/studio/flow-script-refresh-guard'
import {mapStoryboardListRowToPanel} from '@/utils/storyboard-panel-map'
import {userEpisodeList} from '@/utils/business-api'
import type {FlowUserTaskListIntent} from '@/utils/user-task-list-flow-once'
import {
    type LoadedStudioFlowProject,
    loadStudioFlowProject,
    mapStudioFlowUserTasks,
    preserveStudioFlowTasksAfterFailure,
    resolveStudioFlowEpisodeForStore
} from '@/utils/studio/flow-project'
import {reconcileStudioFlowGraph, shouldApplyStudioFlowStoreSection} from '@/utils/studio/flow-reconciler'
import {
    FLOW_OPEN_EDITOR_EVENT as STUDIO_FLOW_OPEN_EDITOR_EVENT,
    type FlowOpenEditorDetail as StudioFlowOpenEditorDetail,
    nextFlowEditorMountRevision as nextStudioFlowEditorMountRevision
} from '@/utils/studio/flow-events'
import {requestFlowAdvancedModal as requestStudioFlowAdvancedModal} from '@/utils/studio/flow-advanced-modal'
import {StudioFlowModalHost} from './composer/studio-flow-modal-host'
import {StudioFlowPublishExportProvider} from './studio-flow-publish-export-provider'
import {isFlowWorkspaceScopeReady as isStudioFlowWorkspaceScopeReady} from '@/utils/studio/flow-workspace'
import {canonicalStudioFlowEpisodeId} from '@/utils/studio/mode-entry'
import {CREATE_SERIES_EPISODE_LIST_PATH} from '@/utils/create-flow-routes'
import {
    isStudioFlowRuntimeScopeReady,
    type StudioFlowRuntimePhase as RuntimePhase,
    StudioFlowRuntimeScopeBoundary
} from './studio-flow-runtime-scope-boundary'

export interface StudioFlowRuntimeValue {
    projectId: number
    episodeId: number | null
    readOnly: boolean
    phase: RuntimePhase
    errors: string[]
    refreshing: boolean
    refresh: (options?: {taskIntent?: FlowUserTaskListIntent; bypassBurst?: boolean}) => Promise<void>
    openEditor: (step: StudioFlowStep) => void
    activeEditorStep: StudioFlowStep | null
    editorMountRevision: number
    editorOpen: boolean
    closeEditor: () => Promise<void>
    registerStoryScriptFlush: (flush: (() => Promise<StoryScriptFlushResult>) | null) => void
    flushDirtyEditors: () => Promise<boolean>
}

const StudioFlowRuntimeContext = createContext<StudioFlowRuntimeValue | null>(null)

export function useStudioFlowRuntime(): StudioFlowRuntimeValue | null {
    return useContext(StudioFlowRuntimeContext)
}

export function StudioFlowRuntimeProvider({
    projectId,
    episodeId,
    workspaceScopeKey,
    readOnly = false,
    children
}: {
    projectId: number
    episodeId: number | null
    workspaceScopeKey: string
    readOnly?: boolean
    children: ReactNode
}) {
    const translate = useTranslation()
    const router = useRouter()
    const query = useSearchParams()
    const [phase, setPhase] = useState<RuntimePhase>('loading')
    const [errors, setErrors] = useState<string[]>([])
    const [refreshing, setRefreshing] = useState(false)
    const [activeEditorStep, setActiveEditorStep] = useState<StudioFlowStep | null>(null)
    const [editorOpen, setEditorOpen] = useState(false)
    const [editorMountRevision, setEditorMountRevision] = useState(0)
    const [episodes, setEpisodes] = useState<UserEpisodeRow[]>([])
    const [selectedEpisodeId, setSelectedEpisodeId] = useState<number | null>(null)
    const [resolvedEpisodeId, setResolvedEpisodeId] = useState<number | null>(episodeId)
    const [readyScopeKey, setReadyScopeKey] = useState<string | null>(null)
    const generationRef = useRef(0)
    const lastSuccessRef = useRef<LoadedStudioFlowProject | null>(null)
    const refreshRequestRef = useRef<{scopeKey: string; promise: Promise<void>} | null>(null)
    const refreshBurstRef = useRef<{scopeKey: string; completedAt: number} | null>(null)
    const storyScriptFlushRef = useRef<(() => Promise<StoryScriptFlushResult>) | null>(null)
    const workspaceScopeReady = useStudioUiStore((state) => isStudioFlowWorkspaceScopeReady(state, workspaceScopeKey))

    const applySnapshot = useCallback(
        (snapshot: LoadedStudioFlowProject, scriptGuard: StudioFlowScriptRefreshGuard) => {
            const creation = useCreationStore.getState()
            const previous = lastSuccessRef.current
            const episodeForStore = resolveStudioFlowEpisodeForStore(snapshot, previous)
            creation.setCurrentProjectContext({projectId, episodeId: snapshot.episodeId})
            creation.setCurrentProjectType(snapshot.projectType)
            creation.setWorkTitle(snapshot.title)
            if (episodeForStore) applyEpisodeRowToCreationStore(creation, episodeForStore)
            const currentScriptBaseline = getStoryScriptServerBaseline({projectId, episodeId: snapshot.episodeId})
            const canRefreshScript = canApplyStudioFlowScriptRefresh(scriptGuard, {
                projectId: Number(creation.currentProjectId),
                episodeId: creation.currentEpisodeId,
                requestRevision: generationRef.current,
                editorContent: creation.formData.storyScript.content || '',
                baselineRevision: JSON.stringify([
                    currentScriptBaseline.scriptId,
                    currentScriptBaseline.comicVersion,
                    currentScriptBaseline.contentHash
                ])
            })
            if (canRefreshScript && shouldApplyStudioFlowStoreSection(snapshot.failedSteps, 'story-script')) {
                const serverText = String(snapshot.source.script?.originalText ?? '')
                setStoryScriptServerBaseline({projectId, episodeId: snapshot.episodeId}, snapshot.source.script)
                creation.updateFormData({
                    storyScript: {
                        content: resolveStoryScriptEditorHtmlAfterApiLoad(
                            serverText,
                            creation.formData.storyScript.content || ''
                        )
                    }
                })
            }
            if (shouldApplyStudioFlowStoreSection(snapshot.failedSteps, 'storyboard-script')) {
                const panels = [...snapshot.source.storyboards]
                    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
                    .map((row, index) => mapStoryboardListRowToPanel(row, index))
                applyStoryboardScriptPanelsFromApi(panels)
            }
            creation.setStep3AssetListSyncReady(true)

            useStudioUiStore.setState((state) => {
                const graph = reconcileStudioFlowGraph(
                    {nodes: state.nodes, edges: state.edges, groups: state.groups},
                    {nodes: snapshot.nodes, edges: snapshot.edges},
                    {
                        preserveMissingSteps: snapshot.failedSteps,
                        preserveMissingAssetTypes: snapshot.failedAssetTypes,
                        preserveTaskStatus: !snapshot.taskStateComplete
                    }
                )
                return {
                    ...graph,
                    tasks: snapshot.taskStateComplete
                        ? preserveActiveStudioNodeTasks(state.tasks, mapStudioFlowUserTasks(snapshot.source.tasks))
                        : state.tasks,
                    title: translate('components.studio.flow.studio.flow.runtime.provider.2c5e61cf', {
                        p0: snapshot.title
                    })
                }
            })
            return episodeForStore
        },
        [projectId, translate]
    )

    const performRefresh = useCallback(
        async (options?: {taskIntent?: FlowUserTaskListIntent}) => {
            const generation = ++generationRef.current
            const isInitial = lastSuccessRef.current === null
            if (isInitial) setPhase('loading')
            else setRefreshing(true)
            try {
                await waitForCreationStoreHydrated(useCreationStore.getState())
                if (generation !== generationRef.current) return
                const creation = useCreationStore.getState()
                const projectChanged = Number(creation.currentProjectId ?? 0) !== projectId
                const sameScriptScope =
                    creation.currentProjectId === projectId && creation.currentEpisodeId === episodeId
                creation.setCurrentProjectContext({projectId, episodeId})
                const scriptContent = useCreationStore.getState().formData.storyScript.content || ''
                const scriptContext = {projectId, episodeId: episodeId ?? 0}
                const scriptBaseline = getStoryScriptServerBaseline(scriptContext)
                const scriptApiText = storyScriptOriginalTextForApi(scriptContent)
                const localScript = readStoryScriptLocalSnapshot(scriptContext)
                const scriptGuard: StudioFlowScriptRefreshGuard = {
                    projectId,
                    episodeId,
                    requestRevision: generation,
                    editorContent: scriptContent,
                    baselineRevision: JSON.stringify([
                        scriptBaseline.scriptId,
                        scriptBaseline.comicVersion,
                        scriptBaseline.contentHash
                    ]),
                    preserveUnsaved:
                        sameScriptScope &&
                        ((!isInitial && scriptApiText !== scriptBaseline.originalText) ||
                            localScript?.content === scriptApiText)
                }
                const project = await hydrateCreationStoreFromProjectDetail(useCreationStore.getState(), projectId, {
                    force: !isInitial,
                    shouldApply: () =>
                        generation === generationRef.current &&
                        useCreationStore.getState().currentProjectId === projectId &&
                        useCreationStore.getState().currentEpisodeId === episodeId,
                    explicitSeriesEpisodeId: episodeId,
                    preservePreviousProjectStyle: !projectChanged
                })
                if (generation !== generationRef.current) return
                if (project && canonicalStudioFlowEpisodeId(project.projectType, episodeId) !== episodeId) {
                    const next = new URLSearchParams(query.toString())
                    next.set('episodeId', '0')
                    router.replace(`/create/studio?${next.toString()}`)
                    return
                }
                if (project?.projectType === 'series' && !episodeId) {
                    const rows = await userEpisodeList({projectId})
                    if (generation !== generationRef.current) return
                    const sorted = [...rows].sort((a, b) => (a.episodeNo ?? 0) - (b.episodeNo ?? 0))
                    setEpisodes(sorted)
                    setSelectedEpisodeId(null)
                    setErrors([])
                    setReadyScopeKey(workspaceScopeKey)
                    setPhase('select-episode')
                    return
                }
                const loaded = await loadStudioFlowProject(projectId, episodeId, {
                    taskIntent: options?.taskIntent,
                    project
                })
                if (generation !== generationRef.current) return
                const activeScope = useCreationStore.getState()
                if (
                    activeScope.currentProjectId !== scriptGuard.projectId ||
                    activeScope.currentEpisodeId !== scriptGuard.episodeId
                )
                    return
                const snapshot = preserveStudioFlowTasksAfterFailure(loaded, lastSuccessRef.current)
                const preservedEpisode = applySnapshot(snapshot, scriptGuard)
                lastSuccessRef.current =
                    preservedEpisode === snapshot.source.episode
                        ? snapshot
                        : {...snapshot, source: {...snapshot.source, episode: preservedEpisode}}
                setResolvedEpisodeId(snapshot.episodeId)
                setErrors(snapshot.errors)
                setReadyScopeKey(workspaceScopeKey)
                setPhase('ready')
                if (snapshot.episodeId > 0 && snapshot.episodeId !== episodeId) {
                    const next = new URLSearchParams(query.toString())
                    next.set('episodeId', String(snapshot.episodeId))
                    router.replace(`/create/studio?${next.toString()}`)
                }
            } catch (error) {
                if (generation !== generationRef.current) return
                const message =
                    error instanceof Error
                        ? error.message
                        : translate('components.studio.flow.studio.flow.runtime.provider.63bf1cd5')
                setErrors([message])
                if (!lastSuccessRef.current) {
                    setReadyScopeKey(workspaceScopeKey)
                    setPhase('error')
                }
            } finally {
                if (generation === generationRef.current) setRefreshing(false)
            }
        },
        [applySnapshot, episodeId, projectId, query, router, workspaceScopeKey, translate]
    )

    const refresh = useCallback(
        (options?: {taskIntent?: FlowUserTaskListIntent; bypassBurst?: boolean}) => {
            const scopeKey = `${workspaceScopeKey}:${projectId}:${episodeId ?? 0}`
            const burstKey = `${scopeKey}:${options?.taskIntent ?? 'bootstrap'}`
            const running = refreshRequestRef.current
            if (running?.scopeKey === scopeKey) return running.promise

            const burst = refreshBurstRef.current
            if (!options?.bypassBurst && burst?.scopeKey === burstKey && Date.now() - burst.completedAt < 800) {
                return Promise.resolve()
            }

            const request: Promise<void> = performRefresh(options)
                .then(() => {
                    refreshBurstRef.current = {scopeKey: burstKey, completedAt: Date.now()}
                })
                .finally(() => {
                    if (refreshRequestRef.current?.promise === request) {
                        refreshRequestRef.current = null
                    }
                })
            refreshRequestRef.current = {scopeKey, promise: request}
            return request
        },
        [episodeId, performRefresh, projectId, workspaceScopeKey]
    )

    useEffect(() => {
        if (!workspaceScopeReady) return
        let active = true
        lastSuccessRef.current = null
        queueMicrotask(() => {
            if (!active) return
            setActiveEditorStep(null)
            setEditorOpen(false)
            setEditorMountRevision(0)
            setEpisodes([])
            setSelectedEpisodeId(null)
            setResolvedEpisodeId(episodeId)
            void refresh()
        })
        return () => {
            active = false
            generationRef.current += 1
        }
    }, [projectId, episodeId, refresh, workspaceScopeReady])

    useEffect(() => {
        const open = (event: Event) => {
            const detail = (event as CustomEvent<StudioFlowOpenEditorDetail>).detail
            if (!detail?.step) return
            if (detail.step === 'global-setting') {
                requestStudioFlowAdvancedModal({kind: 'global-setting'})
                return
            }
            setEditorMountRevision((current) => nextStudioFlowEditorMountRevision(current, detail.remount))
            setActiveEditorStep(detail.step)
            setEditorOpen(true)
        }
        window.addEventListener(STUDIO_FLOW_OPEN_EDITOR_EVENT, open)
        return () => window.removeEventListener(STUDIO_FLOW_OPEN_EDITOR_EVENT, open)
    }, [])

    const registerStoryScriptFlush = useCallback((flush: (() => Promise<StoryScriptFlushResult>) | null) => {
        storyScriptFlushRef.current = flush
    }, [])

    const flushDirtyEditors = useCallback(async (): Promise<boolean> => {
        if (readOnly) return true
        const result = (await storyScriptFlushRef.current?.()) ?? 'clean'
        return result === 'clean' || result === 'saved'
    }, [readOnly])

    const closeEditor = useCallback(async () => {
        if (readOnly) {
            setEditorOpen(false)
            return
        }
        if (activeEditorStep === 'story-script' && !(await flushDirtyEditors())) {
            message.error(translate('components.studio.flow.studio.flow.runtime.provider.b55255b5'))
            return
        }
        setEditorOpen(false)
        await refresh({taskIntent: 'read'})
    }, [activeEditorStep, flushDirtyEditors, readOnly, refresh, translate])

    const openEditor = useCallback((step: StudioFlowStep) => {
        if (step === 'global-setting') {
            requestStudioFlowAdvancedModal({kind: 'global-setting'})
            return
        }
        setActiveEditorStep(step)
        setEditorOpen(true)
    }, [])

    const value = useMemo<StudioFlowRuntimeValue>(
        () => ({
            projectId,
            episodeId: resolvedEpisodeId,
            readOnly,
            phase,
            errors,
            refreshing,
            refresh,
            openEditor,
            activeEditorStep,
            editorMountRevision,
            editorOpen,
            closeEditor,
            registerStoryScriptFlush,
            flushDirtyEditors
        }),
        [
            activeEditorStep,
            closeEditor,
            editorMountRevision,
            editorOpen,
            errors,
            flushDirtyEditors,
            openEditor,
            phase,
            projectId,
            readOnly,
            refresh,
            refreshing,
            registerStoryScriptFlush,
            resolvedEpisodeId
        ]
    )

    const enterSelectedEpisode = () => {
        if (!selectedEpisodeId) return
        const next = new URLSearchParams(query.toString())
        next.set('episodeId', String(selectedEpisodeId))
        router.replace(`/create/studio?${next.toString()}`)
    }

    const openEpisodeManagement = () => {
        const next = new URLSearchParams(query.toString())
        next.delete('studioMode')
        next.delete('episodeId')
        next.set('projectId', String(projectId))
        next.set('id', String(projectId))
        next.set('from', 'studio')
        router.push(`${CREATE_SERIES_EPISODE_LIST_PATH}?${next.toString()}`)
    }

    const runtimeScopeReady = isStudioFlowRuntimeScopeReady(workspaceScopeReady, readyScopeKey, workspaceScopeKey)
    if (!runtimeScopeReady || phase === 'loading') {
        return <StudioFlowRuntimeScopeBoundary workspaceScopeReady={runtimeScopeReady} phase={phase} />
    }
    if (phase === 'error') {
        const errorText = errors.join(translate('components.shared.9b091a81'))
        return (
            <div className="studio-loading-screen">
                <Result
                    status="error"
                    title={translate('components.studio.flow.studio.flow.runtime.provider.87b16cfc')}
                    subTitle={errorText}
                    extra={
                        <Button type="primary" onClick={() => void refresh({bypassBurst: true})}>
                            {translate('components.studio.flow.studio.flow.runtime.provider.be4d3ffa')}
                        </Button>
                    }
                />
            </div>
        )
    }
    if (phase === 'select-episode') {
        return (
            <div className="studio-loading-screen studio-flow-episode-gate">
                <div className="studio-loading-screen__brand">
                    AI·D <span>FLOW</span>
                </div>
                <section className="studio-flow-episode-gate__panel" aria-labelledby="studio-flow-episode-title">
                    <h2 id="studio-flow-episode-title">
                        {translate('components.studio.flow.studio.flow.runtime.provider.09f61cf8')}
                    </h2>
                    <p>{translate('components.studio.flow.studio.flow.runtime.provider.ef4bd72f')}</p>
                    {episodes.length ? (
                        <div className="studio-flow-episode-gate__row">
                            <Select
                                className="studio-flow-episode-gate__select"
                                value={selectedEpisodeId}
                                placeholder={translate('components.studio.flow.studio.flow.runtime.provider.656c2132')}
                                onChange={(value) => setSelectedEpisodeId(value)}
                                options={episodes.map((episode) => ({
                                    value: episode.id,
                                    label: translate('components.studio.flow.studio.flow.runtime.provider.02cdd21d', {
                                        p0: episode.episodeNo ?? '-',
                                        p1:
                                            (episode.comicTitle ||
                                                translate(
                                                    'components.studio.flow.studio.flow.runtime.provider.bc87b1e9'
                                                )) ??
                                            ''
                                    })
                                }))}
                            />
                            <Button
                                type="primary"
                                className="studio-flow-episode-gate__enter"
                                disabled={!selectedEpisodeId}
                                onClick={enterSelectedEpisode}
                            >
                                {translate('components.studio.flow.studio.flow.runtime.provider.a8f73abd')}
                            </Button>
                        </div>
                    ) : (
                        <>
                            <p role="alert">
                                {translate('components.studio.flow.studio.flow.runtime.provider.e6462476')}
                            </p>
                            <div className="studio-flow-episode-gate__actions">
                                <Button onClick={openEpisodeManagement}>
                                    {translate('components.studio.flow.studio.flow.runtime.provider.22394cab')}
                                </Button>
                            </div>
                        </>
                    )}
                </section>
            </div>
        )
    }
    const errorText = errors.join(translate('components.shared.9b091a81'))
    return (
        <StudioFlowRuntimeContext.Provider value={value}>
            <StudioFlowPublishExportProvider pageReady={phase === 'ready'}>
                {children}
                {errors.length ? (
                    <aside className="studio-flow-runtime-errors" role="alert" aria-live="polite">
                        <span>
                            {translate('components.studio.flow.studio.flow.runtime.provider.1be609c9', {p0: errorText})}
                        </span>
                        <Button
                            size="small"
                            onClick={() =>
                                void refresh({
                                    taskIntent: 'mutate',
                                    bypassBurst: true
                                })
                            }
                        >
                            {translate('components.studio.flow.studio.flow.runtime.provider.198a957e')}
                        </Button>
                    </aside>
                ) : null}
                <StudioFlowModalHost />
            </StudioFlowPublishExportProvider>
        </StudioFlowRuntimeContext.Provider>
    )
}

function preserveActiveStudioNodeTasks(current: StudioTask[], remote: StudioTask[]): StudioTask[] {
    const activeStatuses = new Set<StudioTask['status']>(['queued', 'running', 'waiting'])
    const activeLocal = current.filter((task) => Boolean(task.nodeId) && activeStatuses.has(task.status))
    if (!activeLocal.length) return remote
    const locallyFollowedRemoteIds = new Set(
        activeLocal.flatMap((task) => {
            const id = Number(task.remoteTaskId)
            return Number.isSafeInteger(id) && id > 0 ? [id] : []
        })
    )
    return [...activeLocal, ...remote.filter((task) => !locallyFollowedRemoteIds.has(Number(task.remoteTaskId)))].slice(
        0,
        30
    )
}
