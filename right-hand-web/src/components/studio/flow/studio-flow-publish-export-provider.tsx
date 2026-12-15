'use client'

import {createContext, lazy, type ReactNode, Suspense, useContext} from 'react'
import {useStudioFlowPublishExport} from '@/hooks/studio/use-flow-publish-export'
import {useCreationStore} from "@/stores/canvas/creation"

const PublishCasePlazaModal = lazy(() => import("@/components/share/publication/publish-case-plaza-modal"))

export type StudioFlowPublishExportValue = ReturnType<typeof useStudioFlowPublishExport>

const StudioFlowPublishExportContext = createContext<StudioFlowPublishExportValue | null>(null)

export function useStudioFlowPublishExportContext(): StudioFlowPublishExportValue | null {
    return useContext(StudioFlowPublishExportContext)
}

export function StudioFlowPublishExportProvider({
                                                    children,
                                                    pageReady
                                                }: {
    children: ReactNode
    pageReady: boolean
}) {
    const publishExport = useStudioFlowPublishExport(pageReady)
    const currentProjectId = useCreationStore((state) => state.currentProjectId)

    return (
        <StudioFlowPublishExportContext.Provider value={publishExport}>
            {children}
            <Suspense fallback={null}>
                <PublishCasePlazaModal
                    open={publishExport.publishCasePlazaModalOpen}
                    projectId={currentProjectId}
                    initialProjectDesc={publishExport.publishInitialProjectDesc}
                    onOpenChange={publishExport.setPublishModalOpen}
                    onSuccess={(payload) => void publishExport.onPublishCasePlazaMetaSuccess(payload)}
                />
            </Suspense>
        </StudioFlowPublishExportContext.Provider>
    )
}
