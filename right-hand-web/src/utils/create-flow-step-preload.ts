import type { CreationStep } from '~/types'
import type { RouteLikeLocation } from '~/types/route-like'
import { creationStepToRoutePath } from './create-flow-routes'

const clientModuleLoaders: Record<CreationStep, () => Promise<unknown>> = {
  'global-setting': () => import('~/modules/create/global-setting/global-setting-page-panel'),
  'story-script': () => import('~/modules/create/story-script/components/story-script'),
  'scene-character': () => import('~/modules/create/scene-character/components/scene-character-prop'),
  'storyboard-script': () => import('~/modules/create/storyboard-script/components/storyboard-script'),
  'storyboard-video': () => import('~/modules/create/storyboard-video/components/storyboard-video'),
  dubbing: () => import('~/modules/create/dubbing/components/dubbing'),
  preview: () => import('~/modules/create/preview/components/video-preview')
}

const clientModuleCache = new Map<CreationStep, Promise<void>>()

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

export function preloadCreateFlowStepClient(step: CreationStep): Promise<void> {
  const cached = clientModuleCache.get(step)
  if (cached) return cached
  const promise = clientModuleLoaders[step]().then(
    () => undefined,
    () => {
      clientModuleCache.delete(step)
    }
  )
  clientModuleCache.set(step, promise)
  return promise
}
