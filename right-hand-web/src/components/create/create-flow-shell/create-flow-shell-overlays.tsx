'use client'

import {type ComponentProps, lazy, Suspense} from 'react'

const PublishCasePlazaModal = lazy(() => import('@/components/share/publication/publish-case-plaza-modal'))
const ExtractAgentModal = lazy(() =>
    import('@/components/steps/extract-agent-modal').then((module) => ({
        default: module.ExtractAgentModal
    }))
)
const CreateFirstStepModal = lazy(() =>
    import('@/components/steps/create-first-step-modal').then((module) => ({
        default: module.CreateFirstStepModal
    }))
)
const ProjectGenConfigModal = lazy(() =>
    import('@/components/steps/project-gen-config-modal').then((module) => ({
        default: module.ProjectGenConfigModal
    }))
)

interface CreateFlowShellOverlaysProps {
    extractModal: ComponentProps<typeof ExtractAgentModal>
    globalSettingModal: ComponentProps<typeof CreateFirstStepModal>
    projectConfigModal: ComponentProps<typeof ProjectGenConfigModal>
    publishModal: ComponentProps<typeof PublishCasePlazaModal>
}

export function CreateFlowShellOverlays(props: CreateFlowShellOverlaysProps) {
    return (
        <>
            <Suspense fallback={null}>
                <ExtractAgentModal {...props.extractModal} />
            </Suspense>
            <Suspense fallback={null}>
                <CreateFirstStepModal {...props.globalSettingModal} />
            </Suspense>
            <Suspense fallback={null}>
                <ProjectGenConfigModal {...props.projectConfigModal} />
            </Suspense>
            <Suspense fallback={null}>
                <PublishCasePlazaModal {...props.publishModal} />
            </Suspense>
        </>
    )
}
