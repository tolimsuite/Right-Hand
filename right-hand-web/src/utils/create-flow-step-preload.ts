import type {CreationStep} from '@/types/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {creationStepToRoutePath} from './create-flow-routes'

export function buildCreateFlowStepPrefetchHref(
    step: CreationStep,
    query: RouteLikeLocation['query']
): string {
    const search = new URLSearchParams()
    for (const [key, value] of Object.entries(query)) {
        if (value == null) continue
        if (Array.isArray(value)) {
            value.forEach((item) => item != null && search.append(key, String(item)))
        } else {
            search.set(key, String(value))
        }
    }
    const queryString = search.toString()
    const path = creationStepToRoutePath(step)
    return queryString ? `${path}?${queryString}` : path
}

export function resolveCreateFlowStepPreloadOrder(
    stepKeys: CreationStep[],
    currentStep: CreationStep
): CreationStep[] {
    const currentIndex = Math.max(0, stepKeys.indexOf(currentStep))
    return stepKeys
        .filter((step) => step !== currentStep)
        .sort((left, right) => {
            const distance = Math.abs(stepKeys.indexOf(left) - currentIndex) -
                Math.abs(stepKeys.indexOf(right) - currentIndex)
            return distance || stepKeys.indexOf(left) - stepKeys.indexOf(right)
        })
}
