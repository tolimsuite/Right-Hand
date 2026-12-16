import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {runStoryboardImageUpscaleTask} from '@/hooks/use-storyboard-image-upscale-task'
import {runStoryboardMultiViewGridImageTask} from '@/hooks/use-storyboard-multi-view-grid-image-task'
import {modalGenSessionScopeFromScopeKey} from '@/utils/modal-gen-session-scope'
import type {MultiAngleGeneratePayload} from '@/utils/multi-angle-camera-prompt'
import {clearModalImageGenSession} from '@/utils/storyboard-image-modal-gen-session'
import {activeStoryboardImageModalOverlayFollowIds} from '@/utils/storyboard-image-modal-owned-follow'
import {formatTaskSseJoinedLiveText} from '@/utils/task-sse-progress-text'
import type {EditStoryboardImageModalCtx} from './types'
import type {StoryboardModalCanvasOverlayApi} from './use-storyboard-modal-canvas-overlay'

const activeCanvasOverlayFollowStoryboardIds = activeStoryboardImageModalOverlayFollowIds

type CanvasActionCore = Pick<
    StoryboardModalCanvasOverlayApi,
    'beginCanvasTaskOverlay' | 'endCanvasTaskOverlay' | 'clearUpscaleOverlay' | 'clearModalCanvasOverlayLoadingUi'
>

