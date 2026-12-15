import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {findStoryboardDubbingGenTaskInScopes} from '@/hooks/use-creation-store-hydration'
import {
    runStoryboardDubbingGenerateTask,
    type StoryboardDubbingComposeJob,
    type StoryboardDubbingGenerateParams,
    type StoryboardDubbingGenerateProgress
} from '@/hooks/use-storyboard-dubbing-generate'
import {
    isStoryboardDubbingGenFollowActive,
    listActiveStoryboardDubbingGenFollowIds,
    releaseStoryboardDubbingGenFollow,
    runStoryboardDubbingGenFollowOnce
} from '@/hooks/use-storyboard-dubbing-gen-follow-lock'
import {suspendTaskSseFollow} from '@/hooks/use-task-sse-follow'
import {useCreationStore} from '@/stores/canvas/creation'
import {modalGenSessionScopeFromScopeKey, modalGenSessionScopeFromStore} from '@/utils/modal-gen-session-scope'
import {resolveComposeJobFromDubbingSnapshots, resolveOngoingComposeDubbingJob} from '@/utils/modal-gen-task-restore'
import {listModalTabFollowsToSuspend} from '@/utils/modal-tab-sse-mutex'
import {
    clearStoryboardDubbingModalGenSession,
    notifyStoryboardDubbingGenSettled,
    persistStoryboardDubbingModalGenSession,
    readStoryboardDubbingModalGenSession
} from '@/utils/storyboard-dubbing-modal-gen-session'
import {clearProjectStoryboardRecordCache} from '@/utils/storyboard-record-batch'
import {getPanelStoryboardVideoUrl} from '@/utils/storyboard-video-cover'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {getVideoUrl, resolveDubbingPanelKey, resolveStoryboardIdForIndex} from './derived'
import {formatDubTime} from './helpers'
import {refreshServerVideoRecords} from './records-ops'
import type {DubbingGenItem, DubbingModalCtx} from './types'
import {navKeyLoading, navKeySource} from './types'

export function storyboardDubbingModalSessionScope() {
    return modalGenSessionScopeFromStore(useCreationStore.getState())
}

export function suspendLateModalDubbingFollowIfScopeChanged(
    taskId: number,
    taskScope: ReturnType<typeof captureCreationLiveGenScope>
) {
    if (typeof window === 'undefined' || !Number.isFinite(taskId) || taskId <= 0) return
    queueMicrotask(() => {
        if (!matchesCreationLiveGenScope(taskScope)) suspendTaskSseFollow(taskId)
    })
}

export function primeDubbingLoadingFromStore(ctx: DubbingModalCtx) {
    const S = ctx.state
    ctx.props().dubbingPanels.forEach((_, idx) => {
        const sid = resolveStoryboardIdForIndex(ctx, idx)
        if (!sid) return
        const task = findStoryboardDubbingGenTaskInScopes(useCreationStore.getState(), sid, ctx.route())
        if (!task) return
        const panelKey = resolveDubbingPanelKey(ctx, idx)
        S.genLoadingByPanelKey.set({...S.genLoadingByPanelKey.get(), [panelKey]: true})
        if (idx === S.currentSceneIndex.get()) {
            S.selectedNavKeyByIndex.set({...S.selectedNavKeyByIndex.get(), [idx]: navKeyLoading})
        }
    })
}

export function clearDubbingLoadingUiForScene(ctx: DubbingModalCtx, sceneIdx: number) {
    const S = ctx.state
    const panelKey = resolveDubbingPanelKey(ctx, sceneIdx)
    const hadLoading = !!S.genLoadingByPanelKey.get()[panelKey]
    const gl = {...S.genLoadingByPanelKey.get()}
    delete gl[panelKey]
    S.genLoadingByPanelKey.set(gl)

    const gm = {...S.generatingMetaByIndex.get()}
    delete gm[sceneIdx]
    S.generatingMetaByIndex.set(gm)

    if (!hadLoading || S.selectedNavKeyByIndex.get()[sceneIdx] !== navKeyLoading) return

    const hist = S.genHistoryByIndex.get()[sceneIdx] || []
    const latest = hist[hist.length - 1]
    const panel = ctx.props().dubbingPanels[sceneIdx]
    const lipKey = panel?.dubbingLipSyncKey
    const nextKey =
        latest?.id || (lipKey != null && String(lipKey).trim() !== '' ? lipKey : null) || navKeySource
    S.selectedNavKeyByIndex.set({
        ...S.selectedNavKeyByIndex.get(),
        [sceneIdx]: nextKey
    })
}

