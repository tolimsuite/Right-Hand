'use client'

import { message } from 'antd'
import {
captureCreationLiveGenScope,
matchesCreationLiveGenScope
} from '~/composables/use-creation-live-gen-scope-guard'
import { formatCreationImageProgressText,runEditImageTask } from '~/composables/use-edit-image-task'
import { userAssetRpsFormImageSceneSplit } from '~/utils/business-api'
import { mapFormImageRowToLocalImage } from './use-scene-modal-image-list'
import { resolveDialogueToolbarSourceImages } from '~/utils/form-image-edit-prefill'
import { storyboardPromptHtmlToPlain } from '~/utils/storyboard-prompt-asset-ref'
import { EDIT_ASSET_PROMPT_MAX_CHARS } from '~/utils/html-plain'
import { resolveModelPromptCharacterLimit } from '~/utils/model-capability'
import { shouldApplyModalTaskProgressToCanvas } from '~/utils/live-gen-scope-isolation'
import { createSceneModalCanvasGenerateActions } from './scene-modal-canvas-generate-actions'
import {
resolveRpsImageIdFromLocalImage,
resolveRpsSourceType
} from './scene-modal-task-parsers'
import {
buildSceneModalGenerateRequest,
resolveSceneModalGenerationFormId
} from './scene-modal-generate-request'
import type {
EditSceneImageModalCtx,
SceneModalGenerateApi,
SceneModalTaskOwner
} from './types'

export type { SceneModalGenerateApi }

