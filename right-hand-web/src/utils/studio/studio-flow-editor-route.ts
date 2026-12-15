import type { CreationStep } from '@/types'
import { creationStepToRoutePath } from '@/utils/create-flow-routes'

export function studioFlowEmbeddedRoutePath(open: boolean, step: CreationStep | null): string {
  return open && step ? creationStepToRoutePath(step) : '/create/studio'
}