export function syncDubbingLoadingUiFromStore(ctx: DubbingModalCtx) {
    const S = ctx.state
    if (!ctx.props().open) return
    ctx.props().dubbingPanels.forEach((_, idx) => {
        const sid = resolveStoryboardIdForIndex(ctx, idx)
        if (!sid) return
        const panelKey = resolveDubbingPanelKey(ctx, idx)
        if (!S.genLoadingByPanelKey.get()[panelKey]) return

        const store = useCreationStore.getState()
        const persisted = findStoryboardDubbingGenTaskInScopes(store, sid, ctx.route())
        const stillFollowing = isStoryboardDubbingGenFollowActive(sid, store.step3GenVisualScopeKey())
        if (!persisted && !stillFollowing) {
            clearDubbingLoadingUiForScene(ctx, idx)
        }
    })
}

export function buildDubbingGenerateParams(
    ctx: DubbingModalCtx,
    sceneIdx: number
): StoryboardDubbingGenerateParams | null {
    const S = ctx.state
    const storyboardId = resolveStoryboardIdForIndex(ctx, sceneIdx)
    const vp = ctx.props().storyboardVideoPanels
    const vPanel = vp[sceneIdx]
    const src = getPanelStoryboardVideoUrl(vPanel) || getVideoUrl(ctx, sceneIdx)
    if (!storyboardId || !src) return null

    const draft = S.draftByIndex.get()[sceneIdx]
    const isCurrent = sceneIdx === S.currentSceneIndex.get()
    const dialogue = isCurrent ? S.draftDialogue.get().trim() : String(draft?.dialogue ?? '').trim()
    const voiceName = isCurrent ? S.draftVoiceName.get() : String(draft?.voiceName ?? '')
    const emotion = isCurrent ? S.draftEmotion.get() : String(draft?.emotion ?? translateGlobal('components.steps.edit.storyboard.dubbing.generate.ops.a18f2e95'))
    const emotionCode = String(S.emotionNameToCode.get().get(emotion) || '').trim()
    const lipSync = isCurrent ? S.draftLipSync.get() : Boolean(draft?.lipSync)
    const voiceLibraryId = isCurrent
        ? S.draftVoiceLibraryId.get() > 0
            ? S.draftVoiceLibraryId.get()
            : undefined
        : draft?.voiceLibraryId
    const voiceModelId = isCurrent
        ? S.draftVoiceModelId.get() > 0
            ? S.draftVoiceModelId.get()
            : undefined
        : draft?.voiceModelId
    const timbreCode = isCurrent ? S.draftTimbreCode.get().trim() || undefined : draft?.timbreCode

    return {
        storyboardId,
        dialogue,
        voiceName,
        voiceLibraryId,
        voiceModelId,
        timbreCode,
        emotion,
        emotionCode,
        lipSync,
        sourceVideoUrl: src
    }
}

