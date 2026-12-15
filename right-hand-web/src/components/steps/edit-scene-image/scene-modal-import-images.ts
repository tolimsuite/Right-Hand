import { message } from 'antd'
import { userAssetRpsFormImageList } from '~/utils/business-api'
import { uploadImageToOssWithToast } from '~/utils/oss-upload'
import type { EditSceneImageModalCtx } from './types'

export function handleUploadLocalImageImpl(ctx: EditSceneImageModalCtx) {
  const input = document.createElement('input')
  input.type = 'file'
  input.accept = 'image/*'
  input.onchange = async (e: any) => {
    const file = e.target.files[0]
    if (file) {
      const url = await uploadImageToOssWithToast(file)
      if (!url) return
      const selectedImg = ctx.localSceneImages.get()[ctx.currentImageIndex.get()] as any
      const selectedFormId = Number(selectedImg?.rpsFormId)
      const maybeSelectedFormId = Number.isFinite(selectedFormId) ? selectedFormId : undefined
      const now = new Date()
      ctx.pendingImage.current = {
        id: Date.now().toString(),
        url: url,
        thumbnail: url,
        title: file.name.replace(/\.[^/.]+$/, '') || `场景图${ctx.currentSceneImages().length + 1}`,
        createdAt: now.toISOString(),
        source: '本地上传',
        importDate: now.toISOString(),
        _rpsSourceType: 'upload' as const,
        _isSet: false,
        ...(maybeSelectedFormId != null ? { rpsFormId: maybeSelectedFormId } : {}),
        angles: []
      }

      ctx.localSceneImages.set([
        ...ctx.localSceneImages.get(),
        { ...ctx.pendingImage.current, _pending: true }
      ])

      ctx.currentImageIndex.set(ctx.localSceneImages.get().length - 1)


      const createdResult = await ctx.syncImageToRpsApi(
        url,
        ctx.pendingImage.current.title || '',
        'upload',
        ctx.pendingImage.current
      )
      if (createdResult) {
        const pendingIndex = ctx.localSceneImages.get().length - 1
        if (createdResult.formId != null && createdResult.imageId != null && pendingIndex >= 0) {
          try {
            const list = await userAssetRpsFormImageList({
              formId: Number(createdResult.formId),
              isUse: null
            })
            const hit =
              (Array.isArray(list) &&
                list.find((x: any) => Number.isFinite(Number(x?.id)) && Number(x.id) === Number(createdResult.imageId))) ||
              (Array.isArray(list) &&
                list.find((x: any) => String(x?.imageUrl || '').trim() === String(url).trim())) ||
              null

            if (hit) {
              const imageUrlFromList = String(hit.imageUrl || url)
              const nextTitle = String(hit.name || ctx.pendingImage.current.title || '')
              const arr = [...ctx.localSceneImages.get()]
              const row = {
                ...arr[pendingIndex],
                url: imageUrlFromList,
                thumbnail: imageUrlFromList,
                title: nextTitle || arr[pendingIndex].title,
                rpsFormId: Number(hit.formId ?? createdResult.formId),
                rpsImageId: Number(hit.id ?? createdResult.imageId),
                _isSet: Number(hit?.isUse) === 1
              }
              delete row._pending
              arr[pendingIndex] = row
              ctx.localSceneImages.set(arr)

              ctx.pendingImage.current = null

              ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
              message.success('已添加到列表')
            } else {
              ctx.pendingImage.current = {
                ...ctx.pendingImage.current,
                ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
                ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
              }
              const arr = [...ctx.localSceneImages.get()]
              arr[pendingIndex] = {
                ...arr[pendingIndex],
                ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
                ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
              }
              ctx.localSceneImages.set(arr)
              message.info(`图片已导入，请点击"${ctx.addImageButtonLabel()}"按钮确认添加`)
            }
          } catch {
            ctx.pendingImage.current = {
              ...ctx.pendingImage.current,
              ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
              ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
            }
            if (pendingIndex >= 0) {
              const arr = [...ctx.localSceneImages.get()]
              arr[pendingIndex] = {
                ...arr[pendingIndex],
                ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
                ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
              }
              ctx.localSceneImages.set(arr)
            }
            message.info(`图片已导入，请点击"${ctx.addImageButtonLabel()}"按钮确认添加`)
          }
        } else {
          ctx.pendingImage.current = {
            ...ctx.pendingImage.current,
            ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
            ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
          }
          const pendingIndex2 = ctx.localSceneImages.get().length - 1
          if (pendingIndex2 >= 0) {
            const arr = [...ctx.localSceneImages.get()]
            arr[pendingIndex2] = {
              ...arr[pendingIndex2],
              ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
              ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
            }
            ctx.localSceneImages.set(arr)
          }
          message.info(`图片已导入，请点击"${ctx.addImageButtonLabel()}"按钮确认添加`)
        }
      }

      setTimeout(() => {
        void ctx.switchImage(ctx.currentImageIndex.get())
      }, 0)
    }
  }
  input.click()
}

