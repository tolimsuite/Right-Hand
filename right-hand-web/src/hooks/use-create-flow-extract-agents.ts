'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import {message} from 'antd'
import type {ExtractAgents, ExtractModalScope} from '@/components/steps/extract-agent-modal'
import type {ExtractModelCodes} from '@/utils/extract-agent-biz'
import type {AssetExtractType} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import {useRouteLike} from '@/hooks/use-route-like'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {userAssetRpsList} from '@/utils/business-api'
import {fetchFlowUserTaskList, filterUserTaskRowsForEpisode} from '@/utils/user-task-list-flow-once'
import {isCreateFlowEmbeddedLibraryPanel, routePathToCreationStep} from '@/utils/create-flow-routes'
import {isPublicProjectPreviewQuery} from '@/utils/public-project-preview-navigation'
import {
    type ExtractAgentsRuntime,
    getExtractAutoOpenContextKey,
    isStoryScriptContentFilledForExtract,
    startExtractAssets as runStartExtractAssets,
    stopExtractAssets as runStopExtractAssets,
    stopExtractStreamForContextChange,
    tryResumeAssetExtractTrack
} from './create-flow-extract-agents/extract-run'

export type ExtractModalAutoOpenContext =
    | 'current-route'
    | 'step-click-scene-character'
    | 'after-advance-to-scene-character'

function store() {
    return useCreationStore.getState()
}