export async function runDubbingGenerateForScene(
    ctx: DubbingModalCtx,
    sceneIdx: number,
    opts?: { resumeComposeJob?: StoryboardDubbingComposeJob; silentComplete?: boolean; referenceAudioId?: number }
) {
    const S = ctx.state
    const storyboardId = resolveStoryboardIdForIndex(ctx, sceneIdx)
    if (!storyboardId) return

    const followScope = captureCreationLiveGenScope()
    return runStoryboardDubbingGenFollowOnce(
        storyboardId,
        async () => {
            const params = buildDubbingGenerateParams(ctx, sceneIdx)
            if (params && opts?.referenceAudioId) params.referenceAudioId = opts.referenceAudioId
            const lipSync = opts?.resumeComposeJob?.lipSync ?? params?.lipSync ?? false
            if (!opts?.resumeComposeJob && !params) return

            const effectiveParams: StoryboardDubbingGenerateParams =
                params ??
                ({
                    storyboardId,
                    dialogue: '',
                    voiceName: '',
                    emotion: translateGlobal('components.steps.edit.storyboard.dubbing.generate.ops.a18f2e95'),
                    lipSync,
                    sourceVideoUrl: opts?.resumeComposeJob?.sourceVideoUrl || getVideoUrl(ctx, sceneIdx) || ''
                } satisfies StoryboardDubbingGenerateParams)

            const panelKey = resolveDubbingPanelKey(ctx, sceneIdx)
            const liveScope = followScope
            const scopeKey = liveScope.scopeKey
            const taskSessionScope = modalGenSessionScopeFromScopeKey(scopeKey)

            persistStoryboardDubbingModalGenSession(
                storyboardId,
                sceneIdx,
                scopeKey,
                opts?.resumeComposeJob
                    ? {
                        composeBatchId: opts.resumeComposeJob.composeBatchId,
                        audioRecordId: opts.resumeComposeJob.audioRecordId,
                        taskId: opts.resumeComposeJob.taskId,
                        lipSync: opts.resumeComposeJob.lipSync
                    }
                    : {lipSync: effectiveParams.lipSync},
                taskSessionScope
            )

            if (!opts?.resumeComposeJob) {
                S.generatingMetaByIndex.set({
                    ...S.generatingMetaByIndex.get(),
                    [sceneIdx]: {
                        voice: effectiveParams.voiceName,
                        emotion: effectiveParams.emotion,
                        timeLabel: formatDubTime()
                    }
                })
            }

            S.genLoadingByPanelKey.set({...S.genLoadingByPanelKey.get(), [panelKey]: true})
            if (sceneIdx === S.currentSceneIndex.get()) {
                S.selectedNavKeyByIndex.set({...S.selectedNavKeyByIndex.get(), [sceneIdx]: navKeyLoading})
            }

            const onProgress = (p: StoryboardDubbingGenerateProgress) => {
                const composeBatchId = String(
                    p.composeBatchId || opts?.resumeComposeJob?.composeBatchId || ''
                ).trim()
                const audioRecordId = Number(p.audioRecordId ?? opts?.resumeComposeJob?.audioRecordId)
                const taskId = Number(p.taskId ?? opts?.resumeComposeJob?.taskId)
                const lipSync = effectiveParams.lipSync
                const hasTask = Number.isFinite(taskId) && taskId > 0
                const hasAudio = Number.isFinite(audioRecordId) && audioRecordId > 0
                if (lipSync) {
                    if (!hasTask) return
                } else if (!composeBatchId || !hasAudio) {
                    return
                }
                const hint = String(p.message || p.stepTitle || '').trim()
                if (hint) {
                    S.lipSyncProgressHintByIndex.set({
                        ...S.lipSyncProgressHintByIndex.get(),
                        [sceneIdx]: hint
                    })
                }
                useCreationStore.getState().setStoryboardDubbingGenTask(
                    storyboardId,
                    {
                        composeBatchId,
                        ...(hasAudio ? {audioRecordId} : {}),
                        ...(hasTask ? {taskId} : {}),
                        sceneIdx,
                        lipSync,
                        message: p.message,
                        stepTitle: p.stepTitle
                    },
                    scopeKey
                )
                persistStoryboardDubbingModalGenSession(
                    storyboardId,
                    sceneIdx,
                    scopeKey,
                    {
                        composeBatchId,
                        ...(hasAudio ? {audioRecordId} : {}),
                        ...(hasTask ? {taskId} : {}),
                        lipSync
                    },
                    taskSessionScope
                )
            }

            let preserveTaskOnExit = false
            try {
                const result = await runStoryboardDubbingGenerateTask({
                    params: effectiveParams,
                    resumeComposeJob: opts?.resumeComposeJob,
                    onProgress,
                    onSubmitted: ({composeBatchId, audioRecordId, taskId}) => {
                        const tid = Number(taskId)
                        const resolvedAudioRecordId = Number(audioRecordId)
                        useCreationStore.getState().setStoryboardDubbingGenTask(
                            storyboardId,
                            {
                                composeBatchId,
                                ...(Number.isFinite(resolvedAudioRecordId) && resolvedAudioRecordId > 0
                                    ? {audioRecordId: resolvedAudioRecordId}
                                    : {}),
                                ...(Number.isFinite(tid) && tid > 0 ? {taskId: tid} : {}),
                                sceneIdx,
                                lipSync: effectiveParams.lipSync
                            },
                            scopeKey
                        )
                        persistStoryboardDubbingModalGenSession(
                            storyboardId,
                            sceneIdx,
                            scopeKey,
                            {
                                composeBatchId,
                                ...(Number.isFinite(resolvedAudioRecordId) && resolvedAudioRecordId > 0
                                    ? {audioRecordId: resolvedAudioRecordId}
                                    : {}),
                                ...(Number.isFinite(tid) && tid > 0 ? {taskId: tid} : {}),
                                lipSync: effectiveParams.lipSync
                            },
                            taskSessionScope
                        )
                        suspendLateModalDubbingFollowIfScopeChanged(tid, liveScope)
                    }
                })

                if (!matchesCreationLiveGenScope(liveScope)) {
                    preserveTaskOnExit = true
                    return
                }

                if (result.ok === false) {
                    if (result.deferred) {
                        preserveTaskOnExit = true
                        return
                    }
                    if (!opts?.silentComplete) {
                        message.error(result.errorMessage || translateGlobal('components.steps.edit.storyboard.dubbing.generate.ops.817d682d'))
                    }
                    if (sceneIdx === S.currentSceneIndex.get()) {
                        S.selectedNavKeyByIndex.set({
                            ...S.selectedNavKeyByIndex.get(),
                            [sceneIdx]: navKeySource
                        })
                    }
                    return
                }

                const recordId = Number(result.lipSyncVideoRecordId)
                const item: DubbingGenItem = {
                    id:
                        Number.isFinite(recordId) && recordId > 0
                            ? `compose-${recordId}`
                            : `dub-gen-${Date.now()}-${sceneIdx}`,
                    url: result.videoUrl,
                    title: translateGlobal('components.steps.edit.storyboard.dubbing.generate.ops.541724d0', {
                        p0: (effectiveParams.voiceName) ?? '',
                        p1: (effectiveParams.emotion) ?? '',
                        p2: (formatDubTime()) ?? ''
                    }),
                    dialogue: effectiveParams.dialogue,
                    voiceName: effectiveParams.voiceName,
                    emotion: effectiveParams.emotion
                }
                S.genHistoryByIndex.set({
                    ...S.genHistoryByIndex.get(),
                    [sceneIdx]: [...(S.genHistoryByIndex.get()[sceneIdx] || []), item]
                })
                const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.route())
                if (saveCtx) {
                    clearProjectStoryboardRecordCache(saveCtx)
                    void ctx.refreshHeaderTabs(true)
                    await refreshServerVideoRecords(ctx, sceneIdx, {force: true})
                }
                if (sceneIdx === S.currentSceneIndex.get()) {
                    const hist = S.genHistoryByIndex.get()[sceneIdx] || []
                    const synced =
                        hist.find((h) => h.url === item.url) || hist.find((h) => h.id === item.id) || item
                    S.selectedNavKeyByIndex.set({
                        ...S.selectedNavKeyByIndex.get(),
                        [sceneIdx]: synced.id
                    })
                    if (!opts?.silentComplete) {
                        message.success(
                            effectiveParams.lipSync
                                ? translateGlobal('components.steps.edit.storyboard.dubbing.generate.ops.c6e91653')
                                : translateGlobal('components.steps.edit.storyboard.dubbing.generate.ops.eb1ecbd0')
                        )
                    }
                }
            } finally {
                if (!preserveTaskOnExit) {
                    const nextHint = {...S.lipSyncProgressHintByIndex.get()}
                    delete nextHint[sceneIdx]
                    S.lipSyncProgressHintByIndex.set(nextHint)
                    useCreationStore.getState().clearStoryboardDubbingGenTask(storyboardId, scopeKey)
                    clearStoryboardDubbingModalGenSession(taskSessionScope)
                    clearDubbingLoadingUiForScene(ctx, sceneIdx)
                }
                notifyStoryboardDubbingGenSettled(storyboardId, scopeKey)
            }
        },
        followScope.scopeKey
    )
}

