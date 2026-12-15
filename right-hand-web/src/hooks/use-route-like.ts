'use client'

import {usePathname, useRouter, useSearchParams} from 'next/navigation'
import {createContext, createElement, type ReactNode, useContext, useLayoutEffect, useMemo} from 'react'
import type {RouteLikeLocation, RouteLikeNavigator} from '@/types/route-like'

const embeddedRoutePathContext = createContext<string | null>(null)
let embeddedSnapshotPath: string | null = null

export function EmbeddedRouteLikeProvider({path, children}: { path: string; children: ReactNode }) {
    useLayoutEffect(() => {
        embeddedSnapshotPath = path
        return () => {
            if (embeddedSnapshotPath === path) embeddedSnapshotPath = null
        }
    }, [path])
    return createElement(embeddedRoutePathContext.Provider, {value: path}, children)
}

export function useRouteLike(): RouteLikeLocation {
    const path = usePathname() ?? ''
    const embeddedPath = useContext(embeddedRoutePathContext)
    const searchParams = useSearchParams()
    return useMemo(() => {
        const query: RouteLikeLocation['query'] = {}
        for (const key of Array.from(new Set(searchParams.keys()))) {
            const all = searchParams.getAll(key)
            query[key] = all.length > 1 ? all : all[0]
        }
        return {path: embeddedPath ?? path, query}
    }, [embeddedPath, path, searchParams])
}

export function useRouteLikeNavigator(): RouteLikeNavigator {
    const router = useRouter()
    return useMemo(
        () => ({
            replace({path, query}) {
                const qs = new URLSearchParams(query).toString()
                router.replace(qs ? `${path}?${qs}` : path)
            }
        }),
        [router]
    )
}

export function getRouteLikeSnapshot(): RouteLikeLocation {
    if (typeof window === 'undefined') return {path: '', query: {}}
    const params = new URLSearchParams(window.location.search)
    const query: RouteLikeLocation['query'] = {}
    for (const key of Array.from(new Set(params.keys()))) {
        const all = params.getAll(key)
        query[key] = all.length > 1 ? all : all[0]
    }
    return {path: embeddedSnapshotPath ?? window.location.pathname, query}
}
