'use client'

import {useTranslation} from '@/locales'
import {captureCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {
    applyCreationStoreScopeLiveGenFromRoute,
    clearStoryboardImageGenTaskInAllScopes,
    findStoryboardImageGenTaskInScopes,
    waitForCreationStoreHydrated
} from '@/hooks/use-creation-store-hydration'
import {buildModalTaskOverlayKey, matchesModalTaskOverlayKey} from '@/hooks/use-modal-task-scope'
import {suspendTaskSseFollow} from '@/hooks/use-task-sse-follow'
import {useCreationStore} from '@/stores/canvas/creation'
import {type ModalGenSessionScope} from '@/utils/modal-gen-session-scope'
import {listModalTabFollowsToSuspend} from '@/utils/modal-tab-sse-mutex'
import {
    clearModalImageGenSession,
    clearModalImageGenUserDismissed,
    isModalImageGenUserDismissed,
    markModalImageGenUserDismissed,
    type ModalImageGenSessionTab,
    persistModalImageGenSession,
    readModalImageGenSession
} from '@/utils/storyboard-image-modal-gen-session'
import {
    activeStoryboardImageModalDialogueFollowIds,
    activeStoryboardImageModalGenFollowIds,
    activeStoryboardImageModalOverlayFollowIds,
    releaseStoryboardImageModalLiveOwned
} from '@/utils/storyboard-image-modal-owned-follow'
import {formatTaskSseLiveText, formatTaskSseLiveTextWithCounts} from '@/utils/task-sse-progress-text'
import {
    appendLocalGeneratingPlaceholder,
    isModalOverlaySessionTab,
    removeLocalGeneratingPlaceholders
} from './session-placeholders'
import {createStoryboardModalSessionCore} from './storyboard-modal-session-core'
import type {EditStoryboardImageModalCtx} from './types'

const activeStoryboardImageFollowStoryboardIds = activeStoryboardImageModalGenFollowIds
const activeDialogueFollowStoryboardIds = activeStoryboardImageModalDialogueFollowIds
const activeCanvasOverlayFollowStoryboardIds = activeStoryboardImageModalOverlayFollowIds

export interface StoryboardModalSessionStateApi {
    storyboardImageModalSessionScope: () => ModalGenSessionScope | null
    resolveStoryboardIdForSceneIndex: (sceneIdx: number) => string
    overlayKeyParts: (
        sceneIdx: number,
        imgIdx: number,
        taskKind: string
    ) => {
        editorScopeKey: string
        sceneIdx: number
        entityId: string
        itemIdx: number
        taskKind: string
    }
    getModalImageGenTask: (
        storyboardId: number
    ) => ReturnType<typeof findStoryboardImageGenTaskInScopes>
    isDialogueModalTask: (task: ReturnType<typeof findStoryboardImageGenTaskInScopes>) => boolean
    isCanvasOverlayModalTask: (
        task: ReturnType<typeof findStoryboardImageGenTaskInScopes> | null | undefined
    ) => boolean
    sceneHasCompletedGeneratedImage: (sceneIdx: number) => boolean
    hasActiveModalImageGenSession: (storyboardId: number) => boolean
    clearStoryboardPanelImageGenerating: (storyboardId: number) => void
    readSessionForScene: (sceneIdx: number) => ReturnType<typeof readModalImageGenSession>
    isModalOverlaySessionTab: (tab?: ModalImageGenSessionTab) => boolean
    isModalStoryboardGenerateSession: (
        session: ReturnType<typeof readModalImageGenSession>
    ) => boolean
    shouldRestoreStoryboardImageGenerate: (sceneIdx: number) => boolean
    clearStaleStoryboardGenUiForScene: (sceneIdx: number) => void
    isStoryboardImageGenerationInProgress: (storyboardId: number) => boolean
    isDialogueGenerationInProgress: (storyboardId: number) => boolean
    isModalOverlayGenerationInProgress: (storyboardId: number) => boolean
    sceneStoryboardIdNum: (sceneIdx: number) => number | null
    resolveModalImageGenOwnerSceneIdx: (storyboardId: number) => number | null
    isModalImageGenOwnerScene: (sceneIdx: number) => boolean
    hasModalImageGenPendingState: (storyboardId: number) => boolean
    isAnyModalGenerationPendingForScene: (sceneIdx: number) => boolean
    syncModalImageGenSessionTaskId: (
        storyboardId: number,
        sceneIdx: number,
        taskId: number,
        extra?: { tab?: ModalImageGenSessionTab; imageIdx?: number },
        sessionScope?: ModalGenSessionScope | null,
        scopeKey?: string
    ) => void
    suspendLateModalImageFollowIfScopeChanged: (
        taskId: number,
        taskScope: ReturnType<typeof captureCreationLiveGenScope>
    ) => void
    isSceneModalImageGenerating: (sceneIdx: number) => boolean
    clearStaleModalGeneratingPlaceholders: () => void
    removeLocalGeneratingPlaceholders: (images: any[]) => any[]
    appendLocalGeneratingPlaceholder: (next: any[], sid: number) => any[]
    ensureGeneratingPlaceholderImage: (sceneIdx: number) => void
    ensureOverlayGeneratingPlaceholderImage: (sceneIdx: number) => void
    clearLocalGeneratingPlaceholdersForScene: (sceneIdx: number) => void
    finalizeMappedImagesWhileGenerating: (sceneIdx: number, mapped: any[]) => any[]
    isModalStoryboardImageUiActive: (
        storyboardId: number | null | undefined,
        sceneIdx?: number
    ) => boolean
    clearModalStoryboardImageGenTaskEverywhere: (storyboardId: number) => void
    clearModalStoryboardImageLoadingUi: (storyboardId: number, sceneIdx: number) => void
    clearModalDialogueLoadingUi: (storyboardId: number, sceneIdx: number, imageIdx: number) => void
    dismissModalDialogueUi: (storyboardId: number, sceneIdx: number, imageIdx: number) => void
    dismissModalStoryboardImageUi: (storyboardId: number, sceneIdx: number) => void
    primeCanvasOverlayFromSession: (sceneIdx: number) => void
    ensureModalSessionFromStoreTask: (sceneIdx: number) => void
    ensureModalLoadingRestored: (sceneIdx: number) => Promise<void>
    isStoryboardPanelImageGenerating: (storyboardId: number | null | undefined) => boolean
    primeStoryboardImageLoadingUi: (sceneIdx: number) => void
    primeDialogueLoadingUi: (sceneIdx: number) => void
    suspendOtherStoryboardImageModalFollows: (keepStoryboardId: number | null) => void
}

export function useStoryboardModalSessionState(
    ctx: EditStoryboardImageModalCtx
): StoryboardModalSessionStateApi {
    const translate = useTranslation()
    const sessionCore = createStoryboardModalSessionCore(ctx)
    const {
        storyboardImageModalSessionScope,
        resolveStoryboardIdForSceneIndex,
        overlayKeyParts,
        getModalImageGenTask,
        isDialogueModalTask,
        isCanvasOverlayModalTask,
        sceneHasCompletedGeneratedImage,
        hasActiveModalImageGenSession,
        clearStoryboardPanelImageGenerating,
        readSessionForScene,
        isModalStoryboardGenerateSession,
        shouldRestoreStoryboardImageGenerate,
        clearStaleStoryboardGenUiForScene,
        isStoryboardImageGenerationInProgress,
        isDialogueGenerationInProgress,
        isModalOverlayGenerationInProgress,
        sceneStoryboardIdNum,
        resolveModalImageGenOwnerSceneIdx,
        isModalImageGenOwnerScene,
        hasModalImageGenPendingState,
        isAnyModalGenerationPendingForScene,
        syncModalImageGenSessionTaskId,
        suspendLateModalImageFollowIfScopeChanged,
        isSceneModalImageGenerating,
        clearStaleModalGeneratingPlaceholders,
        ensureGeneratingPlaceholderImage,
        ensureOverlayGeneratingPlaceholderImage,
        clearLocalGeneratingPlaceholdersForScene,
        finalizeMappedImagesWhileGenerating
    } = sessionCore

    function isModalStoryboardImageUiActive(
        storyboardId: number | null | undefined,
        sceneIdx?: number
    ): boolean {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return false
        if (isModalImageGenUserDismissed(sid, storyboardImageModalSessionScope())) return false
        const task = getModalImageGenTask(storyboardId as number)
        if (isDialogueModalTask(task) || isCanvasOverlayModalTask(task)) return false
        if (activeStoryboardImageFollowStoryboardIds.has(sid)) return true
        if (task) return true
        if (
            hasActiveModalImageGenSession(storyboardId as number) &&
            readModalImageGenSession(storyboardImageModalSessionScope())?.tab !== 'dialogue' &&
            !isModalOverlaySessionTab(readModalImageGenSession(storyboardImageModalSessionScope())?.tab)
        ) {
            return true
        }
        if (
            sceneIdx != null &&
            matchesModalTaskOverlayKey(
                ctx.storyboardGenerateTargetKey.get(),
                overlayKeyParts(sceneIdx, -1, 'storyboard-gen')
            )
        ) {
            return true
        }
        return false
    }

    function clearModalStoryboardImageGenTaskEverywhere(storyboardId: number) {
        clearStoryboardImageGenTaskInAllScopes(ctx.store(), storyboardId, ctx.route())
    }

    function clearModalStoryboardImageLoadingUi(storyboardId: number, sceneIdx: number) {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return

        clearModalStoryboardImageGenTaskEverywhere(sid)
        clearModalImageGenSession(storyboardImageModalSessionScope())
        clearModalImageGenUserDismissed(storyboardImageModalSessionScope())
        activeStoryboardImageFollowStoryboardIds.delete(sid)
        clearStoryboardPanelImageGenerating(sid)

        if (!activeStoryboardImageFollowStoryboardIds.size) {
            ctx.isGeneratingStoryboardImage.set(false)
        }

        const overlayKey = buildModalTaskOverlayKey(overlayKeyParts(sceneIdx, -1, 'storyboard-gen'))
        if (ctx.storyboardGenerateTargetKey.get() === overlayKey) {
            ctx.storyboardGenerateTargetKey.set('')
        }
        ctx.storyboardGenerateProgressText.set(translate('components.steps.edit.storyboard.image.use.storyboard.modal.session.state.e010c7d7'))
        clearLocalGeneratingPlaceholdersForScene(sceneIdx)
    }

    function clearModalDialogueLoadingUi(storyboardId: number, sceneIdx: number, imageIdx: number) {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return

        ctx.store().clearStoryboardImageGenTask(sid)
        clearModalImageGenSession(storyboardImageModalSessionScope())
        clearModalImageGenUserDismissed(storyboardImageModalSessionScope())
        activeDialogueFollowStoryboardIds.delete(sid)
        clearStoryboardPanelImageGenerating(sid)

        ctx.endCanvasTaskOverlay()
        clearLocalGeneratingPlaceholdersForScene(sceneIdx)
        void imageIdx
    }

    function dismissModalDialogueUi(storyboardId: number, sceneIdx: number, imageIdx: number) {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return

        markModalImageGenUserDismissed(sid, storyboardImageModalSessionScope())
        clearModalImageGenSession(storyboardImageModalSessionScope())
        releaseStoryboardImageModalLiveOwned(sid)

        const overlayKey = buildModalTaskOverlayKey(overlayKeyParts(sceneIdx, imageIdx, 'dialogue'))
        if (ctx.upscaleTargetKey.get() === overlayKey) {
            ctx.endCanvasTaskOverlay()
        }
    }

    function dismissModalStoryboardImageUi(storyboardId: number, sceneIdx: number) {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return

        markModalImageGenUserDismissed(sid, storyboardImageModalSessionScope())
        clearModalImageGenSession(storyboardImageModalSessionScope())
        releaseStoryboardImageModalLiveOwned(sid)

        if (!activeStoryboardImageFollowStoryboardIds.size) {
            ctx.isGeneratingStoryboardImage.set(false)
        }

        const overlayKey = buildModalTaskOverlayKey(overlayKeyParts(sceneIdx, -1, 'storyboard-gen'))
        if (ctx.storyboardGenerateTargetKey.get() === overlayKey) {
            ctx.storyboardGenerateTargetKey.set('')
        }
        ctx.storyboardGenerateProgressText.set(translate('components.steps.edit.storyboard.image.use.storyboard.modal.session.state.e010c7d7'))
    }

    function primeCanvasOverlayFromSession(sceneIdx: number) {
        const session = readSessionForScene(sceneIdx)
        if (!session || !isModalOverlaySessionTab(session.tab)) return

        const imageIdx = session.imageIdx ?? ctx.currentImageIndex.get()
        const tab = session.tab as Extract<
            ModalImageGenSessionTab,
            'upscale' | 'multiangle' | 'ninegrid'
        >
        const defaultText =
            tab === 'upscale' ? translate('components.steps.edit.storyboard.image.use.storyboard.modal.session.state.0970b0f4') : tab === 'ninegrid' ? translate('components.steps.edit.storyboard.image.use.storyboard.modal.session.state.1771cce8') : translate('components.steps.edit.storyboard.image.use.storyboard.modal.session.state.be0c3b60')

        if (sceneIdx === ctx.currentSceneIndex.get()) {
            ctx.currentImageIndex.set(imageIdx)
        }

        ctx.beginCanvasTaskOverlay(sceneIdx, imageIdx, tab, defaultText, {persistSession: false})
    }

    function ensureModalSessionFromStoreTask(sceneIdx: number) {
        if (readSessionForScene(sceneIdx)) return
        const storyboardId = sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) return
        const task = getModalImageGenTask(storyboardId)
        if (!task) return
        const tab: ModalImageGenSessionTab =
            task.kind === 'dialogue'
                ? 'dialogue'
                : task.kind === 'upscale'
                    ? 'upscale'
                    : task.kind === 'ninegrid'
                        ? 'ninegrid'
                        : task.kind === 'multiangle'
                            ? 'multiangle'
                            : 'generate'
        persistModalImageGenSession(storyboardId, sceneIdx, ctx.store().step3GenVisualScopeKey(), {
            tab,
            imageIdx: task.imageIdx,
            taskId: task.taskId
        })
    }

    async function ensureModalLoadingRestored(sceneIdx: number) {
        await waitForCreationStoreHydrated(ctx.store(), ctx.route())
        applyCreationStoreScopeLiveGenFromRoute(useCreationStore.getState(), ctx.route())
        ensureModalSessionFromStoreTask(sceneIdx)
        clearStaleModalGeneratingPlaceholders()
        if (!isModalImageGenOwnerScene(sceneIdx)) return
        primeStoryboardImageLoadingUi(sceneIdx)
        primeDialogueLoadingUi(sceneIdx)
        primeCanvasOverlayFromSession(sceneIdx)
    }

    function isStoryboardPanelImageGenerating(storyboardId: number | null | undefined): boolean {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return false
        return ctx.store().storyboardPanelImageGenStatusByStoryboardId[String(sid)] === 'generating'
    }

    function primeStoryboardImageLoadingUi(sceneIdx: number) {
        const storyboardId = sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) return
        if (isModalImageGenUserDismissed(storyboardId, storyboardImageModalSessionScope())) return
        if (!isModalImageGenOwnerScene(sceneIdx)) return

        const task = getModalImageGenTask(storyboardId)
        if (isDialogueModalTask(task) || isCanvasOverlayModalTask(task)) return

        const session = readSessionForScene(sceneIdx)
        const hasPendingTask = !!task
        const sessionActive =
            !!session &&
            session.storyboardId === storyboardId &&
            (session.tab === 'generate' || !session.tab) &&
            hasActiveModalImageGenSession(storyboardId)
        const isFollowing = activeStoryboardImageFollowStoryboardIds.has(storyboardId)
        if (!hasPendingTask && !sessionActive && !isFollowing) return

        const overlayKey = buildModalTaskOverlayKey(overlayKeyParts(sceneIdx, -1, 'storyboard-gen'))
        ctx.storyboardGenerateTargetKey.set(overlayKey)
        ctx.isGeneratingStoryboardImage.set(true)
        const creationStore = ctx.store()
        const batchLive = formatTaskSseLiveTextWithCounts(
            creationStore.storyboardImageBatchProgress,
            translate('components.steps.edit.storyboard.image.use.storyboard.modal.session.state.42209d06')
        )
        const singleLive = formatTaskSseLiveText(task || {}, '')
        if (singleLive || (creationStore.isGeneratingStoryboardImageBatch && batchLive)) {
            ctx.storyboardGenerateProgressText.set(singleLive || batchLive)
        }

        const hasGeneratingRow = (ctx.props().scenes[sceneIdx]?.images || []).some(
            (img) => img?._generating
        )
        if (!hasGeneratingRow) {
            ensureGeneratingPlaceholderImage(sceneIdx)
        }
    }

    function primeDialogueLoadingUi(sceneIdx: number) {
        const storyboardId = sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) return
        if (isModalImageGenUserDismissed(storyboardId, storyboardImageModalSessionScope())) return
        if (!isModalImageGenOwnerScene(sceneIdx)) return

        const task = getModalImageGenTask(storyboardId)
        const session = readSessionForScene(sceneIdx)
        const isDialogue = isDialogueModalTask(task) || session?.tab === 'dialogue'
        if (!isDialogue) return
        const isFollowing = activeDialogueFollowStoryboardIds.has(storyboardId)
        const sessionActive =
            !!session && session.tab === 'dialogue' && hasActiveModalImageGenSession(storyboardId)
        if (!task && !isFollowing && !sessionActive) return

        const imageIdx = task?.imageIdx ?? session?.imageIdx ?? ctx.currentImageIndex.get()
        if (sceneIdx === ctx.currentSceneIndex.get()) {
            ctx.leftActiveTab.set('dialogue')
            ctx.currentImageIndex.set(imageIdx)
        }

        ctx.upscaleTargetKey.set(
            buildModalTaskOverlayKey(overlayKeyParts(sceneIdx, imageIdx, 'dialogue'))
        )
        ctx.upscaleUiPhase.set('running')
        ctx.canvasOverlayTaskKind.set('dialogue')
        const live = formatTaskSseLiveText(task || {}, '')
        ctx.upscaleProgressText.set(live || translate('components.steps.edit.storyboard.image.use.storyboard.modal.session.state.93784d5a'))
    }

    function suspendOtherStoryboardImageModalFollows(keepStoryboardId: number | null) {
        const keepKey = keepStoryboardId != null && keepStoryboardId > 0 ? String(keepStoryboardId) : ''
        const owned = new Set<number>([
            ...activeStoryboardImageFollowStoryboardIds,
            ...activeDialogueFollowStoryboardIds,
            ...activeCanvasOverlayFollowStoryboardIds
        ])
        const activeFollows: Array<{ tabKey: string; taskId: number }> = []
        for (const sid of owned) {
            const task = getModalImageGenTask(sid)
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
        for (const sid of [...owned]) {
            if (keepStoryboardId != null && sid === keepStoryboardId) continue
            releaseStoryboardImageModalLiveOwned(sid)
        }
    }

    return {
        storyboardImageModalSessionScope,
        resolveStoryboardIdForSceneIndex,
        overlayKeyParts,
        getModalImageGenTask,
        isDialogueModalTask,
        isCanvasOverlayModalTask,
        sceneHasCompletedGeneratedImage,
        hasActiveModalImageGenSession,
        clearStoryboardPanelImageGenerating,
        readSessionForScene,
        isModalOverlaySessionTab,
        isModalStoryboardGenerateSession,
        shouldRestoreStoryboardImageGenerate,
        clearStaleStoryboardGenUiForScene,
        isStoryboardImageGenerationInProgress,
        isDialogueGenerationInProgress,
        isModalOverlayGenerationInProgress,
        sceneStoryboardIdNum,
        resolveModalImageGenOwnerSceneIdx,
        isModalImageGenOwnerScene,
        hasModalImageGenPendingState,
        isAnyModalGenerationPendingForScene,
        syncModalImageGenSessionTaskId,
        suspendLateModalImageFollowIfScopeChanged,
        isSceneModalImageGenerating,
        clearStaleModalGeneratingPlaceholders,
        removeLocalGeneratingPlaceholders,
        appendLocalGeneratingPlaceholder,
        ensureGeneratingPlaceholderImage,
        ensureOverlayGeneratingPlaceholderImage,
        clearLocalGeneratingPlaceholdersForScene,
        finalizeMappedImagesWhileGenerating,
        isModalStoryboardImageUiActive,
        clearModalStoryboardImageGenTaskEverywhere,
        clearModalStoryboardImageLoadingUi,
        clearModalDialogueLoadingUi,
        dismissModalDialogueUi,
        dismissModalStoryboardImageUi,
        primeCanvasOverlayFromSession,
        ensureModalSessionFromStoreTask,
        ensureModalLoadingRestored,
        isStoryboardPanelImageGenerating,
        primeStoryboardImageLoadingUi,
        primeDialogueLoadingUi,
        suspendOtherStoryboardImageModalFollows
    }
}
