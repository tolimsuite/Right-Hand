import {translate as translateGlobal} from '@/locales'
import {buildStyleLibraryCardId, type StyleLibraryCard} from '@/hooks/use-prompt-dictionary'
import type {MergedAssetVO} from '@/types/business-api'
import {isMergedAssetOfficial} from '@/utils/merged-asset-source'

export const STYLE_LIBRARY_PAGE_SIZE = 30
export const STYLE_LIBRARY_FEATURED_BADGE_COUNT = 3

export function isOfficialStyleLibraryCard(card: StyleLibraryCard): boolean {
    return card.id.toUpperCase().startsWith('OFFICIAL-')
}

export function mapMergedAssetsToStyleCards(
    list: MergedAssetVO[],
    options: {officialFeaturedStart?: number; skipIds?: Set<string>} = {}
): StyleLibraryCard[] {
    const officialFeaturedStart = options.officialFeaturedStart ?? 0
    const skipIds = options.skipIds
    const out: StyleLibraryCard[] = []
    let officialIndex = officialFeaturedStart

    list.forEach((row, index) => {
        const isOfficial = isMergedAssetOfficial(row.sourceFlag)
        const sourceFlag = isOfficial ? 'official' : 'custom'
        const id = buildStyleLibraryCardId(sourceFlag, row.id)
        if (skipIds?.has(id)) return

        const imageUrl = String(row.imageUrl || '').trim()
        const card: StyleLibraryCard = {
            id,
            name:
                row.assetName ||
                translateGlobal('components.supporting.utils.map.merged.style.assets.a693ec95', {p0: index + 1}),
            assetId: row.id,
            sourceFlag,
            assetName: row.assetName || '',
            promptText: row.promptText ?? '',
            thumbnail: imageUrl,
            featured: false
        }

        if (isOfficial) {
            card.featured = officialIndex < STYLE_LIBRARY_FEATURED_BADGE_COUNT
            officialIndex += 1
        }

        out.push(card)
    })

    return out
}

export function orderStyleLibraryCardsCustomFirst(list: StyleLibraryCard[]): StyleLibraryCard[] {
    const custom: StyleLibraryCard[] = []
    const official: StyleLibraryCard[] = []
    for (const card of list) {
        if (isOfficialStyleLibraryCard(card)) official.push(card)
        else custom.push(card)
    }
    return [...custom, ...official]
}