export async function restoreStoryboardDubbingGenerateIfNeeded(
    ctx: DubbingModalCtx,
    sceneIdx: number
) {
    const S = ctx.state
    if (!ctx.props().open) return
    const storyboardId = resolveStoryboardIdForIndex(ctx, sceneIdx)
    if (!storyboardId) return

    const store = useCreationStore.getState()
    const persisted = findStoryboardDubbingGenTaskInScopes(store, storyboardId, ctx.route())
    const sessionScope = storyboardDubbingModalSessionScope()
    const session = readStoryboardDubbingModalGenSession(sessionScope)
    const composeJob = resolveComposeJobFromDubbingSnapshots(persisted, session, storyboardId)
    if (!composeJob) {
        store.clearStoryboardDubbingGenTask(storyboardId)
        return
    }
    if (isStoryboardDubbingGenFollowActive(storyboardId, store.step3GenVisualScopeKey())) {
        return
    }

    const panelKey = resolveDubbingPanelKey(ctx, sceneIdx)
    S.genLoadingByPanelKey.set({...S.genLoadingByPanelKey.get(), [panelKey]: true})
    if (sceneIdx === S.currentSceneIndex.get()) {
        S.selectedNavKeyByIndex.set({...S.selectedNavKeyByIndex.get(), [sceneIdx]: navKeyLoading})
    }

    const gen = ++ctx.resumeDubbingFollowGen.current
    const ongoingJob = await resolveOngoingComposeDubbingJob(composeJob)
    if (gen !== ctx.resumeDubbingFollowGen.current) return

    if (!ongoingJob) {
        const latestStore = useCreationStore.getState()
        latestStore.clearStoryboardDubbingGenTask(storyboardId)
        clearStoryboardDubbingModalGenSession(sessionScope)
        clearDubbingLoadingUiForScene(ctx, sceneIdx)
        notifyStoryboardDubbingGenSettled(storyboardId, latestStore.step3GenVisualScopeKey())
        return
    }

    const params = buildDubbingGenerateParams(ctx, sceneIdx)
    await runDubbingGenerateForScene(ctx, sceneIdx, {
        resumeComposeJob: {
            composeBatchId: ongoingJob.composeBatchId,
            audioRecordId: ongoingJob.audioRecordId,
            taskId: ongoingJob.taskId,
            lipSync: composeJob.lipSync ?? params?.lipSync ?? false,
            sourceVideoUrl: params?.sourceVideoUrl || getVideoUrl(ctx, sceneIdx) || ''
        },
        silentComplete: true
    })
}

