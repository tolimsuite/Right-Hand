import type { CreationStep } from '~/types'

export type OnboardingTourStatus = 'completed' | 'skipped' | 'in_progress'

export type OnboardingAdvanceOn = 'next' | 'click-target' | 'route-change'

export type OnboardingTourType = 'spotlight' | 'overview'

export interface SpotlightStep {
  id: string
  element: string
  title: string
  description: string
  side?: 'top' | 'bottom' | 'left' | 'right'
  advanceOn?: OnboardingAdvanceOn
  waitFor?: string
  waitTimeoutMs?: number
  when?: 'non-pro' | 'pro'
}

export interface TourTrigger {
  route?: string | RegExp
  creationStep?: CreationStep
  modalKey?: 'create-first-step'
  once?: boolean
  priority?: number
  requiresLogin?: boolean
  seriesOnly?: boolean
}

export interface TourDefinition {
  id: string
  version: number
  type: OnboardingTourType
  trigger: TourTrigger
  prerequisites?: string[]
  spotlightSteps?: SpotlightStep[]
}

export interface OnboardingTourProgress {
  status: OnboardingTourStatus
  tourVersion: number
  lastStepId?: string
  updatedAt: string
}
