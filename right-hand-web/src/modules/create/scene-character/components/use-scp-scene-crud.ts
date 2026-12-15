'use client'

import { message, Modal } from 'antd'
import {
  userAssetRpsCreate,
  userAssetRpsDelete,
  userAssetRpsFormCreate,
  rpsRowToUserAssetRow
} from '~/utils/business-api'
import { resolveStoryScriptSaveContext } from '~/utils/story-script-save-context'
import { isStep3ListEditImageDisabled } from '~/utils/step3-edit-image-gate'
import {
  buildImagesFromAssetRow,
  reindexAssetIdMap,
  reindexFormIdsByIndexMap,
  reindexSceneGenerationStatusMap
} from './scp-row-utils'
import { preloadEditSceneImageModal } from './edit-scene-image-modal-loader'
import type { ScpCtx, TabKey } from './types'
import { createScpSceneImageCrudOps } from './scp-scene-image-crud-ops'
import { createScpSceneNameOps } from './scp-scene-name-ops'
import {
  saveRpsSettingPrompt,
  settingEditorStateFromRpsRow
} from './scp-setting-prompt-utils'

export interface ScpSceneCrudApi {
  getScpAssetListItemEl: (tab: TabKey, index: number) => HTMLElement | null
  scrollToManualAddedAsset: (tab: TabKey, index: number, behavior?: ScrollBehavior) => void
  addScene: () => Promise<void>
  removeScene: (idx: number) => void
  startEditSceneName: (index: number, currentName: string) => void
  handleSceneNameBlur: (index: number) => Promise<void>
  startEditImageTitle: (sceneIndex: number, imageIndex: number, currentTitle: string) => void
  handleImageTitleBlur: (sceneIndex: number, imageIndex: number) => Promise<void>
  handleEditSceneSetting: (index: number) => void
  handleEditSceneImage: (index: number) => void
  handleEditSceneImageWithIndex: (sceneIndex: number, imageIndex: number) => void
  handleSceneImageUpdate: (sceneIndex: number, sceneData: any) => Promise<void>
  handleCopyScene: (index: number) => void
  handleSaveSceneSetting: (content: string) => Promise<void>
  handleSaveAndUpdateSceneImage: (content: string) => Promise<void>
  handleImportSceneImage: (index: number) => void
  handleSceneImageImport: (fileOrAsset: File | string | any) => Promise<void>
  getSceneImage: (index: number) => any | null
  handlePreviewSceneImage: (index: number) => void
  handleReplaceSceneImage: (index: number) => void
  handleDownloadSceneImage: (index: number) => void
  handleDeleteSceneImage: (index: number) => void
  handlePreviewSceneImageByIndex: (sceneIndex: number, imageIndex: number) => void
  handleReplaceSceneImageByIndex: (sceneIndex: number, imageIndex: number) => void
  handleSceneImageMiddleActionByIndex: (sceneIndex: number, imageIndex: number) => void
  handleDownloadSceneImageByIndex: (sceneIndex: number, imageIndex: number) => void
  handleDeleteSceneImageByIndex: (sceneIndex: number, imageIndex: number) => Promise<void>
}

