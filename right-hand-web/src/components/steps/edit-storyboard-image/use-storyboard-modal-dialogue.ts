'use client'

import {useLocale, useTranslation} from '@/locales'
import {message} from 'antd'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {followStoryboardEditImageTask, runStoryboardEditImageTask} from '@/hooks/use-storyboard-edit-image-task'
import {isStoryboardImageTaskOngoing} from '@/hooks/use-storyboard-image-generate-task'
import {storyboardPromptHtmlToPlain} from '@/utils/storyboard-prompt-asset-ref'
import {EDIT_ASSET_PROMPT_MAX_CHARS} from '@/utils/html-plain'
import {resolveModelPromptCharacterLimit} from '@/utils/model-capability'
import {modalGenSessionScopeFromScopeKey} from '@/utils/modal-gen-session-scope'
import {clearModalImageGenSession, persistModalImageGenSession} from '@/utils/storyboard-image-modal-gen-session'
import {activeStoryboardImageModalDialogueFollowIds} from '@/utils/storyboard-image-modal-owned-follow'
import type {DialogueSourceImage, EditStoryboardImageModalCtx} from './types'
import {buildStoryboardModalEditRequest} from './storyboard-modal-generate-request'

const activeDialogueFollowStoryboardIds = activeStoryboardImageModalDialogueFollowIds

export interface StoryboardModalDialogueApi {
    handleDialogueImage: (imageIndex: number) => void
    handleDialogueImportMultiple: (payload: {sceneIndex: number; images: any[]}) => void
    removeDialogueSourceImage: (index: number) => void
    handleStartDialogueDraw: () => Promise<void>
    runStoryboardDialogueDrawForScene: (
        sceneIdx: number,
        imageIndex: number,
        opts: {
            submitPayload?: {
                storyboardId: number
                referenceImage: string
                prompt: string
                modelCode: string
                aspectRatio: string
                size: string
                imageCount: number
            }
            resumeTaskId?: number
            beforeCount?: number
            progressSubmitText?: string
            silentComplete?: boolean
        }
    ) => Promise<void>
    restoreStoryboardDialogueGenerateIfNeeded: (sceneIdx: number) => Promise<void>
}

