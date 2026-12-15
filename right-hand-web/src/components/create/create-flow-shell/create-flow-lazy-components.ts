import {lazy} from 'react'

export const PublishCasePlazaModal = lazy(() =>
    import('@/components/share/publication/publish-case-plaza-modal')
)
export const ExtractAgentModal = lazy(() =>
    import('@/components/steps/extract-agent-modal').then((module) => ({
        default: module.ExtractAgentModal
    }))
)
export const CreateFirstStepModal = lazy(() =>
    import('@/components/steps/create-first-step-modal').then((module) => ({
        default: module.CreateFirstStepModal
    }))
)
export const ProjectGenConfigModal = lazy(() =>
    import('@/components/steps/project-gen-config-modal').then((module) => ({
        default: module.ProjectGenConfigModal
    }))
)
