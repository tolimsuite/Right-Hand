'use client'

import {translate as translateGlobal} from '@/locales'
import {useState} from 'react'
import {findStoryboardDubbingGenTaskInScopes, waitForCreationStoreHydrated} from '@/hooks/use-creation-store-hydration'
import {
    followStoryboardDubbingComposeJob,
    followStoryboardLipSyncOnlyJob,
    type StoryboardDubbingGenerateProgress
} from '@/hooks/use-storyboard-dubbing-generate'
import {
    isStoryboardDubbingGenFollowActive,
    runStoryboardDubbingGenFollowOnce
} from '@/hooks/use-storyboard-dubbing-gen-follow-lock'
import {
    clearStoryboardDubbingModalGenSession,
    notifyStoryboardDubbingGenSettled,
    readStoryboardDubbingModalGenSession
} from '@/utils/storyboard-dubbing-modal-gen-session'
import {resolveComposeJobFromDubbingSnapshots, resolveOngoingComposeDubbingJob} from '@/utils/modal-gen-task-restore'
import type {DubbingPanel, StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import {getPanelStoryboardVideoUrl} from '@/utils/storyboard-video-cover'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import {modalGenSessionScopeFromScopeKey} from '@/utils/modal-gen-session-scope'

let restoreGeneration = 0

function formatDubTime(d = new Date()) {
    return d.toLocaleString('sv-SE').replace(' ', ' ')
}

function resolveStoryboardIdForIndex(
    index: number,
    scriptPanels: StoryboardPanel[],
    dubbingPanels: DubbingPanel[]
): number | null {
    const raw = scriptPanels[index]?.id ?? dubbingPanels[index]?.id
    const id = Number(raw)
    return Number.isFinite(id) && id > 0 ? id : null
}

function resolveSourceVideoUrl(index: number, videoPanels: StoryboardVideoPanel[]): string {
    return getPanelStoryboardVideoUrl(videoPanels[index] ?? {})
}

function createStoryboardDubbingBackgroundRestore() {
    const getStore = () => useCreationStore.getState()

    async function restoreOngoingDubbingTasks(
        dubbingPanels: DubbingPanel[],
        scriptPanels: StoryboardPanel[],
        videoPanels: StoryboardVideoPanel[],
        onPanelsUpdate: (next: DubbingPanel[]) => void
    ) {
        if (typeof window === 'undefined') return
        await waitForCreationStoreHydrated(getStore(), getRouteLikeSnapshot())
        const gen = ++restoreGeneration
        const scopeKey = getStore().step3GenVisualScopeKey()
        const sessionScope = modalGenSessionScopeFromScopeKey(scopeKey)

        for (let i = 0; i < dubbingPanels.length; i++) {
            if (gen !== restoreGeneration) return

            const storyboardId = resolveStoryboardIdForIndex(i, scriptPanels, dubbingPanels)
            if (!storyboardId) continue
            if (isStoryboardDubbingGenFollowActive(storyboardId, scopeKey)) continue

            const session = readStoryboardDubbingModalGenSession(sessionScope)
            const persisted = findStoryboardDubbingGenTaskInScopes(getStore(), storyboardId, getRouteLikeSnapshot())
            const composeJob = resolveComposeJobFromDubbingSnapshots(persisted, session, storyboardId)
            if (!composeJob) {
                if (persisted) getStore().clearStoryboardDubbingGenTask(storyboardId)
                continue
            }

            const sourceVideoUrl = resolveSourceVideoUrl(i, videoPanels)

            const ongoing = await resolveOngoingComposeDubbingJob(composeJob)
            if (gen !== restoreGeneration) return

            if (!ongoing) {
                getStore().clearStoryboardDubbingGenTask(storyboardId, scopeKey)
                clearStoryboardDubbingModalGenSession(sessionScope)
                notifyStoryboardDubbingGenSettled(storyboardId, scopeKey)
                continue
            }

            if (!sourceVideoUrl || isStoryboardDubbingGenFollowActive(storyboardId, scopeKey)) continue

            void runStoryboardDubbingGenFollowOnce(
                storyboardId,
                async () => {
                    const lipSync = composeJob.lipSync ?? false
                    const panel = dubbingPanels[i]
                    const voiceName =
                        panel?.dubbingVoiceName ||
                        translateGlobal(
                            'components.supporting.hooks.use.storyboard.dubbing.background.restore.65abf5eb'
                        )
                    const emotion =
                        panel?.dubbingEmotion ||
                        translateGlobal(
                            'components.supporting.hooks.use.storyboard.dubbing.background.restore.a18f2e95'
                        )
                    const dialogue = scriptPanels[i]?.scriptContent?.trim() || panel?.dialogue?.trim() || ''

                    const onProgress = (p: StoryboardDubbingGenerateProgress) => {
                        const composeBatchId = String(p.composeBatchId || ongoing.composeBatchId || '').trim()
                        const audioRecordId = Number(p.audioRecordId ?? ongoing.audioRecordId)
                        const taskId = Number(p.taskId ?? ongoing.taskId)
                        const hasTask = Number.isFinite(taskId) && taskId > 0
                        const hasAudio = Number.isFinite(audioRecordId) && audioRecordId > 0
                        if (lipSync) {
                            if (!hasTask) return
                        } else if (!composeBatchId || !hasAudio) {
                            return
                        }
                        getStore().setStoryboardDubbingGenTask(
                            storyboardId,
                            {
                                composeBatchId,
                                ...(hasAudio ? {audioRecordId} : {}),
                                ...(hasTask ? {taskId} : {}),
                                sceneIdx: i,
                                lipSync,
                                message: p.message,
                                stepTitle: p.stepTitle
                            },
                            scopeKey
                        )
                    }

                    try {
                        const result =
                            lipSync && !ongoing.composeBatchId
                                ? await followStoryboardLipSyncOnlyJob({
                                      params: {
                                          storyboardId,
                                          dialogue,
                                          voiceName,
                                          emotion,
                                          lipSync: true,
                                          sourceVideoUrl
                                      },
                                      taskId: Number(ongoing.taskId),
                                      audioRecordId: ongoing.audioRecordId,
                                      onProgress
                                  })
                                : await followStoryboardDubbingComposeJob({
                                      composeBatchId: ongoing.composeBatchId,
                                      audioRecordId: ongoing.audioRecordId,
                                      lipSync: false,
                                      sourceVideoUrl,
                                      storyboardId,
                                      onProgress
                                  })

                        if (result.ok === false) {
                            if (!result.deferred) {
                                getStore().clearStoryboardDubbingGenTask(storyboardId, scopeKey)
                                clearStoryboardDubbingModalGenSession(sessionScope)
                            }
                            notifyStoryboardDubbingGenSettled(storyboardId, scopeKey)
                            return
                        }

                        const recordId = Number(result.lipSyncVideoRecordId)
                        const itemId =
                            Number.isFinite(recordId) && recordId > 0
                                ? `compose-${recordId}`
                                : `dub-restore-${Date.now()}-${i}`
                        const newItem = {
                            id: itemId,
                            url: result.videoUrl,
                            title: translateGlobal(
                                'components.supporting.hooks.use.storyboard.dubbing.background.restore.541724d0',
                                {
                                    p0: voiceName ?? '',
                                    p1: emotion ?? '',
                                    p2: formatDubTime() ?? ''
                                }
                            ),
                            dialogue,
                            voiceName,
                            emotion
                        }
                        const prevPanel = dubbingPanels[i]
                        const prevHistory = prevPanel?.dubbingGenHistory || []
                        const next = dubbingPanels.map((p, idx) =>
                            idx !== i
                                ? p
                                : {
                                      ...p,
                                      dialogue: dialogue || p.dialogue,
                                      dubbingVoiceName: voiceName,
                                      dubbingEmotion: emotion,
                                      dubbingLipSyncVideoUrl: result.videoUrl,
                                      dubbingLipSyncKey: itemId,
                                      dubbingGenHistory: [...prevHistory, newItem],
                                      status: 'done' as const,
                                      storyboardDubbingConfirmed: true as const
                                  }
                        )
                        onPanelsUpdate(next)
                        getStore().clearStoryboardDubbingGenTask(storyboardId, scopeKey)
                        clearStoryboardDubbingModalGenSession(sessionScope)
                        notifyStoryboardDubbingGenSettled(storyboardId, scopeKey)
                    } catch {
                        getStore().clearStoryboardDubbingGenTask(storyboardId, scopeKey)
                        clearStoryboardDubbingModalGenSession(sessionScope)
                        notifyStoryboardDubbingGenSettled(storyboardId, scopeKey)
                    }
                },
                scopeKey
            )
        }
    }

    function cancelPendingRestore() {
        restoreGeneration += 1
    }

    return {
        restoreOngoingDubbingTasks,
        cancelPendingRestore,
        isStoryboardDubbingGenFollowActive
    }
}

export function useStoryboardDubbingBackgroundRestore() {
    const [instance] = useState(() => createStoryboardDubbingBackgroundRestore())
    return instance
}