export function createStoryboardModalCanvasActions(ctx: EditStoryboardImageModalCtx, core: CanvasActionCore) {
    const {beginCanvasTaskOverlay, endCanvasTaskOverlay, clearUpscaleOverlay, clearModalCanvasOverlayLoadingUi} = core

    const handleUpscaleModelSelect = async (payload: {modelCode: string; resolution: string; imageIndex: number}) => {
        const sceneIdx = ctx.currentSceneIndex.get()
        const imageIndex = payload.imageIndex
        const img = ctx.currentSceneImages()[imageIndex] as any
        if (!img?.url) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.911f17c9')
            )
            return
        }

        const storyboardId = ctx.sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.d9e661e9')
            )
            return
        }

        const genRecordId = ctx.resolveStoryboardRecordId(img)
        if (genRecordId == null) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.3f979f9b')
            )
            return
        }

        const modelCode = String(payload.modelCode || '').trim()
        if (!modelCode) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.86eeef4e')
            )
            return
        }

        const beforeCount = (ctx.props().scenes[sceneIdx]?.images || []).length

        const taskScope = captureCreationLiveGenScope()
        const taskSessionScope = modalGenSessionScopeFromScopeKey(taskScope.scopeKey)

        beginCanvasTaskOverlay(
            sceneIdx,
            imageIndex,
            'upscale',
            translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.bf0798f4')
        )
        ctx.upscaleContext.current = {sceneIndex: sceneIdx, imageIndex}
        activeCanvasOverlayFollowStoryboardIds.add(storyboardId)

        let upscaleResult: Awaited<ReturnType<typeof runStoryboardImageUpscaleTask>>
        try {
            upscaleResult = await runStoryboardImageUpscaleTask({
                genRecordId,
                modelCode,
                resolution: payload.resolution,
                onSubmitted: ({taskId}) => {
                    ctx.store().setStoryboardImageGenTask(
                        storyboardId,
                        {taskId, sceneIdx, kind: 'upscale', imageIdx: imageIndex},
                        taskScope.scopeKey
                    )
                    ctx.syncModalImageGenSessionTaskId(
                        storyboardId,
                        sceneIdx,
                        taskId,
                        {
                            tab: 'upscale',
                            imageIdx: imageIndex
                        },
                        taskSessionScope,
                        taskScope.scopeKey
                    )
                    ctx.suspendLateModalImageFollowIfScopeChanged(taskId, taskScope)
                },
                onProgress: (p) => {
                    ctx.upscaleProgressText.set(
                        formatTaskSseJoinedLiveText(p, '') ||
                            (typeof p.percent === 'number' ? `${Math.round(p.percent)}%` : '') ||
                            translateGlobal(
                                'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.0970b0f4'
                            )
                    )
                    const task = ctx.getModalImageGenTask(storyboardId)
                    if (task?.taskId) {
                        ctx.store().setStoryboardImageGenTask(
                            storyboardId,
                            {
                                taskId: task.taskId,
                                sceneIdx,
                                kind: 'upscale',
                                imageIdx: imageIndex,
                                message: p.message,
                                stepTitle: p.stepTitle
                            },
                            taskScope.scopeKey
                        )
                    }
                }
            })
        } catch (e: unknown) {
            if (!matchesCreationLiveGenScope(taskScope)) {
                ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
                clearModalImageGenSession(taskSessionScope)
                return
            }
            ctx.upscaleUiPhase.set('failed')
            ctx.canvasOverlayTaskKind.set('upscale')
            clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
            ctx.store().clearStoryboardImageGenTask(storyboardId)
            ctx.clearStoryboardPanelImageGenerating(storyboardId)
            ctx.upscaleFailedMessage.set(
                String(
                    (e as Error)?.message ||
                        translateGlobal(
                            'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.27ac9c01'
                        )
                )
            )
            return
        } finally {
            activeCanvasOverlayFollowStoryboardIds.delete(storyboardId)
        }

        if (!matchesCreationLiveGenScope(taskScope)) {
            ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
            clearModalImageGenSession(taskSessionScope)
            return
        }

        const overlayCtx = ctx.upscaleContext.current
        if (!overlayCtx) {
            clearUpscaleOverlay()
            return
        }

        if (!upscaleResult.ok) {
            ctx.upscaleUiPhase.set('failed')
            ctx.canvasOverlayTaskKind.set('upscale')
            clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
            ctx.store().clearStoryboardImageGenTask(storyboardId)
            ctx.clearStoryboardPanelImageGenerating(storyboardId)
            ctx.clearLocalGeneratingPlaceholdersForScene(sceneIdx)
            ctx.upscaleFailedMessage.set(
                'errorMessage' in upscaleResult
                    ? upscaleResult.errorMessage ||
                          translateGlobal(
                              'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.be14e1d4'
                          )
                    : translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.be14e1d4')
            )
            return
        }

        clearModalCanvasOverlayLoadingUi(storyboardId, sceneIdx, imageIndex, 'upscale')

        await ctx.refreshSceneRecordsAfterTask(storyboardId, upscaleResult, beforeCount, genRecordId)

        if (matchesCreationLiveGenScope(taskScope))
            message.success(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.f610555b')
            )
    }

    const handleMultiAngle = (imageIndex: number) => {
        const img = ctx.currentSceneImages()[imageIndex]
        if (!img?.url) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.911f17c9')
            )
            return
        }
        ctx.multiAngleTargetIndex.current = imageIndex
        ctx.multiAngleImageUrl.set(img.url)
        ctx.showMultiAngleModal.set(true)
    }

    const handleMultiAngleGenerate = async (payload: MultiAngleGeneratePayload) => {
        const imageIndex = ctx.multiAngleTargetIndex.current
        if (imageIndex === null) return
        if (!ctx.currentSceneImages()[imageIndex]) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.0063c0d1')
            )
            return
        }

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.bcf1b1ce')
            )
            return
        }

        const rawImg = ctx.currentSceneImages()[imageIndex] as Record<string, unknown>
        const imageUrl = String(payload.imageUrl || rawImg?.url || rawImg?.thumbnail || '').trim()
        if (!imageUrl) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.2576aabc')
            )
            return
        }

        const isNineGrid = payload.mode === 'nineGridFixed'
        const modelCode = String(
            (isNineGrid ? ctx.nineGridSelectedModel() : ctx.multiViewSelectedModel())?.id || ''
        ).trim()
        if (!modelCode) {
            message.warning(
                isNineGrid
                    ? translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.5f7e8694')
                    : translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.3768f8e5')
            )
            return
        }

        let angles: string[]
        if (isNineGrid) {
            angles = (payload.nineGridAngles || []).map((a) => String(a || '').trim())
            if (angles.length !== 9 || angles.some((a) => !a)) {
                message.warning(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.98a7d1c4')
                )
                return
            }
        } else {
            const anglePrompt = String(payload.multiAnglePromptConcat || '').trim()
            if (!anglePrompt) {
                message.warning(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.25ce41b0')
                )
                return
            }
            angles = [anglePrompt]
        }

        const sceneIdx = ctx.currentSceneIndex.get()
        const beforeCount = (ctx.props().scenes[sceneIdx]?.images || []).length
        const overlayKind = isNineGrid ? 'ninegrid' : 'multiangle'

        const taskScope = captureCreationLiveGenScope()
        const taskSessionScope = modalGenSessionScopeFromScopeKey(taskScope.scopeKey)

        beginCanvasTaskOverlay(
            sceneIdx,
            imageIndex,
            overlayKind,
            isNineGrid
                ? translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.7a6b1d94')
                : translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.c9ca1899')
        )
        activeCanvasOverlayFollowStoryboardIds.add(storyboardId)

        let result: Awaited<ReturnType<typeof runStoryboardMultiViewGridImageTask>>
        try {
            result = await runStoryboardMultiViewGridImageTask({
                storyboardId,
                imageUrl,
                angles,
                modelCode,
                aspectRatio: isNineGrid
                    ? ctx.nineGridAspectRatio.get() || '1:1'
                    : ctx.generationSettings.get().aspectRatio || '1:1',
                onSubmitted: ({taskId}) => {
                    ctx.store().setStoryboardImageGenTask(
                        storyboardId,
                        {taskId, sceneIdx, kind: overlayKind, imageIdx: imageIndex},
                        taskScope.scopeKey
                    )
                    ctx.syncModalImageGenSessionTaskId(
                        storyboardId,
                        sceneIdx,
                        taskId,
                        {
                            tab: overlayKind,
                            imageIdx: imageIndex
                        },
                        taskSessionScope,
                        taskScope.scopeKey
                    )
                    ctx.suspendLateModalImageFollowIfScopeChanged(taskId, taskScope)
                },
                onProgress: (p) => {
                    ctx.upscaleProgressText.set(
                        p.message ||
                            p.stepTitle ||
                            (isNineGrid
                                ? translateGlobal(
                                      'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.1771cce8'
                                  )
                                : translateGlobal(
                                      'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.be0c3b60'
                                  ))
                    )
                    const task = ctx.getModalImageGenTask(storyboardId)
                    if (task?.taskId) {
                        ctx.store().setStoryboardImageGenTask(
                            storyboardId,
                            {
                                taskId: task.taskId,
                                sceneIdx,
                                kind: overlayKind,
                                imageIdx: imageIndex,
                                message: p.message,
                                stepTitle: p.stepTitle
                            },
                            taskScope.scopeKey
                        )
                    }
                }
            })
        } catch (e: unknown) {
            if (!matchesCreationLiveGenScope(taskScope)) {
                ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
                clearModalImageGenSession(taskSessionScope)
                return
            }
            clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
            ctx.store().clearStoryboardImageGenTask(storyboardId)
            ctx.clearStoryboardPanelImageGenerating(storyboardId)
            endCanvasTaskOverlay()
            message.error(
                String(
                    (e as Error)?.message ||
                        (isNineGrid
                            ? translateGlobal(
                                  'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.43040847'
                              )
                            : translateGlobal(
                                  'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.822a47a6'
                              ))
                )
            )
            return
        } finally {
            activeCanvasOverlayFollowStoryboardIds.delete(storyboardId)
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
            clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
            ctx.store().clearStoryboardImageGenTask(storyboardId)
            ctx.clearStoryboardPanelImageGenerating(storyboardId)
            endCanvasTaskOverlay()
            message.error(
                'errorMessage' in result
                    ? result.errorMessage ||
                          (isNineGrid
                              ? translateGlobal(
                                    'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.43040847'
                                )
                              : translateGlobal(
                                    'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.822a47a6'
                                ))
                    : isNineGrid
                      ? translateGlobal(
                            'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.43040847'
                        )
                      : translateGlobal(
                            'components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.822a47a6'
                        )
            )
            return
        }

        clearModalCanvasOverlayLoadingUi(storyboardId, sceneIdx, imageIndex, overlayKind)
        await ctx.refreshSceneRecordsAfterTask(storyboardId, result, beforeCount)

        if (matchesCreationLiveGenScope(taskScope)) {
            message.success(
                isNineGrid
                    ? translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.232e7f24')
                    : translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.5cc78dde')
            )
        }
    }

    const handleModifyImage = (imageIndex: number) => {
        const img = ctx.currentSceneImages()[imageIndex]
        if (!img?.url) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.canvas.actions.d03e6b1f')
            )
            return
        }
        ctx.touchEditImageUrl.set(img.url)
        ctx.showTouchEditModal.set(true)
    }

    return {
        handleUpscaleModelSelect,
        handleMultiAngle,
        handleMultiAngleGenerate,
        handleModifyImage
    }
}
