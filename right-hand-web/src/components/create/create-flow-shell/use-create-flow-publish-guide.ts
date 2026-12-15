'use client'


import {useCallback, useEffect, useRef, useState} from 'react'
import {useRouteLikeNavigator} from '@/hooks/use-route-like'
import type {RouteLikeLocation} from '@/types/route-like'

export function useCreateFlowPublishGuide(options: {
    route: RouteLikeLocation
    pageReady: boolean
    isPreviewStep: boolean
    exportMenuOpen: boolean
}) {
    const {route, pageReady, isPreviewStep, exportMenuOpen} = options
    const navigator = useRouteLikeNavigator()

    const [publishGuideActive, setPublishGuideActive] = useState(false)
    const [publishGuideTooltipOpen, setPublishGuideTooltipOpen] = useState(false)
    const publishGuideTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

    const routeRef = useRef(route)
    routeRef.current = route
    const isPreviewStepRef = useRef(isPreviewStep)
    isPreviewStepRef.current = isPreviewStep

    const clearPublishGuide = useCallback(() => {
        setPublishGuideActive(false)
        setPublishGuideTooltipOpen(false)
        if (publishGuideTimerRef.current) {
            clearTimeout(publishGuideTimerRef.current)
            publishGuideTimerRef.current = null
        }
    }, [])

    const activatePublishGuide = useCallback(() => {
        setPublishGuideActive(true)
        setPublishGuideTooltipOpen(!isPreviewStepRef.current)
        if (publishGuideTimerRef.current) clearTimeout(publishGuideTimerRef.current)
        publishGuideTimerRef.current = setTimeout(() => {
            clearPublishGuide()
        }, 10000)

        const r = routeRef.current
        const nextQuery: Record<string, string> = {}
        for (const [key, value] of Object.entries(r.query)) {
            if (key === 'publishGuide' || value == null) continue
            nextQuery[key] = Array.isArray(value) ? String(value[0] ?? '') : String(value)
        }
        void navigator.replace({path: r.path, query: nextQuery})
    }, [clearPublishGuide, navigator])

    const guideParam = String(route.query.publishGuide ?? '')
    useEffect(() => {
        if (!pageReady || guideParam !== '1') return
        const t = setTimeout(() => activatePublishGuide(), 0)
        return () => clearTimeout(t)
    }, [guideParam, pageReady, activatePublishGuide])

    useEffect(() => {
        if (exportMenuOpen) clearPublishGuide()
    }, [exportMenuOpen, clearPublishGuide])

    useEffect(() => {
        return () => {
            if (publishGuideTimerRef.current) {
                clearTimeout(publishGuideTimerRef.current)
                publishGuideTimerRef.current = null
            }
        }
    }, [])

    return {
        publishGuideActive,
        publishGuideTooltipOpen,
        clearPublishGuide
    }
}
