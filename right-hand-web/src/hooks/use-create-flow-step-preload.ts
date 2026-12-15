'use client'

import {useCallback, useEffect, useMemo} from 'react'
import {useRouter} from 'next/navigation'
import type {CreationStep} from '@/types/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {buildCreateFlowStepPrefetchHref, resolveCreateFlowStepPreloadOrder} from '@/utils/create-flow-step-preload'

interface UseCreateFlowStepPreloadOptions {
    enabled: boolean
    currentStep: CreationStep
    stepKeys: CreationStep[]
    query: RouteLikeLocation['query']
}

export function useCreateFlowStepPreload({
                                             enabled,
                                             currentStep,
                                             stepKeys,
                                             query
                                         }: UseCreateFlowStepPreloadOptions) {
    const router = useRouter()
    const hrefByStep = useMemo(
        () => new Map(stepKeys.map((step) => [step, buildCreateFlowStepPrefetchHref(step, query)])),
        [query, stepKeys]
    )

    const preloadStep = useCallback((step: CreationStep) => {
        const href = hrefByStep.get(step)
        if (!href) return
        router.prefetch(href)
    }, [hrefByStep, router])

    useEffect(() => {
        if (!enabled) return
        const order = resolveCreateFlowStepPreloadOrder(stepKeys, currentStep)

        order.forEach((step) => {
            const href = hrefByStep.get(step)
            if (href) router.prefetch(href)
        })
    }, [currentStep, enabled, hrefByStep, router, stepKeys])

    return preloadStep
}
