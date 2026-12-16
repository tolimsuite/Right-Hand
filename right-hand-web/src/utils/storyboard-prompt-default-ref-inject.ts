import {translate as translateGlobal} from '@/locales'
import {formatAssetApiPlaceholder, normalizePromptAssetPlaceholderName} from './storyboard-prompt-asset-core'
import {hasPromptAssetPlaceholder} from './storyboard-prompt-protocol'

export interface DefaultReferenceImageLike {
    id?: string | number
    url?: string
    thumbnail?: string
    name?: string
    title?: string
}

export interface InjectedDefaultRefAsset {
    assetId: string
    assetType: 'scene'
    name: string
    imageIndex: number
    url: string
    label: string
}

export function promptPlainHasAssetPlaceholders(plain: string): boolean {
    const text = String(plain || '')
    return hasPromptAssetPlaceholder(text)
}

export function referenceImageToDefaultPromptAsset(
    ref: DefaultReferenceImageLike,
    imageIndex = 1
): InjectedDefaultRefAsset | null {
    const url = String(ref.url || ref.thumbnail || '').trim()
    if (!url) return null
    const name = normalizePromptAssetPlaceholderName(
        ref.title || ref.name,
        translateGlobal('components.supporting.utils.storyboard.prompt.default.ref.inject.69249bbd')
    )
    const idx = Math.max(1, Math.floor(Number(imageIndex) || 1))
    const id = String(ref.id ?? '').trim()
    return {
        assetId: id || `default-ref-${idx}-${name}`,
        assetType: 'scene',
        name,
        imageIndex: idx,
        url,
        label: `@${name}`
    }
}

export function prependDefaultReferenceImageToPlainPrompt(
    plain: string,
    ref: DefaultReferenceImageLike | null | undefined
): {plain: string; asset: InjectedDefaultRefAsset | null; injected: boolean} {
    const text = String(plain || '').trim()
    if (!text || promptPlainHasAssetPlaceholders(text) || !ref) {
        return {plain: text, asset: null, injected: false}
    }
    const asset = referenceImageToDefaultPromptAsset(ref, 1)
    if (!asset) {
        return {plain: text, asset: null, injected: false}
    }
    return {
        plain: `${formatAssetApiPlaceholder(asset.imageIndex, asset.name)}\n${text}`,
        asset,
        injected: true
    }
}
