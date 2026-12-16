'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {
    buildModalTaskOverlayKey,
    matchesAnyModalTaskOverlayKey,
    matchesModalTaskOverlayKey
} from '@/hooks/use-modal-task-scope'
import {isStoryboardImageTaskOngoing} from '@/hooks/use-storyboard-image-generate-task'
import {followStoryboardImageUpscaleTask} from '@/hooks/use-storyboard-image-upscale-task'
import {followStoryboardMultiViewGridImageTask} from '@/hooks/use-storyboard-multi-view-grid-image-task'
import {TASK_SSE_TIMEOUT_MS} from '@/hooks/use-task-sse-follow'
import {modalGenSessionScopeFromScopeKey} from '@/utils/modal-gen-session-scope'
import type {MultiAngleGeneratePayload} from '@/utils/multi-angle-camera-prompt'
import {
    clearModalImageGenSession,
    clearModalImageGenUserDismissed,
    type ModalImageGenSessionTab,
    persistModalImageGenSession
} from '@/utils/storyboard-image-modal-gen-session'
import {activeStoryboardImageModalOverlayFollowIds} from '@/utils/storyboard-image-modal-owned-follow'
import {formatTaskSseJoinedLiveText} from '@/utils/task-sse-progress-text'
import {resolveStoryboardFormImageId} from './storyboard-form-image-id'
import {createStoryboardModalCanvasActions} from './storyboard-modal-canvas-actions'
import type {EditStoryboardImageModalCtx, StoryboardCanvasOverlayTaskKind} from './types'
import {CANVAS_OVERLAY_TASK_KINDS} from './types'

const activeCanvasOverlayFollowStoryboardIds = activeStoryboardImageModalOverlayFollowIds

export interface StoryboardModalCanvasOverlayApi {
    beginCanvasTaskOverlay: (
        sceneIdx: number,
        imgIdx: number,
        taskKind: StoryboardCanvasOverlayTaskKind,
        progressText: string,
        opts?: {persistSession?: boolean}
    ) => void
    endCanvasTaskOverlay: (clearSession?: boolean) => void
    isToolbarLoadingForTaskKind: (taskKind: StoryboardCanvasOverlayTaskKind) => boolean
    showUpscaleToolbarLoading: () => boolean
    showMultiViewToolbarLoading: () => boolean
    showDialogueToolbarLoading: () => boolean
    showUpscaleRunningOverlay: () => boolean
    showUpscaleFailedOverlay: () => boolean
    showGeneratingDialogueButton: () => boolean
    clearUpscaleOverlay: () => void
    resolveCanvasOverlayTaskKind: (
        persisted: ReturnType<EditStoryboardImageModalCtx['getModalImageGenTask']>,
        sessionTab?: ModalImageGenSessionTab
    ) => Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'> | null
    clearModalCanvasOverlayLoadingUi: (
        storyboardId: number,
        sceneIdx: number,
        imageIdx: number,
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>
    ) => void
    canvasOverlayDefaultProgressText: (
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>
    ) => string
    runStoryboardCanvasOverlayFollowForScene: (
        sceneIdx: number,
        imageIdx: number,
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>,
        opts: {
            resumeTaskId: number
            beforeCount?: number
            silentComplete?: boolean
            fallbackRecordId?: number | null
        }
    ) => Promise<void>
    restoreStoryboardCanvasOverlayGenerateIfNeeded: (sceneIdx: number) => Promise<void>
    resolveStoryboardFormImageId: (payload: {
        formId?: number
        imageId?: number
        imageUrl?: string
        imageTitle?: string
    }) => Promise<number | null>
    handleUpscaleModelSelect: (payload: {modelCode: string; resolution: string; imageIndex: number}) => Promise<void>
    handleMultiAngle: (imageIndex: number) => void
    handleMultiAngleGenerate: (payload: MultiAngleGeneratePayload) => Promise<void>
    handleModifyImage: (imageIndex: number) => void
}