export function useStoryboardModalDialogue(ctx: EditStoryboardImageModalCtx): StoryboardModalDialogueApi {
    const translate = useTranslation()
    const locale = useLocale()
    const handleDialogueImage = (imageIndex: number) => {
        ctx.leftActiveTab.set('dialogue')
        ctx.currentImageIndex.set(imageIndex)
        const img = ctx.currentSceneImages()[imageIndex]
        if (img && img.url) {
            ctx.dialogueSourceImages.set([{url: img.url, title: img.title || img.name}])
            message.info(translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.17c87496'))
        }
    }

    function handleDialogueImportMultiple(payload: {sceneIndex: number; images: any[]}) {
        void payload.sceneIndex
        const list = (payload.images || [])
            .map((img) => {
                const url = String(img?.url || img?.thumbnail || '').trim()
                if (!url) return null
                return {url, title: img?.title || img?.name}
            })
            .filter(Boolean) as DialogueSourceImage[]
        if (!list.length) {
            message.warning(translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.86c5bb36'))
            return
        }
        ctx.dialogueSourceImages.set([list[0]])
        message.success(
            list.length > 1
                ? translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.4bdd9f6e')
                : translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.a9053b4f')
        )
    }

    function removeDialogueSourceImage(index: number) {
        ctx.dialogueSourceImages.set(ctx.dialogueSourceImages.get().filter((_, i) => i !== index))
    }

    async function handleStartDialogueDraw() {
        if (ctx.showGeneratingDialogueButton()) return

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.ecfbc7ca'))
            return
        }

        const referenceImage = String(ctx.dialogueSourceImages.get()[0]?.url || '').trim()
        if (!referenceImage) {
            message.warning(translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.22761163'))
            return
        }

        const prompt = storyboardPromptHtmlToPlain(ctx.dialogueInstructionHtml.get() || '').trim()
        if (!prompt) {
            message.warning(translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.2cda0547'))
            return
        }
        const promptMaxLength = resolveModelPromptCharacterLimit(
            ctx.dialogueSelectedRawModel(),
            prompt,
            EDIT_ASSET_PROMPT_MAX_CHARS
        )
        if (prompt.length > promptMaxLength) {
            message.warning(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.37ea26ad', {
                    p0: promptMaxLength.toLocaleString(locale)
                })
            )
            return
        }

        const modelCode = String(ctx.dialogueSelectedModel()?.id || '').trim()
        if (!modelCode) {
            message.warning(translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.54b28f63'))
            return
        }

        const aspectRatio = ctx.dialogueSettings.get().aspectRatio || '16:9'
        const size =
            String(ctx.dialogueSettings.get().quality || '2k')
                .trim()
                .toUpperCase() || '2K'
        const imageCount = Math.max(1, Math.min(4, Number(ctx.dialogueSettings.get().count) || 1))

        const sceneIdx = ctx.currentSceneIndex.get()
        const imageIndex = ctx.currentImageIndex.get()
        const beforeCount = (ctx.props().scenes[sceneIdx]?.images || []).length

        const submitPayload = buildStoryboardModalEditRequest({
            storyboardId,
            referenceImage,
            prompt,
            modelCode,
            aspectRatio,
            size,
            imageCount
        })
        await runStoryboardDialogueDrawForScene(sceneIdx, imageIndex, {
            submitPayload,
            beforeCount
        })
    }

    async function runStoryboardDialogueDrawForScene(
        sceneIdx: number,
        imageIndex: number,
        opts: {
            submitPayload?: {
                storyboardId: number
                referenceImage: string
                prompt: string
                modelCode: string
                aspectRatio: string
                size: string
                imageCount: number
            }
            resumeTaskId?: number
            beforeCount?: number
            progressSubmitText?: string
            silentComplete?: boolean
        }
    ) {
        const storyboardId = Number(ctx.props().scenes[sceneIdx]?.storyboardId)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) return

        const taskScope = captureCreationLiveGenScope()
        const taskSessionScope = modalGenSessionScopeFromScopeKey(taskScope.scopeKey)

        ctx.beginCanvasTaskOverlay(
            sceneIdx,
            imageIndex,
            'dialogue',
            opts.progressSubmitText ||
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.d54c2408')
        )
        persistModalImageGenSession(
            storyboardId,
            sceneIdx,
            taskScope.scopeKey,
            {tab: 'dialogue', imageIdx: imageIndex},
            taskSessionScope
        )
        if (sceneIdx === ctx.currentSceneIndex.get()) {
            ctx.leftActiveTab.set('dialogue')
        }

        const beforeCount = opts.beforeCount

        const onProgress = (p: {successCount?: number; totalCount?: number; stepTitle?: string; message?: string}) => {
            if (!matchesCreationLiveGenScope(taskScope)) return
            if (p.successCount != null && p.totalCount != null) {
                ctx.upscaleProgressText.set(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.307f3ac9', {
                        p0: p.successCount ?? '',
                        p1: p.totalCount ?? ''
                    })
                )
            } else {
                ctx.upscaleProgressText.set(
                    p.message ||
                        p.stepTitle ||
                        translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.93784d5a')
                )
            }
            const task = ctx.getModalImageGenTask(storyboardId)
            if (task?.taskId) {
                ctx.store().setStoryboardImageGenTask(
                    storyboardId,
                    {
                        taskId: task.taskId,
                        sceneIdx,
                        kind: 'dialogue',
                        imageIdx: imageIndex,
                        message: p.message,
                        stepTitle: p.stepTitle
                    },
                    taskScope.scopeKey
                )
            }
        }

        activeDialogueFollowStoryboardIds.add(storyboardId)

        try {
            let result: Awaited<ReturnType<typeof followStoryboardEditImageTask>>

            if (opts.resumeTaskId) {
                result = await followStoryboardEditImageTask({taskId: opts.resumeTaskId, onProgress})
            } else if (opts.submitPayload) {
                result = await runStoryboardEditImageTask({
                    ...opts.submitPayload,
                    onSubmitted: ({taskId}) => {
                        ctx.store().setStoryboardImageGenTask(
                            storyboardId,
                            {taskId, sceneIdx, kind: 'dialogue', imageIdx: imageIndex},
                            taskScope.scopeKey
                        )
                        ctx.syncModalImageGenSessionTaskId(
                            storyboardId,
                            sceneIdx,
                            taskId,
                            {
                                tab: 'dialogue',
                                imageIdx: imageIndex
                            },
                            taskSessionScope,
                            taskScope.scopeKey
                        )
                        ctx.suspendLateModalImageFollowIfScopeChanged(taskId, taskScope)
                    },
                    onProgress
                })
            } else {
                return
            }

            if (!result.ok && 'deferred' in result && result.deferred) {
                return
            }

            if (!matchesCreationLiveGenScope(taskScope)) {
                ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
                clearModalImageGenSession(taskSessionScope)
                return
            }
            ctx.clearModalDialogueLoadingUi(storyboardId, sceneIdx, imageIndex)
            if (!result.ok) {
                if (!opts.silentComplete) {
                    message.error(
                        'errorMessage' in result
                            ? result.errorMessage ||
                                  translate(
                                      'components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.0c5c29c4'
                                  )
                            : translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.0c5c29c4')
                    )
                }
                return
            }

            await ctx.refreshSceneRecordsAfterTask(storyboardId, result, beforeCount)
            if (!opts.silentComplete && matchesCreationLiveGenScope(taskScope)) {
                const failMsg = result.failCount
                    ? translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.3d17bc7b', {
                          p0: result.failCount ?? ''
                      })
                    : ''
                message.success(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.dialogue.63de9f0c', {
                        p0: result.items.length ?? '',
                        p1: failMsg ?? ''
                    })
                )
            }
        } finally {
            activeDialogueFollowStoryboardIds.delete(storyboardId)
        }
    }

    async function restoreStoryboardDialogueGenerateIfNeeded(sceneIdx: number) {
        const storyboardId = ctx.sceneStoryboardIdNum(sceneIdx)
        if (storyboardId == null) return
        if (!ctx.isModalImageGenOwnerScene(sceneIdx)) {
            ctx.clearLocalGeneratingPlaceholdersForScene(sceneIdx)
            return
        }

        ctx.primeDialogueLoadingUi(sceneIdx)

        if (activeDialogueFollowStoryboardIds.has(storyboardId)) {
            return
        }

        const gen = ++ctx.resumeDialogueFollowGen.current
        const persisted = ctx.getModalImageGenTask(storyboardId)
        const session = ctx.readSessionForScene(sceneIdx)
        const isDialogue = ctx.isDialogueModalTask(persisted) || session?.tab === 'dialogue'
        if (!isDialogue || ctx.isCanvasOverlayModalTask(persisted)) return

        const taskId = persisted?.taskId ?? session?.taskId ?? null
        const imageIdx = persisted?.imageIdx ?? session?.imageIdx ?? ctx.currentImageIndex.get()

        if (!taskId) {
            if (ctx.hasModalImageGenPendingState(storyboardId)) {
                ctx.primeDialogueLoadingUi(sceneIdx)
            }
            return
        }

        const ongoing = await isStoryboardImageTaskOngoing(taskId)
        if (gen !== ctx.resumeDialogueFollowGen.current) return

        if (!ongoing) {
            if (ctx.hasModalImageGenPendingState(storyboardId)) {
                ctx.primeDialogueLoadingUi(sceneIdx)
                await runStoryboardDialogueDrawForScene(sceneIdx, imageIdx, {
                    resumeTaskId: taskId,
                    silentComplete: true
                })
                return
            }
            ctx.clearModalDialogueLoadingUi(storyboardId, sceneIdx, imageIdx)
            return
        }

        await runStoryboardDialogueDrawForScene(sceneIdx, imageIdx, {
            resumeTaskId: taskId,
            silentComplete: true
        })
    }

    return {
        handleDialogueImage,
        handleDialogueImportMultiple,
        removeDialogueSourceImage,
        handleStartDialogueDraw,
        runStoryboardDialogueDrawForScene,
        restoreStoryboardDialogueGenerateIfNeeded
    }
}