export function suspendOtherStoryboardDubbingModalFollows(
    ctx: DubbingModalCtx,
    keepStoryboardId: number | null
) {
    const store = useCreationStore.getState()
    const scopeKey = store.step3GenVisualScopeKey()
    const keepKey = keepStoryboardId != null && keepStoryboardId > 0 ? String(keepStoryboardId) : ''
    const activeFollows: Array<{ tabKey: string; taskId: number }> = []
    for (const sid of listActiveStoryboardDubbingGenFollowIds(scopeKey)) {
        const task = findStoryboardDubbingGenTaskInScopes(store, sid, ctx.route())
        const tid = Number(task?.taskId)
        if (!Number.isFinite(tid) || tid <= 0) continue
        activeFollows.push({tabKey: String(sid), taskId: tid})
    }
    const toSuspend = listModalTabFollowsToSuspend({
        currentTabKey: keepKey,
        activeFollows
    })
    for (const tid of toSuspend) {
        suspendTaskSseFollow(tid)
    }
    for (const sid of listActiveStoryboardDubbingGenFollowIds(scopeKey)) {
        if (keepStoryboardId != null && sid === keepStoryboardId) continue
        releaseStoryboardDubbingGenFollow(sid, scopeKey)
    }
}

export function handleStoryboardDubbingGenSettledEvent(ctx: DubbingModalCtx, event: Event) {
    if (!ctx.props().open) return
    const detail = (event as CustomEvent<{ storyboardId?: number; scopeKey?: string }>).detail
    const settledScopeKey = String(detail?.scopeKey || '').trim()
    if (
        settledScopeKey &&
        settledScopeKey !== useCreationStore.getState().step3GenVisualScopeKey()
    ) {
        return
    }
    const settledSid = Number(detail?.storyboardId)
    if (Number.isFinite(settledSid) && settledSid > 0) {
        ctx.props().dubbingPanels.forEach((_, idx) => {
            if (resolveStoryboardIdForIndex(ctx, idx) === settledSid) {
                clearDubbingLoadingUiForScene(ctx, idx)
            }
        })
        return
    }
    syncDubbingLoadingUiFromStore(ctx)
}