export function useSceneModalGenerate(ctx: EditSceneImageModalCtx): SceneModalGenerateApi {
  const handleStartDialogueGenerate = async () => {
    if (ctx.showGenerateFooterButtonLoading()) return
    const instructionText = storyboardPromptHtmlToPlain(ctx.dialogueInstructionHtml.get() || '').trim()
    if (!instructionText) {
      message.warning('请输入修改要求')
      return
    }
    const promptMaxLength = resolveModelPromptCharacterLimit(
      ctx.selectedDialogueRawModel(),
      instructionText,
      EDIT_ASSET_PROMPT_MAX_CHARS
    )
    if (instructionText.length > promptMaxLength) {
      message.warning(`提示词不能超过 ${promptMaxLength.toLocaleString('zh-CN')} 个字符`)
      return
    }

    const refUrls = ctx.dialogueSourceImages
      .get()
      .map((img) => String(img.url || '').trim())
      .filter(Boolean)

    const currentImgRow = ctx.localSceneImages.get()[ctx.currentImageIndex.get()] as Record<string, unknown> | undefined
    const formId = resolveSceneModalGenerationFormId(currentImgRow, ctx.activeRpsFormIds())
    if (formId == null) {
      message.warning('当前缺少形态信息，无法发起生图')
      return
    }

    const modelCode = String(ctx.selectedDialogueModel()?.id || '').trim()
    if (!modelCode) {
      message.warning('请先选择生图模型')
      return
    }

    ctx.preserveDialogueComposer.current = true

    const sceneIdx = ctx.currentSceneIndex.get()
    const modalScope = ctx.captureModalScopeSnapshot(sceneIdx)
    const taskScopeKey = modalScope.editorScopeKey
    const liveScope = captureCreationLiveGenScope()
    ctx.ensureGeneratingPlaceholderImage(sceneIdx)
    const imgIdx = ctx.currentImageIndex.get()
    ctx.beginCanvasTaskOverlay(sceneIdx, imgIdx, '生图任务提交中...', 'dialogue')

    let submittedTaskId: number | null = null
    const settings = ctx.resolveDialogueOutputSettings()
    const submitPayload = buildSceneModalGenerateRequest({
      formId,
      genMode: 'chat',
      referenceImages: refUrls.length > 0 ? refUrls : undefined,
      prompt: instructionText,
      modelCode,
      aspectRatio: settings.aspectRatio || '1:1',
      size: settings.quality.toUpperCase() || '2K',
      imageCount: settings.count || 1
    })
    const result = await runEditImageTask({
      ...submitPayload,
      onSubmitted: ({ taskId }) => {
        submittedTaskId = taskId
        ctx.persistSceneModalSseTask(sceneIdx, imgIdx, 'dialogue', taskId, { formId })
      },
      onProgress: (p) => {
        const hit = ctx.store().getSceneModalSseTask(taskScopeKey, liveScope.scopeKey)
        if (hit && Number(hit.taskId) === Number(submittedTaskId)) {
          ctx.syncSceneModalSseProgress(hit, p, liveScope.scopeKey)
        }
        ctx.applyCanvasProgressIfCurrent({
          liveGenScopeKey: liveScope.scopeKey,
          editorScopeKey: taskScopeKey,
          taskId: submittedTaskId,
          text: formatCreationImageProgressText(p)
        })
        if (
          p.items?.length &&
          shouldApplyModalTaskProgressToCanvas({
            taskLiveGenScopeKey: liveScope.scopeKey,
            currentLiveGenScopeKey: ctx.currentModalLiveGenScopeKey(),
            taskEditorScopeKey: taskScopeKey,
            currentEditorScopeKey: ctx.buildEditorScopeKeyForSceneIndex(ctx.currentSceneIndex.get()),
            modalOpen: ctx.props().open
          })
        ) {
          void ctx.claimFormImagesForModal(submittedTaskId ?? 0, 'form_edit_chat', { items: p.items }).then(async () => {
            if (!ctx.isSameModalScope(modalScope)) return
            const focusId = p.items![p.items!.length - 1]?.imageId ?? null
            await ctx.initFormImageListOnOpen({ focusImageId: focusId })
            if (ctx.isSameModalScope(modalScope)) ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
          })
        }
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

    const canClearTaskUi = ctx.clearSceneModalTaskStateIfOwned(taskOwner, { sceneIdx })
    if (canClearTaskUi) ctx.endCanvasTaskOverlay(sceneIdx, imgIdx)

    if (result.ok === false) {
      if (ctx.isSameModalScope(modalScope)) message.error(result.errorMessage || '生图失败')
      return
    }
    await ctx.claimFormImagesForModal(submittedTaskId ?? 0, 'form_edit_chat', { items: result.items })
    await ctx.refreshAfterEditChatGenerate(result.items, modalScope)

    const successCount = result.items.length
    const failMsg = result.failCount ? `，${result.failCount} 张失败` : ''
    if (ctx.isSameModalScope(modalScope)) {
      message.success(`对话作图完成，共生成 ${successCount} 张${failMsg}`)
    }

    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }
  }

  const showSceneSplitOverlay = () => {
    if (!ctx.isSceneSplitting.get()) return false
    return (
      ctx.sceneSplitTargetKey.get() ===
      ctx.buildCanvasOverlayKey(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get())
    )
  }

  const showSceneSplitToolbarLoading = () => showSceneSplitOverlay()

  async function handleSceneSplitFourGrid(index: number) {
    if (!ctx.isSceneEditMode()) return
    if (ctx.isSceneSplitting.get()) return

    const img = ctx.currentSceneImages()[index] as {
      url?: string
      title?: string
      name?: string
      _pending?: boolean
      rpsImageId?: number
      canSplit?: boolean
    } | undefined

    if (!img?.url) {
      message.warning('请先选择一张可用图片')
      return
    }
    if (img._pending) {
      message.warning(`请先完成「${ctx.addImageButtonLabel()}」后再拆分`)
      return
    }

    ctx.currentImageIndex.set(index)
    const sceneIdx = ctx.currentSceneIndex.get()
    const editorScopeKey = ctx.buildEditorScopeKeyForSceneIndex(sceneIdx)
    ctx.sceneSplitTargetKey.set(ctx.buildCanvasOverlayKey(sceneIdx, index))
    ctx.isSceneSplitting.set(true)
    ctx.sceneSplitProgressText.set('正在准备…')

    try {
      let sourceImageId = resolveRpsImageIdFromLocalImage(img)
      if (sourceImageId == null) {
        ctx.sceneSplitProgressText.set('正在同步图片信息…')
        const syncResult = await ctx.syncImageToRpsApi(
          String(img.url).trim(),
          String(img.title || img.name || ''),
          resolveRpsSourceType(img),
          img
        )
        if (syncResult?.imageId != null) {
          img.rpsImageId = syncResult.imageId
          sourceImageId = syncResult.imageId
        }
      }
      if (sourceImageId == null) {
        message.warning('当前图片尚未同步到服务端，无法拆分')
        return
      }

      const projectId = Number(ctx.store().currentProjectId)
      if (!Number.isFinite(projectId) || projectId <= 0) {
        message.warning('项目信息缺失，无法拆分')
        return
      }

      ctx.sceneSplitProgressText.set('正在拆分四宫格…')
      const result = await userAssetRpsFormImageSceneSplit({ projectId, sourceImageId })
      if (!ctx.props().open || ctx.currentSceneIndex.get() !== sceneIdx
        || ctx.buildEditorScopeKeyForSceneIndex(sceneIdx) !== editorScopeKey) return
      const split = result.results?.find((item) => Number(item.sourceImageId) === sourceImageId)
      const firstChildId = split?.children?.[0]?.id
      if (result.summary?.successCount !== 1 || !firstChildId) {
        throw new Error(result.summary?.failures?.[0]?.reason || '四宫格拆分未生成图片')
      }

      ctx.lastInitFormImageListKey.current = ''
      await ctx.initFormImageListOnOpen({ focusImageId: firstChildId })
      const childIdx = ctx.localSceneImages.get().findIndex(
        (x: { rpsImageId?: number }) => Number(x?.rpsImageId) === Number(firstChildId)
      )
      if (childIdx < 0) {
        const existing = ctx.localSceneImages.get().map((item: any) =>
          Number(item?.rpsImageId) === sourceImageId ? { ...item, canSplit: false } : item
        )
        const known = new Set(existing.map((item: any) => Number(item?.rpsImageId)))
        const children = split.children.filter((child) => child.imageUrl && !known.has(Number(child.id)))
          .map((child, childIndex) => mapFormImageRowToLocalImage(child, split.formId, existing.length + childIndex))
        ctx.localSceneImages.set([...existing, ...children])
        const firstIndex = ctx.localSceneImages.get().findIndex((item: any) => Number(item?.rpsImageId) === Number(firstChildId))
        if (firstIndex >= 0) ctx.currentImageIndex.set(firstIndex)
      }

      ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
      message.success('四宫格拆分完成，已加入左侧列表')
    } catch (e: unknown) {
      const err = e as { msg?: string; message?: string }
      message.error(err?.msg || err?.message || '四宫格拆分失败')
    } finally {
      ctx.isSceneSplitting.set(false)
      ctx.sceneSplitTargetKey.set('')
      ctx.sceneSplitProgressText.set('正在拆分四宫格…')
    }
  }

  function handleDialogueImage(index: number) {
    ctx.releaseDialogueComposerPreserve()
    ctx.currentImageIndex.set(index)
    ctx.applyCurrentFormImageEditPrefill()
    const hasSavedReferences = ctx.dialogueSourceImages.get().length > 0
    ctx.dialogueSourceImages.set(
      resolveDialogueToolbarSourceImages(
        ctx.dialogueSourceImages.get(),
        ctx.currentSceneImages()[index]
      )
    )
    message.info(
      hasSavedReferences
        ? '已切换到对话作图，并载入历史参考图'
        : ctx.dialogueSourceImages.get().length > 0
          ? '已切换到对话作图，并添加当前图片为参考图'
          : '已切换到对话作图'
    )
  }

  const {
    handleSettingCardSelect,
    handleUpscaleModelSelect,
    handleMultiAngle,
    handleMultiAngleGenerate
  } = createSceneModalCanvasGenerateActions(ctx)
  return {
    handleStartDialogueGenerate,
    showSceneSplitOverlay,
    showSceneSplitToolbarLoading,
    handleSceneSplitFourGrid,
    handleDialogueImage,
    handleSettingCardSelect,
    handleUpscaleModelSelect,
    handleMultiAngle,
    handleMultiAngleGenerate
  }
}
