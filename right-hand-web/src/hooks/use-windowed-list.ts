'use client'

import {useMemo} from 'react'

export function useWindowedList<T>(
    items: T[] | readonly T[],
    options: {
        windowStart: number
        windowSize?: number
    }
) {
    const resolvedWindowSize = useMemo(() => {
        const n = Number(options.windowSize ?? 40)
        return Number.isFinite(n) && n > 0 ? Math.floor(n) : 40
    }, [options.windowSize])

    const windowedItems = useMemo(() => {
        const list = items || []
        const size = resolvedWindowSize
        const start = Math.max(0, Math.min(options.windowStart, list.length))
        return list.slice(start, start + size).map((item, offset) => ({
            item,
            index: start + offset
        }))
    }, [items, options.windowStart, resolvedWindowSize])

    const total = (items || []).length

    return {
        windowedItems,
        total,
        windowSize: resolvedWindowSize
    }
}
