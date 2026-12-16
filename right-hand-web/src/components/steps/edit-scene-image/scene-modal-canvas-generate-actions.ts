import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {runFormImageGenerateCardTask} from '@/hooks/use-form-image-generate-card-task'
import {runFormImageUpscaleTask} from '@/hooks/use-form-image-upscale-task'
import {runMultiViewImageTask} from '@/hooks/use-multi-view-image-task'
import type {MultiAngleGeneratePayload} from '@/utils/multi-angle-camera-prompt'
import {formatTaskSseJoinedLiveText} from '@/utils/task-sse-progress-text'
import {isDeferredModalFollowResult} from './scene-modal-task-parsers'
import type {EditSceneImageModalCtx, SceneModalTaskOwner} from './types'

export function createSceneModalCanvasGenerateActions(ctx: EditSceneImageModalCtx) {
    async function handleSettingCardSelect(payload: {agentCode?: string; modelCode?: string; imageIndex: number}) {
        if (!ctx.isSettingCardTypeSupported()) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.002f8487')
            )
            return
        }
        if (!ctx.whiteBaseImageReadyForSettingCard()) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.0ca9563c')
            )
            return
        }

        const agentCode = String(payload.agentCode || '').trim()
        const modelCode = String(payload.modelCode || '').trim()
        if (!agentCode && !modelCode) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.bac9f814')
            )
            return
        }

        const sceneIdx = ctx.currentSceneIndex.get()
        const modalScope = ctx.captureModalScopeSnapshot(sceneIdx)
        const imgIdx = payload.imageIndex
        const img = ctx.currentSceneImages()[imgIdx] as {rpsImageId?: number} | undefined
        const imageId = Number(img?.rpsImageId)
        if (!Number.isFinite(imageId) || imageId <= 0) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.e0dcab5c')
            )
            return
        }

        ctx.beginCanvasTaskOverlay(
            sceneIdx,
            imgIdx,
            translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.6411cf44'),
            'setting-card'
        )
        let submittedTaskId: number | null = null
        let deferOverlayCleanup = false
        const liveScope = captureCreationLiveGenScope()
        const scopeKey = ctx.buildEditorScopeKeyForSceneIndex(sceneIdx)
        const taskOwner = (): SceneModalTaskOwner => ({
            editorScopeKey: scopeKey,
            taskId: submittedTaskId,
            liveGenScopeKey: liveScope.scopeKey
        })
        const clearSettingTaskUi = () => ctx.clearSceneModalTaskStateIfOwned(taskOwner(), {sceneIdx})
        try {
            let res = await runFormImageGenerateCardTask({
                imageId,
                projectId: ctx.store().currentProjectId,
                ...(agentCode ? {agentCode} : {}),
                ...(modelCode ? {modelCode} : {}),
                onSubmitted: ({taskId}) => {
                    submittedTaskId = taskId
                    ctx.persistSceneModalSseTask(sceneIdx, imgIdx, 'setting-card', taskId, {imageId})
                },
                onProgress: (p) => {
                    ctx.applyCanvasProgressIfCurrent({
                        liveGenScopeKey: liveScope.scopeKey,
                        editorScopeKey: scopeKey,
                        taskId: submittedTaskId,
                        text: formatTaskSseJoinedLiveText(
                            p,
                            translateGlobal(
                                'components.steps.edit.scene.image.scene.modal.canvas.generate.actions.6411cf44'
                            )
                        )
                    })
                }
            })
            if (res.ok === false && submittedTaskId != null) {
                res = await ctx.resolveSettingCardFollowResult(submittedTaskId, res)
            }
            if (isDeferredModalFollowResult(res)) {
                deferOverlayCleanup = true
                if (scopeKey) {
                    ctx.handleDeferredSceneModalFollow({
                        sceneIdx,
                        editorScopeKey: scopeKey,
                        liveGenScopeKey: liveScope.scopeKey,
                        errorMessage: (res as {errorMessage?: unknown}).errorMessage
                    })
                }
                return
            }
            if (!matchesCreationLiveGenScope(liveScope)) {
                ctx.clearSceneModalTaskStateIfOwned(taskOwner())
                return
            }
            if (res.ok === false) {
                clearSettingTaskUi()
                if (ctx.isSameModalScope(modalScope)) message.error(res.errorMessage)
                return
            }
            if (!res.imageUrl) {
                clearSettingTaskUi()
                if (ctx.isSameModalScope(modalScope))
                    message.success(
                        translateGlobal(
                            'components.steps.edit.scene.image.scene.modal.canvas.generate.actions.3647bbaa'
                        )
                    )
                return
            }
            ctx.clearSceneModalTaskStateIfOwned(taskOwner())
            await ctx.applySettingCardGenerateSuccess(
                {
                    imageUrl: res.imageUrl,
                    imageId: res.imageId ?? null
                },
                {taskId: submittedTaskId, isCurrent: () => ctx.isSameModalScope(modalScope)}
            )
            clearSettingTaskUi()
        } finally {
            if (
                !deferOverlayCleanup &&
                matchesCreationLiveGenScope(liveScope) &&
                ctx.canClearSceneModalTaskUi(taskOwner())
            ) {
                ctx.endCanvasTaskOverlay(sceneIdx, imgIdx)
            }
        }
    }

    const handleUpscaleModelSelect = async (payload: {modelCode: string; resolution: string; imageIndex: number}) => {
        const sceneIdx = ctx.currentSceneIndex.get()
        const index = payload.imageIndex
        const img = ctx.currentSceneImages()[index] as any
        if (!img?.url) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.911f17c9')
            )
            return
        }
        const rid = Number(img?.rpsImageId)
        let imageId: number | null = Number.isFinite(rid) && rid > 0 ? rid : null
        if (imageId == null) {
            imageId = await ctx.resolveImageIdFromFormImageList({
                formId: img?.rpsFormId,
                imageId: img?.rpsImageId,
                imageUrl: img?.url,
                imageTitle: img?.title || img?.name
            })
        }
        if (imageId == null || !Number.isFinite(imageId)) {
            message.error(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.4126a8f4')
            )
            return
        }

        const liveScope = captureCreationLiveGenScope()

        ctx.beginCanvasTaskOverlay(
            sceneIdx,
            index,
            translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.bf0798f4'),
            'upscale'
        )
        const scenesSnapshot = ctx.cloneScenesForTask()
        const taskContext = {
            sceneIndex: sceneIdx,
            imageIndex: index,
            editorScopeKey: ctx.buildEditorScopeKeyForSceneIndex(sceneIdx),
            assetId: ctx.activeRpsAssetId(),
            taskId: null as number | null
        }
        ctx.upscaleContext.current = taskContext

        let upscaleResult: Awaited<ReturnType<typeof runFormImageUpscaleTask>>
        try {
            upscaleResult = await runFormImageUpscaleTask({
                imageId,
                modelCode: payload.modelCode,
                resolution: payload.resolution,
                onSubmitted: ({taskId}) => {
                    taskContext.taskId = taskId
                    ctx.persistSceneModalSseTask(sceneIdx, index, 'upscale', taskId, {imageId})
                },
                onProgress: (p) => {
                    ctx.applyCanvasProgressIfCurrent({
                        liveGenScopeKey: liveScope.scopeKey,
                        editorScopeKey: taskContext.editorScopeKey,
                        taskId: taskContext.taskId,
                        text:
                            formatTaskSseJoinedLiveText(p, '') ||
                            (typeof p.percent === 'number' ? `${Math.round(p.percent)}%` : '') ||
                            translateGlobal(
                                'components.steps.edit.scene.image.scene.modal.canvas.generate.actions.0970b0f4'
                            )
                    })
                }
            })
        } catch (e: unknown) {
            if (ctx.upscaleContext.current === taskContext) {
                ctx.upscaleUiPhase.set('failed')
                ctx.canvasOverlayTaskKind.set(null)
                ctx.upscaleFailedMessage.set(
                    String(
                        (e as Error)?.message ||
                            translateGlobal(
                                'components.steps.edit.scene.image.scene.modal.canvas.generate.actions.27ac9c01'
                            )
                    )
                )
            }
            return
        }

        const taskCtx = taskContext
        const taskOwner: SceneModalTaskOwner = {
            editorScopeKey: taskCtx.editorScopeKey,
            taskId: taskCtx.taskId,
            liveGenScopeKey: liveScope.scopeKey
        }

        if (!matchesCreationLiveGenScope(liveScope)) {
            ctx.clearSceneModalTaskStateIfOwned(taskOwner)
            return
        }

        if (upscaleResult.ok === false && upscaleResult.deferred) {
            if (taskCtx.editorScopeKey) {
                ctx.handleDeferredSceneModalFollow({
                    sceneIdx,
                    editorScopeKey: taskCtx.editorScopeKey,
                    liveGenScopeKey: liveScope.scopeKey,
                    errorMessage: upscaleResult.errorMessage
                })
            }
            return
        }

        if (upscaleResult.ok === false) {
            const canClearTaskUi = ctx.clearSceneModalTaskStateIfOwned(taskOwner, {sceneIdx})
            if (canClearTaskUi && ctx.upscaleContext.current === taskCtx) {
                ctx.upscaleUiPhase.set('failed')
                ctx.canvasOverlayTaskKind.set(null)
                ctx.upscaleFailedMessage.set(
                    upscaleResult.errorMessage ||
                        translateGlobal(
                            'components.steps.edit.scene.image.scene.modal.canvas.generate.actions.be14e1d4'
                        )
                )
            }
            return
        }

        const canClearTaskUi = ctx.clearSceneModalTaskStateIfOwned(taskOwner, {sceneIdx})
        if (canClearTaskUi) ctx.endCanvasTaskOverlay(sceneIdx, index)
        if (ctx.upscaleContext.current === taskCtx) ctx.upscaleContext.current = null
        const sameScope =
            taskCtx.editorScopeKey === ctx.buildEditorScopeKeyForSceneIndex(ctx.currentSceneIndex.get()) &&
            taskCtx.assetId === ctx.activeRpsAssetId()
        if (canClearTaskUi) {
            if (
                sameScope &&
                ctx.currentSceneIndex.get() === taskCtx.sceneIndex &&
                ctx.localSceneImages.get()[taskCtx.imageIndex]
            ) {
                const row = ctx.localSceneImages.get()[taskCtx.imageIndex] as any
                row.url = upscaleResult.imageUrl
                row.thumbnail = upscaleResult.imageUrl
                ctx.localSceneImages.set([...ctx.localSceneImages.get()])
                ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
            } else {
                const prev = scenesSnapshot[taskCtx.sceneIndex] || {name: '', images: [] as any[]}
                const imgs = [...(prev.images || [])]
                if (imgs[taskCtx.imageIndex]) {
                    imgs[taskCtx.imageIndex] = {
                        ...imgs[taskCtx.imageIndex],
                        url: upscaleResult.imageUrl,
                        thumbnail: upscaleResult.imageUrl
                    }
                    ctx.emitSceneUpdate(taskCtx.sceneIndex, {...prev, images: imgs}, taskCtx.editorScopeKey)
                }
            }
        }
        if (canClearTaskUi && sameScope && ctx.currentSceneIndex.get() === taskCtx.sceneIndex) {
            message.success(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.f610555b')
            )
        }
    }

    const handleMultiAngle = (index: number) => {
        const img = ctx.currentSceneImages()[index]
        if (!img?.url) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.911f17c9')
            )
            return
        }
        ctx.multiAngleTargetIndex.current = index
        ctx.multiAngleImageUrl.set(img.url)
        ctx.showMultiAngleModal.set(true)
    }

    const handleMultiAngleGenerate = async (payload: MultiAngleGeneratePayload) => {
        const index = ctx.multiAngleTargetIndex.current
        if (index === null) return
        if (!ctx.currentSceneImages()[index]) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.0063c0d1')
            )
            return
        }
        const sceneIdx = ctx.currentSceneIndex.get()
        const modalScope = ctx.captureModalScopeSnapshot(sceneIdx)
        const taskScopeKey = modalScope.editorScopeKey
        const liveScope = captureCreationLiveGenScope()

        const rawImg = ctx.currentSceneImages()[index] as Record<string, unknown>
        const imageUrl = String(payload.imageUrl || rawImg?.url || rawImg?.thumbnail || '').trim()

        let formId: number | null = Number(rawImg?.rpsFormId)
        if (!Number.isFinite(formId) || formId <= 0) formId = null

        if (formId == null) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.a5332872')
            )
            return
        }

        const modelCode = String(ctx.multiViewSelectedModel()?.id || '').trim()
        if (!modelCode) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.b042ba81')
            )
            return
        }

        ctx.beginCanvasTaskOverlay(
            sceneIdx,
            index,
            translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.c9ca1899'),
            'multi-view'
        )

        let submittedTaskId: number | null = null
        const result = await runMultiViewImageTask({
            formId,
            imageUrl,
            anglePrompt: payload.multiAnglePromptConcat,
            modelCode,
            aspectRatio: ctx.dialogueSettings.get().aspectRatio || undefined,
            onSubmitted: ({taskId}) => {
                submittedTaskId = taskId
                ctx.persistSceneModalSseTask(sceneIdx, index, 'multi-view', taskId, {formId})
            },
            onProgress: (p) => {
                ctx.applyCanvasProgressIfCurrent({
                    liveGenScopeKey: liveScope.scopeKey,
                    editorScopeKey: taskScopeKey,
                    taskId: submittedTaskId,
                    text: formatTaskSseJoinedLiveText(
                        p,
                        translateGlobal(
                            'components.steps.edit.scene.image.scene.modal.canvas.generate.actions.be0c3b60'
                        )
                    )
                })
            }
        })

        if (result.ok === false && result.deferred) {
            if (taskScopeKey) {
                ctx.handleDeferredSceneModalFollow({
                    sceneIdx,
                    editorScopeKey: taskScopeKey,
                    liveGenScopeKey: liveScope.scopeKey,
                    errorMessage: result.errorMessage
                })
            }
            return
        }

        const taskOwner: SceneModalTaskOwner = {
            editorScopeKey: taskScopeKey,
            taskId: submittedTaskId,
            liveGenScopeKey: liveScope.scopeKey
        }

        if (!matchesCreationLiveGenScope(liveScope)) {
            ctx.clearSceneModalTaskStateIfOwned(taskOwner)
            return
        }

        const canClearTaskUi = ctx.clearSceneModalTaskStateIfOwned(taskOwner, {sceneIdx})
        if (canClearTaskUi) ctx.endCanvasTaskOverlay(sceneIdx, index)

        if (result.ok === false) {
            if (ctx.isSameModalScope(modalScope))
                message.error(
                    result.errorMessage ||
                        translateGlobal(
                            'components.steps.edit.scene.image.scene.modal.canvas.generate.actions.822a47a6'
                        )
                )
            return
        }
        await ctx.claimFormImagesForModal(submittedTaskId ?? 0, 'form_multi_view', {imageId: result.imageId})

        if (ctx.isSameModalScope(modalScope)) {
            await ctx.refreshFormImageListAfterTask(result.imageId, {
                isCurrent: () => ctx.isSameModalScope(modalScope)
            })
        }

        if (ctx.isSameModalScope(modalScope))
            message.success(
                translateGlobal('components.steps.edit.scene.image.scene.modal.canvas.generate.actions.5cc78dde')
            )

        if (typeof window !== 'undefined') {
            window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
        }
    }

    return {
        handleSettingCardSelect,
        handleUpscaleModelSelect,
        handleMultiAngle,
        handleMultiAngleGenerate
    }
}