export function useCreateFlowExtractAgents() {
    const translate = useTranslation()
    const route = useRouteLike()
    const routeRef = useRef<RouteLikeLocation>(route)
    routeRef.current = route

    const [extractModalScope, setExtractModalScopeState] = useState<ExtractModalScope>('all')
    const extractModalScopeRef = useRef<ExtractModalScope>('all')
    const setExtractModalScope = useCallback((v: ExtractModalScope) => {
        extractModalScopeRef.current = v
        setExtractModalScopeState(v)
    }, [])

    const autoExtractModalSuppressedKeyRef = useRef<string | null>(null)
    const openExtractModalGenerationRef = useRef(0)

    const runtimeRef = useRef<ExtractAgentsRuntime | null>(null)
    if (!runtimeRef.current) {
        runtimeRef.current = {
            extractStopRequested: {value: false},
            extractActiveTaskId: {value: null},
            extractStreamCloser: {value: null},
            extractStreamScopeKey: {value: null},
            extractFollowSession: {value: 0},
            extractResumeGeneration: {value: 0},
            getRoute: () => routeRef.current
        }
    }
    const runtime = runtimeRef.current

    const hasStoryScript = useCallback((): boolean => {
        return isStoryScriptContentFilledForExtract(store().formData.storyScript.content)
    }, [])

    const hasOngoingAssetExtractTask = useCallback(async (): Promise<boolean> => {
        try {
            const ctx = await resolveStoryScriptSaveContext(store(), routeRef.current)
            if (!ctx) return false
            const list = filterUserTaskRowsForEpisode(
                await fetchFlowUserTaskList(ctx.projectId, {intent: 'mutate'}),
                ctx.episodeId
            )
            const st = (s: unknown) => String(s ?? '').trim().toUpperCase()
            return list.some((t) => {
                if (t?.taskType !== 'asset_extract') return false
                const u = st(t.status)
                return (
                    u === 'PENDING' ||
                    u === 'PROCESSING' ||
                    u === 'RUNNING' ||
                    u === 'QUEUED' ||
                    u === 'WAITING'
                )
            })
        } catch {
            return false
        }
    }, [])

    const isSceneCharacterPropEmpty = useCallback((): boolean => {
        const sc = store().formData.sceneCharacter
        const hasName = (arr: string[]) => arr.some((s) => typeof s === 'string' && s.trim().length > 0)
        return !hasName(sc.scenes) && !hasName(sc.characters) && !hasName(sc.props)
    }, [])

    const areAllStep3AssetRpsListsEmptyForAutoExtract = useCallback(async (): Promise<boolean> => {
        if (!isSceneCharacterPropEmpty()) return false

        const ctx = await resolveStoryScriptSaveContext(store(), routeRef.current)
        if (!ctx) return false

        try {
            const results = await Promise.all(
                (['scene', 'character', 'prop'] as AssetExtractType[]).map((assetType) =>
                    userAssetRpsList({
                        projectId: ctx.projectId,
                        episodeId: ctx.episodeId,
                        assetType
                    })
                )
            )
            return results.every(({rows}) => (rows?.length ?? 0) === 0)
        } catch {
            return false
        }
    }, [isSceneCharacterPropEmpty])

    const hasPendingStepInitAdvance = useCallback((): boolean => {
        const q = routeRef.current.query
        return q.stepInitAdvance === '1' || String(q.stepInitAdvance ?? '') === 'true'
    }, [])

    const shouldAllowAutoExtractModalOpen = useCallback(
        (ctxKey: string): boolean => {
            const r = routeRef.current
            if (isPublicProjectPreviewQuery(r.query)) return false
            if (isCreateFlowEmbeddedLibraryPanel(r.query)) return false
            if (hasPendingStepInitAdvance()) return false
            if (autoExtractModalSuppressedKeyRef.current === ctxKey) return false
            if (store().isExtractingAssets) return false
            if (store().getAssetExtractShellLiveTaskId()) return false
            if (routePathToCreationStep(r.path) !== 'scene-character') return false
            return true
        },
        [hasPendingStepInitAdvance]
    )

    const openExtractAgentModalIfNeeded = useCallback(
        (context: ExtractModalAutoOpenContext = 'current-route') => {
            const gen = ++openExtractModalGenerationRef.current
            void (async () => {
                const ctxKeyAtStart = getExtractAutoOpenContextKey(routeRef.current)
                if (!shouldAllowAutoExtractModalOpen(ctxKeyAtStart)) return
                if (
                    context === 'current-route' ||
                    context === 'step-click-scene-character' ||
                    context === 'after-advance-to-scene-character'
                ) {
                    if (!store().step3AssetListSyncReady) return
                    if (await hasOngoingAssetExtractTask()) {
                        useCreationStore.setState({showExtractAgentModal: false})
                        return
                    }
                }
                if (gen !== openExtractModalGenerationRef.current) return
                if (getExtractAutoOpenContextKey(routeRef.current) !== ctxKeyAtStart) return
                if (!shouldAllowAutoExtractModalOpen(ctxKeyAtStart)) return

                if (!hasStoryScript()) return

                const serverEmpty = await areAllStep3AssetRpsListsEmptyForAutoExtract()
                if (gen !== openExtractModalGenerationRef.current) return
                if (getExtractAutoOpenContextKey(routeRef.current) !== ctxKeyAtStart) return
                if (!shouldAllowAutoExtractModalOpen(ctxKeyAtStart)) return
                if (!serverEmpty) return

                if (!isSceneCharacterPropEmpty()) {
                    store().updateSceneCharacterData({scenes: [], characters: [], props: []})
                }
                if (gen !== openExtractModalGenerationRef.current) return
                if (getExtractAutoOpenContextKey(routeRef.current) !== ctxKeyAtStart) return
                if (!shouldAllowAutoExtractModalOpen(ctxKeyAtStart)) return

                setExtractModalScope('all')
                store().setExtractModalActionMode('start')
                useCreationStore.setState({showExtractAgentModal: true})
            })()
        },
        [
            areAllStep3AssetRpsListsEmptyForAutoExtract,
            hasOngoingAssetExtractTask,
            hasStoryScript,
            isSceneCharacterPropEmpty,
            setExtractModalScope,
            shouldAllowAutoExtractModalOpen
        ]
    )

    const currentProjectId = useCreationStore((s) => s.currentProjectId)
    const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
    const ctxKey = [
        route.path,
        String(currentProjectId ?? ''),
        String(currentEpisodeId ?? ''),
        String(route.query.projectId ?? ''),
        String(route.query.id ?? ''),
        String(route.query.workId ?? ''),
        String(route.query.episodeId ?? '')
    ].join('|')
    const prevCtxKeyRef = useRef<string | null>(null)
    const ctxWatchBootstrappedRef = useRef(false)
    useEffect(() => {
        const prev = prevCtxKeyRef.current
        prevCtxKeyRef.current = ctxKey
        if (!ctxWatchBootstrappedRef.current) {
            ctxWatchBootstrappedRef.current = true
            return
        }
        if (prev && ctxKey !== prev) {
            stopExtractStreamForContextChange(runtime)
            autoExtractModalSuppressedKeyRef.current = null
            setTimeout(() => {
                void tryResumeAssetExtractTrack(runtime)
            }, 0)
        }
    }, [ctxKey])

    const showExtractAgentModal = useCreationStore((s) => s.showExtractAgentModal)
    const prevShowExtractModalRef = useRef(showExtractAgentModal)
    useEffect(() => {
        const prev = prevShowExtractModalRef.current
        prevShowExtractModalRef.current = showExtractAgentModal
        if (prev === true && showExtractAgentModal === false && !store().isExtractingAssets) {
            autoExtractModalSuppressedKeyRef.current = getExtractAutoOpenContextKey(routeRef.current)
        }
    }, [showExtractAgentModal])

    const panel = String(route.query.panel ?? '')
    const embeddedCtx = `${String(route.query.projectId ?? '')}:${String(route.query.id ?? '')}:${String(route.query.workId ?? '')}:${String(route.query.episodeId ?? '')}`
    useEffect(() => {
        const onSceneCharacter = routePathToCreationStep(route.path) === 'scene-character'
        const onEmbeddedLib = panel === 'works' || panel === 'assets'
        if (!onSceneCharacter || onEmbeddedLib) {
            openExtractModalGenerationRef.current++
            useCreationStore.setState({showExtractAgentModal: false})
            autoExtractModalSuppressedKeyRef.current = null
        }

    }, [route.path, panel, embeddedCtx])

    const prevPanelRef = useRef<string | null>(null)
    useEffect(() => {
        const prev = prevPanelRef.current
        prevPanelRef.current = panel
        if (prev == null) return
        const wasEmbeddedLib = prev === 'works' || prev === 'assets'
        const nowFlow = panel !== 'works' && panel !== 'assets'
        if (!wasEmbeddedLib || !nowFlow) return
        void tryResumeAssetExtractTrack(runtime)
    }, [panel])

    const handleOpenExtractModalFromScp = useCallback(
        (scope: Exclude<ExtractModalScope, 'all'>) => {
            if (!hasStoryScript()) {
                message.warning(translate('components.supporting.hooks.use.create.flow.extract.agents.adb45e5f'))
                return
            }
            setExtractModalScope(scope)
            store().setExtractModalActionMode('start')
            useCreationStore.setState({showExtractAgentModal: true})
        },
        [hasStoryScript, setExtractModalScope, translate]
    )

    const updateExtractAgents = useCallback((v: ExtractAgents) => {
        store().updateExtractAgents(v)
    }, [])

    const updateExtractModelCodes = useCallback((v: ExtractModelCodes) => {
        store().updateExtractModelCodes(v)
    }, [])

    const startExtractAssets = useCallback(
        (payload: {
            agents: ExtractAgents
            modelCodes: ExtractModelCodes
            manualModelPickByKind?: Partial<Record<AssetExtractType, boolean>>
            scope: ExtractModalScope
            overwrite?: boolean
        }) => {
            runStartExtractAssets(runtime, payload)
        },
        []
    )

    const stopExtractAssets = useCallback(async () => {
        await runStopExtractAssets(runtime)
    }, [])

    return {
        extractModalScope,
        setExtractModalScope,
        updateExtractAgents,
        updateExtractModelCodes,
        startExtractAssets,
        stopExtractAssets,
        openExtractAgentModalIfNeeded,
        handleOpenExtractModalFromScp
    }
}
