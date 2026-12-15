'use client'

import {type RefObject, useCallback, useEffect, useRef, useState} from 'react'
import {INFINITE_SCROLL_APPEND_DELAY_MS, waitInfiniteScrollAppendDelay} from '@/utils/infinite-scroll-delay'

interface InfiniteScrollPaginationOptions {
    pageSize?: number
    threshold?: number
    appendDelayMs?: number
    onError?: (error: unknown, context: { pageNum: number; reset: boolean }) => void
}

interface InfiniteScrollPage<T> {
    rows: T[]
    hasMore: boolean
    total?: number
}

export function useInfiniteScrollPagination<T>(
    scrollRootRef: RefObject<HTMLElement | null>,
    fetchPage: (pageNum: number, pageSize: number) => Promise<InfiniteScrollPage<T>>,
    options: InfiniteScrollPaginationOptions = {}
) {
    const pageSize = options.pageSize ?? 20
    const threshold = options.threshold ?? 120
    const appendDelayMs = options.appendDelayMs ?? INFINITE_SCROLL_APPEND_DELAY_MS
    const onErrorRef = useRef(options.onError)
    onErrorRef.current = options.onError

    const [items, setItems] = useState<T[]>([])
    const [total, setTotal] = useState(0)
    const [hasMore, setHasMore] = useState(true)
    const [loading, setLoading] = useState(false)
    const [loadingMore, setLoadingMore] = useState(false)
    const [initialLoaded, setInitialLoaded] = useState(false)
    const [loadError, setLoadError] = useState(false)
    const [appendTick, setAppendTick] = useState(0)

    const gateRef = useRef({
        loading: false,
        loadingMore: false,
        hasMore: true,
        pageNum: 0,
        generation: 0
    })
    const fetchPageRef = useRef(fetchPage)
    fetchPageRef.current = fetchPage
    const boundElRef = useRef<HTMLElement | null>(null)
    const loadTriggerObserverRef = useRef<IntersectionObserver | null>(null)

    const isEmpty = initialLoaded && !loading && items.length === 0

    const loadNextPage = useCallback(
        async (reset = false) => {
            const gate = gateRef.current
            if (!reset && (gate.loading || gate.loadingMore || !gate.hasMore)) return

            const startedAt = Date.now()

            if (reset) {
                gate.generation += 1
                gate.loading = true
                gate.loadingMore = false
                gate.pageNum = 0
                gate.hasMore = true
                setLoading(true)
                setHasMore(true)
                setItems([])
                setTotal(0)
                setLoadError(false)
            } else {
                gate.loadingMore = true
                setLoadingMore(true)
            }

            const generation = gate.generation
            const nextPage = reset ? 1 : gate.pageNum + 1
            try {
                const {rows, hasMore: more, total: nextTotal} = await fetchPageRef.current(
                    nextPage,
                    pageSize
                )
                if (generation !== gate.generation) return
                if (!reset) {
                    await waitInfiniteScrollAppendDelay(startedAt, appendDelayMs)
                    if (generation !== gate.generation) return
                }
                if (reset) {
                    setItems(rows)
                } else if (rows.length) {
                    setItems((prev) => [...prev, ...rows])
                    setAppendTick((t) => t + 1)
                }
                gate.pageNum = nextPage
                gate.hasMore = more
                setHasMore(more)
                if (typeof nextTotal === 'number') setTotal(nextTotal)
                setLoadError(false)
            } catch (error) {
                if (generation !== gate.generation) return
                setLoadError(true)
                if (reset) setItems([])
                onErrorRef.current?.(error, {pageNum: nextPage, reset})
            } finally {
                if (generation === gate.generation) {
                    gate.loading = false
                    gate.loadingMore = false
                    setLoading(false)
                    setLoadingMore(false)
                    setInitialLoaded(true)
                }
            }
        },
        [pageSize, appendDelayMs]
    )

    const onScroll = useCallback(() => {
        const el = scrollRootRef.current
        const gate = gateRef.current
        if (!el || gate.loading || gate.loadingMore || !gate.hasMore) return
        const distance = el.scrollHeight - el.scrollTop - el.clientHeight
        if (distance <= threshold) {
            void loadNextPage(false)
        }
    }, [scrollRootRef, threshold, loadNextPage])

    const unbindScroll = useCallback(() => {
        boundElRef.current?.removeEventListener('scroll', onScroll)
        boundElRef.current = null
    }, [onScroll])

    const bindScroll = useCallback(() => {
        unbindScroll()
        const el = scrollRootRef.current
        if (!el) return
        el.addEventListener('scroll', onScroll, {passive: true})
        boundElRef.current = el
    }, [scrollRootRef, onScroll, unbindScroll])

    const reload = useCallback(async () => {
        await loadNextPage(true)
        requestAnimationFrame(() => bindScroll())
    }, [loadNextPage, bindScroll])

    const setLoadMoreTrigger = useCallback(
        (node: HTMLElement | null) => {
            loadTriggerObserverRef.current?.disconnect()
            loadTriggerObserverRef.current = null
            if (!node || typeof IntersectionObserver === 'undefined') return
            const observer = new IntersectionObserver(
                (entries) => {
                    if (entries.some((entry) => entry.isIntersecting)) void loadNextPage(false)
                },
                {rootMargin: `${threshold}px 0px`}
            )
            observer.observe(node)
            loadTriggerObserverRef.current = observer
        },
        [loadNextPage, threshold]
    )

    useEffect(
        () => () => {
            gateRef.current.generation += 1
            loadTriggerObserverRef.current?.disconnect()
            unbindScroll()
        },
        [unbindScroll]
    )

    return {
        items,
        setItems,
        total,
        hasMore,
        loading,
        loadingMore,
        initialLoaded,
        loadError,
        isEmpty,
        appendTick,
        reload,
        loadNextPage,
        bindScroll,
        unbindScroll,
        onScroll,
        setLoadMoreTrigger
    }
}
