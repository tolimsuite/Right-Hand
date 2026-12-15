export const COLLAPSE_VISIBLE_COUNT = 4

export function shouldShowReferenceStripCollapseToggle(
    count: number,
    collapseCount = COLLAPSE_VISIBLE_COUNT
): boolean {
    return Number(count) > collapseCount
}

function toEntries<T>(
    items: T[] | null | undefined,
    start: number,
    end: number
): Array<{ item: T; originalIndex: number }> {
    if (!Array.isArray(items) || items.length === 0 || start >= end) return []
    const entries: Array<{ item: T; originalIndex: number }> = []
    for (let i = start; i < end; i++) {
        entries.push({item: items[i] as T, originalIndex: i})
    }
    return entries
}

export function getPinnedReferenceStripEntries<T>(
    items: T[] | null | undefined,
    collapseCount = COLLAPSE_VISIBLE_COUNT
): Array<{ item: T; originalIndex: number }> {
    if (!Array.isArray(items) || items.length === 0) return []
    const end = Math.min(items.length, collapseCount)
    return toEntries(items, 0, end)
}

export function getOverflowReferenceStripEntries<T>(
    items: T[] | null | undefined,
    collapseCount = COLLAPSE_VISIBLE_COUNT
): Array<{ item: T; originalIndex: number }> {
    if (!Array.isArray(items) || items.length <= collapseCount) return []
    return toEntries(items, collapseCount, items.length)
}

export function getVisibleReferenceStripItems<T>(
    items: T[] | null | undefined,
    expanded: boolean,
    collapseCount = COLLAPSE_VISIBLE_COUNT
): T[] {
    return getVisibleReferenceStripEntries(items, expanded, collapseCount).map((e) => e.item)
}

export function getVisibleReferenceStripEntries<T>(
    items: T[] | null | undefined,
    expanded: boolean,
    collapseCount = COLLAPSE_VISIBLE_COUNT
): Array<{ item: T; originalIndex: number }> {
    const pinned = getPinnedReferenceStripEntries(items, collapseCount)
    if (!expanded) return pinned
    return [...pinned, ...getOverflowReferenceStripEntries(items, collapseCount)]
}

export function shouldAutoCollapseReferenceStrip(
    count: number,
    collapseCount = COLLAPSE_VISIBLE_COUNT
): boolean {
    return Number(count) <= collapseCount
}
