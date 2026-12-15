import type { CreationStep } from '@/types/creation'
import { creationStepToRoutePath } from '@/utils/create-flow-routes'

export function studioFlowEmbeddedRoutePath(open: boolean, step: CreationStep | null): string {
  return open && step ? creationStepToRoutePath(step) : '/create/studio'
}
