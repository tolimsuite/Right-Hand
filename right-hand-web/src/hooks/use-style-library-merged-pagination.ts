'use client'

import {type RefObject, useCallback, useEffect, useMemo, useRef} from 'react'
import {useInfiniteScrollPagination} from '@/hooks/use-infinite-scroll-pagination'
import {dedupeStyleLibraryCardsPreferOfficial, type StyleLibraryCard} from '@/hooks/use-prompt-dictionary'
import {userAssetMergedPage} from '@/utils/business-api'
import {
    isOfficialStyleLibraryCard,
    mapMergedAssetsToStyleCards,
    orderStyleLibraryCardsCustomFirst,
    STYLE_LIBRARY_PAGE_SIZE
} from '@/utils/map-merged-style-assets'

export function useStyleLibraryMergedPagination(
    scrollRootRef: RefObject<HTMLElement | null>,
    categoryCode: string
) {
    const loadedCardsRef = useRef<StyleLibraryCard[]>([])
    const flagsRef = useRef({hasMore: true, loadError: false})

    const pagination = useInfiniteScrollPagination<StyleLibraryCard>(
        scrollRootRef,
        async (pageNum, pageSize) => {
            try {
                const {list, total} = await userAssetMergedPage({
                    assetType: 'style',
                    categoryCode,
                    pageNum,
                    pageSize
                })
                const existing = pageNum === 1 ? [] : loadedCardsRef.current
                const skipIds = new Set(existing.map((c) => c.id))
                const officialFeaturedStart = existing.filter(isOfficialStyleLibraryCard).length
                const rows = mapMergedAssetsToStyleCards(list, {officialFeaturedStart, skipIds})
                const hasMore = pageNum * pageSize < total
                loadedCardsRef.current = [...existing, ...rows]
                flagsRef.current = {hasMore, loadError: false}
                return {
                    rows,
                    hasMore
                }
            } catch (e) {
                flagsRef.current = {...flagsRef.current, loadError: true}
                throw e
            }
        },
        {pageSize: STYLE_LIBRARY_PAGE_SIZE}
    )

    const {items, setItems, loadNextPage, unbindScroll, onScroll} = pagination

    useEffect(() => {
        loadedCardsRef.current = items
    }, [items])

    const customStyles = useMemo(
        () => items.filter((c) => !isOfficialStyleLibraryCard(c)),
        [items]
    )

    const officialStyles = useMemo(
        () => items.filter(isOfficialStyleLibraryCard),
        [items]
    )

    const mergedStyleList = useMemo(
        () =>
            dedupeStyleLibraryCardsPreferOfficial(
                orderStyleLibraryCardsCustomFirst(items)
            ),
        [items]
    )

    const moveCustomStyleToFront = useCallback(
        (id: string) => {
            const list = loadedCardsRef.current
            const idx = list.findIndex((s) => s.id === id)
            if (idx <= 0) return
            const item = list[idx]!
            const next = [item, ...list.filter((s) => s.id !== id)]
            loadedCardsRef.current = next
            setItems(next)
        },
        [setItems]
    )

    const onScrollWhenExpanded = useCallback(
        (expanded: boolean) => {
            if (!expanded) return
            onScroll()
        },
        [onScroll]
    )

    const reload = useCallback(async () => {
        unbindScroll()
        await loadNextPage(true)
    }, [unbindScroll, loadNextPage])

    const getLoadedCardsNow = useCallback(() => loadedCardsRef.current, [])

    const getCustomStylesNow = useCallback(
        () => loadedCardsRef.current.filter((c) => !isOfficialStyleLibraryCard(c)),
        []
    )

    const getOfficialStylesNow = useCallback(
        () => loadedCardsRef.current.filter(isOfficialStyleLibraryCard),
        []
    )

    const getMergedStyleListNow = useCallback(
        () =>
            dedupeStyleLibraryCardsPreferOfficial(
                orderStyleLibraryCardsCustomFirst(loadedCardsRef.current)
            ),
        []
    )

    const getFlagsNow = useCallback(() => flagsRef.current, [])

    return {
        items: pagination.items,
        hasMore: pagination.hasMore,
        loading: pagination.loading,
        loadingMore: pagination.loadingMore,
        initialLoaded: pagination.initialLoaded,
        loadError: pagination.loadError,
        isEmpty: pagination.isEmpty,
        appendTick: pagination.appendTick,
        reload,
        loadNextPage: pagination.loadNextPage,
        unbindScroll: pagination.unbindScroll,
        customStyles,
        officialStyles,
        mergedStyleList,
        moveCustomStyleToFront,
        onScrollWhenExpanded,
        pageSize: STYLE_LIBRARY_PAGE_SIZE,
        getLoadedCardsNow,
        getCustomStylesNow,
        getOfficialStylesNow,
        getMergedStyleListNow,
        getFlagsNow
    }
}
