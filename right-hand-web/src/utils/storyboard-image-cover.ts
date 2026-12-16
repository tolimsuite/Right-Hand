import {translate as translateGlobal} from '@/locales'

export function isStoryboardImageSelected(img: {
    isSelected?: boolean
    _serverRow?: {isSelected?: number | null}
}): boolean {
    return img?.isSelected === true || img?._serverRow?.isSelected === 1
}

export function pickStoryboardCoverImage(images: any[] | null | undefined): any | null {
    if (!images?.length) return null
    return images.find((im) => isStoryboardImageSelected(im)) ?? null
}

export function resolveStoryboardPanelCoverImage(
    panel:
        | {
              images?: any[] | null
              finalImageUrl?: string | null
          }
        | null
        | undefined
): any | null {
    const fromImages = pickStoryboardCoverImage(panel?.images)
    if (fromImages?.url || fromImages?.thumbnail) return fromImages
    const url = (panel?.finalImageUrl ?? '').trim()
    if (!url) return null
    return {url, thumbnail: url, title: translateGlobal('components.supporting.utils.storyboard.image.cover.69249bbd')}
}

export function sortStoryboardImagesForParent(images: any[]): any[] {
    const selected = images.filter((im) => isStoryboardImageSelected(im))
    const rest = images.filter((im) => !isStoryboardImageSelected(im))
    return [...selected, ...rest]
}

export function moveStoryboardImageToEnd(images: any[], imageId: string): any[] {
    const id = String(imageId || '').trim()
    if (!id) return images
    const idx = images.findIndex((im) => String(im?.id ?? '') === id)
    if (idx < 0) return images
    const next = [...images]
    const [item] = next.splice(idx, 1)
    next.push(item)
    return next
}
