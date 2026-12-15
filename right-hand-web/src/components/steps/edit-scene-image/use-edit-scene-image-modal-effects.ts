'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef} from 'react'
import {useCreateFlowScopeChangedResume} from '@/hooks/use-create-flow-live-gen-resume'
import {suspendTaskSseFollow} from '@/hooks/use-task-sse-follow'
import {clearModalFollowLocksNotMatchingLiveGenScope} from '@/utils/live-gen-scope-isolation'
import {clearSceneImageModalUserDismissed} from '@/utils/scene-image-modal-gen-session'
import {
    drainStep3SseQueue,
    hasStep3SseSlot,
    releaseStep3SseSlot,
    requeueStep3SseItemToEnd,
    tryAcquireStep3SseSlot
} from '@/utils/step3-sse-concurrency-gate'
import {resolveFormImageEditPrefill, shouldApplyFormImageDialoguePrefill} from '@/utils/form-image-edit-prefill'
import {htmlToPlainText} from '@/utils/html-plain'
import type {EditSceneImageModalCtx, ResolvedEditSceneImageModalProps} from './types'

const GLOBAL_TASKS_UPDATED_EVENT = 'create-flow-global-tasks-updated'

export function useEditSceneImageModalEffects(
    ctx: EditSceneImageModalCtx,
    props: ResolvedEditSceneImageModalProps
) {
    const translate = useTranslation()
    const propsRef = useRef(props)
    propsRef.current = props
    const {
        activeRpsAssetId,
        activeRpsFormIds,
        lockLocalSceneImagesFromRps,
        currentSceneIndex,
        currentImageIndex,
        currentImg,
        applyCurrentFormImageEditPrefill,
        dialogueInstructionHtml,
        preserveDialogueComposer,
        switchScene,
        switchImage,
        currentSceneImages,
        resumeSceneModalFollowGen,
        sceneModalTabActivationGen,
        tabSwitchSkeleton,
        buildEditorScopeKeyForSceneIndex,
        addedImageIds,
        pendingImage,
        isSceneSplitting,
        sceneSplitTargetKey,
        sceneSplitProgressText,
        sceneTabBarRef,
        lastInitFormImageListKey
    } = ctx


    const scenesFingerprint = props.imageType === 'scene' ? JSON.stringify(props.scenes) : ''
    useEffect(() => {
        const hasRpsContext = activeRpsAssetId() != null || activeRpsFormIds().length > 0
        if (hasRpsContext) return
        if (lockLocalSceneImagesFromRps.current) return
        if (propsRef.current.imageType !== 'scene') return
        ctx.syncLocalSceneImagesFromSceneIndex(currentSceneIndex.get(), {preservePending: true})
    }, [scenesFingerprint, currentSceneIndex.value])

    const prefillImg = currentImg()
    const prefillRefsFingerprint = JSON.stringify(prefillImg?.referenceImages ?? [])
    const lastDialoguePrefillSelectionRef = useRef({sceneIndex: Number.NaN, imageIndex: Number.NaN})
    const lastDialoguePrefillOpenRef = useRef(false)
    useEffect(() => {
        const isOpen = propsRef.current.open
        const modalJustOpened = isOpen && !lastDialoguePrefillOpenRef.current
        lastDialoguePrefillOpenRef.current = isOpen
        const selectionChanged =
            lastDialoguePrefillSelectionRef.current.sceneIndex !== currentSceneIndex.value ||
            lastDialoguePrefillSelectionRef.current.imageIndex !== currentImageIndex.value
        lastDialoguePrefillSelectionRef.current = {
            sceneIndex: currentSceneIndex.value,
            imageIndex: currentImageIndex.value
        }
        const incomingPromptText = resolveFormImageEditPrefill(prefillImg).promptText
        if (
            !shouldApplyFormImageDialoguePrefill({
                modalOpen: isOpen,
                preserveComposer: preserveDialogueComposer.current,
                selectionChanged,
                modalJustOpened,
                currentInstructionPlain: htmlToPlainText(dialogueInstructionHtml.get() || ''),
                incomingPromptText
            })
        ) {
            return
        }
        applyCurrentFormImageEditPrefill()
    }, [
        props.open,
        currentSceneIndex.value,
        currentImageIndex.value,
        prefillImg?.id,
        prefillImg?.rpsImageId,
        prefillImg?.promptText,
        prefillRefsFingerprint
    ])

    useEffect(() => {
        if (props.sceneIndex !== currentSceneIndex.get()) {
            switchScene(props.sceneIndex)
        }
    }, [props.sceneIndex])

    useEffect(() => {
        const isOpen = props.open
        const imageIndex = props.initialImageIndex
        if (isOpen && typeof imageIndex === 'number' && imageIndex >= 0) {
            setTimeout(() => {
                if (currentSceneImages().length > imageIndex) {
                    currentImageIndex.set(imageIndex)
                    setTimeout(() => {
                        void switchImage(imageIndex)
                    }, 0)
                }
            }, 0)
        }
    }, [props.open, props.initialImageIndex])

    const prevOpenForCleanupRef = useRef<boolean | null>(null)
    useEffect(() => {
        const isOpen = props.open
        if (prevOpenForCleanupRef.current === isOpen) return
        const isFirst = prevOpenForCleanupRef.current === null
        prevOpenForCleanupRef.current = isOpen
        if (isFirst) return
        if (!isOpen) {
            resumeSceneModalFollowGen.current++
            sceneModalTabActivationGen.current++
            tabSwitchSkeleton.clear()
            ctx.resetSceneModalDeferredRestoreState()
            const editorScopeKey = buildEditorScopeKeyForSceneIndex(currentSceneIndex.get())
            const persisted = editorScopeKey
                ? ctx.resolvePersistedSceneModalSseTask(editorScopeKey)
                : null
            if (persisted?.taskId) {
                suspendTaskSseFollow(persisted.taskId)
                if (hasStep3SseSlot(persisted.taskId)) releaseStep3SseSlot(persisted.taskId)
            }
            for (const tid of ctx.store().step3FormImageTaskFollowTaskIds) {
                const n = Number(tid)
                if (Number.isFinite(n) && n > 0) {
                    suspendTaskSseFollow(n)
                    if (hasStep3SseSlot(n)) releaseStep3SseSlot(n)
                }
            }
            ctx.activeSceneModalFollowScopeKeys.clear()
            drainStep3SseQueue((item) => {
                if (item.owner === 'modal') {
                    requeueStep3SseItemToEnd(item)
                    return {kind: 'skipped' as const}
                }
                const acq = tryAcquireStep3SseSlot({taskId: item.taskId, owner: 'outer'})
                if (acq.kind !== 'acquired' && acq.kind !== 'already-active') return acq
                window.dispatchEvent(
                    new CustomEvent('create-flow-track-task', {detail: {taskId: item.taskId}})
                )
                return acq
            })
            addedImageIds.set(new Set())
            pendingImage.current = null
            lockLocalSceneImagesFromRps.current = false
            preserveDialogueComposer.current = false
        } else {
            ctx.resetSceneModalDeferredRestoreState()
            ctx.clearUpscaleOverlay()
            isSceneSplitting.set(false)
            sceneSplitTargetKey.set('')
            sceneSplitProgressText.set(translate('components.steps.edit.scene.image.use.edit.scene.image.modal.effects.6f5d032a'))
        }
    }, [props.open])

    const prevOpenForActivateRef = useRef<boolean | null>(null)
    useEffect(() => {
        const isOpen = props.open
        if (prevOpenForActivateRef.current === isOpen) return
        prevOpenForActivateRef.current = isOpen
        if (!isOpen) return
        clearSceneImageModalUserDismissed(ctx.sceneModalSessionScope())
        void ctx.initImageModelOptions()
        const si = propsRef.current.sceneIndex
        if (currentSceneIndex.get() !== si) {
            switchScene(si)
        } else {
            void ctx.activateSceneModalTab(si)
        }
    }, [props.open])

    const prevScenesLengthRef = useRef(props.scenes.length)
    useEffect(() => {
        if (prevScenesLengthRef.current === props.scenes.length) return
        prevScenesLengthRef.current = props.scenes.length
        if (!propsRef.current.open) return
        requestAnimationFrame(() => sceneTabBarRef.current?.refresh())

    }, [props.scenes.length])

    const prevSceneIndexRef = useRef(currentSceneIndex.value)
    useEffect(() => {
        if (prevSceneIndexRef.current === currentSceneIndex.value) return
        prevSceneIndexRef.current = currentSceneIndex.value
        if (!propsRef.current.open) return
        void ctx.activateSceneModalTab(currentSceneIndex.value)
    }, [currentSceneIndex.value])

    const rpsFormIdsFingerprint = props.open ? JSON.stringify(props.rpsFormIds ?? []) : '[]'
    const prevRpsFormIdsFingerprintRef = useRef(rpsFormIdsFingerprint)
    useEffect(() => {
        if (prevRpsFormIdsFingerprintRef.current === rpsFormIdsFingerprint) return
        prevRpsFormIdsFingerprintRef.current = rpsFormIdsFingerprint
        void (async () => {
            if (!propsRef.current.open) return
            const formIds = Array.isArray(propsRef.current.rpsFormIds) ? propsRef.current.rpsFormIds : []
            if (formIds.length === 0) return
            const key = ctx.buildInitFormImageListKey()
            if (key === lastInitFormImageListKey.current) return
            lastInitFormImageListKey.current = key
            await new Promise((r) => setTimeout(r, 0))
            await ctx.initFormImageListOnOpen()
        })()
    }, [rpsFormIdsFingerprint])

    const addedIdsFingerprint = props.open
        ? `${currentSceneIndex.value}|${JSON.stringify(props.scenes[currentSceneIndex.value]?.images ?? [])}`
        : null
    useEffect(() => {
        if (!propsRef.current.open) return
        ctx.syncAddedImageIdsFromParentScenes()
    }, [addedIdsFingerprint])

    useEffect(() => {
        if (typeof window === 'undefined') return
        if (!props.open) return
        const handleGlobalTasksUpdatedForModal = () => {
            if (!propsRef.current.open) return
            void ctx.activateSceneModalTab(currentSceneIndex.get(), {forceImageRefresh: true})
        }
        window.addEventListener(GLOBAL_TASKS_UPDATED_EVENT, handleGlobalTasksUpdatedForModal)
        return () => {
            window.removeEventListener(GLOBAL_TASKS_UPDATED_EVENT, handleGlobalTasksUpdatedForModal)
        }
    }, [props.open])

    useCreateFlowScopeChangedResume(() => {
        clearModalFollowLocksNotMatchingLiveGenScope(
            ctx.activeSceneModalFollowScopeKeys,
            ctx.currentModalLiveGenScopeKey()
        )
        if (!propsRef.current.open) return
        void ctx.activateSceneModalTab(currentSceneIndex.get(), {forceImageRefresh: true})
    })

}