export function useScpSceneCrud(ctx: ScpCtx): ScpSceneCrudApi {
  const sceneImageOps = createScpSceneImageCrudOps(ctx)
  const sceneNameOps = createScpSceneNameOps(ctx)
  function getScpAssetListItemEl(tab: TabKey, index: number): HTMLElement | null {
    const root = ctx.scpContentRef.current
    if (!root) return null
    return root.querySelector(
      `[data-scp-asset-tab="${tab}"][data-scp-asset-index="${index}"]`
    ) as HTMLElement | null
  }

  function scrollToManualAddedAsset(tab: TabKey, index: number, behavior: ScrollBehavior = 'smooth') {
    let attempts = 0
    const maxAttempts = 8

    const run = () => {
      attempts += 1
      const container = ctx.scpContentRef.current
      if (!container) {
        if (attempts < maxAttempts) requestAnimationFrame(run)
        return
      }

      const maxScroll = Math.max(0, container.scrollHeight - container.clientHeight)
      if (maxScroll <= 0) return

      const target = getScpAssetListItemEl(tab, index)
      if (!target) {
        if (attempts < maxAttempts) requestAnimationFrame(run)
        return
      }

      const containerRect = container.getBoundingClientRect()
      const targetRect = target.getBoundingClientRect()
      const topOffset = 12
      const nextTop = container.scrollTop + (targetRect.top - containerRect.top) - topOffset
      container.scrollTo({ top: Math.max(0, Math.min(nextTop, maxScroll)), behavior })
    }

    setTimeout(() => {
      setTimeout(() => {
        requestAnimationFrame(run)
      }, 0)
    }, 0)
  }

  const addScene = async () => {
    const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
    if (!saveCtx) {
      message.warning('缺少项目或剧集信息，请从「我的作品」进入创作流程后再添加')
      return
    }
    try {
      const pendingName = `场景${ctx.localValue.get().scenes.length + 1}: 未命名`
      let row = await userAssetRpsCreate({
        projectId: saveCtx.projectId,
        episodeId: saveCtx.episodeId,
        name: pendingName,
        assetType: 'scene'
      })
      const mainAssetId = row.id != null && Number.isFinite(Number(row.id)) ? Number(row.id) : 0
      if ((row.forms ?? []).length === 0 && mainAssetId > 0) {
        try {
          row = await userAssetRpsFormCreate({
            projectId: saveCtx.projectId,
            episodeId: saveCtx.episodeId,
            assetId: mainAssetId,
            imageUrl: '',
            name: '形态1: 未命名',
            sourceType: 'official'
          })
        } catch (e: unknown) {
          const err = e as { msg?: string; message?: string }
          message.warning(err?.msg || err?.message || '场景形态初始化失败，可在后续导图时自动补齐')
        }
      }
      const newIndex = ctx.localValue.get().scenes.length
      const name = row.assetName || pendingName
      ctx.update({ ...ctx.localValue.get(), scenes: [...ctx.localValue.get().scenes, name] })
      const nextManualScenes = new Set(ctx.manualScenes.get())
      nextManualScenes.add(newIndex)
      ctx.manualScenes.set(nextManualScenes)
      ctx.store().addManualScene(newIndex)
      ctx.sceneGenerationStatus.set({ ...ctx.sceneGenerationStatus.get(), [newIndex]: 'idle' })
      ctx.store().setSceneGenerationStatus(newIndex, 'idle')
      ctx.sceneSettings.set({
        ...ctx.sceneSettings.get(),
        [name]: {
          ...settingEditorStateFromRpsRow(row, 'scene'),
          isNew: true
        }
      })
      const imgs = buildImagesFromAssetRow(rpsRowToUserAssetRow(row))
      if (imgs.length) {
        ctx.sceneImages.set({ ...ctx.sceneImages.get(), [newIndex]: imgs })
      }
      if (mainAssetId > 0) {
        ctx.sceneAssetIds.set({ ...ctx.sceneAssetIds.get(), [newIndex]: mainAssetId })
        ctx.store().addManualSceneAssetId(mainAssetId)
      }
      const formIds = (row.forms ?? [])
        .map((f) => f.id)
        .filter((n): n is number => n != null && Number.isFinite(Number(n)))
      ctx.sceneFormIdsByIndex.set({ ...ctx.sceneFormIdsByIndex.get(), [newIndex]: formIds })
      scrollToManualAddedAsset('scene', newIndex)
    } catch (e: unknown) {
      const err = e as { msg?: string; message?: string }
      message.error(err?.msg || err?.message || '创建场景失败')
    }
  }

  const removeScene = (idx: number) => {
    const sceneName = ctx.localValue.get().scenes[idx]

    Modal.confirm({
      title: '确认删除场景及相关剧情?',
      content: '将同时删除场景图与相关剧情内容。',
      okText: '确认删除',
      okType: 'danger',
      cancelText: '取消',
      onOk: async () => {
        const assetId = ctx.sceneAssetIds.get()[idx]
        try {
          if (assetId != null) {
            await userAssetRpsDelete({ id: assetId })
            ctx.store().removeManualSceneAssetId(Number(assetId))
          }
        } catch (e: unknown) {
          const err = e as { msg?: string; message?: string }
          message.error(err?.msg || err?.message || '删除场景失败')
          throw e
        }

        ctx.update({
          ...ctx.localValue.get(),
          scenes: ctx.localValue.get().scenes.filter((_, i) => i !== idx)
        })

        const newManualScenes = new Set<number>()
        ctx.manualScenes.get().forEach((index) => {
          if (index < idx) {
            newManualScenes.add(index)
          } else if (index > idx) {
            newManualScenes.add(index - 1)
          }
        })
        ctx.manualScenes.set(newManualScenes)
        ctx.patchStore({ manualScenes: Array.from(newManualScenes) })

        const nextSettings = { ...ctx.sceneSettings.get() }
        delete nextSettings[sceneName]
        ctx.sceneSettings.set(nextSettings)

        if (ctx.sceneImages.get()[idx]) {
          const cur = { ...ctx.sceneImages.get() }
          delete cur[idx]
          const newSceneImages: Record<number, any[]> = {}
          Object.keys(cur).forEach((key) => {
            const oldIndex = Number(key)
            if (oldIndex < idx) {
              newSceneImages[oldIndex] = cur[oldIndex]
            } else if (oldIndex > idx) {
              newSceneImages[oldIndex - 1] = cur[oldIndex]
            }
          })
          ctx.sceneImages.set(newSceneImages)
        }

        ctx.sceneAssetIds.set(reindexAssetIdMap(ctx.sceneAssetIds.get(), idx))
        ctx.sceneFormIdsByIndex.set(reindexFormIdsByIndexMap(ctx.sceneFormIdsByIndex.get(), idx))
        ctx.sceneGenerationStatus.set(
          reindexSceneGenerationStatusMap(ctx.sceneGenerationStatus.get(), idx)
        )
        ctx.patchStore({ sceneGenerationStatus: { ...ctx.sceneGenerationStatus.get() } })
        ctx.store().syncStep3GenVisualToCurrentScope()

        message.success('场景及相关内容已删除')
      }
    })
  }

  const handleEditSceneSetting = (index: number) => {
    ctx.currentSceneIndex.set(index)
    const sceneName = ctx.localValue.get().scenes[index]
    if (!ctx.sceneSettings.get()[sceneName]) {
      ctx.sceneSettings.set({ ...ctx.sceneSettings.get(), [sceneName]: { content: '', isNew: true } })
    }
    ctx.showSceneSettingModal.set(true)
  }

  const handleEditSceneImage = (index: number) => {
    if (isStep3ListEditImageDisabled(ctx.sceneGenerationStatus.get()[index])) return
    void preloadEditSceneImageModal()
    ctx.currentEditSceneIndex.set(index)
    ctx.currentEditImageIndex.set(null)
    ctx.showEditSceneImageModal.set(true)
  }

  const handleEditSceneImageWithIndex = (sceneIndex: number, imageIndex: number) => {
    void preloadEditSceneImageModal()
    ctx.currentEditSceneIndex.set(sceneIndex)
    ctx.currentEditImageIndex.set(imageIndex)
    ctx.showEditSceneImageModal.set(true)
  }

  const handleSceneImageUpdate = async (sceneIndex: number, sceneData: any) => {
    const sceneName = ctx.localValue.get().scenes[sceneIndex]
    if (sceneData && sceneData.setting !== undefined && sceneName) {
      try {
        const updatedSetting = await saveRpsSettingPrompt(
          'scene',
          ctx.sceneSettings.get()[sceneName],
          String(sceneData.setting ?? '')
        )
        ctx.sceneSettings.set({
          ...ctx.sceneSettings.get(),
          [sceneName]: updatedSetting
        })
      } catch (e: unknown) {
        const err = e as { msg?: string; message?: string }
        message.error(err?.msg || err?.message || '场景提示词同步失败')
        return
      }
    }
    if (sceneData && sceneData.images) {
      const nextImages = {
        ...ctx.sceneImages.get(),
        [sceneIndex]: Array.isArray(sceneData.images)
          ? sceneData.images.map((img: any) => ({ ...img }))
          : []
      }
      ctx.sceneImages.set(nextImages)
      if (
        ctx.sceneGenerationStatus.get()[sceneIndex] === 'generating' &&
        !ctx.sceneIndexHasActiveFormImageGeneration(sceneIndex) &&
        ctx.sceneSlotHasLoadedImages(sceneIndex)
      ) {
        ctx.sceneGenerationStatus.set({ ...ctx.sceneGenerationStatus.get(), [sceneIndex]: 'success' })
        ctx.store().setSceneGenerationStatus(sceneIndex, 'success')
        ctx.store().refreshStep3VisualGeneratingFlag()
      }
    }
    if (sceneData?.rpsRow) {
      ctx.applyRpsRowFormIds('scene', sceneIndex, sceneData.rpsRow)
    }
    ctx.syncLocalStep3GeneratingFromPinia()
  }

  const handleCopyScene = (index: number) => {
    const sceneName = ctx.localValue.get().scenes[index]
    const newIndex = ctx.localValue.get().scenes.length

    const sceneNameMatch = sceneName.match(/^(场景\d+):\s*(.+)$/)
    let newSceneName: string

    if (sceneNameMatch) {
      const newSceneNumber = newIndex + 1
      newSceneName = `场景${newSceneNumber}: ${sceneNameMatch[2]}`
    } else {
      newSceneName = `${sceneName}_副本`
    }

    ctx.update({
      ...ctx.localValue.get(),
      scenes: [...ctx.localValue.get().scenes, newSceneName]
    })

    if (ctx.sceneSettings.get()[sceneName]) {
      ctx.sceneSettings.set({
        ...ctx.sceneSettings.get(),
        [newSceneName]: {
          content: ctx.sceneSettings.get()[sceneName].content,
          isNew: true
        }
      })
    }

    if (ctx.sceneImages.get()[index] && ctx.sceneImages.get()[index].length > 0) {
      ctx.sceneImages.set({
        ...ctx.sceneImages.get(),
        [newIndex]: ctx.sceneImages.get()[index].map((img: any) => ({
          ...img,
          id: Date.now().toString() + Math.random().toString(36).substr(2, 9),
          createdAt: new Date().toISOString()
        }))
      })
    }

    const nextManualScenes = new Set(ctx.manualScenes.get())
    nextManualScenes.add(newIndex)
    ctx.manualScenes.set(nextManualScenes)
    ctx.store().addManualScene(newIndex)

    message.success('场景已复制')
  }

  const handleSaveSceneSetting = async (content: string) => {
    const sceneName = ctx.currentSceneName()
    if (!sceneName) return
    try {
      const updatedSetting = await saveRpsSettingPrompt(
        'scene',
        ctx.sceneSettings.get()[sceneName],
        content
      )
      ctx.sceneSettings.set({
        ...ctx.sceneSettings.get(),
        [sceneName]: updatedSetting
      })
    } catch (e: unknown) {
      const err = e as { msg?: string; message?: string }
      message.error(err?.msg || err?.message || '场景提示词同步失败')
      return
    }
    ctx.showSceneSettingModal.set(false)
    message.success('场景提示词已保存并同步')
  }

  const handleSaveAndUpdateSceneImage = async (content: string) => {
    const sceneName = ctx.currentSceneName()
    if (!sceneName) return
    try {
      const updatedSetting = await saveRpsSettingPrompt(
        'scene',
        ctx.sceneSettings.get()[sceneName],
        content
      )
      ctx.sceneSettings.set({
        ...ctx.sceneSettings.get(),
        [sceneName]: updatedSetting
      })
    } catch (e: unknown) {
      const err = e as { msg?: string; message?: string }
      message.error(err?.msg || err?.message || '场景提示词同步失败')
      return
    }
    ctx.showSceneSettingModal.set(false)
    message.info('场景提示词已同步，可在编辑场景图中发起新生成')
  }

  return {
    getScpAssetListItemEl,
    scrollToManualAddedAsset,
    addScene,
    removeScene,
    ...sceneNameOps,
    handleEditSceneSetting,
    handleEditSceneImage,
    handleEditSceneImageWithIndex,
    handleSceneImageUpdate,
    handleCopyScene,
    handleSaveSceneSetting,
    handleSaveAndUpdateSceneImage,
    ...sceneImageOps
  }
}
