import type {CasePlazaCardItem} from '@/types/case-plaza'
import {resolveCasePlazaAspectRatio} from '@/utils/case-plaza-aspect-ratio'

export const CASE_PLAZA_MASONRY_GUTTER = 6

export function resolveCasePlazaColumnCount(width: number): number {
    if (width <= 640) return 2
    if (width <= 960) return 3
    if (width < 1600) return 4
    return 5
}

export function distributeCasePlazaItemsToColumns<
    T extends Pick<CasePlazaCardItem, 'sourceKind' | 'mediaWidth' | 'mediaHeight' | 'aspectRatio'>
>(items: T[], columnCount: number, gutter = CASE_PLAZA_MASONRY_GUTTER): T[][] {
    const count = Math.max(1, Math.floor(columnCount) || 1)
    const columns: T[][] = Array.from({length: count}, () => [])
    const heights = new Array<number>(count).fill(0)

    for (const item of items) {
        const {ratio} = resolveCasePlazaAspectRatio(item)
        const relativeHeight = ratio > 0 ? 1 / ratio : 9 / 16

        let shortest = 0
        for (let i = 1; i < count; i += 1) {
            if (heights[i]! < heights[shortest]!) shortest = i
        }

        columns[shortest]!.push(item)
        heights[shortest]! += relativeHeight + gutter / 1000
    }

    return columns
}