export async function handleAssetLibraryImportImpl(ctx: EditSceneImageModalCtx, asset: any) {
  const imageUrl = asset.url || asset.thumbnail || 'https://picsum.photos/800/450?random=' + Date.now()
  const selectedImg = ctx.localSceneImages.get()[ctx.currentImageIndex.get()] as any
  const selectedFormId = Number(selectedImg?.rpsFormId)
  const maybeSelectedFormId = Number.isFinite(selectedFormId) ? selectedFormId : undefined
  const now = new Date()
  ctx.pendingImage.current = {
    id: Date.now().toString(),
    url: imageUrl,
    thumbnail: imageUrl,
    title: asset.name || `场景图${ctx.currentSceneImages().length + 1}`,
    createdAt: now.toISOString(),
    source: '资源库导入',
    importDate: now.toISOString(),
    _rpsSourceType: 'official' as const,
    _isSet: false,
    ...(maybeSelectedFormId != null ? { rpsFormId: maybeSelectedFormId } : {}),
    angles: []
  }

  ctx.localSceneImages.set([
    ...ctx.localSceneImages.get(),
    { ...ctx.pendingImage.current, _pending: true }
  ])

  ctx.currentImageIndex.set(ctx.localSceneImages.get().length - 1)


  const createdResult = await ctx.syncImageToRpsApi(
    imageUrl,
    ctx.pendingImage.current?.title || '',
    'official',
    ctx.pendingImage.current
  )
  if (createdResult && ctx.pendingImage.current) {
    const pendingIndex = ctx.localSceneImages.get().length - 1
    if (createdResult.formId != null && createdResult.imageId != null && pendingIndex >= 0) {
      try {
        const list = await userAssetRpsFormImageList({
          formId: Number(createdResult.formId),
          isUse: null
        })
        const hit =
          (Array.isArray(list) &&
            list.find(
              (x: any) => Number.isFinite(Number(x?.id)) && Number(x.id) === Number(createdResult.imageId)
            )) ||
          (Array.isArray(list) &&
            list.find((x: any) => String(x?.imageUrl || '').trim() === String(imageUrl).trim())) ||
          null

        if (hit) {
          const imageUrlFromList = String(hit.imageUrl || imageUrl)
          const nextTitle = String(hit.name || ctx.pendingImage.current.title || '')
          const arr = [...ctx.localSceneImages.get()]
          const row = {
            ...arr[pendingIndex],
            url: imageUrlFromList,
            thumbnail: imageUrlFromList,
            title: nextTitle || arr[pendingIndex].title,
            rpsFormId: Number(hit.formId ?? createdResult.formId),
            rpsImageId: Number(hit.id ?? createdResult.imageId),
            _isSet: Number(hit?.isUse) === 1
          }
          delete row._pending
          arr[pendingIndex] = row
          ctx.localSceneImages.set(arr)

          ctx.pendingImage.current = null
          ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
          message.success('已添加到列表')
        } else {
          ctx.pendingImage.current = {
            ...ctx.pendingImage.current,
            ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
            ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
          }
          const arr = [...ctx.localSceneImages.get()]
          arr[pendingIndex] = {
            ...arr[pendingIndex],
            ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
            ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
          }
          ctx.localSceneImages.set(arr)
          message.info(`图片已导入，请点击"${ctx.addImageButtonLabel()}"按钮确认添加`)
        }
      } catch {
        ctx.pendingImage.current = {
          ...ctx.pendingImage.current,
          ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
          ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
        }
        const arr = [...ctx.localSceneImages.get()]
        arr[pendingIndex] = {
          ...arr[pendingIndex],
          ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
          ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
        }
        ctx.localSceneImages.set(arr)
        message.info(`图片已导入，请点击"${ctx.addImageButtonLabel()}"按钮确认添加`)
      }
    } else {
      ctx.pendingImage.current = {
        ...ctx.pendingImage.current,
        ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
        ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
      }
      const arr = [...ctx.localSceneImages.get()]
      arr[pendingIndex] = {
        ...arr[pendingIndex],
        ...(createdResult.formId != null ? { rpsFormId: createdResult.formId } : {}),
        ...(createdResult.imageId != null ? { rpsImageId: createdResult.imageId } : {})
      }
      ctx.localSceneImages.set(arr)
      message.info(`图片已导入，请点击"${ctx.addImageButtonLabel()}"按钮确认添加`)
    }
  }

  ctx.showAssetLibraryModal.set(false)

  setTimeout(() => {
    void ctx.switchImage(ctx.currentImageIndex.get())
  }, 0)
}
