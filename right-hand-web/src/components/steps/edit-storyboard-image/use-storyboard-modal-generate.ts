'use client'

import {useLocale} from '@/locales'
import {useEffect, useRef} from 'react'
import {resolveCurrentStep4LiveGenScopeBlobs} from '@/hooks/use-creation-store-hydration'
import {
    isStoryboardImageTaskOngoing,
    runStoryboardImageGenerateTask,
    STORYBOARD_IMAGE_GEN_SSE_COMPLETE_EVENT,
    STORYBOARD_IMAGE_GEN_SSE_TERMINAL_EVENT
} from '@/hooks/use-storyboard-image-generate-task'
import type {StoryboardRecordRow} from '@/types/business-api'
import {isModalImageGenUserDismissed, readModalImageGenSession} from '@/utils/storyboard-image-modal-gen-session'
import {activeStoryboardImageModalGenFollowIds} from '@/utils/storyboard-image-modal-owned-follow'
import {findPendingStoryboardRecordId, findPendingStoryboardRecordTaskId} from '@/utils/storyboard-record-pending'
import {createStoryboardModalGenerateCore} from './storyboard-modal-generate-core'
import type {EditStoryboardImageModalCtx} from './types'

const activeStoryboardImageFollowStoryboardIds = activeStoryboardImageModalGenFollowIds

export interface StoryboardModalGenerateApi {
    showStoryboardGenerateOverlay: () => boolean
    showCanvasImageGenMask: () => boolean
    sceneImageGenMaskText: () => string
    showStoryboardGenerateButtonLoading: () => boolean
    storyboardGenerateOverlayText: () => string
    handleStartGenerate: () => Promise<void>
    runStoryboardImageGenerateForScene: (
        sceneIdx: number,
        opts: {
            submitBody?: Parameters<typeof runStoryboardImageGenerateTask>[0]['body']
            resumeTaskId?: number
            resumeRecordId?: number | null
            beforeCount?: number
            progressSubmitText?: string
            silentComplete?: boolean
        }
    ) => Promise<void>
    restoreStoryboardImageGenerateIfNeeded: (sceneIdx: number) => Promise<void>
}