export function useStoryboardModalCanvasOverlay(ctx: EditStoryboardImageModalCtx): StoryboardModalCanvasOverlayApi {
    const translate = useTranslation()

    function beginCanvasTaskOverlay(
        sceneIdx: number,
        imgIdx: number,
        taskKind: StoryboardCanvasOverlayTaskKind,
        progressText: string,
        opts?: {persistSession?: boolean}
    ) {
        ctx.upscaleTargetKey.set(buildModalTaskOverlayKey(ctx.overlayKeyParts(sceneIdx, imgIdx, taskKind)))
        ctx.upscaleUiPhase.set('running')
        ctx.upscaleProgressText.set(progressText)
        ctx.canvasOverlayTaskKind.set(taskKind)

        const storyboardId = ctx.sceneStoryboardIdNum(sceneIdx)
        if (storyboardId != null) {
            ctx.ensureOverlayGeneratingPlaceholderImage(sceneIdx)
        }

        if (opts?.persistSession === false) return

        if (storyboardId == null) return
        const sessionTab: ModalImageGenSessionTab =
            taskKind === 'dialogue'
                ? 'dialogue'
                : taskKind === 'upscale'
                  ? 'upscale'
                  : taskKind === 'ninegrid'
                    ? 'ninegrid'
                    : taskKind === 'multiangle'
                      ? 'multiangle'
                      : 'generate'
        persistModalImageGenSession(storyboardId, sceneIdx, ctx.store().step3GenVisualScopeKey(), {
            tab: sessionTab,
            imageIdx: imgIdx
        })
    }

    function endCanvasTaskOverlay(clearSession = true) {
        ctx.upscaleUiPhase.set('idle')
        ctx.upscaleTargetKey.set('')
        ctx.upscaleProgressText.set(
            translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.0970b0f4')
        )
        ctx.canvasOverlayTaskKind.set(null)
        if (clearSession) {
            clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
        }
    }

    function isToolbarLoadingForTaskKind(taskKind: StoryboardCanvasOverlayTaskKind): boolean {
        if (ctx.upscaleUiPhase.get() !== 'running') return false
        return matchesModalTaskOverlayKey(
            ctx.upscaleTargetKey.get(),
            ctx.overlayKeyParts(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get(), taskKind)
        )
    }

    const showUpscaleToolbarLoading = () => isToolbarLoadingForTaskKind('upscale')

    const showMultiViewToolbarLoading = () => {
        if (ctx.upscaleUiPhase.get() !== 'running') return false
        return isToolbarLoadingForTaskKind('multiangle') || isToolbarLoadingForTaskKind('ninegrid')
    }

    const showDialogueToolbarLoading = () => isToolbarLoadingForTaskKind('dialogue')

    const showUpscaleRunningOverlay = () => {
        if (ctx.upscaleUiPhase.get() !== 'running') return false
        return matchesAnyModalTaskOverlayKey(ctx.upscaleTargetKey.get(), {
            editorScopeKey: ctx.props().editorScopeKey,
            sceneIdx: ctx.currentSceneIndex.get(),
            entityId: ctx.resolveStoryboardIdForSceneIndex(ctx.currentSceneIndex.get()),
            itemIdx: ctx.currentImageIndex.get(),
            taskKinds: [...CANVAS_OVERLAY_TASK_KINDS]
        })
    }

    const showUpscaleFailedOverlay = () => {
        if (ctx.upscaleUiPhase.get() !== 'failed') return false
        return matchesAnyModalTaskOverlayKey(ctx.upscaleTargetKey.get(), {
            editorScopeKey: ctx.props().editorScopeKey,
            sceneIdx: ctx.currentSceneIndex.get(),
            entityId: ctx.resolveStoryboardIdForSceneIndex(ctx.currentSceneIndex.get()),
            itemIdx: ctx.currentImageIndex.get(),
            taskKinds: [...CANVAS_OVERLAY_TASK_KINDS]
        })
    }

    const showGeneratingDialogueButton = () => isToolbarLoadingForTaskKind('dialogue')

    function clearUpscaleOverlay() {
        ctx.upscaleUiPhase.set('idle')
        ctx.upscaleTargetKey.set('')
        ctx.upscaleFailedMessage.set('')
        ctx.upscaleProgressText.set(
            translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.0970b0f4')
        )
        ctx.upscaleContext.current = null
        ctx.canvasOverlayTaskKind.set(null)
    }

    function resolveCanvasOverlayTaskKind(
        persisted: ReturnType<EditStoryboardImageModalCtx['getModalImageGenTask']>,
        sessionTab?: ModalImageGenSessionTab
    ): Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'> | null {
        if (persisted?.kind === 'upscale' || sessionTab === 'upscale') return 'upscale'
        if (persisted?.kind === 'ninegrid' || sessionTab === 'ninegrid') return 'ninegrid'
        if (persisted?.kind === 'multiangle' || sessionTab === 'multiangle') return 'multiangle'
        return null
    }

    function clearModalCanvasOverlayLoadingUi(
        storyboardId: number,
        sceneIdx: number,
        imageIdx: number,
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>
    ) {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return

        ctx.store().clearStoryboardImageGenTask(sid)
        clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
        clearModalImageGenUserDismissed(ctx.storyboardImageModalSessionScope())
        activeCanvasOverlayFollowStoryboardIds.delete(sid)
        ctx.clearStoryboardPanelImageGenerating(sid)
        endCanvasTaskOverlay()
        ctx.upscaleContext.current = null
        ctx.clearLocalGeneratingPlaceholdersForScene(sceneIdx)
        ctx.clearStaleStoryboardGenUiForScene(sceneIdx)
        void imageIdx
        void taskKind
    }

    function canvasOverlayDefaultProgressText(
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>
    ): string {
        if (taskKind === 'upscale')
            return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.0970b0f4')
        if (taskKind === 'ninegrid')
            return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.1771cce8')
        return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.be0c3b60')
    }

    function canvasOverlaySuccessMessage(
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>
    ): string {
        if (taskKind === 'upscale')
            return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.f610555b')
        if (taskKind === 'ninegrid')
            return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.232e7f24')
        return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.5cc78dde')
    }

    function canvasOverlayFailureMessage(
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>
    ): string {
        if (taskKind === 'upscale')
            return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.be14e1d4')
        if (taskKind === 'ninegrid')
            return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.43040847')
        return translate('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.822a47a6')
    }

    async function runStoryboardCanvasOverlayFollowForScene(
        sceneIdx: number,
        imageIdx: number,
        taskKind: Extract<StoryboardCanvasOverlayTaskKind, 'upscale' | 'multiangle' | 'ninegrid'>,
        opts: {
            resumeTaskId: number
            beforeCount?: number
            silentComplete?: boolean
            fallbackRecordId?: number | null
        }
    ) {
        const storyboardId = ctx.sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) return

        const taskScope = captureCreationLiveGenScope()
        const taskSessionScope = modalGenSessionScopeFromScopeKey(taskScope.scopeKey)

        beginCanvasTaskOverlay(sceneIdx, imageIdx, taskKind, canvasOverlayDefaultProgressText(taskKind), {
            persistSession: false
        })
        ctx.upscaleContext.current = {sceneIndex: sceneIdx, imageIndex: imageIdx}
        activeCanvasOverlayFollowStoryboardIds.add(storyboardId)

        const onProgress = (p: {percent?: number; stepTitle?: string; message?: string}) => {
            ctx.upscaleProgressText.set(
                formatTaskSseJoinedLiveText(p, '') ||
                    (typeof p.percent === 'number' ? `${Math.round(p.percent)}%` : '') ||
                    canvasOverlayDefaultProgressText(taskKind)
            )
            const task = ctx.getModalImageGenTask(storyboardId)
            if (task?.taskId) {
                ctx.store().setStoryboardImageGenTask(
                    storyboardId,
                    {
                        taskId: task.taskId,
                        sceneIdx,
                        kind: taskKind,
                        imageIdx,
                        message: p.message,
                        stepTitle: p.stepTitle
                    },
                    taskScope.scopeKey
                )
            }
        }

        try {
            let result:
                | Awaited<ReturnType<typeof followStoryboardImageUpscaleTask>>
                | Awaited<ReturnType<typeof followStoryboardMultiViewGridImageTask>>

            if (taskKind === 'upscale') {
                result = await followStoryboardImageUpscaleTask({
                    taskId: opts.resumeTaskId,
                    onProgress
                })
            } else {
                const taskLabel =
                    taskKind === 'ninegrid'
                        ? translate(
                              'components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.033303a1'
                          )
                        : translate(
                              'components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.681dbb1a'
                          )
                result = await followStoryboardMultiViewGridImageTask({
                    taskId: opts.resumeTaskId,
                    taskLabel,
                    timeoutMs: TASK_SSE_TIMEOUT_MS,
                    onProgress
                })
            }

            if (!result.ok && 'deferred' in result && result.deferred) {
                return
            }

            if (!matchesCreationLiveGenScope(taskScope)) {
                ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
                clearModalImageGenSession(taskSessionScope)
                return
            }

            if (!result.ok) {
                if (!opts.silentComplete) {
                    message.error(
                        'errorMessage' in result
                            ? result.errorMessage || canvasOverlayFailureMessage(taskKind)
                            : canvasOverlayFailureMessage(taskKind)
                    )
                }
                ctx.upscaleUiPhase.set('failed')
                ctx.canvasOverlayTaskKind.set(taskKind)
                ctx.upscaleFailedMessage.set(
                    'errorMessage' in result
                        ? result.errorMessage || canvasOverlayFailureMessage(taskKind)
                        : canvasOverlayFailureMessage(taskKind)
                )
                ctx.store().clearStoryboardImageGenTask(storyboardId)
                ctx.clearStoryboardPanelImageGenerating(storyboardId)
                ctx.clearLocalGeneratingPlaceholdersForScene(sceneIdx)
                clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
                return
            }

            clearModalCanvasOverlayLoadingUi(storyboardId, sceneIdx, imageIdx, taskKind)
            ctx.clearStaleStoryboardGenUiForScene(sceneIdx)
            await ctx.refreshSceneRecordsAfterTask(storyboardId, result, opts.beforeCount, opts.fallbackRecordId)

            if (!opts.silentComplete && matchesCreationLiveGenScope(taskScope)) {
                message.success(canvasOverlaySuccessMessage(taskKind))
            }
        } finally {
            activeCanvasOverlayFollowStoryboardIds.delete(storyboardId)
        }
    }

    async function restoreStoryboardCanvasOverlayGenerateIfNeeded(sceneIdx: number) {
        const storyboardId = ctx.sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) return
        if (!ctx.isModalImageGenOwnerScene(sceneIdx)) return

        ctx.primeCanvasOverlayFromSession(sceneIdx)

        if (activeCanvasOverlayFollowStoryboardIds.has(storyboardId)) return

        const gen = ++ctx.resumeCanvasOverlayFollowGen.current
        const persisted = ctx.getModalImageGenTask(storyboardId)
        const session = ctx.readSessionForScene(sceneIdx)
        const taskKind = resolveCanvasOverlayTaskKind(persisted, session?.tab)
        if (!taskKind) return

        const imageIdx = persisted?.imageIdx ?? session?.imageIdx ?? ctx.currentImageIndex.get()
        const taskId = persisted?.taskId ?? session?.taskId ?? null

        if (!taskId) {
            if (ctx.hasModalImageGenPendingState(storyboardId)) {
                ctx.primeCanvasOverlayFromSession(sceneIdx)
            }
            return
        }

        const ongoing = await isStoryboardImageTaskOngoing(taskId)
        if (gen !== ctx.resumeCanvasOverlayFollowGen.current) return

        const beforeCount = (ctx.props().scenes[sceneIdx]?.images || []).length

        if (!ongoing) {
            if (ctx.hasModalImageGenPendingState(storyboardId)) {
                ctx.primeCanvasOverlayFromSession(sceneIdx)
                await runStoryboardCanvasOverlayFollowForScene(sceneIdx, imageIdx, taskKind, {
                    resumeTaskId: taskId,
                    beforeCount,
                    silentComplete: true
                })
            } else {
                clearModalCanvasOverlayLoadingUi(storyboardId, sceneIdx, imageIdx, taskKind)
            }
            return
        }

        await runStoryboardCanvasOverlayFollowForScene(sceneIdx, imageIdx, taskKind, {
            resumeTaskId: taskId,
            beforeCount,
            silentComplete: true
        })
    }

    const {handleUpscaleModelSelect, handleMultiAngle, handleMultiAngleGenerate, handleModifyImage} =
        createStoryboardModalCanvasActions(ctx, {
            beginCanvasTaskOverlay,
            endCanvasTaskOverlay,
            clearUpscaleOverlay,
            clearModalCanvasOverlayLoadingUi
        })
    return {
        beginCanvasTaskOverlay,
        endCanvasTaskOverlay,
        isToolbarLoadingForTaskKind,
        showUpscaleToolbarLoading,
        showMultiViewToolbarLoading,
        showDialogueToolbarLoading,
        showUpscaleRunningOverlay,
        showUpscaleFailedOverlay,
        showGeneratingDialogueButton,
        clearUpscaleOverlay,
        resolveCanvasOverlayTaskKind,
        clearModalCanvasOverlayLoadingUi,
        canvasOverlayDefaultProgressText,
        runStoryboardCanvasOverlayFollowForScene,
        restoreStoryboardCanvasOverlayGenerateIfNeeded,
        resolveStoryboardFormImageId,
        handleUpscaleModelSelect,
        handleMultiAngle,
        handleMultiAngleGenerate,
        handleModifyImage
    }
}
