import {translate as translateGlobal} from '@/locales'
import type {StoryboardImageReference} from '@/types/business-api'
import {formatAssetApiPlaceholder, type PromptAssetItem} from './storyboard-prompt-asset-core'
import {promptPlaceholderRegex} from './storyboard-prompt-protocol'

const imageToken = promptPlaceholderRegex('image')

export function storyboardImageBindingsFromHtml(html: string): StoryboardImageReference[] {
    const document = new DOMParser().parseFromString(html, 'text/html')
    const bindings: StoryboardImageReference[] = []
    const seen = new Set<string>()
    for (const node of document.querySelectorAll<HTMLElement>('.scp-prompt-asset-ref')) {
        const {assetType, assetId, imageIndex, name, url} = node.dataset
        if (assetType === 'audio' || assetType === 'video' || !name) continue
        const index = Number(imageIndex)
        if (!Number.isInteger(index) || index < 1) continue
        const identity = index + ':' + (assetId || url)
        if (seen.has(identity)) continue
        seen.add(identity)
        if (assetId && /^\d+$/.test(assetId)) {
            bindings.push({index, name, imageId: assetId})
        } else if (url) {
            bindings.push({index, name, sourceUrl: url})
        }
    }
    return bindings
}

export function placeStoryboardScriptImageBindings(prompt: string, references: StoryboardImageReference[]) {
    const positions = Array.from(prompt.matchAll(imageToken), (match) => ({
        index: Number(match[1]),
        name: match[2]
    }))
    let nextIndex = Math.max(0, ...positions.map((position) => position.index)) + 1
    const used = new Set<number>()
    const bindings = references.map((reference) => {
        const match = positions.find((position) => position.name === reference.name && !used.has(position.index))
        const index = match?.index ?? nextIndex++
        if (!match)
            prompt +=
                translateGlobal('components.supporting.utils.storyboard.image.bindings.caf75497') +
                reference.name +
                translateGlobal('components.supporting.utils.storyboard.image.bindings.493e0313') +
                formatAssetApiPlaceholder(index, reference.name)
        used.add(index)
        return {...reference, index}
    })
    return {prompt, bindings}
}

export function storyboardBindingsToPromptAssets(references: StoryboardImageReference[]): PromptAssetItem[] {
    return references.map((reference) => ({
        assetType: 'other',
        assetId: String(reference.imageId ?? 'upload-' + reference.index),
        name: reference.name,
        imageIndex: reference.index,
        url: reference.sourceUrl,
        label: '@' + reference.name
    }))
}
