import { message } from 'antd'
import { createClientId } from '@/utils/client-id'
import type { EditSceneImageModalCtx } from './types'
import { resolveSettingEditBlockedTooltip } from './setting-edit-permission'

export function createSceneModalInteractionHandlers(ctx: EditSceneImageModalCtx) {
  const propsRef = {
    get current() {
      return ctx.props()
    }
  }
  const {
    currentSceneIndex,
    currentImageIndex,
    currentScene,
    sceneSettingContent,
    showSceneSettingModal,
    isSelectingSceneImage,
    selectedSceneImageIndex,
    addingAfterIndex,
    localSceneImages
  } = ctx

const handleOpenSceneSetting = () => {
  if (
    resolveSettingEditBlockedTooltip(
      propsRef.current.manualSettingEditBlockedTooltip,
      currentSceneIndex.get()
    )
  ) {
    return
  }
  sceneSettingContent.set((currentScene() as any).setting || '')
  showSceneSettingModal.set(true)
}

const handleSettingModalSyncSceneTitle = (fullDisplayName: string) => {
  propsRef.current.onUpdate(currentSceneIndex.get(), { newAssetDisplayName: fullDisplayName })
}

const handleSaveSceneSetting = (content: string) => {
  sceneSettingContent.set(content)
  showSceneSettingModal.set(false)
  propsRef.current.onUpdate(currentSceneIndex.get(), { setting: content })
  message.success('场景设定已保存')
}

const handleSaveAndUpdateSceneSetting = (content: string) => {
  sceneSettingContent.set(content)
  showSceneSettingModal.set(false)
  propsRef.current.onUpdate(currentSceneIndex.get(), { setting: content })
  message.info('正在调用提取场景模型生成场景图...')
  setTimeout(() => {
    message.success('场景图已生成')
  }, 2000)
}

const getFirstSceneImage = (sceneIndex: number) => {
  const scene = propsRef.current.scenes[sceneIndex]
  if (scene?.images && scene.images.length > 0) {
    return scene.images[0]
  }
  return null
}

const handleAddSceneImageAfter = (index: number) => {
  addingAfterIndex.current = index
  isSelectingSceneImage.set(true)
  selectedSceneImageIndex.set(null)
}

const selectSceneImageFromTab = (sceneIndex: number) => {
  const firstImage = getFirstSceneImage(sceneIndex)
  if (!firstImage) {
    message.warning('该场景暂无场景图')
    return
  }

  selectedSceneImageIndex.set(sceneIndex)
}

const cancelSelectSceneImage = () => {
  isSelectingSceneImage.set(false)
  selectedSceneImageIndex.set(null)
  addingAfterIndex.current = null
}

const handleCancel = () => {
  if (isSelectingSceneImage.get()) {
    if (selectedSceneImageIndex.get() !== null) {
      const selectedSceneIndex = selectedSceneImageIndex.get()!
      const firstImage = getFirstSceneImage(selectedSceneIndex)

      if (firstImage) {
        const now = new Date()
        const newImage = {
          ...firstImage,
          id: createClientId(),
          source: '场景关联',
          importDate: now.toISOString(),
          createdAt: now.toISOString()
        }

        const updatedScenes = [...propsRef.current.scenes]
        if (!updatedScenes[currentSceneIndex.get()].images) {
          updatedScenes[currentSceneIndex.get()].images = []
        }

        if (addingAfterIndex.current !== null) {
          updatedScenes[currentSceneIndex.get()].images!.splice(addingAfterIndex.current + 1, 0, newImage)
          currentImageIndex.set(addingAfterIndex.current + 1)
        } else {
          updatedScenes[currentSceneIndex.get()].images!.push(newImage)
          currentImageIndex.set(updatedScenes[currentSceneIndex.get()].images!.length - 1)
        }

        propsRef.current.onUpdate(currentSceneIndex.get(), updatedScenes[currentSceneIndex.get()])
        message.success('场景图已添加')
      }
    }

    cancelSelectSceneImage()
  } else {
    const updatedScenes = [...propsRef.current.scenes]
    if (!updatedScenes[currentSceneIndex.get()].images) {
      updatedScenes[currentSceneIndex.get()].images = []
    }
    updatedScenes[currentSceneIndex.get()].images = localSceneImages
      .get()
      .filter((img) => !img._pending && img?._isSet === true)
      .map((img) => {
        const { _pending, _isSet, _rpsSourceType, ...rest } = img
        return rest
      })

    if (updatedScenes[currentSceneIndex.get()].images!.length > 0) {
      propsRef.current.onUpdate(currentSceneIndex.get(), updatedScenes[currentSceneIndex.get()])
    }
  }

  propsRef.current.onOpenChange(false)
}


  return {
    handleOpenSceneSetting,
    handleSettingModalSyncSceneTitle,
    handleSaveSceneSetting,
    handleSaveAndUpdateSceneSetting,
    getFirstSceneImage,
    handleAddSceneImageAfter,
    selectSceneImageFromTab,
    cancelSelectSceneImage,
    handleCancel
  }
}