export function useStoryboardModalGenerate(
    ctx: EditStoryboardImageModalCtx
): StoryboardModalGenerateApi {
    const locale = useLocale()
    const {
        handleStartGenerate,
        runStoryboardImageGenerateForScene,
        sceneImageGenMaskText,
        showCanvasImageGenMask,
        showStoryboardGenerateButtonLoading,
        showStoryboardGenerateOverlay,
        storyboardGenerateOverlayText
    } = createStoryboardModalGenerateCore(ctx, locale)

    async function restoreStoryboardImageGenerateIfNeeded(sceneIdx: number) {
        const storyboardId = ctx.sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) return
        if (!ctx.shouldRestoreStoryboardImageGenerate(sceneIdx)) return
        if (!ctx.isModalImageGenOwnerScene(sceneIdx)) {
            ctx.clearLocalGeneratingPlaceholdersForScene(sceneIdx)
            return
        }

        ctx.primeStoryboardImageLoadingUi(sceneIdx)

        if (activeStoryboardImageFollowStoryboardIds.has(storyboardId)) {
            return
        }

        const gen = ++ctx.resumeStoryboardImageFollowGen.current

        let rows: StoryboardRecordRow[] = []
        try {
            rows = await ctx.fetchImageRecordsForStoryboard(storyboardId)
        } catch {
        }

        if (gen !== ctx.resumeStoryboardImageFollowGen.current) return

        if (!ctx.shouldRestoreStoryboardImageGenerate(sceneIdx)) return

        const persisted = ctx.getModalImageGenTask(storyboardId)
        const session = ctx.readSessionForScene(sceneIdx)
        if (persisted?.kind === 'dialogue' || ctx.isCanvasOverlayModalTask(persisted)) return
        if (session?.tab === 'dialogue' || ctx.isModalOverlaySessionTab(session?.tab)) return

        const taskIdFromRecord = findPendingStoryboardRecordTaskId(rows)
        const recordIdFromRecord = findPendingStoryboardRecordId(rows)
        const sessionTaskId = ctx.isModalStoryboardGenerateSession(session)
            ? (session?.taskId ?? null)
            : null
        const taskId = persisted?.taskId ?? sessionTaskId ?? taskIdFromRecord ?? null

        if (!taskId) {
            if (ctx.hasModalImageGenPendingState(storyboardId)) {
                ctx.primeStoryboardImageLoadingUi(sceneIdx)
                return
            }
            ctx.clearModalStoryboardImageLoadingUi(storyboardId, sceneIdx)
            return
        }

        const ongoing = await isStoryboardImageTaskOngoing(taskId)
        if (gen !== ctx.resumeStoryboardImageFollowGen.current) return

        if (!ongoing) {
            if (ctx.hasModalImageGenPendingState(storyboardId)) {
                ctx.primeStoryboardImageLoadingUi(sceneIdx)
                await runStoryboardImageGenerateForScene(sceneIdx, {
                    resumeTaskId: taskId,
                    resumeRecordId: recordIdFromRecord,
                    silentComplete: true
                })
                return
            }
            ctx.clearModalStoryboardImageLoadingUi(storyboardId, sceneIdx)
            return
        }

        await runStoryboardImageGenerateForScene(sceneIdx, {
            resumeTaskId: taskId,
            resumeRecordId: recordIdFromRecord,
            silentComplete: true
        })
    }

    async function applyModalStoryboardImageGenSseComplete(detail: {
        taskId?: number
        storyboardId?: number
        recordId?: number | null
        recordIds?: number[]
        items?: Array<{ recordId?: number; imageId?: number; storyboardId?: number }>
    }) {
        const taskId = Number(detail?.taskId)
        if (!Number.isFinite(taskId) || taskId <= 0) return

        let storyboardId = Number(detail?.storyboardId)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) {
            const fromItem = detail?.items?.find((it) => Number(it?.storyboardId) > 0)
            storyboardId = Number(fromItem?.storyboardId)
        }
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) return
        if (activeStoryboardImageFollowStoryboardIds.has(storyboardId)) return

        const task = ctx.getModalImageGenTask(storyboardId)
        if (ctx.isDialogueModalTask(task) || ctx.isCanvasOverlayModalTask(task)) return

        const session = readModalImageGenSession(ctx.storyboardImageModalSessionScope())
        const sessionMatches =
            session?.storyboardId === storyboardId &&
            (session.tab === 'generate' || !session.tab) &&
            !isModalImageGenUserDismissed(storyboardId, ctx.storyboardImageModalSessionScope())
        const taskMatches = task?.taskId === taskId && task?.kind !== 'dialogue'
        const sessionTaskMatches = sessionMatches && session?.taskId === taskId
        if (!taskMatches && !sessionTaskMatches) return

        const sceneIdx = ctx.resolveModalImageGenOwnerSceneIdx(storyboardId) ?? session?.sceneIdx
        if (sceneIdx == null || sceneIdx < 0 || !ctx.isModalImageGenOwnerScene(sceneIdx)) return
        if (!ctx.hasModalImageGenPendingState(storyboardId)) return

        ctx.clearModalStoryboardImageLoadingUi(storyboardId, sceneIdx)
        const items = detail.items?.filter(item => !item.storyboardId || Number(item.storyboardId) === storyboardId)
        await ctx.refreshSceneRecordsAfterTask(storyboardId,
            items?.length ? {items} : detail)
    }

    function resolveStoryboardIdForImageGenTask(taskId: number): number | null {
        const tid = Number(taskId)
        if (!Number.isFinite(tid) || tid <= 0) return null
        for (const {blob} of resolveCurrentStep4LiveGenScopeBlobs(ctx.store(), ctx.route())) {
            for (const [sidRaw, snap] of Object.entries(
                blob.storyboardImageGenTasksByStoryboardId || {}
            )) {
                if (Number((snap as { taskId?: number }).taskId) === tid) {
                    const sid = Number(sidRaw)
                    if (Number.isFinite(sid) && sid > 0) return sid
                }
            }
        }
        const session = readModalImageGenSession(ctx.storyboardImageModalSessionScope())
        if (session?.taskId === tid) return session.storyboardId
        return null
    }

    async function applyModalStoryboardImageGenSseTerminal(detail: {
        taskId?: number
        storyboardId?: number
        ok?: boolean
        errorMessage?: string
    }) {
        if (detail?.ok) return
        const taskId = Number(detail?.taskId)
        if (!Number.isFinite(taskId) || taskId <= 0) return

        let storyboardId = Number(detail?.storyboardId)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) {
            storyboardId = Number(resolveStoryboardIdForImageGenTask(taskId) ?? 0)
        }
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) return
        if (activeStoryboardImageFollowStoryboardIds.has(storyboardId)) return

        const task = ctx.getModalImageGenTask(storyboardId)
        if (ctx.isDialogueModalTask(task) || ctx.isCanvasOverlayModalTask(task)) return

        const session = readModalImageGenSession(ctx.storyboardImageModalSessionScope())
        const sessionMatches =
            session?.storyboardId === storyboardId &&
            (session.tab === 'generate' || !session.tab) &&
            !isModalImageGenUserDismissed(storyboardId, ctx.storyboardImageModalSessionScope())
        const taskMatches = task?.taskId === taskId && task?.kind !== 'dialogue'
        const sessionTaskMatches = sessionMatches && session?.taskId === taskId
        if (!taskMatches && !sessionTaskMatches) return

        const sceneIdx = ctx.resolveModalImageGenOwnerSceneIdx(storyboardId) ?? session?.sceneIdx
        if (sceneIdx == null || sceneIdx < 0) {
            ctx.clearStoryboardPanelImageGenerating(storyboardId)
            ctx.clearModalStoryboardImageGenTaskEverywhere(storyboardId)
            return
        }

        ctx.clearModalStoryboardImageLoadingUi(storyboardId, sceneIdx)
        await ctx.refreshSceneRecordsAfterTask(storyboardId, {})
    }

    const applyCompleteRef = useRef(applyModalStoryboardImageGenSseComplete)
    applyCompleteRef.current = applyModalStoryboardImageGenSseComplete
    const applyTerminalRef = useRef(applyModalStoryboardImageGenSseTerminal)
    applyTerminalRef.current = applyModalStoryboardImageGenSseTerminal

    useEffect(() => {
        if (typeof window === 'undefined') return

        function handleStoryboardImageGenSseCompleteEvent(event: Event) {
            if (!ctx.props().open) return
            const detail = (event as CustomEvent).detail as Parameters<
                typeof applyModalStoryboardImageGenSseComplete
            >[0]
            void applyCompleteRef.current(detail)
        }

        function handleStoryboardImageGenSseTerminalEvent(event: Event) {
            const detail = (event as CustomEvent).detail as Parameters<
                typeof applyModalStoryboardImageGenSseTerminal
            >[0]
            void applyTerminalRef.current(detail)
        }

        window.addEventListener(
            STORYBOARD_IMAGE_GEN_SSE_COMPLETE_EVENT,
            handleStoryboardImageGenSseCompleteEvent
        )
        window.addEventListener(
            STORYBOARD_IMAGE_GEN_SSE_TERMINAL_EVENT,
            handleStoryboardImageGenSseTerminalEvent
        )
        return () => {
            window.removeEventListener(
                STORYBOARD_IMAGE_GEN_SSE_COMPLETE_EVENT,
                handleStoryboardImageGenSseCompleteEvent
            )
            window.removeEventListener(
                STORYBOARD_IMAGE_GEN_SSE_TERMINAL_EVENT,
                handleStoryboardImageGenSseTerminalEvent
            )
        }
    }, [])

    return {
        showStoryboardGenerateOverlay,
        showCanvasImageGenMask,
        sceneImageGenMaskText,
        showStoryboardGenerateButtonLoading,
        storyboardGenerateOverlayText,
        handleStartGenerate,
        runStoryboardImageGenerateForScene,
        restoreStoryboardImageGenerateIfNeeded
    }
}
